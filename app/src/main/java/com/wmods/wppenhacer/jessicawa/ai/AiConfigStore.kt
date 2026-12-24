package com.wmods.wppenhacer.jessicawa.ai

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores user-supplied BYOK AI API keys strictly inside EncryptedSharedPreferences.
 * Never hardcodes keys or exposes secrets to the hooked WhatsApp process.
 */
object AiConfigStore {

    enum class Provider(
        val id: String,
        val displayName: String,
        val defaultBaseUrl: String,
        val defaultModel: String,
        val requiresApiKey: Boolean
    ) {
        GEMINI(
            id = "gemini",
            displayName = "Google Gemini",
            defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
            defaultModel = "gemini-2.0-flash",
            requiresApiKey = true
        ),
        OPENAI_COMPATIBLE(
            id = "openai",
            displayName = "OpenAI-Compatible",
            defaultBaseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            requiresApiKey = true
        ),
        OLLAMA_LOCAL(
            id = "ollama",
            displayName = "Local Ollama",
            defaultBaseUrl = "http://127.0.0.1:11434/v1",
            defaultModel = "llama3.2",
            requiresApiKey = false
        );

        companion object {
            fun fromId(id: String?): Provider =
                entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GEMINI
        }
    }

    data class AiConfig(
        val enabled: Boolean,
        val provider: Provider,
        val baseUrl: String,
        val model: String,
        val apiKey: String
    ) {
        val isReady: Boolean
            get() = enabled && baseUrl.isNotBlank() && model.isNotBlank() &&
                (!provider.requiresApiKey || apiKey.isNotBlank())
    }

    private const val PREFS_FILE = "jessicawa_ai_byok_encrypted"
    private const val KEY_ENABLED = "ai_enabled"
    private const val KEY_PROVIDER = "ai_provider"
    private const val KEY_BASE_URL = "ai_base_url"
    private const val KEY_MODEL = "ai_model"
    private const val KEY_API_KEY = "ai_api_key"

    private fun encryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun load(context: Context): AiConfig {
        val prefs = encryptedPrefs(context)
        val provider = Provider.fromId(prefs.getString(KEY_PROVIDER, Provider.GEMINI.id))
        return AiConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            provider = provider,
            baseUrl = prefs.getString(KEY_BASE_URL, provider.defaultBaseUrl).orEmpty()
                .ifBlank { provider.defaultBaseUrl },
            model = prefs.getString(KEY_MODEL, provider.defaultModel).orEmpty()
                .ifBlank { provider.defaultModel },
            apiKey = prefs.getString(KEY_API_KEY, "").orEmpty()
        )
    }

    fun save(context: Context, config: AiConfig) {
        encryptedPrefs(context).edit {
            putBoolean(KEY_ENABLED, config.enabled)
            putString(KEY_PROVIDER, config.provider.id)
            putString(KEY_BASE_URL, config.baseUrl.trim())
            putString(KEY_MODEL, config.model.trim())
            putString(KEY_API_KEY, config.apiKey.trim())
        }
    }

    fun clearApiKey(context: Context) {
        encryptedPrefs(context).edit {
            remove(KEY_API_KEY)
            putBoolean(KEY_ENABLED, false)
        }
    }
}
