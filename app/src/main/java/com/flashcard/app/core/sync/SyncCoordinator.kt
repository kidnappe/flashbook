package com.flashcard.app.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.flashcard.app.core.db.MetaDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

/**
 * 局域网同步协调：固定配对码、记住已配对设备、提供启动自动发现与手动同步入口。
 * 配对码保存在 app_meta（sync.lan_code），两侧首次输入一次后即可自动重连。
 */
class SyncCoordinator(
    context: Context,
    private val engine: SyncEngine,
    private val meta: MetaDao
) {
    private val appContext = context.applicationContext
    private val discovery = LanDiscovery(appContext)
    private val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var server: LanServer? = null
    private var autoJob: Job? = null
    private var manualJob: Job? = null
    @Volatile
    private var manualRunning = false

    /** 书架同步指示器状态：红=同网络失败，橙=已配对但不同网络 */
    val indicator = MutableStateFlow(SyncIndicator.NONE)

    /** 手动同步是否进行中，用于书架刷新图标持续旋转 */
    val syncing = MutableStateFlow(false)

    /** 连接状态变更版本号：本机发起或收到对端同步后自增，供同步页刷新连接状态 */
    val syncVersion = MutableStateFlow(0)

    val deviceId: String get() = meta.get("device_id") ?: ""

    /** 本机固定配对码，首次使用时生成；加锁避免并发首次调用生成两个不同的码 */
    @Synchronized
    fun pairCode(): String {
        meta.get(KEY_CODE)?.let { if (it.length == 6) return it }
        val code = (100000 + Random.nextInt(900000)).toString()
        meta.put(KEY_CODE, code)
        return code
    }

    fun serviceName(): String = "FC-" + deviceId.take(8)

    fun isServerRunning(): Boolean = server != null

    /** 开启局域网接收服务，返回端口与配对码 */
    @Synchronized
    fun startServer(): LanServer.Info {
        stopServer()
        val preferred = networkForHost(lastPeerHost())
        val info = withProcessNetwork(preferred) {
            val s = LanServer(engine) { peerName, peerCode, host, at ->
                recordIncomingSync(peerName, peerCode, host, at)
            }
            val started = s.start(pairCode())
            server = s
            discovery.advertise(serviceName(), started.port)
            started
        }
        Log.i(TAG, "server started name=${serviceName()} port=${info.port}")
        SyncLog.add("开启本机接收：${serviceName()} 端口 ${info.port}", SyncLogLevel.DATA)
        return info
    }

    /** 双 Wi-Fi 场景（如同时连着校园网和热点）下，按对端地址选择对应网络绑定套接字 */
    private fun networkForHost(host: String?): Network? {
        val cm = connectivity ?: return null
        val networks = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
        if (!host.isNullOrBlank()) {
            val target = runCatching { InetAddress.getByName(host) }.getOrNull() as? Inet4Address
            if (target != null) {
                val targetInt = ipv4ToInt(target.address)
                for (net in networks) {
                    val lp = runCatching { cm.getLinkProperties(net) }.getOrNull() ?: continue
                    for (la in lp.linkAddresses) {
                        val addr = la.address as? Inet4Address ?: continue
                        val prefix = la.prefixLength
                        if (prefix <= 0 || prefix > 32) continue
                        val mask = if (prefix == 32) -1 else (-1 shl (32 - prefix))
                        if ((ipv4ToInt(addr.address) and mask) == (targetInt and mask)) {
                            Log.i(TAG, "select network iface=${lp.interfaceName} for host=$host")
                            return net
                        }
                    }
                }
            }
        }
        // 系统默认网络可能是蜂窝（双通道加速/ Wi-Fi 无外网时）；局域网同步必须优先选 Wi-Fi / 有线
        val local = localAreaNetwork(cm)
        if (local != null) {
            Log.i(TAG, "select local network for host=$host")
            return local
        }
        val active = runCatching { cm.activeNetwork }.getOrNull()
        Log.i(TAG, "select default network for host=$host")
        return active
    }

    /** 当前带 IPv4 局域网地址的 Wi-Fi / 以太网网络 */
    private fun localAreaNetwork(cm: ConnectivityManager): Network? {
        val networks = runCatching { cm.allNetworks.toList() }.getOrDefault(emptyList())
        var fallback: Network? = null
        for (net in networks) {
            val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: continue
            val isLan = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (!isLan) continue
            val lp = runCatching { cm.getLinkProperties(net) }.getOrNull() ?: continue
            val hasIpv4 = lp.linkAddresses.any { it.address is Inet4Address }
            if (hasIpv4) return net
            if (fallback == null) fallback = net
        }
        return fallback
    }

    private inline fun <T> withProcessNetwork(network: Network?, block: () -> T): T {
        val cm = connectivity
        if (cm == null || network == null) return block()
        val bound = runCatching { cm.bindProcessToNetwork(network) }.getOrDefault(false)
        return try {
            block()
        } finally {
            if (bound) runCatching { cm.bindProcessToNetwork(null) }
        }
    }

    @Synchronized
    fun stopServer() {
        if (server != null) SyncLog.add("关闭本机接收", SyncLogLevel.INFO)
        server?.close()
        server = null
        discovery.stopAdvertise()
    }

    fun startDiscovery(onFound: (LanDiscovery.Peer) -> Unit) {
        SyncLog.add("开始发现附近设备", SyncLogLevel.DISCOVERY)
        val preferred = networkForHost(lastPeerHost())
        withProcessNetwork(preferred) {
            discovery.startDiscover(
                onFound = { peer ->
                    SyncLog.add("发现设备 ${peer.name} @ ${peer.host}:${peer.port}", SyncLogLevel.DISCOVERY)
                    onFound(peer)
                },
                extraHosts = listOfNotNull(lastPeerHost())
            )
        }
    }

    fun stopDiscovery() = discovery.stopDiscover()

    /** 手动连接：成功后记住对端设备的配对码，供下次自动同步使用 */
    fun syncWith(host: String, port: Int, code: String): LanClient.Result {
        SyncLog.add("开始同步 $host:$port", SyncLogLevel.INFO)
        val result = try {
            val preferred = networkForHost(host)
            withProcessNetwork(preferred) {
                LanClient.sync(engine, host, port, code, serviceName(), pairCode())
            }
        } catch (e: Exception) {
            SyncLog.add("同步失败：${e.message}", SyncLogLevel.ERROR)
            throw e
        }
        val prefix = result.peerDeviceId.take(8)
        if (prefix.isNotEmpty()) {
            val map = loadPeerCodes()
            map[prefix] = code
            meta.put(KEY_PEERS, JSONObject(map).toString())
            meta.put(KEY_LAST_PEER, "FC-$prefix")
        }
        meta.put(KEY_LAST_PEER_HOST, host)
        meta.put(KEY_LAST_SYNC, System.currentTimeMillis().toString())
        indicator.value = SyncIndicator.NONE
        syncVersion.value += 1
        SyncLog.add(
            "同步完成：新增日志 ${result.addedLogs}，进度 ${result.progressUpdated}，" +
                "收藏变化 ${result.bookmarksUpdated}，销毁变化 ${result.destroyedUpdated}，" +
                "眼睛计数变化 ${result.seenUpdated}" +
                if (result.contentApplied) "，已更新内容包" else "",
            SyncLogLevel.SUCCESS
        )
        return result
    }

    /** 对端连入本机接收服务后，同步更新本机连接状态、最近同步时间，并记住对端配对码以支持反向同步 */
    private fun recordIncomingSync(peerName: String?, peerCode: String?, host: String, at: Long) {
        val name = peerName?.takeIf { it.isNotBlank() } ?: host
        if (name.isBlank()) return
        val prefix = name.removePrefix("FC-").take(8)
        if (prefix.isNotEmpty() && peerCode != null && peerCode.length == 6) {
            val map = loadPeerCodes()
            map[prefix] = peerCode
            meta.put(KEY_PEERS, JSONObject(map).toString())
        }
        meta.put(KEY_LAST_PEER, name)
        if (host.isNotBlank()) meta.put(KEY_LAST_PEER_HOST, host)
        meta.put(KEY_LAST_SYNC, at.toString())
        indicator.value = SyncIndicator.NONE
        syncVersion.value += 1
        SyncLog.add("对端已连接：$name", SyncLogLevel.SUCCESS)
    }

    fun lastPeerName(): String? = meta.get(KEY_LAST_PEER)

    fun lastPeerHost(): String? = meta.get(KEY_LAST_PEER_HOST)

    fun lastSyncAt(): Long = meta.get(KEY_LAST_SYNC)?.toLongOrNull() ?: 0L

    fun autoSyncEnabled(): Boolean = meta.get(KEY_AUTO) != "0"

    private fun ipv4ToInt(bytes: ByteArray): Int =
        ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)

    /** 判断目标地址是否与当前设备任一网卡处于同一子网 */
    private fun isSameSubnet(host: String): Boolean {
        if (host.isBlank()) return false
        val target = runCatching { InetAddress.getByName(host) }.getOrNull() as? Inet4Address ?: return false
        val targetInt = ipv4ToInt(target.address)
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    val addr = ia.address
                    if (addr !is Inet4Address) continue
                    val prefix = ia.networkPrefixLength.toInt()
                    if (prefix <= 0 || prefix > 32) continue
                    val mask = if (prefix == 32) -1 else (-1 shl (32 - prefix))
                    if ((ipv4ToInt(addr.address) and mask) == (targetInt and mask)) return@runCatching true
                }
            }
            false
        }.getOrDefault(false)
    }

    private fun updateIndicatorForFailure(host: String?) {
        if (host.isNullOrEmpty()) {
            indicator.value = SyncIndicator.NONE
            return
        }
        indicator.value = if (isSameSubnet(host)) {
            SyncIndicator.SAME_NETWORK_FAILED
        } else {
            SyncIndicator.DIFFERENT_NETWORK
        }
    }

    /** 书架手动同步：立即启动接收并发现已配对设备，不依赖自动同步开关 */
    fun startManualSync(onMessage: (String) -> Unit) {
        if (manualRunning) {
            onMessage("正在同步中，请稍候")
            return
        }
        if (loadPeerCodes().isEmpty()) {
            SyncLog.add("手动同步：尚未配对设备", SyncLogLevel.ERROR)
            onMessage("尚未配对设备，请先在数据同步页完成配对")
            return
        }
        manualRunning = true
        syncing.value = true
        autoJob?.cancel()
        Log.i(TAG, "manual sync start")
        manualJob = scope.launch {
            try {
                SyncLog.add("手动同步：启动接收并发现已配对设备", SyncLogLevel.DISCOVERY)
                indicator.value = lastPeerHost()?.let {
                    if (isSameSubnet(it)) SyncIndicator.NONE else SyncIndicator.DIFFERENT_NETWORK
                } ?: SyncIndicator.NONE
                startServer()
                val handled = java.util.Collections.synchronizedSet(HashSet<String>())
                val finished = AtomicBoolean(false)
                startDiscovery { peer ->
                    val code = savedCodeFor(peer.name) ?: return@startDiscovery
                    if (peer.host.isEmpty()) return@startDiscovery
                    if (!handled.add(peer.name)) return@startDiscovery
                    scope.launch {
                        try {
                            val result = syncWith(peer.host, peer.port, code)
                            finished.set(true)
                            Log.i(TAG, "manual sync success peer=${peer.name} added=${result.addedLogs}")
                            SyncLog.add("手动同步成功：${peer.name}", SyncLogLevel.SUCCESS)
                            onMessage("已与 ${peer.name} 同步：新增 ${result.addedLogs} 条复习记录")
                        } catch (error: Exception) {
                            finished.set(true)
                            updateIndicatorForFailure(peer.host)
                            Log.i(TAG, "manual sync failed peer=${peer.name} err=${error.message}")
                            if (error is PairCodeMismatchException) {
                                forgetPeerCode(peer.name)
                                SyncLog.add("手动同步失败：${peer.name} 配对码已变化", SyncLogLevel.ERROR)
                                onMessage("${peer.name} 的配对码已变化，请重新输入配对码配对")
                            } else {
                                SyncLog.add("手动同步失败：${error.message}", SyncLogLevel.ERROR)
                                onMessage("同步失败：${error.message}")
                            }
                        } finally {
                            stopDiscovery()
                            manualJob?.cancel()
                        }
                    }
                }
                delay(6_000)
                stopDiscovery()
                if (!finished.get()) {
                    updateIndicatorForFailure(lastPeerHost())
                    Log.i(TAG, "manual sync timeout: no peer")
                    onMessage("未发现已配对设备，请确认对方已打开 App 且处于同一局域网/热点")
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.i(TAG, "manual sync error=${error.message}")
                SyncLog.add("手动同步失败：${error.message}", SyncLogLevel.ERROR)
                onMessage("同步失败：${error.message}")
            } finally {
                stopDiscovery()
                manualRunning = false
                syncing.value = false
            }
        }
    }

    fun savedCodeFor(serviceName: String): String? {
        val prefix = serviceName.removePrefix("FC-")
        return loadPeerCodes()[prefix]
    }

    /** 清除某个对端的已保存配对码（对端配对码变化时调用） */
    private fun forgetPeerCode(serviceName: String) {
        val prefix = serviceName.removePrefix("FC-")
        val map = loadPeerCodes()
        if (map.remove(prefix) != null) {
            meta.put(KEY_PEERS, JSONObject(map).toString())
        }
    }

    private fun loadPeerCodes(): MutableMap<String, String> {
        val result = HashMap<String, String>()
        val text = meta.get(KEY_PEERS) ?: return result
        runCatching {
            val obj = JSONObject(text)
            for (key in obj.keys()) result[key] = obj.optString(key)
        }
        return result
    }

    /**
     * 启动自动同步：开启本机接收服务，短时发现已配对设备并在后台合并。
     * 未配对设备不会自动连接。结果通过 onMessage 回调。
     */
    fun startAutoSync(onMessage: (String) -> Unit) {
        if (meta.get(KEY_AUTO) == "0") return
        autoJob?.cancel()
        autoJob = scope.launch {
            runCatching {
                SyncLog.add("自动同步：启动接收并发现已配对设备", SyncLogLevel.DISCOVERY)
                indicator.value = lastPeerHost()?.let {
                    if (isSameSubnet(it)) SyncIndicator.NONE else SyncIndicator.DIFFERENT_NETWORK
                } ?: SyncIndicator.NONE
                startServer()
                // 同一次自动同步中同一对端只尝试一次，避免多次解析回调触发并发同步
                val handled = java.util.Collections.synchronizedSet(HashSet<String>())
                val synced = AtomicBoolean(false)
                startDiscovery { peer ->
                    val code = savedCodeFor(peer.name) ?: return@startDiscovery
                    if (peer.host.isEmpty()) return@startDiscovery
                    if (!handled.add(peer.name)) return@startDiscovery
                    scope.launch {
                        runCatching {
                            val result = syncWith(peer.host, peer.port, code)
                            synced.set(true)
                            SyncLog.add("自动同步成功：${peer.name}", SyncLogLevel.SUCCESS)
                            onMessage("已与 ${peer.name} 自动同步：新增 ${result.addedLogs} 条复习记录")
                        }.onFailure { error ->
                            val sameNetwork = isSameSubnet(peer.host)
                            updateIndicatorForFailure(peer.host)
                            if (error is PairCodeMismatchException) {
                                // 对端配对码已变化，清除旧码避免每次启动都失败，等待重新手动配对
                                forgetPeerCode(peer.name)
                                SyncLog.add("自动同步失败：${peer.name} 配对码已变化", SyncLogLevel.ERROR)
                                if (sameNetwork) onMessage("${peer.name} 的配对码已变化，请重新输入配对码配对")
                            } else {
                                SyncLog.add("自动同步失败：${error.message}", SyncLogLevel.ERROR)
                                if (sameNetwork) onMessage("自动同步失败：${error.message}")
                            }
                        }
                    }
                }
                delay(4_000)
                stopDiscovery()
                if (!synced.get()) updateIndicatorForFailure(lastPeerHost())
            }
        }
    }

    @Synchronized
    fun stopAll() {
        autoJob?.cancel()
        stopDiscovery()
        stopServer()
    }

    companion object {
        private const val TAG = "FlashSync"
        private const val KEY_CODE = "sync.lan_code"
        private const val KEY_PEERS = "sync.lan_peers"
        private const val KEY_LAST_SYNC = "sync.last_at"
        private const val KEY_LAST_PEER = "sync.last_peer"
        private const val KEY_LAST_PEER_HOST = "sync.last_peer_host"
        private const val KEY_AUTO = "sync.auto"
    }
}
