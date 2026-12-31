package com.umbraix.agent.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.live.GeminiLiveClient
import com.umbraix.agent.live.LiveConnectionState
import com.umbraix.agent.memory.MemoryEntry
import com.umbraix.agent.overlay.HyperOsHelper
import com.umbraix.agent.ui.UmbraixUiState
import com.umbraix.agent.ui.components.GroupedCard
import com.umbraix.agent.ui.components.GroupedDivider
import com.umbraix.agent.ui.components.GroupedRow
import com.umbraix.agent.ui.components.GroupedSliderRow
import com.umbraix.agent.ui.components.GroupedSwitchRow
import com.umbraix.agent.ui.components.QuietCheck
import com.umbraix.agent.ui.components.QuietStatusDot
import com.umbraix.agent.ui.components.SectionLabel
import com.umbraix.agent.ui.components.SegmentedPillBar
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import com.umbraix.agent.ui.theme.MonoNumericStyle
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val CONTROL_TABS = listOf("Live", "Agent", "Setup")

private data class GoalPreset(val label: String, val goal: String)

private val GOAL_PRESETS = listOf(
    GoalPreset("Settings", "Open Settings and scroll down"),
    GoalPreset("YouTube", "Open YouTube"),
    GoalPreset("Notifications", "Check Notifications")
)

@Composable
fun PhasesScreen(
    uiState: UmbraixUiState,
    onToggleOverlay: () -> Unit,
    onSetEdgeGlow: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onInspectUiTree: () -> Unit,
    onRunTestAction: (String) -> Unit,
    onToggleScreenVision: () -> Unit,
    onStartAutonomousGoal: (String) -> Unit,
    onStopAutonomousGoal: () -> Unit,
    onToggleLiveSession: () -> Unit,
    onToggleLiveMute: () -> Unit,
    onSelectLiveVoice: (String) -> Unit,
    onToggleAutoAttachVision: (Boolean) -> Unit,
    onClearLiveTranscript: () -> Unit,
    onAddMemory: (String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearMemories: () -> Unit,
    onTestVisionSee: () -> Unit,
    modifier: Modifier = Modifier,
    onSetEdgeGlowIntensity: (Float) -> Unit = {},
    onSetAutonomousMaxSteps: (Int) -> Unit = {},
    onSetVisionJpegQuality: (Int) -> Unit = {},
    onSetAutostartConfirmed: (Boolean) -> Unit = {},
    onUpdateMemory: (Long, String, String, String) -> Unit = { _, _, _, _ -> },
    onOpenModels: () -> Unit = {},
    selectedTab: Int? = null,
    onTabSelected: ((Int) -> Unit)? = null,
    onFeedback: ((String) -> Unit)? = null,
    bottomBarPadding: Dp = 0.dp
) {
    val chrome = LocalUmbraixChrome.current
    val scope = rememberCoroutineScope()
    val initialPage = (selectedTab ?: 0).coerceIn(0, CONTROL_TABS.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialPage) { CONTROL_TABS.size }

    LaunchedEffect(selectedTab) {
        if (selectedTab != null && selectedTab in CONTROL_TABS.indices && pagerState.currentPage != selectedTab) {
            pagerState.animateScrollToPage(selectedTab)
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        onTabSelected?.invoke(pagerState.currentPage)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.canvas)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            SegmentedPillBar(
                items = CONTROL_TABS,
                selectedIndex = pagerState.currentPage,
                onSelect = { target ->
                    scope.launch { pagerState.animateScrollToPage(target) }
                }
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
            beyondViewportPageCount = 1
        ) { page ->
            when (page) {
                0 -> LiveTab(
                    uiState = uiState,
                    bottomBarPadding = bottomBarPadding,
                    onToggleOverlay = onToggleOverlay,
                    onSetEdgeGlow = onSetEdgeGlow,
                    onSetEdgeGlowIntensity = onSetEdgeGlowIntensity,
                    onToggleLiveSession = onToggleLiveSession,
                    onToggleLiveMute = onToggleLiveMute,
                    onSelectLiveVoice = onSelectLiveVoice,
                    onClearLiveTranscript = onClearLiveTranscript,
                    onToggleScreenVision = onToggleScreenVision,
                    onToggleAutoAttachVision = onToggleAutoAttachVision,
                    onSetVisionJpegQuality = onSetVisionJpegQuality,
                    onTestVisionSee = onTestVisionSee,
                    onFeedback = onFeedback
                )
                1 -> AgentTab(
                    uiState = uiState,
                    bottomBarPadding = bottomBarPadding,
                    onInspectUiTree = onInspectUiTree,
                    onRunTestAction = onRunTestAction,
                    onStartAutonomousGoal = onStartAutonomousGoal,
                    onStopAutonomousGoal = onStopAutonomousGoal,
                    onSetAutonomousMaxSteps = onSetAutonomousMaxSteps,
                    onAddMemory = onAddMemory,
                    onUpdateMemory = onUpdateMemory,
                    onDeleteMemory = onDeleteMemory,
                    onClearMemories = onClearMemories,
                    onFeedback = onFeedback
                )
                else -> SetupTab(
                    uiState = uiState,
                    bottomBarPadding = bottomBarPadding,
                    onSetThemeMode = onSetThemeMode,
                    onSetDynamicColor = onSetDynamicColor,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onSetAutostartConfirmed = onSetAutostartConfirmed,
                    onOpenModels = onOpenModels
                )
            }
        }
    }
}

@Composable
private fun LiveTab(
    uiState: UmbraixUiState,
    bottomBarPadding: Dp,
    onToggleOverlay: () -> Unit,
    onSetEdgeGlow: (Boolean) -> Unit,
    onSetEdgeGlowIntensity: (Float) -> Unit,
    onToggleLiveSession: () -> Unit,
    onToggleLiveMute: () -> Unit,
    onSelectLiveVoice: (String) -> Unit,
    onClearLiveTranscript: () -> Unit,
    onToggleScreenVision: () -> Unit,
    onToggleAutoAttachVision: (Boolean) -> Unit,
    onSetVisionJpegQuality: (Int) -> Unit,
    onTestVisionSee: () -> Unit,
    onFeedback: ((String) -> Unit)?
) {
    val chrome = LocalUmbraixChrome.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val live = uiState.liveSession
    val vision = uiState.visionTelemetry
    val isLiveActive = live.connectionState == LiveConnectionState.CONNECTED ||
        live.connectionState == LiveConnectionState.CONNECTING

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = bottomBarPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // OVERLAY
        item(key = "overlay") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "Overlay")
                GroupedCard {
                    GroupedSwitchRow(
                        title = "Floating assistant",
                        subtitle = "Draggable corner pill over apps",
                        checked = uiState.overlayRunning,
                        onCheckedChange = { onToggleOverlay() },
                        leadingIcon = UmbraixIcons.Layers
                    )
                    GroupedDivider()
                    GroupedSwitchRow(
                        title = "Ambient edge glow",
                        subtitle = "Subtle border glow while listening",
                        checked = uiState.edgeGlowEnabled,
                        onCheckedChange = onSetEdgeGlow,
                        leadingIcon = UmbraixIcons.Spark
                    )
                    AnimatedVisibility(
                        visible = uiState.edgeGlowEnabled,
                        enter = fadeIn(tween(140)) + expandVertically(),
                        exit = fadeOut(tween(110)) + shrinkVertically()
                    ) {
                        Column {
                            GroupedDivider()
                            GroupedSliderRow(
                                title = "Edge glow intensity",
                                valueText = "${(uiState.edgeGlowIntensity * 100).roundToInt()}%",
                                value = uiState.edgeGlowIntensity,
                                onValueChange = onSetEdgeGlowIntensity,
                                valueRange = 0.25f..1.5f,
                                contentDesc = "Edge glow intensity"
                            )
                        }
                    }
                }
            }
        }

        // VOICE SESSION
        item(key = "voice_session") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "Voice Session")
                GroupedCard {
                    val liveDotColor = when (live.connectionState) {
                        LiveConnectionState.CONNECTED -> chrome.success
                        LiveConnectionState.CONNECTING -> chrome.accent
                        LiveConnectionState.ERROR -> chrome.errorText
                        LiveConnectionState.DISCONNECTED -> chrome.textSecondary.copy(alpha = 0.45f)
                    }
                    val friendlyLiveModel = uiState.allModels
                        .firstOrNull { it.id == live.modelId }
                        ?.displayName
                        ?: live.modelId

                    GroupedRow(
                        title = friendlyLiveModel,
                        subtitle = live.statusDetail,
                        leadingIcon = UmbraixIcons.Waveform,
                        leadingTint = if (isLiveActive) chrome.accent else chrome.textSecondary,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QuietStatusDot(color = liveDotColor, size = 7.dp)
                                Text(
                                    text = live.connectionState.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = chrome.textSecondary
                                )
                            }
                        }
                    )

                    GroupedDivider()

                    // Single-row scrollable voice picker
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GeminiLiveClient.AVAILABLE_VOICES.forEach { voice ->
                            val selected = live.voiceName == voice
                            Surface(
                                onClick = { onSelectLiveVoice(voice) },
                                shape = CircleShape,
                                color = if (selected) {
                                    if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                                } else {
                                    Color.Transparent
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) chrome.chromeBorder else chrome.divider
                                )
                            ) {
                                Text(
                                    text = voice,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) chrome.textPrimary else chrome.textSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    // Minimal monochrome audio level meter bound directly to live.inputLevel
                    if (isLiveActive) {
                        GroupedDivider()
                        LiveInputLevelMeter(
                            level = if (live.isMuted) 0f else live.inputLevel,
                            isMuted = live.isMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }

                    GroupedDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CalmActionButton(
                            label = if (isLiveActive) "End Live" else "Start Live",
                            destructive = isLiveActive,
                            primary = !isLiveActive,
                            onClick = onToggleLiveSession,
                            modifier = Modifier.weight(1f)
                        )
                        CalmActionButton(
                            label = if (live.isMuted) "Unmute" else "Mute Mic",
                            enabled = live.connectionState == LiveConnectionState.CONNECTED,
                            onClick = onToggleLiveMute,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // TRANSCRIPT
        if (isLiveActive || live.transcriptTurns.isNotEmpty()) {
            item(key = "transcript") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionLabel(text = "Transcript")
                        if (live.transcriptTurns.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = {
                                        val full = live.transcriptTurns.joinToString("\n") {
                                            "${if (it.isUser) "You" else "Umbraix"}: ${it.text}"
                                        }
                                        scope.launch {
                                            clipboard.setClipEntry(
                                                ClipData.newPlainText("transcript", full).toClipEntry()
                                            )
                                            onFeedback?.invoke("Transcript copied")
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = UmbraixIcons.Copy,
                                        contentDescription = "Copy transcript",
                                        tint = chrome.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onClearLiveTranscript,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = UmbraixIcons.Trash,
                                        contentDescription = "Clear transcript",
                                        tint = chrome.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    GroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (live.transcriptTurns.isEmpty()) {
                                Text(
                                    text = "Listening…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = chrome.textSecondary
                                )
                            } else {
                                live.transcriptTurns.forEach { turn ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = if (turn.isUser) "You" else "Umbraix",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = chrome.textSecondary
                                        )
                                        Text(
                                            text = turn.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = chrome.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                        GroupedDivider()
                        Text(
                            text = buildString {
                                append("16 kHz → 24 kHz PCM")
                                if (live.isStreamingScreen) append(" · 1 FPS screen")
                            },
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = chrome.textSecondary.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // SCREEN VISION
        item(key = "screen_vision") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "Screen Vision")
                GroupedCard {
                    val visionDotColor = when {
                        vision.isSecureScreenDetected -> chrome.warning
                        vision.isCapturing -> chrome.success
                        else -> chrome.textSecondary.copy(alpha = 0.45f)
                    }
                    val visionLabel = when {
                        vision.isSecureScreenDetected -> "Paused"
                        vision.isCapturing -> "1 FPS"
                        else -> "Off"
                    }
                    GroupedRow(
                        title = "Screen capture",
                        subtitle = vision.statusMessage,
                        leadingIcon = if (vision.isSecureScreenDetected) UmbraixIcons.Lock else UmbraixIcons.Monitor,
                        leadingTint = if (vision.isCapturing) chrome.textPrimary else chrome.textSecondary,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QuietStatusDot(color = visionDotColor, size = 7.dp)
                                Text(
                                    text = visionLabel,
                                    style = MonoNumericStyle.copy(fontSize = 11.sp),
                                    color = chrome.textSecondary
                                )
                            }
                        }
                    )
                    GroupedDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CalmActionButton(
                            label = if (vision.isCapturing) "Stop Vision" else "Start Vision",
                            destructive = vision.isCapturing,
                            primary = !vision.isCapturing,
                            onClick = onToggleScreenVision,
                            modifier = Modifier.weight(1f)
                        )
                        CalmActionButton(
                            label = "Test /see",
                            enabled = vision.isCapturing && !vision.isSecureScreenDetected,
                            onClick = onTestVisionSee,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    GroupedDivider()
                    GroupedSwitchRow(
                        title = "Auto-attach to prompts",
                        subtitle = "Paused automatically on protected windows",
                        checked = uiState.autoAttachScreenVision,
                        onCheckedChange = onToggleAutoAttachVision
                    )
                    GroupedDivider()
                    GroupedSliderRow(
                        title = "JPEG quality",
                        valueText = "${uiState.visionJpegQuality}%",
                        value = uiState.visionJpegQuality.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(40, 95)
                            onSetVisionJpegQuality(snapped)
                        },
                        valueRange = 40f..95f,
                        steps = 10,
                        contentDesc = "Capture JPEG quality"
                    )
                    if (vision.isCapturing) {
                        GroupedDivider()
                        Text(
                            text = "Frames: ${vision.frameCount} · ${vision.lastFrameDimensions} · ${vision.lastFrameSizeKb} KB",
                            style = MonoNumericStyle.copy(fontSize = 11.5.sp),
                            color = chrome.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveInputLevelMeter(
    level: Float,
    isMuted: Boolean,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    val safeLevel = level.coerceIn(0f, 1f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (isMuted) UmbraixIcons.MicOff else UmbraixIcons.Mic,
            contentDescription = null,
            tint = chrome.textSecondary,
            modifier = Modifier.size(16.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(18.dp)
        ) {
            val barCount = 28
            val gap = 3.dp.toPx()
            val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2.dp.toPx())
            val activeBars = (safeLevel * barCount).roundToInt()
            val centerY = size.height / 2f
            for (i in 0 until barCount) {
                val active = !isMuted && i < activeBars
                val h = if (active) size.height * (0.45f + (i % 3) * 0.18f).coerceAtMost(1f) else 4.dp.toPx()
                val color = if (active) chrome.textPrimary else chrome.divider
                drawRoundRect(
                    color = color,
                    topLeft = Offset(i * (barW + gap), centerY - h / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
        Text(
            text = if (isMuted) "Muted" else "${(safeLevel * 100).roundToInt()}%",
            style = MonoNumericStyle.copy(fontSize = 11.sp),
            color = chrome.textSecondary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentTab(
    uiState: UmbraixUiState,
    bottomBarPadding: Dp,
    onInspectUiTree: () -> Unit,
    onRunTestAction: (String) -> Unit,
    onStartAutonomousGoal: (String) -> Unit,
    onStopAutonomousGoal: () -> Unit,
    onSetAutonomousMaxSteps: (Int) -> Unit,
    onAddMemory: (String, String, String) -> Unit,
    onUpdateMemory: (Long, String, String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearMemories: () -> Unit,
    onFeedback: ((String) -> Unit)?
) {
    val context = LocalContext.current
    val chrome = LocalUmbraixChrome.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    val auto = uiState.autonomousState
    val isZombieKilled = uiState.overlayReadiness.accessibilityEnabledInSettings && !uiState.accessibilityConnected
    val goalState = rememberTextFieldState(initialText = auto.goal.ifBlank { GOAL_PRESETS.first().goal })

    var showClearMemoriesConfirm by remember { mutableStateOf(false) }
    var showAllMemories by rememberSaveable { mutableStateOf(false) }
    var showMemorySheet by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<MemoryEntry?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = bottomBarPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // AUTONOMOUS LOOP
        item(key = "autonomous") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "Autonomous Loop")
                    Text(
                        text = if (auto.isRunning) "Step ${auto.currentStep}/${auto.maxSteps}" else "Ready",
                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                        color = if (auto.isRunning) chrome.accent else chrome.textSecondary,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }

                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = auto.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.textSecondary
                        )

                        if (auto.isRunning) {
                            if (auto.currentStep <= 0) {
                                LinearProgressIndicator(
                                    color = chrome.accent,
                                    trackColor = chrome.divider,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { (auto.currentStep.toFloat() / auto.maxSteps.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                    color = chrome.accent,
                                    trackColor = chrome.divider,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        OutlinedTextField(
                            state = goalState,
                            enabled = !auto.isRunning,
                            label = { Text("Goal") },
                            placeholder = { Text("Describe a multi-step phone task") },
                            lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 3),
                            trailingIcon = if (goalState.text.isNotEmpty() && !auto.isRunning) {
                                {
                                    IconButton(
                                        onClick = { goalState.clearText() },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = UmbraixIcons.Close,
                                            contentDescription = "Clear goal",
                                            tint = chrome.textSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            } else null,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = chrome.accent,
                                unfocusedBorderColor = chrome.divider,
                                focusedLabelColor = chrome.accent,
                                unfocusedLabelColor = chrome.textSecondary,
                                cursorColor = chrome.accent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Single-row balanced presets
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GOAL_PRESETS.forEach { preset ->
                                val selected = goalState.text.toString().trim().equals(preset.goal, ignoreCase = true)
                                Surface(
                                    onClick = {
                                        if (!auto.isRunning) {
                                            goalState.setTextAndPlaceCursorAtEnd(preset.goal)
                                        }
                                    },
                                    enabled = !auto.isRunning,
                                    shape = CircleShape,
                                    color = if (selected) {
                                        if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                                    } else {
                                        Color.Transparent
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) chrome.chromeBorder else chrome.divider
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) chrome.textPrimary else chrome.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    GroupedDivider()

                    // Dotless max steps slider
                    GroupedSliderRow(
                        title = "Max steps",
                        valueText = "${uiState.autonomousMaxSteps}",
                        value = uiState.autonomousMaxSteps.toFloat(),
                        onValueChange = { onSetAutonomousMaxSteps(it.roundToInt().coerceIn(3, 25)) },
                        valueRange = 3f..25f,
                        steps = 0,
                        enabled = !auto.isRunning,
                        contentDesc = "Max autonomous steps"
                    )

                    GroupedDivider()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        CalmActionButton(
                            label = if (auto.isRunning) "Stop" else "Run Goal",
                            destructive = auto.isRunning,
                            primary = !auto.isRunning,
                            enabled = auto.isRunning || goalState.text.isNotBlank(),
                            onClick = {
                                if (auto.isRunning) {
                                    onStopAutonomousGoal()
                                } else {
                                    onStartAutonomousGoal(goalState.text.toString())
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // STEP TIMELINE
        if (auto.isRunning || auto.steps.isNotEmpty() || auto.finalSummary != null) {
            item(key = "timeline") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionLabel(text = "Step Timeline")
                    GroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (auto.steps.isEmpty() && auto.isRunning) {
                                Text(
                                    text = "Planning first step…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = chrome.textSecondary
                                )
                            } else {
                                auto.steps.forEachIndexed { index, step ->
                                    val prevTs = auto.steps.getOrNull(index - 1)?.timestampMs
                                    val deltaText = if (prevTs != null && step.timestampMs >= prevTs) {
                                        String.format(Locale.US, "+%.1fs", (step.timestampMs - prevTs) / 1000.0)
                                    } else {
                                        null
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        QuietStatusDot(
                                            color = if (step.succeeded) chrome.success else chrome.warning,
                                            size = 7.dp,
                                            modifier = Modifier.padding(top = 6.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "#${step.stepNumber} ${step.action}",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                                    color = chrome.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (deltaText != null) {
                                                    Text(
                                                        text = deltaText,
                                                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                                                        color = chrome.textSecondary
                                                    )
                                                }
                                            }
                                            if (step.detail.isNotBlank()) {
                                                Text(
                                                    text = step.detail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = chrome.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!auto.finalSummary.isNullOrBlank()) {
                            GroupedDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = UmbraixIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = chrome.success,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = auto.finalSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = chrome.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // ACTION ENGINE
        item(key = "action_engine") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "Action Engine")
                GroupedCard {
                    val engineDot = when {
                        uiState.accessibilityConnected -> chrome.success
                        isZombieKilled -> chrome.warning
                        else -> chrome.textSecondary.copy(alpha = 0.45f)
                    }
                    val engineLabel = when {
                        uiState.accessibilityConnected -> "Connected"
                        isZombieKilled -> "Re-toggle"
                        else -> "Off"
                    }

                    GroupedRow(
                        title = "Accessibility service",
                        subtitle = uiState.accessibilityStatus,
                        leadingIcon = UmbraixIcons.Accessibility,
                        leadingTint = if (uiState.accessibilityConnected) chrome.textPrimary else chrome.textSecondary,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QuietStatusDot(color = engineDot, size = 7.dp)
                                Text(
                                    text = engineLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isZombieKilled) chrome.warning else chrome.textSecondary
                                )
                            }
                        }
                    )
                    GroupedDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Last package",
                            style = MaterialTheme.typography.labelSmall,
                            color = chrome.textSecondary
                        )
                        Text(
                            text = uiState.accessibilityLastPackage,
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = chrome.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    GroupedDivider()

                    if (!uiState.accessibilityConnected) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "1. Open Accessibility → Downloaded apps → Umbraix Agent.\n" +
                                    "2. If blocked, open App Info → ⋮ menu → Allow restricted settings.\n" +
                                    "3. Toggle Umbraix Agent ON.",
                                style = MaterialTheme.typography.bodySmall,
                                color = chrome.textSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CalmActionButton(
                                    label = "Accessibility",
                                    primary = true,
                                    onClick = { HyperOsHelper.openAccessibilitySettings(context) },
                                    modifier = Modifier.weight(1f)
                                )
                                CalmActionButton(
                                    label = "App Info",
                                    onClick = { HyperOsHelper.openAppDetailsSettings(context) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CalmActionButton(
                                label = "Inspect Tree",
                                primary = true,
                                onClick = onInspectUiTree,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Visible 2×2 action grid (zero hidden horizontally scrolling buttons)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CalmActionButton(
                                    label = "Settings",
                                    onClick = { onRunTestAction("open_settings") },
                                    modifier = Modifier.weight(1f)
                                )
                                CalmActionButton(
                                    label = "Scroll",
                                    onClick = { onRunTestAction("scroll_down") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CalmActionButton(
                                    label = "Notifications",
                                    onClick = { onRunTestAction("notifications") },
                                    modifier = Modifier.weight(1f)
                                )
                                CalmActionButton(
                                    label = "Home",
                                    onClick = { onRunTestAction("go_home") },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Wrapped scrollable monospace UI tree viewer
                            val isPlaceholder = uiState.accessibilityTreePreview.startsWith("Enable Accessibility")
                            val displayTree = if (isPlaceholder) {
                                "Connected. Tap Inspect Tree to capture live screen nodes."
                            } else {
                                uiState.accessibilityTreePreview
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (chrome.isDark) Color(0xFF17171A) else Color(0xFFF3F4F6),
                                border = BorderStroke(1.dp, chrome.divider),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 6.dp, top = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "UI Tree",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = chrome.textSecondary
                                        )
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    clipboard.setClipEntry(
                                                        ClipData.newPlainText("ui_tree", displayTree).toClipEntry()
                                                    )
                                                    onFeedback?.invoke("UI tree copied")
                                                }
                                            },
                                            enabled = !isPlaceholder,
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = UmbraixIcons.Copy,
                                                contentDescription = "Copy UI tree",
                                                tint = chrome.textSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    SelectionContainer {
                                        Text(
                                            text = displayTree,
                                            style = MonoNumericStyle.copy(fontSize = 11.sp, lineHeight = 16.sp),
                                            color = if (isPlaceholder) chrome.textSecondary else chrome.textPrimary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 180.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SAFETY & MEMORY
        item(key = "safety_memory") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "Safety & Memory")
                    TextButton(
                        onClick = {
                            editingMemory = null
                            showMemorySheet = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = UmbraixIcons.Plus,
                            contentDescription = null,
                            tint = chrome.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Add Memory",
                            style = MaterialTheme.typography.labelMedium,
                            color = chrome.accent
                        )
                    }
                }

                GroupedCard {
                    GroupedRow(
                        title = "Approval gates armed",
                        subtitle = "Sensitive taps and inputs ask before executing",
                        leadingIcon = UmbraixIcons.Shield,
                        leadingTint = chrome.success,
                        trailing = {
                            Text(
                                text = "${uiState.memoryEntries.size} saved",
                                style = MonoNumericStyle.copy(fontSize = 11.sp),
                                color = chrome.textSecondary
                            )
                        }
                    )

                    if (uiState.memoryEntries.isEmpty()) {
                        GroupedDivider()
                        Text(
                            text = "No saved memories yet. Add preferences or use /remember key=value in chat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    } else {
                        val visibleEntries = if (showAllMemories || uiState.memoryEntries.size <= 8) {
                            uiState.memoryEntries
                        } else {
                            uiState.memoryEntries.take(8)
                        }

                        visibleEntries.forEach { entry ->
                            GroupedDivider()
                            GroupedRow(
                                title = entry.key,
                                subtitle = entry.value,
                                trailing = {
                                    Text(
                                        text = entry.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chrome.textSecondary.copy(alpha = 0.75f)
                                    )
                                },
                                showChevron = true,
                                onClick = {
                                    editingMemory = entry
                                    showMemorySheet = true
                                }
                            )
                        }

                        if (uiState.memoryEntries.size > 8) {
                            GroupedDivider()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showAllMemories = !showAllMemories }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (showAllMemories) "Show less" else "Show all (${uiState.memoryEntries.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = chrome.accent
                                )
                            }
                        }

                        GroupedDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { showClearMemoriesConfirm = true }) {
                                Text(
                                    text = "Clear All",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = chrome.errorText
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearMemoriesConfirm) {
        AlertDialog(
            onDismissRequest = { showClearMemoriesConfirm = false },
            containerColor = chrome.cardElevated,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Clear all memories?", color = chrome.textPrimary) },
            text = {
                Text(
                    text = "This removes all ${uiState.memoryEntries.size} saved local entries permanently.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = chrome.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearMemoriesConfirm = false
                        onClearMemories()
                    }
                ) {
                    Text("Clear All", color = chrome.errorText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearMemoriesConfirm = false }) {
                    Text("Cancel", color = chrome.textSecondary)
                }
            }
        )
    }

    if (showMemorySheet) {
        val current = editingMemory
        val keyState = rememberTextFieldState(initialText = current?.key.orEmpty())
        val valState = rememberTextFieldState(initialText = current?.value.orEmpty())
        val catState = rememberTextFieldState(initialText = current?.category ?: "user")

        ModalBottomSheet(
            onDismissRequest = { showMemorySheet = false },
            containerColor = chrome.cardElevated,
            dragHandle = { BottomSheetDefaults.DragHandle(color = chrome.divider) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (current == null) "Add Memory" else "Edit Memory",
                    style = MaterialTheme.typography.titleMedium,
                    color = chrome.textPrimary
                )
                OutlinedTextField(
                    state = keyState,
                    label = { Text("Key") },
                    placeholder = { Text("e.g., name, preferred_app") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    state = valState,
                    label = { Text("Value") },
                    placeholder = { Text("Value remembered by Umbraix") },
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 4),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    state = catState,
                    label = { Text("Category") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (current != null) {
                        TextButton(
                            onClick = {
                                onDeleteMemory(current.id)
                                showMemorySheet = false
                            }
                        ) {
                            Text("Delete", color = chrome.errorText)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showMemorySheet = false }) {
                            Text("Cancel", color = chrome.textSecondary)
                        }
                        Button(
                            onClick = {
                                val k = keyState.text.toString().trim()
                                val v = valState.text.toString().trim()
                                val c = catState.text.toString().trim().ifEmpty { "user" }
                                if (k.isNotEmpty() && v.isNotEmpty()) {
                                    if (current == null) {
                                        onAddMemory(k, v, c)
                                    } else {
                                        onUpdateMemory(current.id, k, v, c)
                                    }
                                    showMemorySheet = false
                                }
                            },
                            enabled = keyState.text.isNotBlank() && valState.text.isNotBlank(),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = chrome.accent,
                                contentColor = chrome.onAccent
                            )
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
    }
}

private data class PermissionRowItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val ready: Boolean,
    val warningTag: String? = null,
    val actionLabel: String = "Open",
    val onClick: () -> Unit
)

@Composable
private fun SetupTab(
    uiState: UmbraixUiState,
    bottomBarPadding: Dp,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSetAutostartConfirmed: (Boolean) -> Unit,
    onOpenModels: () -> Unit
) {
    val context = LocalContext.current
    val chrome = LocalUmbraixChrome.current
    val readiness = uiState.overlayReadiness
    val isZombieKilled = readiness.accessibilityEnabledInSettings && !uiState.accessibilityConnected
    val micGranted = remember(readiness) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    val permissions = remember(
        readiness,
        uiState.accessibilityConnected,
        uiState.apiKey.isNotBlank(),
        micGranted,
        isZombieKilled
    ) {
        buildList {
            add(
                PermissionRowItem(
                    id = "a11y",
                    title = "Accessibility engine",
                    subtitle = when {
                        uiState.accessibilityConnected -> "Connected"
                        isZombieKilled -> "System paused service — re-toggle in settings"
                        else -> "Enables screen reading and actions"
                    },
                    icon = UmbraixIcons.Accessibility,
                    ready = uiState.accessibilityConnected,
                    warningTag = if (isZombieKilled) "RE-TOGGLE" else null,
                    actionLabel = if (isZombieKilled) "Fix" else "Open",
                    onClick = { HyperOsHelper.openAccessibilitySettings(context) }
                )
            )
            add(
                PermissionRowItem(
                    id = "overlay",
                    title = "Display over other apps",
                    subtitle = if (readiness.canDrawOverlays) "Allowed" else "Required for floating assistant pill",
                    icon = UmbraixIcons.Layers,
                    ready = readiness.canDrawOverlays,
                    onClick = { HyperOsHelper.openOverlayPermissionSettings(context) }
                )
            )
            add(
                PermissionRowItem(
                    id = "mic",
                    title = "Microphone",
                    subtitle = if (micGranted) "Allowed" else "Required for voice notes and Live sessions",
                    icon = UmbraixIcons.Mic,
                    ready = micGranted,
                    onClick = { HyperOsHelper.openAppDetailsSettings(context) }
                )
            )
            add(
                PermissionRowItem(
                    id = "notif",
                    title = "Notifications",
                    subtitle = if (readiness.notificationsGranted) "Allowed" else "Required for foreground voice & overlay",
                    icon = UmbraixIcons.Bell,
                    ready = readiness.notificationsGranted,
                    onClick = onRequestNotificationPermission
                )
            )
            add(
                PermissionRowItem(
                    id = "battery",
                    title = "Unrestricted battery",
                    subtitle = if (readiness.ignoringBatteryOptimizations) {
                        "Allowed"
                    } else if (readiness.isXiaomiDevice) {
                        "Set to No restrictions to avoid HyperOS kills"
                    } else {
                        "Helps keep overlay and voice reliable"
                    },
                    icon = UmbraixIcons.Battery,
                    ready = readiness.ignoringBatteryOptimizations,
                    onClick = { HyperOsHelper.openBatterySettings(context) }
                )
            )
            add(
                PermissionRowItem(
                    id = "api_key",
                    title = "Gemini API key",
                    subtitle = if (uiState.apiKey.isNotBlank()) "Configured locally" else "Add your key in Models",
                    icon = UmbraixIcons.Key,
                    ready = uiState.apiKey.isNotBlank(),
                    onClick = onOpenModels
                )
            )
        }
    }

    val totalCount = permissions.size + if (readiness.isXiaomiDevice) 1 else 0
    val readyCount = permissions.count { it.ready } +
        if (readiness.isXiaomiDevice && uiState.autostartConfirmed) 1 else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = bottomBarPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // APPEARANCE
        item(key = "appearance") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "Appearance")
                GroupedCard {
                    val modes = ThemeMode.entries
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            SegmentedPillBar(
                                items = listOf("System", "Light", "Dark", "OLED"),
                                selectedIndex = modes.indexOf(uiState.themeMode).coerceAtLeast(0),
                                onSelect = { idx -> onSetThemeMode(modes[idx]) }
                            )
                        }

                        // Live mini swatch preview strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, chrome.divider, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Palette",
                                style = MaterialTheme.typography.labelSmall,
                                color = chrome.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val swatchBorder = chrome.textSecondary.copy(alpha = 0.28f)
                                SwatchChip(color = chrome.canvas, border = swatchBorder)
                                SwatchChip(color = chrome.card, border = swatchBorder)
                                SwatchChip(color = chrome.accent, border = swatchBorder)
                                SwatchChip(color = chrome.textPrimary, border = swatchBorder)
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        GroupedDivider()
                        GroupedSwitchRow(
                            title = "Wallpaper dynamic color",
                            subtitle = "Adapts accent color to your wallpaper",
                            checked = uiState.useDynamicColor,
                            onCheckedChange = onSetDynamicColor
                        )
                    }
                }
            }
        }

        // PERMISSIONS
        item(key = "permissions") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "Permissions")
                    Text(
                        text = "$readyCount of $totalCount ready",
                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                        color = chrome.textSecondary,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                }

                GroupedCard {
                    permissions.forEachIndexed { index, item ->
                        if (index > 0) GroupedDivider(startInset = 50.dp)
                        GroupedRow(
                            title = item.title,
                            subtitle = item.subtitle,
                            leadingIcon = item.icon,
                            leadingTint = when {
                                item.warningTag != null -> chrome.warning
                                item.ready -> chrome.textPrimary
                                else -> chrome.textSecondary
                            },
                            trailing = {
                                when {
                                    item.ready -> QuietCheck(checked = true, tint = chrome.success)
                                    item.warningTag != null -> TextButton(
                                        onClick = item.onClick,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.warningTag,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = chrome.warning
                                        )
                                    }
                                    else -> TextButton(
                                        onClick = item.onClick,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.actionLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = chrome.accent
                                        )
                                    }
                                }
                            },
                            onClick = if (!item.ready) item.onClick else null
                        )
                    }

                    if (readiness.isXiaomiDevice) {
                        GroupedDivider(startInset = 50.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Bolt,
                                contentDescription = null,
                                tint = if (uiState.autostartConfirmed) chrome.textPrimary else chrome.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Autostart",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = chrome.textPrimary
                                )
                                Text(
                                    text = "Enable in system settings, then toggle to confirm",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = chrome.textSecondary
                                )
                            }
                            TextButton(
                                onClick = { HyperOsHelper.openXiaomiAutostartSettings(context) },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("Open", style = MaterialTheme.typography.labelMedium, color = chrome.accent)
                            }
                            Switch(
                                checked = uiState.autostartConfirmed,
                                onCheckedChange = onSetAutostartConfirmed,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = chrome.onAccent,
                                    checkedTrackColor = chrome.accent,
                                    checkedBorderColor = Color.Transparent,
                                    uncheckedThumbColor = if (chrome.isDark) Color(0xFFDADAE0) else Color.White,
                                    uncheckedTrackColor = if (chrome.isDark) Color(0xFF3E3E46) else Color(0xFFD4D7DF),
                                    uncheckedBorderColor = Color.Transparent
                                )
                            )
                        }

                        GroupedDivider(startInset = 50.dp)
                        GroupedRow(
                            title = "Background pop-up windows",
                            subtitle = "Allow display while running in background",
                            leadingIcon = UmbraixIcons.Monitor,
                            trailing = {
                                TextButton(
                                    onClick = { HyperOsHelper.openXiaomiPopupPermissionSettings(context) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Open", style = MaterialTheme.typography.labelMedium, color = chrome.accent)
                                }
                            },
                            onClick = { HyperOsHelper.openXiaomiPopupPermissionSettings(context) }
                        )
                    }
                }
            }
        }

        // ABOUT
        item(key = "about") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "About")
                GroupedCard {
                    GroupedRow(
                        title = "Umbraix Agent",
                        subtitle = "Version 2.0.0",
                        leadingIcon = UmbraixIcons.Spark
                    )
                    GroupedDivider(startInset = 50.dp)
                    GroupedRow(
                        title = "App Info",
                        subtitle = "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
                        leadingIcon = UmbraixIcons.Settings,
                        showChevron = true,
                        onClick = { HyperOsHelper.openAppDetailsSettings(context) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SwatchChip(color: Color, border: Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, border, CircleShape)
    )
}

@Composable
private fun CalmActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    destructive: Boolean = false
) {
    val chrome = LocalUmbraixChrome.current
    val bgColor = when {
        destructive -> chrome.errorSoftBg
        primary -> chrome.accent
        else -> if (chrome.isDark) chrome.cardElevated else Color(0xFFF1F2F5)
    }
    val fgColor = when {
        destructive -> chrome.errorText
        primary -> chrome.onAccent
        else -> chrome.textPrimary
    }
    val border = when {
        destructive -> BorderStroke(1.dp, chrome.errorBorder)
        primary -> null
        else -> BorderStroke(1.dp, chrome.divider)
    }

    if (primary && !destructive) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = bgColor,
                contentColor = fgColor,
                disabledContainerColor = chrome.divider,
                disabledContentColor = chrome.textSecondary
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = modifier.height(44.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            border = border,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = bgColor,
                contentColor = fgColor,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = chrome.textSecondary.copy(alpha = 0.5f)
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = modifier.height(44.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
