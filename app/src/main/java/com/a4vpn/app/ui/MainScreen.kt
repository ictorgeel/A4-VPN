package com.a4vpn.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel
import kotlinx.coroutines.delay

@Composable
fun MainScreen(vm: MainViewModel, modifier: Modifier, onConnect: () -> Unit) {
    val selected by vm.selected.collectAsState()
    val connected by vm.connected.collectAsState()
    val connectionError by vm.connectionError.collectAsState()
    val servers by vm.servers.collectAsState()
    val duration by vm.duration.collectAsState()
    val speed by vm.speed.collectAsState()
    val showServers by vm.showServers.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val catalogMessage by vm.catalogMessage.collectAsState()
    val catalogSource by vm.catalogSource.collectAsState()
    val catalogFetchedAt by vm.catalogFetchedAt.collectAsState()
    val borderColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color.White else Color.Black
    var badgeText by remember { mutableStateOf<String?>(null) }
    var previousConnectionState by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(connected) {
        val previous = previousConnectionState
        previousConnectionState = connected
        if (previous != null) {
            badgeText = if (connected) "✓ ချိတ်ဆက်ပြီးပါပြီ" else "✓ ဖြုတ်ပြီးပါပြီ"
            delay(2_500)
            badgeText = null
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            Text(
                if (connected) "ချိတ်ဆက်ပြီးပါပြီ" else "ချိတ်ဆက်ထားခြင်း မရှိပါ",
                style = MaterialTheme.typography.headlineSmall,
            )
            if (!connectionError.isNullOrBlank()) {
                Text(
                    connectionError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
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
            Card(
                onClick = { vm.showServers.value = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, borderColor),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(selected?.name ?: "ဆာဗာ ရွေးချယ်ရန်", style = MaterialTheme.typography.titleMedium)
                    Text(selected?.protocol ?: "", color = MaterialTheme.colorScheme.primary)
                    Text("ဆာဗာ ရွေးချယ်ရန်")
                }
            }
        }

        if (badgeText != null) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 20.dp),
                shape = RoundedCornerShape(50),
                color = if (connected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                tonalElevation = 6.dp,
            ) {
                RowWithConnectionLabel(
                    text = badgeText!!,
                    contentColor = if (connected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                )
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

@Composable
private fun RowWithConnectionLabel(text: String, contentColor: androidx.compose.ui.graphics.Color) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Check, contentDescription = null, tint = contentColor)
        Text(text, color = contentColor)
    }
}
