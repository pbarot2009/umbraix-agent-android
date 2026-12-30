package com.umbraix.agent.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

data class UiNodeSnapshot(
    val id: Int,
    val text: String?,
    val contentDesc: String?,
    val hintText: String?,
    val stateDesc: String?,
    val viewId: String?,
    val className: String?,
    val bounds: Rect,
    val clickable: Boolean,
    val longClickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val focusable: Boolean,
    val checkedState: Int?,
    val selected: Boolean,
    val enabled: Boolean,
    val sensitive: Boolean,
    val depth: Int
)

class UiTreeSnapshot(
    val timestampMs: Long,
    val packageName: String?,
    val nodes: List<UiNodeSnapshot>,
    val nodeRefs: Map<Int, AccessibilityNodeInfo>
) {
    private val refLock = Any()
    private var refCount = 1
    private var recycled = false

    fun acquire(): Boolean = synchronized(refLock) {
        if (refCount <= 0 || recycled) return false
        refCount++
        true
    }

    @Suppress("DEPRECATION")
    fun release() {
        val shouldRecycle = synchronized(refLock) {
            if (refCount <= 0 || recycled) return
            refCount--
            if (refCount == 0) {
                recycled = true
                true
            } else {
                false
            }
        }
        if (shouldRecycle && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            nodeRefs.values.forEach { runCatching { it.recycle() } }
        }
    }

    fun releaseUnused() {
        release()
    }
}

object SensitiveNodeGuard {
    private val CAMEL_ACRONYM_BOUNDARY = Regex("([A-Z]+)([A-Z][a-z])")
    private val CAMEL_WORD_BOUNDARY = Regex("([a-z])([A-Z])")
    private val LETTER_DIGIT_BOUNDARY = Regex("([a-z])([0-9])")
    private val SENSITIVE_REGEX = Regex(
        "(?i)(?<![a-z0-9])(password|passwd|pwd|passcode|passphrase|pin|tpin|mpin|upi.?pin|otp|totp|2fa|cvv|cvc|secret|card.?number|routing|ifsc|iban|ssn|aadhaar|auth.?code|verification.?code|recovery.?code|seed.?phrase|mnemonic|private.?key|api.?key|expiry)(?![a-z0-9])"
    )

    private fun normalizeForMatch(raw: String): String =
        raw.replace(CAMEL_ACRONYM_BOUNDARY, "$1 $2")
            .replace(CAMEL_WORD_BOUNDARY, "$1 $2")
            .replace(LETTER_DIGIT_BOUNDARY, "$1 $2")

    fun isSensitiveMetadata(viewId: String?, contentDesc: String?, hint: String?): Boolean {
        return listOfNotNull(viewId, contentDesc, hint).any {
            SENSITIVE_REGEX.containsMatchIn(normalizeForMatch(it))
        }
    }

    fun isSensitiveInputType(inputType: Int): Boolean {
        val cls = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (cls) {
            InputType.TYPE_CLASS_TEXT ->
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER ->
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    fun isSensitiveNode(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true
        if (isSensitiveInputType(node.inputType)) return true
        val hint = node.hintText?.toString()
        val viewId = node.viewIdResourceName
        val desc = node.contentDescription?.toString()
        return isSensitiveMetadata(viewId, desc, hint)
    }
}

object UiTreeSerializer {
    private const val MAX_DEPTH = 36
    private const val MAX_NODES = 350

    fun capture(
        service: AccessibilityService,
        screenBounds: Rect,
        excludePackage: String = service.packageName,
        maxDepth: Int = MAX_DEPTH,
        maxNodes: Int = MAX_NODES
    ): UiTreeSnapshot {
        val out = ArrayList<UiNodeSnapshot>(maxNodes)
        val refs = HashMap<Int, AccessibilityNodeInfo>(maxNodes)
        val visitedKeys = HashSet<String>(maxNodes * 2)
        var nextId = 1

        val roots = buildList {
            val interactiveWindows = runCatching { service.windows }.getOrNull()
                ?.mapNotNull { w ->
                    // Skip system chrome (status/nav bars) and our own floating overlay so the agent sees the target app
                    if (w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY ||
                        w.type == AccessibilityWindowInfo.TYPE_SYSTEM
                    ) {
                        return@mapNotNull null
                    }
                    val root = runCatching { w.root }.getOrNull() ?: return@mapNotNull null
                    val isSelfOverlay = w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                        runCatching { root.packageName?.toString() }.getOrNull() == excludePackage &&
                        !w.isFocused
                    if (isSelfOverlay) {
                        recycleIfNeeded(root)
                        return@mapNotNull null
                    }
                    w to root
                }
                ?.sortedWith(
                    compareByDescending<Pair<AccessibilityWindowInfo, AccessibilityNodeInfo>> { it.first.isActive }
                        .thenByDescending { it.first.isFocused }
                        .thenByDescending { it.first.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                        .thenByDescending { it.first.layer }
                )
                ?.map { it.second }

            interactiveWindows?.forEach(::add)
            if (isEmpty()) {
                runCatching { service.rootInActiveWindow }.getOrNull()?.let(::add)
            }
        }

        // Read rootPackage BEFORE walk() because walk() may recycle root nodes on API 29-32
        val rootPackage = runCatching { roots.firstOrNull()?.packageName?.toString() }.getOrNull()

        fun collectChildLabels(parent: AccessibilityNodeInfo, maxDepthLeft: Int = 3, outLabels: MutableList<String>) {
            if (maxDepthLeft <= 0 || outLabels.size >= 4) return
            val count = runCatching { parent.childCount }.getOrDefault(0)
            for (i in 0 until count) {
                if (outLabels.size >= 4) break
                val child = runCatching { parent.getChild(i) }.getOrNull() ?: continue
                try {
                    val childSensitive = SensitiveNodeGuard.isSensitiveNode(child)
                    if (!childSensitive) {
                        val t = child.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        val d = child.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                        val lbl = t ?: d
                        if (lbl != null && lbl !in outLabels) {
                            outLabels.add(lbl.take(40))
                        }
                        if (runCatching { child.childCount }.getOrDefault(0) > 0) {
                            collectChildLabels(child, maxDepthLeft - 1, outLabels)
                        }
                    }
                } finally {
                    recycleIfNeeded(child)
                }
            }
        }

        fun hasAction(node: AccessibilityNodeInfo, actionId: Int): Boolean {
            return runCatching { node.actionList.any { it.id == actionId } }.getOrDefault(false)
        }

        fun walk(node: AccessibilityNodeInfo?, depth: Int, windowIdx: Int) {
            if (node == null || depth > maxDepth || out.size >= maxNodes) {
                recycleIfNeeded(node)
                return
            }

            var ownedByRefs = false
            try {
                val bounds = Rect().also { runCatching { node.getBoundsInScreen(it) } }
                val className = node.className?.toString()?.substringAfterLast('.')
                val viewId = node.viewIdResourceName?.substringAfter(":id/")
                val sensitive = SensitiveNodeGuard.isSensitiveNode(node)
                val rawText = if (sensitive) "[REDACTED_SENSITIVE]" else node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                val rawDesc = if (sensitive) "[REDACTED_SENSITIVE]" else node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                val rawHint = if (sensitive) null else node.hintText?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                val rawState = if (sensitive || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) null else node.stateDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }

                val dedupeKey = "$windowIdx|$depth|${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}|$className|$viewId|${rawText?.take(24)}|${rawDesc?.take(24)}"
                if (!visitedKeys.add(dedupeKey)) {
                    recycleIfNeeded(node)
                    return
                }

                val visible = node.isVisibleToUser &&
                    bounds.width() > 0 && bounds.height() > 0 &&
                    Rect.intersects(bounds, screenBounds)

                val isClickable = node.isClickable || hasAction(node, AccessibilityNodeInfo.ACTION_CLICK)
                val isLongClickable = node.isLongClickable || hasAction(node, AccessibilityNodeInfo.ACTION_LONG_CLICK)
                val isEditable = node.isEditable || hasAction(node, AccessibilityNodeInfo.ACTION_SET_TEXT)
                val isScrollable = node.isScrollable ||
                    hasAction(node, AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ||
                    hasAction(node, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                val interactive = isClickable || isLongClickable || isEditable || isScrollable || node.isCheckable || (node.isFocusable && (rawText != null || rawDesc != null || rawHint != null))

                val meaningful = visible && (interactive || rawText != null || rawDesc != null || rawHint != null)

                if (meaningful) {
                    var effectiveText = rawText
                    // Aggregate non-clickable child labels onto unlabeled clickable Compose/RecyclerView rows
                    if (effectiveText == null && rawDesc == null && isClickable && !sensitive && node.childCount > 0) {
                        val agg = mutableListOf<String>()
                        collectChildLabels(node, maxDepthLeft = 3, outLabels = agg)
                        if (agg.isNotEmpty()) {
                            effectiveText = agg.joinToString(" • ").take(80)
                        }
                    }

                    val id = nextId++
                    val checked = if (!node.isCheckable) {
                        null
                    } else if (Build.VERSION.SDK_INT >= 36) {
                        node.checked
                    } else {
                        if (node.isChecked) 1 else 0
                    }

                    out += UiNodeSnapshot(
                        id = id,
                        text = effectiveText,
                        contentDesc = rawDesc,
                        hintText = rawHint,
                        stateDesc = rawState,
                        viewId = viewId,
                        className = className,
                        bounds = bounds,
                        clickable = isClickable && !sensitive,
                        longClickable = isLongClickable && !sensitive,
                        editable = isEditable && !sensitive,
                        scrollable = isScrollable,
                        focusable = node.isFocusable,
                        checkedState = checked,
                        selected = node.isSelected,
                        enabled = node.isEnabled,
                        sensitive = sensitive,
                        depth = depth
                    )
                    refs[id] = node
                    ownedByRefs = true
                }

                // Never recurse into children of sensitive nodes
                if (!sensitive) {
                    val childCount = runCatching { node.childCount }.getOrDefault(0)
                    for (i in 0 until childCount) {
                        if (out.size >= maxNodes) break
                        val child = runCatching { node.getChild(i) }.getOrNull()
                        if (child != null) {
                            walk(child, depth + 1, windowIdx)
                        }
                    }
                }

                if (!ownedByRefs) recycleIfNeeded(node)
            } catch (t: Throwable) {
                if (!ownedByRefs) recycleIfNeeded(node)
                throw t
            }
        }

        roots.forEachIndexed { idx, root ->
            try {
                walk(root, 0, idx)
            } catch (t: Throwable) {
                for (j in idx + 1 until roots.size) {
                    recycleIfNeeded(roots[j])
                }
                refs.values.forEach(::recycleIfNeeded)
                refs.clear()
                throw t
            }
        }
        return UiTreeSnapshot(
            timestampMs = System.currentTimeMillis(),
            packageName = rootPackage,
            nodes = out,
            nodeRefs = refs
        )
    }

    @Suppress("DEPRECATION")
    private fun recycleIfNeeded(node: AccessibilityNodeInfo?) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching { node.recycle() }
        }
    }

    private fun escapeCompact(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\r", "\\r")
            .replace("\n", "\\n")

    /**
     * Compact indexed UI map optimized for Gemini's context window.
     */
    fun toCompactText(snapshot: UiTreeSnapshot): String = buildString {
        val safePkg = snapshot.packageName?.let(::escapeCompact) ?: "unknown"
        appendLine("pkg=$safePkg nodes=${snapshot.nodes.size}")
        for (n in snapshot.nodes) {
            val flags = buildList {
                if (n.sensitive) add("SENSITIVE_BLOCKED")
                if (n.clickable) add("click")
                if (n.longClickable) add("long")
                if (n.editable) add("edit")
                if (n.scrollable) add("scroll")
                if (n.checkedState != null) add("chk=${n.checkedState}")
                if (n.selected) add("sel")
                if (!n.enabled) add("dis")
            }.joinToString(",")
            val cleanText = n.text?.let(::escapeCompact)
            val cleanDesc = n.contentDesc?.let(::escapeCompact)
            val cleanHint = n.hintText?.let(::escapeCompact)
            val cleanState = n.stateDesc?.let(::escapeCompact)
            val cleanViewId = n.viewId?.let(::escapeCompact)
            val cleanClass = n.className?.let(::escapeCompact) ?: "View"
            val label = cleanText ?: cleanDesc ?: cleanHint ?: cleanViewId ?: ""
            val cx = n.bounds.centerX()
            val cy = n.bounds.centerY()
            append("[${n.id}] $cleanClass")
            if (label.isNotEmpty()) append(" \"${label.take(120)}\"")
            if (cleanDesc != null && cleanText != null && cleanDesc != cleanText) {
                append(" desc=\"${cleanDesc.take(80)}\"")
            }
            if (cleanHint != null && label != cleanHint) append(" hint=\"${cleanHint.take(48)}\"")
            if (cleanState != null) append(" state=\"${cleanState.take(36)}\"")
            if (cleanViewId != null) append(" id=$cleanViewId")
            if (flags.isNotEmpty()) append(" {$flags}")
            appendLine(" @($cx,$cy)")
        }
    }
}
