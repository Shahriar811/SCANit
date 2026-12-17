package com.example.scanit.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRegionAndFormattingTest {

    @Test
    fun normalizedRect_clampedRespectsMinimumSpanAndBounds() {
        val raw = NormalizedRect(-0.2f, 0.99f, 0.01f, 1.3f)
        val clamped = raw.clamped(minSize = 0.05f)
        assertTrue(clamped.left >= 0f)
        assertTrue(clamped.right <= 1f)
        assertTrue(clamped.top >= 0f)
        assertTrue(clamped.bottom <= 1f)
        assertTrue(clamped.right - clamped.left >= 0.049f)
        assertTrue(clamped.bottom - clamped.top >= 0.049f)
    }

    @Test
    fun sortNormalizedRegionsForReading_ordersTopToBottomThenLeftToRight() {
        val bottom = NormalizedRect(0.1f, 0.6f, 0.9f, 0.8f)
        val topRight = NormalizedRect(0.55f, 0.1f, 0.95f, 0.3f)
        val topLeft = NormalizedRect(0.05f, 0.1f, 0.45f, 0.3f)

        val sorted = PageRegionDetector.sortNormalizedRegionsForReading(listOf(bottom, topRight, topLeft))
        assertEquals(listOf(topLeft, topRight, bottom), sorted)
    }

    @Test
    fun imageAdjustment_hasChangesDetectsAllModifiers() {
        assertFalse(ImageAdjustment().hasChanges())
        assertTrue(ImageAdjustment(brightness = 5f).hasChanges())
        assertTrue(ImageAdjustment(contrast = -10f).hasChanges())
        assertTrue(ImageAdjustment(sharpness = 20f).hasChanges())
        assertTrue(ImageAdjustment(rotation = 90).hasChanges())
        assertTrue(ImageAdjustment(filter = ScanFilter.CLEAN_DOC).hasChanges())
    }

    @Test
    fun exportPageSize_resolvesCaseInsensitiveNamesWithA4Fallback() {
        assertEquals(ExportPageSize.LETTER, ExportPageSize.fromName("letter"))
        assertEquals(ExportPageSize.LEGAL, ExportPageSize.fromName("Legal"))
        assertEquals(ExportPageSize.A4, ExportPageSize.fromName("unknown"))
    }

    @Test
    fun groqChatPayload_respectsCustomTemperatureAndSystemPrompt() {
        val payload = GroqSummaryService.buildChatPayload(
            systemPrompt = "Clean OCR",
            userPrompt = "Hel1o w0rld",
            model = "openai/gpt-oss-120b",
            temperature = 0.15
        )
        assertEquals(0.15, payload.getDouble("temperature"), 0.001)
        assertEquals("low", payload.getString("reasoning_effort"))
        assertEquals("parsed", payload.getString("reasoning_format"))
    }
}
