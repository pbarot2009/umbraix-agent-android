package com.umbraix.agent.live

import android.content.Context
import android.util.Base64
import com.umbraix.agent.accessibility.ActionResult
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.agent.PhoneTools
import com.umbraix.agent.vision.VisionFrameBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class LiveConnectionState(val label: String) {
    DISCONNECTED("Off"),
    CONNECTING("Connecting…"),
    CONNECTED("Live"),
    ERROR("Error")
}

data class LiveTurn(
    val id: Long,
    val isUser: Boolean,
    val text: String
)

data class LiveSessionState(
    val connectionState: LiveConnectionState = LiveConnectionState.DISCONNECTED,
    val modelId: String = "gemini-live-1",
    val voiceName: String = "Puck",
    val isMuted: Boolean = false,
    val isStreamingScreen: Boolean = false,
    val inputLevel: Float = 0f,
    val lastUserTranscript: String = "",
    val lastAiTranscript: String = "",
    val transcriptTurns: List<LiveTurn> = emptyList(),
    val statusDetail: String = "Tap Go Live for real-time voice + screen + phone actions."
)

/**
 * Native OkHttp WebSocket client for Google Gemini Live API (`BidiGenerateContent` v1beta).
 * - Echo-guarded half-duplex loudspeaker audio via LiveAudioEngine.
 * - Tuned VAD (`realtimeInputConfig.automaticActivityDetection`) to prevent self-interruptions.
 * - Synchronous phone tool calls via shared PhoneTools with real ok/error reporting and cancellation tracking.
 * - Generation-fenced teardown preventing stale callbacks, deadlocks, or cross-session audio leaks.
 */
class GeminiLiveClient(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val audioEngine = LiveAudioEngine(appContext, scope)
    private val json = Json { ignoreUnknownKeys = true }
    private val okHttp = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(LiveSessionState())
    val state: StateFlow<LiveSessionState> = _state.asStateFlow()

    private val sessionLock = Any()
    private val audioEngineLock = Any()
    private val sessionGeneration = AtomicLong(0L)

    @Volatile
    private var currentAudioGen: Long = -1L

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var audioStartJob: Job? = null

    @Volatile
    private var videoStreamJob: Job? = null

    private val toolJobs = mutableSetOf<Job>()

    @Volatile
    private var setupCompleted = false

    @Volatile
    private var userTurnOpen = false

    @Volatile
    private var aiTurnOpen = false

    fun startSession(
        apiKey: String,
        modelId: String = "gemini-live-1",
        voiceName: String = _state.value.voiceName
    ) {
        val cleanKey = apiKey.trim().replace("\r", "").replace("\n", "")
        if (cleanKey.isEmpty()) {
            _state.update {
                it.copy(
                    connectionState = LiveConnectionState.ERROR,
                    statusDetail = "Add your Gemini Studio API key in Models & Key first."
                )
            }
            return
        }

        stopSessionInternal(triggerKillSwitch = false, detail = "Restarting…")
        audioEngine.setMuted(false)

        val cleanModel = modelId.removePrefix("models/").ifBlank { "gemini-live-1" }
        val wsUrl = "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

        val request = runCatching {
            Request.Builder()
                .url(wsUrl)
                .addHeader("x-goog-api-key", cleanKey)
                .build()
        }.getOrElse { err ->
            _state.update {
                it.copy(
                    connectionState = LiveConnectionState.ERROR,
                    statusDetail = "Invalid API key format: ${redactSecrets(err.message ?: "error")}"
                )
            }
            return
        }

        val myGen: Long
        synchronized(sessionLock) {
            myGen = sessionGeneration.incrementAndGet()
            setupCompleted = false
            userTurnOpen = false
            aiTurnOpen = false
            _state.value = LiveSessionState(
                connectionState = LiveConnectionState.CONNECTING,
                modelId = cleanModel,
                voiceName = voiceName,
                statusDetail = "Connecting to $cleanModel…"
            )

            val socket = okHttp.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (!isActiveSession(ws, myGen)) return
                    val sent = try {
                        ws.send(buildSetupJson(cleanModel, voiceName))
                    } catch (t: Throwable) {
                        teardown(myGen, "Setup failed: ${redactSecrets(t.message ?: "send error")}", isError = true)
                        return
                    }
                    if (!sent) {
                        teardown(myGen, "Setup failed: WebSocket rejected setup frame", isError = true)
                    }
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    if (!isActiveSession(ws, myGen)) return
                    handleServerMessage(ws, myGen, text)
                }

                override fun onMessage(ws: WebSocket, bytes: ByteString) {
                    if (!isActiveSession(ws, myGen)) return
                    handleServerMessage(ws, myGen, bytes.utf8())
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    runCatching { ws.close(1000, null) }
                    if (!isActiveSession(ws, myGen)) return
                    val clean = if (code == 1000) {
                        "Session ended"
                    } else {
                        val safeReason = redactSecrets(reason)
                        if (safeReason.isNotBlank()) "Disconnected ($code: $safeReason)" else "Disconnected ($code)"
                    }
                    teardown(myGen, clean)
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    if (!isActiveSession(ws, myGen)) return
                    val detail = response?.message?.takeIf { it.isNotBlank() } ?: t.message ?: "WebSocket error"
                    teardown(myGen, "Connection failed: ${redactSecrets(detail)}", isError = true)
                }
            })

            if (myGen == sessionGeneration.get()) {
                webSocket = socket
            } else {
                runCatching { socket.cancel() }
            }
        }
    }

    fun setVoice(voiceName: String) {
        _state.update { it.copy(voiceName = voiceName) }
    }

    fun toggleMute() {
        val next = !_state.value.isMuted
        audioEngine.setMuted(next)
        _state.update { it.copy(isMuted = next) }
    }

    fun clearTranscripts() {
        synchronized(sessionLock) {
            userTurnOpen = false
            aiTurnOpen = false
            _state.update {
                it.copy(
                    lastUserTranscript = "",
                    lastAiTranscript = "",
                    transcriptTurns = emptyList()
                )
            }
        }
    }

    fun sendRealtimeText(text: String) {
        if (text.isBlank()) return
        val ws = synchronized(sessionLock) {
            if (!setupCompleted) null else webSocket
        } ?: return
        val msg = buildJsonObject {
            put("realtimeInput", buildJsonObject { put("text", text) })
        }
        runCatching { ws.send(msg.toString()) }
    }

    fun stopSession() {
        stopSessionInternal(triggerKillSwitch = true, detail = "Off")
    }

    private fun stopSessionInternal(triggerKillSwitch: Boolean, detail: String) {
        if (triggerKillSwitch) {
            AgentKillSwitch.triggerAbort()
        }
        val myGen = synchronized(sessionLock) { sessionGeneration.get() }
        teardown(expectedGen = myGen, detail = detail, isError = false)
    }

    fun close() {
        stopSession()
        runCatching { okHttp.dispatcher.executorService.shutdown() }
        runCatching { okHttp.connectionPool.evictAll() }
    }

    private fun isActiveSession(ws: WebSocket, expectedGen: Long): Boolean = synchronized(sessionLock) {
        ws === webSocket && expectedGen == sessionGeneration.get()
    }

    private fun handleServerMessage(ws: WebSocket, myGen: Long, rawJson: String) {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull() ?: return

        // Handle top-level server error frames immediately
        (root["error"] as? JsonObject)?.let { errObj ->
            val msg = (errObj["message"] as? JsonPrimitive)?.contentOrNull
                ?: (errObj["status"] as? JsonPrimitive)?.contentOrNull
                ?: "Live server error"
            teardown(myGen, redactSecrets(msg), isError = true)
            return
        }

        if (root.containsKey("setupComplete")) {
            val markedReady = synchronized(sessionLock) {
                if (ws !== webSocket || myGen != sessionGeneration.get()) return@synchronized false
                setupCompleted = true
                true
            }
            if (!markedReady) return

            val startJob = scope.launch(Dispatchers.IO) {
                if (!isActiveSession(ws, myGen)) return@launch
                val started = synchronized(audioEngineLock) {
                    if (!isActiveSession(ws, myGen)) return@synchronized false
                    currentAudioGen = myGen
                    audioEngine.start(
                        onPcmChunk = { pcm ->
                            if (setupCompleted && isActiveSession(ws, myGen)) {
                                if (ws.queueSize() < 128_000L) {
                                    val b64 = Base64.encodeToString(pcm, Base64.NO_WRAP)
                                    val frame = buildJsonObject {
                                        put("realtimeInput", buildJsonObject {
                                            put("audio", buildJsonObject {
                                                put("mimeType", "audio/pcm;rate=16000")
                                                put("data", b64)
                                            })
                                        })
                                    }
                                    runCatching { ws.send(frame.toString()) }
                                }
                            }
                        },
                        onInputLevel = { lvl ->
                            if (isActiveSession(ws, myGen)) {
                                _state.update { it.copy(inputLevel = lvl) }
                            }
                        },
                        onError = { errMsg ->
                            teardown(myGen, "Audio error: ${redactSecrets(errMsg)}", isError = true)
                        }
                    )
                }

                if (!isActiveSession(ws, myGen)) {
                    synchronized(audioEngineLock) {
                        if (currentAudioGen == myGen) {
                            audioEngine.stop()
                            currentAudioGen = -1L
                        }
                    }
                    return@launch
                }

                if (!started) {
                    teardown(myGen, "Microphone initialization failed (grant RECORD_AUDIO permission)", isError = true)
                    return@launch
                }

                startVideoFramePump(ws, myGen)
                val audioModeLabel = when {
                    audioEngine.isHeadsetActive() -> "Headset Full-Duplex"
                    audioEngine.isAecActive() -> "Speaker AEC + Echo Gate"
                    else -> "Speaker Echo Gate"
                }
                updateStateIfGen(myGen) {
                    it.copy(
                        connectionState = LiveConnectionState.CONNECTED,
                        statusDetail = "Connected • $audioModeLabel"
                    )
                }
            }

            synchronized(sessionLock) {
                if (ws === webSocket && myGen == sessionGeneration.get()) {
                    audioStartJob = startJob
                } else {
                    startJob.cancel()
                }
            }
            return
        }

        // Handle GoAway server warning
        (root["goAway"] as? JsonObject)?.let { goAway ->
            val left = (goAway["timeLeft"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            updateStateIfGen(myGen) { it.copy(statusDetail = "Live session rotating soon ($left)…") }
        }

        // Handle Tool Calls from Gemini Live
        val calls = (root["toolCall"] as? JsonObject)?.get("functionCalls") as? JsonArray
        if (calls != null) {
            val job = scope.launch(Dispatchers.IO) {
                handleLiveToolCalls(ws, myGen, calls)
            }
            synchronized(sessionLock) {
                if (ws === webSocket && myGen == sessionGeneration.get()) {
                    toolJobs += job
                } else {
                    job.cancel()
                }
            }
            job.invokeOnCompletion {
                synchronized(sessionLock) { toolJobs.remove(job) }
            }
        }

        // Handle Audio Output, Transcripts & Barge-In
        (root["serverContent"] as? JsonObject)?.let { sc ->
            if ((sc["interrupted"] as? JsonPrimitive)?.booleanOrNull == true) {
                audioEngine.interruptPlayback()
                synchronized(sessionLock) {
                    if (myGen == sessionGeneration.get()) {
                        aiTurnOpen = false
                        userTurnOpen = false
                    }
                }
            }

            ((sc["inputTranscription"] as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull?.let { txt ->
                val cleaned = txt.trim()
                if (cleaned.isNotEmpty()) {
                    appendTranscriptChunk(myGen = myGen, isUser = true, chunk = cleaned)
                }
            }

            ((sc["outputTranscription"] as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull?.let { txt ->
                val cleaned = txt.trim()
                if (cleaned.isNotEmpty()) {
                    appendTranscriptChunk(myGen = myGen, isUser = false, chunk = cleaned)
                }
            }

            if ((sc["turnComplete"] as? JsonPrimitive)?.booleanOrNull == true) {
                synchronized(sessionLock) {
                    if (myGen == sessionGeneration.get()) {
                        userTurnOpen = false
                        aiTurnOpen = false
                    }
                }
            }

            val parts = (sc["modelTurn"] as? JsonObject)?.get("parts") as? JsonArray
            parts?.forEach { partEl ->
                val partObj = partEl as? JsonObject ?: return@forEach
                val inline = partObj["inlineData"] as? JsonObject
                val mime = (inline?.get("mimeType") as? JsonPrimitive)?.contentOrNull.orEmpty()
                val data = (inline?.get("data") as? JsonPrimitive)?.contentOrNull
                if (mime.startsWith("audio/pcm") && !data.isNullOrEmpty() && isActiveSession(ws, myGen)) {
                    val pcm = runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull()
                    if (pcm != null) {
                        audioEngine.playPcm24k(pcm)
                    }
                }
            }
        }
    }

    private fun appendTranscriptChunk(myGen: Long, isUser: Boolean, chunk: String) {
        synchronized(sessionLock) {
            if (myGen != sessionGeneration.get()) return
            val isOpen = if (isUser) userTurnOpen else aiTurnOpen
            _state.update { current ->
                val list = current.transcriptTurns.toMutableList()
                val last = list.lastOrNull()
                if (last != null && last.isUser == isUser && isOpen) {
                    val sep = if (last.text.isEmpty() || last.text.endsWith(" ") || chunk.startsWith(" ")) "" else " "
                    list[list.lastIndex] = last.copy(text = (last.text + sep + chunk).take(1200))
                } else {
                    list.add(LiveTurn(id = System.nanoTime(), isUser = isUser, text = chunk.take(1200)))
                }
                val trimmed = list.takeLast(20)
                val userText = trimmed.lastOrNull { it.isUser }?.text.orEmpty()
                val aiText = trimmed.lastOrNull { !it.isUser }?.text.orEmpty()
                current.copy(
                    transcriptTurns = trimmed,
                    lastUserTranscript = userText,
                    lastAiTranscript = aiText
                )
            }
            if (isUser) {
                userTurnOpen = true
                aiTurnOpen = false
            } else {
                aiTurnOpen = true
                userTurnOpen = false
            }
        }
    }

    private fun startVideoFramePump(ws: WebSocket, myGen: Long) {
        val job = scope.launch(Dispatchers.IO) {
            var lastSentTs = 0L
            while (isActive && setupCompleted && isActiveSession(ws, myGen)) {
                val telemetry = VisionFrameBus.telemetry.value
                val safeJpeg = VisionFrameBus.getLatestSafeFrame()
                val streamingNow = safeJpeg != null && telemetry.isCapturing && !telemetry.isSecureScreenDetected
                if (_state.value.isStreamingScreen != streamingNow) {
                    updateStateIfGen(myGen) { it.copy(isStreamingScreen = streamingNow) }
                }
                if (streamingNow && safeJpeg != null && telemetry.lastFrameTimestampMs > lastSentTs && ws.queueSize() < 64_000L) {
                    lastSentTs = telemetry.lastFrameTimestampMs
                    val b64 = Base64.encodeToString(safeJpeg, Base64.NO_WRAP)
                    val videoFrame = buildJsonObject {
                        put("realtimeInput", buildJsonObject {
                            put("video", buildJsonObject {
                                put("mimeType", "image/jpeg")
                                put("data", b64)
                            })
                        })
                    }
                    runCatching { ws.send(videoFrame.toString()) }
                }
                delay(1000L)
            }
        }
        synchronized(sessionLock) {
            videoStreamJob?.cancel()
            if (ws === webSocket && myGen == sessionGeneration.get()) {
                videoStreamJob = job
            } else {
                job.cancel()
            }
        }
    }

    private suspend fun handleLiveToolCalls(ws: WebSocket, myGen: Long, calls: JsonArray) {
        val responses = buildJsonArray {
            for (callEl in calls) {
                if (!isActiveSession(ws, myGen)) return
                val obj = callEl as? JsonObject ?: continue
                val callId = (obj["id"] as? JsonPrimitive)?.contentOrNull
                val name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val args = (obj["args"] as? JsonObject) ?: JsonObject(emptyMap())

                val result = if (AgentKillSwitch.isAborted()) {
                    ActionResult(false, "ABORTED_BY_KILL_SWITCH")
                } else {
                    try {
                        PhoneTools.execute(appContext, name, args)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        ActionResult(false, "Tool error: ${redactSecrets(t.message ?: "unknown")}")
                    }
                }
                updateStateIfGen(myGen) { it.copy(statusDetail = "Tool: $name → ${result.message.take(80)}") }

                add(buildJsonObject {
                    if (callId != null) put("id", callId)
                    put("name", name)
                    put("response", buildJsonObject {
                        put("result", buildJsonObject {
                            put("ok", result.success)
                            put("status", if (result.success) "ok" else "error")
                            put("message", result.message)
                        })
                    })
                })
            }
        }

        if (!isActiveSession(ws, myGen)) return
        val payload = buildJsonObject {
            put("toolResponse", buildJsonObject {
                put("functionResponses", responses)
            })
        }
        runCatching { ws.send(payload.toString()) }
    }

    private fun buildSetupJson(modelId: String, voiceName: String): String {
        val languageTag = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
        val setup = buildJsonObject {
            put("setup", buildJsonObject {
                put("model", "models/$modelId")
                put("generationConfig", buildJsonObject {
                    put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
                    put("speechConfig", buildJsonObject {
                        put("voiceConfig", buildJsonObject {
                            put("prebuiltVoiceConfig", buildJsonObject {
                                put("voiceName", voiceName)
                            })
                        })
                        put("languageCode", languageTag)
                    })
                })
                // Reduce accidental self-interruptions on speakerphone
                put("realtimeInputConfig", buildJsonObject {
                    put("automaticActivityDetection", buildJsonObject {
                        put("startOfSpeechSensitivity", "START_SENSITIVITY_LOW")
                        put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                        put("prefixPaddingMs", 120)
                        put("silenceDurationMs", 550)
                    })
                })
                put("outputAudioTranscription", buildJsonObject {})
                put("inputAudioTranscription", buildJsonObject {})
                put("contextWindowCompression", buildJsonObject {
                    put("slidingWindow", buildJsonObject {})
                })
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put(
                                "text",
                                "You are Umbraix Agent, a fast, natural, Jarvis-style personal Android AI assistant running directly on the user's phone. " +
                                    "Match the user's language naturally (English, Hindi, or Hinglish) and keep spoken answers concise. " +
                                    "You have authorized local Android tools: open_app, youtube_search, open_dialer, open_url, inspect_screen, tap_node, long_press_node, tap_coordinates, type_text (with submit=true to search), press_enter, scroll_screen, press_global, and wait_ms. " +
                                    "Wait for the tool result before confirming whether an app opened or an action succeeded. Never claim an app opened if ok=false."
                            )
                        })
                    })
                })
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("functionDeclarations", PhoneTools.buildDeclarations())
                    })
                })
            })
        }
        return setup.toString()
    }

    private fun updateStateIfGen(expectedGen: Long, transform: (LiveSessionState) -> LiveSessionState) {
        synchronized(sessionLock) {
            if (expectedGen == sessionGeneration.get()) {
                _state.update(transform)
            }
        }
    }

    private fun teardown(expectedGen: Long, detail: String, isError: Boolean = false) {
        val wsToClose: WebSocket?
        val jobsToCancel: List<Job>
        synchronized(sessionLock) {
            if (expectedGen != sessionGeneration.get()) return
            sessionGeneration.incrementAndGet()
            setupCompleted = false
            userTurnOpen = false
            aiTurnOpen = false
            wsToClose = webSocket
            webSocket = null
            jobsToCancel = buildList {
                audioStartJob?.let(this::add)
                videoStreamJob?.let(this::add)
                addAll(toolJobs)
            }
            audioStartJob = null
            videoStreamJob = null
            toolJobs.clear()
        }

        jobsToCancel.forEach { it.cancel() }
        runCatching { wsToClose?.close(1000, redactSecrets(detail).take(120)) }

        synchronized(audioEngineLock) {
            if (currentAudioGen == expectedGen || currentAudioGen == -1L) {
                audioEngine.stop()
                currentAudioGen = -1L
            }
        }

        val safeDetail = redactSecrets(detail)
        _state.update {
            it.copy(
                connectionState = if (isError) LiveConnectionState.ERROR else LiveConnectionState.DISCONNECTED,
                isStreamingScreen = false,
                inputLevel = 0f,
                statusDetail = safeDetail
            )
        }
    }

    private fun redactSecrets(text: String): String =
        text.replace(KEY_PARAM_REGEX, "key=[REDACTED]")

    companion object {
        private val KEY_PARAM_REGEX = Regex("key=[^&\\s]+", RegexOption.IGNORE_CASE)
        val AVAILABLE_VOICES = listOf("Puck", "Aoede", "Charon", "Kore", "Fenrir")

        /** Kept for backwards compatibility with callers; delegates to PhoneTools. */
        fun buildPhoneToolDeclarations(@Suppress("UNUSED_PARAMETER") includeNonBlocking: Boolean): JsonArray =
            PhoneTools.buildDeclarations()
    }
}
