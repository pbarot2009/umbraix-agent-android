package com.umbraix.agent.data

import android.util.Base64
import com.umbraix.agent.accessibility.ActionResult
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.agent.PhoneTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class StreamEvent(
    val deltaText: String,
    val fullText: String,
    val latencyMs: Long,
    val done: Boolean = false
)

class GeminiRepository(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
) {

    suspend fun fetchAllModels(apiKey: String): Result<List<GeminiModelInfo>> = withContext(Dispatchers.IO) {
        val result = runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Enter your Gemini API key first." }

            val collected = mutableListOf<GeminiModelInfo>()
            val seenTokens = mutableSetOf<String>()
            var pageToken: String? = null
            var pages = 0

            do {
                if (!currentCoroutineContext().isActive) {
                    throw CancellationException("Model fetch cancelled")
                }
                val tokenParam = pageToken?.let {
                    "&pageToken=${encodePathOrParam(it)}"
                }.orEmpty()
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100$tokenParam"

                val body = httpGet(endpoint, cleanKey)
                val parsed = json.decodeFromString<GeminiModelsResponse>(body)
                collected += parsed.models.map { ModelClassifier.classify(it) }
                val nextToken = parsed.nextPageToken?.takeIf { it.isNotBlank() }
                pageToken = if (nextToken != null && seenTokens.add(nextToken)) nextToken else null
                pages++
            } while (pageToken != null && pages < MAX_MODEL_PAGES && collected.size < MAX_MODELS_COLLECTED)

            collected
        }
        result.exceptionOrNull()?.let { err ->
            if (err is CancellationException) throw err
        }
        result
    }

    /**
     * Real-time Server-Sent Events streaming from Gemini Studio (`/v1beta/models/{id}:streamGenerateContent?alt=sse`).
     * Supports:
     * - Text & native in-app `audio/wav` voice commands
     * - Hybrid `image/jpeg` + Accessibility UI tree grounding (`MEDIA_RESOLUTION_MEDIUM`)
     * - Native Gemini 3/4 Function Calling via shared PhoneTools with full `thoughtSignature` preservation
     * - Off-thread socket abort on coroutine cancellation
     */
    fun streamConversation(
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>,
        audioWavBytes: ByteArray? = null,
        screenJpegBytes: ByteArray? = null,
        uiTreeContext: String? = null,
        memoryContext: String? = null,
        enablePhoneTools: Boolean = false,
        onExecuteTool: (suspend (name: String, args: JsonObject) -> ActionResult)? = null
    ): Flow<StreamEvent> = callbackFlow {
        val currentConn = AtomicReference<HttpURLConnection?>(null)

        val worker = launch(Dispatchers.IO) {
            try {
                val cleanKey = apiKey.trim()
                require(cleanKey.isNotEmpty()) { "Add your Gemini Studio API key in Models & API Key first." }

                val startNs = System.nanoTime()
                val encodedModel = encodePathOrParam(modelId.removePrefix("models/"))
                val endpoint =
                    "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:streamGenerateContent?alt=sse"

                val recent = history
                    .filter { !it.isError && it.text.isNotBlank() }
                    .takeLast(14)
                val contentsList = mutableListOf<JsonObject>()
                val hasExtraContext = audioWavBytes != null || screenJpegBytes != null || !uiTreeContext.isNullOrBlank()

                recent.forEachIndexed { idx, msg ->
                    val isLatestUserTurn = idx == recent.lastIndex && msg.isUser
                    if (isLatestUserTurn && hasExtraContext) {
                        val parts = buildJsonArray {
                            val promptBuilder = StringBuilder()
                            if (audioWavBytes != null) {
                                promptBuilder.append("Listen to the user's spoken audio command and respond directly and helpfully.")
                            } else {
                                promptBuilder.append(msg.text)
                            }
                            if (!uiTreeContext.isNullOrBlank()) {
                                promptBuilder.append("\n\n[Live Android Accessibility UI Tree — sensitive fields redacted]:\n")
                                promptBuilder.append(uiTreeContext.take(PhoneTools.INSPECT_TREE_MAX_CHARS))
                            }
                            add(buildJsonObject { put("text", promptBuilder.toString()) })

                            if (screenJpegBytes != null) {
                                val imgB64 = Base64.encodeToString(screenJpegBytes, Base64.NO_WRAP)
                                add(buildJsonObject {
                                    put("inlineData", buildJsonObject {
                                        put("mimeType", "image/jpeg")
                                        put("data", imgB64)
                                    })
                                })
                            }
                            if (audioWavBytes != null) {
                                val wavB64 = Base64.encodeToString(audioWavBytes, Base64.NO_WRAP)
                                add(buildJsonObject {
                                    put("inlineData", buildJsonObject {
                                        put("mimeType", "audio/wav")
                                        put("data", wavB64)
                                    })
                                })
                            }
                        }
                        contentsList += buildJsonObject {
                            put("role", "user")
                            put("parts", parts)
                        }
                    } else {
                        contentsList += buildJsonObject {
                            put("role", if (msg.isUser) "user" else "model")
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", msg.text) })
                            })
                        }
                    }
                }

                // Fallback if history had no valid trailing user turn when extra context was provided
                if ((recent.isEmpty() || !recent.last().isUser) && hasExtraContext) {
                    val parts = buildJsonArray {
                        val promptBuilder = StringBuilder()
                        if (audioWavBytes != null) {
                            promptBuilder.append("Listen to the user's spoken audio command and respond directly and helpfully.")
                        } else {
                            promptBuilder.append("Analyze the provided screen context.")
                        }
                        if (!uiTreeContext.isNullOrBlank()) {
                            promptBuilder.append("\n\n[Live Android Accessibility UI Tree — sensitive fields redacted]:\n")
                            promptBuilder.append(uiTreeContext.take(PhoneTools.INSPECT_TREE_MAX_CHARS))
                        }
                        add(buildJsonObject { put("text", promptBuilder.toString()) })
                        if (screenJpegBytes != null) {
                            val imgB64 = Base64.encodeToString(screenJpegBytes, Base64.NO_WRAP)
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", "image/jpeg")
                                    put("data", imgB64)
                                })
                            })
                        }
                        if (audioWavBytes != null) {
                            val wavB64 = Base64.encodeToString(audioWavBytes, Base64.NO_WRAP)
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", "audio/wav")
                                    put("data", wavB64)
                                })
                            })
                        }
                    }
                    contentsList += buildJsonObject {
                        put("role", "user")
                        put("parts", parts)
                    }
                }

                require(contentsList.isNotEmpty()) { "Enter a message before sending." }

                val toolsEnabled = enablePhoneTools && onExecuteTool != null
                val systemText = buildString {
                    append("You are Umbraix Agent, a fast, sharp, personal Jarvis-style Android AI assistant running natively on the user's phone. ")
                    append("Answer clearly with clean Markdown formatting. Match the user's language (English, Hindi, or Hinglish) naturally. ")
                    if (toolsEnabled) {
                        append(
                            "You HAVE authorized local Android device-control tools (open_app, youtube_search, open_dialer, open_url, inspect_screen, tap_node, long_press_node, tap_coordinates, type_text, press_enter, scroll_screen, press_global, wait_ms). " +
                                "Whenever the user asks to open an app or perform a phone action in English, Hindi, or Hinglish " +
                                "(e.g., 'open WhatsApp', 'WhatsApp kholo', 'search MrBeast on YouTube', 'open phone dialer', 'scroll down', 'niche scroll karo', 'go home'), " +
                                "NEVER refuse or claim security restrictions—immediately emit the matching functionCall. " +
                                "Prefer youtube_search for YouTube searches and open_dialer for the Phone dialer."
                        )
                    }
                    if (screenJpegBytes != null) {
                        append(
                            " You are receiving a live 1 FPS screenshot of the user's Android screen along with any available Accessibility UI tree. " +
                                "Ground your answer in what is visibly on screen and never invent unseen UI elements."
                        )
                    }
                    if (!memoryContext.isNullOrBlank()) {
                        append("\n\nPersistent user memory (stored locally on-device):\n")
                        append(memoryContext.take(1200))
                    }
                }

                val fullBuilder = StringBuilder()
                var firstTokenMs: Long? = null
                var step = 0
                val maxToolSteps = 5
                var blockOrFinishNote: String? = null
                var abortedByKillSwitch = false

                while (isActive && step < maxToolSteps) {
                    step++
                    if (step > 1) {
                        stripInlineJpegFromContents(contentsList)
                    }

                    val payload = buildJsonObject {
                        put("contents", JsonArray(contentsList))
                        put("systemInstruction", buildJsonObject {
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", systemText) })
                            })
                        })
                        if (screenJpegBytes != null && step == 1) {
                            put("generationConfig", buildJsonObject {
                                put("mediaResolution", "MEDIA_RESOLUTION_MEDIUM")
                            })
                        }
                        if (toolsEnabled) {
                            put("tools", buildJsonArray {
                                add(buildJsonObject {
                                    put("functionDeclarations", PhoneTools.buildDeclarations())
                                })
                            })
                            put("toolConfig", buildJsonObject {
                                put("functionCallingConfig", buildJsonObject {
                                    put("mode", "AUTO")
                                })
                            })
                        }
                    }

                    val rawModelParts = mutableListOf<JsonObject>()
                    val pendingCalls = mutableListOf<Triple<String?, String, JsonObject>>()

                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 60000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        setRequestProperty("Accept", "text/event-stream")
                        setRequestProperty("x-goog-api-key", cleanKey)
                    }

                    currentConn.set(conn)
                    if (!isActive) {
                        currentConn.compareAndSet(conn, null)
                        disconnectAsync(conn)
                        return@launch
                    }

                    try {
                        conn.outputStream.use { os ->
                            os.write(payload.toString().toByteArray(Charsets.UTF_8))
                        }

                        val code = conn.responseCode
                        if (code !in 200..299) {
                            val errBody = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                            val parsedErr = runCatching {
                                val root = json.parseToJsonElement(errBody) as? JsonObject
                                val errObj = root?.get("error") as? JsonObject
                                (errObj?.get("message") as? JsonPrimitive)?.contentOrNull
                            }.getOrNull()
                            throw IllegalStateException(parsedErr ?: "HTTP $code: ${errBody.take(220)}")
                        }

                        BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                            var line: String?
                            while (isActive) {
                                line = reader.readLine() ?: break
                                val trimmed = line.trim()
                                if (!trimmed.startsWith("data:")) continue
                                val dataJson = trimmed.removePrefix("data:").trim()
                                if (dataJson.isEmpty() || dataJson == "[DONE]") continue

                                val chunkObj = runCatching {
                                    json.parseToJsonElement(dataJson) as? JsonObject
                                }.getOrNull() ?: continue

                                val errMsg = ((chunkObj["error"] as? JsonObject)?.get("message") as? JsonPrimitive)?.contentOrNull
                                if (!errMsg.isNullOrBlank()) {
                                    throw IllegalStateException(errMsg)
                                }

                                ((chunkObj["promptFeedback"] as? JsonObject)?.get("blockReason") as? JsonPrimitive)?.contentOrNull?.let { reason ->
                                    blockOrFinishNote = "Request blocked by safety filter ($reason)."
                                }

                                val candidate = (chunkObj["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject ?: continue
                                (candidate["finishReason"] as? JsonPrimitive)?.contentOrNull?.let { reason ->
                                    if (reason != "STOP" && reason != "MAX_TOKENS" && fullBuilder.isEmpty()) {
                                        blockOrFinishNote = "Stopped early ($reason)."
                                    }
                                }

                                val parts = ((candidate["content"] as? JsonObject)?.get("parts") as? JsonArray) ?: continue

                                parts.forEach { partEl: JsonElement ->
                                    val partObj = partEl as? JsonObject ?: return@forEach
                                    // Preserve ALL model parts verbatim (keeps Gemini 3/4 thoughtSignature!)
                                    rawModelParts += partObj

                                    val fc = partObj["functionCall"] as? JsonObject
                                    if (fc != null) {
                                        val callId = (fc["id"] as? JsonPrimitive)?.contentOrNull
                                        val name = (fc["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                                        val args = (fc["args"] as? JsonObject) ?: JsonObject(emptyMap())
                                        if (name.isNotEmpty()) {
                                            pendingCalls += Triple(callId, name, args)
                                        }
                                    } else {
                                        val delta = (partObj["text"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                                        val isThought = (partObj["thought"] as? JsonPrimitive)?.booleanOrNull == true
                                        if (delta.isNotEmpty() && !isThought) {
                                            if (firstTokenMs == null) {
                                                firstTokenMs = (System.nanoTime() - startNs) / 1_000_000L
                                            }
                                            fullBuilder.append(delta)
                                            send(
                                                StreamEvent(
                                                    deltaText = delta,
                                                    fullText = fullBuilder.toString(),
                                                    latencyMs = firstTokenMs ?: 0L,
                                                    done = false
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        if (currentConn.compareAndSet(conn, null)) {
                            disconnectAsync(conn)
                        }
                    }

                    if (!isActive || pendingCalls.isEmpty() || !toolsEnabled || onExecuteTool == null) {
                        break
                    }

                    // Echo the full model turn parts untouched (preserves thoughtSignature on Gemini 3/4)
                    contentsList += buildJsonObject {
                        put("role", "model")
                        put("parts", JsonArray(rawModelParts))
                    }

                    // Execute each phone tool and send back real ok/status in functionResponse parts
                    val responseParts = buildJsonArray {
                        for ((callId, name, args) in pendingCalls) {
                            if (!isActive) break
                            if (AgentKillSwitch.isAborted()) {
                                val abortNote = "\n> **Aborted (`$name`):** Stopped by kill switch.\n\n"
                                if (firstTokenMs == null) {
                                    firstTokenMs = (System.nanoTime() - startNs) / 1_000_000L
                                }
                                fullBuilder.append(abortNote)
                                send(
                                    StreamEvent(
                                        deltaText = abortNote,
                                        fullText = fullBuilder.toString(),
                                        latencyMs = firstTokenMs ?: 0L,
                                        done = false
                                    )
                                )
                                abortedByKillSwitch = true
                                break
                            }
                            val toolRes = onExecuteTool(name, args)
                            val icon = if (toolRes.success) "Action" else "Action failed"
                            val chatSummary = toolRes.message.lineSequence().firstOrNull()?.trim().orEmpty().take(140)
                            val note = "\n> **$icon (`$name`):** $chatSummary\n\n"
                            if (firstTokenMs == null) {
                                firstTokenMs = (System.nanoTime() - startNs) / 1_000_000L
                            }
                            fullBuilder.append(note)
                            send(
                                StreamEvent(
                                    deltaText = note,
                                    fullText = fullBuilder.toString(),
                                    latencyMs = firstTokenMs ?: 0L,
                                    done = false
                                )
                            )

                            add(buildJsonObject {
                                put("functionResponse", buildJsonObject {
                                    if (callId != null) put("id", callId)
                                    put("name", name)
                                    put("response", buildJsonObject {
                                        put("result", buildJsonObject {
                                            put("ok", toolRes.success)
                                            put("status", if (toolRes.success) "ok" else "error")
                                            put("message", toolRes.message)
                                        })
                                    })
                                })
                            })
                        }
                    }

                    if (abortedByKillSwitch || !isActive) {
                        break
                    }

                    contentsList += buildJsonObject {
                        put("role", "user")
                        put("parts", responseParts)
                    }
                }

                if (isActive) {
                    val totalMs = (System.nanoTime() - startNs) / 1_000_000L
                    send(
                        StreamEvent(
                            deltaText = "",
                            fullText = fullBuilder.toString().ifBlank { blockOrFinishNote ?: "(Empty response)" },
                            latencyMs = firstTokenMs ?: totalMs,
                            done = true
                        )
                    )
                }
                close()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (isActive) {
                    close(t)
                }
            } finally {
                currentConn.getAndSet(null)?.let(::disconnectAsync)
            }
        }

        awaitClose {
            currentConn.getAndSet(null)?.let(::disconnectAsync)
            worker.cancel()
        }
    }

    private fun stripInlineJpegFromContents(contentsList: MutableList<JsonObject>) {
        for (i in contentsList.indices) {
            val turn = contentsList[i]
            val parts = turn["parts"] as? JsonArray ?: continue
            var modified = false
            val keptParts = parts.filter { partEl ->
                val partObj = partEl as? JsonObject ?: return@filter true
                val inline = partObj["inlineData"] as? JsonObject ?: return@filter true
                val mime = (inline["mimeType"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                if (mime.startsWith("image/")) {
                    modified = true
                    false
                } else {
                    true
                }
            }
            if (modified) {
                val nextParts = if (keptParts.isNotEmpty()) {
                    JsonArray(keptParts)
                } else {
                    buildJsonArray { add(buildJsonObject { put("text", "[Screenshot omitted from earlier step]") }) }
                }
                contentsList[i] = buildJsonObject {
                    turn.forEach { (k, v) ->
                        if (k == "parts") put("parts", nextParts) else put(k, v)
                    }
                }
            }
        }
    }

    private suspend fun httpGet(url: String, apiKey: String): String = suspendCancellableCoroutine { cont ->
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        val disconnected = AtomicBoolean(false)
        fun abort() {
            if (disconnected.compareAndSet(false, true)) {
                disconnectAsync(conn)
            }
        }
        cont.invokeOnCancellation { abort() }

        Dispatchers.IO.dispatch(EmptyCoroutineContext) {
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code: ${text.take(220)}")
                }
                if (cont.isActive) cont.resume(text)
            } catch (t: Throwable) {
                if (cont.isActive) cont.resumeWithException(t)
            } finally {
                abort()
            }
        }
    }

    private fun disconnectAsync(conn: HttpURLConnection) {
        Dispatchers.IO.dispatch(EmptyCoroutineContext) {
            runCatching { conn.disconnect() }
        }
    }

    private fun encodePathOrParam(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    companion object {
        private const val MAX_MODEL_PAGES = 5
        private const val MAX_MODELS_COLLECTED = 500
    }
}
