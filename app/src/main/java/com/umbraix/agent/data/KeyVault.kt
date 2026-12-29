package com.umbraix.agent.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class KeyVault(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "umbraix_secure_vault",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        context.getSharedPreferences("umbraix_vault_fallback", Context.MODE_PRIVATE)
    }

    fun getApiKey(): String = prefs.getString(KEY_GEMINI_API, "") ?: ""

    fun saveApiKey(key: String) {
        prefs.edit().putString(KEY_GEMINI_API, key.trim()).apply()
    }

    fun getSelectedModelId(): String =
        prefs.getString(KEY_SELECTED_MODEL, DEFAULT_FAST_MODEL) ?: DEFAULT_FAST_MODEL

    fun saveSelectedModelId(modelId: String) {
        prefs.edit().putString(KEY_SELECTED_MODEL, modelId).apply()
    }

    fun getSelectedLiveModelId(): String =
        prefs.getString(KEY_SELECTED_LIVE_MODEL, DEFAULT_LIVE_MODEL) ?: DEFAULT_LIVE_MODEL

    fun saveSelectedLiveModelId(modelId: String) {
        prefs.edit().putString(KEY_SELECTED_LIVE_MODEL, modelId).apply()
    }

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getUseDynamicColor(): Boolean = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)

    fun saveUseDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getEdgeGlowEnabled(): Boolean = prefs.getBoolean(KEY_EDGE_GLOW, true)

    fun saveEdgeGlowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EDGE_GLOW, enabled).apply()
    }

    companion object {
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_SELECTED_MODEL = "selected_model_id"
        private const val KEY_SELECTED_LIVE_MODEL = "selected_live_model_id"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "use_dynamic_color"
        private const val KEY_EDGE_GLOW = "edge_glow_enabled"
        const val DEFAULT_FAST_MODEL = "gemini-2.5-flash"
        const val DEFAULT_LIVE_MODEL = "gemini-live-1"
    }
}
