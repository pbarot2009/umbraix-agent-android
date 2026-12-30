package com.umbraix.agent.safety

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

enum class RiskLevel(val label: String) {
    SAFE("Safe"),
    SENSITIVE("Needs Approval"),
    CRITICAL("Critical Financial / Destructive")
}

data class SafetyAssessment(
    val level: RiskLevel,
    val reason: String
)

data class PendingConfirmation(
    val id: Long,
    val toolName: String,
    val summary: String,
    val riskLevel: RiskLevel,
    val reason: String
)

/**
 * Phase 8 Safety Confirmation Gate.
 * Intercepts risky tap actions (payments, UPI, deleting accounts/files, uninstalling)
 * and requires explicit user Approve/Deny confirmation before execution.
 * Fails closed after 30s timeout so unattended background flows don't hang silently.
 */
object ActionSafetyGate {
    private const val APPROVAL_TIMEOUT_MS = 30_000L

    private val CRITICAL_REGEX = Regex(
        "(?i)(?<![a-z0-9])(pay|pay now|upi|confirm payment|send money|transfer|checkout|place order|buy now|purchase|authorize|autopay|delete account|factory reset|wipe data|format storage|erase|clear\\s*data|bhugtan|paise\\s*bhejo?)(?![a-z0-9])"
    )
    private val CRITICAL_DEVANAGARI_REGEX = Regex(
        "(भुगतान|ट्रांसफर)"
    )
    private val SENSITIVE_REGEX = Regex(
        "(?i)(?<![a-z0-9])(delete|remove|trash|uninstall|block user|log\\s*out|sign[-\\s]?out|send message|send|bhejo|hatao|mitao)(?![a-z0-9])"
    )
    private val SENSITIVE_DEVANAGARI_REGEX = Regex(
        "(भेजें|हटाएं|डिलीट)"
    )
    private val RISKY_URL_SCHEME_REGEX = Regex("(?i)^(javascript|file|content|intent|data):")
    private val DIALER_MMI_USSD_REGEX = Regex("[*#]")

    private val _pending = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pending.asStateFlow()

    private val activeDeferred = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private val confirmationSeq = AtomicLong(1L)

    fun classifyRisk(toolName: String, argsSummary: String, contextText: String = ""): SafetyAssessment {
        // Pure read-only or routine navigation actions
        if (toolName == "open_app" ||
            toolName == "scroll_screen" ||
            toolName == "inspect_screen" ||
            toolName == "press_global" ||
            toolName == "wait_ms" ||
            toolName == "youtube_search"
        ) {
            return SafetyAssessment(RiskLevel.SAFE, "Routine navigation action.")
        }

        if (toolName == "open_dialer") {
            val numberCandidate = "$argsSummary $contextText"
            if (DIALER_MMI_USSD_REGEX.containsMatchIn(numberCandidate)) {
                return SafetyAssessment(
                    RiskLevel.CRITICAL,
                    "This dialer code contains MMI/USSD symbols (* or #) that can trigger hidden carrier or device actions."
                )
            }
        }

        if (toolName == "open_url") {
            val trimmedUrl = argsSummary.trim()
            if (RISKY_URL_SCHEME_REGEX.containsMatchIn(trimmedUrl) ||
                (trimmedUrl.startsWith("tel:", ignoreCase = true) && DIALER_MMI_USSD_REGEX.containsMatchIn(trimmedUrl))
            ) {
                return SafetyAssessment(
                    RiskLevel.CRITICAL,
                    "This URL uses a potentially dangerous scheme or MMI/USSD dial code."
                )
            }
        }

        val combined = "$argsSummary $contextText"
        return when {
            CRITICAL_REGEX.containsMatchIn(combined) || CRITICAL_DEVANAGARI_REGEX.containsMatchIn(combined) ->
                SafetyAssessment(
                    RiskLevel.CRITICAL,
                    "This $toolName action appears financial, irreversible, or account-level."
                )
            SENSITIVE_REGEX.containsMatchIn(combined) || SENSITIVE_DEVANAGARI_REGEX.containsMatchIn(combined) ->
                SafetyAssessment(
                    RiskLevel.SENSITIVE,
                    "This $toolName action may send content, delete data, uninstall an app, or sign you out."
                )
            else -> SafetyAssessment(RiskLevel.SAFE, "Routine $toolName action.")
        }
    }

    suspend fun requestApproval(
        toolName: String,
        summary: String,
        assessment: SafetyAssessment
    ): Boolean {
        if (assessment.level == RiskLevel.SAFE) return true
        val deferred = CompletableDeferred<Boolean>()
        val previous = activeDeferred.getAndSet(deferred)
        previous?.complete(false)
        _pending.value = PendingConfirmation(
            id = confirmationSeq.getAndIncrement(),
            toolName = toolName,
            summary = summary,
            riskLevel = assessment.level,
            reason = assessment.reason
        )
        return try {
            withTimeoutOrNull(APPROVAL_TIMEOUT_MS) { deferred.await() } ?: false
        } finally {
            if (activeDeferred.compareAndSet(deferred, null)) {
                _pending.value = null
            }
        }
    }

    fun resolve(approved: Boolean) {
        val current = activeDeferred.getAndSet(null)
        _pending.value = null
        current?.complete(approved)
    }
}
