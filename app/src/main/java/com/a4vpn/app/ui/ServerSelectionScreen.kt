package com.a4vpn.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel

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
    var selectedTier by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }

    Column(modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(t("select_server_title"), style = MaterialTheme.typography.titleLarge)
                Text("${servers.size} ${t("available_servers")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { vm.refresh(force = true) }, enabled = !refreshing) {
                Text(if (refreshing) t("loading") else t("refresh"))
            }
        }
        message?.let { Text(it, modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall) }
        TabRow(selectedTabIndex = selectedTier) {
            Tab(selected = selectedTier == 0, onClick = { selectedTier = 0 }, text = { Text(t("free_servers")) })
            Tab(selected = selectedTier == 1, onClick = { selectedTier = 1 }, text = { Text(t("vip_servers")) })
        }
        if (selectedTier == 1 && !vipActive) {
            OutlinedButton(onClick = { vm.checkVipStatus() }, enabled = !vipChecking, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(if (vipChecking) t("vip_checking") else t("check_vip"))
            }
            Text(t("vip_locked"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val shownServers = servers.filter { it.isVip == (selectedTier == 1) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) {
            items(shownServers, key = { it.id }) { server ->
                val isSelected = server.id == selected?.id
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.selected.value = server },
                    shape = RoundedCornerShape(18.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            server.countryFlag()?.let { flag ->
                                Text(flag, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                server.cardDisplayName(language),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ServerTierBadge(isVip = server.isVip, language = language)
                            if (isSelected) Text(t("selected"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerTierBadge(isVip: Boolean, language: String) {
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
