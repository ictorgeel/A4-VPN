package com.a4vpn.app.ui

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.a4vpn.app.MainViewModel

@Composable
fun MainScreen(vm: MainViewModel, modifier: Modifier, onConnect: () -> Unit) {
    val language by vm.language.collectAsState()
    val t: (String) -> String = { AppStrings.text(it, language) }
    val connected by vm.connected.collectAsState()
    val connecting by vm.connecting.collectAsState()
    val connectedServerName by vm.connectedServerName.collectAsState()
    val connectionError by vm.connectionError.collectAsState()
    val duration by vm.duration.collectAsState()
    val downloadSpeed by vm.downloadSpeed.collectAsState()
    val uploadSpeed by vm.uploadSpeed.collectAsState()
    val downloaded by vm.downloaded.collectAsState()
    val uploaded by vm.uploaded.collectAsState()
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

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier.size(174.dp),
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.10f),
                    ) {}
                    Button(onClick = onConnect, enabled = !connecting, modifier = Modifier.size(138.dp), shape = CircleShape) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (connecting) CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
                            else Icon(if (connected) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(34.dp))
                            Text(when {
                                connecting -> t("wait")
                                connected -> t("disconnect")
                                else -> t("connect")
                            }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(status, color = statusColor, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (connectionError != null) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(connectionError!!.resolve(language), modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("duration"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (connected) duration else "00:00:00", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(t(if (connected) "connected_server" else "status"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            connected -> connectedServerName.orEmpty().ifBlank { t("connected") }
                            connecting -> t("connecting_server")
                            else -> t("ready")
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (connected) Icon(Icons.Default.CheckCircle, contentDescription = t("connected"), tint = statusColor, modifier = Modifier.size(30.dp))
                else if (!connecting) Icon(Icons.Default.CloudOff, contentDescription = t("disconnected"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(t("download_speed"), downloadSpeed, Modifier.weight(1f))
            MetricCard(t("upload_speed"), uploadSpeed, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(t("downloaded"), downloaded, Modifier.weight(1f))
            MetricCard(t("uploaded"), uploaded, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}
