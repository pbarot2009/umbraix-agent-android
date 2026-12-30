package com.umbraix.agent

import com.umbraix.agent.safety.ActionSafetyGate
import com.umbraix.agent.safety.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class SafetyAndMemoryTest {

    @Test
    fun classifiesFinancialAndDestructiveActionsCorrectly() {
        assertEquals(
            RiskLevel.CRITICAL,
            ActionSafetyGate.classifyRisk("tap_node", "Pay ₹500 via UPI").level
        )
        assertEquals(
            RiskLevel.CRITICAL,
            ActionSafetyGate.classifyRisk("tap_node", "Place Order").level
        )
        assertEquals(
            RiskLevel.SENSITIVE,
            ActionSafetyGate.classifyRisk("tap_node", "Send message on WhatsApp").level
        )
        assertEquals(
            RiskLevel.SENSITIVE,
            ActionSafetyGate.classifyRisk("tap_node", "Delete chat").level
        )
        assertEquals(
            RiskLevel.SAFE,
            ActionSafetyGate.classifyRisk("open_app", "YouTube").level
        )
        assertEquals(
            RiskLevel.SAFE,
            ActionSafetyGate.classifyRisk("scroll_screen", "down").level
        )
    }
}
