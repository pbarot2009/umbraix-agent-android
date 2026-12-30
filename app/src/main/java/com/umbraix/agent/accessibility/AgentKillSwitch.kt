package com.umbraix.agent.accessibility

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-process emergency kill-switch wired between the Floating Jarvis Pill
 * (JarvisOverlayService) and the Accessibility Action Engine.
 */
object AgentKillSwitch {
    private val _isAborted = MutableStateFlow(false)
    val isAbortedFlow: StateFlow<Boolean> = _isAborted.asStateFlow()

    fun isAborted(): Boolean = _isAborted.value

    fun triggerAbort() {
        _isAborted.value = true
    }

    fun reset() {
        _isAborted.value = false
    }
}
