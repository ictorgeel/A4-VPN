package com.a4vpn.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel

@Composable
fun MainScreen(vm: MainViewModel, modifier: Modifier, onConnect: () -> Unit) {
    val selected by vm.selected.collectAsState()
    val connected by vm.connected.collectAsState()
    val servers by vm.servers.collectAsState()
    val duration by vm.duration.collectAsState()
    val speed by vm.speed.collectAsState()
    val showServers by vm.showServers.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val catalogMessage by vm.catalogMessage.collectAsState()
    val catalogSource by vm.catalogSource.collectAsState()
    val catalogFetchedAt by vm.catalogFetchedAt.collectAsState()

    Column(
        modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(40.dp))
        Text(
            if (connected) "ချိတ်ဆက်ပြီးပါပြီ" else "ချိတ်ဆက်ထားခြင်း မရှိပါ",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(38.dp))
        Button(onClick = onConnect, shape = CircleShape, modifier = Modifier.size(190.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (connected) Icons.Default.LinkOff else Icons.Default.VpnKey, null, Modifier.size(48.dp))
                Text(if (connected) "ဖြုတ်ရန်" else "ချိတ်ဆက်ရန်")
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(speed)
        Text("ကြာချိန် $duration")
        Spacer(Modifier.weight(1f))
        Card(onClick = { vm.showServers.value = true }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text(selected?.name ?: "ဆာဗာ ရွေးချယ်ရန်", style = MaterialTheme.typography.titleMedium)
                Text(selected?.protocol ?: "", color = MaterialTheme.colorScheme.primary)
                Text("ဆာဗာ ရွေးချယ်ရန်")
            }
        }
    }

    if (showServers) {
        ServerBottomSheet(
            servers = servers,
            selected = selected,
            refreshing = refreshing,
            message = catalogMessage,
            source = catalogSource,
            fetchedAt = catalogFetchedAt,
            choose = { server -> vm.selected.value = server; vm.showServers.value = false },
            refresh = { vm.refresh(force = true) },
        )
    }
}
