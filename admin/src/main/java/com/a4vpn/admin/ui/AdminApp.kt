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
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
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
    val strings = AdminStrings
    Scaffold(
        topBar = { TopAppBar(title = { Text(when (tab) { 0 -> "A4 Admin · ${strings.text(state.locale, "settings")}"; 1 -> "A4 Admin · ${strings.text(state.locale, "configs")}"; 2 -> "A4 Admin · ${strings.text(state.locale, "users")}"; else -> "A4 Admin · ${strings.text(state.locale, "reseller_logs")}" }) }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text(strings.text(state.locale, "settings")) })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Lock, null) }, label = { Text(strings.text(state.locale, "configs")) })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2; if (state.devices.isEmpty() && !state.devicesBusy) vm.refreshDevices() }, icon = { Icon(Icons.Default.People, null) }, label = { Text(strings.text(state.locale, "users")) })
                NavigationBarItem(selected = tab == 3, onClick = { tab = 3; vm.refreshResellers(); vm.refreshAuditLogs() }, icon = { Icon(Icons.Default.People, null) }, label = { Text(strings.text(state.locale, "reseller_logs")) })
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.busy) CircularProgressIndicator(Modifier.padding(12.dp))
            state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) }
            when (tab) {
                0 -> SettingsScreen(vm, state)
                1 -> ServersScreen(vm, state)
                2 -> UsersScreen(vm, state)
                else -> ResellerLogsScreen(vm, state)
            }
        }
    }
}

@Composable
private fun UsersScreen(vm: AdminViewModel, state: AdminUiState) {
    var query by remember { mutableStateOf("") }
    val summary = state.deviceSummary
    val filtered = state.devices.filter { device ->
        val text = "${device.brand} ${device.model} ${device.deviceId} ${device.accessTier} ${device.selectedServerName} ${device.connectedServerName}"
        text.contains(query.trim(), ignoreCase = true)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Card(Modifier.weight(1f)) { Column(Modifier.padding(10.dp)) { Text("Total users", style = MaterialTheme.typography.labelMedium); Text("${summary?.totalUsers ?: "—"}", style = MaterialTheme.typography.titleLarge) } }
            Card(Modifier.weight(1f)) { Column(Modifier.padding(10.dp)) { Text("Active today", style = MaterialTheme.typography.labelMedium); Text("${summary?.activeToday ?: "—"}", style = MaterialTheme.typography.titleLarge) } }
            Card(Modifier.weight(1f)) { Column(Modifier.padding(10.dp)) { Text("VIP", style = MaterialTheme.typography.labelMedium); Text("${summary?.vipCount ?: "—"}", style = MaterialTheme.typography.titleLarge) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f), label = { Text("Search devices") }, singleLine = true)
            OutlinedButton(onClick = vm::refreshDevices, enabled = !state.devicesBusy && !state.vipBusy) { Icon(Icons.Default.Refresh, null); Text("Refresh") }
        }
        if (state.devicesBusy && state.devices.isEmpty()) CircularProgressIndicator(Modifier.padding(12.dp))
        if (state.devices.isEmpty() && !state.devicesBusy) Text("No devices loaded yet. Check the VIP API URL and Admin key in Settings, then refresh.", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            itemsIndexed(filtered) { _, device ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(listOf(device.brand, device.model).filter(String::isNotBlank).joinToString(" ").ifBlank { "Device details unavailable" }, style = MaterialTheme.typography.titleMedium)
                                Text("Device ID: ${device.deviceId}", style = MaterialTheme.typography.bodySmall)
                            }
                            AssistChip(onClick = {}, label = { Text(if (device.accessTier.equals("VIP", true)) "VIP" else "Free") })
                        }
                        Text("Last seen: ${device.lastActiveAt.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                        val server = if (device.connected) device.connectedServerName.ifBlank { device.selectedServerName } else ""
                        Text("${if (device.connected) "Connected" else "Not connected"}${server.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()}", style = MaterialTheme.typography.bodySmall)
                        Text("Android ${device.androidVersion.ifBlank { "—" }} · App ${device.appVersion.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(onClick = { vm.grantDevice(device.deviceId) }, enabled = !state.vipBusy) { Text("Grant 1 hour") }
                            Spacer(Modifier.padding(3.dp))
                            OutlinedButton(onClick = { vm.revokeDevice(device.deviceId) }, enabled = !state.vipBusy) { Text("Revoke") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(vm: AdminViewModel, state: AdminUiState) {
    val settings = state.settings
    val savedToken = state.token
    var owner by remember(settings.owner) { mutableStateOf(settings.owner) }
    var repo by remember(settings.repo) { mutableStateOf(settings.repo) }
    var branch by remember(settings.branch) { mutableStateOf(settings.branch) }
    var path by remember(settings.path) { mutableStateOf(settings.path) }
    var token by remember(savedToken) { mutableStateOf(savedToken) }
    var showToken by remember { mutableStateOf(false) }
    val current = RepoSettings(owner, repo, branch, path)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(AdminStrings.text(state.locale, "language"), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilterChip(selected = state.locale == "en", onClick = { vm.setLocale("en") }, label = { Text(AdminStrings.text(state.locale, "english")) }); FilterChip(selected = state.locale == "my", onClick = { vm.setLocale("my") }, label = { Text(AdminStrings.text(state.locale, "burmese")) }) }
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
        Text("Private VIP API", style = MaterialTheme.typography.titleLarge)
        Text("The Admin key is stored only in encrypted app preferences. Do not put it in a server config or share it.")
        var vipUrl by remember(state.vipApiBaseUrl) { mutableStateOf(state.vipApiBaseUrl) }
        var vipKey by remember(state.vipAdminKey) { mutableStateOf(state.vipAdminKey) }
        Field("VIP API base URL", vipUrl) { vipUrl = it; vm.updateVipApi(vipUrl, vipKey) }
        OutlinedTextField(vipKey, { vipKey = it; vm.updateVipApi(vipUrl, vipKey) }, modifier = Modifier.fillMaxWidth(), label = { Text("A4_ADMIN_API_KEY") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        OutlinedButton(onClick = vm::saveVipApiCredentials) { Icon(Icons.Default.Save, null); Text("Save VIP API settings securely") }
    }
}

@Composable
private fun ServersScreen(vm: AdminViewModel, state: AdminUiState) {
    var mode by remember { mutableStateOf(0) }
    var tier by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = mode) {
            Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text("Form") })
            Tab(selected = mode == 1, onClick = { mode = 1 }, text = { Text("JSON") })
        }
        if (mode == 0) {
            TabRow(selectedTabIndex = tier) {
                Tab(selected = tier == 0, onClick = { tier = 0 }, text = { Text("Free · ${state.servers.count { !it.accessTier.equals("VIP", true) }}") })
                Tab(selected = tier == 1, onClick = { tier = 1 }, text = { Text("VIP · ${state.servers.count { it.accessTier.equals("VIP", true) }}") })
                Tab(selected = tier == 2, onClick = { tier = 2 }, text = { Text("Device ID Access") })
            }
            if (tier == 2) {
                VipAccessScreen(vm, state)
                return@Column
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Default.Refresh, null); Text("Load") }
                    OutlinedButton(onClick = { vm.beginAdd(if (tier == 1) "VIP" else "Free") }, enabled = state.document != null && !state.busy) { Icon(Icons.Default.Add, null); Text("Add ${if (tier == 1) "VIP" else "Free"}") }
                    Button(onClick = vm::push, enabled = state.document != null && state.sha != null && state.editingIndex == null && !state.busy) { Icon(Icons.Default.Upload, null); Text("Save & Push") }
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
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                        itemsIndexed(state.servers.mapIndexedNotNull { index, s -> if (s.accessTier.equals("VIP", true) == (tier == 1)) index to s else null }) { _, pair ->
                            val index = pair.first
                            val server = pair.second
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(server.tag.ifBlank { if (server.protocol == "SSH") "SSH Payload" else "Unnamed ${server.protocol}" }, style = MaterialTheme.typography.titleMedium)
                                            Text("${server.protocol} · ${server.server}:${server.port} · ${if (server.enabled) "ACTIVE" else "DISABLED"}", style = MaterialTheme.typography.bodySmall)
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
private fun VipAccessScreen(vm: AdminViewModel, state: AdminUiState) {
    var id by remember(state.vipDeviceId) { mutableStateOf(state.vipDeviceId) }
    var durationUnit by remember { mutableStateOf("Hours") }
    var durationValue by remember { mutableStateOf("1") }
    val maxDuration = when (durationUnit) { "Months" -> 12; "Days" -> 30; else -> 720 }
    val selectedDuration = durationValue.toIntOrNull()?.takeIf { it in 1..maxDuration }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Device ID VIP access", style = MaterialTheme.typography.titleLarge)
        Text("Enter the exact Device ID shown in A4 VPN Settings. Expiry is calculated in UTC.")
        Field("Device ID", id) { id = it; vm.updateVipDeviceId(it) }
        ChipChoices("Duration unit", durationUnit, listOf("Months", "Days", "Hours")) { unit ->
            durationUnit = unit
            durationValue = "1"
        }
        Field("$durationUnit (1–$maxDuration)", durationValue) { value -> durationValue = value.filter(Char::isDigit).take(3) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !state.vipBusy, onClick = { vm.updateVipDeviceId(id); vm.lookupVip() }) { Text("Lookup") }
            Button(enabled = !state.vipBusy && id.trim().length >= 8 && selectedDuration != null, onClick = {
                vm.updateVipDeviceId(id)
                when (durationUnit) {
                    "Months" -> vm.updateVipDuration(months = selectedDuration!!, days = 0, hours = 0)
                    "Days" -> vm.updateVipDuration(months = 0, days = selectedDuration!!, hours = 0)
                    else -> vm.updateVipDuration(months = 0, days = 0, hours = selectedDuration!!)
                }
                vm.grantVip()
            }) { Text("Grant VIP") }
            OutlinedButton(enabled = !state.vipBusy, onClick = { vm.updateVipDeviceId(id); vm.revokeVip() }) { Text("Revoke") }
        }
        if (state.vipBusy) CircularProgressIndicator()
        state.vipStatus?.let { Text("Status: $it${state.vipExpiresAt?.let { expiry -> " · expires $expiry" }.orEmpty()}", style = MaterialTheme.typography.bodyLarge) }
        Text("Expired access is denied by the API status response. Revokes take effect on the next A4 VPN check.", style = MaterialTheme.typography.bodySmall)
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
        ChipChoices("Access tier", form.accessTier, listOf("Free", "VIP")) { form = form.copy(accessTier = it) }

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


@Composable
private fun ResellerLogsScreen(vm: AdminViewModel, state: AdminUiState) {
    val t: (String) -> String = { AdminStrings.text(state.locale, it) }
    var mode by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = mode) {
            Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text(t("audit_logs")) })
            Tab(selected = mode == 1, onClick = { mode = 1; if (state.resellers.isEmpty()) vm.refreshResellers() }, text = { Text(t("resellers")) })
        }
        if (mode == 0) {
            var expanded by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                OutlinedButton(onClick = { expanded = true }) { Text(state.resellers.firstOrNull { it.id == state.selectedResellerId }?.name ?: t("all_resellers")) }
                DropdownMenu(expanded, { expanded = false }) {
                    DropdownMenuItem(text = { Text(t("all_resellers")) }, onClick = { expanded = false; vm.selectAuditReseller(null) })
                    state.resellers.forEach { item -> DropdownMenuItem(text = { Text(item.name) }, onClick = { expanded = false; vm.selectAuditReseller(item.id) }) }
                }
                OutlinedTextField(state.auditDeviceQuery, vm::setAuditDeviceQuery, Modifier.fillMaxWidth(), label = { Text(t("search_device")) }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("" to "all", "grant" to "grant", "extend" to "extend", "revoke" to "revoke").forEach { (value, key) -> FilterChip(selected = state.auditAction == value, onClick = { vm.setAuditAction(value) }, label = { Text(t(key)) }) }
                }
                if (state.resellerBusy && state.auditLogs.isEmpty()) CircularProgressIndicator(Modifier.padding(10.dp))
                if (state.auditLogs.isEmpty() && !state.resellerBusy) Text(t("no_logs"), Modifier.padding(12.dp))
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(state.auditLogs) { _, log -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(log.resellerName, style = MaterialTheme.typography.titleMedium)
                        Text("${t("device_id")}: ${log.deviceId}")
                        Text(t(log.action))
                        log.durationHours?.let { Text("${t("duration")}: $it h") }
                        log.newExpiresAt?.let { Text("${t("new_expiry")}: $it") }
                        Text("${t("created")}: ${log.createdAt}", style = MaterialTheme.typography.bodySmall)
                    } } }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(state.resellerName, vm::updateResellerName, Modifier.weight(1f), label = { Text(t("name")) }, singleLine = true)
                    Button(onClick = vm::createReseller, enabled = state.resellerName.isNotBlank() && !state.resellerBusy) { Text(t("create")) }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(state.resellers) { _, item -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium)
                        Text("${t(if (item.isActive) "active" else "inactive")} · ${item.createdAt}", style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(item.isActive, { vm.setResellerActive(item, it) })
                            Spacer(Modifier.weight(1f))
                            OutlinedButton(onClick = { vm.rotateReseller(item) }, enabled = !state.resellerBusy) { Text(t("rotate")) }
                        }
                    } } }
                }
            }
        }
    }
    state.oneTimeToken?.let { token ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(onDismissRequest = vm::dismissOneTimeToken, title = { Text(t("token_title")) }, text = { Column { Text(t("token_warning")); Text(token, modifier = Modifier.padding(top = 8.dp)) } }, confirmButton = { TextButton(onClick = { clipboard.setText(AnnotatedString(token)) }) { Text(t("copy")) } }, dismissButton = { TextButton(onClick = vm::dismissOneTimeToken) { Text(t("close")) } })
    }
}
