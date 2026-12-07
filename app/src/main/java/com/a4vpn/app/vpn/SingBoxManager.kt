package com.a4vpn.app.vpn

import android.content.Context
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
import java.util.concurrent.atomic.AtomicBoolean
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
        LogStore.add("sing-box ဖွဲ့စည်းပုံ စစ်ဆေးပြီးပါပြီ")
        LogStore.add("libbox CommandServer စတင်နေပါသည်")
        commandServer = CommandServer(this, platform).also {
            it.start()
            LogStore.add("libbox command server စတင်ပြီးပါပြီ")
            it.startOrReloadService(config, OverrideOptions())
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
            // DNS resolver traffic must use the selected proxy too; otherwise
            // Android can show a connected VPN while DNS still bypasses it.
            .put(JSONObject().put("type", "udp").put("tag", "cloudflare").put("server", "1.1.1.1").put("detour", proxyTag))
            .put(JSONObject().put("type", "udp").put("tag", "google").put("server", "8.8.8.8").put("detour", proxyTag))
        val dnsRules = JSONArray()
            .put(
                JSONObject()
                    .put("ip_cidr", JSONArray().put("172.19.0.2/32").put("fdfe:dcba:9876::2/128"))
                    .put("action", "hijack-dns")
            )
        return JSONObject()
            .put("log", JSONObject().put("level", "info"))
            // sing-box 1.14+ DNS server objects; no legacy string server entries.
            .put("dns", JSONObject().put("servers", dnsServers).put("final", "cloudflare"))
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
                        // The pinned Android AAR is built with with_gvisor. Use
                        // its userspace stack for Android's unprivileged TUN;
                        // the system stack is prone to accepting the VPN while
                        // delivering no packets on Android devices.
                        .put("stack", "gvisor")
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
        LogStore.add("libbox serviceStop callback ရရှိပါသည်")
        stop()
        if (wasRunning) onServiceStopped()
    }
    override fun serviceReload() {}
    override fun setSystemProxyEnabled(isEnabled: Boolean) {}
    override fun triggerNativeCrash() {}
    override fun writeDebugMessage(message: String) { LogStore.add(message) }
    override fun connectSSHAgent() = -1
    override fun getSystemProxyStatus(): SystemProxyStatus? = SystemProxyStatus()
}

private class PlatformBridge(
    private val vpn: VpnService,
    private val saved: (ParcelFileDescriptor) -> Unit,
) : PlatformInterface {
    private val tunEstablished = CountDownLatch(1)

    override fun openTun(options: TunOptions): Int {
        LogStore.add("Android VpnService.Builder ဖြင့် TUN ဖန်တီးနေပါသည်")
        val builder = vpn.Builder()
            .setSession("A4")
            .setMtu(Constants.DEFAULT_MTU)
            .setBlocking(false)
            .addAddress("172.19.0.1", 30)
            .addAddress("fdfe:dcba:9876::1", 126)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            // This address is the sing-box TUN DNS endpoint. DNS packets are
            // hijacked by the route rule and resolved by dns.servers above.
            .addDnsServer("172.19.0.2")
            .addDnsServer("fdfe:dcba:9876::2")
        val descriptor = builder.establish() ?: error("TUN ဖန်တီး၍ မရပါ")
        saved(descriptor)
        tunEstablished.countDown()
        LogStore.add("Android VpnService TUN establish အောင်မြင်ပါသည် — status bar VPN icon ရှိသင့်ပါသည်")
        return descriptor.fd
    }

    fun awaitTunEstablished(): Boolean = tunEstablished.await(10, TimeUnit.SECONDS)

    override fun autoDetectInterfaceControl(fd: Int) {
        check(vpn.protect(fd)) {
            "libbox upstream socket ကို Android VPN မှ ကာကွယ်၍ မရပါ။ TUN loop မဖြစ်အောင် VPN စတင်မှုကို ရပ်လိုက်ပါသည်။"
        }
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
