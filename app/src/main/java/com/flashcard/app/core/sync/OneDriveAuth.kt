package com.flashcard.app.core.sync

import com.flashcard.app.core.db.MetaDao
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * OneDrive 设备代码流登录（无需 MSAL/额外依赖）：
 * 只需在 Azure 注册公共客户端应用并开启“允许公共客户端流”，检查 Files.ReadWrite.AppFolder 委托权限。
 */
class OneDriveAuth(private val meta: MetaDao) {
    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val interval: Int,
        val expiresIn: Int
    )

    private val endpoint = "https://login.microsoftonline.com/consumers/oauth2/v2.0"
    private val scope = "Files.ReadWrite.AppFolder offline_access"

    fun clientId(): String =
        meta.get(KEY_CLIENT_ID)?.takeIf { it.isNotBlank() } ?: OneDriveConfig.DEFAULT_CLIENT_ID

    fun isConfigured(): Boolean = clientId().isNotBlank()

    fun isLoggedIn(): Boolean = !meta.get(KEY_REFRESH) .isNullOrBlank()

    fun setClientId(id: String) {
        meta.put(KEY_CLIENT_ID, id.trim())
    }

    fun logout() {
        meta.put(KEY_REFRESH, "")
        meta.put(KEY_ACCESS, "")
        meta.put(KEY_EXPIRES, "0")
    }

    fun requestDeviceCode(): DeviceCode {
        val json = JSONObject(postForm("$endpoint/devicecode", mapOf(
            "client_id" to clientId(),
            "scope" to scope
        )))
        val deviceCode = json.optString("device_code")
        if (deviceCode.isEmpty()) {
            throw IllegalStateException(
                "获取设备码失败：${json.optString("error_description", json.optString("error", "未知错误"))}"
            )
        }
        return DeviceCode(
            deviceCode = deviceCode,
            userCode = json.optString("user_code"),
            verificationUri = json.optString("verification_uri", "https://microsoft.com/devicelogin"),
            interval = json.optInt("interval", 5),
            expiresIn = json.optInt("expires_in", 900)
        )
    }

    /** 同步轮询直到用户完成授权、拒绝或超时 */
    fun pollForToken(deviceCode: DeviceCode): String {
        val deadline = System.currentTimeMillis() + deviceCode.expiresIn * 1000L
        var interval = deviceCode.interval.coerceAtLeast(2)
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(interval * 1000L)
            val result = runCatching {
                JSONObject(postForm("$endpoint/token", mapOf(
                    "client_id" to clientId(),
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                    "device_code" to deviceCode.deviceCode
                )))
            }
            val json = result.getOrNull()
            if (json != null) {
                val token = json.optString("access_token")
                if (token.isNotEmpty()) {
                    saveToken(token, json.optString("refresh_token"), json.optLong("expires_in", 3600))
                    return token
                }
                when (json.optString("error")) {
                    "authorization_pending" -> Unit
                    "slow_down" -> interval += 2
                    "authorization_declined" -> throw IllegalStateException("用户拒绝了授权")
                    "expired_token" -> throw IllegalStateException("授权码已过期，请重新登录")
                    else -> throw IllegalStateException("登录失败：${json.optString("error_description", json.optString("error"))}")
                }
            } else {
                throw IllegalStateException("登录请求失败：${result.exceptionOrNull()?.message}")
            }
        }
        throw IllegalStateException("登录超时，请重试")
    }

    /** 刷新令牌会轮换，串行化避免并发刷新导致旧 refresh_token 失效 */
    @Synchronized
    fun accessToken(): String {
        val cached = meta.get(KEY_ACCESS)
        val expiresAt = meta.get(KEY_EXPIRES)?.toLongOrNull() ?: 0L
        if (!cached.isNullOrBlank() && System.currentTimeMillis() < expiresAt - 60_000L) {
            return cached
        }
        val refresh = meta.get(KEY_REFRESH)
        if (refresh.isNullOrBlank()) throw IllegalStateException("尚未登录 OneDrive")
        val json = JSONObject(postForm("$endpoint/token", mapOf(
            "client_id" to clientId(),
            "grant_type" to "refresh_token",
            "refresh_token" to refresh,
            "scope" to scope
        )))
        val token = json.optString("access_token")
        if (token.isEmpty()) {
            throw IllegalStateException("刷新令牌失败：${json.optString("error_description", json.optString("error"))}")
        }
        saveToken(token, json.optString("refresh_token").ifEmpty { refresh }, json.optLong("expires_in", 3600))
        return token
    }

    private fun saveToken(access: String, refresh: String, expiresIn: Long) {
        meta.putAll(mapOf(
            KEY_ACCESS to access,
            KEY_REFRESH to refresh,
            KEY_EXPIRES to (System.currentTimeMillis() + expiresIn * 1000L).toString()
        ))
    }

    private fun postForm(url: String, form: Map<String, String>): String {
        val body = form.entries.joinToString("&") {
            URLEncoder.encode(it.key, "UTF-8") + "=" + URLEncoder.encode(it.value, "UTF-8")
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        conn.outputStream.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { it.write(body) }
        }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return text
    }

    companion object {
        const val KEY_CLIENT_ID = "sync.onedrive.client_id"
        private const val KEY_ACCESS = "sync.onedrive.access_token"
        private const val KEY_REFRESH = "sync.onedrive.refresh_token"
        private const val KEY_EXPIRES = "sync.onedrive.expires_at"
    }
}

object OneDriveConfig {
    /** 可在设置页填写覆盖；公共客户端需支持个人账号 + 设备代码流 */
    const val DEFAULT_CLIENT_ID = ""
}
