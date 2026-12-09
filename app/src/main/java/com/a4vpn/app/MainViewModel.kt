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
import com.a4vpn.app.model.Server
import com.a4vpn.app.vpn.A4VpnService
import com.a4vpn.app.vpn.LogStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = ServerRepository(app)
    private val preferences = app.getSharedPreferences(Constants.PREFS, Context.MODE_PRIVATE)

    val servers = MutableStateFlow<List<Server>>(emptyList())
    val selected = MutableStateFlow<Server?>(null)
    val connected = MutableStateFlow(false)
    val connectionError = MutableStateFlow<String?>(null)
    val darkTheme = MutableStateFlow(preferences.getBoolean(Constants.DARK_THEME, false))
    val showServers = MutableStateFlow(false)
    val logs = LogStore.lines
    val duration = MutableStateFlow("00:00:00")
    val speed = MutableStateFlow("ဒေါင်းလုပ် —    အပ်လုဒ် —")
    val refreshing = MutableStateFlow(false)
    val catalogMessage = MutableStateFlow<String?>(null)
    val catalogSource = MutableStateFlow(ServerRepository.Source.FALLBACK)
    val catalogFetchedAt = MutableStateFlow(0L)
    val githubToken = MutableStateFlow(preferences.getString(Constants.GITHUB_API_TOKEN_PREF, "").orEmpty())

    private var startedAt = 0L
    private val vpnStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Constants.ACTION_VPN_STATE) {
                connected.value = intent.getBooleanExtra(Constants.EXTRA_VPN_CONNECTED, false)
                connectionError.value = intent.getStringExtra(Constants.EXTRA_VPN_ERROR).orEmpty().ifBlank { null }
                if (connected.value) startedAt = System.currentTimeMillis()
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
        refresh(force = false)
        viewModelScope.launch {
            var lastRx = 0L
            var lastTx = 0L
            while (true) {
                if (connected.value) {
                    val now = System.currentTimeMillis()
                    val seconds = (now - startedAt) / 1000
                    duration.value = String.format("%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
                    val rx = TrafficStats.getTotalRxBytes()
                    val tx = TrafficStats.getTotalTxBytes()
                    if (lastRx > 0) {
                        speed.value = "ဒေါင်းလုပ် ${((rx - lastRx) / 1024).coerceAtLeast(0)} KB/s    အပ်လုဒ် ${((tx - lastTx) / 1024).coerceAtLeast(0)} KB/s"
                    }
                    lastRx = rx
                    lastTx = tx
                } else {
                    duration.value = "00:00:00"
                    speed.value = "ဒေါင်းလုပ် —    အပ်လုဒ် —"
                    lastRx = 0L
                    lastTx = 0L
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
                    val previousSelectionId = selected.value?.id
                    servers.value = catalog.servers
                    catalogSource.value = catalog.source
                    catalogFetchedAt.value = catalog.fetchedAt
                    catalogMessage.value = catalog.warning ?: when (catalog.source) {
                        ServerRepository.Source.REMOTE -> "ဆာဗာစာရင်း အသစ်ရပါပြီ။"
                        ServerRepository.Source.CACHE -> "သိမ်းထားသော ဆာဗာစာရင်းကို အသုံးပြုနေပါသည်။"
                        ServerRepository.Source.FALLBACK -> "မူလ ဆာဗာစာရင်းကို အသုံးပြုနေပါသည်။"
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
                        selected.value = replacementSelection
                    } else if (previousSelectionId == null) {
                        selected.value = servers.value.firstOrNull()
                    }
                }
                .onFailure { error -> catalogMessage.value = "ဆာဗာစာရင်း ဖတ်၍မရပါ။ ${error.message ?: "အမည်မသိအမှား"}" }
            refreshing.value = false
        }
    }

    fun toggle() {
        val server = selected.value ?: run {
            connectionError.value = "ချိတ်ဆက်ရန် ဆာဗာကို အရင်ရွေးချယ်ပါ။"
            return
        }
        if (connected.value) {
            getApplication<Application>().startService(
                Intent(getApplication(), A4VpnService::class.java).setAction(Constants.ACTION_DISCONNECT),
            )
            connected.value = false
        } else {
            connectionError.value = null
            if (!server.enabled || !server.connectable) {
                connectionError.value = server.validationError ?: if (server.outbound.optString("type") == "dnstt") {
                    "DNSTT ချိတ်ဆက်ရန် dnstt-client/local SOCKS forwarding မပါဝင်သေးပါ။"
                } else {
                    "ဤဆာဗာ၏ ချိတ်ဆက်မှုအချက်အလက် မပြည့်စုံပါ။ Admin တွင် server, port, protocol fields များကို စစ်ဆေးပါ။"
                }
                return
            }
            A4VpnService.ServerJsonHolder.server = server
            ContextCompat.startForegroundService(getApplication(), Intent(getApplication(), A4VpnService::class.java))
        }
    }

    fun prepare(): Intent? = VpnService.prepare(getApplication())

    fun setDarkTheme(enabled: Boolean) {
        darkTheme.value = enabled
        preferences.edit().putBoolean(Constants.DARK_THEME, enabled).apply()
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
}
