package com.umbraix.agent.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class ScrollDirection {
    UP, DOWN, LEFT, RIGHT
}

data class ActionResult(
    val success: Boolean,
    val message: String
)

/**
 * Mutex-serialized Android Accessibility Action Engine.
 * Supports tap, tapAt, longPress, typeText (with re-focused EditText lookup & IME enter submit),
 * pressEnter, scroll, global navigation, ranked app launching with foreground verification,
 * and direct Android intent shortcuts (dialer, YouTube search, URL).
 */
class AccessibilityActionEngine(
    private val service: AccessibilityService,
    private val mainHandler: Handler = Handler(Looper.getMainLooper())
) {
    private val actionMutex = Mutex()

    fun inspectNodeContext(snapshot: UiTreeSnapshot, nodeId: Int): String {
        val node = snapshot.nodeRefs[nodeId] ?: return ""
        runCatching { node.refresh() }
        if (SensitiveNodeGuard.isSensitiveNode(node)) return ""
        val sb = StringBuilder()
        appendNodeMetadata(node, sb)
        val ancestor = findClickableAncestor(node)
        if (ancestor != null && ancestor !== node) {
            try {
                if (!SensitiveNodeGuard.isSensitiveNode(ancestor)) {
                    appendNodeMetadata(ancestor, sb)
                }
            } finally {
                recycleIfNeeded(ancestor)
            }
        }
        return sb.toString().trim()
    }

    fun inspectFocusedContext(): String {
        val focused = runCatching { service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull() ?: return ""
        return try {
            if (SensitiveNodeGuard.isSensitiveNode(focused)) return ""
            val sb = StringBuilder()
            appendNodeMetadata(focused, sb)
            sb.toString().trim()
        } finally {
            recycleIfNeeded(focused)
        }
    }

    private fun appendNodeMetadata(node: AccessibilityNodeInfo, out: StringBuilder) {
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.append(it).append(' ') }
        node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.append(it).append(' ') }
        node.hintText?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.append(it).append(' ') }
        node.viewIdResourceName?.substringAfter(":id/")?.trim()?.takeIf { it.isNotEmpty() }?.let { out.append(it).append(' ') }
    }

    suspend fun tap(snapshot: UiTreeSnapshot, nodeId: Int): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        val node = snapshot.nodeRefs[nodeId]
            ?: return@withLock ActionResult(false, "Node [$nodeId] not found in current snapshot")

        runCatching { node.refresh() }
        if (SensitiveNodeGuard.isSensitiveNode(node)) {
            return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Refused to tap protected input")
        }

        val target = findClickableAncestor(node)
        val clickedViaAncestor = try {
            if (target != null && SensitiveNodeGuard.isSensitiveNode(target)) {
                return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Refused to tap protected container")
            }
            target != null && runCatching { target.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
        } finally {
            if (target != null && target !== node) recycleIfNeeded(target)
        }
        if (clickedViaAncestor) {
            return@withLock ActionResult(true, "Clicked node [$nodeId] via ACTION_CLICK")
        }

        val rect = Rect().also { runCatching { node.getBoundsInScreen(it) } }
        if (rect.width() <= 0 || rect.height() <= 0) {
            return@withLock ActionResult(false, "Node [$nodeId] has invalid bounds")
        }
        val ok = dispatchTapGesture(rect.exactCenterX(), rect.exactCenterY())
        ActionResult(ok, if (ok) "Tapped node [$nodeId] at (${rect.centerX()}, ${rect.centerY()})" else "Tap gesture cancelled")
    }

    suspend fun longPress(snapshot: UiTreeSnapshot, nodeId: Int): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        val node = snapshot.nodeRefs[nodeId]
            ?: return@withLock ActionResult(false, "Node [$nodeId] not found in current snapshot")

        runCatching { node.refresh() }
        if (SensitiveNodeGuard.isSensitiveNode(node)) {
            return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Refused to long-press protected input")
        }
        if (runCatching { node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK) }.getOrDefault(false)) {
            return@withLock ActionResult(true, "Long-pressed node [$nodeId]")
        }
        val rect = Rect().also { runCatching { node.getBoundsInScreen(it) } }
        if (rect.width() <= 0 || rect.height() <= 0) {
            return@withLock ActionResult(false, "Node [$nodeId] has invalid bounds")
        }
        val ok = dispatchTapGesture(rect.exactCenterX(), rect.exactCenterY(), durationMs = 600L)
        ActionResult(ok, if (ok) "Long-pressed node [$nodeId] via gesture" else "Long-press cancelled")
    }

    suspend fun tapAt(x: Float, y: Float): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        if (!x.isFinite() || !y.isFinite() || x < 0f || y < 0f) {
            return@withLock ActionResult(false, "Invalid coordinates ($x, $y)")
        }
        val ok = dispatchTapGesture(x, y)
        ActionResult(ok, if (ok) "Tapped (${x.toInt()}, ${y.toInt()})" else "Tap gesture cancelled")
    }

    suspend fun pressEnter(): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        val focused = runCatching { service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: return@withLock ActionResult(false, "No focused input field for IME Enter")
        try {
            if (SensitiveNodeGuard.isSensitiveNode(focused)) {
                return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Refused to press Enter in protected field")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val ok = runCatching {
                    focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                }.getOrDefault(false)
                if (ok) return@withLock ActionResult(true, "Pressed IME Enter / Search")
                return@withLock ActionResult(false, "IME Enter action not supported on focused field; tap the search/submit button instead")
            }
            ActionResult(false, "IME Enter requires Android 11+; tap Search/Send instead")
        } finally {
            recycleIfNeeded(focused)
        }
    }

    suspend fun typeText(
        snapshot: UiTreeSnapshot,
        nodeId: Int,
        text: String,
        submit: Boolean = false
    ): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        val originalNode = snapshot.nodeRefs[nodeId]
            ?: return@withLock ActionResult(false, "Node [$nodeId] not found")

        runCatching { originalNode.refresh() }
        if (SensitiveNodeGuard.isSensitiveNode(originalNode)) {
            return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Refused to type into password/sensitive field")
        }

        // Expand collapsed search bars & re-acquire the newly focused EditText if the app replaced the node
        var targetNode: AccessibilityNodeInfo = originalNode
        try {
            if (!targetNode.isFocused) {
                runCatching { targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
                val refreshed = runCatching { targetNode.refresh() && targetNode.isFocused }.getOrDefault(false)
                if (!refreshed) {
                    val rect = Rect().also { runCatching { targetNode.getBoundsInScreen(it) } }
                    if (rect.width() > 0 && rect.height() > 0) {
                        dispatchTapGesture(rect.exactCenterX(), rect.exactCenterY())
                        delay(180L)
                    }
                    val newlyFocused = runCatching { service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
                    if (newlyFocused != null) {
                        if (!SensitiveNodeGuard.isSensitiveNode(newlyFocused)) {
                            targetNode = newlyFocused
                        } else {
                            recycleIfNeeded(newlyFocused)
                            return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Focused input is sensitive")
                        }
                    } else {
                        runCatching { targetNode.refresh() }
                    }
                }
            }

            if (SensitiveNodeGuard.isSensitiveNode(targetNode)) {
                return@withLock ActionResult(false, "SENSITIVE_FIELD_BLOCKED: Refused to type into password/sensitive field")
            }

            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            var typed = runCatching { targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)

            if (!typed) {
                // Clipboard ACTION_PASTE fallback for WebViews / custom editors
                val cm = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (cm != null) {
                    val previousClip = runCatching { cm.primaryClip }.getOrNull()
                    val hadReadablePrevious = previousClip != null && previousClip.itemCount > 0
                    typed = try {
                        val clip = ClipData.newPlainText(CLIP_LABEL, text).apply {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                description.extras = PersistableBundle().apply {
                                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                        }
                        cm.setPrimaryClip(clip)
                        delay(45L)
                        runCatching { targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE) }.getOrDefault(false)
                    } finally {
                        withContext(NonCancellable) {
                            delay(65L)
                            val currentLabel = runCatching { cm.primaryClipDescription?.label?.toString() }.getOrNull()
                            if (currentLabel == CLIP_LABEL) {
                                if (hadReadablePrevious && previousClip != null) {
                                    runCatching { cm.setPrimaryClip(previousClip) }
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    runCatching { cm.clearPrimaryClip() }
                                }
                            }
                        }
                    }
                }
            }

            if (typed && submit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    delay(100L)
                    val freshFocus = runCatching { service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
                    val submitTarget = freshFocus ?: targetNode
                    return@withLock try {
                        if (SensitiveNodeGuard.isSensitiveNode(submitTarget)) {
                            ActionResult(true, "Typed into [$nodeId] (submit skipped: sensitive field)")
                        } else {
                            val submitted = runCatching {
                                submitTarget.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                            }.getOrDefault(false)
                            ActionResult(
                                true,
                                if (submitted) "Typed into [$nodeId] and submitted search"
                                else "Typed into [$nodeId] (tap search icon to submit)"
                            )
                        }
                    } finally {
                        if (freshFocus != null && freshFocus !== originalNode && freshFocus !== targetNode) {
                            recycleIfNeeded(freshFocus)
                        }
                    }
                } else {
                    return@withLock ActionResult(
                        true,
                        "Typed into [$nodeId] (IME Enter requires Android 11+; tap Search/Send)"
                    )
                }
            }

            ActionResult(
                typed,
                if (typed) "Typed into [$nodeId]" else "Failed to type into [$nodeId]"
            )
        } finally {
            if (targetNode !== originalNode) {
                recycleIfNeeded(targetNode)
            }
        }
    }

    suspend fun scroll(
        direction: ScrollDirection,
        screenWidth: Int,
        screenHeight: Int,
        targetNode: AccessibilityNodeInfo? = null,
        durationMs: Long = 340L
    ): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        if (targetNode != null && runCatching { targetNode.refresh() && targetNode.isScrollable }.getOrDefault(false)) {
            val action = when (direction) {
                ScrollDirection.DOWN, ScrollDirection.RIGHT -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                ScrollDirection.UP, ScrollDirection.LEFT -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (runCatching { targetNode.performAction(action) }.getOrDefault(false)) {
                return@withLock ActionResult(true, "Scrolled $direction via semantic action")
            }
        }
        val cx = screenWidth / 2f
        val cy = screenHeight / 2f
        val (sx, sy, ex, ey) = when (direction) {
            ScrollDirection.DOWN -> listOf(cx, screenHeight * 0.72f, cx, screenHeight * 0.28f)
            ScrollDirection.UP -> listOf(cx, screenHeight * 0.28f, cx, screenHeight * 0.72f)
            ScrollDirection.RIGHT -> listOf(screenWidth * 0.80f, cy, screenWidth * 0.20f, cy)
            ScrollDirection.LEFT -> listOf(screenWidth * 0.20f, cy, screenWidth * 0.80f, cy)
        }
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val ok = dispatchGestureAwait(GestureDescription.Builder().addStroke(stroke).build())
        ActionResult(ok, if (ok) "Swiped $direction" else "Scroll gesture cancelled")
    }

    fun globalAction(action: Int, label: String): ActionResult {
        if (AgentKillSwitch.isAborted()) return ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        if (!actionMutex.tryLock()) return ActionResult(false, "Action engine busy")
        return try {
            val ok = runCatching { service.performGlobalAction(action) }.getOrDefault(false)
            ActionResult(ok, if (ok) "Executed $label" else "Failed to execute $label")
        } finally {
            actionMutex.unlock()
        }
    }

    /**
     * Launches an app by package name or friendly alias/label with foreground verification.
     */
    suspend fun openApp(queryOrPackage: String): ActionResult = actionMutex.withLock {
        if (AgentKillSwitch.isAborted()) return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
        val res = launchAppFromContext(service, queryOrPackage)
        if (!res.first) return@withLock ActionResult(false, res.second)

        val expectedPkg = res.third
        if (expectedPkg != null) {
            val verified = waitForForegroundPackage(expectedPkg, timeoutMs = 2400L)
            if (!verified) {
                if (AgentKillSwitch.isAborted()) {
                    return@withLock ActionResult(false, "ABORTED_BY_KILL_SWITCH")
                }
                val root = runCatching { service.rootInActiveWindow }.getOrNull()
                val activeNow = try {
                    root?.packageName?.toString()
                } finally {
                    recycleIfNeeded(root)
                }
                return@withLock ActionResult(
                    false,
                    "Launch triggered for $queryOrPackage ($expectedPkg), but screen stayed on ${activeNow ?: "unknown"}. On Xiaomi HyperOS, enable 'Display pop-up windows while running in the background' for Umbraix Agent."
                )
            }
        }
        ActionResult(true, res.second)
    }

    private suspend fun waitForForegroundPackage(targetPkg: String, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (AgentKillSwitch.isAborted()) return false
            val root = runCatching { service.rootInActiveWindow }.getOrNull()
            val activePkg = try {
                root?.packageName?.toString()
            } finally {
                recycleIfNeeded(root)
            }
            if (activePkg == targetPkg) return true
            delay(150L)
        }
        return false
    }

    private fun findClickableAncestor(start: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = start
        var hops = 0
        while (cur != null && hops < 6) {
            if (cur.isClickable && cur.isEnabled) return cur
            val next = runCatching { cur.parent }.getOrNull()
            if (cur !== start) recycleIfNeeded(cur)
            cur = next
            hops++
        }
        if (cur != null && cur !== start) recycleIfNeeded(cur)
        return null
    }

    @Suppress("DEPRECATION")
    private fun recycleIfNeeded(node: AccessibilityNodeInfo?) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching { node.recycle() }
        }
    }

    private suspend fun dispatchTapGesture(x: Float, y: Float, durationMs: Long = 60L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return dispatchGestureAwait(GestureDescription.Builder().addStroke(stroke).build())
    }

    private suspend fun dispatchGestureAwait(gesture: GestureDescription): Boolean =
        withTimeoutOrNull(3000L) {
            suspendCancellableCoroutine { cont ->
                val dispatched = runCatching {
                    service.dispatchGesture(
                        gesture,
                        object : AccessibilityService.GestureResultCallback() {
                            override fun onCompleted(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onCancelled(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(false)
                            }
                        },
                        mainHandler
                    )
                }.getOrDefault(false)
                if (!dispatched && cont.isActive) cont.resume(false)
            }
        } ?: false

    companion object {
        private const val CLIP_LABEL = "umbraix_input"

        private val APP_ALIASES = mapOf(
            "yt" to listOf("youtube", "com.google.android.youtube"),
            "youtube" to listOf("com.google.android.youtube", "youtube"),
            "phone" to listOf("dialer", "com.google.android.dialer", "com.android.contacts", "contacts & dialer", "phone"),
            "dialer" to listOf("phone", "com.google.android.dialer", "com.android.contacts", "contacts & dialer"),
            "whatsapp" to listOf("com.whatsapp", "whatsapp"),
            "wa" to listOf("com.whatsapp", "whatsapp"),
            "messages" to listOf("messaging", "sms", "com.google.android.apps.messaging"),
            "camera" to listOf("camera", "com.android.camera"),
            "gallery" to listOf("gallery", "photos", "com.miui.gallery", "com.google.android.apps.photos"),
            "browser" to listOf("chrome", "browser", "com.android.chrome"),
            "chrome" to listOf("com.android.chrome", "chrome"),
            "settings" to listOf("com.android.settings", "settings"),
            "calculator" to listOf("calculator", "com.miui.calculator", "com.google.android.calculator")
        )

        private fun matchesShortOrSubstring(haystack: String, term: String): Boolean {
            if (term.isEmpty()) return false
            return if (term.length <= 3) {
                val wordRegex = Regex("(?<![a-z0-9])${Regex.escape(term)}(?![a-z0-9])")
                wordRegex.containsMatchIn(haystack)
            } else {
                haystack.contains(term)
            }
        }

        /**
         * Launches an app by package name, alias, or ranked friendly name match from any Context.
         * Returns Triple(success, message, resolvedPackageName).
         */
        suspend fun launchAppFromContext(context: Context, queryOrPackage: String): Triple<Boolean, String, String?> {
            val q = queryOrPackage.trim()
            if (q.isEmpty()) return Triple(false, "Empty app name", null)

            val pm = context.packageManager

            // 1. Direct package match
            val directIntent = runCatching { pm.getLaunchIntentForPackage(q) }.getOrNull()
            if (directIntent != null) {
                return withContext(Dispatchers.Main.immediate) {
                    val ok = startIntentSafely(context, directIntent)
                    if (ok) Triple(true, "Opened $q", q)
                    else Triple(false, "Could not launch $q", q)
                }
            }

            // 2. Query installed launcher apps (API 33+ ResolveInfoFlags)
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps: List<ResolveInfo> = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(launcherIntent, 0)
                }
            }.getOrDefault(emptyList())

            val qLower = q.lowercase()
            val candidates = listOf(qLower) + APP_ALIASES[qLower].orEmpty()

            val scored = apps.mapNotNull { info ->
                val pkg = info.activityInfo.packageName ?: return@mapNotNull null
                val pkgLower = pkg.lowercase()
                val label = runCatching { info.loadLabel(pm)?.toString() }.getOrNull().orEmpty()
                val labelLower = label.lowercase()

                var bestScore = 0
                for ((idx, term) in candidates.withIndex()) {
                    val bonus = if (idx == 0) 20 else 0
                    val score = when {
                        labelLower == term || pkgLower == term -> 100 + bonus
                        term.length > 3 && labelLower.startsWith(term) -> 75 + bonus
                        term.length <= 3 && matchesShortOrSubstring(labelLower, term) -> 70 + bonus
                        term.length > 3 && labelLower.contains(term) -> 55 + bonus
                        matchesShortOrSubstring(pkgLower, term) -> 40 + bonus
                        else -> 0
                    }
                    if (score > bestScore) bestScore = score
                }
                if (bestScore > 0) Triple(bestScore, info, label.ifBlank { pkg }) else null
            }.sortedByDescending { it.first }

            val best = scored.firstOrNull()
                ?: return Triple(false, "App '$q' not found on device", null)

            val match = best.second
            val pkg = match.activityInfo.packageName
            val launch = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(pkg, match.activityInfo.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }

            return withContext(Dispatchers.Main.immediate) {
                val ok = startIntentSafely(context, launch)
                if (ok) Triple(true, "Opened ${best.third}", pkg)
                else Triple(false, "Could not launch ${best.third}", pkg)
            }
        }

        suspend fun openDialer(context: Context, number: String? = null): ActionResult {
            val intent = Intent(Intent.ACTION_DIAL).apply {
                if (!number.isNullOrBlank()) {
                    data = Uri.parse("tel:${Uri.encode(number.trim())}")
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return withContext(Dispatchers.Main.immediate) {
                val ok = startIntentSafely(context, intent)
                ActionResult(ok, if (ok) "Opened Phone dialer" else "Could not open Phone dialer")
            }
        }

        suspend fun youtubeSearch(context: Context, query: String): ActionResult {
            val q = query.trim()
            if (q.isEmpty()) return ActionResult(false, "Empty YouTube search query")
            return withContext(Dispatchers.Main.immediate) {
                val appSearch = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", q)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (startIntentSafely(context, appSearch)) {
                    ActionResult(true, "Searched YouTube for '$q'")
                } else {
                    val web = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    val ok = startIntentSafely(context, web)
                    ActionResult(ok, if (ok) "Opened YouTube search for '$q'" else "Could not search YouTube")
                }
            }
        }

        suspend fun openUrl(context: Context, rawUrl: String): ActionResult {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ActionResult(false, "Empty URL")
            val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return withContext(Dispatchers.Main.immediate) {
                val ok = startIntentSafely(context, intent)
                ActionResult(ok, if (ok) "Opened $normalized" else "Could not open URL $normalized")
            }
        }

        private fun startIntentSafely(context: Context, intent: Intent): Boolean {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}
