package com.a4vpn.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.net.VpnService
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.a4vpn.app.data.ServerRepository
import com.a4vpn.app.data.VipEntitlement
import com.a4vpn.app.data.VipStatusRepository
import com.a4vpn.app.model.Server
import com.a4vpn.app.vpn.A4VpnService
import com.a4vpn.app.vpn.LogStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = ServerRepository(app)
    private val vipRepository = VipStatusRepository(app)
    private val preferences = app.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    val servers = MutableStateFlow<List<Server>>(emptyList())
    val selected = MutableStateFlow<Server?>(null)
    val serverTab = MutableStateFlow(preferences.getInt(Constants.SERVER_ACTIVE_TAB, 0).coerceIn(0, 1))
    val connectedServer = MutableStateFlow<Server?>(null)
    val connected = MutableStateFlow(false)
    val connecting = MutableStateFlow(false)
    val connectionError = MutableStateFlow<String?>(null)
    val darkTheme = MutableStateFlow(preferences.getBoolean(Constants.DARK_THEME, true))
    val language = MutableStateFlow(preferences.getString(Constants.LANGUAGE, "my").orEmpty().takeIf { it == "en" || it == "my" } ?: "my")
    val showServers = MutableStateFlow(false)
    val logs = LogStore.lines
    val duration = MutableStateFlow("00:00:00")
    val speed = MutableStateFlow("ဒေါင်းလုပ် —    အပ်လုဒ် —")
    val downloadSpeed = MutableStateFlow("—")
    val uploadSpeed = MutableStateFlow("—")
    val downloaded = MutableStateFlow("—")
    val uploaded = MutableStateFlow("—")
    val refreshing = MutableStateFlow(false)
    val catalogMessage = MutableStateFlow<String?>(null)
    val catalogSource = MutableStateFlow(ServerRepository.Source.FALLBACK)
    val catalogFetchedAt = MutableStateFlow(0L)
    val githubToken = MutableStateFlow(preferences.getString(Constants.GITHUB_API_TOKEN_PREF, "").orEmpty())
    val vipActive = MutableStateFlow(false)
    val vipExpiresAt = MutableStateFlow("")
    val vipChecking = MutableStateFlow(false)
    val vipFromCache = MutableStateFlow(false)
    val vipStatusMessage = MutableStateFlow("vip_not_checked")
    val vipCheckDetail = MutableStateFlow<String?>(null)

    private var startedAt = 0L
    private var verifiedVipDenialPending = false
    private val vpnStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Constants.ACTION_VPN_STATE) {
                connected.value = intent.getBooleanExtra(Constants.EXTRA_VPN_CONNECTED, false)
                connecting.value = false
                connectionError.value = intent.getStringExtra(Constants.EXTRA_VPN_ERROR).orEmpty().ifBlank { null }
                if (connected.value) {
                    connectedServer.value = A4VpnService.ServerJsonHolder.server ?: selected.value
                    startedAt = System.currentTimeMillis()
                    downloadSpeed.value = "0 B/s"
                    uploadSpeed.value = "0 B/s"
                } else {
                    connectedServer.value = null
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
        vipRepository.activeCachedStatus(currentDeviceId())?.let(::applyVipStatus)
        refresh(force = false)
        checkVipStatus(manual = false)
        viewModelScope.launch {
            var lastRx = 0L
            var lastTx = 0L
            var sessionRx = -1L
            var sessionTx = -1L
            while (true) {
                if (connected.value) {
                    val now = System.currentTimeMillis()
                    val seconds = (now - startedAt) / 1000
                    duration.value = String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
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
                            speed.value = "Д таталт $rxRate/s    ↑ илгээлт $txRate/s"
                        }
                        downloaded.value = formatBytes((rx - sessionRx).coerceAtLeast(0))
                        uploaded.value = formatBytes((tx - sessionTx).coerceAtLeast(0))
                    }
                    lastRx = rx
                    lastTx = tx
                } else {
                    duration.value = "00:00:00"
                    speed.value = "ဒေါင်းလုပ် —    အပ်လုဒ် —"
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
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            catalogMessage.value = null
            runCatching { repository.load(force) }
                .onSuccess { catalog ->
                    val previousSelection = selected.value
                    val savedSelectionId = preferences.getString(Constants.SELECTED_SERVER, "").orEmpty().trim()
                    val targetSelectionId = previousSelection?.id ?: savedSelectionId
                    val targetSelectionIsVip = previousSelection?.isVip
                        ?: preferences.getString(Constants.SELECTED_SERVER_TIER, "free").equals("vip", ignoreCase = true)
                    servers.value = catalog.servers
                    catalogSource.value = catalog.source
                    catalogFetchedAt.value = catalog.fetchedAt
                    catalogMessage.value = when {
                        catalog.warning != null && language.value == "en" -> "Could not refresh the server list. Showing ${if (catalog.source == ServerRepository.Source.CACHE) "the saved list" else "the default list"}."
                        catalog.warning != null -> catalog.warning
                        language.value == "en" -> when (catalog.source) {
                            ServerRepository.Source.REMOTE -> "Server list updated."
                            ServerRepository.Source.CACHE -> "Using the saved server list."
                            ServerRepository.Source.FALLBACK -> "Using the default server list."
                        }
                        else -> when (catalog.source) {
                            ServerRepository.Source.REMOTE -> "ဆာဗာစာရင်း အသစ်ရပါပြီ။"
                            ServerRepository.Source.CACHE -> "သိမ်းထားသော ဆာဗာစာရင်းကို အသုံးပြုနေပါသည်။"
                            ServerRepository.Source.FALLBACK -> "မူလ ဆာဗာစာရင်းကို အသုံးပြုနေပါသည်။"
                        }
                    }
                    // Restore the saved ID+tier instead of defaulting to catalog entry zero.
                    // A missing saved entry remains remembered so a later catalog refresh can restore it.
                    val replacementSelection = targetSelectionId.takeIf(String::isNotBlank)?.let { id ->
                        servers.value.firstOrNull { it.id == id && it.isVip == targetSelectionIsVip }
                    }
                    when {
                        verifiedVipDenialPending -> {
                            if (!fallbackToFreeServer()) selected.value = null
                        }
                        replacementSelection != null -> {
                            selected.value = replacementSelection
                            persistServerSelection(replacementSelection)
                        }
                        targetSelectionId.isBlank() -> {
                            val initialSelection = servers.value.firstOrNull()
                            selected.value = initialSelection
                            initialSelection?.let(::persistServerSelection)
                        }
                        else -> {
                            selected.value = null
                            if (previousSelection != null && connected.value) {
                                getApplication<Application>().startService(
                                    Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_DISCONNECT),
                                )
                                connected.value = false
                                connectionError.value = "ရွေးထားသော ဆာဗာကို စာရင်းမှ ဖယ်ရှားလိုက်ပါပြီ။ VPN ကို ဖြုတ်လိုက်ပါသည်။"
                            }
                        }
                    }
                }
        .onFailure { error -> catalogMessage.value = if (language.value == "en") "Could not read server list: ${error.message ?: "unknown error"}" else "ဆာဗာစာရင်း ဖတ်၍မရပါ။ ${error.message ?: "အမည်မသိအမှား"}" }
            refreshing.value = false
        }
    }

    fun toggle() {
        val server = selected.value ?: run {
            connectionError.value = "ချိတ်ဆက်ရန် ဆာဗာကို အရင်ရွေးချယ်ပါ။"
            return
        }
        if (connected.value) {
            connecting.value = false
            getApplication<Application>().startService(
                Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_DISCONNECT),
            )
            connected.value = false
        } else {
            if (server.isVip) {
                val cachedEntitlement = vipRepository.activeCachedStatus(currentDeviceId())
                if (cachedEntitlement == null) {
                    vipActive.value = false
                    vipFromCache.value = false
                    vipExpiresAt.value = ""
                    connectionError.value = if (language.value == "my") {
                        "VIP အသုံးပြုခွင့်ကို မစစ်ဆေးရသေးပါ။ VIP အခြေအနေကို စစ်ဆေးပြီး ပြန်ကြိုးစားပါ။"
                    } else {
                        "VIP access is not confirmed. Check VIP status, then try again."
                    }
                    checkVipStatus(manual = false)
                    return
                }
                applyVipStatus(cachedEntitlement)
            }
            if (connecting.value) return
            connectionError.value = null
            if (!server.enabled || !server.connectable) {
                connectionError.value = server.validationError ?: if (server.outbound.optString("type") == "dnstt") {
                    "DNSTT ချိတ်ဆက်ရန် dnstt-client/local SOCKS forwarding မပါဝင်သေးပါ။"
                } else {
                    "ဤဆာဗာ၏ ချိတ်ဆက်မှုအချက်အလက် မပြည့်စုံပါ။ Admin တွင် server, port, protocol fields များကို စစ်ဆေးပါ။"
                }
                return
            }
            connecting.value = true
            A4VpnService.ServerJsonHolder.server = server
            runCatching { ContextCompat.startForegroundService(getApplication(), Intent(getApplication(), A4VpnService::class.java)) }
                .onFailure { error ->
                    connecting.value = false
                    connectionError.value = error.message ?: "VPN service start failed"
                }
        }
    }

    fun prepare(): Intent? = VpnService.prepare(getApplication())

    fun selectServer(server: Server) {
        selected.value = server
        verifiedVipDenialPending = false
        persistServerSelection(server)
    }

    fun setServerTab(tab: Int) {
        val safeTab = tab.coerceIn(0, 1)
        serverTab.value = safeTab
        preferences.edit().putInt(Constants.SERVER_ACTIVE_TAB, safeTab).apply()
    }

    private fun persistServerSelection(server: Server) {
        preferences.edit()
            .putString(Constants.SELECTED_SERVER, server.id)
            .putString(Constants.SELECTED_SERVER_TIER, if (server.isVip) "vip" else "free")
            .apply()
    }

    private fun fallbackToFreeServer(): Boolean {
        val freeServer = servers.value.firstOrNull { !it.isVip && it.enabled && it.connectable }
            ?: servers.value.firstOrNull { !it.isVip }
            ?: return false
        verifiedVipDenialPending = false
        selectServer(freeServer)
        setServerTab(0)
        return true
    }

    fun setDarkTheme(enabled: Boolean) {
        darkTheme.value = enabled
        preferences.edit().putBoolean(Constants.DARK_THEME, enabled).apply()
    }

    fun setLanguage(value: String) {
        val cleaned = if (value == "en") "en" else "my"
        language.value = cleaned
        preferences.edit().putString(Constants.LANGUAGE, cleaned).apply()
    }

    fun setGithubToken(token: String) {
        val cleaned = token.trim()
        githubToken.value = cleaned
        preferences.edit().putString(Constants.GITHUB_API_TOKEN_PREF, cleaned).apply()
    }

    fun checkVipStatus(manual: Boolean = true) {
        val deviceId = currentDeviceId()
        if (deviceId.isBlank()) {
            vipActive.value = false
            vipStatusMessage.value = "vip_check_error"
            vipCheckDetail.value = "Android Device ID is unavailable"
            return
        }
        // A manual check discards stale or differently-cased device cache entries, but keeps
        // the same device's unexpired entitlement available if the network is unavailable.
        vipRepository.clearStaleCacheFor(deviceId)
        vipRepository.activeCachedStatus(deviceId)?.let(::applyVipStatus)
        if (vipChecking.value) return
        if (manual || !vipActive.value) vipStatusMessage.value = "vip_checking"
        vipCheckDetail.value = null
        vipChecking.value = true
        viewModelScope.launch {
            try {
                val result = vipRepository.fetchStatus(deviceId)
                vipRepository.cacheStatus(result)
                vipActive.value = result.active
                vipExpiresAt.value = result.expiresAt
                vipFromCache.value = false
                vipStatusMessage.value = when {
                    result.active -> "vip_active"
                    result.status == "not_found" -> "vip_not_found"
                    else -> "vip_inactive"
                }
                if (result.active) {
                    verifiedVipDenialPending = false
                    clearVipConnectionError()
                } else if (isExplicitVipDenial(result)) {
                    val savedTierIsVip = preferences.getString(Constants.SELECTED_SERVER_TIER, "free").equals("vip", ignoreCase = true)
                    if (selected.value?.isVip == true || (selected.value == null && savedTierIsVip)) {
                        verifiedVipDenialPending = true
                        fallbackToFreeServer()
                    }
                }
                vipCheckDetail.value = null
            } catch (error: Exception) {
                val cached = vipRepository.activeCachedStatus(deviceId)
                if (cached != null) {
                    applyVipStatus(cached)
                    vipStatusMessage.value = "vip_cached_check_failed"
                    vipCheckDetail.value = error.message
                } else {
                    vipActive.value = false
                    vipExpiresAt.value = ""
                    vipFromCache.value = false
                    vipStatusMessage.value = "vip_check_error"
                    vipCheckDetail.value = error.message
                }
            } finally {
                vipChecking.value = false
            }
        }
    }

    private fun currentDeviceId(): String = Settings.Secure.getString(
        getApplication<Application>().contentResolver,
        Settings.Secure.ANDROID_ID,
    ).orEmpty().trim().lowercase(Locale.ROOT)

    private fun isExplicitVipDenial(status: VipEntitlement): Boolean {
        if (status.active) return false
        val normalizedStatus = status.status.trim().lowercase(Locale.ROOT)
        return normalizedStatus in setOf("expired", "revoked", "not_found", "inactive") ||
            (status.expiresAtMillis > 0L && status.expiresAtMillis <= System.currentTimeMillis())
    }

    private fun applyVipStatus(status: VipEntitlement) {
        vipActive.value = status.active
        vipExpiresAt.value = status.expiresAt
        vipFromCache.value = status.fromCache
        vipStatusMessage.value = if (status.fromCache) "vip_active_cached" else "vip_active"
        if (status.active) clearVipConnectionError()
    }

    private fun clearVipConnectionError() {
        if (connectionError.value?.contains("VIP", ignoreCase = true) == true) {
            connectionError.value = null
        }
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(vpnStateReceiver)
        super.onCleared()
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        bytes < 1024L * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024))
        else -> String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024))
    }
}
