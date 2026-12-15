package com.a4vpn.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TELEGRAM_URL = "https://t.me/a4vpn_official"

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit,
    language: String,
    onLanguageChanged: (String) -> Unit,
    vipActive: Boolean,
    vipExpiresAt: String?,
    vipMessage: String,
    vipChecking: Boolean,
    onRefreshVip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val t: (String) -> String = { AppStrings.text(it, language) }
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        ?.takeIf { it.isNotBlank() } ?: t("unavailable_value")

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("device_id"), style = MaterialTheme.typography.titleMedium)
                Text(deviceId, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(t("device_id"), deviceId))
                        Toast.makeText(context, t("copied_device"), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(t("copy_device"))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t("appearance"), style = MaterialTheme.typography.titleMedium)
                    Text(if (darkTheme) t("dark_mode") else t("light_mode"), style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = darkTheme, onCheckedChange = onThemeChanged)
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("VIP access", style = MaterialTheme.typography.titleMedium)
                Text(if (vipChecking && !vipActive) {
                    if (language == "en") "Checking VIP status…" else "VIP အခြေအနေ စစ်ဆေးနေသည်…"
                } else if (vipActive) {
                    if (language == "en") "Active${vipExpiresAt?.let { " · expires $it" }.orEmpty()}" else "VIP အသုံးပြုခွင့် ရှိသည်${vipExpiresAt?.let { " · သက်တမ်းကုန်ချိန် $it" }.orEmpty()}"
                } else vipMessage.ifBlank { if (language == "en") "Not active" else "VIP အသုံးပြုခွင့်မရှိပါ" }, color = if (vipActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onRefreshVip, enabled = !vipChecking, modifier = Modifier.fillMaxWidth()) { Text(if (vipChecking) t("loading") else if (language == "en") "Check VIP status" else "VIP အခြေအနေစစ်ဆေးရန်") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("language_setting"), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = language == "my",
                        onClick = { onLanguageChanged("my") },
                        label = { Text("မြန်မာ") },
                    )
                    FilterChip(
                        selected = language == "en",
                        onClick = { onLanguageChanged("en") },
                        label = { Text("English") },
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().clickable { openTelegram(context) },
            shape = RoundedCornerShape(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("contact"), style = MaterialTheme.typography.titleMedium)
                    Text(t("contact_telegram"), style = MaterialTheme.typography.bodyMedium)
                }
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

private fun openTelegram(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(TELEGRAM_URL)))
}
