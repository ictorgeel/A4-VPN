package com.a4vpn.app.vpn

import android.app.Notification
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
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
import java.util.concurrent.atomic.AtomicBoolean

class A4VpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preferences by lazy { getSharedPreferences(Constants.PREFS, MODE_PRIVATE) }
    private val connectivity by lazy { getSystemService(ConnectivityManager::class.java) }
    private var startupJob: Job? = null
    private var healthJob: Job? = null
    private var networkRetryJob: Job? = null
    private var networkLossJob: Job? = null
    private var reconnectTimeoutJob: Job? = null
    @Volatile private var manager: SingBoxManager? = null
    @Volatile private var activeServer: Server? = null
    @Volatile private var stopping = false
    @Volatile private var reconnectScheduled = false
    @Volatile private var waitingForNetwork = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var callbackThread: HandlerThread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == Constants.ACTION_DISCONNECT) {
            disconnectNow(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == Constants.ACTION_REFRESH_NOTIFICATION) {
            if (manager != null || startupJob?.isActive == true || waitingForNetwork) startForeground(7, notification())
            else stopSelf(startId)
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
        if (startupJob?.isActive == true || manager != null) return START_STICKY
        stopping = false
        activeServer = selected
        persistServer(selected)
        preferences.edit().putBoolean(Constants.VPN_AUTO_RECONNECT, true).apply()
        registerNetworkCallback()
        startForeground(7, notification())
        LogStore.add("VPN foreground service started for ${selected.name}")
        if (!hasUsableInternet()) {
            enterWaitingForNetwork()
            return START_STICKY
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
        preferences.edit().putString(Constants.LAST_CONNECTED_SERVER_ID, server.id)
            .putString(Constants.LAST_CONNECTED_SERVER_JSON, saved.toString()).apply()
    }

    private fun restoreServer(): Server? = runCatching {
        val raw = preferences.getString(Constants.LAST_CONNECTED_SERVER_JSON, null) ?: return null
        val saved = JSONObject(raw)
        Server.fromJson(saved)
    }.getOrNull()

    private fun clearReconnectPreference() {
        preferences.edit().putBoolean(Constants.VPN_AUTO_RECONNECT, false).apply()
    }

    private fun disconnectNow(startId: Int) {
        stopping = true
        clearReconnectPreference()
        networkRetryJob?.cancel(); networkRetryJob = null
        networkLossJob?.cancel(); networkLossJob = null
        reconnectTimeoutJob?.cancel(); reconnectTimeoutJob = null
        unregisterNetworkCallback()
        reconnectScheduled = false
        startupJob?.cancel(); startupJob = null
        healthJob?.cancel(); healthJob = null
        manager?.stop(); manager = null
        activeServer = null
        waitingForNetwork = false
        ServerJsonHolder.server = null
        preferences.edit().remove(Constants.LAST_CONNECTED_SERVER_ID).remove(Constants.LAST_CONNECTED_SERVER_JSON).apply()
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
                reconnectTimeoutJob?.cancel(); reconnectTimeoutJob = null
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
            LogStore.add("VPN startup failed: ${error.javaClass.simpleName}")
            if (!stopping && reportFailure) {
                if (!hasUsableInternet()) enterWaitingForNetwork()
                else {
                    broadcastState(false, "vpn_start_failed")
                    scheduleRetry(selected)
                }
            }
            false
        }
    }

    private fun handleEngineStopped() {
        if (stopping || reconnectScheduled) return
        if (manager == null && startupJob?.isActive == true) return
        healthJob?.cancel(); healthJob = null
        manager = null
        val selected = activeServer ?: restoreServer() ?: return
        activeServer = selected
        if (!hasUsableInternet()) {
            enterWaitingForNetwork()
            return
        }
        scheduleRetry(selected)
    }

    private fun scheduleRetry(server: Server) {
        if (stopping || reconnectScheduled) return
        startReconnectTimeout()
        reconnectScheduled = true
        networkRetryJob?.cancel()
        networkRetryJob = serviceScope.launch {
            try {
                repeat(MAX_RECONNECT_ATTEMPTS) { attempt ->
                    delay(if (attempt == 0) RETRY_DEBOUNCE_MS else 1_500L)
                    if (stopping) return@launch
                    if (!hasUsableInternet()) {
                        enterWaitingForNetwork()
                        return@launch
                    }
                    waitingForNetwork = false
                    broadcastState(false, null, reconnecting = true)
                    LogStore.add("VPN reconnect attempt ${attempt + 1}/$MAX_RECONNECT_ATTEMPTS")
                    if (startEngine(server, 0, reportFailure = false)) return@launch
                }
                if (!stopping && !hasUsableInternet()) enterWaitingForNetwork()
                else if (!stopping) broadcastState(false, "vpn_start_failed")
            } finally {
                reconnectScheduled = false
            }
        }
    }

    private fun enterWaitingForNetwork() {
        waitingForNetwork = true
        startReconnectTimeout()
        broadcastState(false, "waiting_for_network", reconnecting = true)
        LogStore.add("Waiting for internet; VPN selection is preserved for automatic reconnect")
        startForeground(7, notification())
    }

    private fun startReconnectTimeout() {
        if (reconnectTimeoutJob?.isActive == true) return
        reconnectTimeoutJob = serviceScope.launch {
            delay(RECONNECT_STATUS_TIMEOUT_MS)
            if (!stopping && manager == null && preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false)) {
                // Leave the service and callback alive for automatic recovery, but stop
                // presenting an indefinite spinner; the user can see the error and retry.
                broadcastState(false, "reconnect_timed_out", reconnecting = false)
                LogStore.add("Automatic reconnect continues in background after UI timeout")
            }
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val thread = HandlerThread("A4-service-network").apply { start() }.also { callbackThread = it }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (stopping || !preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false)) return
                networkLossJob?.cancel(); networkLossJob = null
                // Bind the VPN to the newly available physical network immediately;
                // only restart libbox after the default route has settled.
                runCatching { setUnderlyingNetworks(arrayOf(network)) }
                networkRetryJob?.cancel()
                networkRetryJob = serviceScope.launch {
                    delay(RETRY_DEBOUNCE_MS)
                    val current = connectivity.activeNetwork
                    if (!stopping && current == network && hasUsableInternet()) {
                        runCatching { setUnderlyingNetworks(arrayOf(network)) }
                        val server = activeServer ?: restoreServer() ?: return@launch
                        if (manager == null && startupJob?.isActive != true && !reconnectScheduled) {
                            activeServer = server
                            waitingForNetwork = false
                            broadcastState(false, null, reconnecting = true)
                            reconnectScheduled = true
                            try {
                                startEngine(server, 0, reportFailure = false)
                            } finally {
                                reconnectScheduled = false
                                if (manager == null && !stopping) startReconnectTimeout()
                            }
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                if (stopping || !preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false)) return
                networkRetryJob?.cancel(); networkRetryJob = null
                networkLossJob?.cancel()
                networkLossJob = serviceScope.launch {
                    delay(NETWORK_LOSS_DEBOUNCE_MS)
                    val current = connectivity.activeNetwork
                    if (!stopping && current != null && hasUsableInternet()) {
                        runCatching { setUnderlyingNetworks(arrayOf(current)) }
                        return@launch
                    }
                    runCatching { setUnderlyingNetworks(null) }
                    healthJob?.cancel(); healthJob = null
                    val previousManager = manager
                    manager = null
                    previousManager?.stop()
                    enterWaitingForNetwork()
                }
            }
        }
        networkCallback = callback
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) connectivity.registerDefaultNetworkCallback(callback, Handler(thread.looper))
            else connectivity.registerDefaultNetworkCallback(callback)
        }
            .onFailure { networkCallback = null; thread.quitSafely(); callbackThread = null; LogStore.add("Could not register network recovery callback") }
    }

    private fun unregisterNetworkCallback() {
        networkCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        networkCallback = null
        networkLossJob?.cancel(); networkLossJob = null
        callbackThread?.quitSafely(); callbackThread = null
    }

    private fun hasUsableInternet(): Boolean {
        val network = connectivity.activeNetwork ?: return false
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun onDestroy() {
        val shouldRestore = preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false)
        stopping = true
        startupJob?.cancel(); startupJob = null
        healthJob?.cancel(); healthJob = null
        networkRetryJob?.cancel(); networkRetryJob = null
        reconnectTimeoutJob?.cancel(); reconnectTimeoutJob = null
        unregisterNetworkCallback()
        manager?.stop(); manager = null
        activeServer = null
        ServerJsonHolder.server = null
        if (shouldRestore) {
            broadcastState(false, "waiting_for_network", reconnecting = true)
            LogStore.add("VPN service stopped; saved connection will be restored by Android")
        } else broadcastState(false)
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
            .setContentText(AppStrings.text(if (waitingForNetwork) "waiting_for_network" else "notification_connecting", language))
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
                if (!hasUsableInternet()) { enterWaitingForNetwork(); manager?.stop(); manager = null; break }
                if (!verifyTunnelTraffic()) { manager?.stop(); manager = null; handleEngineStopped(); break }
            }
        }
    }

    private fun Server.hostLabel(): String = outbound.optString("server", "Unknown")

    companion object {
        private const val MAX_RECONNECT_ATTEMPTS = 5
        private const val RETRY_DEBOUNCE_MS = 1_500L
        private const val NETWORK_LOSS_DEBOUNCE_MS = 2_000L
        private const val RECONNECT_STATUS_TIMEOUT_MS = 45_000L
    }

    object ServerJsonHolder { @Volatile var server: Server? = null }
}
