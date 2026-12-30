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
    LIVE("Live"),
    PAID_PRO("Pro")
}

enum class ThemeMode(val label: String, val shortLabel: String) {
    SYSTEM("System", "Auto"),
    LIGHT("Light", "Light"),
    DARK("Dark", "Dark"),
    AMOLED("AMOLED", "OLED")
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
        "transcribe",
        "live-translate",
        "embedding",
        "imagen",
        "veo",
        "lyria",
        "aqa",
        "bisection",
        "robotics",
        "image-generation",
        "omni-"
    )

    private val REGEX_8B = Regex("\\b8b\\b")

    /**
     * Classifies models returned by the Gemini Studio `/v1beta/models` endpoint,
     * tuned for the late-2026 Gemini 4 (Carbon/Neon/Helium), Gemini 3.8/3.6/3.5, and Gemini Live lineup.
     */
    fun classify(dto: GeminiModelDto): GeminiModelInfo {
        val cleanId = dto.name.removePrefix("models/")
        val lower = cleanId.lowercase()
        val methods = dto.supportedGenerationMethods.map { it.lowercase() }.toSet()

        val supportsGen = "generatecontent" in methods
        val supportsBidi = if (methods.isNotEmpty()) {
            "bidigeneratecontent" in methods
        } else {
            "live" in lower && "translate" !in lower && "transcribe" !in lower
        }
        val isNonChat = NON_CHAT_TOKENS.any { it in lower }
        val isChatCapable = supportsGen && !isNonChat

        val speedClass = when {
            supportsBidi -> SpeedClass.LIVE_REALTIME
            "flash-lite" in lower || "lite" in lower || "helium" in lower || "hydrogen" in lower || REGEX_8B.containsMatchIn(lower) -> SpeedClass.ULTRA_FAST
            "flash" in lower -> SpeedClass.ULTRA_FAST
            "carbon" in lower || "neon" in lower || "pro" in lower || "thinking" in lower || "ultra" in lower -> SpeedClass.REASONING
            else -> SpeedClass.BALANCED
        }

        val pricingTier = when {
            "carbon" in lower || "neon" in lower || "veo" in lower || "imagen" in lower ||
                "lyria" in lower || "ultra" in lower || "computer-use" in lower ||
                ("pro" in lower && "flash" !in lower) -> PricingTier.PAID_ONLY
            "helium" in lower || "flash" in lower || "gemma" in lower || "live-1" in lower ||
                "live" in lower || "embedding" in lower || "exp" in lower || "preview" in lower -> PricingTier.FREE_AND_PAID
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
     * ranks latest Gemini 4 Helium, Gemini 3.8/3.6/3.5 Flash, and Carbon/Neon cleanly at top.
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
        "gemini-4-helium" in lowerId || "gemini-helium" in lowerId || "gemini-3.8-flash" in lowerId -> 0
        "gemini-3.6-flash" in lowerId || "gemini-3.5-flash-lite" in lowerId -> 1
        "gemini-3" in lowerId && "flash" in lowerId -> 2
        "gemini-4-neon" in lowerId || "gemini-4-carbon" in lowerId -> 3
        "gemini-flash-latest" == lowerId || "gemini-flash-lite-latest" == lowerId -> 4
        "gemini-3" in lowerId && "pro" in lowerId -> 5
        "flash" in lowerId -> 6
        "gemma" in lowerId -> 7
        else -> 8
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
                        model.pricingTier == PricingTier.PAID_ONLY ||
                            model.speedClass == SpeedClass.REASONING ||
                            "pro" in model.id.lowercase()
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
