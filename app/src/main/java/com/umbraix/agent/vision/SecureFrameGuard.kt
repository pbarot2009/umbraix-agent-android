package com.umbraix.agent.vision

import android.graphics.Bitmap
import android.os.Build
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-logic privacy & resolution helper for Phase 5 Screen Vision.
 *
 * Detects FLAG_SECURE / blacked-out frames by sampling a 20x20 grid inside the central
 * content area (excluding top 10% status bar and bottom 10% gesture/nav bar where
 * non-secure system UI icons remain visible even when a banking/UPI app is active).
 */
object SecureFrameGuard {
    private const val GRID_STEPS = 20
    private const val LUMA_CHANNEL_THRESHOLD = 10
    private const val BLACK_RATIO_THRESHOLD = 0.96f
    const val REQUIRED_CONSECUTIVE_BLACK_FRAMES = 2

    /**
     * Computes an even-aligned capture resolution capped at [maxEdge] pixels while
     * preserving the screen aspect ratio.
     */
    fun computeTargetSize(screenWidth: Int, screenHeight: Int, maxEdge: Int = 1024): Pair<Int, Int> {
        val safeW = screenWidth.coerceAtLeast(2)
        val safeH = screenHeight.coerceAtLeast(2)
        val longest = max(safeW, safeH)
        val scale = if (longest > maxEdge) maxEdge.toFloat() / longest.toFloat() else 1f
        val targetW = ((safeW * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
        val targetH = ((safeH * scale).roundToInt() and 1.inv()).coerceAtLeast(2)
        return targetW to targetH
    }

    /**
     * Checks whether the central content area (10%..90% vertically, 5%..95% horizontally)
     * of a Bitmap is near-black, indicating a FLAG_SECURE protected window or blank screen.
     */
    fun isBitmapContentBlack(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled) return true
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return true

        val source = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return true
        } else {
            bitmap
        }
        return try {
            val pixels = IntArray(w * h)
            source.getPixels(pixels, 0, w, 0, 0, w, h)
            isPixelArrayContentBlack(pixels, w, h)
        } finally {
            if (source !== bitmap) source.recycle()
        }
    }

    /**
     * JVM-testable overload operating on raw ARGB_8888 pixel arrays.
     */
    fun isPixelArrayContentBlack(pixels: IntArray, width: Int, height: Int): Boolean {
        if (width < 4 || height < 4 || pixels.size < width * height) return true

        val startX = (width * 0.05f).toInt().coerceIn(0, width - 1)
        val endX = (width * 0.95f).toInt().coerceIn(startX + 1, width)
        val startY = (height * 0.10f).toInt().coerceIn(0, height - 1)
        val endY = (height * 0.90f).toInt().coerceIn(startY + 1, height)

        val stepX = ((endX - startX) / GRID_STEPS).coerceAtLeast(1)
        val stepY = ((endY - startY) / GRID_STEPS).coerceAtLeast(1)

        var total = 0
        var black = 0
        var y = startY
        while (y < endY) {
            val rowOffset = y * width
            var x = startX
            while (x < endX) {
                val pixel = pixels[rowOffset + x]
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (max(r, max(g, b)) <= LUMA_CHANNEL_THRESHOLD) {
                    black++
                }
                total++
                x += stepX
            }
            y += stepY
        }
        if (total == 0) return true
        return (black.toFloat() / total.toFloat()) >= BLACK_RATIO_THRESHOLD
    }
}

/**
 * 2-frame debounce tracker so transient AMOLED fade-outs don't flicker the FLAG_SECURE shield.
 */
class SecureScreenDebouncer(
    private val requiredConsecutiveFrames: Int = SecureFrameGuard.REQUIRED_CONSECUTIVE_BLACK_FRAMES
) {
    private var consecutiveBlackCount = 0
    private var currentlySecure = false

    fun onFrameEvaluated(isBlack: Boolean): Boolean {
        if (isBlack) {
            consecutiveBlackCount++
            if (consecutiveBlackCount >= requiredConsecutiveFrames) {
                currentlySecure = true
            }
        } else {
            consecutiveBlackCount = 0
            currentlySecure = false
        }
        return currentlySecure
    }

    fun reset() {
        consecutiveBlackCount = 0
        currentlySecure = false
    }
}
