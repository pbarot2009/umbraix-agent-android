package com.umbraix.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.umbraix.agent.agent.AutonomousUiState
import com.umbraix.agent.data.ChatMessage
import com.umbraix.agent.data.ChatSession
import com.umbraix.agent.data.GeminiModelInfo
import com.umbraix.agent.data.ModelFilter
import com.umbraix.agent.data.PricingTier
import com.umbraix.agent.data.SpeedClass
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.live.LiveConnectionState
import com.umbraix.agent.live.LiveSessionState
import com.umbraix.agent.live.LiveTurn
import com.umbraix.agent.memory.MemoryEntry
import com.umbraix.agent.overlay.OverlayReadiness
import com.umbraix.agent.ui.UmbraixUiState
import com.umbraix.agent.ui.components.JarvisCoreOrb
import com.umbraix.agent.ui.components.JarvisOrbState
import com.umbraix.agent.ui.components.StatusBadge
import com.umbraix.agent.ui.components.StatusTone
import com.umbraix.agent.ui.screens.CommandScreen
import com.umbraix.agent.ui.screens.ModelsScreen
import com.umbraix.agent.ui.screens.PhasesScreen
import com.umbraix.agent.ui.theme.UmbraixTheme
import com.umbraix.agent.vision.VisionTelemetry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class UmbraixScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val screenshotDir = "screenshots"

    private val sampleModels = listOf(
        GeminiModelInfo(
            id = "gemini-3.6-flash",
            displayName = "Gemini 3.6 Flash",
            description = "Fast multimodal model tuned for low-latency agent loops.",
            inputTokenLimit = 1_048_576,
            outputTokenLimit = 65_536,
            supportsGenerateContent = true,
            supportsLiveBidi = false,
            pricingTier = PricingTier.FREE_AND_PAID,
            speedClass = SpeedClass.ULTRA_FAST
        ),
        GeminiModelInfo(
            id = "gemini-live-1",
            displayName = "Gemini Live 1",
            description = "Real-time bidirectional voice and screen vision.",
            inputTokenLimit = 128_000,
            outputTokenLimit = 8_192,
            supportsGenerateContent = true,
            supportsLiveBidi = true,
            pricingTier = PricingTier.FREE_AND_PAID,
            speedClass = SpeedClass.LIVE_REALTIME
        ),
        GeminiModelInfo(
            id = "gemini-4-carbon",
            displayName = "Gemini 4 Carbon",
            description = "Frontier reasoning model for complex multi-step tasks.",
            inputTokenLimit = 2_000_000,
            outputTokenLimit = 65_536,
            supportsGenerateContent = true,
            supportsLiveBidi = false,
            pricingTier = PricingTier.PAID_ONLY,
            speedClass = SpeedClass.REASONING
        )
    )

    private val sampleChatMessages = listOf(
        ChatMessage(
            id = 1L,
            isUser = true,
            text = "Compare Battery Saver vs Performance mode on Redmi 13 5G."
        ),
        ChatMessage(
            id = 2L,
            isUser = false,
            text = """
                ## Power Mode Comparison
                Here is a quick summary for **HyperOS 3** on Redmi 13 5G:

                | Mode | Refresh | Background | Best For |
                | :--- | :--- | :--- | :--- |
                | Balanced | 120 Hz | Normal | Daily use |
                | Saver | 60 Hz | Restricted | All-day battery |

                > Tip: Enable **No restrictions** only for Umbraix Agent so the overlay stays responsive.

                ```kotlin
                val mode = if (battery < 20) "SAVER" else "BALANCED"
                ```
            """.trimIndent(),
            modelUsed = "gemini-3.6-flash",
            latencyMs = 640L
        )
    )

    private val sampleErrorMessages = listOf(
        ChatMessage(
            id = 10L,
            isUser = true,
            text = "/see Summarize what is on my banking screen"
        ),
        ChatMessage(
            id = 11L,
            isUser = false,
            text = "Request failed on `gemini-3.6-flash`: Network unreachable or invalid API key. Verify your Gemini Studio key in **Models & Key**.",
            modelUsed = "Local Guard",
            isError = true
        )
    )

    private val sampleMemories = listOf(
        MemoryEntry(1L, "device", "Redmi 13 5G (HyperOS 3)", "System", 1000L),
        MemoryEntry(2L, "preferred_voice", "Puck", "Voice", 2000L)
    )

    private fun baseState(
        themeMode: ThemeMode = ThemeMode.DARK,
        withChat: Boolean = false
    ): UmbraixUiState {
        val session = ChatSession(
            id = 1L,
            title = "Battery modes",
            messages = if (withChat) sampleChatMessages else emptyList()
        )
        return UmbraixUiState(
            apiKey = "AIzaSy-sample-demo-key",
            selectedModelId = "gemini-3.6-flash",
            selectedLiveModelId = "gemini-live-1",
            allModels = sampleModels,
            filteredModels = sampleModels,
            quickChatModels = sampleModels,
            activeFilter = ModelFilter.ALL,
            modelStatusMessage = "3 models loaded from Gemini Studio.",
            sessions = listOf(session),
            activeSessionId = 1L,
            themeMode = themeMode,
            useDynamicColor = false,
            edgeGlowEnabled = true,
            overlayRunning = false,
            accessibilityConnected = true,
            accessibilityLastPackage = "com.android.settings",
            liveSession = LiveSessionState(
                connectionState = LiveConnectionState.DISCONNECTED,
                modelId = "gemini-live-1",
                voiceName = "Puck"
            ),
            autonomousState = AutonomousUiState(
                isRunning = false,
                currentStep = 2,
                maxSteps = 8,
                statusText = "Ready for autonomous task."
            ),
            memoryEntries = sampleMemories,
            overlayReadiness = OverlayReadiness(
                canDrawOverlays = true,
                notificationsGranted = true,
                ignoringBatteryOptimizations = true,
                accessibilityEnabledInSettings = true,
                isXiaomiDevice = true
            )
        )
    }

    private fun captureScreen(
        name: String,
        themeMode: ThemeMode = ThemeMode.DARK,
        content: @Composable () -> Unit
    ) {
        composeRule.setContent {
            UmbraixTheme(themeMode = themeMode, useDynamicColor = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    content()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("$screenshotDir/$name.png")
    }

    private fun renderCommand(state: UmbraixUiState): @Composable () -> Unit = {
        CommandScreen(
            uiState = state,
            onSendCommand = {},
            onStopGenerating = {},
            onStartVoice = {},
            onCancelVoice = {},
            onSendVoice = {},
            onOpenToolsSheet = {},
            onOpenModels = {},
            onOpenPhases = {},
            onToggleOverlay = {}
        )
    }

    private fun renderModels(state: UmbraixUiState): @Composable () -> Unit = {
        ModelsScreen(
            uiState = state,
            onApiKeyChange = {},
            onFetchModels = {},
            onFilterChange = {},
            onSearchChange = {},
            onSelectModel = {}
        )
    }

    private fun renderPhases(state: UmbraixUiState): @Composable () -> Unit = {
        PhasesScreen(
            uiState = state,
            onToggleOverlay = {},
            onSetEdgeGlow = {},
            onSetThemeMode = {},
            onSetDynamicColor = {},
            onRequestNotificationPermission = {},
            onInspectUiTree = {},
            onRunTestAction = {},
            onToggleScreenVision = {},
            onStartAutonomousGoal = {},
            onStopAutonomousGoal = {},
            onToggleLiveSession = {},
            onToggleLiveMute = {},
            onSelectLiveVoice = {},
            onToggleAutoAttachVision = {},
            onClearLiveTranscript = {},
            onAddMemory = { _, _, _ -> },
            onDeleteMemory = {},
            onClearMemories = {},
            onTestVisionSee = {}
        )
    }

    // --- 1. Command Screen Variants (6) ---

    @Test
    fun command_hero_dark() {
        captureScreen("command_hero_dark", ThemeMode.DARK, renderCommand(baseState(ThemeMode.DARK, false)))
    }

    @Test
    fun command_hero_light() {
        captureScreen("command_hero_light", ThemeMode.LIGHT, renderCommand(baseState(ThemeMode.LIGHT, false)))
    }

    @Test
    fun command_hero_amoled() {
        captureScreen("command_hero_amoled", ThemeMode.AMOLED, renderCommand(baseState(ThemeMode.AMOLED, false)))
    }

    @Test
    fun command_chat_dark() {
        captureScreen("command_chat_dark", ThemeMode.DARK, renderCommand(baseState(ThemeMode.DARK, true)))
    }

    @Test
    fun command_chat_light() {
        captureScreen("command_chat_light", ThemeMode.LIGHT, renderCommand(baseState(ThemeMode.LIGHT, true)))
    }

    @Test
    fun command_chat_amoled() {
        captureScreen("command_chat_amoled", ThemeMode.AMOLED, renderCommand(baseState(ThemeMode.AMOLED, true)))
    }

    @Test
    fun command_voice_recording_dark() {
        val bars = listOf(
            0.12f, 0.25f, 0.42f, 0.68f, 0.54f, 0.88f, 0.72f, 0.46f,
            0.61f, 0.92f, 0.77f, 0.50f, 0.34f, 0.64f, 0.85f, 0.59f,
            0.40f, 0.71f, 0.52f, 0.31f, 0.48f, 0.66f, 0.29f, 0.16f
        )
        val state = baseState(ThemeMode.DARK, withChat = true).copy(
            isRecordingVoice = true,
            voiceAmplitude = 0.74f,
            voiceWaveform = bars,
            voiceElapsedSeconds = 12
        )
        captureScreen("command_voice_recording_dark", ThemeMode.DARK, renderCommand(state))
    }

    @Test
    fun command_error_message_dark() {
        val session = ChatSession(id = 1L, title = "Vision test", messages = sampleErrorMessages)
        val state = baseState(ThemeMode.DARK, withChat = false).copy(
            sessions = listOf(session),
            activeSessionId = 1L
        )
        captureScreen("command_error_message_dark", ThemeMode.DARK, renderCommand(state))
    }

    // --- 2. Models Screen Variants (3) ---

    @Test
    fun models_screen_dark() {
        captureScreen("models_screen_dark", ThemeMode.DARK, renderModels(baseState(ThemeMode.DARK)))
    }

    @Test
    fun models_screen_light() {
        captureScreen("models_screen_light", ThemeMode.LIGHT, renderModels(baseState(ThemeMode.LIGHT)))
    }

    @Test
    fun models_screen_empty_dark() {
        val emptyState = baseState(ThemeMode.DARK).copy(
            apiKey = "",
            allModels = emptyList(),
            filteredModels = emptyList(),
            quickChatModels = emptyList(),
            modelStatusMessage = "Enter your Gemini Studio API key and tap Fetch Models."
        )
        captureScreen("models_screen_empty_dark", ThemeMode.DARK, renderModels(emptyState))
    }

    // --- 3. Phases Screen Variants (6) ---

    @Test
    fun phases_live_vision_dark() {
        captureScreen("phases_live_vision_dark", ThemeMode.DARK, renderPhases(baseState(ThemeMode.DARK)))
    }

    @Test
    fun phases_live_vision_active_dark() {
        val activeState = baseState(ThemeMode.DARK).copy(
            overlayRunning = true,
            visionTelemetry = VisionTelemetry(
                isCapturing = true,
                isSecureScreenDetected = false,
                frameCount = 42L,
                lastFrameSizeKb = 68,
                lastFrameDimensions = "576×1024",
                lastFrameTimestampMs = 1_700_000_000_000L,
                statusMessage = "Live 1 FPS Vision active"
            ),
            liveSession = LiveSessionState(
                connectionState = LiveConnectionState.CONNECTED,
                modelId = "gemini-live-1",
                voiceName = "Puck",
                isStreamingScreen = true,
                inputLevel = 0.62f,
                lastUserTranscript = "Open Settings and check battery optimization.",
                lastAiTranscript = "Opening Settings now.",
                transcriptTurns = listOf(
                    LiveTurn(1L, true, "Open Settings and check battery optimization."),
                    LiveTurn(2L, false, "Opening Settings now.")
                ),
                statusDetail = "Connected • Streaming 1 FPS Screen Vision"
            )
        )
        captureScreen("phases_live_vision_active_dark", ThemeMode.DARK, renderPhases(activeState))
    }

    @Test
    fun phases_agent_memory_dark() {
        composeRule.setContent {
            UmbraixTheme(themeMode = ThemeMode.DARK, useDynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    renderPhases(baseState(ThemeMode.DARK))()
                }
            }
        }
        composeRule.onNodeWithText("Agent").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("$screenshotDir/phases_agent_memory_dark.png")
    }

    @Test
    fun phases_agent_running_dark() {
        val runningState = baseState(ThemeMode.DARK).copy(
            autonomousState = AutonomousUiState(
                isRunning = true,
                currentStep = 4,
                maxSteps = 10,
                statusText = "Inspecting Settings → Battery optimization…"
            )
        )
        composeRule.setContent {
            UmbraixTheme(themeMode = ThemeMode.DARK, useDynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    renderPhases(runningState)()
                }
            }
        }
        composeRule.onNodeWithText("Agent").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("$screenshotDir/phases_agent_running_dark.png")
    }

    @Test
    fun phases_setup_theme_dark() {
        composeRule.setContent {
            UmbraixTheme(themeMode = ThemeMode.DARK, useDynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    renderPhases(baseState(ThemeMode.DARK))()
                }
            }
        }
        composeRule.onNodeWithText("Setup").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("$screenshotDir/phases_setup_theme_dark.png")
    }

    @Test
    fun phases_setup_theme_light() {
        composeRule.setContent {
            UmbraixTheme(themeMode = ThemeMode.LIGHT, useDynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    renderPhases(baseState(ThemeMode.LIGHT))()
                }
            }
        }
        composeRule.onNodeWithText("Setup").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("$screenshotDir/phases_setup_theme_light.png")
    }

    // --- 4. Design System Component Showcase (1) ---

    @Test
    fun components_orb_badges_dark() {
        captureScreen("components_orb_badges_dark", ThemeMode.DARK) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text("JarvisCoreOrb States", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    JarvisOrbState.entries.forEach { state ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JarvisCoreOrb(state = state, size = 64.dp, onClick = {})
                            Text(state.name, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Text("StatusBadge Tones", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusTone.entries.take(3).forEach { tone ->
                        StatusBadge(label = tone.name, tone = tone)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusTone.entries.drop(3).forEach { tone ->
                        StatusBadge(label = tone.name, tone = tone)
                    }
                }
            }
        }
    }
}
