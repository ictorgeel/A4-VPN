package com.a4vpn.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

private const val TELEGRAM_USERNAME = "thantzin2002A"

private val SettingsBackgroundTop = Color(0xFF090617)
private val SettingsBackgroundMiddle = Color(0xFF140B2D)
private val SettingsBackgroundBottom = Color(0xFF0B071C)
private val SettingsCard = Color(0xFF1E1938)
private val SettingsCardAlt = Color(0xFF241D42)
private val SettingsBorder = Color(0xFF3B3266)
private val SettingsText = Color(0xFFF2EEFF)
private val SettingsMuted = Color(0xFFBDB5DA)
private val SettingsViolet = Color(0xFFA78BFA)
private val SettingsVioletBright = Color(0xFFC084FC)
private val SettingsLightBackgroundTop = Color(0xFFF0EEF5)
private val SettingsLightBackgroundMiddle = Color(0xFFEBE9F1)
private val SettingsLightBackgroundBottom = Color(0xFFE5E3ED)
private val SettingsLightCard = Color(0xFFF8F7FC)
private val SettingsLightCardAlt = Color(0xFFF2F0F8)
private val SettingsLightBorder = Color(0xFFC9C5D8)
private val SettingsLightText = Color(0xFF2C283B)
private val SettingsLightMuted = Color(0xFF5F596F)
private val SettingsLightViolet = Color(0xFF6547AA)

@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onThemeChanged: (Boolean) -> Unit,
    language: String,
    onLanguageChanged: (String) -> Unit,
    vipActive: Boolean,
    vipExpiresAt: String,
    vipChecking: Boolean,
    vipStatusMessage: String,
    vipCheckDetail: String?,
    onCheckVip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val t: (String) -> String = { AppStrings.text(it, language) }
    val settingsBackground = if (darkTheme) {
        listOf(SettingsBackgroundTop, SettingsBackgroundMiddle, SettingsBackgroundBottom)
    } else {
        listOf(SettingsLightBackgroundTop, SettingsLightBackgroundMiddle, SettingsLightBackgroundBottom)
    }
    val settingsText = if (darkTheme) SettingsText else SettingsLightText
    val settingsMuted = if (darkTheme) SettingsMuted else SettingsLightMuted
    val settingsViolet = if (darkTheme) SettingsViolet else SettingsLightViolet
    val settingsCardAlt = if (darkTheme) SettingsCardAlt else SettingsLightCardAlt
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        ?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: t("unavailable_value")

    Column(
        modifier = modifier.fillMaxSize()
            .background(Brush.verticalGradient(settingsBackground))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard(darkTheme = darkTheme) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsCardTitle(t("device_id"), Icons.Default.PhoneAndroid, darkTheme)
                Text(
                    deviceId,
                    color = settingsText,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(t("device_id"), deviceId))
                        Toast.makeText(context, t("copied_device"), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = settingsViolet,
                        contentColor = if (darkTheme) Color(0xFF160D2E) else Color.White,
                    ),
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(t("copy_device"), fontWeight = FontWeight.Bold)
                }
            }
        }

        SettingsCard(fill = settingsCardAlt, darkTheme = darkTheme) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsCardTitle(t("vip_status"), Icons.Default.EmojiEvents, darkTheme)
                Text(
                    t(vipStatusMessage),
                    color = if (vipActive) {
                        if (darkTheme) Color(0xFF6EE7B7) else Color(0xFF126B4B)
                    } else {
                        settingsMuted
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (vipExpiresAt.isNotBlank()) {
                    Text(
                        "${if (language == "my") "သက်တမ်းကုန်မည့်အချိန်" else "Expires"}: $vipExpiresAt",
                        color = settingsMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!vipCheckDetail.isNullOrBlank()) {
                    Text(
                        vipCheckDetail,
                        color = settingsMuted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onCheckVip,
                    enabled = !vipChecking,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, settingsViolet.copy(alpha = 0.85f)),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp), tint = settingsViolet)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (vipChecking) t("vip_checking") else t("check_vip"),
                        color = settingsText,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        SettingsCard(darkTheme = darkTheme) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsCardTitle(t("appearance"), darkTheme = darkTheme)
                    Text(
                        if (darkTheme) t("dark_mode") else t("light_mode"),
                        color = settingsMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Switch(
                    checked = darkTheme,
                    onCheckedChange = onThemeChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF160D2E),
                        checkedTrackColor = settingsViolet,
                        checkedBorderColor = settingsViolet,
                        uncheckedThumbColor = if (darkTheme) SettingsMuted else SettingsLightMuted,
                        uncheckedTrackColor = if (darkTheme) Color(0xFF332A51) else Color(0xFFDDD8E7),
                        uncheckedBorderColor = if (darkTheme) SettingsBorder else SettingsLightBorder,
                    ),
                )
            }
        }

        SettingsCard(darkTheme = darkTheme) {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                SettingsCardTitle(if (language == "en") "Language" else t("language_setting"), Icons.Default.Language, darkTheme)
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    LanguagePill(
                        label = "မြန်မာ",
                        selected = language == "my",
                        darkTheme = darkTheme,
                        onClick = { onLanguageChanged("my") },
                    )
                    LanguagePill(
                        label = "English",
                        selected = language == "en",
                        darkTheme = darkTheme,
                        onClick = { onLanguageChanged("en") },
                    )
                }
            }
        }

        SettingsCard(modifier = Modifier.clickable { openTelegram(context) }, darkTheme = darkTheme) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (darkTheme) Color(0x332E1D58) else Color(0xFFEDE7F5),
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = null,
                        tint = settingsViolet,
                        modifier = Modifier.padding(9.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsCardTitle(t("contact"), darkTheme = darkTheme)
                    Text(
                        t("contact_telegram"),
                        color = settingsMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("›", color = settingsViolet, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Light)
            }
        }
    }
}

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    fill: Color? = null,
    darkTheme: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val lightMode = !darkTheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = fill ?: if (lightMode) SettingsLightCard else SettingsCard),
        border = BorderStroke(1.dp, if (lightMode) SettingsLightBorder else SettingsBorder.copy(alpha = 0.9f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), content = content)
    }
}

@Composable
private fun SettingsCardTitle(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    darkTheme: Boolean,
) {
    val lightMode = !darkTheme
    val textColor = if (lightMode) SettingsLightText else SettingsText
    val iconColor = if (lightMode) SettingsLightViolet else SettingsViolet
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        icon?.let {
            Icon(it, contentDescription = null, tint = iconColor, modifier = Modifier.size(19.dp))
        }
        Text(
            text,
            color = textColor,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LanguagePill(label: String, selected: Boolean, darkTheme: Boolean, onClick: () -> Unit) {
    val lightMode = !darkTheme
    val violet = if (lightMode) SettingsLightViolet else SettingsViolet
    val muted = if (lightMode) SettingsLightMuted else SettingsMuted
    val border = if (lightMode) SettingsLightBorder else SettingsBorder
    val selectedForeground = if (lightMode) Color.White else Color(0xFF160D2E)
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) violet else if (lightMode) Color(0xFFE7E3EF) else Color(0x33211B40),
        border = if (selected) null else BorderStroke(1.dp, border),
    ) {
        Row(
            Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected) Text("✓", color = selectedForeground, fontWeight = FontWeight.Bold)
            Text(label, color = if (selected) selectedForeground else muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

private fun openTelegram(context: Context) {
    val telegram = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("tg://resolve?domain=$TELEGRAM_USERNAME"))
    runCatching { context.startActivity(telegram) }.onFailure {
        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/$TELEGRAM_USERNAME")))
    }
}
