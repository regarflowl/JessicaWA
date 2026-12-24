package com.wmods.wppenhacer.jessicawa.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JessicaWaPhase3BTest {

    @Test
    fun parsesRewriteSlashCommandArgs() {
        val parsed = AiPromptBuilder.parseRewriteArgs("formal besok saya tidak bisa hadir")
        assertNotNull(parsed)
        assertEquals("formal", parsed!!.first)
        assertEquals("besok saya tidak bisa hadir", parsed.second)
        assertNull(AiPromptBuilder.parseRewriteArgs("formal"))
        assertNull(AiPromptBuilder.parseRewriteArgs(""))
    }

    @Test
    fun buildsAndParsesGeminiAndOpenAiPayloads() {
        val geminiReq = AiPromptBuilder.buildRequestJson(
            AiConfigStore.Provider.GEMINI,
            "gemini-2.0-flash",
            "Hello"
        )
        assertTrue(geminiReq.contains("\"contents\""))

        val geminiResp = """
            {"candidates":[{"content":{"parts":[{"text":"• Point 1\n• Point 2"}]}}]}
        """.trimIndent()
        assertEquals(
            "• Point 1\n• Point 2",
            AiPromptBuilder.extractResponseText(AiConfigStore.Provider.GEMINI, geminiResp)
        )

        val openAiReq = AiPromptBuilder.buildRequestJson(
            AiConfigStore.Provider.OPENAI_COMPATIBLE,
            "gpt-4o-mini",
            "Hello"
        )
        assertTrue(openAiReq.contains("\"messages\""))

        val openAiResp = """
            {"choices":[{"message":{"content":"Good morning, I will be unavailable tomorrow."}}]}
        """.trimIndent()
        assertEquals(
            "Good morning, I will be unavailable tomorrow.",
            AiPromptBuilder.extractResponseText(AiConfigStore.Provider.OPENAI_COMPATIBLE, openAiResp)
        )
    }
}
