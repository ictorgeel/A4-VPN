package com.a4vpn.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel
import com.a4vpn.app.model.Server

private val ConnectionPurple = Color(0xFF7357D9)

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
        connected -> Color(0xFF168A61)
        connecting -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("A4 VPN", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(t("tagline"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(50), color = statusColor.copy(alpha = 0.12f)) {
                Text(status, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = statusColor, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }

        // Signature v1.1.0 purple connect control: soft aura and dashed outer ring.
        Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(220.dp)) {
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                drawCircle(ConnectionPurple.copy(alpha = 0.045f), radius = radius * 0.96f, center = center)
                drawCircle(ConnectionPurple.copy(alpha = 0.07f), radius = radius * 0.82f, center = center)
                drawCircle(ConnectionPurple.copy(alpha = 0.10f), radius = radius * 0.67f, center = center)
                drawCircle(
                    color = ConnectionPurple.copy(alpha = 0.56f),
                    radius = radius * 0.98f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 6.dp.toPx()))),
                )
            }
            Button(
                onClick = onConnect,
                enabled = !connecting,
                modifier = Modifier.size(126.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = ConnectionPurple),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp, pressedElevation = 2.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (connecting) CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 3.dp, color = Color.White)
                    else Icon(if (connected) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(36.dp), tint = Color.White)
                    Text(
                        when {
                            connecting -> t("wait")
                            connected -> t("disconnect")
                            else -> t("connect")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }

        if (!connectionError.isNullOrBlank()) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Text(connectionError.orEmpty(), modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
            }
        }

        // Session timer card, separate from the connect control as in v1.1.0.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("duration"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (connected) duration else "00:00:00", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                if (connected) Icon(Icons.Default.CheckCircle, contentDescription = t("connected"), tint = Color(0xFF20A66A), modifier = Modifier.size(30.dp))
                else if (!connecting) Icon(Icons.Default.CloudOff, contentDescription = t("disconnected"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                else CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }

        if (connected && selected != null) {
            Text(t("connected_server"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConnectedServerCard(selected!!)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(t("download_speed"), downloadSpeed, "↓", Modifier.weight(1f))
            MetricCard(t("upload_speed"), uploadSpeed, "↑", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(t("downloaded"), downloaded, modifier = Modifier.weight(1f))
            MetricCard(t("uploaded"), uploaded, modifier = Modifier.weight(1f))
        }

        // Retain the current main-screen server picker and its Free/VIP-aware sheet.
        Card(
            onClick = { vm.showServers.value = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
private fun ConnectedServerCard(server: Server) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("🌐", style = MaterialTheme.typography.headlineSmall)
            Text(server.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SignalBars()
            if (server.isVip) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text("VIP", modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SignalBars() {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(4) { index ->
            Surface(
                modifier = Modifier.size(width = 4.dp, height = (6 + index * 3).dp),
                shape = RoundedCornerShape(2.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = if (index < 3) 0.75f else 0.28f),
            ) {}
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, arrow: String? = null, modifier: Modifier = Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (arrow != null) Text(arrow, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
