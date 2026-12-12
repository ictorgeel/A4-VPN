package com.a4vpn.admin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.a4vpn.admin.AdminViewModel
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
                else ServersScreen(vm, state.servers, state.document != null)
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
private fun ServersScreen(vm: AdminViewModel, servers: List<ServerDraft>, loaded: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = vm::refresh) { Icon(Icons.Default.Refresh, null); Text(" Refresh") }
            Button(onClick = vm::push, enabled = loaded) { Icon(Icons.Default.Upload, null); Text(" Save & Push") }
            IconButton(onClick = vm::beginAdd) { Icon(Icons.Default.Add, "Add VLESS") }
        }
        if (!loaded) Text("Load a4_config.json from Settings first.", modifier = Modifier.padding(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
            itemsIndexed(servers) { index, server ->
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
                            IconButton(enabled = index < servers.lastIndex, onClick = { vm.move(index, index + 1) }) { Icon(Icons.Default.ArrowDownward, "Move down") }
                            IconButton(onClick = { vm.beginEdit(index) }) { Icon(Icons.Default.Edit, "Edit") }
                            IconButton(onClick = { vm.delete(index) }) { Icon(Icons.Default.Delete, "Delete") }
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
    var editorTab by remember(initial) { mutableStateOf(0) }
    var jsonText by remember(initial) { mutableStateOf(initial.toEditorJson()) }
    var jsonError by remember(initial) { mutableStateOf<String?>(null) }
    fun parseJsonDraft(): ServerDraft? {
        return runCatching { ServerDraft.fromEditorJson(jsonText) }
            .onSuccess { jsonError = null }
            .onFailure { jsonError = "Invalid server JSON: ${it.message ?: "check the JSON syntax and fields"}" }
            .getOrNull()
    }
    fun syncJsonToForm(): Boolean {
        val parsed = parseJsonDraft() ?: return false
        form = parsed
        return true
    }
    Scaffold(topBar = { TopAppBar(title = { Text("${form.protocol} Server") }, navigationIcon = { TextButton(onClick = onCancel) { Text("Cancel") } }, actions = { TextButton(onClick = {
        if (editorTab == 1) parseJsonDraft()?.let(onSave) else onSave(form)
    }) { Text("Done") } }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = editorTab == 0, onClick = {
                    if (editorTab != 1 || syncJsonToForm()) editorTab = 0
                }, label = { Text("Form") })
                FilterChip(selected = editorTab == 1, onClick = {
                    if (editorTab == 0) jsonText = form.toEditorJson()
                    jsonError = null
                    editorTab = 1
                }, label = { Text("JSON") })
            }
            if (editorTab == 1) {
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it; jsonError = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Server JSON") },
                    minLines = 16,
                    maxLines = 30,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    isError = jsonError != null,
                    supportingText = { jsonError?.let { Text(it, color = MaterialTheme.colorScheme.error) } }
                )
                OutlinedButton(onClick = { syncJsonToForm() }, modifier = Modifier.fillMaxWidth()) { Text("Validate JSON") }
            } else {
            Text("Protocol / ချိတ်ဆက်မှုအမျိုးအစား", style = MaterialTheme.typography.titleLarge)
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { protocolMenu = true }, modifier = Modifier.fillMaxWidth()) { Text(form.protocol) }
                DropdownMenu(expanded = protocolMenu, onDismissRequest = { protocolMenu = false }) {
                    ServerDraft.protocols.forEach { protocol ->
                        DropdownMenuItem(text = { Text(protocol) }, onClick = { form = form.copy(protocol = protocol); protocolMenu = false })
                    }
                }
            }
            Field("Tag / server name", form.tag) { form = form.copy(tag = it) }
            Field("Server address / host", form.server) { form = form.copy(server = it) }
            Field("Server port", form.port) { form = form.copy(port = it) }
            if (form.protocol == "SSH") {
                Field("Payload", form.payload) { form = form.copy(payload = it) }
            }
            when (form.protocol) {
                "VLESS", "Xray" -> {
                    Field("UUID", form.uuid) { form = form.copy(uuid = it) }
                    Field("Flow (optional)", form.flow) { form = form.copy(flow = it) }
                    Field("Encryption (metadata)", form.encryption) { form = form.copy(encryption = it) }
                    Field("Xray security (optional)", form.security) { form = form.copy(security = it) }
                    OptionChips("Network / transport", listOf("ws", "tcp", "grpc", "httpupgrade", "xhttp"), form.network) { form = form.copy(network = it) }
                    Field("WebSocket / transport path", form.path) { form = form.copy(path = it) }
                    Field("WebSocket host", form.host) { form = form.copy(host = it) }
                }
                "VMess" -> {
                    Field("UUID", form.uuid) { form = form.copy(uuid = it) }
                    Field("Alter ID", form.alterId) { form = form.copy(alterId = it) }
                    Field("Cipher / security", form.security) { form = form.copy(security = it, method = it) }
                    OptionChips("Transport / network", listOf("ws", "tcp", "grpc", "httpupgrade", "xhttp"), form.network) { form = form.copy(network = it) }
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
                "SSH" -> Unit
                "DNSTT" -> {
                    Field("Nameserver / domain", form.nameserver) { form = form.copy(nameserver = it) }
                    Field("Public key", form.publicKey) { form = form.copy(publicKey = it) }
                    Field("Tunnel host", form.tunnelHost) { form = form.copy(tunnelHost = it) }
                    Field("Tunnel port", form.tunnelPort) { form = form.copy(tunnelPort = it) }
                }
            }
            if (form.protocol in setOf("VLESS", "Xray", "VMess", "Hysteria")) {
                OptionChips("TLS", listOf("On", "Off"), if (form.tls) "On" else "Off") { form = form.copy(tls = it == "On") }
                Field("TLS server_name / SNI", form.serverName) { form = form.copy(serverName = it) }
                Field("TLS uTLS fingerprint (optional)", form.fingerprint) { form = form.copy(fingerprint = it) }
                AlpnChips(form.alpn) { form = form.copy(alpn = it) }
                OptionChips("Allow insecure", listOf("Off", "On"), if (form.allowInsecure) "On" else "Off") { form = form.copy(allowInsecure = it == "On") }
                Field("ECH config list (comma-separated)", form.echConfigList) { form = form.copy(echConfigList = it) }
                Field("Peer certificate (PEM)", form.peerCertificate) { form = form.copy(peerCertificate = it) }
                Field("Certificate public-key SHA256", form.certificateFingerprint) { form = form.copy(certificateFingerprint = it, pinSha256 = it) }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(form.fragment, { form = form.copy(fragment = it) }); Text("Fragment") }
                Field("SNI Spoofing value (experimental)", form.sniSpoofing) { form = form.copy(sniSpoofing = it) }
                Field("SNI Spoofing method", form.spoofMethod) { form = form.copy(spoofMethod = it) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(form.enabled, { form = form.copy(enabled = it) }); Text("Enabled / အသုံးပြုမည်") }
            }
            Button(onClick = {
                if (editorTab == 1) {
                    parseJsonDraft()?.let(onSave)
                } else onSave(form)
            }, modifier = Modifier.fillMaxWidth()) { Text("Save server") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionChips(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            options.forEach { option -> FilterChip(selected == option, onClick = { onSelect(option) }, label = { Text(option) }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlpnChips(value: String, onChange: (String) -> Unit) {
    val selected = value.split(',').map(String::trim).filter(String::isNotBlank).toSet()
    val options = (listOf("h2", "http/1.1") + selected).distinct()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("ALPN", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            options.forEach { option ->
                FilterChip(option in selected, onClick = {
                    val next = if (option in selected) selected - option else selected + option
                    onChange(next.joinToString(","))
                }, label = { Text(option) })
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) { OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true) }
