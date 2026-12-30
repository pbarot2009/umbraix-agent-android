package com.umbraix.agent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.umbraix.agent.data.GeminiModelInfo
import com.umbraix.agent.data.ModelClassifier
import com.umbraix.agent.data.ModelFilter
import com.umbraix.agent.data.PricingTier
import com.umbraix.agent.data.SpeedClass
import com.umbraix.agent.ui.UmbraixUiState
import com.umbraix.agent.ui.components.GroupedCard
import com.umbraix.agent.ui.components.GroupedDivider
import com.umbraix.agent.ui.components.GroupedRow
import com.umbraix.agent.ui.components.QuietCheck
import com.umbraix.agent.ui.components.QuietStatusDot
import com.umbraix.agent.ui.components.SectionLabel
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import com.umbraix.agent.ui.theme.MonoNumericStyle
import kotlinx.coroutines.launch

@Composable
fun ModelsScreen(
    uiState: UmbraixUiState,
    onApiKeyChange: (String) -> Unit,
    onFetchModels: () -> Unit,
    onFilterChange: (ModelFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectModel: (GeminiModelInfo) -> Unit,
    modifier: Modifier = Modifier,
    onSelectChatModel: (GeminiModelInfo) -> Unit = onSelectModel,
    onSelectLiveModel: (GeminiModelInfo) -> Unit = onSelectModel,
    onFeedback: ((String) -> Unit)? = null,
    bottomBarPadding: Dp = 0.dp
) {
    val chrome = LocalUmbraixChrome.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showKey by remember { mutableStateOf(false) }
    val hasConfiguredModels = uiState.apiKey.isNotBlank() && uiState.allModels.isNotEmpty()
    val fetchFailed = uiState.modelStatusMessage.startsWith("Fetch failed", ignoreCase = true)
    var keyEditorExpanded by rememberSaveable { mutableStateOf(!hasConfiguredModels) }

    // Auto-re-hide API key when app leaves foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                showKey = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep editor open when key is blank or fetch fails
    LaunchedEffect(uiState.apiKey.isBlank(), fetchFailed) {
        if (uiState.apiKey.isBlank() || fetchFailed) {
            keyEditorExpanded = true
        }
    }

    val latestApiKey by rememberUpdatedState(uiState.apiKey)
    val latestOnApiKeyChange by rememberUpdatedState(onApiKeyChange)
    val latestSearchQuery by rememberUpdatedState(uiState.searchQuery)
    val latestOnSearchChange by rememberUpdatedState(onSearchChange)

    val apiKeyState = rememberTextFieldState(initialText = uiState.apiKey)
    LaunchedEffect(uiState.apiKey) {
        if (apiKeyState.text.toString() != uiState.apiKey) {
            apiKeyState.setTextAndPlaceCursorAtEnd(uiState.apiKey)
        }
    }
    LaunchedEffect(apiKeyState) {
        snapshotFlow { apiKeyState.text.toString() }
            .collect { current ->
                if (current != latestApiKey) {
                    latestOnApiKeyChange(current)
                }
            }
    }

    val searchState = rememberTextFieldState(initialText = uiState.searchQuery)
    LaunchedEffect(uiState.searchQuery) {
        if (searchState.text.toString() != uiState.searchQuery) {
            searchState.setTextAndPlaceCursorAtEnd(uiState.searchQuery)
        }
    }
    LaunchedEffect(searchState) {
        snapshotFlow { searchState.text.toString() }
            .collect { q ->
                if (q != latestSearchQuery) {
                    latestOnSearchChange(q)
                }
            }
    }

    val filterCounts = remember(uiState.allModels) {
        ModelFilter.entries.associateWith { filter ->
            ModelClassifier.filterAndSort(uiState.allModels, filter, "").size
        }
    }

    val activeChatName = remember(uiState.allModels, uiState.selectedModelId) {
        uiState.allModels.firstOrNull { it.id == uiState.selectedModelId }?.displayName
            ?: uiState.selectedModelId
    }
    val activeLiveName = remember(uiState.allModels, uiState.selectedLiveModelId) {
        uiState.allModels.firstOrNull { it.id == uiState.selectedLiveModelId }?.displayName
            ?: uiState.selectedLiveModelId
    }

    val filteredModels = uiState.filteredModels

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.canvas),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomBarPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. API KEY (collapsed by default when configured)
        item(key = "api_key_section") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "API Key")

                GroupedCard {
                    val statusDotColor = when {
                        uiState.apiKey.isBlank() -> chrome.textSecondary.copy(alpha = 0.45f)
                        fetchFailed -> chrome.errorText
                        !uiState.vaultPersistent -> chrome.warning
                        else -> chrome.success
                    }
                    val collapsedSubtitle = when {
                        uiState.apiKey.isBlank() -> "Not configured"
                        !uiState.vaultPersistent -> "${maskApiKey(uiState.apiKey)} · Session only"
                        else -> maskApiKey(uiState.apiKey)
                    }

                    GroupedRow(
                        title = "Gemini Studio",
                        subtitle = collapsedSubtitle,
                        leadingIcon = UmbraixIcons.Key,
                        leadingTint = if (uiState.apiKey.isNotBlank()) chrome.textPrimary else chrome.textSecondary,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                QuietStatusDot(color = statusDotColor, size = 7.dp)
                                Icon(
                                    imageVector = if (keyEditorExpanded) UmbraixIcons.ChevronDown else UmbraixIcons.ChevronRight,
                                    contentDescription = if (keyEditorExpanded) "Collapse key editor" else "Edit API key",
                                    tint = chrome.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        onClick = { keyEditorExpanded = !keyEditorExpanded }
                    )

                    AnimatedVisibility(
                        visible = keyEditorExpanded,
                        enter = fadeIn(tween(150)) + expandVertically(),
                        exit = fadeOut(tween(120)) + shrinkVertically()
                    ) {
                        Column {
                            GroupedDivider()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!uiState.vaultPersistent) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = chrome.warning.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, chrome.warning.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Encrypted keystore unavailable. Your key stays in memory for this session only.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = chrome.textPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                        )
                                    }
                                }

                                OutlinedSecureTextField(
                                    state = apiKeyState,
                                    label = { Text("API Key") },
                                    placeholder = { Text("AIza… Gemini Studio key") },
                                    isError = fetchFailed,
                                    textObfuscationMode = if (showKey) {
                                        TextObfuscationMode.Visible
                                    } else {
                                        TextObfuscationMode.Hidden
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    onKeyboardAction = {
                                        if (apiKeyState.text.isNotBlank() && !uiState.isFetchingModels) {
                                            onFetchModels()
                                        }
                                    },
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (apiKeyState.text.isNotEmpty()) {
                                                IconButton(
                                                    onClick = {
                                                        apiKeyState.clearText()
                                                        onApiKeyChange("")
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = UmbraixIcons.Close,
                                                        contentDescription = "Clear key",
                                                        tint = chrome.textSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { showKey = !showKey },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (showKey) UmbraixIcons.VisibilityOff else UmbraixIcons.Visibility,
                                                    contentDescription = if (showKey) "Hide key" else "Show key",
                                                    tint = chrome.textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = chrome.accent,
                                        unfocusedBorderColor = chrome.divider,
                                        errorBorderColor = chrome.errorBorder,
                                        focusedLabelColor = chrome.accent,
                                        unfocusedLabelColor = chrome.textSecondary,
                                        cursorColor = chrome.accent
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    text = uiState.modelStatusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (fetchFailed) chrome.errorText else chrome.textSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    val entry = clipboard.getClipEntry()
                                                    val clip = entry?.clipData
                                                    val pasted = if (clip != null && clip.itemCount > 0) {
                                                        clip.getItemAt(0).text?.toString()?.trim().orEmpty()
                                                    } else ""
                                                    if (pasted.isNotEmpty()) {
                                                        apiKeyState.setTextAndPlaceCursorAtEnd(pasted)
                                                        onApiKeyChange(pasted)
                                                        onFeedback?.invoke("API key pasted")
                                                    } else {
                                                        onFeedback?.invoke("Clipboard is empty")
                                                    }
                                                }
                                            }
                                        ) {
                                            Text("Paste", color = chrome.accent)
                                        }
                                        if (hasConfiguredModels && !fetchFailed) {
                                            TextButton(onClick = { keyEditorExpanded = false }) {
                                                Text("Done", color = chrome.textSecondary)
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = onFetchModels,
                                        enabled = apiKeyState.text.isNotBlank() && !uiState.isFetchingModels,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = chrome.accent,
                                            contentColor = chrome.onAccent,
                                            disabledContainerColor = chrome.divider,
                                            disabledContentColor = chrome.textSecondary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                    ) {
                                        if (uiState.isFetchingModels) {
                                            CircularProgressIndicator(
                                                color = chrome.onAccent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Fetching…")
                                        } else {
                                            Text(if (fetchFailed) "Retry" else "Fetch Models")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Search + calm neutral filter pills with live counts
        item(key = "search_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = chrome.card,
                    border = BorderStroke(1.dp, chrome.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 46.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = UmbraixIcons.Search,
                            contentDescription = null,
                            tint = chrome.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        BasicTextField(
                            state = searchState,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = chrome.textPrimary),
                            cursorBrush = SolidColor(chrome.accent),
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            decorator = { inner ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (searchState.text.isEmpty()) {
                                        Text(
                                            text = "Search models…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = chrome.textSecondary
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = "Search models" }
                        )
                        if (searchState.text.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    searchState.clearText()
                                    onSearchChange("")
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = UmbraixIcons.Close,
                                    contentDescription = "Clear search",
                                    tint = chrome.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModelFilter.entries.forEach { filter ->
                        val isSelected = uiState.activeFilter == filter
                        val count = filterCounts[filter] ?: 0
                        val label = when (filter) {
                            ModelFilter.FREE_FAST -> "Fast"
                            ModelFilter.ALL -> "All"
                            ModelFilter.LIVE -> "Live"
                            ModelFilter.PAID_PRO -> "Pro"
                        }
                        val pillBg = if (isSelected) {
                            if (chrome.isDark) chrome.cardElevated else Color(0xFFE7E9EE)
                        } else {
                            Color.Transparent
                        }
                        val pillBorder = if (isSelected) chrome.chromeBorder else chrome.divider

                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                            border = BorderStroke(1.dp, pillBorder),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.RadioButton,
                                    onClick = { onFilterChange(filter) }
                                )
                                .semantics { selected = isSelected }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) chrome.textPrimary else chrome.textSecondary,
                                    maxLines = 1
                                )
                                if (uiState.allModels.isNotEmpty()) {
                                    Text(
                                        text = count.toString(),
                                        style = MonoNumericStyle.copy(fontSize = 11.sp),
                                        color = chrome.textSecondary.copy(alpha = 0.78f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. ACTIVE MODELS summary card
        item(key = "active_models") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionLabel(text = "Active")
                GroupedCard {
                    GroupedRow(
                        title = "Chat model",
                        trailing = {
                            Text(
                                text = activeChatName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = chrome.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = "Live voice model",
                        trailing = {
                            Text(
                                text = activeLiveName,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = chrome.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }

        // 4. AVAILABLE MODELS grouped list
        item(key = "available_models") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel(text = "Available Models")
                    if (uiState.allModels.isNotEmpty()) {
                        Text(
                            text = "${filteredModels.size}",
                            style = MonoNumericStyle.copy(fontSize = 11.sp),
                            color = chrome.textSecondary,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }

                when {
                    uiState.isFetchingModels && uiState.allModels.isEmpty() -> {
                        ModelSkeletonList()
                    }
                    uiState.allModels.isEmpty() -> {
                        GroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "No models loaded yet",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = chrome.textPrimary
                                )
                                Text(
                                    text = "Enter your Gemini Studio API key above and tap Fetch Models to load available Chat and Live models.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = chrome.textSecondary
                                )
                            }
                        }
                    }
                    filteredModels.isEmpty() -> {
                        GroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "No models match this search or filter.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = chrome.textSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (uiState.searchQuery.isNotBlank()) {
                                        TextButton(
                                            onClick = {
                                                searchState.clearText()
                                                onSearchChange("")
                                            }
                                        ) {
                                            Text("Clear search", color = chrome.accent)
                                        }
                                    }
                                    if (uiState.activeFilter != ModelFilter.ALL) {
                                        TextButton(onClick = { onFilterChange(ModelFilter.ALL) }) {
                                            Text("Show all", color = chrome.accent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        GroupedCard {
                            filteredModels.forEachIndexed { index, model ->
                                if (index > 0) {
                                    GroupedDivider()
                                }
                                ModelGroupedRow(
                                    model = model,
                                    isChatSelected = model.id == uiState.selectedModelId,
                                    isLiveSelected = model.id == uiState.selectedLiveModelId,
                                    onSelectChat = { onSelectChatModel(model) },
                                    onSelectLive = { onSelectLiveModel(model) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelGroupedRow(
    model: GeminiModelInfo,
    isChatSelected: Boolean,
    isLiveSelected: Boolean,
    onSelectChat: () -> Unit,
    onSelectLive: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    val isDualCapable = model.isChatCapable && model.supportsLiveBidi
    val metadataLine = remember(model) {
        buildList {
            when (model.pricingTier) {
                PricingTier.FREE_AND_PAID -> add("Free")
                PricingTier.PAID_ONLY -> add("Pro")
                PricingTier.UNKNOWN -> {}
            }
            when (model.speedClass) {
                SpeedClass.ULTRA_FAST -> add("Fast")
                SpeedClass.LIVE_REALTIME -> add("Realtime")
                SpeedClass.BALANCED -> add("Balanced")
                SpeedClass.REASONING -> add("Reasoning")
            }
            if (model.inputTokenLimit > 0) {
                val ctx = if (model.inputTokenLimit >= 1_000_000) {
                    val m = model.inputTokenLimit / 1_000_000
                    "${m}M context"
                } else {
                    "${model.inputTokenLimit / 1000}K context"
                }
                add(ctx)
            }
        }.joinToString(" · ")
    }

    val rowClick: (() -> Unit)? = when {
        isDualCapable -> null
        model.supportsLiveBidi && !model.isChatCapable -> onSelectLive
        else -> onSelectChat
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (rowClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = rowClick)
                } else {
                    Modifier
                }
            )
            .defaultMinSize(minHeight = 58.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = model.displayName,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = if (isChatSelected || isLiveSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = chrome.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (metadataLine.isNotEmpty()) {
                Text(
                    text = metadataLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = chrome.textSecondary,
                    maxLines = 2
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        if (isDualCapable) {
            // Subtle dual-slot selector pill for Chat + Live capable models
            Surface(
                shape = CircleShape,
                color = if (chrome.isDark) Color(0xFF1A1A1E) else Color(0xFFF1F2F5),
                border = BorderStroke(0.8.dp, chrome.divider)
            ) {
                Row(
                    modifier = Modifier.padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SlotPill(label = "Chat", active = isChatSelected, onClick = onSelectChat)
                    SlotPill(label = "Live", active = isLiveSelected, onClick = onSelectLive)
                }
            }
        } else if (isChatSelected || isLiveSelected) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (isChatSelected) "Chat" else "Live",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = chrome.accent,
                    maxLines = 1
                )
                QuietCheck(checked = true, tint = chrome.accent)
            }
        }
    }
}

@Composable
private fun SlotPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val chrome = LocalUmbraixChrome.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) chrome.accent.copy(alpha = 0.16f) else Color.Transparent
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (active) chrome.accent else chrome.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ModelSkeletonList() {
    val chrome = LocalUmbraixChrome.current
    val pulse by rememberInfiniteTransition(label = "skeletonPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    GroupedCard {
        repeat(4) { index ->
            if (index > 0) GroupedDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .alpha(pulse),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(chrome.divider)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.38f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(chrome.divider)
                )
            }
        }
    }
}

private fun maskApiKey(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.length <= 8) {
        "••••"
    } else {
        "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
    }
}
