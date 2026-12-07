package com.a4vpn.app.vpn

import android.app.Notification
import android.content.Intent
import android.net.VpnService
import androidx.core.app.NotificationCompat
import com.a4vpn.app.Constants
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

class A4VpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var startupJob: Job? = null
    @Volatile private var manager: SingBoxManager? = null
    @Volatile private var activeServer: Server? = null
    @Volatile private var stopping = false
    @Volatile private var reconnectScheduled = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val selected = ServerJsonHolder.server ?: activeServer
        if (selected == null) {
            LogStore.add("ဆာဗာရွေးချယ်ထားခြင်း မရှိပါ")
            broadcastState(false)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (startupJob?.isActive == true || manager != null) return START_STICKY

        stopping = false
        activeServer = selected
        startForeground(7, notification())
        startupJob = serviceScope.launch { startEngine(selected, startId) }
        return START_STICKY
    }

    private suspend fun startEngine(selected: Server, startId: Int) {
        var candidate: SingBoxManager? = null
        try {
            LogStore.add("VPN service စတင်နေပါသည်: ${selected.name}")
            candidate = SingBoxManager(this@A4VpnService, this@A4VpnService) { handleEngineStopped() }
            candidate.start(selected.outbound)
            check(candidate.isRunning()) { "libbox service stopped during startup" }
            if (!currentCoroutineContext().isActive || stopping) {
                candidate.stop()
                return
            }
            manager = candidate
            broadcastState(true)
            LogStore.add("VPN tunnel ချိတ်ဆက်ပြီးပါပြီ")
        } catch (cancelled: CancellationException) {
            candidate?.stop()
            broadcastState(false)
            throw cancelled
        } catch (error: Throwable) {
            manager = null
            candidate?.stop()
            broadcastState(false)
            LogStore.add("VPN စတင်၍ မရပါ: ${error.javaClass.simpleName}: ${error.message ?: error}")
            if (!stopping) stopSelf(startId)
        }
    }

    private fun handleEngineStopped() {
        if (stopping || reconnectScheduled) return
        manager = null
        broadcastState(false)
        val selected = activeServer ?: return
        reconnectScheduled = true
        LogStore.add("sing-box ချိတ်ဆက်မှု ပြတ်တောက်ပါသည်။ ပြန်လည်ချိတ်ဆက်နေပါသည်။")
        startupJob = serviceScope.launch {
            try {
                delay(500)
                if (!stopping && manager == null) {
                    startEngine(selected, 0)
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
        manager?.stop()
        manager = null
        activeServer = null
        ServerJsonHolder.server = null
        broadcastState(false)
        serviceScope.cancel()
        LogStore.add("VPN service ရပ်တန့်ပါပြီ")
        super.onDestroy()
    }

    override fun onRevoke() {
        broadcastState(false)
        stopSelf()
        super.onRevoke()
    }

    private fun broadcastState(isConnected: Boolean) {
        sendBroadcast(
            Intent(Constants.ACTION_VPN_STATE)
                .setPackage(packageName)
                .putExtra(Constants.EXTRA_VPN_CONNECTED, isConnected),
        )
    }

    private fun notification(): Notification = NotificationCompat.Builder(this, Constants.NOTIFICATION_CHANNEL)
        .setContentTitle("A4 VPN")
        .setContentText("VPN tunnel ချိတ်ဆက်နေပါသည်...")
        .setSmallIcon(android.R.drawable.stat_sys_warning)
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()

    object ServerJsonHolder {
        @Volatile var server: Server? = null
    }
}
