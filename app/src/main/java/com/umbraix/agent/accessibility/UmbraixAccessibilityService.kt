package com.umbraix.agent.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * In-process reactive bridge between UmbraixAccessibilityService and the Compose UI / ViewModel.
 */
object AccessibilityBridge {
    private const val DEFAULT_TREE_SUMMARY =
        "Enable Accessibility & tap Inspect UI Tree to preview live screen nodes."

    private val IGNORED_PACKAGES = setOf(
        "com.umbraix.agent",
        "com.android.systemui"
    )

    private val snapshotLock = Any()

    @Volatile
    private var serviceRef: WeakReference<UmbraixAccessibilityService>? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _lastActivePackage = MutableStateFlow("None")
    val lastActivePackage: StateFlow<String> = _lastActivePackage.asStateFlow()

    private val _lastTreeSummary = MutableStateFlow(DEFAULT_TREE_SUMMARY)
    val lastTreeSummary: StateFlow<String> = _lastTreeSummary.asStateFlow()

    private val _lastActionStatus = MutableStateFlow("Idle")
    val lastActionStatus: StateFlow<String> = _lastActionStatus.asStateFlow()

    @Volatile
    var lastSnapshot: UiTreeSnapshot? = null
        private set

    private fun acquireSnapshot(): UiTreeSnapshot? = synchronized(snapshotLock) {
        val snap = lastSnapshot ?: return null
        if (snap.acquire()) snap else null
    }

    private fun resolveScreenBounds(svc: UmbraixAccessibilityService): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = svc.getSystemService(WindowManager::class.java)
            wm?.currentWindowMetrics?.bounds?.let { Rect(it) }
                ?: run {
                    val dm = svc.resources.displayMetrics
                    Rect(0, 0, dm.widthPixels, dm.heightPixels)
                }
        } else {
            val dm = svc.resources.displayMetrics
            Rect(0, 0, dm.widthPixels, dm.heightPixels)
        }
    }

    private fun isImePackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        if (lower.contains(".inputmethod") || lower.contains(".ime") || lower.contains("gboard") || lower.contains("swiftkey") || lower.contains("honeyboard")) {
            return true
        }
        val svc = getService() ?: return false
        return runCatching {
            val imm = svc.getSystemService(InputMethodManager::class.java)
            imm?.enabledInputMethodList?.any { it.packageName == pkg } == true
        }.getOrDefault(false)
    }

    internal fun attach(service: UmbraixAccessibilityService) {
        serviceRef = WeakReference(service)
        _isConnected.value = true
        AgentKillSwitch.reset()
        _lastActionStatus.value = "Connected & Ready"
    }

    internal fun detach() {
        AgentKillSwitch.triggerAbort()
        val oldSnap = synchronized(snapshotLock) {
            lastSnapshot.also { lastSnapshot = null }
        }
        oldSnap?.release()
        serviceRef = null
        _isConnected.value = false
        _lastActivePackage.value = "None"
        _lastTreeSummary.value = DEFAULT_TREE_SUMMARY
        _lastActionStatus.value = "Disconnected"
    }

    internal fun onWindowChanged(pkg: String?) {
        if (pkg.isNullOrBlank()) return
        val selfPkg = getService()?.packageName
        if (pkg in IGNORED_PACKAGES || (selfPkg != null && pkg == selfPkg) || isImePackage(pkg)) {
            return
        }
        _lastActivePackage.value = pkg
    }

    fun getService(): UmbraixAccessibilityService? = serviceRef?.get()

    suspend fun captureScreenTree(): Result<String> = withContext(Dispatchers.IO) {
        val svc = getService()
            ?: return@withContext Result.failure(IllegalStateException("Accessibility Service is not connected."))
        try {
            val bounds = resolveScreenBounds(svc)
            val snap = UiTreeSerializer.capture(svc, bounds)
            val oldSnap = synchronized(snapshotLock) {
                lastSnapshot.also { lastSnapshot = snap }
            }
            oldSnap?.release()
            if (!snap.packageName.isNullOrBlank()) {
                onWindowChanged(snap.packageName)
            }
            val text = UiTreeSerializer.toCompactText(snap)
            _lastTreeSummary.value = text
            _lastActionStatus.value = "Captured ${snap.nodes.size} nodes (${snap.packageName ?: "unknown"})"
            Result.success(text)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _lastActionStatus.value = "Capture failed: ${t.message ?: "unknown error"}"
            Result.failure(t)
        }
    }

    fun inspectNodeContext(nodeId: Int): String {
        val svc = getService() ?: return ""
        val eng = svc.engine ?: return ""
        val snap = acquireSnapshot() ?: return ""
        return try {
            eng.inspectNodeContext(snap, nodeId)
        } finally {
            snap.release()
        }
    }

    fun inspectPointContext(x: Float, y: Float): String {
        if (!x.isFinite() || !y.isFinite()) return ""
        val snap = acquireSnapshot() ?: return ""
        return try {
            val xi = x.toInt()
            val yi = y.toInt()
            val matches = snap.nodes
                .filter { it.bounds.contains(xi, yi) && !it.sensitive }
                .sortedBy { it.bounds.width().toLong() * it.bounds.height().toLong() }
                .take(4)
            buildString {
                for (n in matches) {
                    n.text?.let { append(it).append(' ') }
                    n.contentDesc?.let { append(it).append(' ') }
                    n.hintText?.let { append(it).append(' ') }
                    n.viewId?.let { append(it).append(' ') }
                }
            }.trim()
        } finally {
            snap.release()
        }
    }

    fun inspectFocusedContext(): String {
        val svc = getService() ?: return ""
        val eng = svc.engine ?: return ""
        return eng.inspectFocusedContext()
    }

    suspend fun tapNode(nodeId: Int): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val snap = acquireSnapshot() ?: return ActionResult(false, "Capture UI tree first (/inspect)")
        val res = try {
            eng.tap(snap, nodeId)
        } finally {
            snap.release()
        }
        _lastActionStatus.value = res.message
        return res
    }

    suspend fun longPressNode(nodeId: Int): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val snap = acquireSnapshot() ?: return ActionResult(false, "Capture UI tree first (/inspect)")
        val res = try {
            eng.longPress(snap, nodeId)
        } finally {
            snap.release()
        }
        _lastActionStatus.value = res.message
        return res
    }

    suspend fun tapAt(x: Float, y: Float): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val res = eng.tapAt(x, y)
        _lastActionStatus.value = res.message
        return res
    }

    suspend fun typeIntoNode(nodeId: Int, text: String, submit: Boolean = false): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val snap = acquireSnapshot() ?: return ActionResult(false, "Capture UI tree first (/inspect)")
        val res = try {
            eng.typeText(snap, nodeId, text, submit)
        } finally {
            snap.release()
        }
        _lastActionStatus.value = res.message
        return res
    }

    suspend fun pressEnter(): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val res = eng.pressEnter()
        _lastActionStatus.value = res.message
        return res
    }

    suspend fun scroll(direction: ScrollDirection): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val bounds = resolveScreenBounds(svc)
        val res = eng.scroll(direction, bounds.width(), bounds.height())
        _lastActionStatus.value = res.message
        return res
    }

    fun performGlobal(action: Int, label: String): ActionResult {
        val svc = getService() ?: return ActionResult(false, "Accessibility Service not connected")
        val eng = svc.engine ?: return ActionResult(false, "Accessibility engine not initialized")
        val res = eng.globalAction(action, label)
        _lastActionStatus.value = res.message
        return res
    }

    suspend fun openApp(queryOrPackage: String, fallbackContext: Context? = null): ActionResult {
        val svc = getService()
        val eng = svc?.engine
        val res = if (eng != null) {
            eng.openApp(queryOrPackage)
        } else if (fallbackContext != null) {
            val launched = AccessibilityActionEngine.launchAppFromContext(fallbackContext, queryOrPackage)
            ActionResult(launched.first, launched.second)
        } else {
            ActionResult(false, "Accessibility Service not connected")
        }
        _lastActionStatus.value = res.message
        return res
    }
}

class UmbraixAccessibilityService : AccessibilityService() {

    @Volatile
    var engine: AccessibilityActionEngine? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        engine = AccessibilityActionEngine(this)
        AccessibilityBridge.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            AccessibilityBridge.onWindowChanged(event.packageName?.toString())
        }
    }

    override fun onInterrupt() {
        AgentKillSwitch.triggerAbort()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AccessibilityBridge.detach()
        engine = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        AccessibilityBridge.detach()
        engine = null
        super.onDestroy()
    }
}
