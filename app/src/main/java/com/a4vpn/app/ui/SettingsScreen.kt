package com.a4vpn.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.a4vpn.app.BuildConfig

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
    val vipInactiveStatus = when {
        vipChecking && !vipActive -> t("vip_checking")
        else -> vipMessage?.resolve(language) ?: t("vip_inactive")
    }

    Column(modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsCard(leadingIcon = {
                Icon(Icons.Default.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            }) {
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

            SettingsCard(leadingIcon = {
                Icon(
                    if (darkTheme) Icons.Default.DarkMode else Icons.Default.WbSunny,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(25.dp),
                )
            }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t("appearance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(t("appearance_subtitle"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = darkTheme, onCheckedChange = onThemeChanged)
                }
            }

            SettingsCard(leadingIcon = { CrownIcon() }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("vip_status_title"), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                        Text("VIP", modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                if (vipActive) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(t("vip_active_label"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (!vipExpiresAt.isNullOrBlank()) {
                        Text(
                            AppStrings.text("vip_expiry_line", language, vipExpiresAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(vipInactiveStatus, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = onRefreshVip,
                    enabled = !vipChecking,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Text(if (vipChecking) t("loading") else t("refresh_vip"), fontWeight = FontWeight.SemiBold)
                }
            }

            SettingsCard(leadingIcon = {
                Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            }) {
                Text(t("language_setting"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = language == "my",
                        onClick = { onLanguageChanged("my") },
                        modifier = Modifier.weight(1f).height(42.dp),
                        label = { Text(if (language == "my") "✓ ${t("myanmar")}" else t("myanmar"), fontWeight = FontWeight.SemiBold) },
                    )
                    FilterChip(
                        selected = language == "en",
                        onClick = { onLanguageChanged("en") },
                        modifier = Modifier.weight(1f).height(42.dp),
                        label = { Text(if (language == "en") "✓ ${t("english")}" else t("english"), fontWeight = FontWeight.SemiBold) },
                    )
                }
            }

            SettingsCard(
                leadingIcon = {
                    Icon(Icons.Default.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
                },
                modifier = Modifier.clickable { openTelegram(context) },
                trailing = {
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
            ) {
                Text(t("contact"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(t("contact_telegram"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "A4 VPN · ${AppStrings.text("app_version", language, BuildConfig.VERSION_NAME)}",
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun SettingsCard(
    leadingIcon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leadingIcon()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
            trailing?.invoke()
        }
    }
}

@Composable
private fun CrownIcon() {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(26.dp)) {
        val w = size.width
        val h = size.height
        val crown = Path().apply {
            moveTo(w * 0.08f, h * 0.29f)
            lineTo(w * 0.34f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.67f, h * 0.46f)
            lineTo(w * 0.93f, h * 0.25f)
            lineTo(w * 0.82f, h * 0.78f)
            lineTo(w * 0.18f, h * 0.78f)
            close()
        }
        drawPath(crown, color)
        drawLine(color.copy(alpha = 0.65f), Offset(w * 0.19f, h * 0.66f), Offset(w * 0.82f, h * 0.66f), strokeWidth = w * 0.06f)
        listOf(Offset(w * 0.08f, h * 0.25f), Offset(w * 0.50f, h * 0.10f), Offset(w * 0.93f, h * 0.22f)).forEach {
            drawCircle(color, radius = w * 0.07f, center = it)
        }
        drawPath(crown, color.copy(alpha = 0.0f), style = Stroke(width = w * 0.055f))
    }
}

private fun openTelegram(context: Context) {
    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(TELEGRAM_URL)))
}
