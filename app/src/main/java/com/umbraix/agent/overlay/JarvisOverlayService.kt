package com.umbraix.agent.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.umbraix.agent.MainActivity
import com.umbraix.agent.R
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.data.KeyVault
import com.umbraix.agent.data.ThemeMode
import com.umbraix.agent.safety.ActionSafetyGate
import com.umbraix.agent.safety.PendingConfirmation
import com.umbraix.agent.safety.RiskLevel
import com.umbraix.agent.ui.components.JarvisCoreOrb
import com.umbraix.agent.ui.components.JarvisOrbState
import com.umbraix.agent.ui.components.StatusBadge
import com.umbraix.agent.ui.components.StatusTone
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.theme.LocalSemanticColors
import com.umbraix.agent.ui.theme.LocalUmbraixChrome
import com.umbraix.agent.ui.theme.UmbraixTheme
import com.umbraix.agent.vision.ScreenVisionService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

enum class OverlayMode {
    COLLAPSED_ORB,
    ACTIVE_DOCK,
    AGENT_RUNNING
}

sealed interface OverlayAction {
    data object ToggleLive : OverlayAction
    data object ToggleMute : OverlayAction
    data object StopAgent : OverlayAction
    data object StopVision : OverlayAction
    data object StopAll : OverlayAction
}

data class AgentProgressState(
    val isRunning: Boolean = false,
    val currentStep: Int = 0,
    val maxSteps: Int = 10,
    val statusText: String = ""
)

data class LiveBubbleState(
    val statusLabel: String = "",
    val messageText: String = "",
    val isError: Boolean = false
) {
    val isVisible: Boolean get() = statusLabel.isNotBlank() || messageText.isNotBlank()
}

object OverlayStateBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _overlayMode = MutableStateFlow(OverlayMode.COLLAPSED_ORB)
    val overlayMode: StateFlow<OverlayMode> = _overlayMode.asStateFlow()

    private val _edgeGlowEnabled = MutableStateFlow(true)
    val edgeGlowEnabled: StateFlow<Boolean> = _edgeGlowEnabled.asStateFlow()

    private val _edgeGlowIntensity = MutableStateFlow(KeyVault.DEFAULT_EDGE_GLOW_INTENSITY)
    val edgeGlowIntensity: StateFlow<Float> = _edgeGlowIntensity.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _useDynamicColor = MutableStateFlow(true)
    val useDynamicColor: StateFlow<Boolean> = _useDynamicColor.asStateFlow()

    private val _isLiveActive = MutableStateFlow(false)
    val isLiveActive: StateFlow<Boolean> = _isLiveActive.asStateFlow()

    private val _isLiveMuted = MutableStateFlow(false)
    val isLiveMuted: StateFlow<Boolean> = _isLiveMuted.asStateFlow()

    private val _isVisionActive = MutableStateFlow(false)
    val isVisionActive: StateFlow<Boolean> = _isVisionActive.asStateFlow()

    private val _voiceAmplitude = MutableStateFlow(0f)
    val voiceAmplitude: StateFlow<Float> = _voiceAmplitude.asStateFlow()

    private val _agentProgress = MutableStateFlow(AgentProgressState())
    val agentProgress: StateFlow<AgentProgressState> = _agentProgress.asStateFlow()

    private val _liveBubble = MutableStateFlow(LiveBubbleState())
    val liveBubble: StateFlow<LiveBubbleState> = _liveBubble.asStateFlow()

    private val _shutdownAllEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val shutdownAllEvents: SharedFlow<Unit> = _shutdownAllEvents.asSharedFlow()

    private val _overlayActions = MutableSharedFlow<OverlayAction>(extraBufferCapacity = 8)
    val overlayActions: SharedFlow<OverlayAction> = _overlayActions.asSharedFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    fun setOverlayMode(mode: OverlayMode) {
        _overlayMode.value = mode
    }

    fun setEdgeGlowConfig(enabled: Boolean, intensity: Float) {
        _edgeGlowEnabled.value = enabled
        _edgeGlowIntensity.value = intensity.coerceIn(0.25f, 1.5f)
    }

    fun updateTheme(themeMode: ThemeMode, useDynamicColor: Boolean) {
        _themeMode.value = themeMode
        _useDynamicColor.value = useDynamicColor
    }

    fun updateLiveStatus(active: Boolean, muted: Boolean, amplitude: Float = 0f) {
        _isLiveActive.value = active
        _isLiveMuted.value = muted
        _voiceAmplitude.value = amplitude.coerceIn(0f, 1f)
        if (!active && _overlayMode.value == OverlayMode.ACTIVE_DOCK && !_agentProgress.value.isRunning) {
            // Keep dock if user explicitly opened it, otherwise leave as-is
        }
    }

    fun updateVisionActive(active: Boolean) {
        _isVisionActive.value = active
    }

    fun emitAction(action: OverlayAction) {
        _overlayActions.tryEmit(action)
    }

    fun emitShutdownAll() {
        _shutdownAllEvents.tryEmit(Unit)
    }

    fun updateAgentProgress(progress: AgentProgressState) {
        _agentProgress.value = progress
        if (progress.isRunning) {
            _overlayMode.value = OverlayMode.AGENT_RUNNING
        } else if (_overlayMode.value == OverlayMode.AGENT_RUNNING) {
            _overlayMode.value = if (_isLiveActive.value) OverlayMode.ACTIVE_DOCK else OverlayMode.COLLAPSED_ORB
        }
    }

    fun updateLiveBubble(state: LiveBubbleState) {
        _liveBubble.value = state
    }
}

class JarvisOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private var edgeGlowView: ComposeView? = null
    private var topPillView: ComposeView? = null
    private var dockView: ComposeView? = null
    private var pillView: ComposeView? = null
    private var topParams: WindowManager.LayoutParams? = null
    private var dockParams: WindowManager.LayoutParams? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var snapAnimation: SpringAnimation? = null
    private var snappedToRight: Boolean = true
    private var isShuttingDown: Boolean = false
    private var screenReceiverRegistered: Boolean = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                    }
                    if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (!isShuttingDown && lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
                        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAndRemoveNotification()
            stopSelf()
            return START_NOT_STICKY
        }

        startAsSpecialUseForeground().onFailure {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopAndRemoveNotification()
            stopSelf()
            return START_NOT_STICKY
        }

        isShuttingDown = false
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        } else if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        val edgeGlowDefault = KeyVault.getEdgeGlowEnabledDirect(this)
        val showEdgeGlow = intent?.getBooleanExtra(EXTRA_EDGE_GLOW, edgeGlowDefault) ?: edgeGlowDefault
        OverlayStateBus.setEdgeGlowConfig(showEdgeGlow, KeyVault.getEdgeGlowIntensityDirect(this))
        OverlayStateBus.updateTheme(
            themeMode = KeyVault.getThemeModeDirect(this),
            useDynamicColor = KeyVault.getUseDynamicColorDirect(this)
        )

        if (pillView == null || dockView == null) {
            attachOverlayWindows()
        }
        OverlayStateBus.setRunning(pillView != null || dockView != null)

        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val safe = getSafeWindowBounds()
        val marginPx = (12 * resources.displayMetrics.density).roundToInt()

        topPillView?.let { v ->
            topParams?.let { tp ->
                if (v.isAttachedToWindow) {
                    tp.y = computeTopY(safe)
                    runCatching { windowManager.updateViewLayout(v, tp) }
                }
            }
        }

        dockView?.let { v ->
            dockParams?.let { dp ->
                if (v.isAttachedToWindow) {
                    dp.y = computeDockY(safe)
                    runCatching { windowManager.updateViewLayout(v, dp) }
                }
            }
        }

        val view = pillView ?: return
        val params = pillParams ?: return
        if (!view.isAttachedToWindow) return
        val w = view.width.coerceAtLeast(1)
        val h = view.height.coerceAtLeast(1)
        params.x = if (snappedToRight) {
            (safe.right - w - marginPx).coerceAtLeast(safe.left + marginPx)
        } else {
            (safe.left + marginPx).coerceAtMost((safe.right - w - marginPx).coerceAtLeast(safe.left + marginPx))
        }
        params.y = params.y.coerceIn(safe.top + marginPx, (safe.bottom - h - marginPx).coerceAtLeast(safe.top + marginPx))
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun startAsSpecialUseForeground(): Result<Unit> {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Umbraix Floating Jarvis",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the floating Umbraix orb, live dock, and Stop pill active over other apps"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)

        val openAppIntent = PendingIntent.getActivity(
            this,
            101,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, JarvisOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_umbraix)
            .setContentTitle("Umbraix Overlay Active")
            .setContentText("Tap Stop anytime to abort actions and dismiss the overlay.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop & Abort", stopIntent)
            .build()

        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun getSafeWindowBounds(): Rect {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val ime = metrics.windowInsets.getInsets(WindowInsets.Type.ime())
            Rect(
                bounds.left + insets.left,
                bounds.top + insets.top,
                (bounds.right - insets.right).coerceAtLeast(bounds.left + insets.left + 1),
                (bounds.bottom - maxOf(insets.bottom, ime.bottom)).coerceAtLeast(bounds.top + insets.top + 1)
            )
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        }
    }

    private fun applyCutoutMode(params: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION")
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun computeTopY(bounds: Rect): Int {
        val marginTopPx = (8 * resources.displayMetrics.density).roundToInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            bounds.top + marginTopPx
        } else {
            marginTopPx
        }
    }

    private fun computeDockY(bounds: Rect): Int {
        val marginBottomPx = (16 * resources.displayMetrics.density).roundToInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val screenBottom = windowManager.currentWindowMetrics.bounds.bottom
            val bottomInset = (screenBottom - bounds.bottom).coerceAtLeast(0)
            bottomInset + marginBottomPx
        } else {
            marginBottomPx
        }
    }

    private fun attachOverlayWindows() {
        detachOverlayWindows()

        val initialSafe = getSafeWindowBounds()
        OverlayStateBus.updateTheme(
            themeMode = KeyVault.getThemeModeDirect(this),
            useDynamicColor = KeyVault.getUseDynamicColorDirect(this)
        )

        // 1. Full-screen feathered edge glow window
        val glowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            applyCutoutMode(this)
        }

        val glowCompose = ComposeView(this).apply {
            visibility = View.GONE
            attachLifecycleOwners()
            setContent {
                val themeMode by OverlayStateBus.themeMode.collectAsState()
                val useDynamic by OverlayStateBus.useDynamicColor.collectAsState()
                UmbraixTheme(themeMode = themeMode, useDynamicColor = useDynamic) {
                    val enabled by OverlayStateBus.edgeGlowEnabled.collectAsState()
                    val intensity by OverlayStateBus.edgeGlowIntensity.collectAsState()
                    val progress by OverlayStateBus.agentProgress.collectAsState()
                    val bubble by OverlayStateBus.liveBubble.collectAsState()
                    val liveActive by OverlayStateBus.isLiveActive.collectAsState()
                    val amp by OverlayStateBus.voiceAmplitude.collectAsState()
                    val pendingSafety by ActionSafetyGate.pendingConfirmation.collectAsState()
                    val active = enabled && (liveActive || progress.isRunning || bubble.isVisible || pendingSafety != null)
                    val isError = bubble.isError || pendingSafety?.riskLevel == RiskLevel.CRITICAL

                    val visibleState = remember { MutableTransitionState(false) }
                    visibleState.targetState = active
                    val transition = rememberTransition(visibleState, label = "edgeGlowTransition")
                    LaunchedEffect(transition.isRunning, visibleState.currentState, visibleState.targetState) {
                        val keepVisible = visibleState.targetState || visibleState.currentState || transition.isRunning
                        this@apply.visibility = if (keepVisible) View.VISIBLE else View.GONE
                    }
                    transition.AnimatedVisibility(
                        visible = { it },
                        enter = fadeIn(tween(durationMillis = 260)),
                        exit = fadeOut(tween(durationMillis = 320))
                    ) {
                        EdgeGlowOverlay(
                            isError = isError,
                            isActive = true,
                            intensity = intensity,
                            audioLevel = amp
                        )
                    }
                }
            }
        }
        runCatching {
            windowManager.addView(glowCompose, glowParams)
            edgeGlowView = glowCompose
        }

        // 2. Top status pill ("Live with Umbraix") shown when Live is active
        val newTopParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN else 0),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = computeTopY(initialSafe)
            applyCutoutMode(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
        topParams = newTopParams

        val topCompose = ComposeView(this).apply {
            visibility = View.GONE
            attachLifecycleOwners()
            setContent {
                val themeMode by OverlayStateBus.themeMode.collectAsState()
                val useDynamic by OverlayStateBus.useDynamicColor.collectAsState()
                UmbraixTheme(themeMode = themeMode, useDynamicColor = useDynamic) {
                    val liveActive by OverlayStateBus.isLiveActive.collectAsState()
                    val amp by OverlayStateBus.voiceAmplitude.collectAsState()
                    val visibleState = remember { MutableTransitionState(false) }
                    visibleState.targetState = liveActive
                    val transition = rememberTransition(visibleState, label = "topPillTransition")
                    LaunchedEffect(transition.isRunning, visibleState.currentState, visibleState.targetState) {
                        val keepVisible = visibleState.targetState || visibleState.currentState || transition.isRunning
                        this@apply.visibility = if (keepVisible) View.VISIBLE else View.GONE
                    }
                    transition.AnimatedVisibility(
                        visible = { it },
                        enter = fadeIn() + scaleIn(initialScale = 0.9f),
                        exit = fadeOut() + scaleOut(targetScale = 0.9f)
                    ) {
                        TopLiveStatusPill(
                            amplitude = amp,
                            onClick = { OverlayStateBus.setOverlayMode(OverlayMode.ACTIVE_DOCK) }
                        )
                    }
                }
            }
        }
        runCatching {
            windowManager.addView(topCompose, newTopParams)
            topPillView = topCompose
        }

        // 3. Bottom capsule dock window (WRAP_CONTENT so transparent sides never block touches)
        //    Also hosts the floating Safety Confirmation card so background agent tasks never hang silently.
        val newDockParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN else 0),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = computeDockY(initialSafe)
            applyCutoutMode(this)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
        dockParams = newDockParams

        val dockCompose = ComposeView(this).apply {
            visibility = View.GONE
            attachLifecycleOwners()
            setContent {
                val themeMode by OverlayStateBus.themeMode.collectAsState()
                val useDynamic by OverlayStateBus.useDynamicColor.collectAsState()
                UmbraixTheme(themeMode = themeMode, useDynamicColor = useDynamic) {
                    val mode by OverlayStateBus.overlayMode.collectAsState()
                    val liveActive by OverlayStateBus.isLiveActive.collectAsState()
                    val liveMuted by OverlayStateBus.isLiveMuted.collectAsState()
                    val visionActive by OverlayStateBus.isVisionActive.collectAsState()
                    val bubble by OverlayStateBus.liveBubble.collectAsState()
                    val amp by OverlayStateBus.voiceAmplitude.collectAsState()
                    val progress by OverlayStateBus.agentProgress.collectAsState()
                    val pendingSafety by ActionSafetyGate.pendingConfirmation.collectAsState()
                    val showDockControls = mode == OverlayMode.ACTIVE_DOCK
                    val showDockWindow = showDockControls || pendingSafety != null

                    val visibleState = remember { MutableTransitionState(false) }
                    visibleState.targetState = showDockWindow
                    val transition = rememberTransition(visibleState, label = "dockTransition")
                    LaunchedEffect(transition.isRunning, visibleState.currentState, visibleState.targetState) {
                        val keepVisible = visibleState.targetState || visibleState.currentState || transition.isRunning
                        this@apply.visibility = if (keepVisible) View.VISIBLE else View.GONE
                    }
                    transition.AnimatedVisibility(
                        visible = { it },
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 }
                    ) {
                        BottomGeminiLiveDock(
                            showDockControls = showDockControls,
                            pendingSafety = pendingSafety,
                            liveActive = liveActive,
                            liveMuted = liveMuted,
                            visionActive = visionActive,
                            agentRunning = progress.isRunning,
                            bubble = bubble,
                            amplitude = amp,
                            onOpenApp = { launchMainActivity(startVoice = false, requestVision = false) },
                            onShareScreen = {
                                if (visionActive) {
                                    OverlayStateBus.emitAction(OverlayAction.StopVision)
                                } else {
                                    launchMainActivity(startVoice = false, requestVision = true)
                                }
                            },
                            onToggleLive = {
                                if (liveActive) {
                                    OverlayStateBus.emitAction(OverlayAction.ToggleLive)
                                } else {
                                    launchMainActivity(startVoice = false, requestVision = false, startLive = true)
                                }
                            },
                            onToggleMute = { OverlayStateBus.emitAction(OverlayAction.ToggleMute) },
                            onStopAll = {
                                OverlayStateBus.emitAction(OverlayAction.StopAll)
                                OverlayStateBus.setOverlayMode(OverlayMode.COLLAPSED_ORB)
                            },
                            onCloseOverlay = {
                                OverlayStateBus.emitShutdownAll()
                                stopAndRemoveNotification()
                                stopSelf()
                            },
                            onCollapse = {
                                OverlayStateBus.setOverlayMode(OverlayMode.COLLAPSED_ORB)
                            }
                        )
                    }
                }
            }
        }
        runCatching {
            windowManager.addView(dockCompose, newDockParams)
            dockView = dockCompose
        }

        // 4. Draggable compact frosted orb / running agent pill
        val marginPx = (12 * resources.displayMetrics.density).roundToInt()
        val orbSizePx = (62 * resources.displayMetrics.density).roundToInt()
        val initialY = initialSafe.bottom - orbSizePx - (148 * resources.displayMetrics.density).roundToInt()
        snappedToRight = true

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (initialSafe.right - orbSizePx - marginPx).coerceAtLeast(initialSafe.left + marginPx)
            y = initialY.coerceIn(
                initialSafe.top + marginPx,
                (initialSafe.bottom - orbSizePx - marginPx).coerceAtLeast(initialSafe.top + marginPx)
            )
            applyCutoutMode(this)
        }
        pillParams = params

        val pillCompose = ComposeView(this).apply {
            attachLifecycleOwners()
            addOnLayoutChangeListener { v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                val newW = right - left
                val oldW = oldRight - oldLeft
                val newH = bottom - top
                val oldH = oldBottom - oldTop
                if ((newW > 0 && newW != oldW) || (newH > 0 && newH != oldH)) {
                    pillParams?.let { p ->
                        val bounds = getSafeWindowBounds()
                        val minX = bounds.left + marginPx
                        val maxX = (bounds.right - newW - marginPx).coerceAtLeast(minX)
                        val minY = bounds.top + marginPx
                        val maxY = (bounds.bottom - newH - marginPx).coerceAtLeast(minY)
                        val nextX = if (snappedToRight) maxX else minX
                        val nextY = p.y.coerceIn(minY, maxY)
                        if (nextX != p.x || nextY != p.y) {
                            p.x = nextX
                            p.y = nextY
                            post {
                                if (v.isAttachedToWindow && pillView === v) {
                                    runCatching { windowManager.updateViewLayout(v, p) }
                                }
                            }
                        }
                    }
                }
            }

            setContent {
                val themeMode by OverlayStateBus.themeMode.collectAsState()
                val useDynamic by OverlayStateBus.useDynamicColor.collectAsState()
                UmbraixTheme(themeMode = themeMode, useDynamicColor = useDynamic) {
                    val mode by OverlayStateBus.overlayMode.collectAsState()
                    val liveActive by OverlayStateBus.isLiveActive.collectAsState()
                    val progress by OverlayStateBus.agentProgress.collectAsState()
                    val showCollapsed = progress.isRunning || mode != OverlayMode.ACTIVE_DOCK

                    val visibleState = remember { MutableTransitionState(showCollapsed) }
                    visibleState.targetState = showCollapsed
                    val transition = rememberTransition(visibleState, label = "pillTransition")
                    LaunchedEffect(transition.isRunning, visibleState.currentState, visibleState.targetState) {
                        val keepVisible = visibleState.targetState || visibleState.currentState || transition.isRunning
                        this@apply.visibility = if (keepVisible) View.VISIBLE else View.GONE
                    }
                    transition.AnimatedVisibility(
                        visible = { it },
                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                        exit = fadeOut() + scaleOut(targetScale = 0.85f)
                    ) {
                        CollapsedOrbAndAgentPill(
                            progress = progress,
                            liveActive = liveActive,
                            onDragBy = { dx, dy ->
                                snapAnimation?.cancel()
                                pillParams?.let { p ->
                                    val bounds = getSafeWindowBounds()
                                    val maxX = (bounds.right - width - marginPx).coerceAtLeast(bounds.left + marginPx)
                                    val maxY = (bounds.bottom - height - marginPx).coerceAtLeast(bounds.top + marginPx)
                                    p.x = (p.x + dx.roundToInt()).coerceIn(bounds.left + marginPx, maxX)
                                    p.y = (p.y + dy.roundToInt()).coerceIn(bounds.top + marginPx, maxY)
                                    if (this@apply.isAttachedToWindow && pillView === this@apply) {
                                        runCatching { windowManager.updateViewLayout(this@apply, p) }
                                    }
                                }
                            },
                            onDragEnd = { velocityX ->
                                pillParams?.let { p ->
                                    val bounds = getSafeWindowBounds()
                                    val minX = bounds.left + marginPx
                                    val maxX = (bounds.right - width - marginPx).coerceAtLeast(minX)
                                    snappedToRight = p.x + (width / 2) >= bounds.centerX() || velocityX > 900f
                                    if (velocityX < -900f) snappedToRight = false
                                    val targetX = if (snappedToRight) maxX else minX
                                    animatePillToX(this@apply, p, targetX, minX, maxX, velocityX)
                                }
                            },
                            onExpandDock = { OverlayStateBus.setOverlayMode(OverlayMode.ACTIVE_DOCK) },
                            onOpenApp = { launchMainActivity(startVoice = false, requestVision = false) },
                            onAbortAgent = { AgentKillSwitch.triggerAbort() }
                        )
                    }
                }
            }
        }
        runCatching {
            windowManager.addView(pillCompose, params)
            pillView = pillCompose
        }
    }

    private fun ComposeView.attachLifecycleOwners() {
        setViewTreeLifecycleOwner(this@JarvisOverlayService)
        setViewTreeViewModelStoreOwner(this@JarvisOverlayService)
        setViewTreeSavedStateRegistryOwner(this@JarvisOverlayService)
    }

    private fun animatePillToX(
        view: ComposeView,
        params: WindowManager.LayoutParams,
        targetX: Int,
        minX: Int,
        maxX: Int,
        startVelocityPxPerSec: Float
    ) {
        snapAnimation?.cancel()
        val animScale = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        if (animScale == 0f) {
            params.x = targetX.coerceIn(minX, maxX)
            if (view.isAttachedToWindow && pillView === view) {
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            return
        }
        val holder = FloatValueHolder(params.x.toFloat())
        val spring = SpringAnimation(holder).apply {
            setStartVelocity(startVelocityPxPerSec.coerceIn(-4000f, 4000f))
            setSpring(
                SpringForce(targetX.toFloat())
                    .setDampingRatio(0.8f)
                    .setStiffness(380f)
            )
            addUpdateListener { _, value, _ ->
                params.x = value.roundToInt().coerceIn(minX, maxX)
                if (view.isAttachedToWindow && pillView === view) {
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
            }
        }
        snapAnimation = spring
        spring.start()
    }

    private fun launchMainActivity(
        startVoice: Boolean,
        requestVision: Boolean,
        startLive: Boolean = false
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (startVoice) putExtra(EXTRA_START_VOICE, true)
            if (requestVision) putExtra(EXTRA_REQUEST_VISION, true)
            if (startLive) putExtra(EXTRA_START_LIVE, true)
        }
        runCatching { startActivity(intent) }
    }

    private fun detachOverlayWindows() {
        snapAnimation?.cancel()
        snapAnimation = null
        listOf(pillView, dockView, topPillView, edgeGlowView).forEach { v ->
            v?.let { runCatching { windowManager.removeView(it) } }
        }
        pillView = null
        dockView = null
        topPillView = null
        edgeGlowView = null
        pillParams = null
        dockParams = null
        topParams = null
    }

    private fun shutdownEverything() {
        if (isShuttingDown) return
        isShuttingDown = true
        shutdownGlobalState(this)
    }

    private fun stopAndRemoveNotification() {
        shutdownEverything()
        detachOverlayWindows()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { stopForeground(true) }
        }
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
        OverlayStateBus.setRunning(false)
    }

    override fun onDestroy() {
        stopAndRemoveNotification()
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "umbraix_jarvis_overlay"
        private const val NOTIFICATION_ID = 3001
        const val ACTION_STOP = "com.umbraix.agent.overlay.STOP"
        const val EXTRA_EDGE_GLOW = "extra_edge_glow"
        const val EXTRA_START_VOICE = "extra_start_voice"
        const val EXTRA_REQUEST_VISION = "extra_request_vision"
        const val EXTRA_START_LIVE = "extra_start_live"

        private fun shutdownGlobalState(context: Context) {
            AgentKillSwitch.triggerAbort()
            ScreenVisionService.stop(context)
            OverlayStateBus.updateAgentProgress(AgentProgressState(isRunning = false))
            OverlayStateBus.updateLiveBubble(LiveBubbleState())
            OverlayStateBus.updateLiveStatus(active = false, muted = false, amplitude = 0f)
            OverlayStateBus.updateVisionActive(false)
            OverlayStateBus.setOverlayMode(OverlayMode.COLLAPSED_ORB)
            OverlayStateBus.emitShutdownAll()
        }

        fun start(context: Context, edgeGlow: Boolean) {
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                putExtra(EXTRA_EDGE_GLOW, edgeGlow)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            shutdownGlobalState(context)
            context.stopService(Intent(context, JarvisOverlayService::class.java))
        }
    }
}

private data class OverlayChrome(
    val isDark: Boolean,
    val surface: Color,
    val border: Color,
    val controlContainer: Color,
    val content: Color,
    val contentMuted: Color
)

@Composable
private fun rememberOverlayChrome(): OverlayChrome {
    val appChrome = LocalUmbraixChrome.current
    return remember(appChrome.isDark, appChrome.isAmoled) {
        when {
            appChrome.isAmoled -> OverlayChrome(
                isDark = true,
                surface = Color(0xF70A0A0D),
                border = Color(0xFF2C2C34),
                controlContainer = Color(0xFF19191E),
                content = Color(0xFFF5F5F7),
                contentMuted = Color(0xFFA0A0AB)
            )
            appChrome.isDark -> OverlayChrome(
                isDark = true,
                surface = Color(0xF5232328),
                border = Color(0xFF3A3A42),
                controlContainer = Color(0xFF313138),
                content = Color(0xFFF2F2F5),
                contentMuted = Color(0xFFB4B4BE)
            )
            else -> OverlayChrome(
                isDark = false,
                surface = Color(0xF7FAFAFB),
                border = Color(0xFFDDE0E6),
                controlContainer = Color(0xFFECEEF3),
                content = Color(0xFF1E1E24),
                contentMuted = Color(0xFF565864)
            )
        }
    }
}

@Composable
private fun OverlaySafetyConfirmationCard(
    request: PendingConfirmation,
    maxWidthDp: androidx.compose.ui.unit.Dp,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = LocalSemanticColors.current
    val chrome = rememberOverlayChrome()
    val isCritical = request.riskLevel == RiskLevel.CRITICAL
    val accentBorder = if (isCritical) scheme.error.copy(alpha = 0.55f) else chrome.border

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = chrome.surface,
        border = BorderStroke(1.dp, accentBorder),
        shadowElevation = 8.dp,
        modifier = Modifier.widthIn(min = 260.dp, max = maxWidthDp.coerceAtMost(380.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (isCritical) scheme.error else semantic.warning,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isCritical) "Confirm Critical Action" else "Approve Sensitive Action",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = chrome.content,
                    modifier = Modifier.weight(1f)
                )
            }
            StatusBadge(
                label = "${request.riskLevel.label} · ${request.toolName}",
                tone = if (isCritical) StatusTone.ERROR else StatusTone.WARNING
            )
            Text(
                text = request.summary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = chrome.content,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = request.reason,
                style = MaterialTheme.typography.bodySmall,
                color = chrome.contentMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDeny,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Deny", color = chrome.contentMuted, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onApprove,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = if (isCritical) {
                        ButtonDefaults.buttonColors(
                            containerColor = scheme.error,
                            contentColor = scheme.onError
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = scheme.primary,
                            contentColor = scheme.onPrimary
                        )
                    }
                ) {
                    Text(
                        text = if (isCritical) "Approve Action" else "Approve",
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun TopLiveStatusPill(
    amplitude: Float,
    onClick: () -> Unit
) {
    val chrome = rememberOverlayChrome()
    val scheme = MaterialTheme.colorScheme
    val infiniteTransition = rememberInfiniteTransition(label = "topPillWave")
    val phaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "topPillWavePhase"
    )
    val safeAmp = amplitude.coerceIn(0f, 1f)

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = chrome.surface,
        border = BorderStroke(1.dp, chrome.border),
        shadowElevation = 6.dp,
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Canvas(modifier = Modifier.size(width = 20.dp, height = 16.dp)) {
                val midY = size.height / 2f
                val bars = listOf(0.45f, 1.0f, 0.72f, 0.42f)
                val step = size.width / (bars.size + 1)
                val minHeightPx = 3.dp.toPx()
                val strokePx = 2.4.dp.toPx()
                val phase = phaseState.value
                bars.forEachIndexed { idx, base ->
                    val wave = 0.5f + 0.5f * sin(phase + idx * 1.15f)
                    val factor = 0.30f + safeAmp * 0.45f + wave * (0.14f + safeAmp * 0.22f)
                    val h = (size.height * (0.20f + base * factor))
                        .coerceIn(minHeightPx, size.height)
                    val x = step * (idx + 1)
                    drawLine(
                        color = scheme.primary,
                        start = Offset(x, midY - h / 2f),
                        end = Offset(x, midY + h / 2f),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }
            }
            Text(
                text = "Live with Umbraix",
                style = MaterialTheme.typography.labelLarge,
                color = chrome.content,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BottomGeminiLiveDock(
    showDockControls: Boolean,
    pendingSafety: PendingConfirmation?,
    liveActive: Boolean,
    liveMuted: Boolean,
    visionActive: Boolean,
    agentRunning: Boolean,
    bubble: LiveBubbleState,
    amplitude: Float,
    onOpenApp: () -> Unit,
    onShareScreen: () -> Unit,
    onToggleLive: () -> Unit,
    onToggleMute: () -> Unit,
    onStopAll: () -> Unit,
    onCloseOverlay: () -> Unit,
    onCollapse: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val chrome = rememberOverlayChrome()
    val maxWidthDp = (LocalConfiguration.current.screenWidthDp - 24).coerceAtLeast(260).dp
    val waveScale = 1f + amplitude.coerceIn(0f, 1f) * 0.27f

    Column(
        modifier = Modifier.padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Floating Safety Confirmation Card above dock when an agent action needs approval
        AnimatedVisibility(
            visible = pendingSafety != null,
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f)
        ) {
            pendingSafety?.let { req ->
                OverlaySafetyConfirmationCard(
                    request = req,
                    maxWidthDp = maxWidthDp,
                    onApprove = { ActionSafetyGate.resolve(true) },
                    onDeny = { ActionSafetyGate.resolve(false) }
                )
            }
        }

        if (showDockControls) {
            // Floating Live Caption Bubble above dock
            AnimatedVisibility(
                visible = bubble.isVisible,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f)
            ) {
                Surface(
                    onClick = onOpenApp,
                    shape = RoundedCornerShape(22.dp),
                    color = if (bubble.isError) scheme.errorContainer else chrome.surface,
                    border = if (bubble.isError) null else BorderStroke(1.dp, chrome.border),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(max = maxWidthDp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 18.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bubble.messageText.ifBlank { bubble.statusLabel },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (bubble.isError) scheme.onErrorContainer else chrome.content,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(
                            onClick = { OverlayStateBus.updateLiveBubble(LiveBubbleState()) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss caption",
                                tint = if (bubble.isError) scheme.onErrorContainer else chrome.contentMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Context action chip row above capsule: dedicated red Stop pill when active + Share screen pill
            val anySessionActive = liveActive || visionActive || agentRunning
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (anySessionActive) {
                    val stopLabel = when {
                        liveActive && visionActive -> "Stop Live & Vision"
                        liveActive -> "Stop Live"
                        visionActive -> "Stop Vision"
                        else -> "Stop Agent"
                    }
                    Surface(
                        onClick = onStopAll,
                        shape = CircleShape,
                        color = scheme.errorContainer,
                        border = BorderStroke(1.dp, scheme.error.copy(alpha = 0.45f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier.heightIn(min = 42.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Stop,
                                contentDescription = null,
                                tint = scheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stopLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onErrorContainer,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                if (!anySessionActive) {
                    Surface(
                        onClick = onShareScreen,
                        shape = CircleShape,
                        color = chrome.surface,
                        border = BorderStroke(1.dp, chrome.border),
                        shadowElevation = 4.dp,
                        modifier = Modifier.heightIn(min = 42.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Visibility,
                                contentDescription = null,
                                tint = chrome.content,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Share screen",
                                style = MaterialTheme.typography.labelLarge,
                                color = chrome.content,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Surface(
                    onClick = onCloseOverlay,
                    shape = CircleShape,
                    color = chrome.surface,
                    border = BorderStroke(1.dp, chrome.border),
                    shadowElevation = 4.dp,
                    modifier = Modifier.heightIn(min = 42.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = chrome.contentMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Close orb",
                            style = MaterialTheme.typography.labelLarge,
                            color = chrome.contentMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Bottom Capsule Control Bar: [+] [Vision] [Live Orb] [MicMute] [X]
            Surface(
                shape = CircleShape,
                color = chrome.surface,
                border = BorderStroke(1.dp, chrome.border),
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = onOpenApp,
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = chrome.controlContainer,
                            contentColor = chrome.content
                        )
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Open Umbraix", modifier = Modifier.size(20.dp))
                    }

                    FilledTonalIconButton(
                        onClick = onShareScreen,
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (visionActive) scheme.primaryContainer else chrome.controlContainer,
                            contentColor = if (visionActive) scheme.onPrimaryContainer else chrome.content
                        )
                    ) {
                        Icon(
                            imageVector = if (visionActive) UmbraixIcons.Visibility else UmbraixIcons.VisibilityOff,
                            contentDescription = "Toggle screen share",
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Theme-harmonized center Live Orb button
                    Surface(
                        onClick = onToggleLive,
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 2.dp
                    ) {
                        Box(
                            modifier = Modifier.size(width = 72.dp, height = 42.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val glowBrush = Brush.linearGradient(
                                    colors = if (liveActive) {
                                        listOf(scheme.primary, scheme.tertiary, scheme.secondary)
                                    } else {
                                        listOf(
                                            scheme.primaryContainer,
                                            scheme.secondaryContainer,
                                            chrome.controlContainer
                                        )
                                    }
                                )
                                drawRoundRect(brush = glowBrush)
                            }
                            if (liveActive) {
                                Icon(
                                    imageVector = UmbraixIcons.Waveform,
                                    contentDescription = "End Live",
                                    tint = scheme.onPrimary,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .graphicsLayer {
                                            scaleX = waveScale
                                            scaleY = waveScale
                                        }
                                )
                            } else {
                                Text(
                                    text = "Live",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onToggleMute,
                        enabled = liveActive,
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (liveMuted) scheme.errorContainer else chrome.controlContainer,
                            contentColor = if (liveMuted) scheme.onErrorContainer else chrome.content
                        )
                    ) {
                        Icon(
                            imageVector = if (liveMuted) UmbraixIcons.MicOff else UmbraixIcons.Mic,
                            contentDescription = if (liveMuted) "Unmute microphone" else "Mute microphone",
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = onCollapse,
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = chrome.controlContainer,
                            contentColor = chrome.content
                        )
                    ) {
                        Icon(UmbraixIcons.ChevronDown, contentDescription = "Collapse dock", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsedOrbAndAgentPill(
    progress: AgentProgressState,
    liveActive: Boolean,
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onExpandDock: () -> Unit,
    onOpenApp: () -> Unit,
    onAbortAgent: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val chrome = rememberOverlayChrome()
    val velocityTracker = remember { VelocityTracker() }

    Row(
        modifier = Modifier
            .padding(6.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { velocityTracker.resetTracking() },
                    onDragEnd = { onDragEnd(velocityTracker.calculateVelocity().x) },
                    onDragCancel = { onDragEnd(0f) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        onDragBy(dragAmount.x, dragAmount.y)
                    }
                )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (progress.isRunning) {
            Surface(
                shape = CircleShape,
                color = chrome.surface,
                border = BorderStroke(1.dp, chrome.border),
                shadowElevation = 6.dp,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JarvisCoreOrb(
                        state = JarvisOrbState.THINKING,
                        size = 44.dp,
                        onClick = onOpenApp
                    )
                    StatusBadge(
                        label = "${progress.currentStep}/${progress.maxSteps}",
                        tone = StatusTone.INFO
                    )
                    Text(
                        text = progress.statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = chrome.content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp)
                    )
                    FilledTonalButton(
                        onClick = onAbortAgent,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.errorContainer,
                            contentColor = scheme.onErrorContainer
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Stop", maxLines = 1, softWrap = false)
                    }
                }
            }
        } else {
            val pulseDotAlpha = if (liveActive) {
                val infiniteTransition = rememberInfiniteTransition(label = "orbLiveDot")
                infiniteTransition.animateFloat(
                    initialValue = 0.4f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "orbLiveDotAlpha"
                ).value
            } else {
                0f
            }

            Surface(
                onClick = onExpandDock,
                shape = CircleShape,
                color = chrome.surface,
                border = BorderStroke(1.dp, chrome.border),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .widthIn(min = 50.dp)
                    .semantics { contentDescription = "Open Umbraix overlay controls" }
            ) {
                Box(
                    modifier = Modifier.size(50.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = UmbraixIcons.Spark,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    if (liveActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 9.dp, end = 9.dp)
                                .size(8.dp)
                                .graphicsLayer { alpha = pulseDotAlpha }
                                .background(scheme.tertiary, CircleShape)
                        )
                    }
                }
            }
        }
    }
}
