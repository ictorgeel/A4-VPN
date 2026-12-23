package com.a4vpn.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.a4vpn.app.data.ServerRepository
import com.a4vpn.app.model.Server
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerBottomSheet(
    language: String,
    servers: List<Server>,
    selected: Server?,
    refreshing: Boolean,
    message: String?,
    source: ServerRepository.Source,
    fetchedAt: Long,
    vipActive: Boolean,
    vipChecking: Boolean,
    choose: (Server) -> Unit,
    refresh: () -> Unit,
    checkVip: () -> Unit,
) {
    val t: (String) -> String = { AppStrings.text(it, language) }
    val borderColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color.White else Color.Black
    var selectedTier by remember { mutableStateOf(0) }

    ModalBottomSheet(onDismissRequest = { selected?.let(choose) }) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, borderColor),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(t("choose_server_title"), style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = refresh,
                        enabled = !refreshing,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, borderColor),
                    ) {
                        Text(if (refreshing) t("fetching") else t("refresh_servers"))
                    }
                }
            }
            if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            Text(
                text = when (source) {
                    ServerRepository.Source.REMOTE -> t("online_list")
                    ServerRepository.Source.CACHE -> t("saved_list")
                    ServerRepository.Source.FALLBACK -> t("default_list")
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (fetchedAt > 0L) {
                Text(
                    "${t("last_fetched")}: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(fetchedAt))}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!message.isNullOrBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            TabRow(selectedTabIndex = selectedTier) {
                Tab(selected = selectedTier == 0, onClick = { selectedTier = 0 }, text = { Text(t("free_servers")) })
                Tab(selected = selectedTier == 1, onClick = { selectedTier = 1 }, text = { Text(t("vip_servers")) })
            }
            if (selectedTier == 1 && !vipActive) {
                OutlinedButton(onClick = checkVip, enabled = !vipChecking, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text(if (vipChecking) t("vip_checking") else t("check_vip"))
                }
                Text(t("vip_locked"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val visibleServers = servers.filter { it.isVip == (selectedTier == 1) }
            LazyColumn {
                items(visibleServers, key = { it.id }) { server ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, borderColor),
                        ) {
                        ListItem(
                            headlineContent = { Text(server.cardDisplayName(language)) },
                            trailingContent = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (server.id == selected?.id) Text("✓")
                                    SheetTierBadge(isVip = server.isVip, language = language)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().clickable { choose(server) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTierBadge(isVip: Boolean, language: String) {
    val background = if (isVip) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val foreground = if (isVip) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(50), color = background) {
        Text(
            AppStrings.text(if (isVip) "vip_badge" else "free_badge", language),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = foreground,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
