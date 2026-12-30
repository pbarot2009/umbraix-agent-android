package com.umbraix.agent

import com.umbraix.agent.vision.SecureFrameGuard
import com.umbraix.agent.vision.SecureScreenDebouncer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionGuardTest {

    @Test
    fun computesEvenAlignedScaledDimensions() {
        val (w1, h1) = SecureFrameGuard.computeTargetSize(1080, 2400, maxEdge = 1024)
        assertEquals(0, w1 % 2)
        assertEquals(0, h1 % 2)
        assertEquals(1024, h1)
        assertTrue(w1 in 458..462)

        val (w2, h2) = SecureFrameGuard.computeTargetSize(720, 1000, maxEdge = 1024)
        assertEquals(720, w2)
        assertEquals(1000, h2)
    }

    @Test
    fun detectsFlagSecureBlackContentWhileIgnoringBrightStatusBar() {
        val w = 100
        val h = 200
        val pixels = IntArray(w * h) { 0xFF000000.toInt() }
        // Paint bright white status bar (top 8%) and nav bar (bottom 8%)
        for (y in 0 until 16) {
            for (x in 0 until w) pixels[y * w + x] = 0xFFFFFFFF.toInt()
        }
        for (y in 184 until h) {
            for (x in 0 until w) pixels[y * w + x] = 0xFFFFFFFF.toInt()
        }
        assertTrue(SecureFrameGuard.isPixelArrayContentBlack(pixels, w, h))

        // Paint normal UI content in the middle
        for (y in 40 until 160) {
            for (x in 10 until 90) pixels[y * w + x] = 0xFF336699.toInt()
        }
        assertFalse(SecureFrameGuard.isPixelArrayContentBlack(pixels, w, h))
    }

    @Test
    fun debouncesSingleTransientBlackFrame() {
        val debouncer = SecureScreenDebouncer(requiredConsecutiveFrames = 2)
        assertFalse(debouncer.onFrameEvaluated(isBlack = true))
        assertTrue(debouncer.onFrameEvaluated(isBlack = true))
        assertFalse(debouncer.onFrameEvaluated(isBlack = false))
        assertFalse(debouncer.onFrameEvaluated(isBlack = true))
    }
}
