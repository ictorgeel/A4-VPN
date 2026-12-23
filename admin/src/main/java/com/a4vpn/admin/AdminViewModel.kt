package com.a4vpn.admin

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.a4vpn.admin.data.ConflictException
import com.a4vpn.admin.data.CredentialStore
import com.a4vpn.admin.data.AdminDevice
import com.a4vpn.admin.data.AdminDeviceSummary
import com.a4vpn.admin.data.AdminReseller
import com.a4vpn.admin.data.AdminAuditLog
import com.a4vpn.admin.data.GitHubRepository
import com.a4vpn.admin.data.RemoteConfig
import com.a4vpn.admin.data.VipAdminRepository
import com.a4vpn.admin.data.VipAdminResult
import com.a4vpn.admin.model.ConfigDocument
import com.a4vpn.admin.model.RepoSettings
import com.a4vpn.admin.model.ServerDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminUiState(
    val settings: RepoSettings = RepoSettings(),
    val token: String = "",
    val vipApiBaseUrl: String = "",
    val vipAdminKey: String = "",
    val vipDeviceId: String = "",
    val vipMonths: Int = 0,
    val vipDays: Int = 0,
    val vipHours: Int = 1,
    val vipStatus: String? = null,
    val vipExpiresAt: String? = null,
    val vipBusy: Boolean = false,
    val vipApiError: String? = null,
    val devices: List<AdminDevice> = emptyList(),
    val deviceSummary: AdminDeviceSummary? = null,
    val devicesBusy: Boolean = false,
    val devicesError: String? = null,
    val newServerTier: String = "Free",
    val servers: List<ServerDraft> = emptyList(),
    val document: ConfigDocument? = null,
    val jsonText: String = "",
    val sshPayload: String = "",
    val sha: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val editingIndex: Int? = null,
    val locale: String = "en",
    val resellers: List<AdminReseller> = emptyList(),
    val auditLogs: List<AdminAuditLog> = emptyList(),
    val selectedResellerId: Int? = null,
    val auditDeviceQuery: String = "",
    val auditAction: String = "",
    val resellerName: String = "",
    val resellerBusy: Boolean = false,
    val oneTimeToken: String? = null
)

class AdminViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CredentialStore(app)
    private val api = GitHubRepository()
    private val vipApi = VipAdminRepository()
    private val _state = MutableStateFlow(AdminUiState(settings = store.readSettings(), token = store.readToken(), vipApiBaseUrl = store.readVipApiBaseUrl(), vipAdminKey = store.readVipAdminKey(), locale = store.readLocale()))
    val state = _state.asStateFlow()

    fun setLocale(locale: String) { store.saveLocale(locale); _state.value = _state.value.copy(locale = if (locale == "my") "my" else "en") }
    fun updateResellerName(name: String) { _state.value = _state.value.copy(resellerName = name) }
    fun selectAuditReseller(id: Int?) { _state.value = _state.value.copy(selectedResellerId = id); refreshAuditLogs() }
    fun setAuditDeviceQuery(query: String) { _state.value = _state.value.copy(auditDeviceQuery = query); refreshAuditLogs() }
    fun setAuditAction(action: String) { _state.value = _state.value.copy(auditAction = action); refreshAuditLogs() }
    fun refreshResellers() { val s = _state.value; viewModelScope.launch { _state.value = _state.value.copy(resellerBusy = true, error = null); runCatching { vipApi.resellers(s.vipApiBaseUrl, s.vipAdminKey) }.onSuccess { _state.value = _state.value.copy(resellers = it, resellerBusy = false) }.onFailure { _state.value = _state.value.copy(resellerBusy = false, error = it.message ?: "Request failed") } } }
    fun refreshAuditLogs() { val s = _state.value; viewModelScope.launch { _state.value = _state.value.copy(resellerBusy = true, error = null); runCatching { vipApi.auditLogs(s.vipApiBaseUrl, s.vipAdminKey, s.selectedResellerId, s.auditDeviceQuery, s.auditAction) }.onSuccess { _state.value = _state.value.copy(auditLogs = it, resellerBusy = false) }.onFailure { _state.value = _state.value.copy(resellerBusy = false, error = it.message ?: "Request failed") } } }
    fun createReseller() { val s = _state.value; if (s.resellerName.isBlank()) return; viewModelScope.launch { _state.value = _state.value.copy(resellerBusy = true, error = null); runCatching { vipApi.createReseller(s.vipApiBaseUrl, s.vipAdminKey, s.resellerName.trim()) }.onSuccess { _state.value = _state.value.copy(resellerBusy = false, resellerName = "", oneTimeToken = it.token); refreshResellers() }.onFailure { _state.value = _state.value.copy(resellerBusy = false, error = it.message ?: "Request failed") } } }
    fun setResellerActive(item: AdminReseller, active: Boolean) { val s = _state.value; viewModelScope.launch { runCatching { vipApi.setResellerActive(s.vipApiBaseUrl, s.vipAdminKey, item.id, active) }.onSuccess { refreshResellers() }.onFailure { _state.value = _state.value.copy(error = it.message ?: "Request failed") } } }
    fun rotateReseller(item: AdminReseller) { val s = _state.value; viewModelScope.launch { _state.value = _state.value.copy(resellerBusy = true, error = null); runCatching { vipApi.rotateReseller(s.vipApiBaseUrl, s.vipAdminKey, item.id) }.onSuccess { _state.value = _state.value.copy(resellerBusy = false, oneTimeToken = it.token); refreshResellers() }.onFailure { _state.value = _state.value.copy(resellerBusy = false, error = it.message ?: "Request failed") } } }
    fun dismissOneTimeToken() { _state.value = _state.value.copy(oneTimeToken = null) }

    fun updateSettings(settings: RepoSettings, token: String) { _state.value = _state.value.copy(settings = settings, token = token, error = null, message = null) }
    fun saveCredentials() { store.save(_state.value.settings, _state.value.token); _state.value = _state.value.copy(message = "Settings saved securely") }
    fun updateVipApi(baseUrl: String, key: String) { _state.value = _state.value.copy(vipApiBaseUrl = baseUrl, vipAdminKey = key) }
    fun saveVipApiCredentials() { val s = _state.value; val baseUrl = s.vipApiBaseUrl.trim().trimEnd('/'); val key = s.vipAdminKey.trim(); store.saveVipApi(baseUrl, key); _state.value = s.copy(vipApiBaseUrl = baseUrl, vipAdminKey = key, message = "VIP API settings saved securely", error = null) }
    fun updateVipDeviceId(value: String) { _state.value = _state.value.copy(vipDeviceId = value, vipStatus = null, vipExpiresAt = null, vipApiError = null, error = null) }
    fun updateVipDuration(months: Int? = null, days: Int? = null, hours: Int? = null) { val s = _state.value; _state.value = s.copy(vipMonths = months?.coerceIn(0, 12) ?: s.vipMonths, vipDays = days?.coerceIn(0, 30) ?: s.vipDays, vipHours = hours?.coerceIn(0, 720) ?: s.vipHours) }
    fun lookupVip() = performVipRequest { s -> vipApi.lookup(s.vipApiBaseUrl, s.vipAdminKey, s.vipDeviceId.trim()) }
    fun grantVip() = performVipRequest { s ->
        if (s.vipMonths == 0 && s.vipDays == 0 && s.vipHours == 0) throw IllegalArgumentException("Enter a duration greater than zero")
        vipApi.grant(s.vipApiBaseUrl, s.vipAdminKey, s.vipDeviceId.trim(), s.vipMonths, s.vipDays, s.vipHours)
    }
    fun revokeVip() = performVipRequest { s -> vipApi.revoke(s.vipApiBaseUrl, s.vipAdminKey, s.vipDeviceId.trim()) }

    fun refreshDevices() {
        val s = _state.value
        viewModelScope.launch {
            _state.value = _state.value.copy(devicesBusy = true, devicesError = null)
            runCatching { vipApi.devices(s.vipApiBaseUrl, s.vipAdminKey) }.onSuccess { result ->
                _state.value = _state.value.copy(devices = result.devices, deviceSummary = result.summary, devicesBusy = false, devicesError = null)
            }.onFailure { e -> _state.value = _state.value.copy(devicesBusy = false, devicesError = e.message ?: "Could not load users") }
        }
    }

    fun grantDevice(deviceId: String) = performDeviceVipAction(deviceId) { s -> vipApi.grant(s.vipApiBaseUrl, s.vipAdminKey, deviceId, 0, 0, 1) }
    fun revokeDevice(deviceId: String) = performDeviceVipAction(deviceId) { s -> vipApi.revoke(s.vipApiBaseUrl, s.vipAdminKey, deviceId) }

    private fun performDeviceVipAction(deviceId: String, action: suspend (AdminUiState) -> VipAdminResult) {
        val before = _state.value
        if (deviceId.trim().length < 8) { _state.value = before.copy(error = "Device ID is invalid"); return }
        viewModelScope.launch {
            _state.value = before.copy(vipBusy = true, vipDeviceId = deviceId, vipApiError = null, error = null, message = null)
            runCatching { action(before) }.onSuccess { result ->
                _state.value = _state.value.copy(vipBusy = false, vipStatus = result.status, vipExpiresAt = result.expiresAt, vipApiError = null, message = "VIP ${result.status}${result.expiresAt?.let { " · expires $it" }.orEmpty()}", error = null)
                refreshDevices()
            }.onFailure { error -> _state.value = _state.value.copy(vipBusy = false, vipApiError = error.message ?: "VIP API request failed") }
        }
    }

    private fun performVipRequest(action: suspend (AdminUiState) -> VipAdminResult) {
        val before = _state.value
        if (before.vipDeviceId.trim().length < 8) { _state.value = before.copy(error = "Enter a valid Device ID (at least 8 characters)"); return }
        viewModelScope.launch {
            _state.value = before.copy(vipBusy = true, vipApiError = null, error = null, message = null)
            runCatching { action(before) }.onSuccess { result ->
                _state.value = _state.value.copy(vipBusy = false, vipStatus = result.status, vipExpiresAt = result.expiresAt, vipApiError = null, message = "VIP ${result.status}${result.expiresAt?.let { " · expires $it" }.orEmpty()}", error = null)
            }.onFailure { error -> _state.value = _state.value.copy(vipBusy = false, vipApiError = error.message ?: "VIP API request failed") }
        }
    }
    fun testConnection() {
        val s = _state.value
        if (s.settings.owner.isBlank() || s.settings.repo.isBlank() || s.settings.path.isBlank() || s.token.isBlank()) { _state.value = s.copy(error = "Owner, repository, path, and token are required"); return }
        viewModelScope.launch {
            _state.value = s.copy(busy = true, error = null, message = null)
            runCatching { api.testConnection(s.settings, s.token) }.onSuccess { remote ->
                applyRemote(remote, "GitHub connection successful: read/write access confirmed")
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

    fun beginAdd(accessTier: String = "Free") { _state.value = _state.value.copy(editingIndex = -1, newServerTier = if (accessTier == "VIP") "VIP" else "Free") }
    fun beginEdit(index: Int) { _state.value = _state.value.copy(editingIndex = index) }
    fun closeEditor() { _state.value = _state.value.copy(editingIndex = null) }
    fun draftForEditor(): ServerDraft = _state.value.editingIndex?.let { if (it >= 0) _state.value.servers.getOrNull(it) else null } ?: ServerDraft(accessTier = _state.value.newServerTier)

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
