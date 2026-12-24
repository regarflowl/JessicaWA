package com.wmods.wppenhacer.jessicawa.ai

import android.content.Context
import android.os.Bundle
import com.wmods.wppenhacer.jessicawa.bridge.JessicaWABridgeProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Executes all BYOK AI HTTP requests strictly inside the JessicaWA Manager process
 * via [JessicaWABridgeProvider].
 */
object AiBridgeHandler {

    const val METHOD_AI_COMPLETE = "ai_complete"
    const val KEY_PROMPT = "prompt"
    const val KEY_OK = "ok"
    const val KEY_TEXT = "text"
    const val KEY_ERROR = "error"

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    fun registerAll() {
        JessicaWABridgeProvider.registerHandler(METHOD_AI_COMPLETE) { ctx, _, extras ->
            handleComplete(ctx, extras)
        }
    }

    private fun handleComplete(ctx: Context, extras: Bundle?): Bundle {
        val prompt = extras?.getString(KEY_PROMPT).orEmpty().trim()
        if (prompt.isEmpty()) {
            return errorBundle("Empty AI prompt")
        }

        val config = runCatching { AiConfigStore.load(ctx) }.getOrNull()
            ?: return errorBundle("Failed to read AI configuration")
        if (!config.isReady) {
            return errorBundle("Configure and enable your BYOK AI key in JessicaWA Manager first.")
        }

        return runCatching {
            val url = AiPromptBuilder.buildEndpointUrl(config)
            val bodyJson = AiPromptBuilder.buildRequestJson(config.provider, config.model, prompt)
            val reqBuilder = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))

            if (config.provider != AiConfigStore.Provider.GEMINI && config.apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${config.apiKey}")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body.string()
                if (!resp.isSuccessful) {
                    return@use errorBundle("AI HTTP ${resp.code}: ${raw.take(140)}")
                }
                val text = AiPromptBuilder.extractResponseText(config.provider, raw)
                    ?: return@use errorBundle("AI returned empty response")
                Bundle().apply {
                    putBoolean(KEY_OK, true)
                    putString(KEY_TEXT, text)
                }
            }
        }.getOrElse { err ->
            errorBundle("AI offline/error: ${err.message.orEmpty().take(120)}")
        }
    }

    private fun errorBundle(message: String) = Bundle().apply {
        putBoolean(KEY_OK, false)
        putString(KEY_ERROR, message)
    }
}
