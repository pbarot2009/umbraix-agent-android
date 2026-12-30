package com.umbraix.agent.memory

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class MemoryEntry(
    val id: Long,
    val key: String,
    val value: String,
    val category: String,
    val updatedAt: Long
)

/**
 * Phase 8 persistent local SQLite memory store for Umbraix Agent.
 * Zero external dependencies — stores user facts, preferences, and app aliases locally on-device.
 */
class AgentMemoryDb(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        if (!db.isReadOnly) {
            runCatching { setWriteAheadLoggingEnabled(true) }
            runCatching { db.enableWriteAheadLogging() }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_MEMORY (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                mem_key TEXT NOT NULL UNIQUE,
                mem_value TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT 'fact',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mem_category ON $TABLE_MEMORY(category)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive, version-checked upgrade path
        if (oldVersion < 1) {
            onCreate(db)
            return
        }
        // Future schema changes belong behind explicit `if (oldVersion < N)` checks
        if (newVersion > oldVersion) {
            onCreate(db)
        }
    }

    fun upsert(key: String, value: String, category: String = "fact"): Boolean {
        val cleanKey = key.trim().take(80)
        val cleanVal = value.trim().take(400)
        if (cleanKey.isEmpty() || cleanVal.isEmpty()) return false
        val cv = ContentValues().apply {
            put("mem_key", cleanKey)
            put("mem_value", cleanVal)
            put("category", category.trim().ifEmpty { "fact" })
            put("updated_at", System.currentTimeMillis())
        }
        return runCatching {
            writableDatabase.insertWithOnConflict(
                TABLE_MEMORY,
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE
            ) != -1L
        }.getOrDefault(false)
    }

    fun listAll(limit: Int = 50): List<MemoryEntry> {
        val safeLimit = limit.coerceIn(1, MAX_LIST_LIMIT)
        return runCatching {
            val out = mutableListOf<MemoryEntry>()
            readableDatabase.rawQuery(
                "SELECT id, mem_key, mem_value, category, updated_at FROM $TABLE_MEMORY ORDER BY updated_at DESC LIMIT ?",
                arrayOf(safeLimit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out += MemoryEntry(
                        id = c.getLong(0),
                        key = c.getString(1),
                        value = c.getString(2),
                        category = c.getString(3),
                        updatedAt = c.getLong(4)
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun buildContextBlock(limit: Int = 12): String {
        val entries = listAll(limit)
        if (entries.isEmpty()) return ""
        return entries.joinToString("\n") { "- ${it.key}: ${it.value}" }
    }

    fun deleteById(id: Long): Boolean {
        return runCatching {
            writableDatabase.delete(TABLE_MEMORY, "id = ?", arrayOf(id.toString())) > 0
        }.getOrDefault(false)
    }

    fun clearAll() {
        runCatching {
            writableDatabase.delete(TABLE_MEMORY, null, null)
        }.getOrNull()
    }

    companion object {
        private const val DB_NAME = "umbraix_memory.db"
        private const val DB_VERSION = 1
        private const val TABLE_MEMORY = "memories"
        private const val MAX_LIST_LIMIT = 500
    }
}
