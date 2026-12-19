package com.a4vpn.app.vpn

import android.app.Notification
import android.content.Intent
import android.net.VpnService
import androidx.core.app.NotificationCompat
import com.a4vpn.app.Constants
import com.a4vpn.app.ui.AppStrings
import com.a4vpn.app.model.Server
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

class A4VpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var startupJob: Job? = null
    private var healthJob: Job? = null
    @Volatile private var manager: SingBoxManager? = null
    @Volatile private var activeServer: Server? = null
    @Volatile private var stopping = false
    @Volatile private var reconnectScheduled = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Constants.ACTION_DISCONNECT) {
            disconnectNow(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == Constants.ACTION_REFRESH_NOTIFICATION) {
            if (manager != null || startupJob?.isActive == true) startForeground(7, notification())
            else stopSelf(startId)
            return START_NOT_STICKY
        }
        val selected = ServerJsonHolder.server ?: activeServer
        if (selected == null) {
            LogStore.add("ဆာဗာရွေးချယ်ထားခြင်း မရှိပါ")
            broadcastState(false, "no_server_selected")
            stopForeground(true)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (startupJob?.isActive == true || manager != null) return START_STICKY

        stopping = false
        activeServer = selected
        startForeground(7, notification())
        LogStore.add("Android VPN foreground service စတင်ပါပြီ")
        startupJob = serviceScope.launch { startEngine(selected, startId, reportFailure = true) }
        return START_STICKY
    }

    private fun disconnectNow(startId: Int) {
        stopping = true
        reconnectScheduled = false
        startupJob?.cancel()
        startupJob = null
        healthJob?.cancel()
        healthJob = null
        manager?.stop()
        manager = null
        activeServer = null
        ServerJsonHolder.server = null
        broadcastState(false)
        stopForeground(true)
        stopSelfResult(startId)
        stopSelf()
        serviceScope.cancel()
        LogStore.add("VPN ဖြုတ်ပြီးပါပြီ — foreground service နှင့် Android VPN interface ပိတ်ပြီးပါပြီ")
    }

    private suspend fun startEngine(selected: Server, startId: Int, reportFailure: Boolean): Boolean {
        var candidate: SingBoxManager? = null
        return try {
            LogStore.add("VPN service စတင်နေပါသည်: ${selected.name} (${selected.hostLabel()})")
            candidate = SingBoxManager(this@A4VpnService, this@A4VpnService) { handleEngineStopped() }
            candidate.start(selected.outbound)
            check(candidate.isRunning()) { "libbox service stopped during startup" }
            check(verifyTunnelTraffic()) {
                "VPN TUN ဖန်တီးပြီးပါပြီ၊ သို့သော် DNS/proxy traffic စမ်းသပ်မှု မအောင်မြင်ပါ။"
            }
            if (!currentCoroutineContext().isActive || stopping) {
                candidate.stop()
                false
            } else {
                manager = candidate
                broadcastState(true)
                LogStore.add("VPN tunnel ချိတ်ဆက်ပြီးပါပြီ — Android VPN TUN active")
                startHealthMonitor()
                true
            }
        } catch (cancelled: CancellationException) {
            candidate?.stop()
            if (reportFailure) broadcastState(false)
            throw cancelled
        } catch (error: Throwable) {
            manager = null
            candidate?.stop()
            LogStore.add("VPN စတင်၍ မရပါ: ${error.javaClass.simpleName}: ${error.message ?: error}")
            if (reportFailure) {
                broadcastState(false, "vpn_start_failed")
                if (!stopping) stopSelf(startId)
            }
            false
        }
    }

    private fun handleEngineStopped() {
        if (stopping || reconnectScheduled) return
        if (manager == null && startupJob?.isActive == true) return
        healthJob?.cancel()
        healthJob = null
        manager = null
        val selected = activeServer ?: return
        reconnectScheduled = true
        // Keep the foreground service and the user-facing connected state during a
        // short engine restart. Only a final failure becomes a real disconnect.
        LogStore.add("sing-box ချိတ်ဆက်မှု ပြတ်တောက်ပါသည်။ VPN ကို ပြန်လည်ချိတ်ဆက်နေပါသည်။")
        startupJob = serviceScope.launch {
            try {
                repeat(MAX_RECONNECT_ATTEMPTS) { attempt ->
                    delay(if (attempt == 0) 300L else 1_500L)
                    if (stopping) return@launch
                    LogStore.add("ပြန်လည်ချိတ်ဆက်ရန် ကြိုးစားမှု ${attempt + 1}/$MAX_RECONNECT_ATTEMPTS")
                    if (startEngine(selected, 0, reportFailure = false)) return@launch
                }
                if (!stopping) {
                    LogStore.add("VPN ပြန်လည်ချိတ်ဆက်၍ မရပါ။")
                    broadcastState(false, "vpn_start_failed")
                    stopSelf()
                }
            } finally {
                reconnectScheduled = false
            }
        }
    }

    override fun onDestroy() {
        stopping = true
        startupJob?.cancel()
        startupJob = null
        healthJob?.cancel()
        healthJob = null
        manager?.stop()
        manager = null
        activeServer = null
        ServerJsonHolder.server = null
        broadcastState(false)
        stopForeground(true)
        stopSelf()
        serviceScope.cancel()
        LogStore.add("VPN service ရပ်တန့်ပါပြီ")
        super.onDestroy()
    }

    override fun onRevoke() {
        broadcastState(false)
        stopForeground(true)
        stopSelf()
        super.onRevoke()
    }

    private fun broadcastState(isConnected: Boolean, error: String? = null) {
        sendBroadcast(
            Intent(Constants.ACTION_VPN_STATE)
                .setPackage(packageName)
                .putExtra(Constants.EXTRA_VPN_CONNECTED, isConnected)
                .putExtra(Constants.EXTRA_VPN_ERROR, error ?: "")
        )
    }

    private fun notification(): Notification {
        val language = getSharedPreferences(Constants.PREFS, MODE_PRIVATE).getString(Constants.LANGUAGE, "my") ?: "my"
        return NotificationCompat.Builder(this, Constants.NOTIFICATION_CHANNEL)
        .setContentTitle("A4 VPN")
        .setContentText(AppStrings.text("notification_connecting", language))
        .setSmallIcon(android.R.drawable.stat_sys_warning)
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()
    }

    /**
     * This request is intentionally not protected. It must traverse the Android
     * VPN TUN, sing-box DNS, the selected outbound, and the return path before
     * the service reports Connected. A TUN descriptor alone is not proof that
     * application traffic is working.
     */
    private suspend fun verifyTunnelTraffic(): Boolean {
        val endpoints = listOf(
            "https://www.gstatic.com/generate_204",
            "https://cp.cloudflare.com/",
        )
        for (endpoint in endpoints) {
            if (!currentCoroutineContext().isActive || stopping) return false
            val connection = runCatching { URL(endpoint).openConnection() as HttpURLConnection }.getOrNull() ?: continue
            try {
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = true
                connection.useCaches = false
                connection.connectTimeout = 8_000
                connection.readTimeout = 8_000
                connection.setRequestProperty("Cache-Control", "no-cache")
                val code = connection.responseCode
                if (code in 100..599) {
                    LogStore.add("VPN traffic health check အောင်မြင်ပါသည် — HTTP $code")
                    return true
                }
                LogStore.add("VPN traffic health check မအောင်မြင်ပါ — HTTP $code ($endpoint)")
            } catch (error: Throwable) {
                LogStore.add("VPN traffic health check မအောင်မြင်ပါ — ${error.javaClass.simpleName}: ${error.message ?: error}")
            } finally {
                connection.disconnect()
            }
        }
        return false
    }

    private fun startHealthMonitor() {
        healthJob?.cancel()
        healthJob = serviceScope.launch {
            while (isActive && !stopping) {
                delay(30_000)
                if (!isActive || stopping) break
                if (!verifyTunnelTraffic()) {
                    LogStore.add("VPN traffic ပြတ်တောက်နေပါသည်။ sing-box ကို ပြန်လည်စတင်နေပါသည်။")
                    manager?.stop()
                    manager = null
                    handleEngineStopped()
                    break
                }
            }
        }
    }

    private fun Server.hostLabel(): String = outbound.optString("server", "မသိရသေးပါ")

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 5
    }

    object ServerJsonHolder {
        @Volatile var server: Server? = null
    }
}
