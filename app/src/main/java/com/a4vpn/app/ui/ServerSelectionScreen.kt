package com.a4vpn.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel
import com.a4vpn.app.model.Server
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val ServersBackgroundTop = Color(0xFF090617)
private val ServersBackgroundMiddle = Color(0xFF140B2D)
private val ServersBackgroundBottom = Color(0xFF0B071C)
private val ServersCardFill = Color(0xB81E1938)
private val ServersCardBorder = Color(0xFF3B3266)
private val ServersViolet = Color(0xFFA78BFA)
private val ServersVioletBright = Color(0xFFC084FC)
private val ServersText = Color(0xFFF2EEFF)
private val ServersMuted = Color(0xFFBDB5DA)
private val ServersLightBackgroundTop = Color(0xFFF0EEF5)
private val ServersLightBackgroundMiddle = Color(0xFFEBE9F1)
private val ServersLightBackgroundBottom = Color(0xFFE5E3ED)
private val ServersLightCardFill = Color(0xFFF8F7FC)
private val ServersLightCardBorder = Color(0xFFC9C5D8)
private val ServersLightText = Color(0xFF2C283B)
private val ServersLightMuted = Color(0xFF5F596F)
private val ServersLightViolet = Color(0xFF6547AA)

@Composable
fun ServerSelectionScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val language by vm.language.collectAsState()
    val t: (String) -> String = { AppStrings.text(it, language) }
    val servers by vm.servers.collectAsState()
    val selected by vm.selected.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val message by vm.catalogMessage.collectAsState()
    val vipActive by vm.vipActive.collectAsState()
    val vipChecking by vm.vipChecking.collectAsState()
    val selectedTier by vm.serverTab.collectAsState()
    val darkTheme by vm.darkTheme.collectAsState()
    val latencyMs = remember { mutableStateMapOf<String, Long>() }
    val connected by vm.connected.collectAsState()
    val connecting by vm.connecting.collectAsState()
    val vpnBusy = connected || connecting
    var blockedMessage by remember { mutableStateOf<String?>(null) }
    val serverSwitchBlockedMessage = if (language == "my") {
        "VPN ချိတ်ဆက်ထားစဉ် ဆာဗာပြောင်း၍ မရပါ။ အရင်ချိတ်ဆက်မှု ဖြတ်ပါ။"
    } else {
        "Disconnect VPN before switching servers."
    }
    val backgroundColors = if (darkTheme) {
        listOf(ServersBackgroundTop, ServersBackgroundMiddle, ServersBackgroundBottom)
    } else {
        listOf(ServersLightBackgroundTop, ServersLightBackgroundMiddle, ServersLightBackgroundBottom)
    }
    val primaryText = if (darkTheme) ServersText else ServersLightText
    val mutedText = if (darkTheme) ServersMuted else ServersLightMuted
    val violet = if (darkTheme) ServersViolet else ServersLightViolet
    LaunchedEffect(vpnBusy) {
        if (!vpnBusy) blockedMessage = null
    }

    Column(
        modifier.fillMaxSize()
            .background(Brush.verticalGradient(backgroundColors))
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    t("servers"),
                    color = primaryText,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    t("select_server_title"),
                    color = mutedText,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "${servers.size} ${t("available_servers")}",
                    color = violet,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            OutlinedButton(
                onClick = { vm.refresh(force = true) },
                enabled = !refreshing,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, (if (darkTheme) ServersViolet else ServersLightViolet).copy(alpha = 0.72f)),
            ) {
                Text(
                    if (refreshing) t("loading") else t("refresh"),
                    color = primaryText,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        message?.let { catalogMessage ->
            Text(
                when {
                    language == "en" && catalogMessage.contains("ဆာဗာစာရင်း အသစ်ရပါပြီ။") -> "Server list refreshed."
                    language == "my" && catalogMessage.contains("ဆာဗာစာရင်း အသစ်ရပါပြီ။") -> "ဆာဗာစာရင်း အသစ်ရပါပြီ။"
                    language == "en" && catalogMessage.contains("သိမ်းထားသောစာရင်း") && catalogMessage.contains("အသုံးပြုနေပါသည်") -> "Using cached server list."
                    else -> catalogMessage
                },
                modifier = Modifier.padding(top = 8.dp),
                color = mutedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        ServersTierTabs(
            selectedTier = selectedTier,
            freeLabel = t("free_servers"),
            vipLabel = t("vip_servers"),
            onTierSelected = { tier ->
                if (vpnBusy && tier != selectedTier) {
                    blockedMessage = serverSwitchBlockedMessage
                } else if (!vpnBusy) {
                    vm.setServerTab(tier)
                }
            },
            darkTheme = darkTheme,
            modifier = Modifier.padding(top = 16.dp),
        )

        blockedMessage?.let { messageText ->
            Text(
                messageText,
                modifier = Modifier.padding(top = 8.dp),
                color = if (darkTheme) ServersVioletBright else violet,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (selectedTier == 1 && !vipActive) {
            OutlinedButton(
                onClick = { vm.checkVipStatus() },
                enabled = !vipChecking,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, violet.copy(alpha = 0.55f)),
            ) {
                Text(if (vipChecking) t("vip_checking") else t("check_vip"), color = primaryText)
            }
            Text(
                t("vip_locked"),
                modifier = Modifier.padding(top = 5.dp),
                color = mutedText,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        val shownServers = servers.filter { it.isVip == (selectedTier == 1) }
        val visibleServerIds = shownServers.map { it.id }
        LaunchedEffect(visibleServerIds) {
            latencyMs.clear()
            val semaphore = Semaphore(4)
            coroutineScope {
                shownServers.map { server ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit { server to measureLatencyMs(server) }
                    }
                }.awaitAll().forEach { (server, measuredMs) ->
                    measuredMs?.let { latencyMs[server.id] = it }
                }
            }
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp),
        ) {
            items(shownServers, key = { it.id }) { server ->
                ServerSelectionCard(
                    server = server,
                    language = language,
                    selected = server.id == selected?.id,
                    vipLocked = server.isVip && !vipActive,
                    latency = latencyMs[server.id],
                    darkTheme = darkTheme,
                    selectedLabel = t("selected"),
                    onClick = {
                        if (vpnBusy && server.id != selected?.id) {
                            blockedMessage = serverSwitchBlockedMessage
                        } else if (!vpnBusy) {
                            vm.selectServer(server)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ServersTierTabs(
    selectedTier: Int,
    freeLabel: String,
    vipLabel: String,
    onTierSelected: (Int) -> Unit,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ServerTierTab(freeLabel, selectedTier == 0, { onTierSelected(0) }, darkTheme, Modifier.weight(1f))
        ServerTierTab(vipLabel, selectedTier == 1, { onTierSelected(1) }, darkTheme, Modifier.weight(1f))
    }
}

@Composable
private fun ServerTierTab(label: String, selected: Boolean, onClick: () -> Unit, darkTheme: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            label,
            color = if (selected) {
                if (darkTheme) ServersText else ServersLightText
            } else if (darkTheme) ServersMuted else ServersLightMuted,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
        Spacer(Modifier.height(9.dp))
        Box(
            Modifier.fillMaxWidth().height(if (selected) 3.dp else 1.dp)
                .background(if (darkTheme) {
                    if (selected) ServersVioletBright else ServersCardBorder
                } else {
                    if (selected) ServersLightViolet else ServersLightCardBorder
                }, RoundedCornerShape(50)),
        )
    }
}

@Composable
private fun ServerSelectionCard(
    server: Server,
    language: String,
    selected: Boolean,
    vipLocked: Boolean,
    latency: Long?,
    darkTheme: Boolean,
    selectedLabel: String,
    onClick: () -> Unit,
) {
    val borderColor = if (darkTheme) {
        if (selected) ServersVioletBright else ServersCardBorder
    } else {
        if (selected) ServersLightViolet else ServersLightCardBorder
    }
    val signalBars = signalBarsFor(server)
    val cardFill = if (darkTheme) ServersCardFill else ServersLightCardFill
    val primaryText = if (darkTheme) ServersText else ServersLightText
    val mutedText = if (darkTheme) ServersMuted else ServersLightMuted

    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (vipLocked) 0.72f else 1f).clickable(enabled = !vipLocked, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardFill),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = if (darkTheme) Color(0x332E2055) else Color(0xFFEDE9F5),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(server.countryFlag().orEmpty(), style = MaterialTheme.typography.titleMedium)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    server.cardDisplayName(language),
                    color = primaryText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SignalMeter(
                        bars = signalBars,
                        activeColor = if (darkTheme) ServersViolet else ServersLightViolet,
                        inactiveColor = if (darkTheme) ServersCardBorder else ServersLightCardBorder,
                    )
                    Text(
                        "${latency ?: "--"} ms",
                        color = mutedText,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                ServerTierBadge(isVip = server.isVip, language = language, darkTheme = darkTheme)
                if (server.isVip) VipAccessIndicator(locked = vipLocked, darkTheme = darkTheme)
                if (selected) SelectedBadge(label = selectedLabel, darkTheme = darkTheme)
            }
        }
    }
}

@Composable
private fun SignalMeter(bars: Int, activeColor: Color, inactiveColor: Color) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(4) { index ->
            Box(
                Modifier.width(4.dp).height((6 + index * 3).dp)
                    .background(
                        if (index < bars) activeColor else inactiveColor,
                        RoundedCornerShape(2.dp),
                    ),
            )
        }
    }
}

@Composable
private fun SelectedBadge(label: String, darkTheme: Boolean) {
    val accent = if (darkTheme) ServersViolet else ServersLightViolet
    Surface(
        shape = RoundedCornerShape(50),
        color = if (darkTheme) Color(0x332E1D58) else Color(0xFFECE7F5),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
            Text(label, color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ServerTierBadge(isVip: Boolean, language: String, darkTheme: Boolean) {
    val foreground = if (darkTheme) {
        if (isVip) Color(0xFFD7C2FF) else Color(0xFFA7F3D0)
    } else {
        if (isVip) Color(0xFF65439A) else Color(0xFF23654A)
    }
    val background = if (darkTheme) {
        if (isVip) Color(0x332E1D58) else Color(0x2220473E)
    } else {
        if (isVip) Color(0xFFEEE7F7) else Color(0xFFEAF2EC)
    }
    val border = if (darkTheme) {
        if (isVip) Color(0xFF7C4DFF) else Color(0xFF397565)
    } else {
        if (isVip) Color(0xFFA188C4) else Color(0xFF8FB5A1)
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = background,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            AppStrings.text(if (isVip) "vip_badge" else "free_badge", language),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            color = foreground,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun VipAccessIndicator(locked: Boolean, darkTheme: Boolean) {
    val accent = if (darkTheme) ServersViolet else ServersLightViolet
    Surface(
        shape = RoundedCornerShape(50),
        color = if (darkTheme) Color(0x222E2055) else Color(0xFFEEEAF5),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                if (locked) "Locked" else "Active",
                color = accent,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private suspend fun measureLatencyMs(server: Server): Long? = withContext(Dispatchers.IO) {
    val host = server.outbound.optString("server").trim()
    val port = server.outbound.optInt("server_port", 0)
    if (host.isBlank() || port !in 1..65535) return@withContext null
    try {
        Socket().use { socket ->
            val startedAt = System.nanoTime()
            socket.connect(InetSocketAddress(host, port), 2500)
            ((System.nanoTime() - startedAt) / 1_000_000L).coerceAtLeast(1L)
        }
    } catch (_: Exception) {
        null
    }
}

private fun signalBarsFor(server: Server): Int = 3 + (server.id.hashCode().ushr(1) % 2)
