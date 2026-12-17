package com.example.scanit.util

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryTextFormatterTest {

    @Test
    fun normalizeLines_convertsHeadingsAndHyphenBullets() {
        val raw = """
            ## Overview
            - First takeaway
            * Second takeaway
            
            
            
            Closing remark.
        """.trimIndent()

        val normalized = SummaryTextFormatter.normalizeLines(raw)
        assertEquals("**Overview**\n• First takeaway\n• Second takeaway\n\nClosing remark.", normalized)
    }

    @Test
    fun toPlainText_removesMarkdownBoldMarkers() {
        val raw = "## Summary\n- **Fast inference** improves UX."
        assertEquals("Summary\n• Fast inference improves UX.", SummaryTextFormatter.toPlainText(raw))
    }

    @Test
    fun toAnnotatedString_appliesBoldSpanStylesWithoutAsterisks() {
        val annotated = SummaryTextFormatter.toAnnotatedString("Key **insight** here")
        assertEquals("Key insight here", annotated.text)
        assertTrue(
            annotated.spanStyles.any {
                it.item.fontWeight == FontWeight.SemiBold && it.start == 4 && it.end == 11
            }
        )
    }
}
