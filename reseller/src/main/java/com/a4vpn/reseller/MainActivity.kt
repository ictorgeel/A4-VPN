package com.a4vpn.reseller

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.weight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
    var durationHours by rememberSaveable { mutableIntStateOf(24) }
    var snapshot by remember { mutableStateOf<VipSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var confirmRevoke by remember { mutableStateOf(false) }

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
            message = "Enter a Device ID first."
            return
        }
        if (!signedIn && credential.isBlank()) {
            message = "Enter your reseller token."
            return
        }
        busy = true
        message = ""
        scope.launch {
            try {
                val result = when (action) {
                    "status" -> api.status(credential, id)
                    "grant" -> api.grant(credential, id, durationHours)
                    else -> api.revoke(credential, id)
                }
                if (signInAfterStatus) {
                    withContext(Dispatchers.IO) { tokenStore.saveToken(credential) }
                    signedIn = true
                }
                snapshot = result
                message = when (action) {
                    "status" -> "VIP status checked."
                    "grant" -> "VIP granted or extended for $durationHours hours."
                    else -> "VIP access revoked."
                }
            } catch (error: Exception) {
                message = error.message ?: "Request failed. Try again."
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
                    Text("A4 Reseller", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("Scoped VIP access", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (signedIn) {
                    TextButton(onClick = {
                        scope.launch { withContext(Dispatchers.IO) { tokenStore.clearToken() } }
                        token = ""
                        signedIn = false
                        snapshot = null
                        message = "Signed out."
                    }) { Text("Sign out") }
                }
            }

            if (!signedIn) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Reseller sign-in", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("Use the reseller token issued by A4 Admin. Admin API keys are not used here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it.trim(); message = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Reseller token") },
                            placeholder = { Text("a4r_…") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                        )
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Device", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = deviceId,
                        onValueChange = { deviceId = it; snapshot = null; message = "" },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Device ID") },
                        placeholder = { Text("Enter or paste Device ID") },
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
                            Spacer(Modifier.height(0.dp))
                            Text("  Verify token & check status")
                        }
                    } else {
                        Text("Grant duration", fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            durationPresets.forEach { (hours, label) ->
                                FilterChip(
                                    selected = durationHours == hours,
                                    onClick = { durationHours = hours },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Button(
                            onClick = { submit("status") },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && deviceId.isNotBlank()
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp)
                            else androidx.compose.material3.Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Text("  Check VIP status")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { submit("grant") },
                                modifier = Modifier.weight(1f),
                                enabled = !busy && deviceId.isNotBlank()
                            ) {
                                Text("Grant / Extend VIP", textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = { confirmRevoke = true },
                                modifier = Modifier.weight(1f),
                                enabled = !busy && deviceId.isNotBlank(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Revoke VIP", textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VIP status", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    val status = snapshot
                    if (status == null) {
                        Text("Check a Device ID to load its current VIP status.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Text(
                            if (status.active) "ACTIVE VIP" else "NO ACTIVE VIP",
                            color = if (status.active) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Expiry: ${status.expiresAt ?: "Not set"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (message.isNotBlank()) {
                        Text(message, color = if (message.contains("failed", ignoreCase = true) || message.contains("rejected", ignoreCase = true) || message.contains("disabled", ignoreCase = true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Text(
                "Reseller access is limited to VIP status, grant/extend, and revoke. No server or Admin settings are available.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmRevoke) {
        AlertDialog(
            onDismissRequest = { confirmRevoke = false },
            title = { Text("Revoke VIP access?") },
            text = { Text("This will revoke VIP for the entered Device ID and record the action in A4 Admin Reseller Logs.") },
            confirmButton = {
                TextButton(onClick = { confirmRevoke = false; submit("revoke") }) {
                    Text("Revoke", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmRevoke = false }) { Text("Cancel") } }
        )
    }
}

private val durationPresets = listOf(
    1 to "1 hour",
    6 to "6 hours",
    24 to "1 day",
    168 to "7 days",
    720 to "30 days"
)
