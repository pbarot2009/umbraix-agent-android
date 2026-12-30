package com.umbraix.agent

import com.umbraix.agent.agent.LoopGuard
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutonomousLoopTest {

    @Test
    fun detectsRepeatedActionsAndTriggersSelfCorrection() {
        val guard = LoopGuard(maxSteps = 10, maxRepeatedActions = 2)
        val firstHint = guard.recordOutcome("tap_node(4)", actionSucceeded = true, newScreenHash = 101)
        assertNull(firstHint)

        val secondHint = guard.recordOutcome("tap_node(4)", actionSucceeded = true, newScreenHash = 202)
        assertNotNull(secondHint)
        assertTrue(secondHint!!.contains("repeated", ignoreCase = true))
    }

    @Test
    fun detectsFailedActionImmediately() {
        val guard = LoopGuard(maxSteps = 10)
        val hint = guard.recordOutcome("tap_node(99)", actionSucceeded = false, newScreenHash = 111)
        assertNotNull(hint)
        assertTrue(hint!!.contains("failed", ignoreCase = true))
    }

    @Test
    fun detectsUnchangedScreenStreak() {
        val guard = LoopGuard(maxSteps = 10, maxRepeatedActions = 2)
        val h = guard.screenHash("com.android.settings", "[1] Display\n[2] Sound")
        assertNull(guard.recordOutcome("scroll_screen(down)", actionSucceeded = true, newScreenHash = h))
        assertNull(guard.recordOutcome("scroll_screen(up)", actionSucceeded = true, newScreenHash = h))
        val hint = guard.recordOutcome("scroll_screen(down)", actionSucceeded = true, newScreenHash = h)
        assertNotNull(hint)
        assertTrue(hint!!.contains("did not change", ignoreCase = true))
    }
}
