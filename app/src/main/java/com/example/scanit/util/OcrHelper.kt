package com.example.scanit.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Sequential, column-aware ML Kit OCR helper that normalizes EXIF orientation
 * and preserves natural reading order across single and multi-page scans.
 */
object OcrHelper {

    suspend fun extractTextFromImages(
        context: Context,
        uris: List<Uri>,
        ignoreNumbers: Boolean,
        enhanceForOcr: Boolean = true
    ): String = withContext(Dispatchers.Default) {
        if (uris.isEmpty()) return@withContext ""

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val pages = mutableListOf<String>()
            for (uri in uris) {
                val loaded = ImageProcessor.loadBitmap(context, uri, maxDimension = 2200) ?: continue
                val prepared = if (enhanceForOcr) {
                    ImageProcessor.applyAdjustments(
                        bitmap = loaded,
                        brightness = 0f,
                        contrast = 12f,
                        rotation = 0,
                        filter = ScanFilter.ORIGINAL,
                        sharpness = 35f
                    )
                } else {
                    loaded
                }

                val visionText = recognizeBitmap(recognizer, prepared)
                if (prepared !== loaded) prepared.recycle()
                loaded.recycle()

                val orderedText = assembleReadingOrder(visionText)
                val filtered = if (ignoreNumbers) {
                    orderedText.replace(Regex("[0-9]"), "")
                } else {
                    orderedText
                }.trim()

                if (filtered.isNotEmpty()) {
                    pages.add(filtered)
                }
            }
            pages.joinToString("\n\n")
        } finally {
            recognizer.close()
        }
    }

    /**
     * Sorts ML Kit blocks in natural reading order, handling multi-column articles cleanly
     * when blocks fall into distinct side-by-side vertical columns.
     */
    internal fun assembleReadingOrder(visionText: Text): String {
        val blocks = visionText.textBlocks.filter { it.text.isNotBlank() }
        if (blocks.isEmpty()) return visionText.text.trim()

        val withBoxes = blocks.mapNotNull { block ->
            val box = block.boundingBox ?: return@mapNotNull null
            Triple(block.text.trim(), box, box.centerX())
        }
        if (withBoxes.isEmpty()) return visionText.text.trim()

        val maxRight = withBoxes.maxOf { it.second.right }.coerceAtLeast(1)
        val minLeft = withBoxes.minOf { it.second.left }
        val pageWidth = (maxRight - minLeft).coerceAtLeast(1)
        val midX = minLeft + pageWidth / 2

        val leftBlocks = withBoxes.filter { it.second.right <= midX + pageWidth * 0.08f }
        val rightBlocks = withBoxes.filter { it.second.left >= midX - pageWidth * 0.08f }
        val spanningBlocks = withBoxes.filter {
            it !in leftBlocks && it !in rightBlocks
        }

        val isTwoColumn = leftBlocks.size >= 2 &&
            rightBlocks.size >= 2 &&
            spanningBlocks.size <= 2 &&
            leftBlocks.none { it in rightBlocks }

        val ordered = if (isTwoColumn) {
            val topHeaders = spanningBlocks.filter {
                it.second.top < minOf(
                    leftBlocks.minOf { l -> l.second.top },
                    rightBlocks.minOf { r -> r.second.top }
                )
            }.sortedBy { it.second.top }
            val remainingSpan = spanningBlocks.filter { it !in topHeaders }.sortedBy { it.second.top }
            topHeaders +
                leftBlocks.sortedBy { it.second.top } +
                rightBlocks.sortedBy { it.second.top } +
                remainingSpan
        } else {
            withBoxes.sortedWith(compareBy<Triple<String, android.graphics.Rect, Int>> {
                it.second.top / 24
            }.thenBy { it.second.left })
        }

        return ordered.joinToString("\n\n") { it.first }
    }

    private suspend fun recognizeBitmap(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        bitmap: Bitmap
    ): Text = suspendCancellableCoroutine { continuation ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (continuation.isActive) {
                    continuation.resume(visionText)
                }
            }
            .addOnFailureListener { exception ->
                if (continuation.isActive) {
                    continuation.resumeWithException(exception)
                }
            }
    }
}
