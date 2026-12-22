package com.a4vpn.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.net.VpnService
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.a4vpn.app.data.ServerRepository
import com.a4vpn.app.data.VipEntitlementRepository
import com.a4vpn.app.model.Server
import com.a4vpn.app.ui.UiMessage
import com.a4vpn.app.vpn.A4VpnService
import com.a4vpn.app.vpn.LogStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = ServerRepository(app)
    private val vipRepository = VipEntitlementRepository(app)
    private val preferences = app.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    val servers = MutableStateFlow<List<Server>>(emptyList())
    val selected = MutableStateFlow<Server?>(null)
    val connected = MutableStateFlow(false)
    val connecting = MutableStateFlow(false)
    val reconnecting = MutableStateFlow(false)
    val connectedServerName = MutableStateFlow<String?>(null)
    val connectionError = MutableStateFlow<UiMessage?>(null)
    val darkTheme = MutableStateFlow(preferences.getBoolean(Constants.DARK_THEME, false))
    val language = MutableStateFlow(preferences.getString(Constants.LANGUAGE, "my").orEmpty().takeIf { it == "en" || it == "my" } ?: "my")
    val showServers = MutableStateFlow(false)
    val logs = LogStore.lines
    val duration = MutableStateFlow("00:00:00")
    val speed = MutableStateFlow("—")
    val downloadSpeed = MutableStateFlow("—")
    val uploadSpeed = MutableStateFlow("—")
    val downloaded = MutableStateFlow("—")
    val uploaded = MutableStateFlow("—")
    val refreshing = MutableStateFlow(false)
    val catalogMessage = MutableStateFlow<UiMessage?>(null)
    val catalogSource = MutableStateFlow(ServerRepository.Source.FALLBACK)
    val catalogFetchedAt = MutableStateFlow(0L)
    val pingByServerId = MutableStateFlow<Map<String, Long?>>(emptyMap())
    val githubToken = MutableStateFlow(preferences.getString(Constants.GITHUB_API_TOKEN_PREF, "").orEmpty())
    private val cachedVipExpiryMs = preferences.getLong("vip_expiry_ms", 0L)
    private val cachedVipWasActive = preferences.getBoolean("vip_verified_active", false)
    val vipActive = MutableStateFlow(cachedVipWasActive && cachedVipExpiryMs > System.currentTimeMillis())
    val vipExpiresAt = MutableStateFlow(preferences.getString("vip_expiry_iso", null).takeIf { vipActive.value })
    val vipChecking = MutableStateFlow(false)
    val vipMessage = MutableStateFlow(UiMessage(if (vipActive.value) "vip_active" else "vip_inactive"))

    private var startedAt = preferences.getLong(Constants.VPN_SESSION_STARTED_AT_MS, 0L)
    private var pingJob: Job? = null
    private val vpnStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Constants.ACTION_VPN_STATE) {
                connected.value = intent.getBooleanExtra(Constants.EXTRA_VPN_CONNECTED, false)
                reconnecting.value = intent.getBooleanExtra(Constants.EXTRA_VPN_RECONNECTING, false)
                connecting.value = reconnecting.value
                connectedServerName.value = if (connected.value) selected.value?.name else null
                val errorKey = intent.getStringExtra(Constants.EXTRA_VPN_ERROR).orEmpty()
                connectionError.value = errorKey.takeIf { it.isNotBlank() }?.let { UiMessage(it) }
                if (connected.value) {
                    val savedStart = preferences.getLong(Constants.VPN_SESSION_STARTED_AT_MS, 0L)
                    startedAt = savedStart.takeIf { it > 0L } ?: System.currentTimeMillis()
                    preferences.edit().putLong(Constants.VPN_SESSION_STARTED_AT_MS, startedAt).apply()
                    downloadSpeed.value = "0 B/s"
                    uploadSpeed.value = "0 B/s"
                }
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            app,
            vpnStateReceiver,
            IntentFilter(Constants.ACTION_VPN_STATE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        vipMessage.value = if (vipActive.value) UiMessage("vip_active_until", listOf(vipExpiresAt.value.orEmpty())) else UiMessage("vip_inactive")
        val persistedId = preferences.getString(Constants.LAST_SERVER_ID, null)
            ?: preferences.getString(Constants.LAST_CONNECTED_SERVER_ID, null)
            ?: preferences.getString(Constants.SELECTED_SERVER, null)
        if (persistedId != null) selected.value = servers.value.firstOrNull { it.id == persistedId }
        if (hasPersistedReconnectIntent()) requestServiceStateSync()
        refresh(force = false)
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                refreshVipStatus()
            }
        }
        viewModelScope.launch {
            var lastRx = 0L
            var lastTx = 0L
            var sessionRx = -1L
            var sessionTx = -1L
            while (true) {
                if (connected.value || reconnecting.value) {
                    val now = System.currentTimeMillis()
                    if (startedAt <= 0L) startedAt = preferences.getLong(Constants.VPN_SESSION_STARTED_AT_MS, now)
                    val seconds = ((now - startedAt) / 1000).coerceAtLeast(0L)
                    duration.value = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
                }
                if (connected.value) {
                    val rx = TrafficStats.getTotalRxBytes()
                    val tx = TrafficStats.getTotalTxBytes()
                    if (rx >= 0 && tx >= 0) {
                        if (sessionRx < 0 || sessionTx < 0) {
                            sessionRx = rx
                            sessionTx = tx
                        }
                        if (lastRx > 0 && lastTx > 0) {
                            val rxRate = formatBytes((rx - lastRx).coerceAtLeast(0))
                            val txRate = formatBytes((tx - lastTx).coerceAtLeast(0))
                            downloadSpeed.value = "$rxRate/s"
                            uploadSpeed.value = "$txRate/s"
                            speed.value = "$rxRate/s · $txRate/s"
                        }
                        downloaded.value = formatBytes((rx - sessionRx).coerceAtLeast(0))
                        uploaded.value = formatBytes((tx - sessionTx).coerceAtLeast(0))
                    }
                    lastRx = rx
                    lastTx = tx
                } else {
                    if (!reconnecting.value) duration.value = "00:00:00"
                    speed.value = "—"
                    downloadSpeed.value = "—"
                    uploadSpeed.value = "—"
                    downloaded.value = "—"
                    uploaded.value = "—"
                    lastRx = 0L
                    lastTx = 0L
                    sessionRx = -1L
                    sessionTx = -1L
                }
                delay(1000)
            }
        }
    }

    fun refresh(force: Boolean = true) {
        refreshVipStatus()
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            catalogMessage.value = null
            runCatching { repository.load(force) }
                .onSuccess { catalog ->
                    val previousSelectionId = selected.value?.id
                        ?: preferences.getString(Constants.LAST_SERVER_ID, null)
                        ?: preferences.getString(Constants.LAST_CONNECTED_SERVER_ID, null)
                        ?: preferences.getString(Constants.SELECTED_SERVER, null)
                    servers.value = catalog.servers
                    catalogSource.value = catalog.source
                    catalogFetchedAt.value = catalog.fetchedAt
                    catalogMessage.value = when {
                        catalog.warning != null -> UiMessage(catalog.warning)
                        catalog.source == ServerRepository.Source.REMOTE -> UiMessage("server_list_updated")
                        catalog.source == ServerRepository.Source.CACHE -> UiMessage("server_list_saved")
                        else -> UiMessage("server_list_default")
                    }
                    probePings(catalog.servers)
                    // Replace the selected object too. Keeping the old object here
                    // would make a refreshed server with the same ID reconnect with
                    // stale host, port, UUID, or protocol fields.
                    val replacementSelection = previousSelectionId?.let { id -> servers.value.firstOrNull { it.id == id } }
                    val selectionWasRemoved = previousSelectionId != null && replacementSelection == null
                    if (selectionWasRemoved) {
                        selected.value = null
                        if (connected.value) {
                            getApplication<Application>().startService(
                                Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_DISCONNECT),
                            )
                            connected.value = false
                            connectionError.value = UiMessage("server_removed_disconnected")
                        }
                    } else if (replacementSelection != null) {
                        selected.value = if (replacementSelection.isVip && !vipActive.value) {
                            servers.value.firstOrNull { !it.isVip && it.enabled && it.connectable }
                        } else replacementSelection
                        if (selected.value?.id == replacementSelection.id) persistSelection(replacementSelection)
                    } else if (previousSelectionId == null) {
                        selected.value = servers.value.firstOrNull { !it.isVip && it.enabled && it.connectable }
                        selected.value?.let(::persistSelection)
                    }
                    val shouldRestore = hasPersistedReconnectIntent()
                    if (shouldRestore && selected.value != null && !connected.value) {
                        A4VpnService.ServerJsonHolder.server = selected.value
                        requestServiceStateSync()
                    }
                }
                .onFailure {
                    catalogMessage.value = UiMessage("server_list_read_failed")
                }
            refreshing.value = false
        }
    }

    private fun probePings(items: List<Server>) {
        pingJob?.cancel()
        pingByServerId.value = emptyMap()
        pingJob = viewModelScope.launch {
            val semaphore = Semaphore(4)
            val measured = coroutineScope {
                items.map { server ->
                    async {
                        server.id to semaphore.withPermit { measureTcpHandshake(server) }
                    }
                }.awaitAll()
            }
            pingByServerId.value = measured.toMap()
        }
    }

    private suspend fun measureTcpHandshake(server: Server): Long? = withContext(Dispatchers.IO) {
        val host = server.outbound.optString("server").trim()
        val port = server.outbound.optInt("server_port", 0)
        if (host.isBlank() || port !in 1..65535) return@withContext null
        runCatching {
            val start = System.nanoTime()
            Socket().use { it.connect(InetSocketAddress(host, port), 1_500) }
            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        }.getOrNull()
    }

    fun refreshVipStatus() {
        if (vipChecking.value) return
        vipChecking.value = true
        viewModelScope.launch {
            runCatching { checkIn() }
                .onSuccess { status ->
                    vipActive.value = status.active
                    vipExpiresAt.value = status.expiresAt
                    val expiryMs = status.expiresAt?.let { value -> runCatching {
                        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(value)?.time
                    }.getOrNull() } ?: 0L
                    preferences.edit().putBoolean("vip_verified_active", status.active && expiryMs > System.currentTimeMillis())
                        .putLong("vip_expiry_ms", expiryMs).putString("vip_expiry_iso", status.expiresAt).apply()
                    if (!status.active && selected.value?.isVip == true) selected.value = null
                    vipMessage.value = if (status.active) UiMessage("vip_active_until", listOf(status.expiresAt.orEmpty())) else UiMessage("vip_inactive")
                }
                .onFailure {
                    val stillCached = preferences.getBoolean("vip_verified_active", false) && preferences.getLong("vip_expiry_ms", 0L) > System.currentTimeMillis()
                    vipActive.value = stillCached
                    vipExpiresAt.value = if (stillCached) preferences.getString("vip_expiry_iso", null) else null
                    if (!stillCached && selected.value?.isVip == true) selected.value = null
                    vipMessage.value = if (stillCached) UiMessage("vip_active_until", listOf(vipExpiresAt.value.orEmpty())) else UiMessage("vip_check_failed")
                }
            vipChecking.value = false
        }
    }

    private suspend fun checkIn() = vipRepository.check(
        selectedServerId = selected.value?.id,
        selectedServerName = selected.value?.name,
        connectedServerId = if (connected.value) selected.value?.id else null,
        connectedServerName = if (connected.value) connectedServerName.value ?: selected.value?.name else null,
        isConnected = connected.value,
    )

    fun selectServer(server: Server) {
        if (connecting.value || connected.value || preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false)) {
            connectionError.value = UiMessage(
                if (preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false) && !connected.value) "recovery_in_progress"
                else "disconnect_before_switching",
            )
            return
        }
        if (server.isVip && !vipActive.value) {
            connectionError.value = UiMessage(if (vipChecking.value) "vip_check_wait" else "vip_expired_select")
            return
        }
        if (!server.enabled || !server.connectable) {
            connectionError.value = UiMessage(server.validationError ?: "server_unavailable")
            return
        }
        selected.value = server
        persistSelection(server)
        connectionError.value = null
    }

    fun toggle() {
        if (reconnecting.value && !connected.value) {
            connecting.value = false
            reconnecting.value = false
            connectionError.value = null
            preferences.edit().putBoolean(Constants.VPN_AUTO_RECONNECT, false)
                .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, false)
                .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, false)
                .putBoolean(Constants.USER_REQUESTED_DISCONNECT, true)
                .remove(Constants.NETWORK_LOST_AT_MS).remove(Constants.VPN_SESSION_STARTED_AT_MS)
                .remove(Constants.LAST_SERVER_ID).remove(Constants.LAST_CONNECTED_SERVER_ID)
                .remove(Constants.LAST_CONNECTED_SERVER_JSON).apply()
            getApplication<Application>().startService(
                Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_DISCONNECT),
            )
            return
        }
        val server = selected.value ?: run {
            connectionError.value = UiMessage("no_server_selected")
            return
        }
        if (connected.value) {
            connecting.value = false
            reconnecting.value = false
            connectedServerName.value = null
            preferences.edit().putBoolean(Constants.VPN_AUTO_RECONNECT, false)
                .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, false)
                .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, false)
                .putBoolean(Constants.USER_REQUESTED_DISCONNECT, true)
                .remove(Constants.NETWORK_LOST_AT_MS).remove(Constants.VPN_SESSION_STARTED_AT_MS)
                .remove(Constants.LAST_SERVER_ID).remove(Constants.LAST_CONNECTED_SERVER_ID)
                .remove(Constants.LAST_CONNECTED_SERVER_JSON).apply()
            getApplication<Application>().startService(
                Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_DISCONNECT),
            )
            connected.value = false
        } else {
            if (connecting.value) return
            connectionError.value = null
            if (server.isVip) {
                connecting.value = true
                viewModelScope.launch {
                    runCatching { checkIn() }
                        .onSuccess { status ->
                            vipActive.value = status.active
                            vipExpiresAt.value = status.expiresAt
                            if (!status.active) {
                                connecting.value = false
                                if (selected.value?.isVip == true) selected.value = null
                                connectionError.value = UiMessage("vip_expired")
                            } else startServer(server)
                        }
                        .onFailure {
                            connecting.value = false
                            vipActive.value = false
                            connectionError.value = UiMessage("vip_check_failed")
                        }
                }
            } else startServer(server)
        }
    }

    private fun startServer(server: Server) {
        if (!server.enabled || !server.connectable) {
            connecting.value = false
            connectionError.value = UiMessage(server.validationError ?: "server_config_incomplete")
            return
        }
        connecting.value = true
        reconnecting.value = false
        preferences.edit().putBoolean(Constants.VPN_AUTO_RECONNECT, true)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, true)
            .putBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, true)
            .putBoolean(Constants.USER_REQUESTED_DISCONNECT, false)
            .putString(Constants.LAST_SERVER_ID, server.id)
            .putString(Constants.LAST_CONNECTED_SERVER_ID, server.id)
            .putString(Constants.SELECTED_SERVER, server.id).commit()
        A4VpnService.ServerJsonHolder.server = server
        runCatching { ContextCompat.startForegroundService(getApplication(), Intent(getApplication(), A4VpnService::class.java)) }
            .onFailure {
                connecting.value = false
                connectionError.value = UiMessage("service_start_failed")
            }
    }

    fun prepare(): Intent? = VpnService.prepare(getApplication())

    private fun persistSelection(server: Server) {
        preferences.edit().putString(Constants.SELECTED_SERVER, server.id).apply()
    }

    private fun hasPersistedReconnectIntent(): Boolean =
        preferences.getBoolean(Constants.VPN_AUTO_RECONNECT, false) &&
            !preferences.getBoolean(Constants.USER_REQUESTED_DISCONNECT, false) &&
            (preferences.getBoolean(Constants.WAS_CONNECTED_BEFORE_KILL, false) ||
                preferences.getBoolean(Constants.WAS_CONNECTED_BEFORE_LOSS, false) ||
                !preferences.contains(Constants.WAS_CONNECTED_BEFORE_KILL) && !preferences.contains(Constants.WAS_CONNECTED_BEFORE_LOSS))

    private fun requestServiceStateSync() {
        runCatching {
            ContextCompat.startForegroundService(
                getApplication(),
                Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_REFRESH_NOTIFICATION),
            )
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        darkTheme.value = enabled
        preferences.edit().putBoolean(Constants.DARK_THEME, enabled).apply()
    }

    fun setLanguage(value: String) {
        val cleaned = if (value == "en") "en" else "my"
        language.value = cleaned
        preferences.edit().putString(Constants.LANGUAGE, cleaned).apply()
        if (connected.value || connecting.value) {
            runCatching {
                ContextCompat.startForegroundService(
                    getApplication(),
                    Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_REFRESH_NOTIFICATION),
                )
            }
        }
    }

    fun setGithubToken(token: String) {
        val cleaned = token.trim()
        githubToken.value = cleaned
        preferences.edit().putString(Constants.GITHUB_API_TOKEN_PREF, cleaned).apply()
    }

    override fun onCleared() {
        pingJob?.cancel()
        getApplication<Application>().unregisterReceiver(vpnStateReceiver)
        super.onCleared()
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024 * 1024 -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }
}
