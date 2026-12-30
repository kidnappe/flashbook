package com.flashcard.app.core.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/** 局域网服务广播与发现（mDNS，服务类型 _flashcard._tcp.） */
class LanDiscovery(context: Context) {
    data class Peer(val name: String, val host: String, val port: Int)

    private val nsd: NsdManager? = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    /** 本机广播的服务名与端口，发现时用于过滤自己 */
    @Volatile
    private var advertisedName: String? = null

    @Volatile
    private var advertisedPort: Int = -1
    private val resolving = AtomicBoolean(false)
    private val pending = ArrayDeque<NsdServiceInfo>()
    @Volatile
    private var onFound: ((Peer) -> Unit)? = null

    @Volatile
    private var udpResponder: DatagramSocket? = null

    @Volatile
    private var udpAdvertiseRunning = false
    private var udpAdvertiseThread: Thread? = null

    @Volatile
    private var udpDiscover: DatagramSocket? = null

    @Volatile
    private var udpDiscoverRunning = false
    private var udpDiscoverThread: Thread? = null

    fun advertise(deviceName: String, port: Int) {
        stopAdvertise()
        advertisedName = deviceName
        advertisedPort = port
        startUdpAdvertise(deviceName, port)
        val manager = nsd ?: return
        val info = NsdServiceInfo().apply {
            serviceName = deviceName
            serviceType = SERVICE_TYPE
            this.port = port
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    fun stopAdvertise() {
        stopUdpAdvertise()
        advertisedName = null
        advertisedPort = -1
        val manager = nsd ?: return
        registrationListener?.let { runCatching { manager.unregisterService(it) } }
        registrationListener = null
    }

    fun startDiscover(
        onFound: (Peer) -> Unit,
        onError: (String) -> Unit = {},
        extraHosts: List<String> = emptyList()
    ) {
        stopDiscover()
        this.onFound = onFound
        startUdpDiscover(onFound, extraHosts)
        val manager = nsd ?: run { onError("当前设备不支持局域网发现"); return }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                synchronized(pending) {
                    pending.addLast(serviceInfo)
                }
                resolveNext()
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                onError("无法开始局域网发现（错误码 $errorCode）")
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = listener
        runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { onError("无法开始局域网发现") }
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (!resolving.compareAndSet(false, true)) return
        val manager = nsd
        val info = synchronized(pending) { pending.removeFirstOrNull() }
        if (manager == null || info == null) {
            resolving.set(false)
            return
        }
        manager.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                resolving.set(false)
                resolveNext()
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                val host = pickHost(serviceInfo)
                // 部分系统会把本机广播的服务也返回；服务重启后端口或重名后缀会变，按服务名前缀忽略自己
                val name = serviceInfo.serviceName
                val selfName = advertisedName
                val isSelf = selfName != null && (name == selfName || name.startsWith("$selfName ("))
                if (host.isNotEmpty() && !isSelf) {
                    Log.i(TAG, "nsd peer found ${serviceInfo.serviceName} @ $host:${serviceInfo.port}")
                    onFound?.invoke(Peer(serviceInfo.serviceName, host, serviceInfo.port))
                }
                resolving.set(false)
                resolveNext()
            }
        })
    }

    fun stopDiscover() {
        stopUdpDiscover()
        onFound = null
        val manager = nsd ?: return
        discoveryListener?.let { runCatching { manager.stopServiceDiscovery(it) } }
        discoveryListener = null
        synchronized(pending) { pending.clear() }
        resolving.set(false)
    }

    /** 手机热点下系统 NSD 可能只绑定默认网络（蜂窝），改用 UDP 广播兜底 */
    private fun startUdpAdvertise(name: String, port: Int) {
        stopUdpAdvertise()
        val socket = runCatching {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 300
                bind(InetSocketAddress(DISCOVERY_PORT))
            }
        }.getOrNull() ?: return
        udpResponder = socket
        udpAdvertiseRunning = true
        val payload = "$PING_PREFIX$name|$port".toByteArray(Charsets.UTF_8)
        val thread = Thread({
            val buf = ByteArray(256)
            val broadcastTargets = broadcastTargets()
            val unicastTargets = subnetHostTargets()
            // 主动向局域网广播本机信息：不依赖对端回包，任何正在发现的设备都能直接收到
            val notified = HashMap<String, Long>()
            var lastBroadcast = 0L
            var lastSweep = 0L
            while (udpAdvertiseRunning) {
                val now = System.currentTimeMillis()
                if (now - lastBroadcast >= 700L) {
                    lastBroadcast = now
                    for (addr in broadcastTargets) {
                        runCatching {
                            socket.send(DatagramPacket(payload, payload.size, addr, DISCOVERY_PORT))
                        }
                    }
                }
                if (now - lastSweep >= 1_600L) {
                    lastSweep = now
                    for (addr in unicastTargets) {
                        runCatching {
                            socket.send(DatagramPacket(payload, payload.size, addr, DISCOVERY_PORT))
                        }
                    }
                }
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    if (text.startsWith(PING_PREFIX)) {
                        val peer = parsePeerPayload(text, PING_PREFIX)
                        val host = packet.address?.hostAddress.orEmpty()
                        if (peer != null && host.isNotEmpty() && !isSelfName(peer.first)) {
                            val found = Peer(peer.first, host, peer.second)
                            val last = notified[found.name] ?: 0L
                            if (now - last >= 1_000L) {
                                notified[found.name] = now
                                Log.i(TAG, "udp peer found ${found.name} @ ${found.host}:${found.port}")
                                onFound?.invoke(found)
                            }
                        }
                    } else if (text == DISCOVER_REQUEST) {
                        val reply = "$REPLY_PREFIX$name|$port".toByteArray(Charsets.UTF_8)
                        runCatching {
                            socket.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                        }
                    }
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                    if (!udpAdvertiseRunning) break
                }
            }
        }, "flashcard-udp-advertise").apply {
            isDaemon = true
            start()
        }
        udpAdvertiseThread = thread
    }

    private fun stopUdpAdvertise() {
        udpAdvertiseRunning = false
        runCatching { udpResponder?.close() }
        udpResponder = null
        udpAdvertiseThread = null
    }

    private fun startUdpDiscover(onFound: (Peer) -> Unit, extraHosts: List<String>) {
        stopUdpDiscover()
        // 固定回包端口：部分新系统对临时端口的外部入站 UDP 限制更严，固定监听端口回包更稳
        val socket = runCatching {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 300
                bind(InetSocketAddress(DISCOVERY_REPLY_PORT))
            }
        }.getOrNull() ?: runCatching {
            DatagramSocket().apply {
                broadcast = true
                soTimeout = 300
            }
        }.getOrNull() ?: return
        udpDiscover = socket
        udpDiscoverRunning = true
        val selfName = advertisedName
        val selfPort = advertisedPort
        val callback = onFound
        val request = if (selfName != null && selfPort > 0) {
            "$PING_PREFIX$selfName|$selfPort".toByteArray(Charsets.UTF_8)
        } else {
            DISCOVER_REQUEST.toByteArray(Charsets.UTF_8)
        }
        val thread = Thread({
            val broadcastTargets = broadcastTargets()
            val unicastTargets = LinkedHashSet<InetAddress>()
            unicastTargets.addAll(subnetHostTargets())
            for (host in extraHosts) {
                runCatching { unicastTargets.add(InetAddress.getByName(host)) }
            }
            Log.i(TAG, "udp discovery started broadcast=${broadcastTargets.size} unicast=${unicastTargets.size}")
            val buf = ByteArray(512)
            var lastBroadcast = 0L
            var lastSweep = 0L
            while (udpDiscoverRunning) {
                val now = System.currentTimeMillis()
                if (now - lastBroadcast >= 400L) {
                    lastBroadcast = now
                    for (addr in broadcastTargets) {
                        runCatching {
                            socket.send(DatagramPacket(request, request.size, addr, DISCOVERY_PORT))
                        }
                    }
                }
                // 部分热点/路由器会过滤广播，额外对 /24 等小网段做一次单播探测
                if (now - lastSweep >= 1_200L) {
                    lastSweep = now
                    for (addr in unicastTargets) {
                        runCatching {
                            socket.send(DatagramPacket(request, request.size, addr, DISCOVERY_PORT))
                        }
                    }
                }
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    if (text.startsWith(REPLY_PREFIX)) {
                        val rest = text.removePrefix(REPLY_PREFIX)
                        val sep = rest.lastIndexOf('|')
                        if (sep > 0) {
                            val name = rest.substring(0, sep)
                            val port = rest.substring(sep + 1).toIntOrNull()
                            val host = packet.address.hostAddress.orEmpty()
                            val isSelf = selfName != null && (name == selfName || name.startsWith("$selfName ("))
                            if (port != null && host.isNotEmpty() && !isSelf) {
                                Log.i(TAG, "udp peer found $name @ $host:$port")
                                callback(Peer(name, host, port))
                            }
                        }
                    }
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                    if (!udpDiscoverRunning) break
                }
            }
        }, "flashcard-udp-discover").apply {
            isDaemon = true
            start()
        }
        udpDiscoverThread = thread
    }

    private fun stopUdpDiscover() {
        udpDiscoverRunning = false
        runCatching { udpDiscover?.close() }
        udpDiscover = null
        udpDiscoverThread = null
    }

    private fun broadcastTargets(): List<InetAddress> {
        val result = LinkedHashSet<InetAddress>()
        runCatching { result.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    val broadcast = ia.broadcast
                    if (broadcast is Inet4Address) result.add(broadcast)
                }
            }
        }
        return result.toList()
    }

    /** 小网段（如热点 /24）逐个主机单播探测，避免热点过滤 UDP 广播导致发现失败 */
    private fun subnetHostTargets(): List<InetAddress> {
        val result = LinkedHashSet<InetAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    val address = ia.address
                    val broadcast = ia.broadcast
                    if (address !is Inet4Address || broadcast !is Inet4Address) continue
                    val prefix = ia.networkPrefixLength.toInt()
                    if (prefix < 23) continue
                    val ip = address.address
                    val base = ((ip[0].toInt() and 0xFF) shl 24) or
                        ((ip[1].toInt() and 0xFF) shl 16) or
                        ((ip[2].toInt() and 0xFF) shl 8) or
                        (ip[3].toInt() and 0xFF)
                    val mask = if (prefix == 0) 0 else (-1 shl (32 - prefix))
                    val network = base and mask
                    val broadcastInt = broadcast.address.let {
                        ((it[0].toInt() and 0xFF) shl 24) or
                            ((it[1].toInt() and 0xFF) shl 16) or
                            ((it[2].toInt() and 0xFF) shl 8) or
                            (it[3].toInt() and 0xFF)
                    }
                    var cur = network + 1
                    val end = broadcastInt - 1
                    if (end - cur > 512) continue
                    while (cur <= end) {
                        val bytes = byteArrayOf(
                            ((cur ushr 24) and 0xFF).toByte(),
                            ((cur ushr 16) and 0xFF).toByte(),
                            ((cur ushr 8) and 0xFF).toByte(),
                            (cur and 0xFF).toByte()
                        )
                        runCatching { result.add(InetAddress.getByAddress(bytes)) }
                        cur++
                    }
                }
            }
        }
        return result.toList()
    }

    /** 双栈网络下优先取 IPv4，避免把 IPv6 链路本地地址拼进 URL */
    private fun pickHost(serviceInfo: NsdServiceInfo): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val addresses = runCatching { serviceInfo.hostAddresses }.getOrNull().orEmpty()
            val v4 = addresses.firstOrNull { it is Inet4Address }
            if (v4 != null) {
                val addr = v4.hostAddress
                if (!addr.isNullOrEmpty()) return addr
            }
        }
        return serviceInfo.host?.hostAddress ?: ""
    }

    companion object {
        private const val TAG = "FlashSync"
        const val SERVICE_TYPE = "_flashcard._tcp."
        private const val DISCOVERY_PORT = 47823
        private const val DISCOVERY_REPLY_PORT = 47824
        private const val DISCOVER_REQUEST = "FC_DISCOVER_V1"
        private const val REPLY_PREFIX = "FC_HERE_V1|"
        private const val PING_PREFIX = "FC_PING_V1|"
    }

    private fun parsePeerPayload(text: String, prefix: String): Pair<String, Int>? {
        val rest = text.removePrefix(prefix)
        val sep = rest.lastIndexOf('|')
        if (sep <= 0) return null
        val name = rest.substring(0, sep)
        val port = rest.substring(sep + 1).toIntOrNull() ?: return null
        return name to port
    }

    private fun isSelfName(name: String): Boolean {
        val self = advertisedName ?: return false
        return name == self || name.startsWith("$self (")
    }
}
