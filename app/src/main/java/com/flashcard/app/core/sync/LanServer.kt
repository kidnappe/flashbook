package com.flashcard.app.core.sync

import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/**
 * 局域网临时服务端：一端起本地 HTTP 服务，另一端凭配对码读取/合并快照与内容包。
 * 仅处理四个端点：GET/POST /snapshot、GET/POST /content。
 */
class LanServer(
    private val engine: SyncEngine,
    private val onPeerSynced: (peerName: String?, peerCode: String?, host: String, at: Long) -> Unit = { _, _, _, _ -> }
) : Closeable {
    data class Info(val port: Int, val code: String)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var running = false

    fun start(code: String): Info {
        val ss = ServerSocket(0)
        serverSocket = ss
        running = true
        Thread({ acceptLoop(ss, code) }, "flashcard-lan-server").apply {
            isDaemon = true
            start()
        }
        Log.i(TAG, "server listening port=${ss.localPort}")
        return Info(ss.localPort, code)
    }

    private fun acceptLoop(ss: ServerSocket, code: String) {
        while (running) {
            try {
                val socket = ss.accept()
                socket.soTimeout = 30_000
                Thread({ handle(socket, code) }, "flashcard-lan-conn").apply {
                    isDaemon = true
                    start()
                }
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handle(socket: Socket, code: String) {
        socket.use { s ->
            try {
                val input = BufferedInputStream(s.inputStream)
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val target = parts[1]
                var contentLength = 0
                var clientName = ""
                var clientCode = ""
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        val header = line.substring(0, idx).trim()
                        val value = line.substring(idx + 1).trim()
                        if (header.equals("Content-Length", ignoreCase = true)) {
                            contentLength = value.toIntOrNull() ?: 0
                        } else if (header.equals("X-Device-Name", ignoreCase = true)) {
                            clientName = value
                        } else if (header.equals("X-Device-Code", ignoreCase = true)) {
                            clientCode = value
                        }
                    }
                }
                if (contentLength > MAX_BODY_BYTES) {
                    writeResponse(s.getOutputStream(), 413, "text/plain", "payload too large".toByteArray())
                    return
                }
                val body = if (contentLength > 0) readExact(input, contentLength) else ByteArray(0)
                val path = target.substringBefore('?')
                val query = parseQuery(target.substringAfter('?', ""))
                val host = s.inetAddress?.hostAddress.orEmpty()
                Log.i(TAG, "request $method $path from $host body=${body.size}")
                val response = route(method, path, query, body, code)
                Log.i(TAG, "response $method $path status=${response.first} bytes=${response.third.size}")
                SyncLog.add(
                    "收到请求 $method $path（${body.size} 字节）→ ${response.first}（${response.third.size} 字节）",
                    if (response.first in 200..299) SyncLogLevel.DATA else SyncLogLevel.ERROR
                )
                writeResponse(s.getOutputStream(), response.first, response.second, response.third)
                if (response.first in 200..299 && (path == "/snapshot" || path == "/content")) {
                    onPeerSynced(
                        clientName.takeIf { it.isNotBlank() } ?: host,
                        clientCode.takeIf { it.isNotBlank() },
                        host,
                        System.currentTimeMillis()
                    )
                }
            } catch (_: Exception) {
                runCatching {
                    writeResponse(s.getOutputStream(), 500, "text/plain", "error".toByteArray())
                }
            }
        }
    }

    private fun route(
        method: String,
        path: String,
        query: Map<String, String>,
        body: ByteArray,
        code: String
    ): Triple<Int, String, ByteArray> {
        if (query["code"] != code) {
            return Triple(401, "text/plain", "pair code mismatch".toByteArray())
        }
        return when {
            method == "GET" && path == "/snapshot" -> {
                synchronized(engine) { engine.buildLocalSnapshot() }
                Triple(200, "application/json", synchronized(engine) { engine.encodeLocalSnapshot() }.toByteArray())
            }
            method == "POST" && path == "/snapshot" -> {
                val outcome = synchronized(engine) {
                    val result = engine.mergeRemoteText(body.toString(Charsets.UTF_8))
                    engine.bumpRev()
                    result
                }
                val payload = JSONObject().apply {
                    put("merged", true)
                    put("needContent", outcome.contentNewer)
                    put("schemaMismatch", outcome.schemaMismatch)
                }.toString()
                Triple(200, "application/json", payload.toByteArray())
            }
            method == "GET" && path == "/content" -> {
                val zip = synchronized(engine) {
                    engine.buildLocalSnapshot()
                    engine.readContentZip()
                }
                Triple(200, "application/zip", zip)
            }
            method == "POST" && path == "/content" -> {
                val result = synchronized(engine) {
                    val r = engine.applyContentZip(body)
                    engine.bumpRev()
                    r
                }
                Triple(200, "text/plain", result.message.toByteArray())
            }
            else -> Triple(404, "text/plain", "not found".toByteArray())
        }
    }

    override fun close() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes[bytes.size - 1] == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            out.write(b)
        }
    }

    private fun readExact(input: InputStream, length: Int): ByteArray {
        val data = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(data, offset, length - offset)
            if (read < 0) break
            offset += read
        }
        return if (offset == length) data else data.copyOf(offset)
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val result = HashMap<String, String>()
        for (pair in query.split("&")) {
            val idx = pair.indexOf('=')
            if (idx <= 0) continue
            val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            result[key] = value
        }
        return result
    }

    companion object {
        private const val TAG = "FlashSync"
        /** 请求体上限，防止异常/恶意请求占满内存 */
        private const val MAX_BODY_BYTES = 64 * 1024 * 1024
    }

    private fun writeResponse(out: OutputStream, status: Int, contentType: String, body: ByteArray) {
        val header = buildString {
            append("HTTP/1.1 ").append(status).append(if (status == 200) " OK" else " ERROR").append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        out.write(body)
        out.flush()
    }
}
