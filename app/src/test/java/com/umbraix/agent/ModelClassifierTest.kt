package com.umbraix.agent

import com.umbraix.agent.data.GeminiModelDto
import com.umbraix.agent.data.ModelClassifier
import com.umbraix.agent.data.ModelFilter
import com.umbraix.agent.data.PricingTier
import com.umbraix.agent.data.SpeedClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelClassifierTest {

    @Test
    fun classifiesFlashLiteAndExcludesTtsFromQuickChat() {
        val models = listOf(
            ModelClassifier.classify(
                GeminiModelDto(
                    name = "models/gemini-2.5-flash-preview-tts",
                    displayName = "Gemini 2.5 Flash Preview TTS",
                    supportedGenerationMethods = listOf("generateContent")
                )
            ),
            ModelClassifier.classify(
                GeminiModelDto(
                    name = "models/gemini-3.1-flash-lite",
                    displayName = "Gemini 3.1 Flash-Lite",
                    supportedGenerationMethods = listOf("generateContent")
                )
            ),
            ModelClassifier.classify(
                GeminiModelDto(
                    name = "models/gemini-live-1",
                    displayName = "Gemini Live 1",
                    supportedGenerationMethods = listOf("bidiGenerateContent")
                )
            ),
            ModelClassifier.classify(
                GeminiModelDto(
                    name = "models/veo-3",
                    displayName = "Veo 3",
                    supportedGenerationMethods = listOf("generateContent")
                )
            )
        )

        val quick = ModelClassifier.chatQuickModels(models)
        assertEquals(1, quick.size)
        assertEquals("gemini-3.1-flash-lite", quick.first().id)
        assertEquals(PricingTier.FREE_AND_PAID, quick.first().pricingTier)
        assertEquals(SpeedClass.ULTRA_FAST, quick.first().speedClass)

        val tts = models.first { it.id.contains("tts") }
        assertFalse(tts.isChatCapable)

        val live = ModelClassifier.filterAndSort(models, ModelFilter.LIVE)
        assertEquals(1, live.size)
        assertTrue(live.first().supportsLiveBidi)
    }
}
