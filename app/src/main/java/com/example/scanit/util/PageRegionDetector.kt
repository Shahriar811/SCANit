package com.example.scanit.util

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized bounding region on a page, where coordinates are in 0f..1f relative to image width/height.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun clamped(minSize: Float = 0.04f): NormalizedRect {
        val l = left.coerceIn(0f, 1f - minSize)
        val t = top.coerceIn(0f, 1f - minSize)
        val r = right.coerceIn(l + minSize, 1f)
        val b = bottom.coerceIn(t + minSize, 1f)
        return NormalizedRect(l, t, r, b)
    }

    fun toRectF(): RectF = RectF(left, top, right, bottom)
}

data class DetectedTextRegion(
    val id: Int,
    val bounds: NormalizedRect,
    val previewText: String,
    val isSelected: Boolean = true
)

data class AutoDetectionResult(
    val pageBounds: NormalizedRect,
    val textRegions: List<DetectedTextRegion>
)

/**
 * Detects both overall document/article boundaries and individual selectable text blocks on a page.
 */
object PageRegionDetector {

    suspend fun detectPageAndTextRegions(bitmap: Bitmap): AutoDetectionResult = withContext(Dispatchers.Default) {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)

        val blocks = detectTextBlocks(bitmap)
        val textRegions = blocks.mapIndexed { idx, pair ->
            val rect = pair.first
            val norm = NormalizedRect(
                left = (rect.left.toFloat() / w).coerceIn(0f, 1f),
                top = (rect.top.toFloat() / h).coerceIn(0f, 1f),
                right = (rect.right.toFloat() / w).coerceIn(0f, 1f),
                bottom = (rect.bottom.toFloat() / h).coerceIn(0f, 1f)
            ).clamped(0.01f)
            DetectedTextRegion(
                id = idx,
                bounds = norm,
                previewText = pair.second,
                isSelected = true
            )
        }

        val pageBounds = if (textRegions.isNotEmpty()) {
            // Add comfortable reading margin around the detected text blocks.
            val padX = 0.03f
            val padY = 0.03f
            NormalizedRect(
                left = (textRegions.minOf { it.bounds.left } - padX).coerceAtLeast(0f),
                top = (textRegions.minOf { it.bounds.top } - padY).coerceAtLeast(0f),
                right = (textRegions.maxOf { it.bounds.right } + padX).coerceAtMost(1f),
                bottom = (textRegions.maxOf { it.bounds.bottom } + padY).coerceAtMost(1f)
            ).clamped()
        } else {
            detectVisualPaperBounds(bitmap)
        }

        AutoDetectionResult(
            pageBounds = pageBounds,
            textRegions = textRegions
        )
    }

    /**
     * Pure pixel-based page border fallback when no OCR blocks are found (e.g. blank forms/photos).
     */
    internal fun detectVisualPaperBounds(bitmap: Bitmap): NormalizedRect {
        val sampleW = 160
        val sampleH = ((bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)) * sampleW)
            .toInt()
            .coerceIn(40, 240)
        val scaled = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val pixels = IntArray(sampleW * sampleH)
        scaled.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        if (scaled !== bitmap) scaled.recycle()

        val luma = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        // Estimate background border luma from the outer 4-pixel ring.
        var borderSum = 0L
        var borderCount = 0
        for (y in 0 until sampleH) {
            for (x in 0 until sampleW) {
                if (x < 4 || x >= sampleW - 4 || y < 4 || y >= sampleH - 4) {
                    borderSum += luma[y * sampleW + x]
                    borderCount++
                }
            }
        }
        val borderMean = (borderSum / borderCount.coerceAtLeast(1)).toInt()

        var minX = sampleW
        var minY = sampleH
        var maxX = 0
        var maxY = 0
        var hits = 0

        for (y in 2 until sampleH - 2) {
            for (x in 2 until sampleW - 2) {
                val idx = y * sampleW + x
                val grad = abs(luma[idx + 1] - luma[idx - 1]) + abs(luma[idx + sampleW] - luma[idx - sampleW])
                val contrastFromEdge = abs(luma[idx] - borderMean)
                if (grad > 38 || contrastFromEdge > 36) {
                    minX = min(minX, x)
                    minY = min(minY, y)
                    maxX = max(maxX, x)
                    maxY = max(maxY, y)
                    hits++
                }
            }
        }

        if (hits < 25 || maxX <= minX + 10 || maxY <= minY + 10) {
            return NormalizedRect(0.06f, 0.06f, 0.94f, 0.94f)
        }

        return NormalizedRect(
            left = (minX.toFloat() / sampleW - 0.02f).coerceIn(0f, 0.85f),
            top = (minY.toFloat() / sampleH - 0.02f).coerceIn(0f, 0.85f),
            right = (maxX.toFloat() / sampleW + 0.02f).coerceIn(0.15f, 1f),
            bottom = (maxY.toFloat() / sampleH + 0.02f).coerceIn(0.15f, 1f)
        ).clamped()
    }

    /**
     * Combines multiple selected normalized text regions on a single page into a stacked bitmap
     * so OCR/exports only receive the user-selected areas.
     */
    fun combineSelectedRegionsBitmap(source: Bitmap, regions: List<NormalizedRect>): Bitmap {
        if (regions.isEmpty()) return source
        if (regions.size == 1) {
            val r = regions.first()
            return ImageProcessor.cropBitmap(
                source,
                (r.left * source.width).toInt(),
                (r.top * source.height).toInt(),
                (r.right * source.width).toInt(),
                (r.bottom * source.height).toInt()
            )
        }

        val ordered = sortNormalizedRegionsForReading(regions)
        val crops = ordered.map { r ->
            ImageProcessor.cropBitmap(
                source,
                (r.left * source.width).toInt(),
                (r.top * source.height).toInt(),
                (r.right * source.width).toInt(),
                (r.bottom * source.height).toInt()
            )
        }

        val gap = 24
        val totalWidth = crops.maxOf { it.width }.coerceAtLeast(1)
        val totalHeight = crops.sumOf { it.height } + gap * (crops.size - 1)
        val result = Bitmap.createBitmap(totalWidth, totalHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(result)
        canvas.drawColor(android.graphics.Color.WHITE)

        var yOffset = 0f
        crops.forEach { crop ->
            canvas.drawBitmap(crop, 0f, yOffset, null)
            yOffset += crop.height + gap
            if (crop !== source) crop.recycle()
        }
        return result
    }

    internal fun sortNormalizedRegionsForReading(regions: List<NormalizedRect>): List<NormalizedRect> {
        return regions.sortedWith(compareBy<NormalizedRect> { (it.top * 20).toInt() }.thenBy { it.left })
    }

    private suspend fun detectTextBlocks(bitmap: Bitmap): List<Pair<android.graphics.Rect, String>> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            suspendCancellableCoroutine { continuation ->
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        val blocks = visionText.textBlocks.mapNotNull { block ->
                            val box = block.boundingBox
                            val text = block.text.trim()
                            if (box != null && text.isNotEmpty()) {
                                box to text
                            } else {
                                null
                            }
                        }
                        if (continuation.isActive) continuation.resume(blocks)
                    }
                    .addOnFailureListener {
                        if (continuation.isActive) continuation.resume(emptyList())
                    }
            }
        } finally {
            recognizer.close()
        }
    }
}
