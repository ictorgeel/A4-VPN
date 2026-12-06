package com.a4vpn.admin

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.a4vpn.admin.data.ConflictException
import com.a4vpn.admin.data.CredentialStore
import com.a4vpn.admin.data.GitHubRepository
import com.a4vpn.admin.data.RemoteConfig
import com.a4vpn.admin.model.ConfigDocument
import com.a4vpn.admin.model.RepoSettings
import com.a4vpn.admin.model.ServerDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminUiState(
    val settings: RepoSettings = RepoSettings(),
    val token: String = "",
    val servers: List<ServerDraft> = emptyList(),
    val document: ConfigDocument? = null,
    val sha: String? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val editingIndex: Int? = null
)

class AdminViewModel(app: Application) : AndroidViewModel(app) {
    private val store = CredentialStore(app)
    private val api = GitHubRepository()
    private val _state = MutableStateFlow(AdminUiState(settings = store.readSettings(), token = store.readToken()))
    val state = _state.asStateFlow()

    fun updateSettings(settings: RepoSettings, token: String) { _state.value = _state.value.copy(settings = settings, token = token, error = null, message = null) }
    fun saveCredentials() { store.save(_state.value.settings, _state.value.token); _state.value = _state.value.copy(message = "Settings saved securely") }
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
            _state.value = _state.value.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), sha = remote.sha, busy = false, message = "$message (${doc.size} servers)", error = null)
        }.onFailure { e -> _state.value = _state.value.copy(busy = false, error = e.message ?: "Invalid config JSON") }
    }

    fun beginAdd() { _state.value = _state.value.copy(editingIndex = -1) }
    fun beginEdit(index: Int) { _state.value = _state.value.copy(editingIndex = index) }
    fun closeEditor() { _state.value = _state.value.copy(editingIndex = null) }
    fun draftForEditor(): ServerDraft = _state.value.editingIndex?.let { if (it >= 0) _state.value.servers.getOrNull(it) else null } ?: ServerDraft()

    fun saveDraft(draft: ServerDraft) {
        val s = _state.value; val doc = s.document ?: return
        val index = s.editingIndex?.takeIf { it >= 0 }
        doc.upsert(index, draft)
        _state.value = s.copy(servers = (0 until doc.size).map(doc::draftAt), editingIndex = null, message = "Server draft updated", error = null)
    }
    fun delete(index: Int) { _state.value.document?.let { it.remove(index); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), message = "Server deleted") } }
    fun move(from: Int, to: Int) { _state.value.document?.let { it.move(from, to); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), message = "Order updated") } }
    fun toggle(index: Int) { _state.value.document?.let { val d = it.draftAt(index); it.upsert(index, d.copy(enabled = !d.enabled)); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), message = "Server status updated") } }

    fun push() {
        val s = _state.value; val doc = s.document; val sha = s.sha
        if (doc == null || sha == null) { _state.value = s.copy(error = "Load the config before saving"); return }
        viewModelScope.launch {
            _state.value = s.copy(busy = true, error = null, message = null)
            runCatching { api.push(s.settings, s.token, sha, doc.json()) }.onSuccess { saved ->
                _state.value = _state.value.copy(busy = false, sha = saved.sha, message = "Saved and pushed to GitHub", error = null)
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
