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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    githubToken: String,
    onGithubTokenChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var tokenText by remember(githubToken) { mutableStateOf(githubToken) }
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        ?.takeIf { it.isNotBlank() } ?: "မရရှိနိုင်ပါ"

    Column(
        modifier = modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Device ID", style = MaterialTheme.typography.titleMedium)
                Text(
                    deviceId,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("GitHub ဆာဗာစာရင်း", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Repository သည် private ဖြစ်ပါက Contents: read ခွင့်ရှိသော GitHub token ထည့်ပါ။ Token ကို ဤဖုန်း၏ app storage ထဲတွင်သာ သိမ်းထားပါသည်။",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = tokenText,
                    onValueChange = { tokenText = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("GitHub token") },
                )
                Button(
                    onClick = {
                        onGithubTokenChanged(tokenText)
                        Toast.makeText(context, "GitHub token ကို သိမ်းပြီးပါပြီ။ Refresh ပြန်လုပ်ပါ။", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Token သိမ်းရန်") }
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
