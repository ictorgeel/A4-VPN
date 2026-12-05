package com.a4vpn.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.a4vpn.app.data.ServerRepository
import com.a4vpn.app.model.Server
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerBottomSheet(
    servers: List<Server>,
    selected: Server?,
    refreshing: Boolean,
    message: String?,
    source: ServerRepository.Source,
    fetchedAt: Long,
    choose: (Server) -> Unit,
    refresh: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = { selected?.let(choose) }) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ဆာဗာ ရွေးချယ်ရန်", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = refresh, enabled = !refreshing) {
                    Text(if (refreshing) "ရယူနေပါသည်..." else "ဆာဗာစာရင်း အသစ်ယူရန်")
                }
            }
            if (refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                text = when (source) {
                    ServerRepository.Source.REMOTE -> "အွန်လိုင်းစာရင်း"
                    ServerRepository.Source.CACHE -> "ဖုန်းထဲသိမ်းထားသောစာရင်း"
                    ServerRepository.Source.FALLBACK -> "မူလစာရင်း"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (fetchedAt > 0L) {
                Text(
                    "နောက်ဆုံးရယူချိန် ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(fetchedAt))}",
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
            LazyColumn {
                items(servers, key = { it.id }) { server ->
                    ListItem(
                        headlineContent = { Text(server.name) },
                        supportingContent = { Text("${server.protocol} • ${server.plan}") },
                        trailingContent = { if (server.id == selected?.id) Text("✓") },
                        modifier = Modifier.fillMaxWidth().clickable { choose(server) },
                    )
                }
            }
        }
    }
}
