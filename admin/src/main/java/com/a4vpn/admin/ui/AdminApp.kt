package com.a4vpn.admin.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.a4vpn.admin.AdminViewModel
import com.a4vpn.admin.AdminUiState
import com.a4vpn.admin.model.RepoSettings
import com.a4vpn.admin.model.ServerDraft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminApp(vm: AdminViewModel) {
    val state by vm.state.collectAsState()
    var tab by remember { mutableStateOf(if (state.token.isBlank()) 0 else 1) }
    val titles = listOf("Settings", "Configs", "Device ID Access", "Resellers", "Audit Logs")
    Scaffold(
        topBar = { TopAppBar(title = { Text("A4 Admin · ${titles[tab]}") }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Settings") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Lock, null) }, label = { Text("Configs") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.Visibility, null) }, label = { Text("Devices") })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = { Icon(Icons.Default.Add, null) }, label = { Text("Resellers") })
                NavigationBarItem(selected = tab == 4, onClick = { tab = 4 }, icon = { Icon(Icons.Default.Refresh, null) }, label = { Text("Logs") })
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.busy) CircularProgressIndicator(Modifier.padding(12.dp))
            state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) }
            when (tab) {
                0 -> SettingsScreen(vm, state.settings, state.token, state.workerBaseUrl, state.adminSecret)
                1 -> ServersScreen(vm, state)
                2 -> DeviceAccessScreen(vm, state)
                3 -> ResellersScreen(vm, state)
                else -> AuditLogsScreen(vm, state)
            }
        }
    }
}

@Composable
private fun SettingsScreen(vm: AdminViewModel, settings: RepoSettings, savedToken: String, savedWorkerBase: String, savedAdminSecret: String) {
    var owner by remember(settings.owner) { mutableStateOf(settings.owner) }
    var repo by remember(settings.repo) { mutableStateOf(settings.repo) }
    var branch by remember(settings.branch) { mutableStateOf(settings.branch) }
    var path by remember(settings.path) { mutableStateOf(settings.path) }
    var token by remember(savedToken) { mutableStateOf(savedToken) }
    var showToken by remember { mutableStateOf(false) }
    var workerBase by remember(savedWorkerBase) { mutableStateOf(savedWorkerBase) }
    var adminSecret by remember(savedAdminSecret) { mutableStateOf(savedAdminSecret) }
    var showAdminSecret by remember { mutableStateOf(false) }
    val current = RepoSettings(owner, repo, branch, path)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("GitHub Contents API", style = MaterialTheme.typography.titleLarge)
        Text("Token is stored locally in encrypted private preferences. It is never written to a config file.")
        Field("GitHub Owner", owner) { owner = it }
        Field("Repository", repo) { repo = it }
        Field("Branch", branch) { branch = it }
        Field("File Path", path) { path = it }
        OutlinedTextField(token, { token = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Personal Access Token") }, singleLine = true, visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton({ showToken = !showToken }) { Icon(if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) } })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !vm.state.value.busy, onClick = { vm.updateSettings(current, token); vm.saveCredentials(); vm.testConnection() }) { Icon(Icons.Default.Lock, null); Spacer(Modifier.padding(3.dp)); Text("Test Connection") }
            OutlinedButton(onClick = { vm.updateSettings(current, token); vm.saveCredentials() }) { Icon(Icons.Default.Save, null); Spacer(Modifier.padding(3.dp)); Text("Save Settings") }
        }
        Text("Required token permissions: Contents read/write for this repository.", style = MaterialTheme.typography.bodySmall)
        Text("VIP Worker API", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        Text("Admin Secret is stored locally in Android EncryptedSharedPreferences and is sent only in the X-Admin-Secret request header.", style = MaterialTheme.typography.bodySmall)
        Field("VIP API base URL", workerBase) { workerBase = it }
        OutlinedTextField(adminSecret, { adminSecret = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Admin Secret") }, singleLine = true, visualTransformation = if (showAdminSecret) VisualTransformation.None else PasswordVisualTransformation(), trailingIcon = { IconButton({ showAdminSecret = !showAdminSecret }) { Icon(if (showAdminSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) } })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.updateWorkerBaseUrl(workerBase); vm.updateAdminSecret(adminSecret); vm.saveWorkerSettings() }) { Icon(Icons.Default.Save, null); Spacer(Modifier.padding(3.dp)); Text("Save API Settings") }
            OutlinedButton(onClick = { vm.updateWorkerBaseUrl(workerBase); vm.updateAdminSecret(adminSecret); vm.testWorkerConnection() }) { Text("Test Worker API") }
        }
    }
}

@Composable
private fun ServersScreen(vm: AdminViewModel, state: AdminUiState) {
    var mode by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = mode) {
            Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text("Form") })
            Tab(selected = mode == 1, onClick = { mode = 1 }, text = { Text("JSON") })
        }
        if (mode == 0) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Default.Refresh, null); Text("Load") }
                    Button(onClick = vm::push, enabled = state.document != null && state.sha != null && state.editingIndex == null && !state.busy) { Icon(Icons.Default.Upload, null); Text("Save & Push") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.beginAdd("Free") }, enabled = state.document != null && !state.busy) { Icon(Icons.Default.Add, null); Text("Add Free") }
                    OutlinedButton(onClick = { vm.beginAdd("VIP") }, enabled = state.document != null && !state.busy) { Icon(Icons.Default.Add, null); Text("Add VIP") }
                }
                if (state.document == null) {
                    Text("Load a4_config.json from Settings first.", modifier = Modifier.padding(12.dp))
                } else if (state.editingIndex != null) {
                    ServerEditor(
                        initial = vm.draftForEditor(),
                        onCancel = vm::closeEditor,
                        onSave = vm::saveDraft,
                    )
                } else {
                    val freeServers = state.servers.withIndex().filter { !it.value.accessTier.equals("VIP", true) }
                    val vipServers = state.servers.withIndex().filter { it.value.accessTier.equals("VIP", true) }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                        item { Text("Free Servers (${freeServers.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                        itemsIndexed(freeServers) { _, entry ->
                            AdminServerCard(vm, state, entry.index, entry.value)
                        }
                        item { Text("VIP Servers (${vipServers.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp)) }
                        itemsIndexed(vipServers) { _, entry ->
                            AdminServerCard(vm, state, entry.index, entry.value)
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                OutlinedTextField(
                    value = state.jsonText,
                    onValueChange = vm::updateJsonText,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    label = { Text("Config JSON") },
                    placeholder = { Text("Paste or type your JSON here") },
                    minLines = 8,
                )
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { vm.validateJson() }, enabled = state.jsonText.isNotBlank() && !state.busy, modifier = Modifier.weight(1f)) { Text("Validate") }
                    OutlinedButton(onClick = { vm.applyJson() }, enabled = state.jsonText.isNotBlank() && !state.busy, modifier = Modifier.weight(1f)) { Text("Apply") }
                    Button(onClick = vm::pushJson, enabled = state.sha != null && state.jsonText.isNotBlank() && !state.busy, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Upload, null); Text("Save") }
                }
                if (state.document == null) Text("Load a4_config.json from Settings before applying or saving.", modifier = Modifier.padding(8.dp))
            }
        }
    }
}

@Composable
private fun AdminServerCard(vm: AdminViewModel, state: AdminUiState, index: Int, server: ServerDraft) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(server.tag.ifBlank { if (server.protocol == "SSH") "SSH Payload" else "Unnamed ${server.protocol}" }, style = MaterialTheme.typography.titleMedium)
                    Text("${server.accessTier} · ${server.protocol} · ${server.server}:${server.port} · ${if (server.enabled) "ACTIVE" else "DISABLED"}", style = MaterialTheme.typography.bodySmall)
                    if (server.protocol != "SSH") Text("${server.network} · TLS ${if (server.tls) "on" else "off"}", style = MaterialTheme.typography.bodySmall)
                }
                Switch(server.enabled, { vm.toggle(index) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(enabled = index > 0, onClick = { vm.move(index, index - 1) }) { Icon(Icons.Default.ArrowUpward, "Move up") }
                IconButton(enabled = index < state.servers.lastIndex, onClick = { vm.move(index, index + 1) }) { Icon(Icons.Default.ArrowDownward, "Move down") }
                IconButton(onClick = { vm.beginEdit(index) }) { Icon(Icons.Default.Edit, "Edit") }
                IconButton(onClick = { vm.delete(index) }) { Icon(Icons.Default.Delete, "Delete") }
            }
        }
    }
}

@Composable
private fun DeviceAccessScreen(vm: AdminViewModel, state: AdminUiState) {
    var deviceId by remember(state.selectedDeviceId) { mutableStateOf(state.selectedDeviceId) }
    var durationValue by remember { mutableStateOf("30") }
    var durationUnit by remember { mutableStateOf("days") }
    var expiresAt by remember { mutableStateOf("") }
    var confirmRevoke by remember { mutableStateOf(false) }
    val visibleDevices = state.devices.filter { deviceId.isBlank() || it.deviceId.contains(deviceId.trim(), ignoreCase = true) }

    if (confirmRevoke) {
        AlertDialog(
            onDismissRequest = { confirmRevoke = false },
            title = { Text("Revoke VIP access?") },
            text = { Text("This will revoke VIP access for device $deviceId immediately.") },
            confirmButton = { TextButton(onClick = { confirmRevoke = false; vm.changeVip("revoke", deviceId, "", "days") }) { Text("Revoke") } },
            dismissButton = { TextButton(onClick = { confirmRevoke = false }) { Text("Cancel") } },
        )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Device ID Access", style = MaterialTheme.typography.titleLarge)
        Text("Load devices from the Worker or look up any device ID. Admin changes use authenticated Worker routes.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(deviceId, { deviceId = it; vm.setSelectedDeviceId(it) }, modifier = Modifier.fillMaxWidth(), label = { Text("Device ID / filter") }, singleLine = true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::loadDevices, enabled = !state.busy, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Refresh, null); Text("Load devices") }
            Button(onClick = { vm.lookupDevice(deviceId) }, enabled = !state.busy && deviceId.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Lookup ID") }
        }
        state.lookupStatus?.let { status ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${status.deviceId} · ${status.status.uppercase()}", style = MaterialTheme.typography.titleSmall)
                    Text("Expires: ${status.expiresAt.ifBlank { "—" }}")
                    Text("Remaining: ${status.remainingDays} days (${status.remainingSeconds} seconds)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("VIP entitlement", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("days", "months", "years", "custom").forEach { unit ->
                FilterChip(selected = durationUnit == unit, onClick = { durationUnit = unit }, label = { Text(unit.replaceFirstChar { it.uppercase() }) })
            }
        }
        if (durationUnit == "custom") {
            OutlinedTextField(expiresAt, { expiresAt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Custom expires_at (ISO-8601)") }, placeholder = { Text("2027-01-22T14:49:33Z") }, singleLine = true)
        } else {
            OutlinedTextField(durationValue, { durationValue = it.filter(Char::isDigit) }, modifier = Modifier.fillMaxWidth(), label = { Text("Duration ${durationUnit}") }, singleLine = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(enabled = !state.busy, onClick = { vm.changeVip("grant", deviceId, durationValue, durationUnit, if (durationUnit == "custom") expiresAt else "") }, modifier = Modifier.weight(1f)) { Text("Grant") }
            OutlinedButton(enabled = !state.busy, onClick = { vm.changeVip("extend", deviceId, durationValue, durationUnit, if (durationUnit == "custom") expiresAt else "") }, modifier = Modifier.weight(1f)) { Text("Extend") }
            OutlinedButton(enabled = !state.busy && deviceId.isNotBlank(), onClick = { confirmRevoke = true }, modifier = Modifier.weight(1f)) { Text("Revoke") }
        }
        Text("Devices (${visibleDevices.size})", style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(visibleDevices) { _, device ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(device.deviceId, style = MaterialTheme.typography.titleSmall)
                            Text("${device.planName} · ${if (device.active) "ACTIVE" else "EXPIRED"}", style = MaterialTheme.typography.bodySmall)
                            Text("Expires: ${device.expiresAt.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { deviceId = device.deviceId; vm.setSelectedDeviceId(device.deviceId) }) { Text("Select") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResellersScreen(vm: AdminViewModel, state: AdminUiState) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Resellers", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, modifier = Modifier.weight(1f), label = { Text("New reseller name") }, singleLine = true)
            Button(onClick = { vm.createReseller(name); name = "" }, enabled = !state.busy && name.isNotBlank()) { Icon(Icons.Default.Add, null); Text("Create") }
        }
        state.createdResellerToken?.let { token ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Reseller created — copy this token now", style = MaterialTheme.typography.titleSmall)
                    Text(token, style = MaterialTheme.typography.bodyMedium)
                    Text("This token is shown only in this session. Treat it as a credential.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = vm::clearCreatedResellerToken) { Text("Dismiss") }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Resellers (${state.resellers.size})", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = vm::loadResellers, enabled = !state.busy) { Icon(Icons.Default.Refresh, null); Text("Refresh") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(state.resellers) { _, reseller ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(reseller.name.ifBlank { "Reseller ${reseller.id}" }, style = MaterialTheme.typography.titleMedium)
                        Text("ID ${reseller.id} · ${if (reseller.isActive) "ACTIVE" else "INACTIVE"}", style = MaterialTheme.typography.bodySmall)
                        Text("Created: ${reseller.createdAt.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogsScreen(vm: AdminViewModel, state: AdminUiState) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Audit / Reseller Logs", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = vm::loadAuditLogs, enabled = !state.busy) { Icon(Icons.Default.Refresh, null); Text("Refresh") }
        }
        Text("${state.auditLogs.size} entries from the Worker", style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(state.auditLogs) { _, log ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${log.action.uppercase()} · ${log.deviceId.ifBlank { "—" }}", style = MaterialTheme.typography.titleSmall)
                        Text("Reseller: ${log.resellerName.ifBlank { log.resellerId.ifBlank { "Admin" } }} · Duration: ${log.duration}", style = MaterialTheme.typography.bodySmall)
                        Text("Expiry: ${log.expiresAt.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                        Text("Created: ${log.createdAt.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerEditor(initial: ServerDraft, onCancel: () -> Unit, onSave: (ServerDraft) -> Unit) {
    var form by remember(initial) { mutableStateOf(initial) }
    val protocols = ServerDraft.protocols
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (initial.protocol == "SSH" && initial.payload.isNotBlank()) "Edit server" else "Server configuration", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = { onSave(form) }) { Text("Save") }
            }
        }
        GroupTitle("Protocol")
        ChipChoices("Protocol", form.protocol, protocols) { form = form.copy(protocol = it) }
        GroupTitle("Access tier")
        ChipChoices("Server section", form.accessTier, listOf("Free", "VIP")) { form = form.copy(accessTier = it) }

        if (form.protocol.equals("SSH", ignoreCase = true)) {
            GroupTitle("SSH connection")
            Field("Tag / name", form.tag) { form = form.copy(tag = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Host / address", form.server, Modifier.weight(1.3f)) { form = form.copy(server = it) }
                Field("Port", form.port, Modifier.weight(0.7f)) { form = form.copy(port = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Username", form.username, Modifier.weight(1f)) { form = form.copy(username = it) }
                Field("Password", form.password, Modifier.weight(1f)) { form = form.copy(password = it) }
            }
            OutlinedTextField(
                value = form.privateKey,
                onValueChange = { form = form.copy(privateKey = it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Private key (optional)") },
                minLines = 3,
            )
            GroupTitle("SSH Payload")
            OutlinedTextField(
                value = form.payload,
                onValueChange = { form = form.copy(payload = it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Payload") },
                minLines = 4,
            )
        } else {
            GroupTitle("Server")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Tag / name", form.tag, Modifier.weight(1f)) { form = form.copy(tag = it) }
                Field("Host / address", form.server, Modifier.weight(1.35f)) { form = form.copy(server = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Field("Port", form.port, Modifier.weight(1f)) { form = form.copy(port = it) }
                Column(Modifier.weight(1f)) { ChipChoices("Status", if (form.enabled) "Enabled" else "Disabled", listOf("Enabled", "Disabled")) { form = form.copy(enabled = it == "Enabled") } }
            }
            when (form.protocol) {
                "VLESS", "Xray" -> {
                    GroupTitle("Identity & transport")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("UUID", form.uuid, Modifier.weight(1.2f)) { form = form.copy(uuid = it) }
                        Field("Flow", form.flow, Modifier.weight(1f)) { form = form.copy(flow = it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Encryption", form.encryption, Modifier.weight(1f)) { form = form.copy(encryption = it) }
                        if (form.protocol == "Xray") Field("Xray security", form.security, Modifier.weight(1f)) { form = form.copy(security = it) }
                    }
                    TransportChips(form.network) { form = form.copy(network = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Path", form.path, Modifier.weight(1f)) { form = form.copy(path = it) }
                        Field("Host header", form.host, Modifier.weight(1f)) { form = form.copy(host = it) }
                    }
                }
                "VMess" -> {
                    GroupTitle("Identity & transport")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("UUID", form.uuid, Modifier.weight(1.2f)) { form = form.copy(uuid = it) }
                        Field("Alter ID", form.alterId, Modifier.weight(1f)) { form = form.copy(alterId = it) }
                        Field("Cipher / security", form.security, Modifier.weight(1f)) { form = form.copy(security = it, method = it) }
                    }
                    TransportChips(form.network) { form = form.copy(network = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Path", form.path, Modifier.weight(1f)) { form = form.copy(path = it) }
                        Field("Host header", form.host, Modifier.weight(1f)) { form = form.copy(host = it) }
                    }
                }
                "Hysteria" -> {
                    GroupTitle("Hysteria")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Password", form.password, Modifier.weight(1f)) { form = form.copy(password = it) }
                        Field("Obfs type", form.obfs, Modifier.weight(1f)) { form = form.copy(obfs = it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Obfs password", form.obfsPassword, Modifier.weight(1f)) { form = form.copy(obfsPassword = it) }
                        Field("Server ports / hopping", form.serverPorts, Modifier.weight(1f)) { form = form.copy(serverPorts = it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Hop interval", form.hopInterval, Modifier.weight(1f)) { form = form.copy(hopInterval = it) }
                        Field("Down Mbps", form.downMbps, Modifier.weight(1f)) { form = form.copy(downMbps = it) }
                        Field("Up Mbps", form.upMbps, Modifier.weight(1f)) { form = form.copy(upMbps = it) }
                    }
                    Field("pinSHA256", form.pinSha256, Modifier.fillMaxWidth()) { form = form.copy(certificateFingerprint = it, pinSha256 = it) }
                }
                "Shadowsocks" -> {
                    GroupTitle("Shadowsocks")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Method / cipher", form.method, Modifier.weight(1f)) { form = form.copy(method = it) }
                        Field("Password", form.password, Modifier.weight(1f)) { form = form.copy(password = it) }
                    }
                    TransportChips(form.network, options = listOf("tcp", "udp")) { form = form.copy(network = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Plugin", form.plugin, Modifier.weight(1f)) { form = form.copy(plugin = it) }
                        Field("Plugin options", form.pluginOptions, Modifier.weight(1f)) { form = form.copy(pluginOptions = it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Head type", form.headType, Modifier.weight(1f)) { form = form.copy(headType = it) }
                        Field("HTTP host", form.httpHost, Modifier.weight(1f)) { form = form.copy(httpHost = it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Path", form.path, Modifier.weight(1f)) { form = form.copy(path = it) }
                        Field("FinalMaskObject JSON", form.finalMaskJson, Modifier.weight(1f)) { form = form.copy(finalMaskJson = it) }
                    }
                }
                "DNSTT" -> {
                    GroupTitle("DNSTT")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Nameserver / domain", form.nameserver, Modifier.weight(1f)) { form = form.copy(nameserver = it) }
                        Field("Public key", form.publicKey, Modifier.weight(1f)) { form = form.copy(publicKey = it) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Tunnel host", form.tunnelHost, Modifier.weight(1f)) { form = form.copy(tunnelHost = it) }
                        Field("Tunnel port", form.tunnelPort, Modifier.weight(1f)) { form = form.copy(tunnelPort = it) }
                    }
                }
            }
            if (form.protocol in setOf("VLESS", "Xray", "VMess", "Hysteria")) {
                GroupTitle("TLS")
                ChipChoices("TLS", if (form.tls) "On" else "Off", listOf("Off", "On")) { form = form.copy(tls = it == "On") }
                if (form.tls) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("Server name / SNI", form.serverName, Modifier.weight(1f)) { form = form.copy(serverName = it) }
                        Field("uTLS fingerprint", form.fingerprint, Modifier.weight(1f)) { form = form.copy(fingerprint = it) }
                    }
                    MultiChipChoices("ALPN", form.alpn, listOf("h2", "http/1.1", "h3", "h3-29")) { form = form.copy(alpn = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) { ChipChoices("Allow insecure", if (form.allowInsecure) "Yes" else "No", listOf("No", "Yes")) { form = form.copy(allowInsecure = it == "Yes") } }
                        Column(Modifier.weight(1f)) { ChipChoices("Fragment", if (form.fragment) "On" else "Off", listOf("Off", "On")) { form = form.copy(fragment = it == "On") } }
                    }
                    Field("Additional ALPN values", form.alpn.split(',').map(String::trim).filter { it !in listOf("h2", "http/1.1", "h3", "h3-29") }.joinToString(", "), Modifier.fillMaxWidth()) { extra ->
                        val selected = form.alpn.split(',').map(String::trim).filter { it in listOf("h2", "http/1.1", "h3", "h3-29") }
                        form = form.copy(alpn = (selected + extra.split(',').map(String::trim).filter(String::isNotBlank)).distinct().joinToString(","))
                    }
                    Field("ECH config list", form.echConfigList, Modifier.fillMaxWidth()) { form = form.copy(echConfigList = it) }
                    Field("Peer certificate (PEM)", form.peerCertificate, Modifier.fillMaxWidth()) { form = form.copy(peerCertificate = it) }
                    Field("Certificate public-key SHA256", form.certificateFingerprint, Modifier.fillMaxWidth()) { form = form.copy(certificateFingerprint = it, pinSha256 = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("SNI spoof value", form.sniSpoofing, Modifier.weight(1f)) { form = form.copy(sniSpoofing = it) }
                        Field("SNI spoof method", form.spoofMethod, Modifier.weight(1f)) { form = form.copy(spoofMethod = it) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Button(onClick = { onSave(form) }) { Text("Save configuration") }
        }
    }
}

@Composable
private fun TransportChips(value: String, options: List<String> = listOf("tcp", "ws", "grpc", "httpupgrade", "xhttp"), onSelect: (String) -> Unit) {
    ChipChoices("Transport / network", value, options, onSelect)
}

@Composable
private fun ChipChoices(title: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option -> FilterChip(selected = selected.equals(option, ignoreCase = true), onClick = { onSelect(option) }, label = { Text(option) }) }
        }
    }
}

@Composable
private fun MultiChipChoices(title: String, selectedCsv: String, options: List<String>, onChange: (String) -> Unit) {
    val selected = selectedCsv.split(',').map(String::trim).filter(String::isNotBlank).toSet()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { option ->
                FilterChip(selected = option in selected, onClick = {
                    val updated = if (option in selected) selected - option else selected + option
                    onChange(updated.joinToString(","))
                }, label = { Text(option) })
            }
        }
    }
}

@Composable
private fun GroupTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, modifier = modifier, label = { Text(label) }, singleLine = true)
}
