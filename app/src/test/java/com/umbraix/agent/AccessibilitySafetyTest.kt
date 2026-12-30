package com.umbraix.agent

import android.text.InputType
import com.umbraix.agent.accessibility.AgentKillSwitch
import com.umbraix.agent.accessibility.SensitiveNodeGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilitySafetyTest {

    @Test
    fun detectsSensitivePasswordAndOtpInputs() {
        assertTrue(SensitiveNodeGuard.isSensitiveMetadata("com.bank:id/upi_pin_input", null, null))
        assertTrue(SensitiveNodeGuard.isSensitiveMetadata(null, "Enter OTP code", null))
        assertTrue(SensitiveNodeGuard.isSensitiveMetadata(null, null, "Password"))
        assertTrue(SensitiveNodeGuard.isSensitiveMetadata(null, "Card CVV", null))
        assertFalse(SensitiveNodeGuard.isSensitiveMetadata("com.app:id/search_box", "Search videos", "Type here"))

        assertTrue(
            SensitiveNodeGuard.isSensitiveInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        )
        assertTrue(
            SensitiveNodeGuard.isSensitiveInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )
        )
        assertTrue(
            SensitiveNodeGuard.isSensitiveInputType(
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            )
        )
        assertFalse(
            SensitiveNodeGuard.isSensitiveInputType(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL
            )
        )
    }

    @Test
    fun killSwitchTriggersAndResetsCleanly() {
        AgentKillSwitch.reset()
        assertFalse(AgentKillSwitch.isAborted())
        AgentKillSwitch.triggerAbort()
        assertTrue(AgentKillSwitch.isAborted())
        AgentKillSwitch.reset()
        assertFalse(AgentKillSwitch.isAborted())
    }
}
