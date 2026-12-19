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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.a4vpn.app.BuildConfig
import com.a4vpn.app.ui.UiMessage

private const val TELEGRAM_URL = "https://t.me/a4vpn_official"

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit,
    language: String,
    onLanguageChanged: (String) -> Unit,
    vipActive: Boolean,
    vipExpiresAt: String?,
    vipMessage: UiMessage?,
    vipChecking: Boolean,
    onRefreshVip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val t: (String) -> String = { AppStrings.text(it, language) }
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        ?.takeIf { it.isNotBlank() } ?: t("device_id_unavailable")
    val vipStatus = when {
        vipChecking && !vipActive -> t("vip_checking")
        vipActive && !vipExpiresAt.isNullOrBlank() -> AppStrings.text("vip_active_until", language, vipExpiresAt)
        vipActive -> t("vip_active")
        else -> vipMessage?.resolve(language) ?: t("vip_inactive")
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard {
            Text(t("device_id"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(deviceId, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Button(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText(t("device_id"), deviceId))
                    Toast.makeText(context, t("device_id_copied"), Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(t("copy_device_id"))
            }
        }

        SettingsCard {
            Text(t("appearance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = !darkTheme,
                    onClick = { onThemeChanged(false) },
                    modifier = Modifier.weight(1f),
                    label = { Text(t("light_mode"), fontWeight = FontWeight.SemiBold) },
                )
                FilterChip(
                    selected = darkTheme,
                    onClick = { onThemeChanged(true) },
                    modifier = Modifier.weight(1f),
                    label = { Text(t("dark_mode"), fontWeight = FontWeight.SemiBold) },
                )
            }
        }

        SettingsCard {
            Text(t("vip_status_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(vipStatus, color = if (vipActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onRefreshVip, enabled = !vipChecking, modifier = Modifier.fillMaxWidth()) {
                Text(if (vipChecking) t("loading") else t("refresh_vip"))
            }
        }

        SettingsCard {
            Text(t("language_setting"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = language == "my",
                    onClick = { onLanguageChanged("my") },
                    modifier = Modifier.weight(1f),
                    label = { Text(t("myanmar"), fontWeight = FontWeight.SemiBold) },
                )
                FilterChip(
                    selected = language == "en",
                    onClick = { onLanguageChanged("en") },
                    modifier = Modifier.weight(1f),
                    label = { Text(t("english"), fontWeight = FontWeight.SemiBold) },
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().clickable { openTelegram(context) },
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("contact"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(t("contact_telegram"), style = MaterialTheme.typography.bodyMedium)
                }
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
        }
        Text(
            "A4 VPN · ${AppStrings.text("app_version", language, BuildConfig.VERSION_NAME)}",
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

private fun openTelegram(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(TELEGRAM_URL)))
}
