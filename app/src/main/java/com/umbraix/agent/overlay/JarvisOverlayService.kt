package com.umbraix.agent.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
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
import com.umbraix.agent.data.KeyVault
import com.umbraix.agent.ui.components.JarvisCoreOrb
import com.umbraix.agent.ui.components.JarvisOrbState
import com.umbraix.agent.ui.components.UmbraixIcons
import com.umbraix.agent.ui.theme.UmbraixTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

object OverlayStateBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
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
    private var pillView: ComposeView? = null
    private var pillParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsSpecialUseForeground()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val showEdgeGlow = intent?.getBooleanExtra(EXTRA_EDGE_GLOW, KeyVault(this).getEdgeGlowEnabled()) ?: true
        attachOverlayWindows(showEdgeGlow)
        OverlayStateBus.setRunning(true)

        return START_STICKY
    }

    private fun startAsSpecialUseForeground() {
        val channelId = CHANNEL_ID
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            channelId,
            "Umbraix Floating Jarvis",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the floating Jarvis orb and Stop/Takeover pill active over other apps"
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

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Umbraix Jarvis Overlay Active")
            .setContentText("Tap Stop anytime to dismiss the floating orb & edge glow.")
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Overlay", stopIntent)
            .build()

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

    private fun attachOverlayWindows(showEdgeGlow: Boolean) {
        detachOverlayWindows()

        val themeMode = KeyVault(this).getThemeMode()
        val useDynamic = KeyVault(this).getUseDynamicColor()

        // 1. Touch-passthrough full-screen AGSL edge glow
        if (showEdgeGlow) {
            val glowParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            val glowCompose = ComposeView(this).apply {
                setViewTreeLifecycleOwner(this@JarvisOverlayService)
                setViewTreeViewModelStoreOwner(this@JarvisOverlayService)
                setViewTreeSavedStateRegistryOwner(this@JarvisOverlayService)
                setContent {
                    EdgeGlowOverlay()
                }
            }
            runCatching {
                windowManager.addView(glowCompose, glowParams)
                edgeGlowView = glowCompose
            }
        }

        // 2. Draggable edge-snapping Jarvis Orb & Stop/Takeover Pill
        val displayWidth = resources.displayMetrics.widthPixels
        val initialY = (resources.displayMetrics.heightPixels * 0.28f).roundToInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = displayWidth - 180
            y = initialY
        }
        pillParams = params

        val pillCompose = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@JarvisOverlayService)
            setViewTreeViewModelStoreOwner(this@JarvisOverlayService)
            setViewTreeSavedStateRegistryOwner(this@JarvisOverlayService)
            setContent {
                UmbraixTheme(themeMode = themeMode, useDynamicColor = useDynamic) {
                    FloatingJarvisPill(
                        onDragBy = { dx, dy ->
                            pillParams?.let { p ->
                                p.x += dx.roundToInt()
                                p.y += dy.roundToInt()
                                runCatching { windowManager.updateViewLayout(this, p) }
                            }
                        },
                        onDragEnd = {
                            pillParams?.let { p ->
                                val screenW = resources.displayMetrics.widthPixels
                                val margin = (12 * resources.displayMetrics.density).roundToInt()
                                p.x = if (p.x + (width / 2) < screenW / 2) {
                                    margin
                                } else {
                                    (screenW - width - margin).coerceAtLeast(margin)
                                }
                                runCatching { windowManager.updateViewLayout(this, p) }
                            }
                        },
                        onOpenApp = { launchMainActivity(startVoice = false) },
                        onVoiceCommand = { launchMainActivity(startVoice = true) },
                        onStop = { stopSelf() }
                    )
                }
            }
        }
        runCatching {
            windowManager.addView(pillCompose, params)
            pillView = pillCompose
        }
    }

    private fun launchMainActivity(startVoice: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_START_VOICE, startVoice)
        }
        startActivity(intent)
    }

    private fun detachOverlayWindows() {
        pillView?.let { runCatching { windowManager.removeView(it) } }
        pillView = null
        edgeGlowView?.let { runCatching { windowManager.removeView(it) } }
        edgeGlowView = null
    }

    override fun onDestroy() {
        detachOverlayWindows()
        OverlayStateBus.setRunning(false)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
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

        fun start(context: Context, edgeGlow: Boolean) {
            val intent = Intent(context, JarvisOverlayService::class.java).apply {
                putExtra(EXTRA_EDGE_GLOW, edgeGlow)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisOverlayService::class.java))
        }
    }
}

@Composable
private fun FloatingJarvisPill(
    onDragBy: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onOpenApp: () -> Unit,
    onVoiceCommand: () -> Unit,
    onStop: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = if (expanded) RoundedCornerShape(28.dp) else CircleShape,
        color = Color(0xEC11131A),
        border = BorderStroke(1.2.dp, Color(0xFF4F6BF7).copy(alpha = 0.65f)),
        shadowElevation = 10.dp,
        modifier = Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragEnd = onDragEnd,
                onDrag = { change, dragAmount ->
                    change.consume()
                    onDragBy(dragAmount.x, dragAmount.y)
                }
            )
        }
    ) {
        AnimatedContent(targetState = expanded, label = "jarvisPillExpand") { isExpanded ->
            if (!isExpanded) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    JarvisCoreOrb(
                        state = JarvisOrbState.OVERLAY_ACTIVE,
                        size = 46.dp,
                        onClick = { expanded = true }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JarvisCoreOrb(
                        state = JarvisOrbState.OVERLAY_ACTIVE,
                        size = 38.dp,
                        onClick = { expanded = false }
                    )
                    Surface(
                        onClick = {
                            expanded = false
                            onVoiceCommand()
                        },
                        shape = CircleShape,
                        color = Color(0xFF2563EB)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = UmbraixIcons.Mic,
                                contentDescription = "Voice",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Ask",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            expanded = false
                            onOpenApp()
                        },
                        shape = CircleShape,
                        color = Color(0xFF242836)
                    ) {
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFE5E9F5),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                    Surface(
                        onClick = onStop,
                        shape = CircleShape,
                        color = Color(0xFFDC2626)
                    ) {
                        Text(
                            text = "Stop",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }
    }
}
