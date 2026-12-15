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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
    val vipExpiresAt by vm.vipExpiresAt.collectAsState()
    var tierTab by remember { mutableIntStateOf(0) }
    val visibleServers = servers.filter { it.isVip == (tierTab == 1) }

    Column(modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(t("select_server_title"), style = MaterialTheme.typography.titleLarge)
                Text("${visibleServers.size} ${t("available_servers")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { vm.refresh(force = true) }, enabled = !refreshing) {
                Text(if (refreshing) t("loading") else t("refresh"))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tierTab == 0, onClick = { tierTab = 0 }, label = { Text(if (language == "en") "Free" else "အခမဲ့") })
            FilterChip(selected = tierTab == 1, onClick = { tierTab = 1 }, label = { Text("VIP") })
        }
        if (tierTab == 1) Text(if (vipActive) "VIP active${vipExpiresAt?.let { " · $it" }.orEmpty()}" else if (language == "en") "VIP locked · activate access to connect" else "VIP ပိတ်ထားသည် · အသုံးပြုခွင့်ဖွင့်ပါ", color = if (vipActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        message?.let { Text(it, modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(top = 10.dp)) {
            items(visibleServers, key = { it.id }) { server ->
                val isSelected = server.id == selected?.id
                val locked = server.isVip && !vipActive
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.selectServer(server) },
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
                        Column(Modifier.weight(1f)) {
                            Text(server.name, style = MaterialTheme.typography.titleMedium)
                            Text(if (server.isVip) "VIP · ${server.category}" else "${if (language == "en") "Free" else "အခမဲ့"} · ${server.category}", style = MaterialTheme.typography.bodySmall)
                            if (locked) Text(if (language == "en") "Locked · VIP required" else "ပိတ်ထားသည် · VIP လိုအပ်သည်", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            if (!server.connectable || !server.enabled) {
                                Text(server.validationError ?: t("unavailable"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (isSelected) Text(t("selected"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
