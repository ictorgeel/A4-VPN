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
import com.a4vpn.app.vpn.A4VpnService
import com.a4vpn.app.vpn.LogStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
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
    val connectedServerName = MutableStateFlow<String?>(null)
    val connectionError = MutableStateFlow<String?>(null)
    val darkTheme = MutableStateFlow(preferences.getBoolean(Constants.DARK_THEME, false))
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
    private val cachedVipExpiryMs = preferences.getLong("vip_expiry_ms", 0L)
    private val cachedVipWasActive = preferences.getBoolean("vip_verified_active", false)
    val vipActive = MutableStateFlow(cachedVipWasActive && cachedVipExpiryMs > System.currentTimeMillis())
    val vipExpiresAt = MutableStateFlow(preferences.getString("vip_expiry_iso", null).takeIf { vipActive.value })
    val vipChecking = MutableStateFlow(false)
    val vipMessage = MutableStateFlow("")

    private var startedAt = 0L
    private val vpnStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Constants.ACTION_VPN_STATE) {
                connected.value = intent.getBooleanExtra(Constants.EXTRA_VPN_CONNECTED, false)
                connecting.value = false
                connectedServerName.value = if (connected.value) selected.value?.name else null
                connectionError.value = intent.getStringExtra(Constants.EXTRA_VPN_ERROR).orEmpty().ifBlank { null }
                if (connected.value) {
                    startedAt = System.currentTimeMillis()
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
        vipMessage.value = if (vipActive.value) "VIP active · ${vipExpiresAt.value.orEmpty()}" else ""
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
        refreshVipStatus()
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            catalogMessage.value = null
            runCatching { repository.load(force) }
                .onSuccess { catalog ->
                    val previousSelectionId = selected.value?.id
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
                            connectionError.value = "ရွေးထားသော ဆာဗာကို စာရင်းမှ ဖယ်ရှားလိုက်ပါပြီ။ VPN ကို ဖြုတ်လိုက်ပါသည်။"
                        }
                    } else if (replacementSelection != null) {
                        selected.value = if (replacementSelection.isVip && !vipActive.value) {
                            servers.value.firstOrNull { !it.isVip && it.enabled && it.connectable }
                        } else replacementSelection
                    } else if (previousSelectionId == null) {
                        selected.value = servers.value.firstOrNull { !it.isVip && it.enabled && it.connectable }
                    }
                }
        .onFailure { error -> catalogMessage.value = if (language.value == "en") "Could not read server list: ${error.message ?: "unknown error"}" else "ဆာဗာစာရင်း ဖတ်၍မရပါ။ ${error.message ?: "အမည်မသိအမှား"}" }
            refreshing.value = false
        }
    }

    fun refreshVipStatus() {
        if (vipChecking.value) return
        // Publish the loading state before launching the coroutine so the first
        // rendered frame never looks like an authoritative inactive result.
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
                    vipMessage.value = if (status.active) {
                        if (language.value == "en") "VIP active until ${status.expiresAt}" else "VIP သက်တမ်းကုန်ဆုံးချိန် ${status.expiresAt}"
                    } else if (language.value == "en") "VIP inactive or expired" else "VIP အသုံးပြုခွင့် မရှိပါ သို့မဟုတ် သက်တမ်းကုန်ပါပြီ"
                }
                .onFailure {
                    val stillCached = preferences.getBoolean("vip_verified_active", false) && preferences.getLong("vip_expiry_ms", 0L) > System.currentTimeMillis()
                    vipActive.value = stillCached
                    vipExpiresAt.value = if (stillCached) preferences.getString("vip_expiry_iso", null) else null
                    if (!stillCached && selected.value?.isVip == true) selected.value = null
                    vipMessage.value = if (language.value == "en") "VIP status could not be verified. VIP servers remain locked." else "VIP အခြေအနေစစ်ဆေးမရပါ။ VIP ဆာဗာများကို ပိတ်ထားသည်။"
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
        if (connecting.value || connected.value) {
            connectionError.value = if (language.value == "en") "Disconnect from the VPN before switching servers." else "ဆာဗာပြောင်းရန် VPN ကို အရင်ဖြုတ်ပါ။"
            return
        }
        if (server.isVip && !vipActive.value) {
            connectionError.value = if (vipChecking.value) {
                if (language.value == "en") "Checking VIP access. Please wait." else "VIP အသုံးပြုခွင့် စစ်ဆေးနေသည်။ ခဏစောင့်ပါ။"
            } else if (language.value == "en") "VIP access is required. Verify your VIP status in Settings." else "VIP ဆာဗာအတွက် VIP အသုံးပြုခွင့်လိုအပ်ပါသည်။ ဆက်တင်တွင် စစ်ဆေးပါ။"
            return
        }
        if (!server.enabled || !server.connectable) {
            connectionError.value = server.validationError ?: if (language.value == "en") "This server is unavailable." else "ဤဆာဗာကို အသုံးမပြုနိုင်ပါ။"
            return
        }
        selected.value = server
        connectionError.value = null
    }

    fun toggle() {
        val server = selected.value ?: run {
            connectionError.value = "ချိတ်ဆက်ရန် ဆာဗာကို အရင်ရွေးချယ်ပါ။"
            return
        }
        if (connected.value) {
            connecting.value = false
            connectedServerName.value = null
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
                                connectionError.value = if (language.value == "en") "VIP access is locked or expired. Refresh your VIP status." else "VIP အသုံးပြုခွင့် ပိတ်ထားသည် သို့မဟုတ် သက်တမ်းကုန်ပါပြီ။ အခြေအနေကို ပြန်စစ်ပါ။"
                            } else startServer(server)
                        }
                        .onFailure {
                            connecting.value = false
                            vipActive.value = false
                            connectionError.value = if (language.value == "en") "Could not verify VIP access. Check your connection and retry." else "VIP အသုံးပြုခွင့် မစစ်ဆေးနိုင်ပါ။ အင်တာနက်စစ်ပြီး ထပ်ကြိုးစားပါ။"
                        }
                }
            } else startServer(server)
        }
    }

    private fun startServer(server: Server) {
        if (!server.enabled || !server.connectable) {
            connecting.value = false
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

    fun prepare(): Intent? = VpnService.prepare(getApplication())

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
