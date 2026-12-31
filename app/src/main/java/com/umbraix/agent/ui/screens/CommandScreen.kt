package com.umbraix.agent.ui.screens

import android.content.ClipData
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umbraix.agent.data.ChatMessage
import com.umbraix.agent.data.GeminiModelInfo
import com.umbraix.agent.data.PricingTier
import com.umbraix.agent.data.SpeedClass
import com.umbraix.agent.live.LiveConnectionState
import com.umbraix.agent.ui.UmbraixUiState
import com.umbraix.agent.ui.components.FrostedChromeSurface
import com.umbraix.agent.ui.components.GroupedCard
import com.umbraix.agent.ui.components.GroupedDivider
import com.umbraix.agent.ui.components.GroupedRow
import com.umbraix.agent.ui.components.MarkdownText
import com.umbraix.agent.ui.components.QuietStatusDot
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import com.umbraix.agent.ui.theme.MonoNumericStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private data class SlashCommandSuggestion(
    val command: String,
    val insertText: String,
    val description: String
)

private val SLASH_COMMANDS = listOf(
    SlashCommandSuggestion("/see", "/see ", "Analyze the current screen"),
    SlashCommandSuggestion("/auto", "/auto ", "Run multi-step autonomous goal"),
    SlashCommandSuggestion("/inspect", "/inspect", "Capture live accessibility UI tree"),
    SlashCommandSuggestion("/remember", "/remember ", "Save fact (key=value) to memory"),
    SlashCommandSuggestion("/open", "/open ", "Open an installed app"),
    SlashCommandSuggestion("/scroll", "/scroll down", "Scroll down or up"),
    SlashCommandSuggestion("/home", "/home", "Go to Home screen"),
    SlashCommandSuggestion("/back", "/back", "Navigate Back"),
    SlashCommandSuggestion("/notifications", "/notifications", "Open notification shade")
)

private val FALLBACK_QUICK_MODELS = listOf(
    GeminiModelInfo(
        id = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        description = "Ultra-fast low latency",
        inputTokenLimit = 1_048_576,
        outputTokenLimit = 65_536,
        supportsGenerateContent = true,
        supportsLiveBidi = false,
        pricingTier = PricingTier.FREE_AND_PAID,
        speedClass = SpeedClass.ULTRA_FAST
    ),
    GeminiModelInfo(
        id = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        description = "Fast everyday reasoning",
        inputTokenLimit = 1_048_576,
        outputTokenLimit = 65_536,
        supportsGenerateContent = true,
        supportsLiveBidi = false,
        pricingTier = PricingTier.FREE_AND_PAID,
        speedClass = SpeedClass.ULTRA_FAST
    ),
    GeminiModelInfo(
        id = "gemini-helium",
        displayName = "Gemini Helium",
        description = "Balanced agentic model",
        inputTokenLimit = 1_048_576,
        outputTokenLimit = 65_536,
        supportsGenerateContent = true,
        supportsLiveBidi = false,
        pricingTier = PricingTier.FREE_AND_PAID,
        speedClass = SpeedClass.BALANCED
    )
)

@Composable
fun CommandScreen(
    uiState: UmbraixUiState,
    onSendCommand: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onStartVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onSendVoice: () -> Unit,
    onOpenToolsSheet: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenPhases: () -> Unit,
    onToggleOverlay: () -> Unit,
    onCopiedMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onRetryLastMessage: () -> Unit = {},
    onSpeakMessage: (String) -> Unit = {},
    onStopSpeaking: () -> Unit = {},
    onSelectChatModel: (GeminiModelInfo) -> Unit = {},
    onToggleAutoAttachVision: (Boolean) -> Unit = {},
    onStartLive: () -> Unit = onOpenPhases,
    onOpenAgentTab: () -> Unit = onOpenPhases,
    onComposerHeightChanged: (Int) -> Unit = {},
    topBarPadding: Dp = 0.dp
) {
    val chrome = LocalUmbraixChrome.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val messages = uiState.messages

    // Keyed per-session draft persistence across chat switches, tab switches, and rotation
    val draftsBySession = rememberSaveable(
        saver = listSaver(
            save = { map -> map.entries.flatMap { listOf(it.key.toString(), it.value) } },
            restore = { saved ->
                mutableStateMapOf<Long, String>().apply {
                    for (i in 0 until saved.size - 1 step 2) {
                        val k = saved[i].toLongOrNull() ?: continue
                        put(k, saved[i + 1])
                    }
                }
            }
        )
    ) { mutableStateMapOf<Long, String>() }
    val activeSessionId = uiState.activeSessionId

    var composerDockHeightPx by remember { mutableIntStateOf(0) }
    val composerDockHeightDp = with(density) { composerDockHeightPx.toDp() }
    val effectiveBottomPadding = if (composerDockHeightPx > 0) composerDockHeightDp + 16.dp else 132.dp

    // Pin-to-bottom tracking via snapshotFlow (no WindowInsets.ime read in composition)
    var isPinnedToBottom by remember(activeSessionId) { mutableStateOf(true) }
    val isNearBottom by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val total = layout.totalItemsCount
            if (total == 0) return@derivedStateOf true
            val lastVisible = layout.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
            lastVisible.index >= total - 1 &&
                (lastVisible.offset + lastVisible.size) <= layout.viewportEndOffset + 96
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to isNearBottom }
            .distinctUntilChanged()
            .collect { (scrolling, nearBottom) ->
                if (nearBottom) {
                    isPinnedToBottom = true
                } else if (scrolling) {
                    isPinnedToBottom = false
                }
            }
    }

    val lastMessageId = messages.lastOrNull()?.id
    val lastMessageLen = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(activeSessionId, messages.size, lastMessageId, lastMessageLen) {
        if (messages.isNotEmpty() && isPinnedToBottom) {
            if (uiState.isSending && lastMessageLen > 0) {
                listState.scrollToItem(messages.lastIndex, scrollOffset = Int.MAX_VALUE)
            } else {
                listState.animateScrollToItem(messages.lastIndex, scrollOffset = Int.MAX_VALUE)
            }
        }
    }

    val modelLookup = remember(uiState.allModels, uiState.quickChatModels) {
        buildMap {
            FALLBACK_QUICK_MODELS.forEach { put(it.id, it.displayName) }
            uiState.quickChatModels.forEach { put(it.id, it.displayName) }
            uiState.allModels.forEach { put(it.id, it.displayName) }
        }
    }

    val quickModels = remember(uiState.quickChatModels) {
        uiState.quickChatModels.ifEmpty { FALLBACK_QUICK_MODELS }
    }
    var speakingMessageId by remember { mutableStateOf<Long?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.chatCanvas)
    ) {
        AnimatedContent(
            targetState = messages.isEmpty(),
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "heroOrChat",
            modifier = Modifier.fillMaxSize()
        ) { showHero ->
            if (showHero) {
                WelcomeHero(
                    apiKeyBlank = uiState.apiKey.isBlank(),
                    topPadding = topBarPadding,
                    bottomPadding = effectiveBottomPadding,
                    onAnalyzeScreen = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSendCommand("/see What is currently on my screen?")
                    },
                    onStartLive = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onStartLive()
                    },
                    onOpenAgent = onOpenAgentTab,
                    onOpenModels = onOpenModels
                )
            } else {
                val lastAssistantId = messages.lastOrNull { !it.isUser }?.id
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = topBarPadding + 14.dp,
                        bottom = effectiveBottomPadding + 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    itemsIndexed(messages, key = { _, msg -> msg.id }) { _, msg ->
                        val isStreamingThis = uiState.isSending && msg.id == lastMessageId && !msg.isUser
                        ChatMessageRow(
                            message = msg,
                            isStreamingThis = isStreamingThis,
                            isLastAssistant = msg.id == lastAssistantId,
                            isSpeakingThis = speakingMessageId == msg.id,
                            modelDisplayName = resolveFriendlyModelName(msg.modelUsed, modelLookup),
                            onCopiedMessage = onCopiedMessage,
                            onRetry = onRetryLastMessage,
                            onOpenModels = onOpenModels,
                            onOpenPhases = onOpenPhases,
                            onToggleSpeak = {
                                if (speakingMessageId == msg.id) {
                                    speakingMessageId = null
                                    onStopSpeaking()
                                } else {
                                    speakingMessageId = msg.id
                                    onSpeakMessage(msg.text)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Solid bottom backing + smooth fade above composer so chat text never bleeds through
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(effectiveBottomPadding + 42.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.32f to chrome.chatCanvas.copy(alpha = 0.88f),
                        0.56f to chrome.chatCanvas,
                        1.0f to chrome.chatCanvas
                    )
                )
        )

        // Jump-to-latest floating pill
        AnimatedVisibility(
            visible = messages.isNotEmpty() && !isNearBottom,
            enter = fadeIn(tween(150)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(120)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = effectiveBottomPadding + 16.dp)
        ) {
            FrostedChromeSurface(
                shape = CircleShape,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        isPinnedToBottom = true
                        scope.launch {
                            listState.animateScrollToItem(messages.lastIndex, scrollOffset = Int.MAX_VALUE)
                        }
                    }
                    .semantics { contentDescription = "Jump to latest message" }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = UmbraixIcons.ChevronDown,
                        contentDescription = null,
                        tint = chrome.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Floating composer dock (two-row rounded card or zero-recomp voice bar)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .onSizeChanged { size ->
                    if (size.height != composerDockHeightPx) {
                        composerDockHeightPx = size.height
                        onComposerHeightChanged(size.height)
                    }
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            key(activeSessionId) {
                val draftState = rememberTextFieldState(
                    initialText = draftsBySession[activeSessionId].orEmpty()
                )
                LaunchedEffect(draftState) {
                    snapshotFlow { draftState.text.toString() }
                        .collect { draftsBySession[activeSessionId] = it }
                }

                // Slash command popover
                val draftText = draftState.text.toString()
                val matchingSlash = remember(draftText) {
                    if (draftText.startsWith("/") && !draftText.contains('\n') && !draftText.contains(' ')) {
                        val query = draftText.lowercase(Locale.ROOT)
                        SLASH_COMMANDS.filter { it.command.startsWith(query) }
                    } else {
                        emptyList()
                    }
                }
                AnimatedVisibility(
                    visible = !uiState.isRecordingVoice && matchingSlash.isNotEmpty(),
                    enter = fadeIn(tween(120)) + expandVertically(expandFrom = Alignment.Bottom),
                    exit = fadeOut(tween(100)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = chrome.cardElevated,
                        border = BorderStroke(1.dp, chrome.chromeBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp)
                        ) {
                            matchingSlash.forEachIndexed { idx, item ->
                                if (idx > 0) {
                                    GroupedDivider(startInset = 14.dp)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            draftState.setTextAndPlaceCursorAtEnd(item.insertText)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = item.command,
                                        style = MonoNumericStyle.copy(fontWeight = FontWeight.SemiBold),
                                        color = chrome.accent,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = chrome.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Slim context strip (removable Vision auto chip, active Live/Agent pills)
                if (!uiState.isRecordingVoice) {
                    ComposerContextStrip(
                        uiState = uiState,
                        onDisableAutoVision = { onToggleAutoAttachVision(false) },
                        onOpenPhases = onOpenPhases,
                        onOpenAgentTab = onOpenAgentTab
                    )
                }

                AnimatedContent(
                    targetState = uiState.isRecordingVoice,
                    transitionSpec = {
                        (fadeIn(tween(150)) + slideInVertically { it / 4 }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically { it / 4 })
                    },
                    label = "composerOrVoice"
                ) { recording ->
                    if (recording) {
                        NativeVoiceCaptureBar(
                            waveform = uiState.voiceWaveform,
                            elapsedSeconds = uiState.voiceElapsedSeconds,
                            onCancel = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCancelVoice()
                            },
                            onSendVoice = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSendVoice()
                            }
                        )
                    } else {
                        TwoRowComposerCard(
                            draftState = draftState,
                            isSending = uiState.isSending,
                            selectedModelId = uiState.selectedModelId,
                            quickModels = quickModels,
                            visionCapturing = uiState.visionTelemetry.isCapturing,
                            visionSecure = uiState.visionTelemetry.isSecureScreenDetected,
                            onOpenToolsSheet = onOpenToolsSheet,
                            onSelectChatModel = onSelectChatModel,
                            onOpenModels = onOpenModels,
                            onOpenPhases = onOpenPhases,
                            onStartVoice = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartVoice()
                            },
                            onStopGenerating = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onStopGenerating()
                            },
                            onSend = {
                                val clean = draftState.text.toString().trim()
                                if (clean.isNotEmpty()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draftState.clearText()
                                    draftsBySession.remove(activeSessionId)
                                    isPinnedToBottom = true
                                    onSendCommand(clean)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeHero(
    apiKeyBlank: Boolean,
    topPadding: Dp,
    bottomPadding: Dp,
    onAnalyzeScreen: () -> Unit,
    onStartLive: () -> Unit,
    onOpenAgent: () -> Unit,
    onOpenModels: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 4..11 -> "Good morning."
            in 12..16 -> "Good afternoon."
            else -> "Good evening."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = topPadding + 44.dp,
                bottom = bottomPadding + 28.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
        ) {
            Icon(
                imageVector = UmbraixIcons.Spark,
                contentDescription = null,
                tint = chrome.textPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.3).sp
                ),
                color = chrome.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "What should we do today?",
                style = MaterialTheme.typography.bodyLarge,
                color = chrome.textSecondary,
                textAlign = TextAlign.Center
            )
        }

        if (apiKeyBlank) {
            GroupedCard {
                GroupedRow(
                    title = "Connect Gemini API key",
                    subtitle = "Stored locally & encrypted",
                    leadingIcon = UmbraixIcons.Key,
                    leadingTint = chrome.accent,
                    showChevron = true,
                    onClick = onOpenModels
                )
            }
        }

        GroupedCard {
            GroupedRow(
                title = "Analyze my screen",
                subtitle = "Inspect current app",
                leadingIcon = UmbraixIcons.Monitor,
                showChevron = true,
                onClick = onAnalyzeScreen
            )
            GroupedDivider(startInset = 50.dp)
            GroupedRow(
                title = "Start live voice",
                subtitle = "Hands-free conversation",
                leadingIcon = UmbraixIcons.Waveform,
                showChevron = true,
                onClick = onStartLive
            )
            GroupedDivider(startInset = 50.dp)
            GroupedRow(
                title = "Run an automation",
                subtitle = "Multi-step phone task",
                leadingIcon = UmbraixIcons.Bolt,
                showChevron = true,
                onClick = onOpenAgent
            )
            GroupedDivider(startInset = 50.dp)
            GroupedRow(
                title = "Models & API key",
                subtitle = "Configure AI Studio",
                leadingIcon = UmbraixIcons.Sliders,
                showChevron = true,
                onClick = onOpenModels
            )
        }
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    isStreamingThis: Boolean,
    isLastAssistant: Boolean,
    isSpeakingThis: Boolean,
    modelDisplayName: String,
    onCopiedMessage: ((String) -> Unit)?,
    onRetry: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenPhases: () -> Unit,
    onToggleSpeak: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    if (message.isUser) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val maxBubbleWidth = maxWidth * 0.84f
            val bubbleFill = if (chrome.isDark) chrome.cardElevated else Color(0xFFF2F3F6)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = 20.dp,
                        bottomEnd = 6.dp
                    ),
                    color = bubbleFill,
                    border = BorderStroke(1.dp, chrome.divider),
                    modifier = Modifier.widthIn(max = maxBubbleWidth)
                ) {
                    SelectionContainer {
                        Row(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (message.viaVoice) {
                                Icon(
                                    imageVector = UmbraixIcons.Waveform,
                                    contentDescription = "Voice message",
                                    tint = chrome.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            val displayBubbleText = remember(message.text, message.viaVoice) {
                                if (!message.viaVoice) message.text else {
                                    val m = Regex("^Voice message \\((\\d+s)\\)$").matchEntire(message.text.trim())
                                    if (m != null) "Voice · ${m.groupValues[1]}" else message.text
                                }
                            }
                            Text(
                                text = displayBubbleText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = chrome.textPrimary
                            )
                        }
                    }
                }
            }
        }
    } else {
        val isGuardMessage = remember(message.modelUsed, message.isError) {
            val m = message.modelUsed.orEmpty().lowercase(Locale.ROOT)
            "guard" in m || "safety" in m || "shield" in m
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quiet metadata header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = if (isGuardMessage) UmbraixIcons.Shield else UmbraixIcons.Spark,
                    contentDescription = null,
                    tint = when {
                        message.isError -> chrome.errorText
                        isGuardMessage -> chrome.warning
                        else -> chrome.textSecondary
                    },
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = modelDisplayName,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = chrome.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                message.latencyMs?.let { ms ->
                    Text(
                        text = formatLatency(ms),
                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                        color = chrome.textSecondary.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
                if (isStreamingThis) {
                    StreamingPulseDot(color = chrome.accent)
                }
            }

            // Body content
            when {
                isStreamingThis && message.text.isEmpty() -> {
                    Text(
                        text = "Thinking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = chrome.textSecondary
                    )
                }
                message.isError -> {
                    SoftErrorCard(
                        text = message.text,
                        showModelsAction = shouldShowModelsAction(message.text),
                        showControlAction = shouldShowControlAction(message.text),
                        onRetry = onRetry,
                        onOpenModels = onOpenModels,
                        onOpenPhases = onOpenPhases
                    )
                }
                else -> {
                    MarkdownText(
                        markdown = message.text,
                        onCopiedFeedback = onCopiedMessage
                    )
                }
            }

            // Flush left-aligned action bar (only when settled and non-error)
            if (!isStreamingThis && !message.isError && message.text.isNotBlank()) {
                var copied by remember(message.id) { mutableStateOf(false) }
                LaunchedEffect(copied) {
                    if (copied) {
                        delay(1600)
                        copied = false
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.offset(x = (-8).dp)
                ) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                clipboard.setClipEntry(
                                    ClipData.newPlainText("response", message.text).toClipEntry()
                                )
                                copied = true
                                onCopiedMessage?.invoke("Response copied")
                            }
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) UmbraixIcons.Check else UmbraixIcons.Copy,
                            contentDescription = if (copied) "Copied" else "Copy response",
                            tint = if (copied) chrome.accent else chrome.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    if (isLastAssistant) {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Retry,
                                contentDescription = "Retry response",
                                tint = chrome.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleSpeak,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = UmbraixIcons.Speak,
                            contentDescription = if (isSpeakingThis) "Stop speaking" else "Speak response",
                            tint = if (isSpeakingThis) chrome.accent else chrome.textSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    if (message.meta.isNotBlank()) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = message.meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = chrome.textSecondary.copy(alpha = 0.7f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftErrorCard(
    text: String,
    showModelsAction: Boolean,
    showControlAction: Boolean,
    onRetry: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenPhases: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val cleanedText = remember(text) {
        text.replace("**", "").replace("`", "")
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = chrome.errorSoftBg,
        border = BorderStroke(1.dp, chrome.errorBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SelectionContainer {
                Text(
                    text = cleanedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = chrome.errorText
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ErrorActionPill(label = "Retry", onClick = onRetry)
                if (showModelsAction) {
                    ErrorActionPill(label = "Models & Key", onClick = onOpenModels)
                }
                if (showControlAction) {
                    ErrorActionPill(label = "Control", onClick = onOpenPhases)
                }
            }
        }
    }
}

@Composable
private fun ErrorActionPill(
    label: String,
    onClick: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = chrome.card,
        border = BorderStroke(1.dp, chrome.errorBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = chrome.textPrimary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun StreamingPulseDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "streamPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    QuietStatusDot(
        color = color,
        size = 6.dp,
        modifier = Modifier.alpha(alpha)
    )
}

@Composable
private fun ComposerContextStrip(
    uiState: UmbraixUiState,
    onDisableAutoVision: () -> Unit,
    onOpenPhases: () -> Unit,
    onOpenAgentTab: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val showVisionAuto = uiState.visionTelemetry.isCapturing &&
        !uiState.visionTelemetry.isSecureScreenDetected &&
        uiState.autoAttachScreenVision
    val showSecure = uiState.visionTelemetry.isSecureScreenDetected
    val showAutoRunning = uiState.autonomousState.isRunning
    val showLive = uiState.liveSession.connectionState == LiveConnectionState.CONNECTED

    if (!showVisionAuto && !showSecure && !showAutoRunning && !showLive) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showVisionAuto) {
            Surface(
                shape = CircleShape,
                color = chrome.cardElevated,
                border = BorderStroke(1.dp, chrome.divider)
            ) {
                Row(
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onDisableAutoVision)
                        .padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuietStatusDot(color = chrome.success, size = 6.dp)
                    Text(
                        text = "Vision auto",
                        style = MaterialTheme.typography.labelSmall,
                        color = chrome.textPrimary
                    )
                    Icon(
                        imageVector = UmbraixIcons.Close,
                        contentDescription = "Disable auto-attach screen vision",
                        tint = chrome.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        if (showSecure) {
            Surface(
                onClick = onOpenPhases,
                shape = CircleShape,
                color = chrome.cardElevated,
                border = BorderStroke(1.dp, chrome.divider)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Lock,
                        contentDescription = null,
                        tint = chrome.warning,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "FLAG_SECURE paused",
                        style = MaterialTheme.typography.labelSmall,
                        color = chrome.textSecondary
                    )
                }
            }
        }
        if (showLive) {
            Surface(
                onClick = onOpenPhases,
                shape = CircleShape,
                color = chrome.cardElevated,
                border = BorderStroke(1.dp, chrome.divider)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuietStatusDot(color = chrome.success, size = 6.dp)
                    Text(
                        text = "Live voice",
                        style = MaterialTheme.typography.labelSmall,
                        color = chrome.textPrimary
                    )
                }
            }
        }
        if (showAutoRunning) {
            Surface(
                onClick = onOpenAgentTab,
                shape = CircleShape,
                color = chrome.cardElevated,
                border = BorderStroke(1.dp, chrome.divider)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuietStatusDot(color = chrome.accent, size = 6.dp)
                    Text(
                        text = "Auto ${uiState.autonomousState.currentStep}/${uiState.autonomousState.maxSteps}",
                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                        color = chrome.textPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TwoRowComposerCard(
    draftState: TextFieldState,
    isSending: Boolean,
    selectedModelId: String,
    quickModels: List<GeminiModelInfo>,
    visionCapturing: Boolean,
    visionSecure: Boolean,
    onOpenToolsSheet: () -> Unit,
    onSelectChatModel: (GeminiModelInfo) -> Unit,
    onOpenModels: () -> Unit,
    onOpenPhases: () -> Unit,
    onStartVoice: () -> Unit,
    onStopGenerating: () -> Unit,
    onSend: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val hasText = draftState.text.isNotBlank()
    var showModelMenu by remember { mutableStateOf(false) }

    val shortModelLabel = remember(selectedModelId, quickModels) {
        quickModels.firstOrNull { it.id == selectedModelId }
            ?.displayName
            ?.removePrefix("Gemini ")
            ?: selectedModelId.removePrefix("gemini-").take(16)
    }

    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    val gnomeEasing = remember { CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f) }
    val restBorder = if (chrome.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.12f)
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) chrome.accent.copy(alpha = 0.55f) else restBorder,
        animationSpec = tween(durationMillis = 180, easing = gnomeEasing),
        label = "composerBorderColor"
    )
    val surfaceFill = when {
        chrome.isAmoled -> Color(0xFF141418)
        chrome.isDark -> Color(0xFF28282D)
        else -> Color(0xFFFFFFFF)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = surfaceFill,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (chrome.isDark) 0.dp else 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Row 1: Clean multi-line text field
            BasicTextField(
                state = draftState,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = chrome.textPrimary
                ),
                cursorBrush = SolidColor(chrome.accent),
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 5),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                onKeyboardAction = {
                    if (!isSending && draftState.text.isNotBlank()) {
                        focusManager.clearFocus()
                        onSend()
                    }
                },
                decorator = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 26.dp)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draftState.text.isEmpty()) {
                            Text(
                                text = "Ask Umbraix…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = chrome.textSecondary.copy(alpha = 0.85f)
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
                    .semantics { contentDescription = "Message Umbraix" }
                    .onPreviewKeyEvent { event ->
                        if (
                            event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                            !event.isShiftPressed
                        ) {
                            if (!isSending && draftState.text.isNotBlank()) {
                                onSend()
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    }
            )

            // Row 2: Action & model bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onOpenToolsSheet,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Plus,
                        contentDescription = "Quick tools",
                        tint = chrome.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box {
                    Surface(
                        onClick = { showModelMenu = true },
                        shape = CircleShape,
                        color = if (chrome.isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFF0F1F5)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Spark,
                                contentDescription = null,
                                tint = chrome.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = shortModelLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = chrome.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 124.dp)
                            )
                            Icon(
                                imageVector = UmbraixIcons.ChevronDown,
                                contentDescription = null,
                                tint = chrome.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showModelMenu,
                        onDismissRequest = { showModelMenu = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = chrome.cardElevated
                    ) {
                        quickModels.forEach { model ->
                            val selected = model.id == selectedModelId
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = chrome.textPrimary
                                        )
                                        Text(
                                            text = "${model.pricingTier.label} · ${model.speedClass.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = chrome.textSecondary
                                        )
                                    }
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = UmbraixIcons.Check,
                                            contentDescription = "Selected",
                                            tint = chrome.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showModelMenu = false
                                    onSelectChatModel(model)
                                }
                            )
                        }
                        HorizontalDivider(color = chrome.divider)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All models & API key",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = chrome.accent
                                )
                            },
                            onClick = {
                                showModelMenu = false
                                onOpenModels()
                            }
                        )
                    }
                }

                if (visionCapturing || visionSecure) {
                    IconButton(
                        onClick = onOpenPhases,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (visionSecure) UmbraixIcons.Lock else UmbraixIcons.Monitor,
                            contentDescription = if (visionSecure) "Protected screen" else "Screen vision active",
                            tint = if (visionSecure) chrome.warning else chrome.success,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onStartVoice,
                    enabled = !isSending,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Mic,
                        contentDescription = "Record voice message",
                        tint = if (isSending) chrome.textSecondary.copy(alpha = 0.4f) else chrome.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                val actionBg by animateColorAsState(
                    targetValue = when {
                        isSending -> chrome.errorSoftBg
                        hasText -> chrome.accent
                        else -> if (chrome.isDark) chrome.cardElevated else Color(0xFFE5E7EC)
                    },
                    animationSpec = tween(160),
                    label = "sendBg"
                )
                val actionFg by animateColorAsState(
                    targetValue = when {
                        isSending -> chrome.errorText
                        hasText -> chrome.onAccent
                        else -> chrome.textSecondary
                    },
                    animationSpec = tween(160),
                    label = "sendFg"
                )
                val actionCorner by animateDpAsState(
                    targetValue = if (isSending) 11.dp else 19.dp,
                    animationSpec = tween(160, easing = gnomeEasing),
                    label = "sendCorner"
                )

                Box(
                    modifier = Modifier.size(42.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        onClick = {
                            when {
                                isSending -> onStopGenerating()
                                hasText -> {
                                    focusManager.clearFocus()
                                    onSend()
                                }
                            }
                        },
                        enabled = isSending || hasText,
                        shape = RoundedCornerShape(actionCorner),
                        color = actionBg,
                        border = if (isSending) BorderStroke(1.dp, chrome.errorBorder) else null,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isSending) UmbraixIcons.Stop else UmbraixIcons.ArrowUp,
                                contentDescription = if (isSending) "Stop generating" else "Send message",
                                tint = actionFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Zero-recomposition voice recording bar: draws all 24 bars inside a single Canvas
 * from a remembered FloatArray smoothed on the frame clock (no per-bar animateFloatAsState).
 */
@Composable
private fun NativeVoiceCaptureBar(
    waveform: List<Float>,
    elapsedSeconds: Int,
    onCancel: () -> Unit,
    onSendVoice: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val timeLabel = remember(elapsedSeconds) {
        String.format(Locale.US, "%d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
    }

    val barCount = 24
    val latestWaveform by rememberUpdatedState(waveform)
    val smoothedBars = remember { FloatArray(barCount) { 0.08f } }
    val frameTick = remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos {
                val target = latestWaveform
                var changed = false
                for (i in 0 until barCount) {
                    val sample = target.getOrElse(i) { 0.08f }.coerceIn(0.05f, 1f)
                    val next = smoothedBars[i] + (sample - smoothedBars[i]) * 0.28f
                    if (kotlin.math.abs(next - smoothedBars[i]) > 0.002f) {
                        smoothedBars[i] = next
                        changed = true
                    }
                }
                if (changed) {
                    frameTick.intValue++
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (chrome.isDark) chrome.card else Color(0xFFF7F8FA),
        border = BorderStroke(1.dp, chrome.chromeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = UmbraixIcons.Close,
                    contentDescription = "Cancel voice recording",
                    tint = chrome.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            QuietStatusDot(color = chrome.errorText, size = 8.dp)

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                // Read frameTick inside draw phase only -> zero recompositions!
                val ignored = frameTick.intValue
                if (ignored < 0) return@Canvas
                val gap = 3.5.dp.toPx()
                val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2.5.dp.toPx())
                val centerY = size.height / 2f
                val activeColor = chrome.textPrimary
                for (i in 0 until barCount) {
                    val amp = smoothedBars[i].coerceIn(0.06f, 1f)
                    val h = (size.height * (0.16f + amp * 0.84f)).coerceIn(3.dp.toPx(), size.height)
                    val x = i * (barW + gap)
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.35f + amp * 0.65f),
                        topLeft = Offset(x, centerY - h / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            Text(
                text = timeLabel,
                style = MonoNumericStyle,
                color = chrome.textSecondary,
                maxLines = 1
            )

            Surface(
                onClick = onSendVoice,
                shape = CircleShape,
                color = chrome.accent,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = UmbraixIcons.ArrowUp,
                        contentDescription = "Send voice message",
                        tint = chrome.onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun resolveFriendlyModelName(rawModel: String?, lookup: Map<String, String>): String {
    if (rawModel.isNullOrBlank()) return "Umbraix"
    lookup[rawModel]?.let { return it }
    return if (rawModel.startsWith("gemini-")) {
        rawModel.removePrefix("gemini-").split('-').joinToString(" ") { part ->
            part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
        }
    } else {
        rawModel
    }
}

private fun formatLatency(latencyMs: Long): String =
    if (latencyMs >= 1000L) {
        String.format(Locale.US, "%.1f s", latencyMs / 1000.0)
    } else {
        "$latencyMs ms"
    }

private fun shouldShowModelsAction(errorText: String): Boolean {
    val lower = errorText.lowercase(Locale.ROOT)
    return "key" in lower || "auth" in lower || "401" in lower || "403" in lower ||
        "model" in lower || "network" in lower || "unreachable" in lower
}

private fun shouldShowControlAction(errorText: String): Boolean {
    val lower = errorText.lowercase(Locale.ROOT)
    return "vision" in lower || "screen" in lower || "accessibility" in lower ||
        "permission" in lower || "control center" in lower
}
