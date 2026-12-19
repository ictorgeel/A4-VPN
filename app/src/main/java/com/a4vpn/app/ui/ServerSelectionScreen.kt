package com.a4vpn.app.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.a4vpn.app.MainViewModel
import com.a4vpn.app.model.Server
import com.a4vpn.app.model.ServerFlags

@Composable
fun ServerSelectionScreen(vm: MainViewModel, modifier: Modifier = Modifier) {
    val language by vm.language.collectAsState()
    val t: (String) -> String = { AppStrings.text(it, language) }
    val servers by vm.servers.collectAsState()
    val selected by vm.selected.collectAsState()
    val connected by vm.connected.collectAsState()
    val connecting by vm.connecting.collectAsState()
    val connectionError by vm.connectionError.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val message by vm.catalogMessage.collectAsState()
    val vipActive by vm.vipActive.collectAsState()
    val vipChecking by vm.vipChecking.collectAsState()
    val vipExpiresAt by vm.vipExpiresAt.collectAsState()
    val pingByServerId by vm.pingByServerId.collectAsState()
    var tierTab by remember { mutableIntStateOf(0) }
    val visibleServers = servers.filter { it.isVip == (tierTab == 1) }
    val interactionLocked = connected || connecting

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t("select_server_title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(AppStrings.text("available_servers", language, visibleServers.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { vm.refresh(force = true) }, enabled = !refreshing) {
                Icon(Icons.Default.Refresh, contentDescription = t("refresh_servers"), modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(if (refreshing) t("loading") else t("refresh"))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = tierTab == 0,
                onClick = { tierTab = 0 },
                modifier = Modifier.weight(1f).height(60.dp),
                label = { Text(t("free"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            )
            FilterChip(
                selected = tierTab == 1,
                onClick = { tierTab = 1 },
                modifier = Modifier.weight(1f).height(60.dp),
                label = { Text(t("vip"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
            )
        }

        if (interactionLocked) NoticeCard(t("disconnect_before_switching"), true)
        else if (connectionError != null) NoticeCard(connectionError!!.resolve(language), true)
        if (tierTab == 1) {
            val vipText = when {
                vipActive && !vipExpiresAt.isNullOrBlank() -> AppStrings.text("vip_active_until", language, vipExpiresAt)
                vipActive -> t("vip_active")
                vipChecking -> t("vip_checking")
                else -> t("vip_locked_card")
            }
            NoticeCard(vipText, !vipActive && !vipChecking)
        }
        message?.let { Text(it.resolve(language), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        val regions = visibleServers.groupBy { it.countryCode }
            .toSortedMap(compareBy<String> { it.isBlank() }.thenBy { if (it.isBlank()) "" else ServerFlags.label(it) })
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            regions.forEach { (code, serversInRegion) ->
                val country = if (code.isBlank()) t("other_regions") else ServerFlags.label(code)
                item(key = "region-$code") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ServerFlags.emoji(code), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "$country · ${serversInRegion.size}",
                            modifier = Modifier.padding(start = 9.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                items(serversInRegion, key = { it.id }) { server ->
                    ServerCard(
                        server = server,
                        selected = server.id == selected?.id,
                        locked = server.isVip && !vipActive,
                        selectionDisabled = interactionLocked,
                        ping = pingByServerId[server.id],
                        hasPingResult = pingByServerId.containsKey(server.id),
                        language = language,
                        onSelect = { vm.selectServer(server) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerCard(
    server: Server,
    selected: Boolean,
    locked: Boolean,
    selectionDisabled: Boolean,
    ping: Long?,
    hasPingResult: Boolean,
    language: String,
    onSelect: () -> Unit,
) {
    val t: (String) -> String = { AppStrings.text(it, language) }
    val container = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val pingLabel = ping?.let { AppStrings.text("ping_ms", language, it) }
        ?: if (hasPingResult) t("ping_unavailable") else t("ping_pending")
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = !selectionDisabled, onClick = onSelect),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (server.flagUrl.startsWith("https://")) {
                AsyncImage(
                    model = server.flagUrl,
                    contentDescription = AppStrings.text(
                        "country_flag_description",
                        language,
                        ServerFlags.label(server.countryCode).ifBlank { AppStrings.text("other_regions", language) },
                    ),
                    modifier = Modifier.size(width = 36.dp, height = 26.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(server.flag.ifBlank { ServerFlags.emoji(server.countryCode) }, style = MaterialTheme.typography.headlineSmall)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(server.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(t(if (server.isVip) "vip" else "free"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (locked) Text(t("vip_locked_card"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                if (!server.connectable || !server.enabled) {
                    val errorKey = server.validationError ?: "server_unavailable"
                    Text(UiMessage(errorKey).resolve(language), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t("ping"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(pingLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                SignalBars(ping, t("signal_strength"))
                if (selected) Text(t("selected"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SignalBars(pingMs: Long?, description: String) {
    val bars = when {
        pingMs == null -> 0
        pingMs < 100 -> 4
        pingMs < 200 -> 3
        pingMs < 400 -> 2
        else -> 1
    }
    Row(Modifier.semantics { contentDescription = description }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(4) { index ->
            val active = index < bars
            Surface(
                modifier = Modifier.size(width = 4.dp, height = (5 + index * 3).dp),
                shape = RoundedCornerShape(2.dp),
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
            ) {}
        }
    }
}

@Composable
private fun NoticeCard(message: String, error: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Text(
            message,
            Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            color = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
