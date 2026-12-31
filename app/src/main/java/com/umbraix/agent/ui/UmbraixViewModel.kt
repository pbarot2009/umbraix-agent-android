package com.umbraix.agent.ui

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.umbraix.agent.accessibility.AccessibilityBridge
import com.umbraix.agent.accessibility.ActionResult
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.accessibility.ScrollDirection
import com.umbraix.agent.agent.AutonomousAgentLoop
import com.umbraix.agent.agent.AutonomousUiState
import com.umbraix.agent.agent.PhoneTools
import com.umbraix.agent.data.ChatMessage
import com.umbraix.agent.data.ChatSession
import com.umbraix.agent.data.ChatStore
import com.umbraix.agent.data.GeminiModelInfo
import com.umbraix.agent.data.GeminiRepository
import com.umbraix.agent.data.KeyVault
import com.umbraix.agent.data.ModelClassifier
import com.umbraix.agent.data.ModelFilter
import com.umbraix.agent.data.PricingTier
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.live.GeminiLiveClient
import com.umbraix.agent.live.LiveConnectionState
import com.umbraix.agent.live.LiveSessionState
import com.umbraix.agent.memory.AgentMemoryDb
import com.umbraix.agent.memory.MemoryEntry
import com.umbraix.agent.overlay.HyperOsHelper
import com.umbraix.agent.overlay.JarvisOverlayService
import com.umbraix.agent.overlay.LiveBubbleState
import com.umbraix.agent.overlay.OverlayAction
import com.umbraix.agent.overlay.OverlayReadiness
import com.umbraix.agent.overlay.OverlayStateBus
import com.umbraix.agent.safety.ActionSafetyGate
import com.umbraix.agent.safety.RiskLevel
import com.umbraix.agent.vision.VisionFrameBus
import com.umbraix.agent.vision.VisionTelemetry
import com.umbraix.agent.voice.UmbraixTtsEngine
import com.umbraix.agent.voice.UmbraixVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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
    val isRecordingVoice: Boolean = false,
    val voiceAmplitude: Float = 0f,
    val voiceWaveform: List<Float> = List(24) { 0.08f },
    val voiceElapsedSeconds: Int = 0,
    val speakRepliesEnabled: Boolean = false,
    val lastLatencyMs: Long? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val edgeGlowEnabled: Boolean = true,
    val edgeGlowIntensity: Float = KeyVault.DEFAULT_EDGE_GLOW_INTENSITY,
    val autonomousMaxSteps: Int = KeyVault.DEFAULT_AUTONOMOUS_MAX_STEPS,
    val visionJpegQuality: Int = KeyVault.DEFAULT_VISION_JPEG_QUALITY,
    val overlayRunning: Boolean = false,
    val accessibilityConnected: Boolean = false,
    val accessibilityLastPackage: String = "None",
    val accessibilityTreePreview: String = "Enable Accessibility & tap Inspect UI Tree to preview live screen nodes.",
    val accessibilityStatus: String = "Idle",
    val visionTelemetry: VisionTelemetry = VisionTelemetry(),
    val autoAttachScreenVision: Boolean = true,
    val liveSession: LiveSessionState = LiveSessionState(),
    val autonomousState: AutonomousUiState = AutonomousUiState(),
    val memoryEntries: List<MemoryEntry> = emptyList(),
    val overlayReadiness: OverlayReadiness = OverlayReadiness(
        canDrawOverlays = false,
        notificationsGranted = false,
        ignoringBatteryOptimizations = false,
        accessibilityEnabledInSettings = false,
        isXiaomiDevice = false
    ),
    val vaultPersistent: Boolean = true,
    val autostartConfirmed: Boolean = false,
    val lastErrorMessage: String? = null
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

    private val vaultDeferred = CompletableDeferred<KeyVault>()
    private val chatStore = ChatStore(application)
    private val repository = GeminiRepository()
    private val voiceEngine = UmbraixVoiceEngine(viewModelScope)
    private val ttsEngine = UmbraixTtsEngine(application)
    private val liveClient = GeminiLiveClient(application, viewModelScope)
    private val memoryDb = AgentMemoryDb(application)
    private val autonomousLoop = AutonomousAgentLoop()

    private var autonomousJob: Job? = null
    private var streamJob: Job? = null
    private var fetchModelsJob: Job? = null
    private var persistJob: Job? = null
    private val persistMutex = Mutex()
    private val pendingPersistSnapshot = AtomicReference<List<ChatSession>?>(null)
    private val messageIdSeq = AtomicLong(System.currentTimeMillis() * 1000L)
    private val sessionIdSeq = AtomicLong(System.currentTimeMillis())
    private val initialPlaceholderId = sessionIdSeq.incrementAndGet()

    private val _uiState = MutableStateFlow(
        UmbraixUiState(
            sessions = listOf(ChatSession(id = initialPlaceholderId, title = "New chat")),
            activeSessionId = initialPlaceholderId,
            overlayRunning = OverlayStateBus.isRunning.value,
            accessibilityConnected = AccessibilityBridge.isConnected.value,
            visionTelemetry = VisionFrameBus.telemetry.value
        )
    )
    val uiState: StateFlow<UmbraixUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val v = KeyVault(getApplication())
            vaultDeferred.complete(v)
            val loaded = chatStore.loadSessions()
            val memories = memoryDb.listAll()
            val readiness = HyperOsHelper.checkReadiness(getApplication())
            val autostartOk = autostartPrefs().getBoolean(PREF_HYPEROS_AUTOSTART_OK, false)
            val themeMode = v.getThemeMode()
            val useDynamic = v.getUseDynamicColor()
            val glowEnabled = v.getEdgeGlowEnabled()
            val glowIntensity = v.getEdgeGlowIntensity()
            val apiKey = v.getApiKey()
            val modelId = v.getSelectedModelId()
            val liveModelId = v.getSelectedLiveModelId()
            val maxSteps = v.getAutonomousMaxSteps()
            val jpegQuality = v.getVisionJpegQuality()
            val persistent = v.isPersistentVaultAvailable()

            OverlayStateBus.setEdgeGlowConfig(glowEnabled, glowIntensity)
            OverlayStateBus.updateTheme(themeMode, useDynamic)

            _uiState.update { current ->
                val shouldLoadSessions = current.sessions.size == 1 &&
                    current.sessions.first().id == initialPlaceholderId &&
                    current.sessions.first().messages.isEmpty()
                val nextSessions = when {
                    !shouldLoadSessions -> current.sessions
                    loaded.isNotEmpty() -> loaded
                    else -> current.sessions
                }
                val nextActiveId = when {
                    !shouldLoadSessions -> current.activeSessionId
                    loaded.isNotEmpty() -> loaded.first().id
                    else -> current.activeSessionId
                }
                current.copy(
                    apiKey = if (current.apiKey.isBlank()) apiKey else current.apiKey,
                    selectedModelId = modelId,
                    selectedLiveModelId = liveModelId,
                    sessions = nextSessions,
                    activeSessionId = nextActiveId,
                    themeMode = themeMode,
                    useDynamicColor = useDynamic,
                    edgeGlowEnabled = glowEnabled,
                    edgeGlowIntensity = glowIntensity,
                    autonomousMaxSteps = maxSteps,
                    visionJpegQuality = jpegQuality,
                    memoryEntries = memories,
                    overlayReadiness = readiness,
                    vaultPersistent = persistent,
                    autostartConfirmed = autostartOk,
                    lastErrorMessage = if (!persistent) {
                        "Keystore unavailable — API key will stay in memory for this session only."
                    } else {
                        current.lastErrorMessage
                    }
                )
            }

            if (apiKey.isNotBlank()) {
                fetchModels()
            }
        }

        viewModelScope.launch {
            OverlayStateBus.isRunning.collect { running ->
                _uiState.update { it.copy(overlayRunning = running) }
            }
        }
        viewModelScope.launch {
            OverlayStateBus.shutdownAllEvents.collect {
                shutdownActiveSessions()
            }
        }
        viewModelScope.launch {
            OverlayStateBus.overlayActions.collect { action ->
                when (action) {
                    OverlayAction.ToggleLive -> toggleLiveSession()
                    OverlayAction.ToggleMute -> toggleLiveMute()
                    OverlayAction.StopAgent -> stopAutonomousGoal()
                    OverlayAction.StopVision -> com.umbraix.agent.vision.ScreenVisionService.stop(getApplication())
                    OverlayAction.StopAll -> {
                        liveClient.stopSession()
                        com.umbraix.agent.vision.ScreenVisionService.stop(getApplication())
                        stopAutonomousGoal()
                    }
                }
            }
        }
        viewModelScope.launch {
            AccessibilityBridge.isConnected.collect { connected ->
                _uiState.update { it.copy(accessibilityConnected = connected) }
            }
        }
        viewModelScope.launch {
            AccessibilityBridge.lastActivePackage.collect { pkg ->
                _uiState.update { it.copy(accessibilityLastPackage = pkg) }
            }
        }
        viewModelScope.launch {
            AccessibilityBridge.lastTreeSummary.collect { tree ->
                _uiState.update { it.copy(accessibilityTreePreview = tree) }
            }
        }
        viewModelScope.launch {
            AccessibilityBridge.lastActionStatus.collect { status ->
                _uiState.update { it.copy(accessibilityStatus = status) }
            }
        }
        viewModelScope.launch {
            VisionFrameBus.telemetry.collect { vision ->
                _uiState.update { it.copy(visionTelemetry = vision) }
                OverlayStateBus.updateVisionActive(vision.isCapturing && !vision.isSecureScreenDetected)
                syncOverlayBubble()
            }
        }
        viewModelScope.launch {
            liveClient.state.collect { live ->
                _uiState.update { it.copy(liveSession = live) }
                OverlayStateBus.updateLiveStatus(
                    active = live.connectionState == LiveConnectionState.CONNECTED || live.connectionState == LiveConnectionState.CONNECTING,
                    muted = live.isMuted,
                    amplitude = live.inputLevel
                )
                syncOverlayBubble()
            }
        }
        viewModelScope.launch {
            autonomousLoop.state.collect { auto ->
                _uiState.update { it.copy(autonomousState = auto) }
            }
        }
        viewModelScope.launch {
            voiceEngine.isRecording.collect { rec ->
                _uiState.update { it.copy(isRecordingVoice = rec) }
            }
        }
        viewModelScope.launch {
            voiceEngine.amplitude.collect { amp ->
                _uiState.update { it.copy(voiceAmplitude = amp) }
            }
        }
        viewModelScope.launch {
            voiceEngine.waveformBars.collect { bars ->
                _uiState.update { it.copy(voiceWaveform = bars) }
            }
        }
        viewModelScope.launch {
            voiceEngine.elapsedSeconds.collect { secs ->
                _uiState.update { it.copy(voiceElapsedSeconds = secs) }
            }
        }
    }

    private fun autostartPrefs() =
        getApplication<Application>().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun syncOverlayBubble() {
        val state = _uiState.value
        val live = state.liveSession
        val vision = state.visionTelemetry
        val bubble = when {
            live.connectionState == LiveConnectionState.ERROR ->
                LiveBubbleState(statusLabel = "Gemini Live Error", messageText = live.statusDetail, isError = true)
            live.connectionState == LiveConnectionState.CONNECTING ->
                LiveBubbleState(statusLabel = "Gemini Live Starting…", messageText = live.modelId)
            live.connectionState == LiveConnectionState.CONNECTED ->
                LiveBubbleState(
                    statusLabel = if (vision.isCapturing && !vision.isSecureScreenDetected) "Live • Vision 1 FPS" else "Gemini Live • Voice",
                    messageText = live.lastAiTranscript.ifBlank { live.lastUserTranscript.ifBlank { "Listening…" } }
                )
            vision.isSecureScreenDetected ->
                LiveBubbleState(statusLabel = "Privacy Shield Active", messageText = "FLAG_SECURE paused screen capture.")
            vision.isCapturing ->
                LiveBubbleState(statusLabel = "Screen Vision • 1 FPS", messageText = "Watching screen safely (${vision.lastFrameSizeKb} KB)")
            else -> LiveBubbleState()
        }
        OverlayStateBus.updateLiveBubble(bubble)
    }

    override fun onCleared() {
        shutdownActiveSessions()
        persistJob?.cancel()
        persistJob = null
        val finalSnapshot = pendingPersistSnapshot.getAndSet(null)
        if (finalSnapshot != null) {
            Thread {
                runCatching { chatStore.saveSessions(finalSnapshot) }
            }.apply { isDaemon = true }.start()
        }
        liveClient.close()
        ttsEngine.shutdown()
        memoryDb.close()
        super.onCleared()
    }

    private fun shutdownActiveSessions() {
        AgentKillSwitch.triggerAbort()
        ActionSafetyGate.resolve(false)
        autonomousJob?.cancel()
        autonomousJob = null
        streamJob?.cancel()
        streamJob = null
        fetchModelsJob?.cancel()
        fetchModelsJob = null
        voiceEngine.cancelRecording()
        liveClient.stopSession()
        ttsEngine.stop()
        _uiState.update { it.copy(isSending = false) }
    }

    fun clearLastError() {
        _uiState.update { it.copy(lastErrorMessage = null) }
    }

    fun clearLiveTranscript() {
        liveClient.clearTranscripts()
    }

    fun speakMessage(text: String) {
        if (text.isBlank()) return
        ttsEngine.speak(text)
    }

    fun stopSpeaking() {
        ttsEngine.stop()
    }

    fun setAutostartConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(autostartConfirmed = confirmed) }
        viewModelScope.launch(Dispatchers.IO) {
            autostartPrefs().edit().putBoolean(PREF_HYPEROS_AUTOSTART_OK, confirmed).apply()
        }
    }

    // --- Phase 8 Local SQLite Memory Controls ---

    fun addMemory(key: String, value: String, category: String = "fact") {
        viewModelScope.launch(Dispatchers.IO) {
            if (memoryDb.upsert(key, value, category)) {
                val refreshed = memoryDb.listAll()
                _uiState.update { it.copy(memoryEntries = refreshed) }
            }
        }
    }

    fun updateMemory(id: Long, key: String, value: String, category: String = "fact") {
        val cleanKey = key.trim()
        val cleanVal = value.trim()
        if (cleanKey.isEmpty() || cleanVal.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = memoryDb.listAll(limit = 500).firstOrNull { it.id == id }
            if (memoryDb.upsert(cleanKey, cleanVal, category)) {
                if (existing != null && existing.key != cleanKey) {
                    memoryDb.deleteById(id)
                }
                val refreshed = memoryDb.listAll()
                _uiState.update { it.copy(memoryEntries = refreshed) }
            }
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            if (memoryDb.deleteById(id)) {
                val refreshed = memoryDb.listAll()
                _uiState.update { it.copy(memoryEntries = refreshed) }
            }
        }
    }

    fun clearMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            memoryDb.clearAll()
            _uiState.update { it.copy(memoryEntries = emptyList()) }
        }
    }

    fun refreshOverlayReadiness() {
        viewModelScope.launch(Dispatchers.IO) {
            val readiness = HyperOsHelper.checkReadiness(getApplication())
            _uiState.update { it.copy(overlayReadiness = readiness) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        val useDynamic = _uiState.value.useDynamicColor
        _uiState.update { it.copy(themeMode = mode) }
        OverlayStateBus.updateTheme(mode, useDynamic)
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveThemeMode(mode)
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        val mode = _uiState.value.themeMode
        _uiState.update { it.copy(useDynamicColor = enabled) }
        OverlayStateBus.updateTheme(mode, enabled)
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveUseDynamicColor(enabled)
        }
    }

    fun setEdgeGlowEnabled(enabled: Boolean) {
        val intensity = _uiState.value.edgeGlowIntensity
        _uiState.update { it.copy(edgeGlowEnabled = enabled) }
        OverlayStateBus.setEdgeGlowConfig(enabled, intensity)
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveEdgeGlowEnabled(enabled)
        }
    }

    fun setEdgeGlowIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0.25f, 1.5f)
        val glowEnabled = _uiState.value.edgeGlowEnabled
        _uiState.update { it.copy(edgeGlowIntensity = clamped) }
        OverlayStateBus.setEdgeGlowConfig(glowEnabled, clamped)
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveEdgeGlowIntensity(clamped)
        }
    }

    fun setAutonomousMaxSteps(steps: Int) {
        val clamped = steps.coerceIn(3, 25)
        _uiState.update { it.copy(autonomousMaxSteps = clamped) }
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveAutonomousMaxSteps(clamped)
        }
    }

    fun setVisionJpegQuality(quality: Int) {
        val clamped = quality.coerceIn(40, 95)
        _uiState.update { it.copy(visionJpegQuality = clamped) }
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveVisionJpegQuality(clamped)
        }
    }

    fun toggleSpeakReplies() {
        val next = !_uiState.value.speakRepliesEnabled
        if (!next) ttsEngine.stop()
        _uiState.update { it.copy(speakRepliesEnabled = next) }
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
        return runCatching {
            JarvisOverlayService.start(app, _uiState.value.edgeGlowEnabled)
            true
        }.getOrDefault(false)
    }

    // --- Phase 7 Autonomous Multi-Step Loop Controls ---

    fun startAutonomousGoal(goal: String) {
        val clean = goal.trim()
        if (clean.isEmpty()) return
        val prevJob = autonomousJob
        prevJob?.cancel()
        val key = _uiState.value.apiKey
        val modelId = _uiState.value.selectedModelId
        val maxSteps = _uiState.value.autonomousMaxSteps
        autonomousJob = viewModelScope.launch {
            prevJob?.join()
            val summary = autonomousLoop.runGoal(
                apiKey = key,
                modelId = modelId,
                goal = clean,
                maxSteps = maxSteps,
                context = getApplication()
            )
            appendMessage(
                _uiState.value.activeSessionId,
                ChatMessage(
                    id = nextMessageId(),
                    isUser = false,
                    text = "**Autonomous Loop finished:** $summary",
                    modelUsed = "Auto Loop"
                )
            )
        }
    }

    fun stopAutonomousGoal() {
        AgentKillSwitch.triggerAbort()
        autonomousJob?.cancel()
        autonomousJob = null
    }

    // --- Phase 6 Gemini Live Real-Time Controls ---

    fun toggleLiveSession() {
        val current = _uiState.value.liveSession.connectionState
        if (current == LiveConnectionState.CONNECTED || current == LiveConnectionState.CONNECTING) {
            liveClient.stopSession()
        } else {
            val micGranted = ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!micGranted) {
                _uiState.update {
                    it.copy(lastErrorMessage = "Microphone permission required for Gemini Live. Grant RECORD_AUDIO and try again.")
                }
                return
            }
            if (!_uiState.value.autonomousState.isRunning) {
                AgentKillSwitch.reset()
            }
            ttsEngine.stop()
            voiceEngine.cancelRecording()
            liveClient.startSession(
                apiKey = _uiState.value.apiKey,
                modelId = _uiState.value.selectedLiveModelId,
                voiceName = _uiState.value.liveSession.voiceName
            )
        }
    }

    fun toggleLiveMute() {
        liveClient.toggleMute()
    }

    fun setLiveVoice(voiceName: String) {
        liveClient.setVoice(voiceName)
    }

    fun toggleAutoAttachScreenVision(enabled: Boolean) {
        _uiState.update { it.copy(autoAttachScreenVision = enabled) }
    }

    fun inspectUiTree() {
        viewModelScope.launch(Dispatchers.IO) {
            AccessibilityBridge.captureScreenTree()
        }
    }

    fun runTestAction(actionName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!_uiState.value.autonomousState.isRunning) {
                AgentKillSwitch.reset()
            }
            when (actionName) {
                "open_settings" -> AccessibilityBridge.openApp("Settings")
                "scroll_down" -> AccessibilityBridge.scroll(ScrollDirection.DOWN)
                "go_home" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME, "Home")
                "notifications" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notifications")
                "recents" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents")
            }
        }
    }

    fun startInAppVoice(): Boolean {
        val liveState = _uiState.value.liveSession.connectionState
        if (liveState == LiveConnectionState.CONNECTED || liveState == LiveConnectionState.CONNECTING) {
            liveClient.stopSession()
        }
        ttsEngine.stop()
        return voiceEngine.startRecording()
    }

    fun cancelInAppVoice() {
        voiceEngine.cancelRecording()
    }

    fun stopAndSendInAppVoice() {
        val secs = _uiState.value.voiceElapsedSeconds.coerceAtLeast(1)
        val wav = voiceEngine.stopAndBuildWav()
        if (wav == null) {
            _uiState.update {
                it.copy(lastErrorMessage = "Recording too short — speak a little longer and try again.")
            }
            return
        }
        sendVoiceAudio(wav, secs)
    }

    fun stopGenerating() {
        streamJob?.cancel()
        streamJob = null
        ttsEngine.stop()
        _uiState.update { it.copy(isSending = false) }
    }

    fun updateApiKey(newKey: String) {
        val clean = newKey.trim()
        _uiState.update { it.copy(apiKey = clean) }
        viewModelScope.launch(Dispatchers.IO) {
            val v = vaultDeferred.await()
            val persisted = v.saveApiKey(clean)
            val persistentAvail = v.isPersistentVaultAvailable()
            _uiState.update { state ->
                state.copy(
                    vaultPersistent = persistentAvail,
                    lastErrorMessage = if (!persisted && clean.isNotEmpty()) {
                        "Keystore unavailable — API key kept in memory for this session only."
                    } else if (persisted && state.lastErrorMessage?.contains("memory for this session") == true) {
                        null
                    } else {
                        state.lastErrorMessage
                    }
                )
            }
        }
    }

    fun fetchModels() {
        val key = _uiState.value.apiKey
        if (key.isBlank()) {
            _uiState.update { it.copy(modelStatusMessage = "Paste your Gemini Studio API key first.") }
            return
        }
        fetchModelsJob?.cancel()
        fetchModelsJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isFetchingModels = true, modelStatusMessage = "Fetching all models from Gemini Studio...")
            }
            val result = repository.fetchAllModels(key)
            if (!isActive) return@launch
            result.onSuccess { models ->
                val freeCount = models.count {
                    it.isChatCapable && it.pricingTier == PricingTier.FREE_AND_PAID
                }
                val liveCount = models.count { it.supportsLiveBidi }
                _uiState.update { state ->
                    state.copy(
                        allModels = models,
                        filteredModels = ModelClassifier.filterAndSort(models, state.activeFilter, state.searchQuery),
                        quickChatModels = ModelClassifier.chatQuickModels(models, limit = 8),
                        isFetchingModels = false,
                        modelStatusMessage = "Fetched ${models.size} models • $freeCount Free chat • $liveCount Live"
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.message ?: "Unknown error"
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        modelStatusMessage = "Fetch failed: $msg",
                        lastErrorMessage = "Model fetch failed: $msg"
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
        when {
            model.supportsLiveBidi && !model.isChatCapable -> selectLiveModel(model)
            model.isChatCapable -> selectChatModel(model)
            model.supportsLiveBidi -> selectLiveModel(model)
        }
    }

    fun selectChatModel(model: GeminiModelInfo) {
        if (!model.isChatCapable) return
        _uiState.update { it.copy(selectedModelId = model.id) }
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveSelectedModelId(model.id)
        }
    }

    fun selectLiveModel(model: GeminiModelInfo) {
        if (!model.supportsLiveBidi) return
        _uiState.update { it.copy(selectedLiveModelId = model.id) }
        viewModelScope.launch(Dispatchers.IO) {
            vaultDeferred.await().saveSelectedLiveModelId(model.id)
        }
    }

    fun createNewChat() {
        stopGenerating()
        var snapshot: List<ChatSession> = emptyList()
        var created = false
        _uiState.update { current ->
            val existingEmpty = current.sessions.firstOrNull { it.messages.isEmpty() }
            if (existingEmpty != null) {
                current.copy(activeSessionId = existingEmpty.id)
            } else {
                val fresh = ChatSession(id = nextSessionId(), title = "New chat")
                val updated = listOf(fresh) + current.sessions
                snapshot = updated
                created = true
                current.copy(sessions = updated, activeSessionId = fresh.id)
            }
        }
        if (created) {
            schedulePersist(snapshot, immediate = true)
        }
    }

    fun selectSession(sessionId: Long) {
        stopGenerating()
        _uiState.update { it.copy(activeSessionId = sessionId) }
    }

    fun togglePinActiveSession() {
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            val activeId = current.activeSessionId
            val updated = current.sessions.map { s ->
                if (s.id == activeId) s.copy(pinned = !s.pinned) else s
            }
            snapshot = updated
            current.copy(sessions = updated)
        }
        schedulePersist(snapshot, immediate = true)
    }

    fun renameActiveSession(newTitle: String) {
        val clean = newTitle.trim().take(48)
        if (clean.isEmpty()) return
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            val activeId = current.activeSessionId
            val updated = current.sessions.map { s ->
                if (s.id == activeId) s.copy(title = clean, updatedAt = System.currentTimeMillis()) else s
            }
            snapshot = updated
            current.copy(sessions = updated)
        }
        schedulePersist(snapshot, immediate = true)
    }

    fun deleteSession(sessionId: Long) {
        deleteSessionWithUndo(sessionId)
    }

    fun deleteSessionWithUndo(sessionId: Long): ChatSession? {
        if (_uiState.value.activeSessionId == sessionId) {
            stopGenerating()
        }
        var removed: ChatSession? = null
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            val target = current.sessions.firstOrNull { it.id == sessionId } ?: return@update current
            removed = target
            val remaining = current.sessions.filterNot { it.id == sessionId }
            val finalSessions = if (remaining.isNotEmpty()) {
                remaining
            } else {
                listOf(ChatSession(id = nextSessionId(), title = "New chat"))
            }
            val nextActive = if (current.activeSessionId == sessionId) {
                finalSessions.first().id
            } else {
                current.activeSessionId
            }
            snapshot = finalSessions
            current.copy(sessions = finalSessions, activeSessionId = nextActive)
        }
        if (removed != null && snapshot.isNotEmpty()) {
            schedulePersist(snapshot, immediate = true)
        }
        return removed
    }

    fun restoreSession(session: ChatSession) {
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            if (current.sessions.any { it.id == session.id }) return@update current
            val withoutPlaceholder = if (
                current.sessions.size == 1 &&
                current.sessions.first().title == "New chat" &&
                current.sessions.first().messages.isEmpty()
            ) {
                emptyList()
            } else {
                current.sessions
            }
            val updated = listOf(session) + withoutPlaceholder
            snapshot = updated
            current.copy(
                sessions = updated,
                activeSessionId = if (current.isSending) current.activeSessionId else session.id
            )
        }
        if (snapshot.isNotEmpty()) {
            schedulePersist(snapshot, immediate = true)
        }
    }

    fun retryLastMessage() {
        val state = _uiState.value
        if (state.isSending) return
        val active = state.activeSession ?: return
        val lastUser = active.messages.lastOrNull { it.isUser } ?: return
        val sessionId = active.id
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            val updated = current.sessions.map { session ->
                if (session.id == sessionId) {
                    val msgs = session.messages.toMutableList()
                    while (msgs.isNotEmpty() && !msgs.last().isUser && msgs.last().isError) {
                        msgs.removeAt(msgs.lastIndex)
                    }
                    session.copy(messages = msgs, updatedAt = System.currentTimeMillis())
                } else {
                    session
                }
            }
            snapshot = updated
            current.copy(sessions = updated, lastErrorMessage = null)
        }
        schedulePersist(snapshot, immediate = true)

        val vision = VisionFrameBus.telemetry.value
        val attachVision = _uiState.value.autoAttachScreenVision &&
            vision.isCapturing &&
            !vision.isSecureScreenDetected
        executeStreamingTurn(
            userDisplayText = lastUser.text,
            viaVoice = lastUser.viaVoice,
            audioWavBytes = null,
            forceAttachVision = attachVision,
            appendUserMessage = false
        )
    }

    fun sendCommand(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _uiState.value.isSending) return

        // Phase 8 persistent memory command: /remember <key>=<value>
        if (prompt.startsWith("/remember ", ignoreCase = true)) {
            val body = prompt.substringAfter(" ", "").trim()
            val eqIdx = body.indexOf('=')
            val sessionId = _uiState.value.activeSessionId
            appendMessage(sessionId, ChatMessage(id = nextMessageId(), isUser = true, text = prompt), autoTitleFrom = prompt)
            if (eqIdx > 0 && eqIdx < body.lastIndex) {
                val k = body.substring(0, eqIdx).trim()
                val v = body.substring(eqIdx + 1).trim()
                addMemory(k, v, "user")
                appendMessage(
                    sessionId,
                    ChatMessage(
                        id = nextMessageId(),
                        isUser = false,
                        text = "Saved to local SQLite memory: **$k** = $v",
                        modelUsed = "Memory DB"
                    )
                )
            } else {
                appendMessage(
                    sessionId,
                    ChatMessage(
                        id = nextMessageId(),
                        isUser = false,
                        text = "Usage: `/remember key=value` (e.g., `/remember name=Shiv`)",
                        modelUsed = "Memory DB"
                    )
                )
            }
            return
        }

        // Phase 7 autonomous multi-step loop command: /auto <goal>
        if (prompt.startsWith("/auto ", ignoreCase = true)) {
            val goal = prompt.substringAfter(" ", "").trim()
            appendMessage(_uiState.value.activeSessionId, ChatMessage(id = nextMessageId(), isUser = true, text = prompt), autoTitleFrom = goal)
            startAutonomousGoal(goal)
            return
        }

        // Phase 5 on-demand Screen Vision command: /see [optional question]
        if (prompt.equals("/see", ignoreCase = true) || prompt.startsWith("/see ", ignoreCase = true)) {
            val question = prompt.substringAfter(" ", "").trim()
                .ifEmpty { "Describe what is currently visible on my Android screen and highlight the main interactive actions." }
            sendVisionGroundedCommand(question)
            return
        }

        // Phase 4 direct phone-control slash commands (/inspect, /open, /tap, /type, /scroll, /home, /back)
        if (prompt.startsWith("/")) {
            handleDirectPhoneCommand(prompt)
            return
        }

        val vision = VisionFrameBus.telemetry.value
        val attachVision = _uiState.value.autoAttachScreenVision &&
            vision.isCapturing &&
            !vision.isSecureScreenDetected
        executeStreamingTurn(
            userDisplayText = prompt,
            viaVoice = false,
            audioWavBytes = null,
            forceAttachVision = attachVision
        )
    }

    private fun handleDirectPhoneCommand(command: String) {
        val sessionId = _uiState.value.activeSessionId
        appendMessage(sessionId, ChatMessage(id = nextMessageId(), isUser = true, text = command), autoTitleFrom = command)

        viewModelScope.launch(Dispatchers.IO) {
            if (!_uiState.value.autonomousState.isRunning) {
                AgentKillSwitch.reset()
            }
            val parts = command.split(Regex("\\s+"), limit = 3)
            val cmd = parts[0].lowercase()
            val replyText = when (cmd) {
                "/inspect" -> {
                    AccessibilityBridge.captureScreenTree().fold(
                        onSuccess = { tree -> "Captured live UI tree:\n```text\n${tree.take(2800)}\n```" },
                        onFailure = { "Action Engine error: ${it.message}. Enable **Umbraix Agent Action Engine** in Control Center." }
                    )
                }
                "/open" -> {
                    val app = command.substringAfter(" ", "").trim()
                    val res = AccessibilityBridge.openApp(app, fallbackContext = getApplication())
                    res.message
                }
                "/tap" -> {
                    val id = parts.getOrNull(1)?.toIntOrNull()
                    if (id == null) "Usage: `/tap <nodeId>` (run `/inspect` first)"
                    else {
                        val treeCtx = AccessibilityBridge.lastTreeSummary.value
                        val line = treeCtx.lineSequence().firstOrNull { it.trimStart().startsWith("[$id]") }.orEmpty()
                        val risk = ActionSafetyGate.classifyRisk("tap_node", "node $id", line)
                        if (risk.level != RiskLevel.SAFE && !ActionSafetyGate.requestApproval("tap_node", "Tap node #$id ${line.take(80)}", risk)) {
                            "Action cancelled by user safety gate."
                        } else {
                            AccessibilityBridge.tapNode(id).message
                        }
                    }
                }
                "/type" -> {
                    val id = parts.getOrNull(1)?.toIntOrNull()
                    val txt = parts.getOrNull(2).orEmpty()
                    if (id == null || txt.isBlank()) "Usage: `/type <nodeId> <text>`"
                    else {
                        val risk = ActionSafetyGate.classifyRisk("type_text", txt)
                        if (risk.level != RiskLevel.SAFE && !ActionSafetyGate.requestApproval("type_text", "Type into #$id: '${txt.take(60)}'", risk)) {
                            "Action cancelled by user safety gate."
                        } else {
                            AccessibilityBridge.typeIntoNode(id, txt).message
                        }
                    }
                }
                "/scroll" -> {
                    val dir = when (parts.getOrNull(1)?.lowercase()) {
                        "up" -> ScrollDirection.UP
                        "left" -> ScrollDirection.LEFT
                        "right" -> ScrollDirection.RIGHT
                        else -> ScrollDirection.DOWN
                    }
                    AccessibilityBridge.scroll(dir).message
                }
                "/home" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_HOME, "Home").message
                "/back" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_BACK, "Back").message
                "/recents" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recents").message
                "/notifications" -> AccessibilityBridge.performGlobal(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notifications").message
                else -> "Phase 4 commands: `/inspect`, `/open <app>`, `/tap <id>`, `/type <id> <text>`, `/scroll down|up`, `/home`, `/back`, `/recents`, `/notifications`"
            }

            appendMessage(
                sessionId,
                ChatMessage(
                    id = nextMessageId(),
                    isUser = false,
                    text = replyText,
                    modelUsed = "Action Engine"
                )
            )
        }
    }

    private fun sendVisionGroundedCommand(question: String) {
        val vision = VisionFrameBus.telemetry.value
        val sessionId = _uiState.value.activeSessionId
        if (!vision.isCapturing) {
            appendMessage(sessionId, ChatMessage(id = nextMessageId(), isUser = true, text = "/see $question"), autoTitleFrom = question)
            appendMessage(
                sessionId,
                ChatMessage(
                    id = nextMessageId(),
                    isUser = false,
                    text = "Screen Vision is currently **OFF**. Open **Control Center** and tap **Start 1 FPS Vision** first.",
                    modelUsed = "Screen Vision Guard",
                    isError = true
                )
            )
            return
        }
        if (vision.isSecureScreenDetected) {
            appendMessage(sessionId, ChatMessage(id = nextMessageId(), isUser = true, text = "/see $question"), autoTitleFrom = question)
            appendMessage(
                sessionId,
                ChatMessage(
                    id = nextMessageId(),
                    isUser = false,
                    text = "**FLAG_SECURE Privacy Shield Active:** A protected screen (banking, UPI, or password field) is visible. Umbraix paused frame capture and will not upload this screen.",
                    modelUsed = "FLAG_SECURE Guard",
                    isError = false
                )
            )
            return
        }
        executeStreamingTurn(
            userDisplayText = question,
            viaVoice = false,
            audioWavBytes = null,
            forceAttachVision = true
        )
    }

    private fun sendVoiceAudio(wavBytes: ByteArray, durationSeconds: Int) {
        if (_uiState.value.isSending) {
            _uiState.update {
                it.copy(lastErrorMessage = "Still generating a reply — wait a moment or tap Stop before sending voice.")
            }
            return
        }
        val vision = VisionFrameBus.telemetry.value
        val attachVision = _uiState.value.autoAttachScreenVision &&
            vision.isCapturing &&
            !vision.isSecureScreenDetected
        executeStreamingTurn(
            userDisplayText = "Voice · ${durationSeconds}s",
            viaVoice = true,
            audioWavBytes = wavBytes,
            forceAttachVision = attachVision
        )
    }

    private fun executeStreamingTurn(
        userDisplayText: String,
        viaVoice: Boolean,
        audioWavBytes: ByteArray?,
        forceAttachVision: Boolean = false,
        appendUserMessage: Boolean = true
    ) {
        val key = _uiState.value.apiKey
        val modelId = _uiState.value.selectedModelId
        val sessionId = _uiState.value.activeSessionId

        if (appendUserMessage) {
            val userMsg = ChatMessage(
                id = nextMessageId(),
                isUser = true,
                text = userDisplayText,
                viaVoice = viaVoice
            )
            appendMessage(sessionId, userMsg, autoTitleFrom = if (viaVoice) "Voice chat" else userDisplayText)
        }

        if (key.isBlank()) {
            val errMsg = "Add your Gemini Studio API key in Models & Key first, then try again."
            appendMessage(
                sessionId,
                ChatMessage(
                    id = nextMessageId(),
                    isUser = false,
                    text = "Add your Gemini Studio API key in **Models & Key** first, then try again.",
                    modelUsed = "Local Guard",
                    isError = true
                )
            )
            _uiState.update { it.copy(lastErrorMessage = errMsg) }
            return
        }

        if (!_uiState.value.autonomousState.isRunning) {
            AgentKillSwitch.reset()
        }

        val conversationHistory = _uiState.value.sessions
            .firstOrNull { it.id == sessionId }
            ?.messages
            .orEmpty()
        val assistantMsgId = nextMessageId()
        appendMessage(
            sessionId,
            ChatMessage(
                id = assistantMsgId,
                isUser = false,
                text = "",
                modelUsed = modelId
            )
        )

        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, lastErrorMessage = null) }
            try {
                val (safeFrame, liveUiTree, memContext) = withContext(Dispatchers.IO) {
                    val isSecureNow = VisionFrameBus.telemetry.value.isSecureScreenDetected
                    val frame = if (forceAttachVision && !isSecureNow) {
                        VisionFrameBus.getLatestSafeFrame()
                    } else {
                        null
                    }
                    val uiTree = if (
                        AccessibilityBridge.isConnected.value &&
                        !isSecureNow &&
                        (frame != null || forceAttachVision)
                    ) {
                        AccessibilityBridge.captureScreenTree().getOrNull()
                    } else {
                        null
                    }
                    val mem = memoryDb.buildContextBlock()
                    Triple(frame, uiTree, mem)
                }

                repository.streamConversation(
                    apiKey = key,
                    modelId = modelId,
                    history = conversationHistory,
                    audioWavBytes = audioWavBytes,
                    screenJpegBytes = safeFrame,
                    uiTreeContext = liveUiTree,
                    memoryContext = memContext,
                    enablePhoneTools = AccessibilityBridge.isConnected.value,
                    onExecuteTool = { toolName, args -> executeAgentTool(toolName, args) }
                ).catch { err ->
                    if (err is CancellationException) throw err
                    val detail = err.message ?: "Unknown error"
                    updateMessage(
                        sessionId = sessionId,
                        messageId = assistantMsgId,
                        text = "Request failed on `$modelId`: $detail",
                        latencyMs = null,
                        isError = true,
                        immediatePersist = true
                    )
                    _uiState.update { it.copy(isSending = false) }
                }.collect { event ->
                    updateMessage(
                        sessionId = sessionId,
                        messageId = assistantMsgId,
                        text = event.fullText,
                        latencyMs = event.latencyMs,
                        isError = false,
                        immediatePersist = event.done
                    )
                    if (event.done) {
                        _uiState.update { it.copy(isSending = false, lastLatencyMs = event.latencyMs) }
                        if (_uiState.value.speakRepliesEnabled) {
                            ttsEngine.speak(event.fullText)
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isSending = false) }
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    private fun nextMessageId(): Long = messageIdSeq.incrementAndGet()

    private fun nextSessionId(): Long = sessionIdSeq.incrementAndGet()

    private fun appendMessage(sessionId: Long, msg: ChatMessage, autoTitleFrom: String? = null) {
        val now = System.currentTimeMillis()
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            val updated = current.sessions.map { session ->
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
            snapshot = updated
            current.copy(sessions = updated)
        }
        schedulePersist(snapshot, immediate = true)
    }

    private fun updateMessage(
        sessionId: Long,
        messageId: Long,
        text: String,
        latencyMs: Long?,
        isError: Boolean,
        immediatePersist: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        var snapshot: List<ChatSession> = emptyList()
        _uiState.update { current ->
            val updated = current.sessions.map { session ->
                if (session.id == sessionId) {
                    session.copy(
                        messages = session.messages.map { m ->
                            if (m.id == messageId) {
                                m.copy(text = text, latencyMs = latencyMs, isError = isError)
                            } else {
                                m
                            }
                        },
                        updatedAt = now
                    )
                } else {
                    session
                }
            }
            snapshot = updated
            current.copy(sessions = updated)
        }
        schedulePersist(snapshot, immediate = immediatePersist)
    }

    private fun schedulePersist(snapshot: List<ChatSession>, immediate: Boolean = false) {
        pendingPersistSnapshot.set(snapshot)
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(350L)
            }
            flushPendingPersist()
        }
    }

    private suspend fun flushPendingPersist() {
        persistMutex.withLock {
            val snap = pendingPersistSnapshot.getAndSet(null) ?: return
            chatStore.saveSessions(snap)
        }
    }

    private suspend fun executeAgentTool(name: String, args: JsonObject): ActionResult {
        return PhoneTools.execute(getApplication(), name, args)
    }

    companion object {
        private const val PREFS_NAME = "umbraix_prefs"
        private const val PREF_HYPEROS_AUTOSTART_OK = "hyperos_autostart_ok"
    }
}
