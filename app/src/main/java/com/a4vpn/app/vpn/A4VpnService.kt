package com.a4vpn.app.vpn

import android.app.Notification
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import androidx.core.app.NotificationCompat
import com.a4vpn.app.Constants
import com.a4vpn.app.ui.AppStrings
import com.a4vpn.app.model.Server
import org.json.JSONObject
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
    private val preferences by lazy { getSharedPreferences(Constants.PREFS, MODE_PRIVATE) }
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private var startupJob: Job? = null
    private var healthJob: Job? = null
    @Volatile private var manager: SingBoxManager? = null
    @Volatile private var activeServer: Server? = null
    @Volatile private var stopping = false
    @Volatile private var waitingForNetwork = false
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Constants.ACTION_DISCONNECT) {
            disconnectNow(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == Constants.ACTION_REFRESH_NOTIFICATION || intent == null) {
            startForeground(7, notification())
            activeServer = ServerJsonHolder.server ?: activeServer ?: restoreServer()
            if (manager != null) {
                if (!hasUsableInternet()) stopForNetworkLoss()
                else {
                    waitingForNetwork = false
                    broadcastState(true)
                }
            } else if (startupJob?.isActive == true) {
                // Do not interrupt a user-requested connection while merely syncing UI state.
            } else {
                // Refresh/restart must never start an engine or an offline retry loop.
                broadcastState(false)
                stopForeground(true)
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }

        val selected = ServerJsonHolder.server ?: activeServer ?: restoreServer()
        if (selected == null) {
            LogStore.add("No restorable VPN server selection")
            broadcastState(false, "no_server_selected")
            stopForeground(true)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        activeServer = selected
        if (manager != null) {
            if (!hasUsableInternet()) stopForNetworkLoss() else broadcastState(true)
            return START_STICKY
        }
        if (startupJob?.isActive == true) {
            broadcastState(false)
            return START_STICKY
        }

        stopping = false
        persistServer(selected)
        preferences.edit()
            .putBoolean(Constants.VPN_AUTO_RECONNECT, true)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, true)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, true)
            .putBoolean(Constants.USER_REQUESTED_DISCONNECT, false)
            .putString(Constants.LAST_SERVER_ID, selected.id)
            .commit()
        startForeground(7, notification())
        LogStore.add("VPN foreground service started for ${selected.name}")
        if (!hasUsableInternet()) {
            enterWaitingForNetwork()
            return START_NOT_STICKY
        }
        waitingForNetwork = false
        startupJob = serviceScope.launch { startEngine(selected, startId, reportFailure = true) }
        return START_STICKY
    }

    private fun persistServer(server: Server) {
        val saved = JSONObject()
            .put("id", server.id).put("name", server.name).put("category", server.category)
            .put("plan", server.plan).put("protocol", server.protocol)
            .put("outbound", server.outbound).put("enabled", server.enabled)
            .put("country_code", server.countryCode).put("flag", server.flag).put("flag_url", server.flagUrl)
        preferences.edit().putString(Constants.LAST_SERVER_ID, server.id)
            .putString(Constants.LAST_CONNECTED_SERVER_ID, server.id)
            .putString(Constants.LAST_CONNECTED_SERVER_JSON, saved.toString()).commit()
    }

    private fun hasReconnectIntent(): Boolean =
        preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false) &&
            !preferences.getBoolean(Constants.USER_REQUESTED_DISCONNECT, false) &&
            (preferences.getBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, false) ||
                preferences.getBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, false) ||
                !preferences.contains(Constants.WAS_CONNECTED_BEFORE_KILL) && !preferences.contains(Constants.WAS_CONNECTED_BEFORE_LOSS))

    private fun restoreServer(): Server? = runCatching {
        val raw = preferences.getString(Constants.LAST_CONNECTED_SERVER_JSON, null) ?: return null
        val saved = JSONObject(raw)
        Server.fromJson(saved)
    }.getOrNull()

    private fun clearReconnectPreference() {
        preferences.edit()
            .putBoolean(Constants.VPN_AUTO_RECONNECT, false)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, false)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, false)
            .putBoolean(Constants.USER_REQUESTED_DISCONNECT, true)
            .remove(Constants.NETWORK_LOST_AT_MS)
            .remove(Constants.VPN_LAST_NETWORK_HANDLE)
            .remove(Constants.VPN_SESSION_STARTED_AT_MS)
            .commit()
    }

    private fun disconnectNow(startId: Int) {
        stopping = true
        clearReconnectPreference()
        startupJob?.cancel(); startupJob = null
        healthJob?.cancel(); healthJob = null
        manager?.stop(); manager = null
        activeServer = null
        waitingForNetwork = false
        ServerJsonHolder.server = null
        broadcastState(false)
        stopForeground(true)
        stopSelfResult(startId)
        stopSelf()
        serviceScope.cancel()
        LogStore.add("VPN disconnected by user")
    }

    private suspend fun startEngine(selected: Server, startId: Int, reportFailure: Boolean): Boolean {
        var candidate: SingBoxManager? = null
        return try {
            candidate = SingBoxManager(this, this) { handleEngineStopped() }
            candidate.start(selected.outbound)
            check(candidate.isRunning()) { "libbox service stopped during startup" }
            check(verifyTunnelTraffic()) { "VPN tunnel traffic check failed" }
            if (!currentCoroutineContext().isActive || stopping) {
                candidate.stop(); false
            } else {
                manager = candidate
                waitingForNetwork = false
                if (preferences.getLong(Constants.VPN_SESSION_STARTED_AT_MS, 0L) <= 0L) {
                    preferences.edit().putLong(Constants.VPN_SESSION_STARTED_AT_MS, System.currentTimeMillis()).commit()
                }
                preferences.edit().remove(Constants.NETWORK_LOST_AT_MS)
                    .putString(Constants.VPN_LAST_NETWORK_HANDLE, connectivity.activeNetwork?.toString().orEmpty())
                    .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, true)
                    .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, true).commit()
                broadcastState(true)
                LogStore.add("VPN tunnel connected: ${selected.name}")
                startHealthMonitor()
                true
            }
        } catch (cancelled: CancellationException) {
            candidate?.stop()
            if (reportFailure && !stopping) enterWaitingForNetwork()
            throw cancelled
        } catch (error: Throwable) {
            manager = null
            candidate?.stop()
            val errorKey = if (selected.isVip) "vip_server_start_failed" else "vpn_start_failed"
            LogStore.add("${if (selected.isVip) "VIP " else ""}VPN startup failed [${error.javaClass.simpleName}]")
            if (!stopping && reportFailure) {
                if (!hasUsableInternet()) enterWaitingForNetwork()
                else {
                    broadcastState(false, errorKey)
                }
            }
            false
        }
    }

    private fun handleEngineStopped() {
        if (stopping || manager == null && startupJob?.isActive == true) return
        healthJob?.cancel(); healthJob = null
        manager = null
        if (!hasUsableInternet()) {
            enterWaitingForNetwork()
        } else {
            broadcastState(false, if (activeServer?.isVip == true) "vip_server_start_failed" else "vpn_start_failed")
            LogStore.add("VPN engine stopped; no automatic reconnect was started")
        }
    }

    private fun enterWaitingForNetwork() {
        waitingForNetwork = true
        broadcastState(false)
        LogStore.add("Network unavailable; selected server and saved VPN profile are preserved")
        startForeground(7, notification())
    }

    private fun stopForNetworkLoss() {
        preferences.edit()
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, true)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, true)
            .putString(Constants.LAST_SERVER_ID, activeServer?.id ?: preferences.getString(Constants.LAST_SERVER_ID, ""))
            .commit()
        healthJob?.cancel(); healthJob = null
        if (manager != null) {
            waitingForNetwork = true
            broadcastState(true)
            LogStore.add("Network unavailable; retaining the running VPN manager and server selection")
            startForeground(7, notification())
        } else {
            enterWaitingForNetwork()
        }
    }

    private fun hasUsableInternet(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onDestroy() {
        val shouldRestore = hasReconnectIntent()
        if (shouldRestore) preferences.edit().putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, true).commit()
        stopping = true
        startupJob?.cancel(); startupJob = null
        healthJob?.cancel(); healthJob = null
        manager?.stop(); manager = null
        activeServer = null
        ServerJsonHolder.server = null
        broadcastState(false)
        stopForeground(true)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onRevoke() {
        clearReconnectPreference()
        broadcastState(false)
        stopForeground(true)
        stopSelf()
        super.onRevoke()
    }

    private fun broadcastState(isConnected: Boolean, error: String? = null, reconnecting: Boolean = false) {
        sendBroadcast(Intent(Constants.ACTION_VPN_STATE).setPackage(packageName)
            .putExtra(Constants.EXTRA_VPN_CONNECTED, isConnected)
            .putExtra(Constants.EXTRA_VPN_ERROR, error ?: "")
            .putExtra(Constants.EXTRA_VPN_RECONNECTING, reconnecting))
    }

    private fun notification(): Notification {
        val language = getSharedPreferences(Constants.PREFS, MODE_PRIVATE).getString(Constants.LANGUAGE, "my") ?: "my"
        return NotificationCompat.Builder(this, Constants.NOTIFICATION_CHANNEL)
            .setContentTitle("A4 VPN")
            .setContentText(AppStrings.text(if (waitingForNetwork) "vpn_saved_offline" else "notification_connecting", language))
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private suspend fun verifyTunnelTraffic(): Boolean {
        for (endpoint in listOf("https://www.gstatic.com/generate_204", "https://cp.cloudflare.com/")) {
            if (!currentCoroutineContext().isActive || stopping) return false
            val connection = runCatching { URL(endpoint).openConnection() as HttpURLConnection }.getOrNull() ?: continue
            try {
                connection.requestMethod = "GET"; connection.instanceFollowRedirects = true; connection.useCaches = false
                connection.connectTimeout = 8_000; connection.readTimeout = 8_000
                connection.setRequestProperty("Cache-Control", "no-cache")
                if (connection.responseCode in 100..599) return true
            } catch (_: Throwable) { } finally { connection.disconnect() }
        }
        return false
    }

    private fun startHealthMonitor() {
        healthJob?.cancel()
        healthJob = serviceScope.launch {
            while (isActive && !stopping) {
                delay(30_000)
                if (!isActive || stopping) break
                if (!hasUsableInternet()) { stopForNetworkLoss(); break }
            }
        }
    }

    private fun Server.hostLabel(): String = outbound.optString("server", "Unknown")

    object ServerJsonHolder { @Volatile var server: Server? = null }
}
