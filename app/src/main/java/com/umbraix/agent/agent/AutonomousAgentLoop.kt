package com.umbraix.agent.agent

import android.content.Context
import android.util.Base64
import com.umbraix.agent.accessibility.AccessibilityBridge
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.overlay.AgentProgressState
import com.umbraix.agent.overlay.OverlayStateBus
import com.umbraix.agent.vision.VisionFrameBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AgentStepLog(
    val stepNumber: Int,
    val action: String,
    val detail: String,
    val succeeded: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AutonomousUiState(
    val isRunning: Boolean = false,
    val goal: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = LoopGuard.DEFAULT_MAX_STEPS,
    val statusText: String = "Idle • Enter a goal or use /auto <goal> in chat.",
    val steps: List<AgentStepLog> = emptyList(),
    val finalSummary: String? = null
)

/**
 * Pure JVM-testable guardrails for the Autonomous Multi-Step Loop.
 * Tracks repeated no-op actions, A->B->A->B 2-cycles, and unchanged screen hashes
 * (with clock/numeric noise normalized) to trigger self-correction hints.
 */
class LoopGuard(
    val maxSteps: Int = DEFAULT_MAX_STEPS,
    private val maxRepeatedActions: Int = 2
) {
    private var lastActionKey: String? = null
    private var repeatedActionCount: Int = 0
    private var lastScreenHash: Int = 0
    private var unchangedScreenStreak: Int = 0
    private val recentActions = ArrayDeque<String>()

    fun screenHash(packageName: String, treeSummary: String): Int {
        val cleaned = treeSummary
            .replace(CLOCK_REGEX, "<T>")
            .replace(PERCENT_REGEX, "<%>")
            .replace(NUMBER_NOISE_REGEX, "<N>")
        return "$packageName|$cleaned".hashCode()
    }

    /**
     * Records an action and its resulting screen hash.
     * Returns a non-null self-correction hint if the loop appears stuck.
     */
    fun recordOutcome(
        actionSignature: String,
        actionSucceeded: Boolean,
        newScreenHash: Int
    ): String? {
        if (actionSignature == lastActionKey) {
            repeatedActionCount++
        } else {
            lastActionKey = actionSignature
            repeatedActionCount = 1
        }

        recentActions.addLast(actionSignature)
        if (recentActions.size > 6) recentActions.removeFirst()

        if (newScreenHash != 0 && newScreenHash == lastScreenHash) {
            unchangedScreenStreak++
        } else {
            unchangedScreenStreak = 0
            lastScreenHash = newScreenHash
        }

        val twoCyclePair: Pair<String, String>? = if (recentActions.size >= 4) {
            val n = recentActions.size
            val a1 = recentActions[n - 4]
            val b1 = recentActions[n - 3]
            val a2 = recentActions[n - 2]
            val b2 = recentActions[n - 1]
            if (a1 == a2 && b1 == b2 && a1 != b1) a1 to b1 else null
        } else {
            null
        }

        return when {
            !actionSucceeded ->
                "SELF-CORRECTION: Last action '$actionSignature' failed. Re-inspect the UI tree and try a different node, scroll, or go back."
            repeatedActionCount >= maxRepeatedActions ->
                "SELF-CORRECTION: You repeated '$actionSignature' $repeatedActionCount times. Try a different approach instead of repeating it."
            unchangedScreenStreak >= maxRepeatedActions.coerceAtLeast(2) ->
                "SELF-CORRECTION: The screen did not change after $unchangedScreenStreak consecutive actions. Try scrolling, pressing back, using a direct intent tool (like youtube_search or open_dialer), or calling finish_task if done."
            twoCyclePair != null ->
                "SELF-CORRECTION: Detected alternating loop ('${twoCyclePair.first}' -> '${twoCyclePair.second}' repeated). Break out by trying a different approach, pressing back, or calling ask_user."
            else -> null
        }
    }

    fun reset() {
        lastActionKey = null
        repeatedActionCount = 0
        lastScreenHash = 0
        unchangedScreenStreak = 0
        recentActions.clear()
    }

    companion object {
        const val DEFAULT_MAX_STEPS = 10
        private val CLOCK_REGEX = Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b")
        private val PERCENT_REGEX = Regex("\\b\\d{1,3}%\\b")
        private val NUMBER_NOISE_REGEX = Regex("\\b\\d{2,}\\b")
    }
}

/**
 * Non-blocking Autonomous Multi-Step Planning & Self-Correction Loop.
 *
 * Combines:
 * - Accessibility Action Engine (multi-window UI tree + tap/long_press/type/scroll/openApp/global/intents)
 * - Screen Vision (safe 1 FPS JPEG frames, paused automatically on FLAG_SECURE)
 * - Gemini 3/4 Function Calling with mandatory `thoughtSignature` echoing
 * - Live Floating Overlay progress updates + instant AgentKillSwitch abort
 */
class AutonomousAgentLoop(
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private val _state = MutableStateFlow(AutonomousUiState())
    val state: StateFlow<AutonomousUiState> = _state.asStateFlow()

    private val loopGuard = LoopGuard(maxSteps = LoopGuard.DEFAULT_MAX_STEPS)
    private val runningGuard = AtomicBoolean(false)

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull

    suspend fun runGoal(
        apiKey: String,
        modelId: String,
        goal: String,
        maxSteps: Int = LoopGuard.DEFAULT_MAX_STEPS,
        context: Context? = null
    ): String = withContext(Dispatchers.IO) {
        val safeMaxSteps = maxSteps.coerceAtLeast(1)
        val cleanGoal = goal.trim()
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            val msg = "Add your Gemini Studio API key in Models & API Key first."
            finishWith(cleanGoal, 0, safeMaxSteps, msg, emptyList())
            return@withContext msg
        }
        if (cleanGoal.isEmpty()) {
            val msg = "Enter a goal to run autonomously."
            finishWith(cleanGoal, 0, safeMaxSteps, msg, emptyList())
            return@withContext msg
        }
        if (!AccessibilityBridge.isConnected.value) {
            val msg = "Enable Umbraix Accessibility Action Engine in Control Center first."
            finishWith(cleanGoal, 0, safeMaxSteps, msg, emptyList())
            return@withContext msg
        }
        if (!runningGuard.compareAndSet(false, true)) {
            return@withContext "An autonomous task is already running. Stop it first before starting another."
        }

        AgentKillSwitch.reset()
        loopGuard.reset()

        val logs = mutableListOf<AgentStepLog>()
        val contentsList = mutableListOf<JsonObject>()
        var correctionHint: String? = null
        var step = 0
        var finalSummary: String? = null
        var cachedTree: String? = null
        var cachedPkg: String? = null

        updateProgress(
            goal = cleanGoal,
            step = 0,
            maxSteps = safeMaxSteps,
            status = "Planning…",
            logs = logs,
            running = true
        )

        val encodedModel = URLEncoder.encode(modelId.removePrefix("models/"), "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent"

        try {
            while (step < safeMaxSteps) {
                if (AgentKillSwitch.isAborted()) {
                    finalSummary = "Aborted by user via Stop kill-switch."
                    break
                }

                step++
                updateProgress(cleanGoal, step, safeMaxSteps, "Inspecting screen…", logs, running = true)

                val visionTelemetry = VisionFrameBus.telemetry.value
                if (visionTelemetry.isCapturing && visionTelemetry.isSecureScreenDetected) {
                    finalSummary = "Paused for safety: FLAG_SECURE protected screen detected (banking/UPI/password)."
                    logs += AgentStepLog(step, "flag_secure_guard", finalSummary, true)
                    break
                }

                val treeText = cachedTree ?: AccessibilityBridge.captureScreenTree()
                    .getOrElse { "(UI tree unavailable: ${it.message})" }
                val pkg = cachedPkg ?: AccessibilityBridge.lastActivePackage.value
                val prevHash = loopGuard.screenHash(pkg, treeText)
                val safeFrame = VisionFrameBus.getLatestSafeFrame()
                cachedTree = null
                cachedPkg = null

                val obsText = buildString {
                    if (step == 1) {
                        append("GOAL: $cleanGoal\n")
                        append("Execute this goal autonomously step-by-step using your Android tools. ")
                        append("When the goal is achieved, call finish_task(summary). ")
                        append("If you need the user to enter a password/OTP/payment or take over, call ask_user(reason).\n\n")
                    } else {
                        append("STEP $step/$safeMaxSteps OBSERVATION\n")
                    }
                    if (!correctionHint.isNullOrBlank()) {
                        append("$correctionHint\n\n")
                    }
                    append("Active package: $pkg\n")
                    append("Live Accessibility UI Tree (sensitive fields redacted):\n")
                    append(treeText.take(PhoneTools.INSPECT_TREE_MAX_CHARS))
                }

                val obsParts = buildJsonArray {
                    add(buildJsonObject { put("text", obsText) })
                    if (safeFrame != null) {
                        val b64 = Base64.encodeToString(safeFrame, Base64.NO_WRAP)
                        add(buildJsonObject {
                            put("inlineData", buildJsonObject {
                                put("mimeType", "image/jpeg")
                                put("data", b64)
                            })
                        })
                    }
                }
                contentsList += buildJsonObject {
                    put("role", "user")
                    put("parts", obsParts)
                }

                // Keep only the latest observation's image bytes to avoid O(T^2) token growth
                stripOlderImages(contentsList)

                updateProgress(cleanGoal, step, safeMaxSteps, "Thinking…", logs, running = true)

                val requestJson = buildJsonObject {
                    put("contents", JsonArray(contentsList))
                    put("systemInstruction", buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject {
                                put(
                                    "text",
                                    "You are Umbraix Agent running an autonomous Android action loop. " +
                                        "Take crisp, purposeful actions until the user's goal is complete. " +
                                        "Prefer direct intent tools when applicable (youtube_search for searching YouTube, open_dialer for Phone dialer, open_url for links). " +
                                        "Never guess unseen UI nodes; always read the provided UI tree (and screenshot if attached). " +
                                        "For search fields, pass submit=true to type_text or call press_enter right after typing. " +
                                        "Never refuse normal app actions like open_app or scroll_screen. " +
                                        "Call finish_task once done, or ask_user if sensitive/human input is needed."
                                )
                            })
                        })
                    })
                    if (safeFrame != null) {
                        put("generationConfig", buildJsonObject {
                            put("mediaResolution", "MEDIA_RESOLUTION_MEDIUM")
                        })
                    }
                    put("tools", buildJsonArray {
                        add(buildJsonObject {
                            put("functionDeclarations", buildAutonomousToolDeclarations())
                        })
                    })
                    put("toolConfig", buildJsonObject {
                        put("functionCallingConfig", buildJsonObject {
                            put("mode", "AUTO")
                        })
                    })
                }

                val responseObj = postJson(endpoint, cleanKey, requestJson.toString())
                val firstCandidate = responseObj["candidates"].asArr()?.firstOrNull().asObj()
                val parts = firstCandidate?.get("content").asObj()?.get("parts").asArr()
                if (parts == null || parts.isEmpty()) {
                    val blockReason = responseObj["promptFeedback"].asObj()
                        ?.get("blockReason").asStr()
                    val finishReason = firstCandidate?.get("finishReason").asStr()
                    finalSummary = when {
                        !blockReason.isNullOrBlank() -> "Stopped: request blocked ($blockReason)."
                        !finishReason.isNullOrBlank() -> "Stopped: model finished with $finishReason."
                        else -> "Stopped: model returned no candidate content."
                    }
                    break
                }

                // Preserve raw model turn verbatim (keeps Gemini 3/4 thoughtSignature!)
                val rawModelParts = parts.mapNotNull { it.asObj() }
                contentsList += buildJsonObject {
                    put("role", "model")
                    put("parts", JsonArray(rawModelParts))
                }

                val fcParts = rawModelParts.filter { it.containsKey("functionCall") }
                if (fcParts.isEmpty()) {
                    val replyText = rawModelParts
                        .mapNotNull { it["text"].asStr() }
                        .joinToString("\n")
                        .trim()
                    val doneMsg = replyText.ifBlank { "Finished without further actions." }
                    finalSummary = doneMsg
                    logs += AgentStepLog(step, "done", doneMsg.take(140), true)
                    break
                }

                val responseParts = mutableListOf<JsonObject>()
                var shouldBreak = false
                var lastSig = ""
                var allSucceeded = true
                var executedAnyUiAction = false
                var anyLaunchAction = false

                for (fcPart in fcParts) {
                    if (AgentKillSwitch.isAborted()) {
                        finalSummary = "Aborted by user via Stop kill-switch."
                        shouldBreak = true
                        break
                    }

                    val fc = fcPart["functionCall"].asObj()
                    if (fc == null) {
                        finalSummary = "Stopped: malformed functionCall payload."
                        shouldBreak = true
                        break
                    }
                    val callId = fc["id"].asStr()
                    val name = fc["name"].asStr().orEmpty()
                    val args = fc["args"].asObj() ?: JsonObject(emptyMap())

                    if (name == "finish_task") {
                        val summary = args["summary"].asStr()
                            ?: "Task completed."
                        logs += AgentStepLog(step, "finish_task", summary, true)
                        finalSummary = summary
                        shouldBreak = true
                        break
                    }
                    if (name == "ask_user") {
                        val reason = args["reason"].asStr()
                            ?: "Your input is needed to continue."
                        logs += AgentStepLog(step, "ask_user", reason, true)
                        finalSummary = "Paused — needs you: $reason"
                        shouldBreak = true
                        break
                    }

                    updateProgress(cleanGoal, step, safeMaxSteps, formatActionStatus(name, args), logs, running = true)

                    val actionRes = PhoneTools.execute(context, name, args)
                    val ok = actionRes.success
                    val resultMsg = actionRes.message
                    logs += AgentStepLog(step, name, resultMsg.take(140), ok)
                    lastSig = "$name(${args.toString().take(80)})"
                    if (!ok) allSucceeded = false
                    if (name != "inspect_screen" && name != "wait_ms") {
                        executedAnyUiAction = true
                    }
                    if (name == "open_app" || name == "youtube_search" || name == "open_url" || name == "open_dialer") {
                        anyLaunchAction = true
                    }

                    responseParts += buildJsonObject {
                        put("functionResponse", buildJsonObject {
                            if (callId != null) put("id", callId)
                            put("name", name)
                            put("response", buildJsonObject {
                                put("result", buildJsonObject {
                                    put("ok", ok)
                                    put("status", if (ok) "ok" else "error")
                                    put("message", resultMsg)
                                })
                            })
                        })
                    }
                }

                if (shouldBreak) break

                if (responseParts.isNotEmpty()) {
                    contentsList += buildJsonObject {
                        put("role", "user")
                        put("parts", JsonArray(responseParts))
                    }
                }

                // Poll for screen change instead of fixed sleep, and reuse captured tree next step
                if (executedAnyUiAction) {
                    val (afterPkg, afterTree, afterHash) = waitForScreenChange(
                        previousHash = prevHash,
                        maxWaitMs = if (anyLaunchAction) 2500L else 1200L
                    )
                    cachedPkg = afterPkg
                    cachedTree = afterTree
                    correctionHint = loopGuard.recordOutcome(lastSig, allSucceeded, afterHash)
                } else {
                    correctionHint = null
                }
            }

            if (finalSummary == null) {
                finalSummary = "Reached max steps ($safeMaxSteps/$safeMaxSteps). Check screen state and continue if needed."
            }
        } catch (ce: CancellationException) {
            finalSummary = "Stopped by user."
            throw ce
        } catch (e: Exception) {
            val errMsg = "Autonomous loop error: ${e.message ?: "Unknown error"}"
            finalSummary = errMsg
            logs += AgentStepLog(step.coerceAtLeast(1), "error", errMsg, false)
        } finally {
            runningGuard.set(false)
            val summary = finalSummary ?: "Done"
            finishWith(cleanGoal, step, safeMaxSteps, summary, logs)
        }

        finalSummary ?: "Done"
    }

    private suspend fun waitForScreenChange(
        previousHash: Int,
        maxWaitMs: Long
    ): Triple<String, String, Int> {
        val stepDelay = 250L
        var waited = 0L
        var latestPkg = AccessibilityBridge.lastActivePackage.value
        var latestTree = ""
        var latestHash = previousHash

        // Give the animation/activity launch a short head start
        delay(250L)
        waited += 250L

        while (waited <= maxWaitMs) {
            if (AgentKillSwitch.isAborted()) break
            latestTree = AccessibilityBridge.captureScreenTree().getOrDefault("")
            latestPkg = AccessibilityBridge.lastActivePackage.value
            latestHash = loopGuard.screenHash(latestPkg, latestTree)
            if (latestHash != previousHash && latestTree.isNotBlank()) {
                // Allow a brief settle tick so newly opened UI finishes laying out
                delay(180L)
                latestTree = AccessibilityBridge.captureScreenTree().getOrDefault(latestTree)
                latestPkg = AccessibilityBridge.lastActivePackage.value
                latestHash = loopGuard.screenHash(latestPkg, latestTree)
                break
            }
            delay(stepDelay)
            waited += stepDelay
        }
        return Triple(latestPkg, latestTree, latestHash)
    }

    private fun stripOlderImages(contents: MutableList<JsonObject>) {
        // Keep inlineData only on the very last content block to prevent O(T^2) token growth
        if (contents.size <= 1) return
        for (i in 0 until contents.lastIndex) {
            val obj = contents[i]
            val parts = obj["parts"].asArr() ?: continue
            val hasInline = parts.any { it.asObj()?.containsKey("inlineData") == true }
            if (hasInline) {
                val filtered = JsonArray(parts.filterNot { it.asObj()?.containsKey("inlineData") == true })
                contents[i] = buildJsonObject {
                    obj["role"]?.let { put("role", it) }
                    put("parts", filtered)
                }
            }
        }
    }

    private fun formatActionStatus(name: String, args: JsonObject): String = when (name) {
        "open_app" -> "Opening ${args["app_name"].asStr().orEmpty()}…"
        "youtube_search" -> "Searching YouTube for ${args["query"].asStr().orEmpty()}…"
        "open_dialer" -> "Opening Phone dialer…"
        "open_url" -> "Opening link…"
        "tap_node" -> "Tapping node #${args["node_id"].asStr().orEmpty()}…"
        "long_press_node" -> "Long-pressing node #${args["node_id"].asStr().orEmpty()}…"
        "tap_coordinates" -> "Tapping screen coordinates…"
        "type_text" -> "Typing text…"
        "press_enter" -> "Pressing Enter…"
        "scroll_screen" -> "Scrolling ${args["direction"].asStr() ?: "down"}…"
        "press_global" -> "Pressing ${args["action"].asStr() ?: "back"}…"
        "inspect_screen" -> "Inspecting UI tree…"
        "wait_ms" -> "Waiting…"
        else -> "Running $name…"
    }

    private fun updateProgress(
        goal: String,
        step: Int,
        maxSteps: Int,
        status: String,
        logs: List<AgentStepLog>,
        running: Boolean
    ) {
        _state.update {
            it.copy(
                isRunning = running,
                goal = goal,
                currentStep = step,
                maxSteps = maxSteps,
                statusText = status,
                steps = logs.toList(),
                finalSummary = if (running) null else it.finalSummary
            )
        }
        OverlayStateBus.updateAgentProgress(
            AgentProgressState(
                isRunning = running,
                currentStep = step,
                maxSteps = maxSteps,
                statusText = status
            )
        )
    }

    private fun finishWith(
        goal: String,
        step: Int,
        maxSteps: Int,
        summary: String,
        logs: List<AgentStepLog>
    ) {
        _state.value = AutonomousUiState(
            isRunning = false,
            goal = goal,
            currentStep = step,
            maxSteps = maxSteps,
            statusText = summary,
            steps = logs.toList(),
            finalSummary = summary
        )
        OverlayStateBus.updateAgentProgress(AgentProgressState(isRunning = false))
    }

    private fun buildAutonomousToolDeclarations(): JsonArray = buildJsonArray {
        PhoneTools.buildDeclarations().forEach { add(it) }
        add(buildJsonObject {
            put("name", "finish_task")
            put("description", "Call once the user's autonomous goal is completed.")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("summary", buildJsonObject {
                        put("type", "STRING")
                        put("description", "Short summary of what was accomplished.")
                    })
                })
                put("required", buildJsonArray { add(JsonPrimitive("summary")) })
            })
        })
        add(buildJsonObject {
            put("name", "ask_user")
            put("description", "Pause the autonomous loop and ask the user to take over (e.g., password, OTP, UPI PIN, payment, confirmation).")
            put("parameters", buildJsonObject {
                put("type", "OBJECT")
                put("properties", buildJsonObject {
                    put("reason", buildJsonObject {
                        put("type", "STRING")
                        put("description", "Clear reason why human input is needed.")
                    })
                })
                put("required", buildJsonArray { add(JsonPrimitive("reason")) })
            })
        })
    }

    private suspend fun postJson(endpoint: String, apiKey: String, body: String): JsonObject =
        suspendCancellableCoroutine { cont ->
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            val cancelled = AtomicBoolean(false)
            cont.invokeOnCancellation {
                cancelled.set(true)
                Thread({ runCatching { conn.disconnect() } }, "umbraix-http-cancel").apply {
                    isDaemon = true
                    start()
                }
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val errMsg = runCatching {
                        json.parseToJsonElement(text).asObj()
                            ?.get("error").asObj()
                            ?.get("message").asStr()
                    }.getOrNull()
                    throw IllegalStateException(errMsg ?: "HTTP $code: ${text.take(200)}")
                }
                val parsed = json.parseToJsonElement(text).asObj()
                    ?: throw IllegalStateException("Malformed JSON response object.")
                if (cont.isActive) cont.resume(parsed)
            } catch (t: Throwable) {
                if (!cancelled.get() && cont.isActive) {
                    cont.resumeWithException(t)
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        }
}
