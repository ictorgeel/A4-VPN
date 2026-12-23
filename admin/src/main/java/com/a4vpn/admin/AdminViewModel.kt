package com.a4vpn.admin

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.a4vpn.admin.data.ConflictException
import com.a4vpn.admin.data.CredentialStore
import com.a4vpn.admin.data.GitHubRepository
import com.a4vpn.admin.data.RemoteConfig
import com.a4vpn.admin.data.WorkerAdminApi
import com.a4vpn.admin.data.WorkerAuditLog
import com.a4vpn.admin.data.WorkerDevice
import com.a4vpn.admin.data.WorkerReseller
import com.a4vpn.admin.data.WorkerVipStatus
import com.a4vpn.admin.data.WorkerApiSettings
import com.a4vpn.admin.model.ConfigDocument
import com.a4vpn.admin.model.RepoSettings
import com.a4vpn.admin.model.ServerDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val DEFAULT_WORKER_API = "https://a4-vip-api.thant786178.workers.dev"

data class AdminUiState(
    val settings: RepoSettings = RepoSettings(),
    val token: String = "",
    val servers: List<ServerDraft> = emptyList(),
    val document: ConfigDocument? = null,
    val jsonText: String = "",
    val sshPayload: String = "",
    val sha: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val editingIndex: Int? = null,
    val newServerAccessTier: String = "Free",
    val workerBaseUrl: String = DEFAULT_WORKER_API,
    val adminSecret: String = "",
    val devices: List<WorkerDevice> = emptyList(),
    val resellers: List<WorkerReseller> = emptyList(),
    val auditLogs: List<WorkerAuditLog> = emptyList(),
    val selectedDeviceId: String = "",
    val lookupStatus: WorkerVipStatus? = null,
    val createdResellerToken: String? = null,
)

class AdminViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CredentialStore(app)
    private val api = GitHubRepository()
    private val workerApi = WorkerAdminApi()
    private val savedWorkerSettings = store.readWorkerApiSettings()
    private val _state = MutableStateFlow(
        AdminUiState(
            settings = store.readSettings(),
            token = store.readToken(),
            workerBaseUrl = savedWorkerSettings.baseUrl.ifBlank { DEFAULT_WORKER_API },
            adminSecret = savedWorkerSettings.adminSecret,
        ),
    )
    val state = _state.asStateFlow()

    fun updateSettings(settings: RepoSettings, token: String) { _state.value = _state.value.copy(settings = settings, token = token, error = null, message = null) }
    fun saveCredentials() { store.save(_state.value.settings, _state.value.token); _state.value = _state.value.copy(message = "Settings saved securely") }
    fun updateWorkerBaseUrl(value: String) { _state.value = _state.value.copy(workerBaseUrl = value, error = null, message = null) }
    fun updateAdminSecret(value: String) { _state.value = _state.value.copy(adminSecret = value, error = null, message = null) }
    fun saveWorkerSettings() {
        val s = _state.value
        val base = s.workerBaseUrl.trim().trimEnd('/')
        if (!base.startsWith("https://", ignoreCase = true)) {
            _state.value = s.copy(error = "VIP API base URL must use HTTPS", message = null)
            return
        }
        store.saveWorkerApiSettings(WorkerApiSettings(base, s.adminSecret))
        _state.value = s.copy(workerBaseUrl = base, message = "VIP API settings saved securely", error = null)
    }

    private fun workerCredentials(): Pair<String, String> {
        val s = _state.value
        return s.workerBaseUrl to s.adminSecret
    }

    fun testWorkerConnection() {
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                workerApi.testConnection(base, secret)
                _state.value = _state.value.copy(busy = false, message = "Worker API connection successful", error = null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Worker API connection failed", message = null)
            }
        }
    }

    fun loadDevices() {
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                val devices = workerApi.listDevices(base, secret)
                _state.value = _state.value.copy(busy = false, devices = devices, message = "Loaded ${devices.size} devices", error = null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not load devices", message = null)
            }
        }
    }

    fun setSelectedDeviceId(value: String) { _state.value = _state.value.copy(selectedDeviceId = value, lookupStatus = null) }

    fun lookupDevice(deviceId: String) {
        val id = deviceId.trim()
        if (id.isBlank()) { _state.value = _state.value.copy(error = "Enter a Device ID", message = null); return }
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, selectedDeviceId = id, lookupStatus = null, error = null, message = null)
            try {
                val status = workerApi.lookupDevice(base, secret, id)
                _state.value = _state.value.copy(busy = false, lookupStatus = status, message = "VIP status lookup complete", error = null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not look up Device ID", message = null)
            }
        }
    }

    fun changeVip(action: String, deviceId: String, durationValue: String, durationUnit: String, expiresAt: String = "") {
        val id = deviceId.trim()
        if (id.isBlank()) { _state.value = _state.value.copy(error = "Enter a Device ID", message = null); return }
        if (action !in setOf("grant", "extend", "revoke")) { _state.value = _state.value.copy(error = "Unsupported VIP action", message = null); return }
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, selectedDeviceId = id, error = null, message = null)
            try {
                val result = workerApi.changeVip(base, secret, action, id, durationValue, durationUnit, expiresAt)
                val refreshedDevices = runCatching { workerApi.listDevices(base, secret) }.getOrNull()
                val success = if (action == "revoke") "VIP revoked for $id" else {
                    val expiry = result.expiresAt.takeIf { it.isNotBlank() }?.let { "; expires $it" }.orEmpty()
                    "VIP $action successful for $id$expiry"
                }
                _state.value = _state.value.copy(
                    busy = false,
                    devices = refreshedDevices ?: _state.value.devices,
                    lookupStatus = null,
                    message = success,
                    error = null,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "VIP $action failed", message = null)
            }
        }
    }

    fun loadResellers() {
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                val resellers = workerApi.listResellers(base, secret)
                _state.value = _state.value.copy(busy = false, resellers = resellers, message = "Loaded ${resellers.size} resellers", error = null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not load resellers", message = null)
            }
        }
    }

    fun createReseller(name: String) {
        if (name.trim().isBlank()) { _state.value = _state.value.copy(error = "Enter a reseller name", message = null); return }
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null, createdResellerToken = null)
            try {
                val created = workerApi.createReseller(base, secret, name.trim())
                val resellers = runCatching { workerApi.listResellers(base, secret) }.getOrNull() ?: _state.value.resellers
                _state.value = _state.value.copy(
                    busy = false,
                    resellers = resellers,
                    createdResellerToken = created.token,
                    message = "Reseller created: ${created.reseller.name}",
                    error = null,
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not create reseller", message = null)
            }
        }
    }

    fun clearCreatedResellerToken() { _state.value = _state.value.copy(createdResellerToken = null) }

    fun loadAuditLogs() {
        val (base, secret) = workerCredentials()
        viewModelScope.launch {
            _state.value = _state.value.copy(busy = true, error = null, message = null)
            try {
                val logs = workerApi.listAuditLogs(base, secret)
                _state.value = _state.value.copy(busy = false, auditLogs = logs, message = "Loaded ${logs.size} audit entries", error = null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not load audit logs", message = null)
            }
        }
    }

    fun testConnection() {
        val s = _state.value
        if (s.settings.owner.isBlank() || s.settings.repo.isBlank() || s.settings.path.isBlank() || s.token.isBlank()) { _state.value = s.copy(error = "Owner, repository, path, and token are required"); return }
        viewModelScope.launch {
            _state.value = s.copy(busy = true, error = null, message = null)
            runCatching { api.testConnection(s.settings, s.token) }.onSuccess { remote ->
                applyRemote(remote, "Connection successful: read/write access confirmed")
                store.save(_state.value.settings, _state.value.token)
            }.onFailure { e -> _state.value = _state.value.copy(busy = false, error = e.message ?: "Connection test failed") }
        }
    }
    fun refresh() = loadConfig("Config refreshed")

    private fun loadConfig(success: String) {
        val s = _state.value
        if (s.settings.owner.isBlank() || s.settings.repo.isBlank() || s.settings.path.isBlank() || s.token.isBlank()) { _state.value = s.copy(error = "Owner, repository, path, and token are required"); return }
        viewModelScope.launch {
            _state.value = s.copy(busy = true, error = null, message = null)
            runCatching { api.fetch(s.settings, s.token) }.onSuccess { remote ->
                applyRemote(remote, success)
                store.save(_state.value.settings, _state.value.token)
            }.onFailure { e -> _state.value = _state.value.copy(busy = false, error = e.message ?: "Request failed") }
        }
    }

    private fun applyRemote(remote: RemoteConfig, message: String) {
        runCatching { ConfigDocument.parse(remote.text) }.onSuccess { doc ->
            _state.value = _state.value.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), jsonText = "", sshPayload = doc.sshPayload, sha = remote.sha, busy = false, message = "$message (${doc.size} servers)", error = null)
        }.onFailure { e -> _state.value = _state.value.copy(busy = false, error = e.message ?: "Invalid config JSON") }
    }

    fun beginAdd(accessTier: String = "Free") { _state.value = _state.value.copy(editingIndex = -1, newServerAccessTier = accessTier) }
    fun beginEdit(index: Int) { _state.value = _state.value.copy(editingIndex = index) }
    fun closeEditor() { _state.value = _state.value.copy(editingIndex = null) }
    fun draftForEditor(): ServerDraft = _state.value.editingIndex?.let { if (it >= 0) _state.value.servers.getOrNull(it) else ServerDraft(accessTier = _state.value.newServerAccessTier) } ?: ServerDraft()

    fun saveDraft(draft: ServerDraft) {
        val s = _state.value; val doc = s.document ?: return
        val index = s.editingIndex?.takeIf { it >= 0 }
        doc.upsert(index, draft)
        _state.value = s.copy(servers = (0 until doc.size).map(doc::draftAt), editingIndex = null, message = "Server draft updated", error = null)
    }
    fun delete(index: Int) { _state.value.document?.let { it.remove(index); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), message = "Server deleted") } }
    fun move(from: Int, to: Int) { _state.value.document?.let { it.move(from, to); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), message = "Order updated") } }
    fun toggle(index: Int) { _state.value.document?.let { val d = it.draftAt(index); it.upsert(index, d.copy(enabled = !d.enabled)); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), message = "Server status updated") } }

    fun updateJsonText(value: String) { _state.value = _state.value.copy(jsonText = value, error = null, message = null) }
    fun updateSshPayload(value: String) { _state.value = _state.value.copy(sshPayload = value, error = null, message = null) }

    fun validateJson(): Boolean {
        val result = runCatching { ConfigDocument.parse(_state.value.jsonText) }
        return result.fold(
            onSuccess = { _state.value = _state.value.copy(error = null, message = "JSON is valid (${it.size} servers)"); true },
            onFailure = { _state.value = _state.value.copy(error = it.message ?: "Invalid config JSON", message = null); false },
        )
    }

    fun applyJson(): Boolean {
        val s = _state.value
        return runCatching { ConfigDocument.parse(s.jsonText) }.fold(
            onSuccess = { doc ->
                _state.value = s.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), sshPayload = doc.sshPayload, error = null, message = "JSON applied (${doc.size} servers)")
                true
            },
            onFailure = { error ->
                _state.value = s.copy(error = error.message ?: "Invalid config JSON", message = null)
                false
            },
        )
    }

    fun applySshPayload() {
        val s = _state.value
        val doc = s.document ?: run { _state.value = s.copy(error = "Load the config before applying a payload"); return }
        doc.setSshPayload(s.sshPayload)
        _state.value = s.copy(document = doc, error = null, message = "SSH payload applied")
    }

    fun pushSshPayload() {
        val s = _state.value
        val doc = s.document ?: run { _state.value = s.copy(error = "Load the config before saving"); return }
        doc.setSshPayload(s.sshPayload)
        pushDocument(doc)
    }

    fun pushJson() {
        val s = _state.value
        val doc = runCatching { ConfigDocument.parse(s.jsonText) }.getOrElse { error ->
            _state.value = s.copy(error = error.message ?: "Invalid config JSON", message = null)
            return
        }
        pushDocument(doc)
    }

    fun push() {
        val doc = _state.value.document
        if (doc == null) { _state.value = _state.value.copy(error = "Load the config before saving"); return }
        pushDocument(doc)
    }

    private fun pushDocument(doc: ConfigDocument) {
        val s = _state.value
        val sha = s.sha
        if (sha == null) { _state.value = s.copy(error = "Load the config before saving"); return }
        _state.value = s.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), sshPayload = doc.sshPayload, busy = true, error = null, message = null)
        viewModelScope.launch {
            runCatching { api.push(s.settings, s.token, sha, doc.json()) }.onSuccess { saved ->
                _state.value = _state.value.copy(busy = false, document = doc, servers = (0 until doc.size).map(doc::draftAt), sshPayload = doc.sshPayload, sha = saved.sha, message = "Saved and pushed to GitHub", error = null)
                store.save(_state.value.settings, _state.value.token)
            }.onFailure { e ->
                if (e is ConflictException) {
                    runCatching { api.fetch(_state.value.settings, _state.value.token) }.onSuccess { remote ->
                        applyRemote(remote, "Remote config refreshed after 409 conflict")
                        _state.value = _state.value.copy(error = "409 conflict: your unsaved changes were discarded; review the refreshed list before saving again.")
                    }.onFailure { refreshError ->
                        _state.value = _state.value.copy(busy = false, error = "409 conflict and refresh failed: ${refreshError.message ?: "request failed"}")
                    }
                } else _state.value = _state.value.copy(busy = false, error = e.message ?: "Could not push changes")
            }
        }
    }
}
