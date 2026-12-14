package com.a4vpn.app.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.system.OsConstants
import com.a4vpn.app.A4Application
import com.a4vpn.app.Constants
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.NetworkInterface as LibboxNetworkInterface
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.NeighborUpdateListener
import io.nekohasekai.libbox.Notification
import io.nekohasekai.libbox.OverrideOptions
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.PlatformUser
import io.nekohasekai.libbox.SystemProxyStatus
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import org.json.JSONArray
import org.json.JSONObject
import java.net.InterfaceAddress
import java.net.InetAddress
import java.net.NetworkInterface as AndroidNetworkInterface
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SingBoxManager(
    private val context: Context,
    private val vpn: VpnService,
    private val onServiceStopped: () -> Unit = {},
) : CommandServerHandler {
    private var vpnInterface: ParcelFileDescriptor? = null
    private var commandServer: CommandServer? = null
    private val stopped = AtomicBoolean(false)

    fun start(outbound: JSONObject) {
        check(commandServer == null) { "sing-box manager is already started" }
        when (outbound.optString("type")) {
            "dnstt" -> error("DNSTT client မပါဝင်သေးပါ။ dnstt-client/local SOCKS forwarding လိုအပ်ပါသည်။")
            "vless", "vmess", "hysteria2", "shadowsocks", "ssh" -> Unit
            else -> error("မပံ့ပိုးသော sing-box outbound type: ${outbound.optString("type")}")
        }
        stopped.set(false)
        (context.applicationContext as A4Application).setupLibbox()
        val preferences = context.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)
        val allowedPackages = if (preferences.getBoolean(Constants.PROXY_ALL_APPS, true)) {
            null
        } else {
            preferences.getStringSet(Constants.PROXY_PACKAGES, emptySet()).orEmpty().toSet()
        }
        check(allowedPackages == null || allowedPackages.isNotEmpty()) {
            "Сонгосон апп алга байна. VPN-д оруулах апп-аа эхлээд сонгоно уу."
        }
        val platform = PlatformBridge(vpn, allowedPackages) { fd ->
            vpnInterface = fd
        }
        val sanitizedOutbound = JSONObject(outbound.toString()).apply {
            // Catalog metadata is not part of a sing-box outbound.
            remove("enabled")
            optJSONObject("tls")?.remove("fingerprint")
            optJSONObject("transport")?.optJSONObject("headers")?.let { headers ->
                val host = headers.opt("Host")
                if (host is JSONArray) headers.put("Host", host.optString(0))
            }
            // Keep long-lived Messenger/Viber TCP sessions alive and allow
            // sing-box to move sockets to the next Android network after a
            // Wi-Fi/cellular transition. These are shared dial fields in 1.14.
            if (!has("connect_timeout")) put("connect_timeout", "15s")
            if (!has("tcp_keep_alive")) put("tcp_keep_alive", "2m")
            if (!has("tcp_keep_alive_interval")) put("tcp_keep_alive_interval", "30s")
            if (!has("network_strategy")) put("network_strategy", "fallback")
        }
        val config = buildConfig(sanitizedOutbound)
        Libbox.checkConfig(config)
        LogStore.add(
            "sing-box ဖွဲ့စည်းပုံ စစ်ဆေးပြီးပါပြီ — outbound=${sanitizedOutbound.optString("tag")}, " +
                "route.final=${sanitizedOutbound.optString("tag")}, tun.stack=system, full-device-route=true, ipv6-disabled=${Constants.DISABLE_IPV6}",
        )
        LogStore.add("libbox CommandServer စတင်နေပါသည်")
        commandServer = CommandServer(this, platform).also {
            it.start()
            LogStore.add("libbox command server စတင်ပြီးပါပြီ")
            try {
                it.startOrReloadService(config, OverrideOptions())
            } catch (error: Throwable) {
                LogStore.add("sing-box service စတင်၍ မရပါ: ${error.javaClass.simpleName}: ${error.message ?: error}")
                throw error
            }
        }
        check(platform.awaitTunEstablished()) {
            "Android VPN TUN establish အချိန်ကုန်သွားပါသည်။ libbox သည် TUN interface ကို မဖန်တီးနိုင်ပါ။"
        }
        LogStore.add("sing-box အင်ဂျင် စတင်ပါပြီ — TUN establish ကို စောင့်နေပါသည်")
    }

    fun isRunning(): Boolean = commandServer != null && !stopped.get()

    private fun buildConfig(outbound: JSONObject): String {
        if (!outbound.has("tag")) outbound.put("tag", "proxy")
        val proxyTag = outbound.optString("tag", "proxy")
        val tunAddresses = JSONArray().put("172.19.0.1/30").apply {
            if (!Constants.DISABLE_IPV6) put("fdfe:dcba:9876::1/126")
        }
        val tunDnsAddresses = JSONArray().put("172.19.0.2").apply {
            if (!Constants.DISABLE_IPV6) put("fdfe:dcba:9876::2")
        }
        val dnsServers = JSONArray()
            // Keep one direct bootstrap resolver only for resolving a proxy
            // server hostname before the proxy itself is connected.
            .put(
                JSONObject()
                    .put("type", "https")
                    .put("tag", "bootstrap-cloudflare")
                    .put("server", "1.1.1.1")
                    .put("server_port", 443)
                    .put("path", "/dns-query")
                    .put("tls", JSONObject().put("enabled", true).put("server_name", "cloudflare-dns.com")),
            )
            // Application DNS uses remote DoH through the active outbound.
            // This prevents local/router DNS such as 192.168.1.1:53 from
            // bypassing proxy_all or leaking outside the tunnel.
            .put(
                JSONObject()
                    .put("type", "https")
                    .put("tag", "direct-cloudflare")
                    .put("detour", proxyTag)
                    .put("server", "1.1.1.1")
                    .put("server_port", 443)
                    .put("path", "/dns-query")
                    .put("tls", JSONObject().put("enabled", true).put("server_name", "cloudflare-dns.com")),
            )
            .put(
                JSONObject()
                    .put("type", "https")
                    .put("tag", "direct-google")
                    .put("detour", proxyTag)
                    .put("server", "8.8.8.8")
                    .put("server_port", 443)
                    .put("path", "/dns-query")
                    .put("tls", JSONObject().put("enabled", true).put("server_name", "dns.google")),
            )
        val dnsRules = JSONArray()
            .put(
                JSONObject()
                    .put("ip_cidr", JSONArray().put("172.19.0.2/32").apply {
                        if (!Constants.DISABLE_IPV6) put("fdfe:dcba:9876::2/128")
                    })
                    .put("action", "hijack-dns")
            )
            .put(
                JSONObject()
                    .put("network", JSONArray().put("tcp").put("udp"))
                    .put("port", JSONArray().put(53))
                    .put("action", "hijack-dns")
            )
        return JSONObject()
            .put("log", JSONObject().put("level", "info"))
            // sing-box 1.14+ DNS server objects; no legacy string server entries.
            .put("dns", JSONObject().put("servers", dnsServers).put("final", "direct-cloudflare").put("strategy", if (Constants.DISABLE_IPV6) "ipv4_only" else "prefer_ipv4"))
            // Do not ask libbox to initialize its persistent cache file on Android startup.
            .put("experimental", JSONObject().put("cache_file", JSONObject().put("enabled", false)))
            .put(
                "inbounds",
                JSONArray().put(
                    JSONObject()
                        .put("type", "tun")
                        .put("interface_name", "a4-tun")
                        // sing-box 1.14 uses the combined address field. Keep the
                        // Android Builder addresses below in lockstep with it.
                        .put("address", tunAddresses)
                        .put("mtu", Constants.DEFAULT_MTU)
                        .put("auto_route", true)
                        // strict_route is not implemented by Android VpnService;
                        // keep full routes in the Android Builder below instead.
                        // Explicit sing-box 1.14 UDP NAT fields. The legacy
                        // endpoint_independent_nat option stopped having an
                        // effect after 1.11. Keep mappings open for QUIC and
                        // mobile messaging flows instead of relying on the
                        // platform-dependent defaults.
                        .put("udp_timeout", "5m")
                        .put("udp_mapping", "endpoint_independent")
                        .put("udp_filtering", "endpoint_independent")
                        .put("udp_nat_max", 16384)
                        // Android's VpnService already owns a kernel TUN file
                        // descriptor. Use sing-box's system L3-to-L4 stack so
                        // packets read from that descriptor are handed to the
                        // protected Android sockets without a second userspace
                        // network stack silently stalling DNS/HTTPS traffic.
                        .put("stack", "system")
                        .put("dns_mode", "hijack")
                        .put("dns_address", tunDnsAddresses)
                )
            )
            .put(
                "outbounds",
                JSONArray()
                    .put(outbound)
                    .put(JSONObject().put("type", "direct").put("tag", "direct"))
                    .put(JSONObject().put("type", "block").put("tag", "block"))
            )
            .put(
                "route",
                JSONObject()
                    // Supply Android physical interface state so sing-box invokes
                    // autoDetectInterfaceControl(), which protects upstream sockets from TUN loops.
                    .put("auto_detect_interface", true)
                    // Android-specific: allow the platform VPN network to be
                    // recognized as the upstream while auto detection is active.
                    .put("override_android_vpn", true)
                    .put(
                        "default_domain_resolver",
                        JSONObject().put("server", "bootstrap-cloudflare").put("strategy", "prefer_ipv4"),
                    )
                    // DNS hijacking must run before protocol sniffing. This catches
                    // virtual DNS and hard-coded UDP/TCP port 53 requests before
                    // they can reach a local router or the proxy outbound.
                    .put(
                        "rules",
                        JSONArray()
                            .put(dnsRules.getJSONObject(0))
                            .put(dnsRules.getJSONObject(1))
                            // Sniff first, then reject actual QUIC only for
                            // Chrome. Messenger and Viber may use UDP/443 and
                            // must remain available through the proxy outbound.
                            .put(JSONObject().put("action", "sniff"))
                            .put(
                                JSONObject()
                                    .put("package_name", JSONArray().put("com.android.chrome"))
                                    .put("network", JSONArray().put("udp"))
                                    .put("protocol", JSONArray().put("quic"))
                                    .put("port", JSONArray().put(443))
                                    .put("action", "reject")
                                    .put("method", "default"),
                            ),
                    )
                    .put("final", proxyTag)
            )
            .toString()
    }

    fun stop() {
        if (!stopped.compareAndSet(false, true)) return
        val currentServer = commandServer
        val currentVpnInterface = vpnInterface
        commandServer = null
        vpnInterface = null
        runCatching { currentServer?.closeService() }
        runCatching { currentServer?.close() }
        runCatching { currentVpnInterface?.close() }
        LogStore.add("Android VPN interface ပိတ်ပြီးပါပြီ")
        LogStore.add("sing-box အင်ဂျင် ရပ်တန့်ပါပြီ")
    }

    override fun serviceStop() {
        val wasRunning = !stopped.get()
        LogStore.add("sing-box serviceStop callback ရရှိပါသည် — native service ရပ်တန့်သွားပါသည်")
        stop()
        if (wasRunning) onServiceStopped()
    }
    override fun serviceReload() {}
    override fun setSystemProxyEnabled(isEnabled: Boolean) {}
    override fun triggerNativeCrash() {}
    override fun writeDebugMessage(message: String) { LogStore.add("sing-box native: $message") }
    override fun connectSSHAgent() = -1
    override fun getSystemProxyStatus(): SystemProxyStatus? = SystemProxyStatus()
}

private class PlatformBridge(
    private val vpn: VpnService,
    private val allowedPackages: Set<String>?,
    private val saved: (ParcelFileDescriptor) -> Unit,
) : PlatformInterface {
    private val tunEstablished = CountDownLatch(1)
    private val protectedSocketCount = AtomicInteger(0)
    private val connectivity = vpn.getSystemService(ConnectivityManager::class.java)
    private val networkRequest = NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
        .build()
    @Volatile private var callbackThread: HandlerThread? = null
    @Volatile private var interfaceListener: InterfaceUpdateListener? = null
    @Volatile private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var selectedNetwork: Network? = null

    override fun openTun(options: TunOptions): Int {
        LogStore.add(
            "Android TUN ဖန်တီးနေပါသည် — autoRoute=${options.autoRoute}, " +
                "strictRoute=${options.strictRoute}, mtu=${options.mtu}, dnsMode=${options.dnsMode.value}",
        )
        val builder = vpn.Builder()
            .setSession("A4")
            .setMtu(options.mtu)
            .setBlocking(false)
        var addressCount = 0
        val inet4Address = options.inet4Address
        while (inet4Address.hasNext()) {
            val address = inet4Address.next()
            builder.addAddress(address.address(), address.prefix())
            addressCount++
        }
        if (!Constants.DISABLE_IPV6) {
            val inet6Address = options.inet6Address
            while (inet6Address.hasNext()) {
                val address = inet6Address.next()
                builder.addAddress(address.address(), address.prefix())
                addressCount++
            }
        }
        check(addressCount > 0) { "sing-box TUN တွင် address မရှိပါ" }

        if (options.autoRoute) {
            val dnsServers = options.dnsServerAddress
            var dnsCount = 0
            while (dnsServers.hasNext()) {
                val dnsServer = dnsServers.next()
                if (!Constants.DISABLE_IPV6 || !dnsServer.contains(":")) {
                    builder.addDnsServer(dnsServer)
                    dnsCount++
                }
            }
            // libbox normally supplies the virtual DNS address from dns_address.
            // Keep an Android-side fallback so the platform never falls back to
            // the physical router DNS when TunOptions is empty.
            if (dnsCount == 0) {
                builder.addDnsServer("172.19.0.2")
                dnsCount = 1
            }

            var routeCount = 0
            val inet4Routes = options.inet4RouteAddress
            while (inet4Routes.hasNext()) {
                val route = inet4Routes.next()
                builder.addRoute(route.address(), route.prefix())
                routeCount++
            }
            if (!Constants.DISABLE_IPV6) {
                val inet6Routes = options.inet6RouteAddress
                while (inet6Routes.hasNext()) {
                    val route = inet6Routes.next()
                    builder.addRoute(route.address(), route.prefix())
                    routeCount++
                }
            }
            if (routeCount == 0) {
                builder.addRoute("0.0.0.0", 0)
                routeCount = 1
            }
            val inet4Excludes = options.inet4RouteExcludeAddress
            while (inet4Excludes.hasNext()) {
                val route = inet4Excludes.next()
                builder.excludeRoute(IpPrefix(InetAddress.getByName(route.address()), route.prefix()))
            }
            if (!Constants.DISABLE_IPV6) {
                val inet6Excludes = options.inet6RouteExcludeAddress
                while (inet6Excludes.hasNext()) {
                    val route = inet6Excludes.next()
                    builder.excludeRoute(IpPrefix(InetAddress.getByName(route.address()), route.prefix()))
                }
            }
            LogStore.add("Android TUN route ချိတ်ပြီးပါပြီ — ${routeCount} IPv4 routes, DNS configured ($dnsCount), IPv6 disabled=${Constants.DISABLE_IPV6}")
        } else {
            LogStore.add("sing-box TunOptions.autoRoute=false — Android default routes မထည့်ပါ")
        }
        allowedPackages?.forEach { packageName ->
            builder.addAllowedApplication(packageName)
        }
        val descriptor = builder.establish() ?: error("TUN ဖန်တီး၍ မရပါ")
        saved(descriptor)
        tunEstablished.countDown()
        LogStore.add("Android VPN TUN establish အောင်မြင်ပါသည် — fd=${descriptor.fd}, status bar VPN icon ရှိသင့်ပါသည်")
        return descriptor.fd
    }

    fun awaitTunEstablished(): Boolean = tunEstablished.await(10, TimeUnit.SECONDS)

    override fun autoDetectInterfaceControl(fd: Int) {
        check(vpn.protect(fd)) {
            "libbox upstream socket ကို Android VPN မှ ကာကွယ်၍ မရပါ။ TUN loop မဖြစ်အောင် VPN စတင်မှုကို ရပ်လိုက်ပါသည်။"
        }
        LogStore.add("libbox upstream socket TUN loop မဖြစ်အောင် protect ပြီးပါပြီ (#${protectedSocketCount.incrementAndGet()})")
    }
    override fun usePlatformAutoDetectInterfaceControl() = true
    override fun includeAllNetworks() = false
    override fun underNetworkExtension() = false
    override fun usePlatformBridge() = false
    override fun usePlatformShell() = false
    override fun registerMyInterface(name: String) {}
    override fun clearDNSCache() {}
    override fun tailscaleHostname() = "A4"
    override fun readWIFIState() = null
    override fun lookupSFTPServer() = ""
    override fun readSystemSSHHostKey() = ""
    override fun checkPlatformShell() = error("မပံ့ပိုးပါ")
    override fun localDNSTransport() = null

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        interfaceListener = listener
        if (networkCallback != null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                selectedNetwork = network
                publishDefaultInterface(network)
            }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (selectedNetwork == network) publishDefaultInterface(network)
            }
            override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) {
                if (selectedNetwork == network) publishDefaultInterface(network)
            }
            override fun onLost(network: Network) {
                if (selectedNetwork == network) {
                    selectedNetwork = null
                    publishDefaultInterface(null)
                }
            }
        }
        networkCallback = callback
        try {
            when {
                Build.VERSION.SDK_INT >= 31 -> connectivity.registerBestMatchingNetworkCallback(networkRequest, callback, callbackHandler())
                Build.VERSION.SDK_INT >= 28 -> connectivity.requestNetwork(networkRequest, callback, callbackHandler())
                Build.VERSION.SDK_INT >= 26 -> connectivity.registerDefaultNetworkCallback(callback, callbackHandler())
                else -> connectivity.registerDefaultNetworkCallback(callback)
            }
            LogStore.add("Android physical upstream network monitor эхэллээ")
        } catch (error: Throwable) {
            networkCallback = null
            interfaceListener = null
            stopCallbackThread()
            throw error
        }
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        if (interfaceListener !== listener) return
        networkCallback?.let { callback -> runCatching { connectivity.unregisterNetworkCallback(callback) } }
        networkCallback = null
        interfaceListener = null
        selectedNetwork = null
        vpn.setUnderlyingNetworks(null)
        stopCallbackThread()
    }
    override fun startNeighborMonitor(listener: NeighborUpdateListener?) {}
    override fun closeNeighborMonitor(listener: NeighborUpdateListener?) {}

    override fun getInterfaces(): NetworkInterfaceIterator {
        val systemInterfaces = runCatching { AndroidNetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }
            .getOrElse { emptyList() }
        val result = mutableListOf<LibboxNetworkInterface>()
        for (network in connectivity.allNetworks) {
            val properties = connectivity.getLinkProperties(network) ?: continue
            val capabilities = connectivity.getNetworkCapabilities(network) ?: continue
            if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            val name = properties.interfaceName?.takeIf { it.isNotBlank() } ?: continue
            val systemInterface = systemInterfaces.firstOrNull { it.name == name } ?: continue
            val item = LibboxNetworkInterface()
            item.setName(name)
            item.setIndex(systemInterface.index)
            item.setMTU(runCatching { systemInterface.mtu }.getOrDefault(0))
            item.setAddresses(StringListIterator(systemInterface.interfaceAddresses.mapNotNull { it.asPrefix() }))
            item.setDNSServer(StringListIterator(properties.dnsServers.mapNotNull { it.hostAddress }))
            item.setGateway(
                StringListIterator(
                    properties.routes
                        .filter { it.destination.prefixLength == 0 }
                        .mapNotNull { route -> route.gateway?.takeUnless { it.isAnyLocalAddress }?.hostAddress },
                ),
            )
            item.setType(
                when {
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                },
            )
            var interfaceFlags = OsConstants.IFF_UP or OsConstants.IFF_RUNNING
            if (systemInterface.isLoopback) interfaceFlags = interfaceFlags or OsConstants.IFF_LOOPBACK
            if (systemInterface.isPointToPoint) interfaceFlags = interfaceFlags or OsConstants.IFF_POINTOPOINT
            if (systemInterface.supportsMulticast()) interfaceFlags = interfaceFlags or OsConstants.IFF_MULTICAST
            item.setFlags(interfaceFlags)
            item.setMetered(!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
            result.add(item)
        }
        LogStore.add("Android интернет interface ${result.size} ш-ийг sing-box-д өглөө")
        return object : NetworkInterfaceIterator {
            private val iterator = result.iterator()
            override fun hasNext(): Boolean = iterator.hasNext()
            override fun next(): LibboxNetworkInterface = iterator.next()
        }
    }

    private fun publishDefaultInterface(network: Network?) {
        vpn.setUnderlyingNetworks(network?.let { arrayOf(it) })
        val listener = interfaceListener ?: return
        val properties = network?.let(connectivity::getLinkProperties)
        val name = properties?.interfaceName.orEmpty()
        val index = name.takeIf { it.isNotBlank() }
            ?.let { interfaceName -> runCatching { AndroidNetworkInterface.getByName(interfaceName)?.index ?: -1 }.getOrDefault(-1) }
            ?: -1
        listener.updateDefaultInterface(name, index, false, false)
        LogStore.add(if (index >= 0) "Android upstream interface: $name ($index)" else "Android upstream interface хараахан бэлэн биш байна")
    }

    @Synchronized
    private fun callbackHandler(): Handler {
        val thread = callbackThread?.takeIf { it.isAlive }
            ?: HandlerThread("A4-default-network").apply { start() }.also { callbackThread = it }
        return Handler(thread.looper)
    }

    @Synchronized
    private fun stopCallbackThread() {
        val thread = callbackThread
        callbackThread = null
        thread?.quitSafely()
    }

    override fun findConnectionOwner(a: Int, b: String, c: Int, d: String, e: Int) = ConnectionOwner()
    override fun createBridge(options: BridgeOptions?) = error("မပံ့ပိုးပါ")
    override fun lookupUser(user: String?) = PlatformUser()
    override fun openShellSession(user: PlatformUser?, command: String?, environment: StringIterator?, workingDirectory: String?, uid: Int, columns: Int) = error("မပံ့ပိုးပါ")
    override fun sendNotification(notification: Notification) {}
    override fun cancelNotification(id: String, notificationType: Int) {}
}

private class StringListIterator(private val values: List<String>) : StringIterator {
    private var position = 0
    override fun hasNext(): Boolean = position < values.size
    override fun len(): Int = 0
    override fun next(): String = values[position++]
}

private fun InterfaceAddress.asPrefix(): String? {
    val host = address?.hostAddress?.substringBefore('%') ?: return null
    return "$host/$networkPrefixLength"
}
