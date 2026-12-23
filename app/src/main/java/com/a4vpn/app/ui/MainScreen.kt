package com.a4vpn.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel
import com.a4vpn.app.model.Server
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun MainScreen(vm: MainViewModel, modifier: Modifier, onConnect: () -> Unit) {
    val language by vm.language.collectAsState()
    val t: (String) -> String = { AppStrings.text(it, language) }
    val selected by vm.selected.collectAsState()
    val connected by vm.connected.collectAsState()
    val connecting by vm.connecting.collectAsState()
    val connectionError by vm.connectionError.collectAsState()
    val servers by vm.servers.collectAsState()
    val duration by vm.duration.collectAsState()
    val downloadSpeed by vm.downloadSpeed.collectAsState()
    val uploadSpeed by vm.uploadSpeed.collectAsState()
    val downloaded by vm.downloaded.collectAsState()
    val uploaded by vm.uploaded.collectAsState()
    val showServers by vm.showServers.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val catalogMessage by vm.catalogMessage.collectAsState()
    val catalogSource by vm.catalogSource.collectAsState()
    val catalogFetchedAt by vm.catalogFetchedAt.collectAsState()
    val vipActive by vm.vipActive.collectAsState()
    val vipChecking by vm.vipChecking.collectAsState()

    val status = when {
        connected -> t("connected")
        connecting -> t("connecting")
        else -> t("disconnected")
    }
    val statusColor = when {
        connected -> Color(0xFF22A06B)
        connecting -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("A4 VPN", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(t("tagline"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(50), color = statusColor.copy(alpha = 0.13f)) {
                Text(status, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = statusColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(18.dp))
        Box(contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.size(224.dp),
                shape = CircleShape,
                color = when {
                    connected -> Color(0xFF22A06B).copy(alpha = 0.12f)
                    connecting -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.24f)),
            ) {}
            Button(
                onClick = onConnect,
                enabled = !connecting,
                modifier = Modifier.size(174.dp),
                shape = CircleShape,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (connecting) CircularProgressIndicator(modifier = Modifier.size(42.dp), strokeWidth = 3.dp)
                    else Icon(if (connected) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(42.dp))
                    Text(
                        when {
                            connecting -> t("wait")
                            connected -> t("disconnect")
                            else -> t("connect")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (!connectionError.isNullOrBlank()) {
            Text(connectionError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(18.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(if (connected) t("duration") else t("status"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (connected) duration else when { connecting -> t("connecting_server"); else -> t("ready") }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (connected) Icon(Icons.Default.CheckCircle, contentDescription = "Connected", tint = statusColor)
                    else if (!connecting) Icon(Icons.Default.CloudOff, contentDescription = "Disconnected", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (connected) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(t("download_speed"), downloadSpeed, Modifier.weight(1f))
                        MetricCard(t("upload_speed"), uploadSpeed, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard(t("downloaded"), downloaded, Modifier.weight(1f))
                        MetricCard(t("uploaded"), uploaded, Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Card(
            onClick = { vm.showServers.value = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(t("selected_server"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(selected?.name ?: t("choose_server"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(selected?.let { "${it.protocol} · ${it.plan}" } ?: t("choose_config"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Text(t("change"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showServers) {
        ServerBottomSheet(
            language = language,
            servers = servers,
            selected = selected,
            refreshing = refreshing,
            message = catalogMessage,
            source = catalogSource,
            fetchedAt = catalogFetchedAt,
            vipActive = vipActive,
            vipChecking = vipChecking,
            choose = { server ->
                vm.selected.value = server
                vm.showServers.value = false
                if (server.isVip && !vipActive) vm.checkVipStatus()
            },
            refresh = { vm.refresh(force = true) },
            checkVip = { vm.checkVipStatus() },
        )
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}
