package com.umbraix.agent.data

import kotlinx.serialization.Serializable

@Serializable
data class GeminiModelsResponse(
    val models: List<GeminiModelDto> = emptyList(),
    val nextPageToken: String? = null
)

@Serializable
data class GeminiModelDto(
    val name: String,
    val displayName: String? = null,
    val description: String? = null,
    val inputTokenLimit: Int? = null,
    val outputTokenLimit: Int? = null,
    val supportedGenerationMethods: List<String> = emptyList()
)

enum class PricingTier(val label: String) {
    FREE_AND_PAID("Free + Paid"),
    PAID_ONLY("Paid / Pro"),
    UNKNOWN("Check Quota")
}

enum class SpeedClass(val label: String) {
    ULTRA_FAST("Ultra Fast"),
    LIVE_REALTIME("Live Realtime"),
    BALANCED("Balanced"),
    REASONING("Deep Reasoning")
}

enum class ModelFilter(val label: String) {
    ALL("All"),
    FREE_FAST("Free & Fast"),
    LIVE("Live Voice/Video"),
    PAID_PRO("Pro / Paid")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

data class GeminiModelInfo(
    val id: String,
    val displayName: String,
    val description: String,
    val inputTokenLimit: Int,
    val outputTokenLimit: Int,
    val supportsGenerateContent: Boolean,
    val supportsLiveBidi: Boolean,
    val pricingTier: PricingTier,
    val speedClass: SpeedClass,
    val isChatCapable: Boolean = true
)

object ModelClassifier {

    private val NON_CHAT_TOKENS = listOf(
        "-tts",
        "tts-",
        "embedding",
        "imagen",
        "veo",
        "lyria",
        "aqa",
        "bisection",
        "robotics",
        "image-generation"
    )

    /**
     * Classifies models returned by the Gemini Studio `/v1beta/models` endpoint.
     */
    fun classify(dto: GeminiModelDto): GeminiModelInfo {
        val cleanId = dto.name.removePrefix("models/")
        val lower = cleanId.lowercase()
        val methods = dto.supportedGenerationMethods.map { it.lowercase() }.toSet()

        val supportsGen = "generatecontent" in methods
        val supportsBidi = "bidigeneratecontent" in methods || "live" in lower
        val isNonChat = NON_CHAT_TOKENS.any { it in lower }
        val isChatCapable = supportsGen && !isNonChat

        val speedClass = when {
            supportsBidi -> SpeedClass.LIVE_REALTIME
            "flash-lite" in lower || "lite" in lower || "8b" in lower -> SpeedClass.ULTRA_FAST
            "flash" in lower -> SpeedClass.ULTRA_FAST
            "pro" in lower || "thinking" in lower || "ultra" in lower -> SpeedClass.REASONING
            else -> SpeedClass.BALANCED
        }

        val pricingTier = when {
            "veo" in lower || "imagen" in lower || "lyria" in lower ||
                "ultra" in lower || "computer-use" in lower -> PricingTier.PAID_ONLY
            "flash" in lower || "gemma" in lower || "live" in lower ||
                "embedding" in lower || "exp" in lower || "preview" in lower -> PricingTier.FREE_AND_PAID
            "pro" in lower -> PricingTier.FREE_AND_PAID
            else -> PricingTier.UNKNOWN
        }

        return GeminiModelInfo(
            id = cleanId,
            displayName = dto.displayName?.takeIf { it.isNotBlank() } ?: cleanId,
            description = dto.description.orEmpty().trim(),
            inputTokenLimit = dto.inputTokenLimit ?: 0,
            outputTokenLimit = dto.outputTokenLimit ?: 0,
            supportsGenerateContent = supportsGen,
            supportsLiveBidi = supportsBidi,
            pricingTier = pricingTier,
            speedClass = speedClass,
            isChatCapable = isChatCapable
        )
    }

    /**
     * Clean prioritized list for the top-bar quick model switcher:
     * excludes TTS/embedding/video/image-only models and ranks fast Gemini chat models first.
     */
    fun chatQuickModels(models: List<GeminiModelInfo>, limit: Int = 8): List<GeminiModelInfo> {
        return models
            .asSequence()
            .filter { it.isChatCapable }
            .sortedWith(
                compareBy<GeminiModelInfo>(
                    { chatPriorityBucket(it.id.lowercase()) },
                    { it.pricingTier != PricingTier.FREE_AND_PAID },
                    { it.id }
                )
            )
            .take(limit)
            .toList()
    }

    private fun chatPriorityBucket(lowerId: String): Int = when {
        "gemini-3" in lowerId && "flash" in lowerId -> 0
        "gemini-flash-latest" == lowerId || "gemini-flash-lite-latest" == lowerId -> 1
        "gemini-2.5-flash" in lowerId -> 2
        "gemini-3" in lowerId && "pro" in lowerId -> 3
        "gemini-2.5-pro" in lowerId || "gemini-pro-latest" == lowerId -> 4
        "flash" in lowerId -> 5
        "gemma" in lowerId -> 6
        else -> 7
    }

    fun filterAndSort(
        models: List<GeminiModelInfo>,
        filter: ModelFilter,
        query: String = ""
    ): List<GeminiModelInfo> {
        val q = query.trim().lowercase()
        return models
            .asSequence()
            .filter { it.supportsGenerateContent || it.supportsLiveBidi }
            .filter { model ->
                when (filter) {
                    ModelFilter.ALL -> true
                    ModelFilter.FREE_FAST ->
                        model.isChatCapable &&
                            model.pricingTier == PricingTier.FREE_AND_PAID &&
                            (model.speedClass == SpeedClass.ULTRA_FAST || model.speedClass == SpeedClass.LIVE_REALTIME)
                    ModelFilter.LIVE -> model.supportsLiveBidi
                    ModelFilter.PAID_PRO ->
                        model.pricingTier == PricingTier.PAID_ONLY || model.speedClass == SpeedClass.REASONING
                }
            }
            .filter { model ->
                q.isEmpty() ||
                    model.id.lowercase().contains(q) ||
                    model.displayName.lowercase().contains(q) ||
                    model.description.lowercase().contains(q)
            }
            .sortedWith(
                compareBy<GeminiModelInfo>(
                    { !it.isChatCapable },
                    { chatPriorityBucket(it.id.lowercase()) },
                    { it.pricingTier != PricingTier.FREE_AND_PAID },
                    { it.id }
                )
            )
            .toList()
    }
}
