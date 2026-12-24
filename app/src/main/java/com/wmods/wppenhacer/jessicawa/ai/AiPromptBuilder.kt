package com.wmods.wppenhacer.jessicawa.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-JVM prompt & payload builder/parser for Gemini, OpenAI-compatible, and local Ollama endpoints.
 */
object AiPromptBuilder {

    fun buildSummaryPrompt(messages: List<String>): String {
        val joined = messages.takeLast(40).joinToString("\n") { "- ${it.take(300)}" }
        return "Summarize the following WhatsApp chat messages into 3 to 5 concise bullet points in the same language as the chat:\n\n$joined"
    }

    fun buildRewritePrompt(tone: String, draft: String): String =
        "Rewrite the following WhatsApp message in a '$tone' tone. Return ONLY the rewritten message text without quotes or explanations:\n\n$draft"

    fun buildVoiceNoteSummaryPrompt(transcript: String): String =
        "Summarize this WhatsApp voice note transcript in 2 to 3 concise bullet points in the same language:\n\n${transcript.take(4000)}"

    fun parseRewriteArgs(rawArgs: String): Pair<String, String>? {
        val trimmed = rawArgs.trim()
        val firstSpace = trimmed.indexOf(' ')
        if (firstSpace <= 0) return null
        val tone = trimmed.substring(0, firstSpace).trim()
        val draft = trimmed.substring(firstSpace + 1).trim()
        if (tone.isEmpty() || draft.isEmpty()) return null
        return tone to draft
    }

    fun buildEndpointUrl(config: AiConfigStore.AiConfig): String {
        val cleanBase = config.baseUrl.trimEnd('/')
        return when (config.provider) {
            AiConfigStore.Provider.GEMINI ->
                "$cleanBase/models/${config.model}:generateContent?key=${config.apiKey}"
            AiConfigStore.Provider.OPENAI_COMPATIBLE,
            AiConfigStore.Provider.OLLAMA_LOCAL ->
                "$cleanBase/chat/completions"
        }
    }

    fun buildRequestJson(provider: AiConfigStore.Provider, model: String, prompt: String): String =
        when (provider) {
            AiConfigStore.Provider.GEMINI -> {
                val part = JSONObject().put("text", prompt)
                val content = JSONObject().put("parts", JSONArray().put(part))
                JSONObject().put("contents", JSONArray().put(content)).toString()
            }
            AiConfigStore.Provider.OPENAI_COMPATIBLE,
            AiConfigStore.Provider.OLLAMA_LOCAL -> {
                val msg = JSONObject().put("role", "user").put("content", prompt)
                JSONObject()
                    .put("model", model)
                    .put("messages", JSONArray().put(msg))
                    .put("temperature", 0.4)
                    .toString()
            }
        }

    fun extractResponseText(provider: AiConfigStore.Provider, responseJson: String): String? =
        runCatching {
            val root = JSONObject(responseJson)
            when (provider) {
                AiConfigStore.Provider.GEMINI -> root
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }

                AiConfigStore.Provider.OPENAI_COMPATIBLE,
                AiConfigStore.Provider.OLLAMA_LOCAL -> root
                    .optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()
}
