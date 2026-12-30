package com.umbraix.agent.vision

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VisionTelemetry(
    val isCapturing: Boolean = false,
    val isSecureScreenDetected: Boolean = false,
    val frameCount: Long = 0L,
    val lastFrameSizeKb: Int = 0,
    val lastFrameDimensions: String = "Not started",
    val lastFrameTimestampMs: Long = 0L,
    val statusMessage: String = "Off"
)

/**
 * In-process bridge exposing live 1 FPS JPEG frames and telemetry from [ScreenVisionService]
 * to the ViewModel and UI. Synchronizes frame buffer updates with telemetry and returns
 * defensive copies from [getLatestSafeFrame] so concurrent Base64 encoding is never corrupted.
 */
object VisionFrameBus {
    private const val STALE_FRAME_TIMEOUT_MS = 15_000L
    private val frameLock = Any()

    private val _telemetry = MutableStateFlow(VisionTelemetry())
    val telemetry: StateFlow<VisionTelemetry> = _telemetry.asStateFlow()

    private var latestJpeg: ByteArray? = null
    private var lastFrameElapsedMs: Long = 0L

    private fun clearFrameBufferLocked() {
        val old = latestJpeg
        latestJpeg = null
        lastFrameElapsedMs = 0L
        old?.fill(0)
    }

    fun onStarted(dimensions: String) {
        synchronized(frameLock) {
            clearFrameBufferLocked()
            _telemetry.value = VisionTelemetry(
                isCapturing = true,
                isSecureScreenDetected = false,
                frameCount = 0L,
                lastFrameSizeKb = 0,
                lastFrameDimensions = dimensions,
                lastFrameTimestampMs = 0L,
                statusMessage = "Live (1 FPS • $dimensions)"
            )
        }
    }

    fun onNormalFrame(jpegBytes: ByteArray, width: Int, height: Int, timestampMs: Long) {
        val kb = (jpegBytes.size / 1024).coerceAtLeast(1)
        val elapsedNow = SystemClock.elapsedRealtime()
        synchronized(frameLock) {
            val old = latestJpeg
            latestJpeg = jpegBytes.copyOf()
            lastFrameElapsedMs = elapsedNow
            if (old !== jpegBytes) old?.fill(0)
            _telemetry.update { prev ->
                prev.copy(
                    isCapturing = true,
                    isSecureScreenDetected = false,
                    frameCount = prev.frameCount + 1,
                    lastFrameSizeKb = kb,
                    lastFrameDimensions = "${width}×${height}",
                    lastFrameTimestampMs = timestampMs,
                    statusMessage = "Live • 1 FPS • ${width}×${height} (${kb} KB)"
                )
            }
        }
    }

    fun onSecureFramePaused() {
        synchronized(frameLock) {
            clearFrameBufferLocked()
            _telemetry.update { prev ->
                prev.copy(
                    isCapturing = true,
                    isSecureScreenDetected = true,
                    lastFrameTimestampMs = 0L,
                    statusMessage = "Paused — FLAG_SECURE protected screen detected"
                )
            }
        }
    }

    fun onStopped(reason: String = "Off") {
        synchronized(frameLock) {
            clearFrameBufferLocked()
            _telemetry.value = VisionTelemetry(
                isCapturing = false,
                isSecureScreenDetected = false,
                statusMessage = reason
            )
        }
    }

    /**
     * Returns a defensive copy of the latest non-sensitive JPEG frame, or null if capture is off,
     * stale (>15s), or paused due to FLAG_SECURE.
     */
    fun getLatestSafeFrame(): ByteArray? = synchronized(frameLock) {
        val state = _telemetry.value
        if (!state.isCapturing || state.isSecureScreenDetected) return null
        if (lastFrameElapsedMs <= 0L) return null
        val ageMs = SystemClock.elapsedRealtime() - lastFrameElapsedMs
        if (ageMs < 0L || ageMs > STALE_FRAME_TIMEOUT_MS) {
            clearFrameBufferLocked()
            return null
        }
        latestJpeg?.copyOf()
    }
}
