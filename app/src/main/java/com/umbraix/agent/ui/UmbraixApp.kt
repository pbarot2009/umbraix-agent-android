package com.umbraix.agent.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.umbraix.agent.data.ChatSession
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.live.LiveConnectionState
import com.umbraix.agent.safety.ActionSafetyGate
import com.umbraix.agent.safety.RiskLevel
import com.umbraix.agent.ui.components.FrostedChromeSurface
import com.umbraix.agent.ui.components.GroupedCard
import com.umbraix.agent.ui.components.GroupedDivider
import com.umbraix.agent.ui.components.GroupedRow
import com.umbraix.agent.ui.components.QuietStatusDot
import com.umbraix.agent.ui.components.SegmentedPillBar
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.screens.CommandScreen
import com.umbraix.agent.ui.screens.ModelsScreen
import com.umbraix.agent.ui.screens.PhasesScreen
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import com.umbraix.agent.ui.theme.MonoNumericStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class UmbraixScreen {
    CHAT,
    MODELS,
    PHASES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UmbraixApp(
    viewModel: UmbraixViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onStartInAppVoice: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleScreenVision: () -> Unit,
    onToggleLiveSession: () -> Unit,
    heightSizeClass: WindowHeightSizeClass = WindowHeightSizeClass.Medium,
    externalMessage: String? = null,
    onConsumeExternalMessage: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingSafety by ActionSafetyGate.pendingConfirmation.collectAsStateWithLifecycle()
    val chrome = LocalUmbraixChrome.current
    val density = LocalDensity.current

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()

    var currentScreenName by rememberSaveable { mutableStateOf(UmbraixScreen.CHAT.name) }
    val currentScreen = remember(currentScreenName) {
        runCatching { UmbraixScreen.valueOf(currentScreenName) }.getOrDefault(UmbraixScreen.CHAT)
    }
    val navigateTo: (UmbraixScreen) -> Unit = { target ->
        currentScreenName = target.name
    }

    var selectedPhasesTab by rememberSaveable { mutableIntStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showToolsSheet by rememberSaveable { mutableStateOf(false) }
    var showRenameDialog by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteSessionId by rememberSaveable { mutableStateOf<Long?>(null) }

    var drawerSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var drawerSearchQuery by rememberSaveable { mutableStateOf("") }
    var pinnedExpanded by rememberSaveable { mutableStateOf(true) }
    var recentExpanded by rememberSaveable { mutableStateOf(true) }

    var composerHeightPx by remember { mutableIntStateOf(0) }
    var backProgress by remember { mutableFloatStateOf(0f) }

    val isExpandedWindow = widthSizeClass != WindowWidthSizeClass.Compact
    val isCompactHeight = heightSizeClass == WindowHeightSizeClass.Compact

    // Predictive back for switching sub-screens back to CHAT (drawer uses M3's built-in predictive back)
    PredictiveBackHandler(enabled = !drawerState.isOpen && currentScreen != UmbraixScreen.CHAT) { progressFlow ->
        try {
            progressFlow.collect { event ->
                backProgress = event.progress
            }
            backProgress = 0f
            navigateTo(UmbraixScreen.CHAT)
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    // Surface ViewModel errors cleanly via Snackbar
    LaunchedEffect(uiState.lastErrorMessage) {
        val msg = uiState.lastErrorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg,
            duration = SnackbarDuration.Short
        )
        viewModel.clearLastError()
    }

    // Surface MainActivity permission/vision messages cleanly via Snackbar
    LaunchedEffect(externalMessage) {
        val msg = externalMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg,
            duration = SnackbarDuration.Short
        )
        onConsumeExternalMessage()
    }

    val requestDeleteSession: (Long) -> Unit = { id ->
        pendingDeleteSessionId = id
    }

    val confirmDeleteSession: (Long) -> Unit = { id ->
        pendingDeleteSessionId = null
        val removed = viewModel.deleteSessionWithUndo(id)
        if (removed != null) {
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Deleted \"${removed.title}\"",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Long
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.restoreSession(removed)
                    navigateTo(UmbraixScreen.CHAT)
                }
            }
        }
    }

    val toggleOverlayWithFeedback: () -> Unit = {
        val wasRunning = uiState.overlayRunning
        val ok = viewModel.toggleOverlay()
        scope.launch {
            val msg = when {
                !ok -> "Grant Display over other apps first"
                wasRunning -> "Floating assistant stopped"
                else -> "Floating assistant active"
            }
            snackbarHostState.showSnackbar(msg)
        }
        if (!ok) {
            selectedPhasesTab = 2
            navigateTo(UmbraixScreen.PHASES)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(chrome.canvas)
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            scrimColor = Color.Black.copy(alpha = if (chrome.isDark) 0.56f else 0.30f),
            drawerContent = {
                SessionsDrawerSheet(
                    uiState = uiState,
                    currentScreen = currentScreen,
                    showNavShortcuts = !isExpandedWindow,
                    isCompactHeight = isCompactHeight,
                    searchExpanded = drawerSearchExpanded,
                    searchQuery = drawerSearchQuery,
                    pinnedExpanded = pinnedExpanded,
                    recentExpanded = recentExpanded,
                    drawerWidth = if (isExpandedWindow) 332.dp else 304.dp,
                    onClose = { scope.launch { drawerState.close() } },
                    onNewChat = {
                        viewModel.createNewChat()
                        navigateTo(UmbraixScreen.CHAT)
                        scope.launch { drawerState.close() }
                    },
                    onOpenModels = {
                        navigateTo(UmbraixScreen.MODELS)
                        scope.launch { drawerState.close() }
                    },
                    onOpenControl = {
                        selectedPhasesTab = 0
                        navigateTo(UmbraixScreen.PHASES)
                        scope.launch { drawerState.close() }
                    },
                    onOpenSetup = {
                        selectedPhasesTab = 2
                        navigateTo(UmbraixScreen.PHASES)
                        scope.launch { drawerState.close() }
                    },
                    onSelectSession = { id ->
                        viewModel.selectSession(id)
                        navigateTo(UmbraixScreen.CHAT)
                        scope.launch { drawerState.close() }
                    },
                    onTogglePinSession = { id ->
                        viewModel.selectSession(id)
                        viewModel.togglePinActiveSession()
                    },
                    onRenameSession = { id ->
                        viewModel.selectSession(id)
                        scope.launch { drawerState.close() }
                        showRenameDialog = true
                    },
                    onDeleteSession = requestDeleteSession,
                    onToggleSearch = {
                        drawerSearchExpanded = !drawerSearchExpanded
                        if (!drawerSearchExpanded) drawerSearchQuery = ""
                    },
                    onSearchQueryChange = { drawerSearchQuery = it },
                    onTogglePinnedExpanded = { pinnedExpanded = !pinnedExpanded },
                    onToggleRecentExpanded = { recentExpanded = !recentExpanded },
                    onSetThemeMode = viewModel::setThemeMode
                )
            }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Narrow NavigationRail on Medium/Expanded widths
                if (isExpandedWindow) {
                    NavigationRail(
                        containerColor = chrome.canvas,
                        header = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = UmbraixIcons.MenuLines,
                                    contentDescription = "Open sessions",
                                    tint = chrome.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        val railColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = chrome.textPrimary,
                            selectedTextColor = chrome.textPrimary,
                            unselectedIconColor = chrome.textSecondary,
                            unselectedTextColor = chrome.textSecondary,
                            indicatorColor = if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                        )
                        Spacer(Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = currentScreen == UmbraixScreen.CHAT,
                            onClick = { navigateTo(UmbraixScreen.CHAT) },
                            icon = { Icon(UmbraixIcons.Message, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            label = { Text("Chat", style = MaterialTheme.typography.labelSmall) },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = currentScreen == UmbraixScreen.MODELS,
                            onClick = { navigateTo(UmbraixScreen.MODELS) },
                            icon = { Icon(UmbraixIcons.Sliders, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            label = { Text("Models", style = MaterialTheme.typography.labelSmall) },
                            colors = railColors
                        )
                        NavigationRailItem(
                            selected = currentScreen == UmbraixScreen.PHASES,
                            onClick = { navigateTo(UmbraixScreen.PHASES) },
                            icon = { Icon(UmbraixIcons.Dashboard, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            label = { Text("Control", style = MaterialTheme.typography.labelSmall) },
                            colors = railColors
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .fillMaxHeight()
                            .background(chrome.divider)
                    )
                }

                // Active screen container with gentle predictive-back scale feedback
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val s = 1f - (backProgress * 0.04f)
                            scaleX = s
                            scaleY = s
                            alpha = 1f - (backProgress * 0.14f)
                        }
                ) {
                    val showBottomBar = !isExpandedWindow && currentScreen != UmbraixScreen.CHAT
                    val bottomNavPadding = if (showBottomBar) 66.dp else 0.dp

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Flat GNOME 50 Headerbar for MODELS & PHASES
                        if (currentScreen != UmbraixScreen.CHAT) {
                            FlatHeaderBar(
                                title = if (currentScreen == UmbraixScreen.MODELS) "Models" else "Control",
                                showRefresh = currentScreen == UmbraixScreen.MODELS,
                                isRefreshing = uiState.isFetchingModels,
                                onBack = { navigateTo(UmbraixScreen.CHAT) },
                                onRefresh = { viewModel.fetchModels() }
                            )
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            AnimatedContent(
                                targetState = currentScreen,
                                transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(120)) },
                                label = "mainScreen"
                            ) { screen ->
                                stateHolder.SaveableStateProvider(screen.name) {
                                    when (screen) {
                                        UmbraixScreen.CHAT -> {
                                            val topOverlayPadding = with(density) {
                                                // Match floating chrome pill height + breathing room
                                                58.dp
                                            }
                                            CommandScreen(
                                                uiState = uiState,
                                                onSendCommand = { viewModel.sendCommand(it) },
                                                onStopGenerating = viewModel::stopGenerating,
                                                onStartVoice = onStartInAppVoice,
                                                onCancelVoice = viewModel::cancelInAppVoice,
                                                onSendVoice = viewModel::stopAndSendInAppVoice,
                                                onOpenToolsSheet = { showToolsSheet = true },
                                                onOpenModels = { navigateTo(UmbraixScreen.MODELS) },
                                                onOpenPhases = {
                                                    selectedPhasesTab = 0
                                                    navigateTo(UmbraixScreen.PHASES)
                                                },
                                                onToggleOverlay = toggleOverlayWithFeedback,
                                                onCopiedMessage = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onRetryLastMessage = viewModel::retryLastMessage,
                                                onSpeakMessage = viewModel::speakMessage,
                                                onStopSpeaking = viewModel::stopSpeaking,
                                                onSelectChatModel = viewModel::selectChatModel,
                                                onToggleAutoAttachVision = viewModel::toggleAutoAttachScreenVision,
                                                onStartLive = {
                                                    onToggleLiveSession()
                                                },
                                                onOpenAgentTab = {
                                                    selectedPhasesTab = 1
                                                    navigateTo(UmbraixScreen.PHASES)
                                                },
                                                onComposerHeightChanged = { composerHeightPx = it },
                                                topBarPadding = topOverlayPadding,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .statusBarsPadding()
                                            )
                                        }
                                        UmbraixScreen.MODELS -> ModelsScreen(
                                            uiState = uiState,
                                            onApiKeyChange = viewModel::updateApiKey,
                                            onFetchModels = viewModel::fetchModels,
                                            onFilterChange = viewModel::setFilter,
                                            onSearchChange = viewModel::setSearchQuery,
                                            onSelectModel = { model ->
                                                viewModel.selectModel(model)
                                                scope.launch {
                                                    val res = snackbarHostState.showSnackbar(
                                                        message = "Selected ${model.displayName}",
                                                        actionLabel = "Open Chat",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (res == SnackbarResult.ActionPerformed) {
                                                        navigateTo(UmbraixScreen.CHAT)
                                                    }
                                                }
                                            },
                                            onSelectChatModel = { model ->
                                                viewModel.selectChatModel(model)
                                                scope.launch {
                                                    val res = snackbarHostState.showSnackbar(
                                                        message = "Active Chat: ${model.displayName}",
                                                        actionLabel = "Open Chat",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (res == SnackbarResult.ActionPerformed) {
                                                        navigateTo(UmbraixScreen.CHAT)
                                                    }
                                                }
                                            },
                                            onSelectLiveModel = { model ->
                                                viewModel.selectLiveModel(model)
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        message = "Active Live: ${model.displayName}",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                }
                                            },
                                            onFeedback = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            bottomBarPadding = if (isExpandedWindow) 0.dp else bottomNavPadding
                                        )
                                        UmbraixScreen.PHASES -> PhasesScreen(
                                            uiState = uiState,
                                            onToggleOverlay = toggleOverlayWithFeedback,
                                            onSetEdgeGlow = viewModel::setEdgeGlowEnabled,
                                            onSetEdgeGlowIntensity = viewModel::setEdgeGlowIntensity,
                                            onSetAutonomousMaxSteps = viewModel::setAutonomousMaxSteps,
                                            onSetVisionJpegQuality = viewModel::setVisionJpegQuality,
                                            onSetAutostartConfirmed = viewModel::setAutostartConfirmed,
                                            onSetThemeMode = viewModel::setThemeMode,
                                            onSetDynamicColor = viewModel::setUseDynamicColor,
                                            onRequestNotificationPermission = onRequestNotificationPermission,
                                            onInspectUiTree = viewModel::inspectUiTree,
                                            onRunTestAction = viewModel::runTestAction,
                                            onToggleScreenVision = onToggleScreenVision,
                                            onStartAutonomousGoal = viewModel::startAutonomousGoal,
                                            onStopAutonomousGoal = viewModel::stopAutonomousGoal,
                                            onToggleLiveSession = onToggleLiveSession,
                                            onToggleLiveMute = viewModel::toggleLiveMute,
                                            onSelectLiveVoice = viewModel::setLiveVoice,
                                            onToggleAutoAttachVision = viewModel::toggleAutoAttachScreenVision,
                                            onClearLiveTranscript = viewModel::clearLiveTranscript,
                                            onAddMemory = viewModel::addMemory,
                                            onUpdateMemory = viewModel::updateMemory,
                                            onDeleteMemory = viewModel::deleteMemory,
                                            onClearMemories = viewModel::clearMemories,
                                            onOpenModels = { navigateTo(UmbraixScreen.MODELS) },
                                            onTestVisionSee = {
                                                navigateTo(UmbraixScreen.CHAT)
                                                viewModel.sendCommand("/see What is currently visible on my screen?")
                                            },
                                            selectedTab = selectedPhasesTab,
                                            onTabSelected = { selectedPhasesTab = it },
                                            onFeedback = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            bottomBarPadding = if (isExpandedWindow) 0.dp else bottomNavPadding
                                        )
                                    }
                                }
                            }

                            // Floating Minimal Top Bar on CHAT
                            if (currentScreen == UmbraixScreen.CHAT) {
                                FloatingChatTopBar(
                                    title = uiState.activeSession?.title ?: "New chat",
                                    overlayRunning = uiState.overlayRunning,
                                    speakRepliesEnabled = uiState.speakRepliesEnabled,
                                    activePinned = uiState.activeSession?.pinned == true,
                                    showOverflowMenu = showOverflowMenu,
                                    showMenuButton = !isExpandedWindow,
                                    onOpenMenu = { scope.launch { drawerState.open() } },
                                    onToggleOverlay = toggleOverlayWithFeedback,
                                    onToggleOverflow = { showOverflowMenu = it },
                                    onToggleSpeakReplies = {
                                        viewModel.toggleSpeakReplies()
                                        showOverflowMenu = false
                                    },
                                    onTogglePin = {
                                        viewModel.togglePinActiveSession()
                                        showOverflowMenu = false
                                    },
                                    onRename = {
                                        showOverflowMenu = false
                                        showRenameDialog = true
                                    },
                                    onDelete = {
                                        showOverflowMenu = false
                                        requestDeleteSession(uiState.activeSessionId)
                                    },
                                    modifier = Modifier.align(Alignment.TopCenter)
                                )
                            }
                        }

                        // Minimal 3-Tab Bottom Navigation Bar on MODELS & PHASES (compact only)
                        if (showBottomBar) {
                            MinimalBottomBar(
                                currentScreen = currentScreen,
                                onSelect = { navigateTo(it) }
                            )
                        }
                    }
                }
            }
        }

        // SnackbarHost sits ABOVE the drawer scrim so Undo delete is always visible
        val snackbarBottomPad = when {
            drawerState.isOpen -> 16.dp
            currentScreen == UmbraixScreen.CHAT -> {
                val measuredDp = with(density) { composerHeightPx.toDp() }
                if (composerHeightPx > 0) measuredDp + 10.dp else 116.dp
            }
            !isExpandedWindow -> 74.dp
            else -> 16.dp
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 14.dp, end = 14.dp, bottom = snackbarBottomPad)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(14.dp),
                containerColor = chrome.cardElevated,
                contentColor = chrome.textPrimary,
                actionColor = chrome.accent
            )
        }
    }

    // Quick Tools Bottom Sheet (grouped GNOME 50 list rows — zero horizontal clipping)
    if (showToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsSheet = false },
            containerColor = chrome.cardElevated,
            shape = BottomSheetDefaults.ExpandedShape,
            dragHandle = { BottomSheetDefaults.DragHandle(color = chrome.divider) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Quick Tools",
                    style = MaterialTheme.typography.titleMedium,
                    color = chrome.textPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                GroupedCard {
                    GroupedRow(
                        title = "Voice message",
                        subtitle = "Record and send spoken prompt",
                        leadingIcon = UmbraixIcons.Mic,
                        showChevron = true,
                        onClick = {
                            showToolsSheet = false
                            onStartInAppVoice()
                        }
                    )
                    GroupedDivider(startInset = 50.dp)
                    val liveOn = uiState.liveSession.connectionState == LiveConnectionState.CONNECTED ||
                        uiState.liveSession.connectionState == LiveConnectionState.CONNECTING
                    GroupedRow(
                        title = if (liveOn) "End live session" else "Live voice session",
                        subtitle = "Real-time bidirectional voice",
                        leadingIcon = UmbraixIcons.Waveform,
                        leadingTint = if (liveOn) chrome.success else chrome.textSecondary,
                        showChevron = true,
                        onClick = {
                            showToolsSheet = false
                            onToggleLiveSession()
                        }
                    )
                    GroupedDivider(startInset = 50.dp)
                    val visionOn = uiState.visionTelemetry.isCapturing
                    GroupedRow(
                        title = if (visionOn) "Stop screen vision" else "Screen vision",
                        subtitle = if (visionOn) "1 FPS capture active" else "Share screen context safely",
                        leadingIcon = UmbraixIcons.Monitor,
                        leadingTint = if (visionOn) chrome.success else chrome.textSecondary,
                        showChevron = true,
                        onClick = {
                            showToolsSheet = false
                            onToggleScreenVision()
                        }
                    )
                    GroupedDivider(startInset = 50.dp)
                    GroupedRow(
                        title = if (uiState.overlayRunning) "Stop floating assistant" else "Floating assistant",
                        subtitle = "Corner overlay pill above apps",
                        leadingIcon = UmbraixIcons.Layers,
                        leadingTint = if (uiState.overlayRunning) chrome.success else chrome.textSecondary,
                        showChevron = true,
                        onClick = {
                            showToolsSheet = false
                            toggleOverlayWithFeedback()
                        }
                    )
                }

                GroupedCard {
                    GroupedRow(
                        title = "Models & API key",
                        subtitle = "Configure Gemini Studio models",
                        leadingIcon = UmbraixIcons.Sliders,
                        showChevron = true,
                        onClick = {
                            showToolsSheet = false
                            navigateTo(UmbraixScreen.MODELS)
                        }
                    )
                    GroupedDivider(startInset = 50.dp)
                    GroupedRow(
                        title = "Control & Setup",
                        subtitle = "Live, Agent loop, theme & permissions",
                        leadingIcon = UmbraixIcons.Dashboard,
                        showChevron = true,
                        onClick = {
                            showToolsSheet = false
                            selectedPhasesTab = 0
                            navigateTo(UmbraixScreen.PHASES)
                        }
                    )
                }
            }
        }
    }

    // Rename Dialog with blank validation, live char counter, auto-focus, and IME Done
    if (showRenameDialog) {
        val initialTitle = uiState.activeSession?.title.orEmpty().take(48)
        val renameState = rememberTextFieldState(initialText = initialTitle)
        val focusRequester = remember { FocusRequester() }
        val rawText = renameState.text.toString()
        val trimmed = rawText.trim()
        val charCount = rawText.length
        val isValid = trimmed.isNotEmpty() && charCount <= 48

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        val submitRename: () -> Unit = {
            if (isValid) {
                viewModel.renameActiveSession(trimmed.take(48))
                showRenameDialog = false
            }
        }

        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = chrome.cardElevated,
            title = { Text("Rename chat", color = chrome.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        state = renameState,
                        label = { Text("Chat title") },
                        isError = rawText.isNotEmpty() && !isValid,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        onKeyboardAction = { submitRename() },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = chrome.accent,
                            unfocusedBorderColor = chrome.divider,
                            errorBorderColor = chrome.errorBorder,
                            focusedLabelColor = chrome.accent,
                            unfocusedLabelColor = chrome.textSecondary,
                            cursorColor = chrome.accent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                rawText.isNotEmpty() && trimmed.isEmpty() -> "Title cannot be blank"
                                charCount > 48 -> "Maximum 48 characters"
                                else -> ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = chrome.errorText
                        )
                        Text(
                            text = "$charCount/48",
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = if (charCount > 48) chrome.errorText else chrome.textSecondary
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = submitRename,
                    enabled = isValid,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = chrome.accent,
                        contentColor = chrome.onAccent
                    )
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel", color = chrome.textSecondary)
                }
            }
        )
    }

    // Delete Chat Confirmation AlertDialog
    pendingDeleteSessionId?.let { targetId ->
        val targetTitle = uiState.sessions.firstOrNull { it.id == targetId }?.title ?: "this chat"
        AlertDialog(
            onDismissRequest = { pendingDeleteSessionId = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = chrome.cardElevated,
            title = { Text("Delete chat?", color = chrome.textPrimary) },
            text = {
                Text(
                    text = "Remove \"$targetTitle\" from your history? You can undo right after.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = chrome.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDeleteSession(targetId) }) {
                    Text("Delete", color = chrome.errorText)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSessionId = null }) {
                    Text("Cancel", color = chrome.textSecondary)
                }
            }
        )
    }

    // Safety Confirmation Dialog (non-dismissible on outside tap, scrollable body)
    pendingSafety?.let { req ->
        val isCritical = req.riskLevel == RiskLevel.CRITICAL
        AlertDialog(
            onDismissRequest = { ActionSafetyGate.resolve(false) },
            properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = true),
            shape = RoundedCornerShape(20.dp),
            containerColor = chrome.cardElevated,
            icon = {
                Icon(
                    imageVector = UmbraixIcons.Shield,
                    contentDescription = null,
                    tint = if (isCritical) chrome.errorText else chrome.warning,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = {
                Text(
                    text = if (isCritical) "Confirm Critical Action" else "Approve Sensitive Action",
                    color = chrome.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isCritical) chrome.errorSoftBg else chrome.warning.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (isCritical) chrome.errorBorder else chrome.warning.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = "${req.riskLevel.label} · ${req.toolName}",
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = if (isCritical) chrome.errorText else chrome.warning,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = req.summary,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = chrome.textPrimary
                    )
                    Text(
                        text = req.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = chrome.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { ActionSafetyGate.resolve(true) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCritical) chrome.errorSoftBg else chrome.accent,
                        contentColor = if (isCritical) chrome.errorText else chrome.onAccent
                    )
                ) {
                    Text(if (isCritical) "Approve Action" else "Approve")
                }
            },
            dismissButton = {
                TextButton(onClick = { ActionSafetyGate.resolve(false) }) {
                    Text("Deny", color = chrome.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun FloatingChatTopBar(
    title: String,
    overlayRunning: Boolean,
    speakRepliesEnabled: Boolean,
    activePinned: Boolean,
    showOverflowMenu: Boolean,
    showMenuButton: Boolean,
    onOpenMenu: () -> Unit,
    onToggleOverlay: () -> Unit,
    onToggleOverflow: (Boolean) -> Unit,
    onToggleSpeakReplies: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to chrome.chatCanvas.copy(alpha = 0.85f),
                    0.75f to chrome.chatCanvas.copy(alpha = 0.35f),
                    1.0f to Color.Transparent
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showMenuButton) {
                Box(
                    modifier = Modifier.size(44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    FrostedChromeSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenMenu)
                            .semantics { contentDescription = "Open sessions" }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = UmbraixIcons.MenuLines,
                                contentDescription = null,
                                tint = chrome.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.width(4.dp))
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = chrome.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Right joined pill group: [Overlay toggle with live dot | ⋮ overflow]
            Box {
                FrostedChromeSurface(shape = CircleShape) {
                    Row(
                        modifier = Modifier.height(40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 42.dp, height = 40.dp)
                                .clickable(role = Role.Button, onClick = onToggleOverlay)
                                .semantics {
                                    contentDescription = if (overlayRunning) {
                                        "Stop floating assistant"
                                    } else {
                                        "Start floating assistant"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Layers,
                                contentDescription = null,
                                tint = if (overlayRunning) chrome.textPrimary else chrome.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            if (overlayRunning) {
                                QuietStatusDot(
                                    color = chrome.success,
                                    size = 6.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(0.8.dp)
                                .height(18.dp)
                                .background(chrome.divider)
                        )

                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 40.dp)
                                .clickable(role = Role.Button) { onToggleOverflow(true) }
                                .semantics { contentDescription = "More options" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.MoreVert,
                                contentDescription = null,
                                tint = chrome.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onToggleOverflow(false) },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = chrome.cardElevated
                ) {
                    DropdownMenuItem(
                        text = { Text(if (speakRepliesEnabled) "Mute spoken replies" else "Speak replies aloud") },
                        leadingIcon = { Icon(UmbraixIcons.Speak, null, modifier = Modifier.size(18.dp)) },
                        onClick = onToggleSpeakReplies
                    )
                    DropdownMenuItem(
                        text = { Text(if (activePinned) "Unpin chat" else "Pin chat") },
                        leadingIcon = { Icon(UmbraixIcons.Pin, null, modifier = Modifier.size(18.dp)) },
                        onClick = onTogglePin
                    )
                    DropdownMenuItem(
                        text = { Text("Rename chat") },
                        leadingIcon = { Icon(UmbraixIcons.Edit, null, modifier = Modifier.size(18.dp)) },
                        onClick = onRename
                    )
                    HorizontalDivider(color = chrome.divider)
                    DropdownMenuItem(
                        text = { Text("Delete chat", color = chrome.errorText) },
                        leadingIcon = {
                            Icon(
                                UmbraixIcons.Trash,
                                null,
                                tint = chrome.errorText,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = onDelete
                    )
                }
            }
        }
    }
}

@Composable
private fun FlatHeaderBar(
    title: String,
    showRefresh: Boolean,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(chrome.canvas)
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(44.dp)
            ) {
                Icon(
                    imageVector = UmbraixIcons.Back,
                    contentDescription = "Back to chat",
                    tint = chrome.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = chrome.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center)
            )

            if (showRefresh) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(44.dp)
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            color = chrome.textSecondary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(17.dp)
                        )
                    } else {
                        Icon(
                            imageVector = UmbraixIcons.Refresh,
                            contentDescription = "Refresh models",
                            tint = chrome.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.8.dp, color = chrome.divider)
    }
}

@Composable
private fun MinimalBottomBar(
    currentScreen: UmbraixScreen,
    onSelect: (UmbraixScreen) -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(chrome.canvas)
    ) {
        HorizontalDivider(thickness = 0.8.dp, color = chrome.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(62.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavTab(
                label = "Chat",
                icon = UmbraixIcons.Message,
                selected = currentScreen == UmbraixScreen.CHAT,
                onClick = { onSelect(UmbraixScreen.CHAT) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTab(
                label = "Models",
                icon = UmbraixIcons.Sliders,
                selected = currentScreen == UmbraixScreen.MODELS,
                onClick = { onSelect(UmbraixScreen.MODELS) },
                modifier = Modifier.weight(1f)
            )
            BottomNavTab(
                label = "Control",
                icon = UmbraixIcons.Dashboard,
                selected = currentScreen == UmbraixScreen.PHASES,
                onClick = { onSelect(UmbraixScreen.PHASES) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomNavTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chrome = LocalUmbraixChrome.current
    val pillBg = if (selected) {
        if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
    } else {
        Color.Transparent
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(pillBg)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) chrome.textPrimary else chrome.textSecondary,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) chrome.textPrimary else chrome.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun SessionsDrawerSheet(
    uiState: UmbraixUiState,
    currentScreen: UmbraixScreen,
    showNavShortcuts: Boolean,
    isCompactHeight: Boolean,
    searchExpanded: Boolean,
    searchQuery: String,
    pinnedExpanded: Boolean,
    recentExpanded: Boolean,
    drawerWidth: androidx.compose.ui.unit.Dp,
    onClose: () -> Unit,
    onNewChat: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenControl: () -> Unit,
    onOpenSetup: () -> Unit,
    onSelectSession: (Long) -> Unit,
    onTogglePinSession: (Long) -> Unit,
    onRenameSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onTogglePinnedExpanded: () -> Unit,
    onToggleRecentExpanded: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val searchState = rememberTextFieldState(initialText = searchQuery)

    val latestSearchQuery by rememberUpdatedState(searchQuery)
    val latestOnSearchQueryChange by rememberUpdatedState(onSearchQueryChange)

    LaunchedEffect(searchExpanded) {
        if (!searchExpanded && searchState.text.isNotEmpty()) {
            searchState.clearText()
        }
    }
    LaunchedEffect(searchState) {
        snapshotFlow { searchState.text.toString() }
            .collect { q ->
                if (q != latestSearchQuery) {
                    latestOnSearchQueryChange(q)
                }
            }
    }

    val filteredSessions = remember(uiState.sortedSessions, searchQuery) {
        if (searchQuery.isBlank()) {
            uiState.sortedSessions
        } else {
            val q = searchQuery.trim().lowercase()
            uiState.sortedSessions.filter { it.title.lowercase().contains(q) }
        }
    }
    val pinnedSessions = remember(filteredSessions) { filteredSessions.filter { it.pinned } }
    val recentSessions = remember(filteredSessions) { filteredSessions.filterNot { it.pinned } }

    ModalDrawerSheet(
        drawerContainerColor = chrome.canvas,
        drawerTonalElevation = 0.dp,
        modifier = Modifier.width(drawerWidth)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp, top = if (isCompactHeight) 6.dp else 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Spark,
                        contentDescription = null,
                        tint = chrome.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Umbraix",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = chrome.textPrimary
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Close,
                        contentDescription = "Close sessions",
                        tint = chrome.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Single scrollable list so landscape/split-screen never collapses
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (showNavShortcuts) {
                    item(key = "nav_shortcuts") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            DrawerShortcutRow(
                                icon = UmbraixIcons.Sliders,
                                label = "Models",
                                selected = currentScreen == UmbraixScreen.MODELS,
                                onClick = onOpenModels
                            )
                            DrawerShortcutRow(
                                icon = UmbraixIcons.Dashboard,
                                label = "Control",
                                selected = currentScreen == UmbraixScreen.PHASES,
                                badgeDotColor = if (uiState.overlayRunning) chrome.success else null,
                                onClick = onOpenControl
                            )
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = chrome.divider,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (pinnedSessions.isNotEmpty()) {
                    item(key = "pinned_header") {
                        CollapsibleSectionHeader(
                            icon = UmbraixIcons.Pin,
                            label = "Pinned",
                            count = pinnedSessions.size,
                            expanded = pinnedExpanded,
                            onClick = onTogglePinnedExpanded
                        )
                    }
                    if (pinnedExpanded) {
                        items(pinnedSessions, key = { "pin_${it.id}" }) { session ->
                            SessionDrawerRow(
                                session = session,
                                isActive = currentScreen == UmbraixScreen.CHAT && session.id == uiState.activeSessionId,
                                isRunning = uiState.isSending && session.id == uiState.activeSessionId,
                                canDelete = uiState.sessions.size > 1,
                                onClick = { onSelectSession(session.id) },
                                onTogglePin = { onTogglePinSession(session.id) },
                                onRename = { onRenameSession(session.id) },
                                onDelete = { onDeleteSession(session.id) }
                            )
                        }
                    }
                }

                item(key = "recent_header") {
                    CollapsibleSectionHeader(
                        icon = UmbraixIcons.Message,
                        label = "Recent",
                        count = recentSessions.size,
                        expanded = recentExpanded,
                        onClick = onToggleRecentExpanded
                    )
                }

                if (recentExpanded) {
                    if (recentSessions.isEmpty()) {
                        item(key = "no_recent") {
                            Text(
                                text = if (searchQuery.isNotBlank()) "No matching chats" else "No recent chats",
                                style = MaterialTheme.typography.bodySmall,
                                color = chrome.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        items(recentSessions, key = { "rec_${it.id}" }) { session ->
                            SessionDrawerRow(
                                session = session,
                                isActive = currentScreen == UmbraixScreen.CHAT && session.id == uiState.activeSessionId,
                                isRunning = uiState.isSending && session.id == uiState.activeSessionId,
                                canDelete = uiState.sessions.size > 1,
                                onClick = { onSelectSession(session.id) },
                                onTogglePin = { onTogglePinSession(session.id) },
                                onRename = { onRenameSession(session.id) },
                                onDelete = { onDeleteSession(session.id) }
                            )
                        }
                    }
                }
            }

            // Bottom drawer controls: Search field + [+ New chat | Search] + ThemeMode + Settings footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = searchExpanded) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = chrome.card,
                        border = BorderStroke(1.dp, chrome.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 40.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Search,
                                contentDescription = null,
                                tint = chrome.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            BasicTextField(
                                state = searchState,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = chrome.textPrimary),
                                cursorBrush = SolidColor(chrome.accent),
                                lineLimits = TextFieldLineLimits.SingleLine,
                                decorator = { inner ->
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (searchState.text.isEmpty()) {
                                            Text(
                                                text = "Filter chats…",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = chrome.textSecondary
                                            )
                                        }
                                        inner()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            if (searchState.text.isNotEmpty()) {
                                Icon(
                                    imageVector = UmbraixIcons.Close,
                                    contentDescription = "Clear filter",
                                    tint = chrome.textSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            searchState.clearText()
                                            onSearchQueryChange("")
                                        }
                                )
                            }
                        }
                    }
                }

                // Floating + New chat pill + circular Search button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onNewChat,
                        shape = CircleShape,
                        color = chrome.card,
                        border = BorderStroke(1.dp, chrome.chromeBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Plus,
                                contentDescription = null,
                                tint = chrome.textPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "New chat",
                                style = MaterialTheme.typography.labelLarge,
                                color = chrome.textPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleSearch,
                        shape = CircleShape,
                        color = if (searchExpanded) {
                            if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                        } else {
                            chrome.card
                        },
                        border = BorderStroke(1.dp, chrome.chromeBorder),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (searchExpanded) UmbraixIcons.Close else UmbraixIcons.Search,
                                contentDescription = if (searchExpanded) "Close search" else "Search chats",
                                tint = chrome.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Compact ThemeMode selector (no Role conflict or Clip overflow)
                val modes = ThemeMode.entries
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    SegmentedPillBar(
                        items = modes.map { it.shortLabel },
                        selectedIndex = modes.indexOf(uiState.themeMode).coerceAtLeast(0),
                        onSelect = { idx -> onSetThemeMode(modes[idx]) }
                    )
                }

                HorizontalDivider(thickness = 0.8.dp, color = chrome.divider)

                // Footer row: Settings icon navigates straight to PHASES tab 2 (Setup)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onOpenSetup)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "U",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = chrome.textPrimary
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Umbraix Personal",
                                style = MaterialTheme.typography.labelLarge,
                                color = chrome.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (uiState.apiKey.isBlank()) "API key needed" else "Local · Encrypted",
                                style = MaterialTheme.typography.labelSmall,
                                color = chrome.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    Icon(
                        imageVector = UmbraixIcons.Settings,
                        contentDescription = "Setup and settings",
                        tint = chrome.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerShortcutRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badgeDotColor: Color? = null,
    onClick: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                } else {
                    Color.Transparent
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) chrome.textPrimary else chrome.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = chrome.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (badgeDotColor != null) {
            QuietStatusDot(color = badgeDotColor, size = 7.dp)
        }
    }
}

@Composable
private fun CollapsibleSectionHeader(
    icon: ImageVector,
    label: String,
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = chrome.textSecondary,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp
            ),
            color = chrome.textSecondary
        )
        Text(
            text = "$count",
            style = MonoNumericStyle.copy(fontSize = 11.sp),
            color = chrome.textSecondary.copy(alpha = 0.65f)
        )
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = if (expanded) UmbraixIcons.ChevronDown else UmbraixIcons.ChevronRight,
            contentDescription = if (expanded) "Collapse $label" else "Expand $label",
            tint = chrome.textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun SessionDrawerRow(
    session: ChatSession,
    isActive: Boolean,
    isRunning: Boolean,
    canDelete: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    var menuOpen by remember { mutableStateOf(false) }
    val relativeTime = remember(session.updatedAt) { formatRelativeTime(session.updatedAt) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isActive) {
                    if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                } else {
                    Color.Transparent
                }
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isActive || isRunning) {
            QuietStatusDot(color = chrome.accent, size = 6.dp)
        }
        Text(
            text = session.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
            ),
            color = chrome.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = relativeTime,
            style = MonoNumericStyle.copy(fontSize = 11.sp),
            color = chrome.textSecondary.copy(alpha = 0.75f),
            maxLines = 1
        )
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = UmbraixIcons.MoreVert,
                    contentDescription = "Session options",
                    tint = chrome.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = RoundedCornerShape(14.dp),
                containerColor = chrome.cardElevated
            ) {
                DropdownMenuItem(
                    text = { Text(if (session.pinned) "Unpin" else "Pin") },
                    leadingIcon = { Icon(UmbraixIcons.Pin, null, modifier = Modifier.size(16.dp)) },
                    onClick = {
                        menuOpen = false
                        onTogglePin()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(UmbraixIcons.Edit, null, modifier = Modifier.size(16.dp)) },
                    onClick = {
                        menuOpen = false
                        onRename()
                    }
                )
                if (canDelete) {
                    HorizontalDivider(color = chrome.divider)
                    DropdownMenuItem(
                        text = { Text("Delete", color = chrome.errorText) },
                        leadingIcon = {
                            Icon(
                                UmbraixIcons.Trash,
                                null,
                                tint = chrome.errorText,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

private fun formatRelativeTime(timestampMs: Long): String {
    val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    val days = hours / 24L
    return when {
        mins < 1L -> "now"
        mins < 60L -> "${mins}m"
        hours < 24L -> "${hours}h"
        days < 30L -> "${days}d"
        else -> "${days / 30L}mo"
    }
}
