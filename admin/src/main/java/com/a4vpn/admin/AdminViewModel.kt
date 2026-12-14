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
    val jsonText: String = "",
    val sshPayload: String = "",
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
            _state.value = _state.value.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), jsonText = doc.json(), sshPayload = doc.sshPayload, sha = remote.sha, busy = false, message = "$message (${doc.size} servers)", error = null)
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
        _state.value = s.copy(servers = (0 until doc.size).map(doc::draftAt), jsonText = doc.json(), editingIndex = null, message = "Server draft updated", error = null)
    }
    fun delete(index: Int) { _state.value.document?.let { it.remove(index); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), jsonText = it.json(), message = "Server deleted") } }
    fun move(from: Int, to: Int) { _state.value.document?.let { it.move(from, to); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), jsonText = it.json(), message = "Order updated") } }
    fun toggle(index: Int) { _state.value.document?.let { val d = it.draftAt(index); it.upsert(index, d.copy(enabled = !d.enabled)); _state.value = _state.value.copy(servers = (0 until it.size).map(it::draftAt), jsonText = it.json(), message = "Server status updated") } }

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
                _state.value = s.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), sshPayload = doc.sshPayload, jsonText = doc.json(), error = null, message = "JSON applied (${doc.size} servers)")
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
        _state.value = s.copy(document = doc, jsonText = doc.json(), error = null, message = "SSH payload applied")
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
        _state.value = s.copy(document = doc, servers = (0 until doc.size).map(doc::draftAt), jsonText = doc.json(), sshPayload = doc.sshPayload, busy = true, error = null, message = null)
        viewModelScope.launch {
            runCatching { api.push(s.settings, s.token, sha, doc.json()) }.onSuccess { saved ->
                _state.value = _state.value.copy(busy = false, document = doc, servers = (0 until doc.size).map(doc::draftAt), jsonText = doc.json(), sshPayload = doc.sshPayload, sha = saved.sha, message = "Saved and pushed to GitHub", error = null)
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
