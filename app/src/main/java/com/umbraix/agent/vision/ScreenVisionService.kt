package com.umbraix.agent.vision

import android.app.Activity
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
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.umbraix.agent.MainActivity
import com.umbraix.agent.R
import com.umbraix.agent.data.KeyVault
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

/**
 * Phase 5 dedicated MediaProjection Foreground Service (1 FPS Screen Vision).
 *
 * Strictly follows Android 14–16 lifecycle rules:
 * 1. Dedicated `mediaProjection` FGS (separate from JarvisOverlayService's `specialUse`).
 * 2. Calls `startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)` BEFORE `getMediaProjection()`.
 * 3. Registers `MediaProjection.Callback` BEFORE `createVirtualDisplay()`.
 * 4. Throttles `ImageReader` to 1 FPS, fixes `rowStride` padding, detects `FLAG_SECURE` black frames,
 *    and pauses processing while the screen is off.
 */
class ScreenVisionService : Service() {

    private val stateLock = Any()

    @Volatile private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var captureWidth: Int = 720
    private var captureHeight: Int = 1280
    private var densityDpi: Int = 320
    private var lastFrameElapsedMs: Long = 0L
    private val secureDebouncer = SecureScreenDebouncer()
    @Volatile private var isStopping: Boolean = false
    @Volatile private var isScreenInteractive: Boolean = true
    @Volatile private var jpegQuality: Int = KeyVault.DEFAULT_VISION_JPEG_QUALITY
    private var lastNotifState: String = ""
    private var screenReceiverRegistered: Boolean = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenInteractive = false
                Intent.ACTION_SCREEN_ON -> isScreenInteractive = true
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopServiceAndNotification("Stopped by system or user")
            stopSelf()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            val (scaledW, scaledH) = SecureFrameGuard.computeTargetSize(width, height, MAX_CAPTURE_EDGE)
            val needsResize = synchronized(stateLock) {
                !isStopping && mediaProjection != null && (scaledW != captureWidth || scaledH != captureHeight)
            }
            if (needsResize) {
                recreateImageReaderAndSurface(scaledW, scaledH)
            }
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            if (!isVisible) {
                updateNotificationIfChanged("Vision active — waiting for visible content")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceAndNotification("Off")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = runCatching {
                    intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                }.getOrDefault(Activity.RESULT_CANCELED)
                val resultData: Intent? = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(EXTRA_RESULT_DATA)
                    }
                }.getOrNull()

                // Validate projection token BEFORE calling startForeground(MEDIA_PROJECTION)
                // to avoid SecurityException on Android 14+ for invalid/unexpected intents.
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopServiceAndNotification("Screen capture permission denied")
                    stopSelf()
                    return START_NOT_STICKY
                }

                // Step 1: Must enter foreground BEFORE acquiring MediaProjection
                ensureNotificationChannel()
                val notif = buildNotification("Starting 1 FPS Screen Vision…")
                val fgResult = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notif,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notif)
                    }
                }
                if (fgResult.isFailure) {
                    stopServiceAndNotification("Could not enter foreground: ${fgResult.exceptionOrNull()?.javaClass?.simpleName}")
                    stopSelf()
                    return START_NOT_STICKY
                }
                lastNotifState = "Starting 1 FPS Screen Vision…"

                jpegQuality = KeyVault.getVisionJpegQualityDirect(this)
                // Step 2: Acquire MediaProjection AFTER startForeground() returns
                startProjection(resultCode, resultData)
            }
            else -> {
                stopServiceAndNotification("Off")
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopServiceAndNotification("Off")
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        super.onDestroy()
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        // Only release capture resources on restart — NEVER drop startForeground() here!
        releaseCaptureResources("Restarting…")
        synchronized(stateLock) {
            isStopping = false
            secureDebouncer.reset()
            lastFrameElapsedMs = 0L
        }

        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            manager.getMediaProjection(resultCode, resultData)
        } catch (e: Exception) {
            stopServiceAndNotification("Projection blocked: ${e.message}")
            stopSelf()
            return
        }

        if (projection == null) {
            stopServiceAndNotification("Could not initialize MediaProjection")
            stopSelf()
            return
        }

        val (screenW, screenH, dpi) = resolveDisplayMetrics()
        val (targetW, targetH) = SecureFrameGuard.computeTargetSize(screenW, screenH, MAX_CAPTURE_EDGE)

        val thread = HandlerThread("umbraix-vision-1fps").apply { start() }
        val handler = Handler(thread.looper)

        // Step 3: Register callback BEFORE createVirtualDisplay() (required on Android 14+)
        val callbackOk = runCatching {
            projection.registerCallback(projectionCallback, handler)
        }.isSuccess
        if (!callbackOk) {
            runCatching { projection.stop() }
            runCatching { thread.quitSafely() }
            stopServiceAndNotification("Could not register MediaProjection callback")
            stopSelf()
            return
        }

        val reader = runCatching { createConfiguredImageReader(targetW, targetH, handler) }.getOrNull()
        if (reader == null) {
            runCatching { projection.unregisterCallback(projectionCallback) }
            runCatching { projection.stop() }
            runCatching { thread.quitSafely() }
            stopServiceAndNotification("Could not create ImageReader")
            stopSelf()
            return
        }

        var shouldAbort = false
        synchronized(stateLock) {
            if (isStopping) {
                shouldAbort = true
            } else {
                mediaProjection = projection
                captureThread = thread
                captureHandler = handler
                densityDpi = dpi
                captureWidth = targetW
                captureHeight = targetH
                imageReader = reader
            }
        }
        if (shouldAbort) {
            runCatching { reader.close() }
            runCatching { projection.unregisterCallback(projectionCallback) }
            runCatching { projection.stop() }
            runCatching { thread.quitSafely() }
            return
        }

        // Step 4: Create VirtualDisplay OUTSIDE stateLock to avoid deadlocks with callbacks/stop
        val vd = runCatching {
            projection.createVirtualDisplay(
                "UmbraixScreenVision",
                targetW,
                targetH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        }.getOrNull()
        if (vd == null) {
            releaseCaptureResources("VirtualDisplay creation failed")
            stopSelf()
            return
        }

        var stoppedMidCreate = false
        synchronized(stateLock) {
            if (isStopping || mediaProjection !== projection) {
                stoppedMidCreate = true
            } else {
                virtualDisplay = vd
            }
        }
        if (stoppedMidCreate) {
            runCatching { vd.release() }
            return
        }

        VisionFrameBus.onStarted("${targetW}×${targetH}")
        updateNotificationIfChanged("Live 1 FPS Vision (${targetW}×${targetH}) • Tap Stop to end")
    }

    private fun recreateImageReaderAndSurface(width: Int, height: Int) {
        val handler: Handler
        val vd: VirtualDisplay
        val dpi: Int
        val oldReader: ImageReader?
        val newReader: ImageReader
        synchronized(stateLock) {
            if (isStopping || mediaProjection == null) return
            handler = captureHandler ?: return
            vd = virtualDisplay ?: return
            dpi = densityDpi
            oldReader = imageReader
            val created = runCatching { createConfiguredImageReader(width, height, handler) }.getOrNull() ?: return
            newReader = created
            imageReader = created
            captureWidth = width
            captureHeight = height
        }

        val swapped = runCatching {
            vd.resize(width, height, dpi)
            vd.surface = newReader.surface
        }.isSuccess

        if (!swapped) {
            synchronized(stateLock) {
                if (imageReader === newReader) {
                    imageReader = oldReader
                }
            }
            runCatching {
                newReader.setOnImageAvailableListener(null, null)
                newReader.close()
            }
            return
        }

        runCatching {
            oldReader?.setOnImageAvailableListener(null, null)
            oldReader?.close()
        }
    }

    private fun createConfiguredImageReader(
        width: Int,
        height: Int,
        handler: Handler
    ): ImageReader {
        return ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).apply {
            setOnImageAvailableListener({ reader ->
                val image = try {
                    reader.acquireLatestImage()
                } catch (_: Exception) {
                    null
                } ?: return@setOnImageAvailableListener

                try {
                    if (isStopping || !isScreenInteractive || mediaProjection == null) {
                        return@setOnImageAvailableListener
                    }

                    val now = SystemClock.elapsedRealtime()
                    // Throttle processing to 1 FPS (1000 ms) while still draining latest buffer
                    if (now - lastFrameElapsedMs < FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                    lastFrameElapsedMs = now

                    val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                    val buffer = plane.buffer ?: return@setOnImageAvailableListener
                    val pixelStride = plane.pixelStride
                    val rowStride = plane.rowStride
                    val imgW = image.width
                    val imgH = image.height
                    if (pixelStride <= 0 || imgW <= 0 || imgH <= 0) return@setOnImageAvailableListener

                    val rowPadding = (rowStride - pixelStride * imgW).coerceAtLeast(0)
                    val cleanBitmap = if (rowPadding % pixelStride == 0) {
                        val paddedWidth = imgW + rowPadding / pixelStride
                        val paddedBitmap = Bitmap.createBitmap(paddedWidth, imgH, Bitmap.Config.ARGB_8888)
                        try {
                            buffer.rewind()
                            paddedBitmap.copyPixelsFromBuffer(buffer)
                            if (rowPadding > 0) {
                                Bitmap.createBitmap(paddedBitmap, 0, 0, imgW, imgH).also {
                                    paddedBitmap.recycle()
                                }
                            } else {
                                paddedBitmap
                            }
                        } catch (t: Throwable) {
                            paddedBitmap.recycle()
                            throw t
                        }
                    } else {
                        if (pixelStride != 4) return@setOnImageAvailableListener
                        val rowBytes = imgW * pixelStride
                        val tightBytes = ByteArray(rowBytes * imgH)
                        val rowBuf = ByteArray(rowBytes)
                        buffer.rewind()
                        for (y in 0 until imgH) {
                            val rowPos = y * rowStride
                            if (rowPos + rowBytes > buffer.limit()) break
                            buffer.position(rowPos)
                            buffer.get(rowBuf, 0, rowBytes)
                            System.arraycopy(rowBuf, 0, tightBytes, y * rowBytes, rowBytes)
                        }
                        val bmp = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
                        try {
                            bmp.copyPixelsFromBuffer(ByteBuffer.wrap(tightBytes))
                            bmp
                        } catch (t: Throwable) {
                            bmp.recycle()
                            throw t
                        }
                    }

                    try {
                        val isBlack = SecureFrameGuard.isBitmapContentBlack(cleanBitmap)
                        val isSecure = synchronized(stateLock) {
                            if (isStopping) return@setOnImageAvailableListener
                            secureDebouncer.onFrameEvaluated(isBlack)
                        }
                        val wasSecure = VisionFrameBus.telemetry.value.isSecureScreenDetected
                        if (isSecure) {
                            VisionFrameBus.onSecureFramePaused()
                            if (!wasSecure) {
                                updateNotificationIfChanged("Paused — FLAG_SECURE protected screen detected")
                            }
                        } else if (!isBlack) {
                            val quality = jpegQuality.coerceIn(40, 95)
                            val out = ByteArrayOutputStream(48 * 1024)
                            cleanBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                            val jpegBytes = out.toByteArray()
                            VisionFrameBus.onNormalFrame(jpegBytes, imgW, imgH, now)
                            if (wasSecure) {
                                updateNotificationIfChanged("Live 1 FPS Vision (${imgW}×${imgH}) • Tap Stop to end")
                            }
                        }
                    } finally {
                        cleanBitmap.recycle()
                    }
                } catch (_: IllegalStateException) {
                    // Image buffer closed concurrently during shutdown
                } catch (_: Throwable) {
                    // Ignore single bad frame without crashing capture thread
                } finally {
                    runCatching { image.close() }
                }
            }, handler)
        }
    }

    private fun resolveDisplayMetrics(): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dpi = resources.configuration.densityDpi.coerceAtLeast(160)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            Triple(bounds.width(), bounds.height(), dpi)
        } else {
            val dm = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Triple(dm.widthPixels, dm.heightPixels, dpi)
        }
    }

    private fun releaseCaptureResources(reason: String) {
        val oldHandler: Handler?
        val oldVd: VirtualDisplay?
        val oldReader: ImageReader?
        val oldProjection: MediaProjection?
        val oldThread: HandlerThread?

        synchronized(stateLock) {
            oldHandler = captureHandler
            oldVd = virtualDisplay
            oldReader = imageReader
            oldProjection = mediaProjection
            oldThread = captureThread

            captureHandler = null
            virtualDisplay = null
            imageReader = null
            mediaProjection = null
            captureThread = null
            secureDebouncer.reset()
        }

        runCatching { oldHandler?.removeCallbacksAndMessages(null) }
        runCatching { oldVd?.release() }
        runCatching {
            oldReader?.setOnImageAvailableListener(null, null)
            oldReader?.close()
        }
        runCatching {
            oldProjection?.unregisterCallback(projectionCallback)
            oldProjection?.stop()
        }
        runCatching { oldThread?.quitSafely() }

        VisionFrameBus.onStopped(reason)
    }

    private fun stopServiceAndNotification(reason: String) {
        synchronized(stateLock) {
            isStopping = true
            lastNotifState = ""
        }
        releaseCaptureResources(reason)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { stopForeground(true) }
        }
        cancelNotificationExplicitly()
    }

    private fun cancelNotificationExplicitly() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Umbraix Screen Vision (1 FPS)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while Umbraix Agent sees your screen at 1 FPS"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            501,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            502,
            Intent(this, ScreenVisionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_umbraix)
            .setContentTitle("Umbraix Screen Vision")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Vision", stopIntent)
            .build()
    }

    private fun updateNotificationIfChanged(statusText: String) {
        synchronized(stateLock) {
            if (isStopping || mediaProjection == null || lastNotifState == statusText) return
            lastNotifState = statusText
        }
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification(statusText))
        }
    }

    companion object {
        private const val CHANNEL_ID = "umbraix_screen_vision"
        private const val NOTIFICATION_ID = 5005
        private const val FRAME_INTERVAL_MS = 1000L
        private const val MAX_CAPTURE_EDGE = 1024

        const val ACTION_START = "com.umbraix.agent.vision.ACTION_START"
        const val ACTION_STOP = "com.umbraix.agent.vision.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, ScreenVisionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ScreenVisionService::class.java))
            }
        }
    }
}
