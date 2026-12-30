package com.umbraix.agent.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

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
    private val tmpFile = File(context.filesDir, "umbraix_chats_v2.json.tmp")
    private val corruptFile = File(context.filesDir, "umbraix_chats_v2.json.corrupt")
    private val writeLock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadSessions(): List<ChatSession> = synchronized(writeLock) {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ChatSession>>(file.readText(Charsets.UTF_8))
        }.getOrElse {
            runCatching {
                file.parentFile?.listFiles { f ->
                    f.name.startsWith("${file.name}.corrupt") && f.absolutePath != corruptFile.absolutePath
                }?.forEach { runCatching { it.delete() } }
                file.copyTo(corruptFile, overwrite = true)
            }
            emptyList()
        }
    }

    fun saveSessions(sessions: List<ChatSession>) {
        val payload = runCatching { json.encodeToString(sessions.take(40)) }.getOrNull() ?: return
        val bytes = payload.toByteArray(Charsets.UTF_8)
        synchronized(writeLock) {
            runCatching {
                FileOutputStream(tmpFile).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
                if (!tmpFile.renameTo(file)) {
                    FileOutputStream(file).use { fos ->
                        fos.write(bytes)
                        fos.flush()
                        runCatching { fos.fd.sync() }
                    }
                    runCatching { tmpFile.delete() }
                }
            }.getOrNull()
        }
    }
}
