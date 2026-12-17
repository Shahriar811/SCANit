package com.example.scanit.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqSummaryServiceTest {

    @Test
    fun buildRequestPayload_includesModelAndReasoningConfigForGptOss() {
        val payload = GroqSummaryService.buildRequestPayload(
            articleText = "Fast AI inference enables interactive user experiences.",
            style = SummaryStyle.KEY_POINTS,
            model = "openai/gpt-oss-120b"
        )

        assertEquals("openai/gpt-oss-120b", payload.getString("model"))
        assertEquals("low", payload.getString("reasoning_effort"))
        assertEquals("parsed", payload.getString("reasoning_format"))
        assertEquals(4096, payload.getInt("max_completion_tokens"))

        val messages = payload.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertTrue(messages.getJSONObject(1).getString("content").contains("Key Points"))
        assertTrue(messages.getJSONObject(1).getString("content").contains("Fast AI inference"))
    }

    @Test
    fun buildRequestPayload_omitsReasoningFieldsForNonGptOssModels() {
        val payload = GroqSummaryService.buildRequestPayload(
            articleText = "Sample article text.",
            style = SummaryStyle.CONCISE,
            model = "llama-3.3-70b-versatile"
        )

        assertEquals("llama-3.3-70b-versatile", payload.getString("model"))
        assertFalse(payload.has("reasoning_effort"))
        assertFalse(payload.has("reasoning_format"))
    }

    @Test
    fun prepareArticleText_truncatesVeryLongArticlesCleanly() {
        val longArticle = buildString {
            repeat(3000) { append("Sentence number $it about technology and science. ") }
        }
        val prepared = GroqSummaryService.prepareArticleText(longArticle)
        assertTrue(prepared.length <= GroqSummaryService.MAX_ARTICLE_CHARS + 50)
        assertTrue(prepared.endsWith("[Article truncated for length]"))
    }

    @Test
    fun parseResponseContent_extractsSummaryAndStripsThinkTags() {
        val json = """
            {
              "choices": [
                {
                  "index": 0,
                  "finish_reason": "stop",
                  "message": {
                    "role": "assistant",
                    "content": "<think>Internal reasoning here</think>\n• Point one\n• Point two"
                  }
                }
              ]
            }
        """.trimIndent()

        val result = GroqSummaryService.parseResponseContent(json)
        assertTrue(result.isSuccess)
        assertEquals("• Point one\n• Point two", result.getOrNull())
    }

    @Test
    fun parseResponseContent_surfacesApiError() {
        val json = """
            {
              "error": {
                "message": "Invalid API Key",
                "type": "invalid_request_error"
              }
            }
        """.trimIndent()

        val result = GroqSummaryService.parseResponseContent(json)
        assertTrue(result.isFailure)
        assertEquals("Invalid API Key", result.exceptionOrNull()?.message)
    }

    @Test
    fun parseResponseContent_reportsLengthTruncationWhenContentEmpty() {
        val json = """
            {
              "choices": [
                {
                  "index": 0,
                  "finish_reason": "length",
                  "message": {
                    "role": "assistant",
                    "content": ""
                  }
                }
              ]
            }
        """.trimIndent()

        val result = GroqSummaryService.parseResponseContent(json)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("token limit"))
    }

    @Test
    fun parseErrorMessage_handlesUnauthorizedAndServerMessages() {
        assertTrue(
            GroqSummaryService.parseErrorMessage(401, null).contains("Settings")
        )
        val rateLimitMsg = GroqSummaryService.parseErrorMessage(
            429,
            """{"error":{"message":"Too many requests"}}"""
        )
        assertTrue(rateLimitMsg.contains("Too many requests"))
    }
}
