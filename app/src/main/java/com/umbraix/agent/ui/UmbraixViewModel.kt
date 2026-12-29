package com.umbraix.agent.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.umbraix.agent.data.ChatMessage
import com.umbraix.agent.data.ChatSession
import com.umbraix.agent.data.ChatStore
import com.umbraix.agent.data.GeminiModelInfo
import com.umbraix.agent.data.GeminiRepository
import com.umbraix.agent.data.KeyVault
import com.umbraix.agent.data.ModelClassifier
import com.umbraix.agent.data.ModelFilter
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.overlay.HyperOsHelper
import com.umbraix.agent.overlay.JarvisOverlayService
import com.umbraix.agent.overlay.OverlayReadiness
import com.umbraix.agent.overlay.OverlayStateBus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UmbraixUiState(
    val apiKey: String = "",
    val selectedModelId: String = KeyVault.DEFAULT_FAST_MODEL,
    val selectedLiveModelId: String = KeyVault.DEFAULT_LIVE_MODEL,
    val allModels: List<GeminiModelInfo> = emptyList(),
    val filteredModels: List<GeminiModelInfo> = emptyList(),
    val quickChatModels: List<GeminiModelInfo> = emptyList(),
    val activeFilter: ModelFilter = ModelFilter.FREE_FAST,
    val searchQuery: String = "",
    val isFetchingModels: Boolean = false,
    val modelStatusMessage: String = "Enter your Gemini Studio API key and tap Fetch Models.",
    val sessions: List<ChatSession> = emptyList(),
    val activeSessionId: Long = 0L,
    val isSending: Boolean = false,
    val isListening: Boolean = false,
    val lastLatencyMs: Long? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val edgeGlowEnabled: Boolean = true,
    val overlayRunning: Boolean = false,
    val overlayReadiness: OverlayReadiness = OverlayReadiness(
        canDrawOverlays = false,
        notificationsGranted = false,
        ignoringBatteryOptimizations = false,
        isXiaomiDevice = false
    )
) {
    val activeSession: ChatSession?
        get() = sessions.firstOrNull { it.id == activeSessionId }

    val messages: List<ChatMessage>
        get() = activeSession?.messages.orEmpty()

    val sortedSessions: List<ChatSession>
        get() = sessions.sortedWith(
            compareByDescending<ChatSession> { it.pinned }.thenByDescending { it.updatedAt }
        )
}

class UmbraixViewModel(application: Application) : AndroidViewModel(application) {

    private val vault = KeyVault(application)
    private val chatStore = ChatStore(application)
    private val repository = GeminiRepository()

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<UmbraixUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            OverlayStateBus.isRunning.collect { running ->
                _uiState.update { it.copy(overlayRunning = running) }
            }
        }
        if (_uiState.value.apiKey.isNotBlank()) {
            fetchModels()
        }
    }

    private fun buildInitialState(): UmbraixUiState {
        val loaded = chatStore.loadSessions()
        val initialSessions = if (loaded.isNotEmpty()) {
            loaded
        } else {
            listOf(ChatSession(id = System.currentTimeMillis(), title = "New chat"))
        }
        return UmbraixUiState(
            apiKey = vault.getApiKey(),
            selectedModelId = vault.getSelectedModelId(),
            selectedLiveModelId = vault.getSelectedLiveModelId(),
            sessions = initialSessions,
            activeSessionId = initialSessions.first().id,
            themeMode = vault.getThemeMode(),
            useDynamicColor = vault.getUseDynamicColor(),
            edgeGlowEnabled = vault.getEdgeGlowEnabled(),
            overlayRunning = OverlayStateBus.isRunning.value,
            overlayReadiness = HyperOsHelper.checkReadiness(getApplication())
        )
    }

    fun refreshOverlayReadiness() {
        val readiness = HyperOsHelper.checkReadiness(getApplication())
        _uiState.update { it.copy(overlayReadiness = readiness) }
    }

    fun setThemeMode(mode: ThemeMode) {
        vault.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        vault.saveUseDynamicColor(enabled)
        _uiState.update { it.copy(useDynamicColor = enabled) }
    }

    fun setEdgeGlowEnabled(enabled: Boolean) {
        vault.saveEdgeGlowEnabled(enabled)
        _uiState.update { it.copy(edgeGlowEnabled = enabled) }
        if (_uiState.value.overlayRunning) {
            JarvisOverlayService.start(getApplication(), enabled)
        }
    }

    fun toggleOverlay(): Boolean {
        val app = getApplication<Application>()
        val readiness = HyperOsHelper.checkReadiness(app)
        _uiState.update { it.copy(overlayReadiness = readiness) }

        if (_uiState.value.overlayRunning) {
            JarvisOverlayService.stop(app)
            return true
        }
        if (!readiness.canDrawOverlays) {
            HyperOsHelper.openOverlayPermissionSettings(app)
            return false
        }
        JarvisOverlayService.start(app, _uiState.value.edgeGlowEnabled)
        return true
    }

    fun updateApiKey(newKey: String) {
        vault.saveApiKey(newKey)
        _uiState.update { it.copy(apiKey = newKey.trim()) }
    }

    fun fetchModels() {
        val key = _uiState.value.apiKey
        if (key.isBlank()) {
            _uiState.update { it.copy(modelStatusMessage = "Paste your Gemini Studio API key first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isFetchingModels = true, modelStatusMessage = "Fetching all models from Gemini Studio...")
            }
            val result = repository.fetchAllModels(key)
            result.onSuccess { models ->
                val state = _uiState.value
                val filtered = ModelClassifier.filterAndSort(models, state.activeFilter, state.searchQuery)
                val quickChat = ModelClassifier.chatQuickModels(models, limit = 8)
                val freeCount = models.count {
                    it.isChatCapable && it.pricingTier.name == "FREE_AND_PAID"
                }
                val liveCount = models.count { it.supportsLiveBidi }
                _uiState.update {
                    it.copy(
                        allModels = models,
                        filteredModels = filtered,
                        quickChatModels = quickChat,
                        isFetchingModels = false,
                        modelStatusMessage = "Fetched ${models.size} models • $freeCount Free chat • $liveCount Live"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        modelStatusMessage = "Fetch failed: ${err.message ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun setFilter(filter: ModelFilter) {
        _uiState.update { state ->
            state.copy(
                activeFilter = filter,
                filteredModels = ModelClassifier.filterAndSort(state.allModels, filter, state.searchQuery)
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredModels = ModelClassifier.filterAndSort(state.allModels, state.activeFilter, query)
            )
        }
    }

    fun selectModel(model: GeminiModelInfo) {
        if (model.supportsLiveBidi && !model.supportsGenerateContent) {
            vault.saveSelectedLiveModelId(model.id)
            _uiState.update { it.copy(selectedLiveModelId = model.id) }
        } else {
            vault.saveSelectedModelId(model.id)
            _uiState.update { it.copy(selectedModelId = model.id) }
        }
    }

    fun selectModelById(modelId: String) {
        vault.saveSelectedModelId(modelId)
        _uiState.update { it.copy(selectedModelId = modelId) }
    }

    fun setListening(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun createNewChat() {
        val existingEmpty = _uiState.value.sessions.firstOrNull { it.messages.isEmpty() }
        if (existingEmpty != null) {
            _uiState.update { it.copy(activeSessionId = existingEmpty.id) }
            return
        }
        val fresh = ChatSession(id = System.currentTimeMillis(), title = "New chat")
        val updated = listOf(fresh) + _uiState.value.sessions
        chatStore.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated, activeSessionId = fresh.id) }
    }

    fun selectSession(sessionId: Long) {
        _uiState.update { it.copy(activeSessionId = sessionId) }
    }

    fun togglePinActiveSession() {
        val activeId = _uiState.value.activeSessionId
        val updated = _uiState.value.sessions.map { s ->
            if (s.id == activeId) s.copy(pinned = !s.pinned) else s
        }
        chatStore.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated) }
    }

    fun renameActiveSession(newTitle: String) {
        val clean = newTitle.trim().take(48)
        if (clean.isEmpty()) return
        val activeId = _uiState.value.activeSessionId
        val updated = _uiState.value.sessions.map { s ->
            if (s.id == activeId) s.copy(title = clean, updatedAt = System.currentTimeMillis()) else s
        }
        chatStore.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated) }
    }

    fun deleteSession(sessionId: Long) {
        val remaining = _uiState.value.sessions.filterNot { it.id == sessionId }
        val finalSessions = if (remaining.isNotEmpty()) {
            remaining
        } else {
            listOf(ChatSession(id = System.currentTimeMillis(), title = "New chat"))
        }
        chatStore.saveSessions(finalSessions)
        val nextActive = if (_uiState.value.activeSessionId == sessionId) {
            finalSessions.first().id
        } else {
            _uiState.value.activeSessionId
        }
        _uiState.update { it.copy(sessions = finalSessions, activeSessionId = nextActive) }
    }

    fun sendCommand(rawPrompt: String, viaVoice: Boolean = false) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _uiState.value.isSending) return

        val key = _uiState.value.apiKey
        val modelId = _uiState.value.selectedModelId
        val sessionId = _uiState.value.activeSessionId

        val userMsg = ChatMessage(
            id = System.currentTimeMillis(),
            isUser = true,
            text = prompt,
            viaVoice = viaVoice
        )
        appendMessage(sessionId, userMsg, autoTitleFrom = prompt)

        if (key.isBlank()) {
            appendMessage(
                sessionId,
                ChatMessage(
                    id = System.currentTimeMillis() + 1,
                    isUser = false,
                    text = "Add your Gemini Studio API key in **BYOK Models & Key** first, then send your command again.",
                    modelUsed = "Local Guard",
                    isError = true
                )
            )
            return
        }

        val conversationHistory = _uiState.value.messages
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true) }
            val result = repository.sendConversation(
                apiKey = key,
                modelId = modelId,
                history = conversationHistory
            )
            result.onSuccess { reply ->
                appendMessage(
                    sessionId,
                    ChatMessage(
                        id = System.currentTimeMillis() + 2,
                        isUser = false,
                        text = reply.text,
                        modelUsed = reply.modelId,
                        latencyMs = reply.latencyMs
                    )
                )
                _uiState.update { it.copy(isSending = false, lastLatencyMs = reply.latencyMs) }
            }.onFailure { err ->
                appendMessage(
                    sessionId,
                    ChatMessage(
                        id = System.currentTimeMillis() + 2,
                        isUser = false,
                        text = "Request failed on `$modelId`: ${err.message ?: "Unknown error"}",
                        modelUsed = modelId,
                        isError = true
                    )
                )
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    private fun appendMessage(sessionId: Long, msg: ChatMessage, autoTitleFrom: String? = null) {
        val now = System.currentTimeMillis()
        val updated = _uiState.value.sessions.map { session ->
            if (session.id == sessionId) {
                val nextTitle = if (
                    autoTitleFrom != null &&
                    (session.title == "New chat" || session.messages.isEmpty())
                ) {
                    autoTitleFrom.replace("\n", " ").trim().take(38)
                } else {
                    session.title
                }
                session.copy(
                    title = nextTitle,
                    messages = session.messages + msg,
                    updatedAt = now
                )
            } else {
                session
            }
        }
        chatStore.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated) }
    }
}
