package com.a4vpn.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
    var showEditor by remember { mutableStateOf(false) }
    if (state.editingIndex != null) showEditor = true
    if (!showEditor) {
        Scaffold(topBar = { TopAppBar(title = { Text(if (tab == 0) "A4 Admin · GitHub Auth" else "A4 Admin · Servers") }) }, bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Settings") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Lock, null) }, label = { Text("Servers") })
            }
        }) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (state.busy) CircularProgressIndicator(Modifier.padding(16.dp))
                state.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                if (tab == 0) SettingsScreen(vm, state.settings, state.token)
                else ServersScreen(vm, state)
            }
        }
    } else {
        ServerEditor(initial = vm.draftForEditor(), onCancel = { vm.closeEditor(); showEditor = false }, onSave = { vm.saveDraft(it); showEditor = false })
    }
}

@Composable
private fun SettingsScreen(vm: AdminViewModel, settings: RepoSettings, savedToken: String) {
    var owner by remember(settings.owner) { mutableStateOf(settings.owner) }
    var repo by remember(settings.repo) { mutableStateOf(settings.repo) }
    var branch by remember(settings.branch) { mutableStateOf(settings.branch) }
    var path by remember(settings.path) { mutableStateOf(settings.path) }
    var token by remember(savedToken) { mutableStateOf(savedToken) }
    var showToken by remember { mutableStateOf(false) }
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
    }
}

@Composable
private fun ServersScreen(vm: AdminViewModel, state: AdminUiState) {
    var selectedTab by remember { mutableStateOf(1) }
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("SSH") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("JSON") })
        }
        if (selectedTab == 0) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SSH Payload", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = state.sshPayload,
                    onValueChange = vm::updateSshPayload,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Payload") },
                    minLines = 5,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::applySshPayload, enabled = state.document != null && !state.busy, modifier = Modifier.weight(1f)) { Text("Apply") }
                    Button(onClick = vm::pushSshPayload, enabled = state.document != null && state.sha != null && !state.busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Upload, null); Text(" Save & Push")
                    }
                }
                if (state.document == null) Text("Load a4_config.json from Settings first.")
            }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = vm::refresh, enabled = !state.busy) { Icon(Icons.Default.Refresh, null); Text("Load") }
                    OutlinedButton(onClick = vm::beginAdd, enabled = state.document != null && !state.busy) { Icon(Icons.Default.Add, null); Text("Server") }
                }
                OutlinedTextField(
                    value = state.jsonText,
                    onValueChange = vm::updateJsonText,
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    label = { Text("Config JSON") },
                    minLines = 6,
                    maxLines = 12,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { vm.validateJson() }, enabled = state.jsonText.isNotBlank() && !state.busy, modifier = Modifier.weight(1f)) { Text("Validate") }
                    OutlinedButton(onClick = { vm.applyJson() }, enabled = state.jsonText.isNotBlank() && !state.busy, modifier = Modifier.weight(1f)) { Text("Apply") }
                    Button(onClick = vm::pushJson, enabled = state.sha != null && state.jsonText.isNotBlank() && !state.busy, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Upload, null); Text("Save & Push") }
                }
                if (state.document == null) Text("Load a4_config.json from Settings first.", modifier = Modifier.padding(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
                    itemsIndexed(state.servers) { index, server ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(server.tag.ifBlank { "Unnamed ${server.protocol}" }, style = MaterialTheme.typography.titleMedium)
                                        Text(server.protocol, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                        Text("${server.server}:${server.port} · ${if (server.enabled) "ACTIVE" else "DISABLED"}")
                                        Text("${server.network} · TLS ${if (server.tls) "on" else "off"}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Switch(server.enabled, { vm.toggle(index) })
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerEditor(initial: ServerDraft, onCancel: () -> Unit, onSave: (ServerDraft) -> Unit) {
    var form by remember(initial) { mutableStateOf(initial) }
    var protocolMenu by remember { mutableStateOf(false) }
    Scaffold(topBar = { TopAppBar(title = { Text("${form.protocol} Server") }, navigationIcon = { TextButton(onClick = onCancel) { Text("Cancel") } }, actions = { TextButton(onClick = { onSave(form) }) { Text("Done") } }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Protocol / ချိတ်ဆက်မှုအမျိုးအစား", style = MaterialTheme.typography.titleLarge)
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { protocolMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(form.protocol) }
                DropdownMenu(expanded = protocolMenu, onDismissRequest = { protocolMenu = false }) {
                    ServerDraft.protocols.forEach { protocol ->
                        DropdownMenuItem(text = { Text(protocol) }, onClick = { form = form.copy(protocol = protocol); protocolMenu = false })
                    }
                }
            }
            if (form.protocol == "SSH") {
                OutlinedTextField(form.payload, { form = form.copy(payload = it) }, modifier = Modifier.fillMaxWidth(), label = { Text("Payload") }, minLines = 5)
            } else {
                Field("Tag / server name", form.tag) { form = form.copy(tag = it) }
                Field("Server address / host", form.server) { form = form.copy(server = it) }
                Field("Server port", form.port) { form = form.copy(port = it) }
                when (form.protocol) {
                "VLESS", "Xray" -> {
                    Field("UUID", form.uuid) { form = form.copy(uuid = it) }
                    Field("Flow (optional)", form.flow) { form = form.copy(flow = it) }
                    Field("Encryption (metadata)", form.encryption) { form = form.copy(encryption = it) }
                    Field("Xray security (optional)", form.security) { form = form.copy(security = it) }
                    Field("Network (ws/tcp/grpc/httpupgrade/xhttp)", form.network) { form = form.copy(network = it) }
                    Field("WebSocket / transport path", form.path) { form = form.copy(path = it) }
                    Field("WebSocket host", form.host) { form = form.copy(host = it) }
                }
                "VMess" -> {
                    Field("UUID", form.uuid) { form = form.copy(uuid = it) }
                    Field("Alter ID", form.alterId) { form = form.copy(alterId = it) }
                    Field("Cipher / security", form.security) { form = form.copy(security = it, method = it) }
                    Field("Transport / network", form.network) { form = form.copy(network = it) }
                    Field("Transport path", form.path) { form = form.copy(path = it) }
                    Field("Transport Host", form.host) { form = form.copy(host = it) }
                }
                "Hysteria" -> {
                    Field("Password", form.password) { form = form.copy(password = it) }
                    Field("Obfs type (optional)", form.obfs) { form = form.copy(obfs = it) }
                    Field("Obfs password (optional)", form.obfsPassword) { form = form.copy(obfsPassword = it) }
                    Field("Port hopping (e.g. 40000-50000)", form.serverPorts) { form = form.copy(serverPorts = it) }
                    Field("Port hopping interval", form.hopInterval) { form = form.copy(hopInterval = it) }
                    Field("Bandwidth down (Mbps)", form.downMbps) { form = form.copy(downMbps = it) }
                    Field("Bandwidth up (Mbps)", form.upMbps) { form = form.copy(upMbps = it) }
                    Field("pinSHA256 (comma-separated)", form.pinSha256) { form = form.copy(certificateFingerprint = it, pinSha256 = it) }
                }
                "Shadowsocks" -> {
                    Field("Method / security", form.method) { form = form.copy(method = it) }
                    Field("Password", form.password) { form = form.copy(password = it) }
                    Field("Network (tcp/udp)", form.network) { form = form.copy(network = it) }
                    Field("Plugin (optional)", form.plugin) { form = form.copy(plugin = it) }
                    Field("Plugin options (optional)", form.pluginOptions) { form = form.copy(pluginOptions = it) }
                    Field("Head type", form.headType) { form = form.copy(headType = it) }
                    Field("HTTP host", form.httpHost) { form = form.copy(httpHost = it) }
                    Field("Path", form.path) { form = form.copy(path = it) }
                    Field("FinalMaskObject (raw JSON)", form.finalMaskJson) { form = form.copy(finalMaskJson = it) }
                }
                "DNSTT" -> {
                    Field("Nameserver / domain", form.nameserver) { form = form.copy(nameserver = it) }
                    Field("Public key", form.publicKey) { form = form.copy(publicKey = it) }
                    Field("Tunnel host", form.tunnelHost) { form = form.copy(tunnelHost = it) }
                    Field("Tunnel port", form.tunnelPort) { form = form.copy(tunnelPort = it) }
                }
                }
                if (form.protocol in setOf("VLESS", "Xray", "VMess", "Hysteria")) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(form.tls, { form = form.copy(tls = it) }); Text("TLS enabled") }
                    Field("TLS server_name / SNI", form.serverName) { form = form.copy(serverName = it) }
                    Field("TLS uTLS fingerprint (optional)", form.fingerprint) { form = form.copy(fingerprint = it) }
                    Field("ALPN (comma-separated)", form.alpn) { form = form.copy(alpn = it) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(form.allowInsecure, { form = form.copy(allowInsecure = it) }); Text("allowInsecure") }
                    Field("ECH config list (comma-separated)", form.echConfigList) { form = form.copy(echConfigList = it) }
                    Field("Peer certificate (PEM)", form.peerCertificate) { form = form.copy(peerCertificate = it) }
                    Field("Certificate public-key SHA256", form.certificateFingerprint) { form = form.copy(certificateFingerprint = it, pinSha256 = it) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(form.fragment, { form = form.copy(fragment = it) }); Text("Fragment") }
                    Field("SNI Spoofing value (experimental)", form.sniSpoofing) { form = form.copy(sniSpoofing = it) }
                    Field("SNI Spoofing method", form.spoofMethod) { form = form.copy(spoofMethod = it) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(form.enabled, { form = form.copy(enabled = it) }); Text("Enabled / အသုံးပြုမည်") }
            }
            Button(onClick = { onSave(form) }, modifier = Modifier.fillMaxWidth()) { Text("Save server") }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) { OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true) }
