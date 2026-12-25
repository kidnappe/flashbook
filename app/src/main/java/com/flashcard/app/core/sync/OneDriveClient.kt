package com.flashcard.app.core.sync

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * OneDrive 应用专用文件夹（approot）同步：
 * 每端只写自己的 snapshot_<deviceId>.json，内容包按 content_<hash>.zip 存放，读对端快照后本地合并。
 */
class OneDriveClient(private val auth: OneDriveAuth) {
    data class SyncResult(
        val peerCount: Int,
        val addedLogs: Int,
        val progressUpdated: Int,
        val statesUpdated: Int,
        val contentApplied: Boolean
    )

    private data class DriveItem(val id: String, val name: String)

    private val base = "https://graph.microsoft.com/v1.0/me/drive/special/approot"

    fun sync(engine: SyncEngine, deviceId: String): SyncResult {
        val token = auth.accessToken()
        val files = listFiles(token)
        val ownSnapshot = "snapshot_$deviceId.json"
        val snapshots = files.filter { it.name.startsWith("snapshot_") && it.name.endsWith(".json") && it.name != ownSnapshot }

        var addedLogs = 0
        var progressUpdated = 0
        var statesUpdated = 0
        var contentApplied = false
        var peers = 0
        for (item in snapshots) {
            val text = download(token, item.id).toString(Charsets.UTF_8)
            val outcome = synchronized(engine) { engine.mergeRemoteText(text) }
            peers++
            addedLogs += outcome.addedLogs
            progressUpdated += outcome.progressUpdated
            statesUpdated += outcome.statesUpdated
            if (outcome.contentNewer && outcome.remoteContentRef != null) {
                val contentName = contentFileName(outcome.remoteContentRef.contentHash)
                val contentItem = files.firstOrNull { it.name == contentName }
                if (contentItem != null) {
                    val zip = download(token, contentItem.id)
                    val applied = synchronized(engine) { engine.applyContentZip(zip) }.applied
                    if (applied) contentApplied = true
                }
            }
        }

        val snapshotText = synchronized(engine) {
            engine.bumpRev()
            engine.encodeLocalSnapshot()
        }
        upload(token, ownSnapshot, snapshotText.toByteArray(Charsets.UTF_8), "application/json")

        // 内容包按哈希存放：云端缺少本端当前内容包时上传，供对端拉取
        val ref = synchronized(engine) { engine.buildLocalSnapshot().contentRef }
        if (ref != null) {
            val name = contentFileName(ref.contentHash)
            if (files.none { it.name == name }) {
                val zip = synchronized(engine) { engine.readContentZip() }
                upload(token, name, zip, "application/zip")
            }
        }
        return SyncResult(peers, addedLogs, progressUpdated, statesUpdated, contentApplied)
    }

    private fun contentFileName(hash: String): String =
        "content_${hash.removePrefix("sha256:")}.zip"

    private fun listFiles(token: String): List<DriveItem> {
        val result = ArrayList<DriveItem>()
        var url: String? = "$base/children?\$select=id,name,size"
        var pages = 0
        // 云端文件会随历史快照/内容包累积，需要跟随 @odata.nextLink 翻页
        while (url != null && pages < 20) {
            val obj = JSONObject(request(token, "GET", url).toString(Charsets.UTF_8))
            val array = obj.optJSONArray("value")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    if (id.isNotEmpty() && name.isNotEmpty()) result += DriveItem(id, name)
                }
            }
            url = obj.optString("@odata.nextLink").takeIf { it.isNotEmpty() }
            pages++
        }
        return result
    }

    private fun download(token: String, itemId: String): ByteArray {
        return request(token, "GET", "https://graph.microsoft.com/v1.0/me/drive/items/$itemId/content")
    }

    private fun upload(token: String, name: String, data: ByteArray, contentType: String) {
        val encoded = java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        request(token, "PUT", "$base:/$encoded:/content", data, contentType)
    }

    private fun request(
        token: String,
        method: String,
        url: String,
        body: ByteArray? = null,
        contentType: String? = null
    ): ByteArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                if (contentType != null) setRequestProperty("Content-Type", contentType)
                setFixedLengthStreamingMode(body.size)
            }
        }
        if (body != null) conn.outputStream.use { it.write(body) }
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val bytes = stream?.use { input ->
            val out = ByteArrayOutputStream()
            input.copyTo(out)
            out.toByteArray()
        } ?: ByteArray(0)
        conn.disconnect()
        if (status !in 200..299) {
            throw IllegalStateException("OneDrive 请求失败（$status）：${bytes.toString(Charsets.UTF_8).take(120)}")
        }
        return bytes
    }
}
