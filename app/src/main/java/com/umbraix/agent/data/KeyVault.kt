package com.umbraix.agent.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class KeyVault(context: Context) {

    // Encrypted store for sensitive secrets (API key).
    // Never silently wipes on a transient Keystore glitch.
    private val secretPrefs: SharedPreferences? = runCatching {
        createEncryptedPrefs(context)
    }.getOrNull()

    // Non-sensitive UI preferences (theme, sliders, selected model names).
    private val settingsPrefs: SharedPreferences =
        context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var inMemoryApiKey: String = ""

    fun isPersistentVaultAvailable(): Boolean = secretPrefs != null

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            ENCRYPTED_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getApiKey(): String =
        secretPrefs?.getString(KEY_GEMINI_API, "") ?: inMemoryApiKey

    /**
     * Saves the API key into encrypted storage. Returns true if persisted securely,
     * false if kept in memory only due to Keystore unavailability.
     */
    fun saveApiKey(key: String): Boolean {
        val clean = key.trim()
        val store = secretPrefs
        return if (store != null) {
            store.edit().putString(KEY_GEMINI_API, clean).apply()
            inMemoryApiKey = ""
            true
        } else {
            inMemoryApiKey = clean
            false
        }
    }

    fun getSelectedModelId(): String =
        settingsPrefs.getString(KEY_SELECTED_MODEL, secretPrefs?.getString(KEY_SELECTED_MODEL, null) ?: DEFAULT_FAST_MODEL)
            ?: DEFAULT_FAST_MODEL

    fun saveSelectedModelId(modelId: String) {
        settingsPrefs.edit().putString(KEY_SELECTED_MODEL, modelId).apply()
    }

    fun getSelectedLiveModelId(): String =
        settingsPrefs.getString(KEY_SELECTED_LIVE_MODEL, secretPrefs?.getString(KEY_SELECTED_LIVE_MODEL, null) ?: DEFAULT_LIVE_MODEL)
            ?: DEFAULT_LIVE_MODEL

    fun saveSelectedLiveModelId(modelId: String) {
        settingsPrefs.edit().putString(KEY_SELECTED_LIVE_MODEL, modelId).apply()
    }

    fun getThemeMode(): ThemeMode {
        val raw = settingsPrefs.getString(KEY_THEME_MODE, secretPrefs?.getString(KEY_THEME_MODE, null) ?: ThemeMode.SYSTEM.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    fun saveThemeMode(mode: ThemeMode) {
        settingsPrefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getUseDynamicColor(): Boolean =
        settingsPrefs.getBoolean(KEY_DYNAMIC_COLOR, secretPrefs?.getBoolean(KEY_DYNAMIC_COLOR, true) ?: true)

    fun saveUseDynamicColor(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getEdgeGlowEnabled(): Boolean =
        settingsPrefs.getBoolean(KEY_EDGE_GLOW, secretPrefs?.getBoolean(KEY_EDGE_GLOW, true) ?: true)

    fun saveEdgeGlowEnabled(enabled: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_EDGE_GLOW, enabled).apply()
    }

    fun getEdgeGlowIntensity(): Float =
        settingsPrefs.getFloat(KEY_EDGE_GLOW_INTENSITY, DEFAULT_EDGE_GLOW_INTENSITY).coerceIn(0.25f, 1.5f)

    fun saveEdgeGlowIntensity(intensity: Float) {
        settingsPrefs.edit().putFloat(KEY_EDGE_GLOW_INTENSITY, intensity.coerceIn(0.25f, 1.5f)).apply()
    }

    fun getAutonomousMaxSteps(): Int =
        settingsPrefs.getInt(KEY_AUTONOMOUS_MAX_STEPS, DEFAULT_AUTONOMOUS_MAX_STEPS).coerceIn(3, 25)

    fun saveAutonomousMaxSteps(steps: Int) {
        settingsPrefs.edit().putInt(KEY_AUTONOMOUS_MAX_STEPS, steps.coerceIn(3, 25)).apply()
    }

    fun getMaskedApiKey(): String {
        val key = getApiKey().trim()
        if (key.isEmpty()) return ""
        if (key.length <= 8) return "••••"
        return "${key.take(4)}••••${key.takeLast(4)}"
    }

    fun getAutostartConfirmed(): Boolean =
        settingsPrefs.getBoolean(KEY_AUTOSTART_CONFIRMED, false)

    fun saveAutostartConfirmed(confirmed: Boolean) {
        settingsPrefs.edit().putBoolean(KEY_AUTOSTART_CONFIRMED, confirmed).apply()
    }

    fun getVisionJpegQuality(): Int =
        settingsPrefs.getInt(KEY_VISION_JPEG_QUALITY, DEFAULT_VISION_JPEG_QUALITY).coerceIn(40, 95)

    fun saveVisionJpegQuality(quality: Int) {
        settingsPrefs.edit().putInt(KEY_VISION_JPEG_QUALITY, quality.coerceIn(40, 95)).apply()
    }

    companion object {
        private const val ENCRYPTED_PREFS_NAME = "umbraix_secure_vault"
        private const val SETTINGS_PREFS_NAME = "umbraix_ui_settings"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_SELECTED_MODEL = "selected_model_id"
        private const val KEY_SELECTED_LIVE_MODEL = "selected_live_model_id"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "use_dynamic_color"
        private const val KEY_EDGE_GLOW = "edge_glow_enabled"
        private const val KEY_EDGE_GLOW_INTENSITY = "edge_glow_intensity"
        private const val KEY_AUTONOMOUS_MAX_STEPS = "autonomous_max_steps"
        private const val KEY_VISION_JPEG_QUALITY = "vision_jpeg_quality"
        private const val KEY_AUTOSTART_CONFIRMED = "autostart_confirmed"
        const val DEFAULT_FAST_MODEL = "gemini-2.5-flash"
        const val DEFAULT_LIVE_MODEL = "gemini-live-1"
        const val DEFAULT_EDGE_GLOW_INTENSITY = 1.0f
        const val DEFAULT_AUTONOMOUS_MAX_STEPS = 10
        const val DEFAULT_VISION_JPEG_QUALITY = 75

        /** Lightweight direct read without initializing MasterKey/EncryptedSharedPreferences. */
        fun getVisionJpegQualityDirect(context: Context): Int =
            context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_VISION_JPEG_QUALITY, DEFAULT_VISION_JPEG_QUALITY)
                .coerceIn(40, 95)

        fun getThemeModeDirect(context: Context): ThemeMode {
            val raw = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
            return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.SYSTEM.name) }
                .getOrDefault(ThemeMode.SYSTEM)
        }

        fun getUseDynamicColorDirect(context: Context): Boolean =
            context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_DYNAMIC_COLOR, true)

        fun getEdgeGlowEnabledDirect(context: Context): Boolean =
            context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_EDGE_GLOW, true)

        fun getEdgeGlowIntensityDirect(context: Context): Float =
            context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
                .getFloat(KEY_EDGE_GLOW_INTENSITY, DEFAULT_EDGE_GLOW_INTENSITY)
                .coerceIn(0.25f, 1.5f)
    }
}
