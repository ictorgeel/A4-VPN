package com.a4vpn.app.vpn

import android.content.Context
import android.net.IpPrefix
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.a4vpn.app.A4Application
import com.a4vpn.app.Constants
import io.nekohasekai.libbox.BridgeOptions
import io.nekohasekai.libbox.CommandServer
import io.nekohasekai.libbox.CommandServerHandler
import io.nekohasekai.libbox.ConnectionOwner
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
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
import java.net.InetAddress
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
        val platform = PlatformBridge(vpn) { fd ->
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
        }
        val config = buildConfig(sanitizedOutbound)
        Libbox.checkConfig(config)
        LogStore.add(
            "sing-box ဖွဲ့စည်းပုံ စစ်ဆေးပြီးပါပြီ — outbound=${sanitizedOutbound.optString("tag")}, " +
                "route.final=${sanitizedOutbound.optString("tag")}, tun.stack=system, full-device-route=true",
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
        val dnsServers = JSONArray()
            // Resolve outside the proxy to avoid a startup circular dependency:
            // the proxy needs DNS for a hostname, while DNS through the proxy
            // needs the proxy to be usable first. The resolver sockets are still
            // protected by VpnService.protect(fd); only app payload traffic uses
            // the selected proxy outbound.
            // Use DoH over the protected underlying network. Many mobile
            // networks block UDP/53, which otherwise leaves every app at
            // "Waiting for network" even though the VPN icon is visible.
            .put(
                JSONObject()
                    .put("type", "https")
                    .put("tag", "direct-cloudflare")
                    .put("server", "1.1.1.1")
                    .put("server_port", 443)
                    .put("path", "/dns-query")
                    .put("tls", JSONObject().put("enabled", true).put("server_name", "cloudflare-dns.com")),
            )
            .put(
                JSONObject()
                    .put("type", "https")
                    .put("tag", "direct-google")
                    .put("server", "8.8.8.8")
                    .put("server_port", 443)
                    .put("path", "/dns-query")
                    .put("tls", JSONObject().put("enabled", true).put("server_name", "dns.google")),
            )
        val dnsRules = JSONArray()
            .put(
                JSONObject()
                    .put("ip_cidr", JSONArray().put("172.19.0.2/32").put("fdfe:dcba:9876::2/128"))
                    .put("action", "hijack-dns")
            )
        return JSONObject()
            .put("log", JSONObject().put("level", "info"))
            // sing-box 1.14+ DNS server objects; no legacy string server entries.
            .put("dns", JSONObject().put("servers", dnsServers).put("final", "direct-cloudflare").put("strategy", "prefer_ipv4"))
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
                        .put("address", JSONArray().put("172.19.0.1/30").put("fdfe:dcba:9876::1/126"))
                        .put("mtu", Constants.DEFAULT_MTU)
                        .put("auto_route", true)
                        .put("strict_route", true)
                        // Valid in 1.14.7. It is a no-op in newer versions, but
                        // preserves symmetric UDP mapping semantics on this build.
                        .put("endpoint_independent_nat", true)
                        // Android's VpnService already owns a kernel TUN file
                        // descriptor. Use sing-box's system L3-to-L4 stack so
                        // packets read from that descriptor are handed to the
                        // protected Android sockets without a second userspace
                        // network stack silently stalling DNS/HTTPS traffic.
                        .put("stack", "system")
                        .put("dns_mode", "hijack")
                        .put("dns_address", JSONArray().put("172.19.0.2").put("fdfe:dcba:9876::2"))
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
                    // Android's protected TUN path is the source of truth; avoid a missing
                    // interface-monitor race while allowing libbox to protect its own sockets.
                    .put("auto_detect_interface", true)
                    .put("override_android_vpn", true)
                    .put(
                        "default_domain_resolver",
                        JSONObject().put("server", "direct-cloudflare").put("strategy", "prefer_ipv4"),
                    )
                    .put("rules", dnsRules)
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
    private val saved: (ParcelFileDescriptor) -> Unit,
) : PlatformInterface {
    private val tunEstablished = CountDownLatch(1)
    private val protectedSocketCount = AtomicInteger(0)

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
        val inet6Address = options.inet6Address
        while (inet6Address.hasNext()) {
            val address = inet6Address.next()
            builder.addAddress(address.address(), address.prefix())
            addressCount++
        }
        check(addressCount > 0) { "sing-box TUN တွင် address မရှိပါ" }

        if (options.autoRoute) {
            val dnsServers = options.dnsServerAddress
            while (dnsServers.hasNext()) builder.addDnsServer(dnsServers.next())

            var routeCount = 0
            val inet4Routes = options.inet4RouteAddress
            while (inet4Routes.hasNext()) {
                val route = inet4Routes.next()
                builder.addRoute(route.address(), route.prefix())
                routeCount++
            }
            val inet6Routes = options.inet6RouteAddress
            while (inet6Routes.hasNext()) {
                val route = inet6Routes.next()
                builder.addRoute(route.address(), route.prefix())
                routeCount++
            }
            if (routeCount == 0) {
                builder.addRoute("0.0.0.0", 0)
                builder.addRoute("::", 0)
                routeCount = 2
            }
            val inet4Excludes = options.inet4RouteExcludeAddress
            while (inet4Excludes.hasNext()) {
                val route = inet4Excludes.next()
                builder.excludeRoute(IpPrefix(InetAddress.getByName(route.address()), route.prefix()))
            }
            val inet6Excludes = options.inet6RouteExcludeAddress
            while (inet6Excludes.hasNext()) {
                val route = inet6Excludes.next()
                builder.excludeRoute(IpPrefix(InetAddress.getByName(route.address()), route.prefix()))
            }
            LogStore.add("Android TUN route ချိတ်ပြီးပါပြီ — ${routeCount} routes, DNS configured")
        } else {
            LogStore.add("sing-box TunOptions.autoRoute=false — Android default routes မထည့်ပါ")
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
    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {}
    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {}
    override fun startNeighborMonitor(listener: NeighborUpdateListener?) {}
    override fun closeNeighborMonitor(listener: NeighborUpdateListener?) {}
    override fun getInterfaces() = error("မပံ့ပိုးပါ")
    override fun findConnectionOwner(a: Int, b: String, c: Int, d: String, e: Int) = ConnectionOwner()
    override fun createBridge(options: BridgeOptions?) = error("မပံ့ပိုးပါ")
    override fun lookupUser(user: String?) = PlatformUser()
    override fun openShellSession(user: PlatformUser?, command: String?, environment: StringIterator?, workingDirectory: String?, uid: Int, columns: Int) = error("မပံ့ပိုးပါ")
    override fun sendNotification(notification: Notification) {}
    override fun cancelNotification(id: String, notificationType: Int) {}
}
