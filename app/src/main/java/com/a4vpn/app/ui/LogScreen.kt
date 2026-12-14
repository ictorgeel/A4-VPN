package com.a4vpn.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow

@Composable
fun LogScreen(logs: StateFlow<List<String>>, language: String, back: () -> Unit) {
    val lines by logs.collectAsState()
    val clip = LocalClipboardManager.current
    val t: (String) -> String = { AppStrings.text(it, language) }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(t("logs"), style = MaterialTheme.typography.titleLarge)
            TextButton({ clip.setText(AnnotatedString(lines.joinToString("\n"))) }) { Text(t("copy_logs")) }
        }
        TextButton(back) { Text(t("back")) }
        LazyColumn { items(lines) { Text(it, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodySmall) } }
    }
}
