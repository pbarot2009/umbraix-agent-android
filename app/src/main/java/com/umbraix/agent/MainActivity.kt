package com.umbraix.agent

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.umbraix.agent.overlay.JarvisOverlayService
import com.umbraix.agent.ui.UmbraixApp
import com.umbraix.agent.ui.UmbraixViewModel
import com.umbraix.agent.ui.theme.UmbraixTheme
import com.umbraix.agent.vision.ScreenVisionService
import com.umbraix.agent.vision.VisionFrameBus

class MainActivity : ComponentActivity() {

    private val viewModel: UmbraixViewModel by viewModels()

    private data class PendingIntentAction(
        val id: Long,
        val startVoice: Boolean,
        val requestVision: Boolean,
        val startLive: Boolean
    )

    private var pendingIntentSeq by mutableLongStateOf(0L)
    private var pendingIntentAction by mutableStateOf<PendingIntentAction?>(null)
    private var externalSnackbarMessage by mutableStateOf<String?>(null)

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!viewModel.startInAppVoice()) {
                postFeedback("Could not initialize microphone")
            }
        } else {
            postFeedback("Microphone permission is required for Umbraix Voice")
        }
    }

    private val liveAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleLiveSession()
        } else {
            postFeedback("Microphone permission is required for Gemini Live")
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshOverlayReadiness()
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenVisionService.start(this, result.resultCode, data)
        } else {
            postFeedback("Screen Vision permission cancelled")
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        enqueueIncomingIntent(intent)

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(pendingIntentAction?.id) {
                val action = pendingIntentAction ?: return@LaunchedEffect
                pendingIntentAction = null
                if (action.startVoice) {
                    startNativeVoice()
                }
                if (action.requestVision && !VisionFrameBus.telemetry.value.isCapturing) {
                    toggleScreenVision()
                }
                if (action.startLive) {
                    toggleLiveWithPermission()
                }
            }

            UmbraixTheme(
                themeMode = uiState.themeMode,
                useDynamicColor = uiState.useDynamicColor
            ) {
                UmbraixApp(
                    viewModel = viewModel,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    heightSizeClass = windowSizeClass.heightSizeClass,
                    onStartInAppVoice = ::startNativeVoice,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onToggleScreenVision = ::toggleScreenVision,
                    onToggleLiveSession = ::toggleLiveWithPermission,
                    externalMessage = externalSnackbarMessage,
                    onConsumeExternalMessage = { externalSnackbarMessage = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enqueueIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshOverlayReadiness()
    }

    private fun postFeedback(message: String) {
        externalSnackbarMessage = message
    }

    private fun enqueueIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val startVoice = intent.getBooleanExtra(JarvisOverlayService.EXTRA_START_VOICE, false)
        val requestVision = intent.getBooleanExtra(JarvisOverlayService.EXTRA_REQUEST_VISION, false)
        val startLive = intent.getBooleanExtra(JarvisOverlayService.EXTRA_START_LIVE, false)
        if (!startVoice && !requestVision && !startLive) return

        if (startVoice) intent.removeExtra(JarvisOverlayService.EXTRA_START_VOICE)
        if (requestVision) intent.removeExtra(JarvisOverlayService.EXTRA_REQUEST_VISION)
        if (startLive) intent.removeExtra(JarvisOverlayService.EXTRA_START_LIVE)

        pendingIntentSeq += 1L
        pendingIntentAction = PendingIntentAction(
            id = pendingIntentSeq,
            startVoice = startVoice,
            requestVision = requestVision,
            startLive = startLive
        )
    }

    private fun toggleScreenVision() {
        if (VisionFrameBus.telemetry.value.isCapturing) {
            ScreenVisionService.stop(this)
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val captureIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        runCatching {
            screenCaptureLauncher.launch(captureIntent)
        }.onFailure {
            postFeedback("Could not start screen capture prompt")
        }
    }

    private fun toggleLiveWithPermission() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.toggleLiveSession()
        } else {
            liveAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startNativeVoice() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            if (!viewModel.startInAppVoice()) {
                postFeedback("Microphone is busy or unavailable")
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
