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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TELEGRAM_USERNAME = "thantzin2002A"

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit,
    proxyAllApps: Boolean,
    proxyPackages: Set<String>,
    onProxyAllAppsChanged: (Boolean) -> Unit,
    onProxyPackageToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        ?.takeIf { it.isNotBlank() } ?: "မရရှိနိုင်ပါ"
    val launchableApps = remember(context) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { result ->
                val packageName = result.activityInfo?.packageName ?: return@mapNotNull null
                if (packageName == context.packageName) return@mapNotNull null
                packageName to result.loadLabel(context.packageManager).toString()
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Device ID", style = MaterialTheme.typography.titleMedium)
                Text(deviceId, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Device ID", deviceId))
                        Toast.makeText(context, "Device ID ကို ကူးယူပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Device ID ကူးယူရန်")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("နေ့ / ည အပြင်အဆင်", style = MaterialTheme.typography.titleMedium)
                    Text(if (darkTheme) "Dark mode" else "Light mode", style = MaterialTheme.typography.bodyMedium)
                }
                Switch(checked = darkTheme, onCheckedChange = onThemeChanged)
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("App proxy / routing", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Route all apps through VPN")
                        Text(if (proxyAllApps) "All apps" else "Selected apps only", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = proxyAllApps,
                        onCheckedChange = { enabled ->
                            if (enabled || proxyPackages.isNotEmpty()) onProxyAllAppsChanged(enabled)
                        },
                    )
                }
                Text("Select apps for selected-app mode. Changes apply on the next connection.", style = MaterialTheme.typography.bodySmall)
                if (proxyPackages.isEmpty()) {
                    Text("Choose at least one app before turning off all-app routing.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                launchableApps.forEach { (packageName, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onProxyPackageToggle(packageName) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = packageName in proxyPackages, onCheckedChange = { onProxyPackageToggle(packageName) })
                        Column {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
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
                    Text("ဆက်သွယ်ရန်", style = MaterialTheme.typography.titleMedium)
                    Text("Telegram မှတစ်ဆင့် ဆက်သွယ်ရန်", style = MaterialTheme.typography.bodyMedium)
                }
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

private fun openTelegram(context: Context) {
    val telegram = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("tg://resolve?domain=$TELEGRAM_USERNAME"))
    runCatching { context.startActivity(telegram) }.onFailure {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/$TELEGRAM_USERNAME")))
    }
}
