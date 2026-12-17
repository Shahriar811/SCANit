package com.example.scanit.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

object SummaryTextFormatter {
    private val HEADING_REGEX = Regex("^#{1,6}\\s+(.+)$")
    private val BULLET_REGEX = Regex("^[-*]\\s+(.+)$")
    private val MULTI_BLANK_LINES_REGEX = Regex("\\n{3,}")

    /**
     * Normalizes markdown bullets/headings into clean readable lines while preserving inline **bold**.
     */
    fun normalizeLines(raw: String): String {
        val cleaned = raw.trim().replace("\r\n", "\n")
        val normalized = cleaned.lines().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            when {
                HEADING_REGEX.matches(trimmed) -> {
                    val title = HEADING_REGEX.find(trimmed)?.groupValues?.get(1).orEmpty().trim()
                    if (title.startsWith("**") && title.endsWith("**")) title else "**$title**"
                }
                BULLET_REGEX.matches(trimmed) -> {
                    val content = BULLET_REGEX.find(trimmed)?.groupValues?.get(1).orEmpty()
                    "• $content"
                }
                else -> line
            }
        }
        return normalized.replace(MULTI_BLANK_LINES_REGEX, "\n\n")
    }

    /**
     * Strips markdown asterisks for plain-text copy, share, and file export.
     */
    fun toPlainText(raw: String): String {
        return normalizeLines(raw).replace("**", "")
    }

    /**
     * Converts **bold** segments into styled AnnotatedString spans for Compose rendering.
     */
    fun toAnnotatedString(raw: String): AnnotatedString {
        val text = normalizeLines(raw)
        return buildAnnotatedString {
            var cursor = 0
            while (cursor < text.length) {
                val startBold = text.indexOf("**", cursor)
                if (startBold == -1) {
                    append(text.substring(cursor))
                    break
                }
                if (startBold > cursor) {
                    append(text.substring(cursor, startBold))
                }
                val endBold = text.indexOf("**", startBold + 2)
                if (endBold == -1) {
                    append(text.substring(startBold))
                    break
                }
                val boldContent = text.substring(startBold + 2, endBold)
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(boldContent)
                }
                cursor = endBold + 2
            }
        }
    }
}
