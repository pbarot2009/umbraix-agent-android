package com.umbraix.agent.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.umbraix.agent.data.GeminiModelInfo
import com.umbraix.agent.data.PricingTier
import com.umbraix.agent.data.SpeedClass
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.screens.CommandScreen
import com.umbraix.agent.ui.screens.ModelsScreen
import com.umbraix.agent.ui.screens.PhasesScreen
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
    onStartVoiceRecognition: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var currentScreen by remember { mutableStateOf(UmbraixScreen.CHAT) }
    var showModelMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }

    val quickModels = remember(uiState.quickChatModels) {
        uiState.quickChatModels.ifEmpty {
            listOf(
                GeminiModelInfo(
                    id = "gemini-2.5-flash",
                    displayName = "Gemini 2.5 Flash",
                    description = "Fast everyday chat",
                    inputTokenLimit = 1048576,
                    outputTokenLimit = 65536,
                    supportsGenerateContent = true,
                    supportsLiveBidi = false,
                    pricingTier = PricingTier.FREE_AND_PAID,
                    speedClass = SpeedClass.ULTRA_FAST
                ),
                GeminiModelInfo(
                    id = "gemini-2.5-flash-lite",
                    displayName = "Gemini 2.5 Flash-Lite",
                    description = "Ultra-fast low latency",
                    inputTokenLimit = 1048576,
                    outputTokenLimit = 65536,
                    supportsGenerateContent = true,
                    supportsLiveBidi = false,
                    pricingTier = PricingTier.FREE_AND_PAID,
                    speedClass = SpeedClass.ULTRA_FAST
                ),
                GeminiModelInfo(
                    id = "gemini-2.5-pro",
                    displayName = "Gemini 2.5 Pro",
                    description = "Deep reasoning & coding",
                    inputTokenLimit = 1048576,
                    outputTokenLimit = 65536,
                    supportsGenerateContent = true,
                    supportsLiveBidi = false,
                    pricingTier = PricingTier.FREE_AND_PAID,
                    speedClass = SpeedClass.REASONING
                )
            )
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(if (widthSizeClass == WindowWidthSizeClass.Compact) 308.dp else 340.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    // Brand header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = UmbraixIcons.Spark,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Umbraix Agent",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Phase 3 • M3 Expressive",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { scope.launch { drawerState.close() } }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close drawer")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    NavigationDrawerItem(
                        label = { Text("New chat") },
                        icon = { Icon(UmbraixIcons.NewChat, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        selected = currentScreen == UmbraixScreen.CHAT && uiState.messages.isEmpty(),
                        onClick = {
                            viewModel.createNewChat()
                            currentScreen = UmbraixScreen.CHAT
                            scope.launch { drawerState.close() }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        )
                    )
                    NavigationDrawerItem(
                        label = { Text("BYOK Models & Key") },
                        icon = { Icon(UmbraixIcons.Tune, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        selected = currentScreen == UmbraixScreen.MODELS,
                        onClick = {
                            currentScreen = UmbraixScreen.MODELS
                            scope.launch { drawerState.close() }
                        },
                        shape = RoundedCornerShape(16.dp)
                    )
                    NavigationDrawerItem(
                        label = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Jarvis Overlay & Phases")
                                if (uiState.overlayRunning) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF10B981).copy(alpha = 0.18f)
                                    ) {
                                        Text(
                                            text = "ON",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF059669),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        },
                        icon = { Icon(UmbraixIcons.Flag, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        selected = currentScreen == UmbraixScreen.PHASES,
                        onClick = {
                            currentScreen = UmbraixScreen.PHASES
                            scope.launch { drawerState.close() }
                        },
                        shape = RoundedCornerShape(16.dp)
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    Text(
                        text = "Recent chats",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(uiState.sortedSessions, key = { it.id }) { session ->
                            val isSelected = currentScreen == UmbraixScreen.CHAT && session.id == uiState.activeSessionId
                            NavigationDrawerItem(
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (session.pinned) {
                                            Icon(
                                                imageVector = UmbraixIcons.Pin,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text(
                                            text = session.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                badge = {
                                    if (uiState.sessions.size > 1) {
                                        IconButton(
                                            onClick = { viewModel.deleteSession(session.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete chat",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                selected = isSelected,
                                onClick = {
                                    viewModel.selectSession(session.id)
                                    currentScreen = UmbraixScreen.CHAT
                                    scope.launch { drawerState.close() }
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    // Quick Theme Mode switcher right in drawer
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Footer profile row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentScreen = UmbraixScreen.MODELS
                                scope.launch { drawerState.close() }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "U",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Umbraix Personal",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (uiState.apiKey.isBlank()) "BYOK Key Needed" else "BYOK Active • Private",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                UmbraixTopBar(
                    currentScreen = currentScreen,
                    selectedModelId = uiState.selectedModelId,
                    overlayRunning = uiState.overlayRunning,
                    quickModels = quickModels,
                    showModelMenu = showModelMenu,
                    onShowModelMenuChange = { showModelMenu = it },
                    showOverflowMenu = showOverflowMenu,
                    onShowOverflowMenuChange = { showOverflowMenu = it },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onSelectModel = { model ->
                        viewModel.selectModel(model)
                        showModelMenu = false
                    },
                    onOpenModels = {
                        showModelMenu = false
                        currentScreen = UmbraixScreen.MODELS
                    },
                    onToggleOverlay = {
                        if (!viewModel.toggleOverlay()) {
                            currentScreen = UmbraixScreen.PHASES
                        }
                    },
                    onNewChat = {
                        viewModel.createNewChat()
                        currentScreen = UmbraixScreen.CHAT
                    },
                    onPinChat = {
                        viewModel.togglePinActiveSession()
                        showOverflowMenu = false
                    },
                    onRenameChat = {
                        renameDraft = uiState.activeSession?.title.orEmpty()
                        showOverflowMenu = false
                        showRenameDialog = true
                    },
                    onDeleteChat = {
                        viewModel.deleteSession(uiState.activeSessionId)
                        showOverflowMenu = false
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentScreen) {
                    UmbraixScreen.CHAT -> CommandScreen(
                        uiState = uiState,
                        onSendCommand = { viewModel.sendCommand(it) },
                        onStartVoice = onStartVoiceRecognition,
                        onOpenToolsSheet = { showToolsSheet = true },
                        onOpenModels = { currentScreen = UmbraixScreen.MODELS },
                        onOpenPhases = { currentScreen = UmbraixScreen.PHASES },
                        onToggleOverlay = {
                            if (!viewModel.toggleOverlay()) {
                                currentScreen = UmbraixScreen.PHASES
                            }
                        }
                    )
                    UmbraixScreen.MODELS -> ModelsScreen(
                        uiState = uiState,
                        onApiKeyChange = viewModel::updateApiKey,
                        onFetchModels = viewModel::fetchModels,
                        onFilterChange = viewModel::setFilter,
                        onSearchChange = viewModel::setSearchQuery,
                        onSelectModel = {
                            viewModel.selectModel(it)
                            currentScreen = UmbraixScreen.CHAT
                        }
                    )
                    UmbraixScreen.PHASES -> PhasesScreen(
                        uiState = uiState,
                        onToggleOverlay = { viewModel.toggleOverlay() },
                        onSetEdgeGlow = viewModel::setEdgeGlowEnabled,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetDynamicColor = viewModel::setUseDynamicColor,
                        onRequestNotificationPermission = onRequestNotificationPermission
                    )
                }
            }
        }
    }

    // Expressive Quick Tools Bottom Sheet (PixelPlayer-inspired)
    if (showToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, bottom = 28.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickToolTile(
                    icon = UmbraixIcons.Mic,
                    label = "Voice",
                    onClick = {
                        showToolsSheet = false
                        onStartVoiceRecognition()
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickToolTile(
                    icon = UmbraixIcons.Spark,
                    label = if (uiState.overlayRunning) "Stop Orb" else "Overlay",
                    highlighted = uiState.overlayRunning,
                    onClick = {
                        showToolsSheet = false
                        if (!viewModel.toggleOverlay()) {
                            currentScreen = UmbraixScreen.PHASES
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickToolTile(
                    icon = UmbraixIcons.Tune,
                    label = "Models",
                    onClick = {
                        showToolsSheet = false
                        currentScreen = UmbraixScreen.MODELS
                    },
                    modifier = Modifier.weight(1f)
                )
                QuickToolTile(
                    icon = UmbraixIcons.Flag,
                    label = "Phases",
                    onClick = {
                        showToolsSheet = false
                        currentScreen = UmbraixScreen.PHASES
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename chat") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameActiveSession(renameDraft)
                        showRenameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun UmbraixTopBar(
    currentScreen: UmbraixScreen,
    selectedModelId: String,
    overlayRunning: Boolean,
    quickModels: List<GeminiModelInfo>,
    showModelMenu: Boolean,
    onShowModelMenuChange: (Boolean) -> Unit,
    showOverflowMenu: Boolean,
    onShowOverflowMenuChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit,
    onSelectModel: (GeminiModelInfo) -> Unit,
    onOpenModels: () -> Unit,
    onToggleOverlay: () -> Unit,
    onNewChat: () -> Unit,
    onPinChat: () -> Unit,
    onRenameChat: () -> Unit,
    onDeleteChat: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            // RikkaHub-style circular hairline capsule for menu
            Surface(
                onClick = onOpenDrawer,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = UmbraixIcons.MenuLines,
                        contentDescription = "Open menu",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (currentScreen == UmbraixScreen.CHAT) {
                Box {
                    val shortModel = selectedModelId.removePrefix("gemini-").take(20)
                    Surface(
                        onClick = { onShowModelMenuChange(true) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = shortModel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Switch model",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showModelMenu,
                        onDismissRequest = { onShowModelMenuChange(false) },
                        shape = RoundedCornerShape(22.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        quickModels.forEach { model ->
                            val isSelected = model.id == selectedModelId
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                        Text(
                                            text = "${model.pricingTier.label} • ${model.speedClass.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = { onSelectModel(model) }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All models & API key",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = UmbraixIcons.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = onOpenModels
                        )
                    }
                }
            } else {
                Text(
                    text = if (currentScreen == UmbraixScreen.MODELS) "BYOK Models & Key" else "Overlay & Phases",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Right-side floating action capsule (RikkaHub ChatTopBarCapsule pattern)
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                IconButton(
                    onClick = onToggleOverlay,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Spark,
                        contentDescription = "Toggle Floating Jarvis Overlay",
                        tint = if (overlayRunning) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = UmbraixIcons.NewChat,
                        contentDescription = "New chat",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
                if (currentScreen == UmbraixScreen.CHAT) {
                    Box {
                        IconButton(
                            onClick = { onShowOverflowMenuChange(true) },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { onShowOverflowMenuChange(false) },
                            shape = RoundedCornerShape(20.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            DropdownMenuItem(text = { Text("Pin / Unpin chat") }, onClick = onPinChat)
                            DropdownMenuItem(text = { Text("Rename chat") }, onClick = onRenameChat)
                            DropdownMenuItem(text = { Text("Delete chat") }, onClick = onDeleteChat)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickToolTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        }
    }
}
