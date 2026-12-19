package com.a4vpn.reseller

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ResellerColors = darkColorScheme(
    primary = Color(0xFFB49AFF),
    onPrimary = Color(0xFF1B1230),
    secondary = Color(0xFF7CE0B7),
    background = Color(0xFF100F16),
    surface = Color(0xFF1B1924),
    surfaceVariant = Color(0xFF282532),
    error = Color(0xFFFF8B91)
)

private const val MAX_DURATION_HOURS = 2_147_483_647L
private const val MAX_DURATION_DAYS = MAX_DURATION_HOURS / 24L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tokenStore = ResellerTokenStore(applicationContext)
        setContent {
            MaterialTheme(colorScheme = ResellerColors) {
                ResellerScreen(tokenStore)
            }
        }
    }
}

@Composable
private fun ResellerScreen(tokenStore: ResellerTokenStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { ResellerApi() }
    var token by remember { mutableStateOf("") }
    var tokenLoaded by remember { mutableStateOf(false) }
    var signedIn by remember { mutableStateOf(false) }
    var deviceId by rememberSaveable { mutableStateOf("") }
    var presetDurationHours by rememberSaveable { mutableStateOf(24L) }
    var customDuration by rememberSaveable { mutableStateOf("") }
    var customUnit by rememberSaveable { mutableStateOf("hours") }
    var useCustomDuration by rememberSaveable { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<VipSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var messageIsError by remember { mutableStateOf(false) }
    var confirmRevoke by remember { mutableStateOf(false) }

    val customValue = customDuration.toLongOrNull()
    val customMax = if (customUnit == "days") MAX_DURATION_DAYS else MAX_DURATION_HOURS
    val customErrorRes = if (!useCustomDuration || customDuration.isBlank()) null else when {
        customValue == null -> R.string.error_duration_number
        customValue <= 0 -> R.string.error_duration_positive
        customValue > customMax -> R.string.error_duration_limit
        else -> null
    }
    val customHours = customValue?.takeIf { it > 0 && it <= customMax }?.let {
        if (customUnit == "days") it * 24L else it
    }
    val selectedDurationHours = if (useCustomDuration) customHours else presetDurationHours

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { tokenStore.readToken() }
        if (saved.isNotBlank()) {
            token = saved
            signedIn = true
        }
        tokenLoaded = true
    }

    fun submit(action: String, signInAfterStatus: Boolean = false) {
        val id = deviceId.trim()
        val credential = token.trim()
        if (id.isBlank()) {
            message = context.getString(R.string.error_device_id_required)
            messageIsError = true
            return
        }
        if (!signedIn && credential.isBlank()) {
            message = context.getString(R.string.error_token_required)
            messageIsError = true
            return
        }
        val grantHours = if (action == "grant") selectedDurationHours else null
        if (action == "grant" && grantHours == null) {
            message = context.getString(customErrorRes ?: R.string.error_duration_positive)
            messageIsError = true
            return
        }
        busy = true
        message = ""
        messageIsError = false
        scope.launch {
            try {
                val result = when (action) {
                    "status" -> api.status(credential, id)
                    "grant" -> api.grant(credential, id, grantHours!!)
                    else -> api.revoke(credential, id)
                }
                if (signInAfterStatus) {
                    withContext(Dispatchers.IO) { tokenStore.saveToken(credential) }
                    signedIn = true
                }
                snapshot = result
                message = when (action) {
                    "status" -> context.getString(R.string.message_status_checked)
                    "grant" -> context.getString(R.string.message_vip_granted, durationLabel(context, grantHours!!))
                    else -> context.getString(R.string.message_vip_revoked)
                }
                messageIsError = false
            } catch (error: Exception) {
                message = localizedError(context, error)
                messageIsError = true
                if (error is ResellerAuthException && signedIn) {
                    withContext(Dispatchers.IO) { tokenStore.clearToken() }
                    signedIn = false
                    token = ""
                    snapshot = null
                }
            } finally {
                busy = false
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Default.VpnKey,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.scope_label), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (signedIn) {
                    TextButton(onClick = {
                        scope.launch { withContext(Dispatchers.IO) { tokenStore.clearToken() } }
                        token = ""
                        signedIn = false
                        snapshot = null
                        message = context.getString(R.string.message_signed_out)
                        messageIsError = false
                    }) { Text(stringResource(R.string.sign_out)) }
                }
            }

            if (!signedIn) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.sign_in_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.sign_in_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it.trim(); message = ""; messageIsError = false },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.reseller_token)) },
                            placeholder = { Text(stringResource(R.string.token_placeholder)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                        )
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.device_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = deviceId,
                        onValueChange = { deviceId = it; snapshot = null; message = ""; messageIsError = false },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.device_id)) },
                        placeholder = { Text(stringResource(R.string.device_id_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                    )
                    if (!signedIn) {
                        Button(
                            onClick = { submit("status", signInAfterStatus = true) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = tokenLoaded && !busy && token.isNotBlank() && deviceId.isNotBlank()
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                            else androidx.compose.material3.Icon(Icons.Default.Lock, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.verify_and_check))
                        }
                    } else {
                        Text(stringResource(R.string.grant_duration), fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.forEach { (hours, labelRes) ->
                                FilterChip(
                                    selected = !useCustomDuration && presetDurationHours == hours,
                                    onClick = { presetDurationHours = hours; useCustomDuration = false; message = ""; messageIsError = false },
                                    label = { Text(stringResource(labelRes)) }
                                )
                            }
                        }
                        Text(stringResource(R.string.custom_duration), fontWeight = FontWeight.Medium)
                        OutlinedTextField(
                            value = customDuration,
                            onValueChange = { value ->
                                customDuration = value.filter(Char::isDigit).take(19)
                                useCustomDuration = true
                                message = ""
                                messageIsError = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.custom_amount)) },
                            placeholder = { Text(stringResource(R.string.custom_amount_placeholder)) },
                            singleLine = true,
                            isError = customErrorRes != null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = customUnit == "hours",
                                onClick = { customUnit = "hours"; useCustomDuration = true; message = ""; messageIsError = false },
                                label = { Text(stringResource(R.string.unit_hours)) }
                            )
                            FilterChip(
                                selected = customUnit == "days",
                                onClick = { customUnit = "days"; useCustomDuration = true; message = ""; messageIsError = false },
                                label = { Text(stringResource(R.string.unit_days)) }
                            )
                        }
                        if (customErrorRes != null) {
                            Text(stringResource(customErrorRes), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = { submit("status") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && deviceId.isNotBlank()
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                            else androidx.compose.material3.Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.check_vip_status))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { submit("grant") },
                                modifier = Modifier.weight(1f),
                                enabled = !busy && deviceId.isNotBlank() && selectedDurationHours != null
                            ) {
                                Text(stringResource(R.string.grant_extend_vip), textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = { confirmRevoke = true },
                                modifier = Modifier.weight(1f),
                                enabled = !busy && deviceId.isNotBlank(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text(stringResource(R.string.revoke_vip), textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.vip_status), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    val status = snapshot
                    if (status == null) {
                        Text(stringResource(R.string.status_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(
                            stringResource(if (status.active) R.string.status_active else R.string.status_inactive),
                            color = if (status.active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.expiry_line, status.expiresAt ?: context.getString(R.string.expiry_not_set)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (message.isNotBlank()) {
                        Text(message, color = if (messageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text(
                stringResource(R.string.scope_footer),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmRevoke) {
        AlertDialog(
            onDismissRequest = { confirmRevoke = false },
            title = { Text(stringResource(R.string.revoke_dialog_title)) },
            text = { Text(stringResource(R.string.revoke_dialog_message)) },
            confirmButton = {
                TextButton(onClick = { confirmRevoke = false; submit("revoke") }) {
                    Text(stringResource(R.string.revoke), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmRevoke = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

private fun durationLabel(context: Context, hours: Long): String =
    if (hours % 24L == 0L) context.getString(R.string.duration_days_label, hours / 24L)
    else context.getString(R.string.duration_hours_label, hours)

private fun localizedError(context: Context, error: Throwable): String = when (error) {
    is ResellerAuthException -> context.getString(R.string.error_token_rejected)
    is ResellerApiException -> when (error.code) {
        "reseller_disabled" -> context.getString(R.string.error_reseller_disabled)
        "invalid_reseller_token" -> context.getString(R.string.error_token_rejected)
        "invalid_device_id" -> context.getString(R.string.error_invalid_device_id)
        "invalid_duration" -> context.getString(R.string.error_invalid_duration)
        "duration_limit_exceeded" -> context.getString(R.string.error_duration_limit)
        else -> context.getString(R.string.error_request_http, error.httpStatus)
    }
    else -> context.getString(R.string.error_request_failed)
}

private val durationPresets = listOf(
    1L to R.string.preset_1h,
    6L to R.string.preset_6h,
    24L to R.string.preset_1d,
    168L to R.string.preset_7d,
    720L to R.string.preset_30d
)
