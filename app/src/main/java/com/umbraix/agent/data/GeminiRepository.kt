package com.umbraix.agent.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Serializable
private data class GenerateContentRequest(
    val contents: List<ContentBlock>,
    val systemInstruction: ContentBlock? = null
)

@Serializable
private data class ContentBlock(
    val role: String? = null,
    val parts: List<PartBlock>
)

@Serializable
private data class PartBlock(
    val text: String
)

@Serializable
private data class GenerateContentResponse(
    val candidates: List<CandidateBlock> = emptyList(),
    val error: ApiErrorBlock? = null
)

@Serializable
private data class CandidateBlock(
    val content: ContentBlock? = null
)

@Serializable
private data class ApiErrorBlock(
    val code: Int? = null,
    val message: String? = null
)

data class CommandReply(
    val text: String,
    val latencyMs: Long,
    val modelId: String
)

class GeminiRepository(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
) {

    suspend fun fetchAllModels(apiKey: String): Result<List<GeminiModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Enter your Gemini API key first." }

            val collected = mutableListOf<GeminiModelInfo>()
            var pageToken: String? = null
            var pages = 0

            do {
                val tokenParam = pageToken?.let {
                    "&pageToken=${URLEncoder.encode(it, "UTF-8")}"
                }.orEmpty()
                val endpoint =
                    "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100&key=${
                        URLEncoder.encode(cleanKey, "UTF-8")
                    }$tokenParam"

                val body = httpGet(endpoint)
                val parsed = json.decodeFromString<GeminiModelsResponse>(body)
                collected += parsed.models.map { ModelClassifier.classify(it) }
                pageToken = parsed.nextPageToken
                pages++
            } while (!pageToken.isNullOrBlank() && pages < 5)

            collected
        }
    }

    suspend fun sendConversation(
        apiKey: String,
        modelId: String,
        history: List<ChatMessage>
    ): Result<CommandReply> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Add your Gemini API key in Models & Key first." }

            val startNs = System.nanoTime()
            val encodedModel = URLEncoder.encode(modelId.removePrefix("models/"), "UTF-8")
            val endpoint =
                "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=${
                    URLEncoder.encode(cleanKey, "UTF-8")
                }"

            val recentTurns = history.takeLast(16).map { msg ->
                ContentBlock(
                    role = if (msg.isUser) "user" else "model",
                    parts = listOf(PartBlock(msg.text))
                )
            }

            val payload = GenerateContentRequest(
                systemInstruction = ContentBlock(
                    parts = listOf(
                        PartBlock(
                            "You are Umbraix Agent, a fast, sharp, Jarvis-like personal Android AI assistant. " +
                                "Keep replies clear, well-structured, and concise."
                        )
                    )
                ),
                contents = recentTurns
            )

            val responseBody = httpPost(endpoint, json.encodeToString(payload))
            val parsed = json.decodeFromString<GenerateContentResponse>(responseBody)
            if (parsed.error != null) {
                error(parsed.error.message ?: "Gemini API error (${parsed.error.code})")
            }

            val replyText = parsed.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.joinToString("\n") { it.text }
                ?.trim()
                .orEmpty()
                .ifBlank { "(Empty response from $modelId)" }

            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            CommandReply(text = replyText, latencyMs = elapsedMs, modelId = modelId)
        }
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        return readResponse(conn)
    }

    private fun httpPost(urlString: String, jsonBody: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 12_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
        return readResponse(conn)
    }

    private fun readResponse(conn: HttpURLConnection): String {
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { reader -> reader.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                error("HTTP $code: ${text.take(240)}")
            }
            text
        } finally {
            conn.disconnect()
        }
    }
}
