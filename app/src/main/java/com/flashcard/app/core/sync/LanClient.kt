package com.flashcard.app.core.sync

import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL

/** 配对码不匹配（对端返回 401） */
class PairCodeMismatchException :
    IllegalStateException("配对码不正确：请确认输入的是对方设备「本机状态」中显示的 6 位配对码")

/** 局域网同步客户端：连接对端临时服务，完成拉取、合并、回推全流程 */
object LanClient {
    private const val TAG = "FlashSync"

    data class Result(
        val peerDeviceId: String,
        val addedLogs: Int,
        val progressUpdated: Int,
        val statesUpdated: Int,
        val contentApplied: Boolean,
        val schemaMismatch: Boolean,
        val bookmarksUpdated: Int = 0,
        val destroyedUpdated: Int = 0,
        val seenUpdated: Int = 0
    )

    fun sync(
        engine: SyncEngine,
        host: String,
        port: Int,
        code: String,
        clientName: String = "",
        clientCode: String = ""
    ): Result {
        val base = "http://${formatHost(host)}:$port"
        Log.i(TAG, "sync start -> $base")
        SyncLog.add("连接 $base", SyncLogLevel.INFO)
        val remoteText = getText("$base/snapshot?code=$code", clientName, clientCode)
        val remoteBytes = remoteText.toByteArray(Charsets.UTF_8).size
        Log.i(TAG, "GET /snapshot bytes=$remoteBytes")
        SyncLog.add("拉取对端快照：$remoteBytes 字节", SyncLogLevel.DATA)
        val peerDeviceId = runCatching { JSONObject(remoteText).optString("deviceId") }.getOrDefault("")
        val outcome = synchronized(engine) { engine.mergeRemoteText(remoteText) }
        Log.i(
            TAG,
            "merged remote peer=${peerDeviceId.take(8)} addedLogs=${outcome.addedLogs} " +
                "progressUpdated=${outcome.progressUpdated} statesUpdated=${outcome.statesUpdated} " +
                "bookmarksUpdated=${outcome.bookmarksUpdated} destroyedUpdated=${outcome.destroyedUpdated} " +
                "seenUpdated=${outcome.seenUpdated} contentNewer=${outcome.contentNewer} " +
                "schemaMismatch=${outcome.schemaMismatch}"
        )
        SyncLog.add(
            "合并对端：新增日志 ${outcome.addedLogs}，进度 ${outcome.progressUpdated}，" +
                "收藏变化 ${outcome.bookmarksUpdated}，销毁变化 ${outcome.destroyedUpdated}，" +
                "眼睛计数变化 ${outcome.seenUpdated}" +
                if (outcome.contentNewer) "，对端内容包更新" else "",
            SyncLogLevel.DATA
        )

        var contentApplied = false
        if (outcome.contentNewer) {
            val zip = getBytes("$base/content?code=$code", clientName, clientCode)
            Log.i(TAG, "GET /content bytes=${zip.size}")
            SyncLog.add("拉取对端内容包：${zip.size} 字节", SyncLogLevel.DATA)
            contentApplied = synchronized(engine) { engine.applyContentZip(zip).applied }
            Log.i(TAG, "apply remote content applied=$contentApplied")
            SyncLog.add("应用对端内容包：${if (contentApplied) "已更新" else "无需更新"}", SyncLogLevel.DATA)
        }

        val ownSnapshot = synchronized(engine) {
            engine.bumpRev()
            engine.encodeLocalSnapshot()
        }
        val ownBytes = ownSnapshot.toByteArray(Charsets.UTF_8)
        Log.i(TAG, "POST /snapshot bytes=${ownBytes.size}")
        SyncLog.add("回推本机快照：${ownBytes.size} 字节", SyncLogLevel.DATA)
        val respText = postBytes("$base/snapshot?code=$code", ownBytes, "application/json", clientName, clientCode)
        val needContent = runCatching { JSONObject(respText).optBoolean("needContent", false) }.getOrDefault(false)
        Log.i(TAG, "POST /snapshot response=$respText needContent=$needContent")
        SyncLog.add("对端合并结果：needContent=$needContent", SyncLogLevel.DATA)
        if (needContent) {
            val ownZip = synchronized(engine) { engine.readContentZip() }
            Log.i(TAG, "POST /content bytes=${ownZip.size}")
            SyncLog.add("推送本机内容包：${ownZip.size} 字节", SyncLogLevel.DATA)
            postBytes("$base/content?code=$code", ownZip, "application/zip", clientName, clientCode)
        }
        Log.i(
            TAG,
            "sync done peer=${peerDeviceId.take(8)} addedLogs=${outcome.addedLogs} " +
                "progressUpdated=${outcome.progressUpdated} contentApplied=$contentApplied"
        )
        return Result(
            peerDeviceId = peerDeviceId,
            addedLogs = outcome.addedLogs,
            progressUpdated = outcome.progressUpdated,
            statesUpdated = outcome.statesUpdated,
            contentApplied = contentApplied,
            schemaMismatch = outcome.schemaMismatch,
            bookmarksUpdated = outcome.bookmarksUpdated,
            destroyedUpdated = outcome.destroyedUpdated,
            seenUpdated = outcome.seenUpdated
        )
    }

    private fun HttpURLConnection.applyPeerHeaders(clientName: String, clientCode: String) {
        if (clientName.isNotBlank()) setRequestProperty("X-Device-Name", clientName)
        if (clientCode.isNotBlank()) setRequestProperty("X-Device-Code", clientCode)
    }

    /** IPv6 地址拼 URL 必须加方括号，链路本地地址的 % 作用域需转义为 %25 */
    private fun formatHost(host: String): String {
        if (!host.contains(':') || host.startsWith("[")) return host
        return "[" + host.replace("%", "%25") + "]"
    }

    private fun getText(url: String, clientName: String, clientCode: String): String =
        getBytes(url, clientName, clientCode).toString(Charsets.UTF_8)

    private fun getBytes(url: String, clientName: String, clientCode: String): ByteArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 30_000
            applyPeerHeaders(clientName, clientCode)
        }
        return readResponse(conn)
    }

    private fun postBytes(
        url: String,
        body: ByteArray,
        contentType: String,
        clientName: String,
        clientCode: String
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 5_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", contentType)
            applyPeerHeaders(clientName, clientCode)
            setFixedLengthStreamingMode(body.size)
        }
        try {
            conn.outputStream.use { it.write(body) }
        } catch (e: IOException) {
            conn.disconnect()
            throw friendlyIo(conn, e)
        }
        return readResponse(conn).toString(Charsets.UTF_8)
    }

    private fun readResponse(conn: HttpURLConnection): ByteArray {
        try {
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toByteArray()
            } ?: ByteArray(0)
            if (status == 401) throw PairCodeMismatchException()
            if (status !in 200..299) {
                throw IllegalStateException("对端返回 $status：${bytes.toString(Charsets.UTF_8).take(80)}")
            }
            return bytes
        } catch (e: IOException) {
            throw friendlyIo(conn, e)
        } finally {
            conn.disconnect()
        }
    }

    private fun friendlyIo(conn: HttpURLConnection, e: IOException): IllegalStateException {
        val target = "${conn.url.host}:${conn.url.port}"
        return when (e) {
            is SocketTimeoutException -> IllegalStateException(
                "连接 $target 超时：两台设备可能不在同一网段/局域网，或路由器开启了设备隔离",
                e
            )
            is NoRouteToHostException -> IllegalStateException(
                "无法到达 $target：两台设备不在同一局域网或当前网络禁止互访",
                e
            )
            is ConnectException -> IllegalStateException(
                "无法连接 $target：请确认对方已开启「开启本机接收」并处于同一局域网",
                e
            )
            else -> IllegalStateException("连接 $target 失败：${e.message}", e)
        }
    }
}
