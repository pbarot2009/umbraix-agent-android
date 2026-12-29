package com.umbraix.agent.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val meta: String = "",
    val viaVoice: Boolean = false,
    val modelUsed: String? = null,
    val latencyMs: Long? = null,
    val isError: Boolean = false
)

@Serializable
data class ChatSession(
    val id: Long,
    val title: String,
    val pinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

class ChatStore(context: Context) {

    private val file = File(context.filesDir, "umbraix_chats_v2.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadSessions(): List<ChatSession> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ChatSession>>(file.readText())
        }.getOrDefault(emptyList())
    }

    fun saveSessions(sessions: List<ChatSession>) {
        runCatching {
            file.writeText(json.encodeToString(sessions.take(40)))
        }
    }
}
