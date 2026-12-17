package com.example.scanit.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    AUTO_ENHANCE("Magic Color"),
    CLEAN_DOC("Clean Doc"),
    BLACK_AND_WHITE("B&W Crisp"),
    GRAYSCALE("Grayscale"),
    HIGH_CONTRAST("Vivid OCR")
}

data class ImageAdjustment(
    val brightness: Float = 0f, // Range: -100 to 100
    val contrast: Float = 0f,   // Range: -100 to 100
    val sharpness: Float = 0f,  // Range: 0 to 100
    val rotation: Int = 0,      // Degrees: 0, 90, 180, 270
    val filter: ScanFilter = ScanFilter.ORIGINAL
) {
    fun hasChanges(): Boolean {
        return brightness != 0f ||
            contrast != 0f ||
            sharpness != 0f ||
            rotation != 0 ||
            filter != ScanFilter.ORIGINAL
    }
}

object ImageProcessor {

    /**
     * Loads a bitmap with EXIF orientation applied and optional max-dimension downsampling
     * to prevent OOM and UI thread stalls during previews.
     */
    fun loadBitmap(context: Context, uri: Uri, maxDimension: Int? = null): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            if (maxDimension != null && maxDimension > 0) {
                val longest = max(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > maxDimension * 2) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            var decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            if (maxDimension != null && maxDimension > 0) {
                val currentMax = max(decoded.width, decoded.height)
                if (currentMax > maxDimension) {
                    val scale = maxDimension.toFloat() / currentMax.toFloat()
                    val scaledW = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val scaledH = (decoded.height * scale).toInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true)
                    if (scaled !== decoded) decoded.recycle()
                    decoded = scaled
                }
            }

            applyExifOrientation(decoded, getExifOrientation(context, uri))
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun loadAdjustedPreview(
        context: Context,
        uri: Uri,
        adjustment: ImageAdjustment,
        maxDimension: Int = 1080
    ): Bitmap? = withContext(Dispatchers.Default) {
        val base = loadBitmap(context, uri, maxDimension) ?: return@withContext null
        if (!adjustment.hasChanges()) {
            base
        } else {
            applyAdjustments(
                bitmap = base,
                brightness = adjustment.brightness,
                contrast = adjustment.contrast,
                rotation = adjustment.rotation,
                filter = adjustment.filter,
                sharpness = adjustment.sharpness
            )
        }
    }

    fun applyFilter(bitmap: Bitmap, filter: ScanFilter): Bitmap {
        return when (filter) {
            ScanFilter.ORIGINAL -> bitmap
            ScanFilter.AUTO_ENHANCE -> applyColorMatrix(
                bitmap,
                ColorMatrix(
                    floatArrayOf(
                        1.26f, 0f, 0f, 0f, -20f,
                        0f, 1.26f, 0f, 0f, -20f,
                        0f, 0f, 1.26f, 0f, -20f,
                        0f, 0f, 0f, 1f, 0f
                    )
                ).apply {
                    val sat = ColorMatrix().apply { setSaturation(1.18f) }
                    postConcat(sat)
                }
            )
            ScanFilter.CLEAN_DOC -> applyAdaptivePaperClean(bitmap, binary = false)
            ScanFilter.BLACK_AND_WHITE -> applyAdaptivePaperClean(bitmap, binary = true)
            ScanFilter.GRAYSCALE -> applyColorMatrix(
                bitmap,
                ColorMatrix().apply { setSaturation(0f) }
            )
            ScanFilter.HIGH_CONTRAST -> applyColorMatrix(
                bitmap,
                ColorMatrix(
                    floatArrayOf(
                        1.55f, 0f, 0f, 0f, -60f,
                        0f, 1.55f, 0f, 0f, -60f,
                        0f, 0f, 1.55f, 0f, -60f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }

    fun applyAdjustments(
        bitmap: Bitmap,
        brightness: Float,
        contrast: Float,
        rotation: Int = 0,
        filter: ScanFilter = ScanFilter.ORIGINAL,
        sharpness: Float = 0f
    ): Bitmap {
        var current = bitmap

        if (rotation != 0) {
            current = rotateBitmap(current, rotation)
        }

        if (filter != ScanFilter.ORIGINAL) {
            current = applyFilter(current, filter)
        }

        if (brightness != 0f || contrast != 0f) {
            val brightnessShift = (brightness / 100f) * 255f
            val contrastNorm = contrast / 100f
            val contrastFactor = if (contrastNorm >= 0f) {
                1f + contrastNorm * 2f
            } else {
                (1f + contrastNorm).coerceAtLeast(0.05f)
            }
            val translate = (1f - contrastFactor) * 128f + brightnessShift
            val matrix = ColorMatrix(
                floatArrayOf(
                    contrastFactor, 0f, 0f, 0f, translate,
                    0f, contrastFactor, 0f, 0f, translate,
                    0f, 0f, contrastFactor, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            current = applyColorMatrix(current, matrix)
        }

        if (sharpness > 0f) {
            current = applySharpen(current, (sharpness / 100f).coerceIn(0f, 1f))
        }

        return current
    }

    /**
     * Local adaptive background estimation via integral image to clean uneven shadows
     * while preserving ink crispness for Clean Doc and B&W Crisp filters.
     */
    internal fun applyAdaptivePaperClean(source: Bitmap, binary: Boolean): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        val stride = w + 1
        val integral = LongArray((w + 1) * (h + 1))
        for (y in 0 until h) {
            var rowSum = 0L
            val rowOff = y * w
            val intRow = (y + 1) * stride
            val prevIntRow = y * stride
            for (x in 0 until w) {
                rowSum += luma[rowOff + x]
                integral[intRow + x + 1] = integral[prevIntRow + x + 1] + rowSum
            }
        }

        val radius = max(12, min(w, h) / 24)
        val out = IntArray(w * h)

        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            val r1 = y1 * stride
            val r2 = (y2 + 1) * stride
            val rowOff = y * w
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                val sum = integral[r2 + x2 + 1] - integral[r1 + x2 + 1] - integral[r2 + x1] + integral[r1 + x1]
                val localMean = (sum / count).toInt().coerceAtLeast(1)
                val pxLuma = luma[rowOff + x]

                if (binary) {
                    val isDark = pxLuma < (localMean * 0.86f) && pxLuma < 215
                    out[rowOff + x] = if (isDark) 0xFF0F172A.toInt() else 0xFFFFFFFF.toInt()
                } else {
                    val ratio = pxLuma.toFloat() / localMean.toFloat()
                    val c = pixels[rowOff + x]
                    if (ratio >= 0.96f && pxLuma > 95) {
                        out[rowOff + x] = 0xFFFFFFFF.toInt()
                    } else {
                        val gain = (248f / localMean.toFloat()).coerceIn(0.9f, 2.2f)
                        val r = (((c shr 16) and 0xFF) * gain).toInt().coerceIn(0, 255)
                        val g = (((c shr 8) and 0xFF) * gain).toInt().coerceIn(0, 255)
                        val b = ((c and 0xFF) * gain).toInt().coerceIn(0, 255)
                        out[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
            }
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun applySharpen(source: Bitmap, strength: Float): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3) return source
        val src = IntArray(w * h)
        val dst = src.copyOf()
        source.getPixels(src, 0, w, 0, 0, w, h)

        val amount = 0.8f * strength
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val up = src[idx - w]
                val down = src[idx + w]
                val left = src[idx - 1]
                val right = src[idx + 1]

                val r = sharpenChannel(c, up, down, left, right, 16, amount)
                val g = sharpenChannel(c, up, down, left, right, 8, amount)
                val b = sharpenChannel(c, up, down, left, right, 0, amount)
                dst[idx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun sharpenChannel(
        c: Int,
        up: Int,
        down: Int,
        left: Int,
        right: Int,
        shift: Int,
        amount: Float
    ): Int {
        val center = (c shr shift) and 0xFF
        val avgNeighbors = (
            ((up shr shift) and 0xFF) +
                ((down shr shift) and 0xFF) +
                ((left shr shift) and 0xFF) +
                ((right shr shift) and 0xFF)
            ) / 4f
        return (center + (center - avgNeighbors) * amount).toInt().coerceIn(0, 255)
    }

    private fun applyColorMatrix(bitmap: Bitmap, colorMatrix: ColorMatrix): Bitmap {
        val output = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        return output
    }

    fun getExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                ExifInterface(inputStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }

    fun rotateBitmap(bitmap: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return bitmap
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun cropBitmap(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Bitmap {
        val x = left.coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
        val y = top.coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val width = (right - x).coerceIn(1, bitmap.width - x)
        val height = (bottom - y).coerceIn(1, bitmap.height - y)
        return Bitmap.createBitmap(bitmap, x, y, width, height)
    }

    fun saveAdjustedBitmap(context: Context, bitmap: Bitmap, prefix: String = "adjusted"): Uri {
        val outputFile = File(context.cacheDir, "${prefix}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outputFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        return Uri.fromFile(outputFile)
    }

    fun saveAdjustedBitmap(context: Context, bitmap: Bitmap, originalUri: Uri): Uri {
        return saveAdjustedBitmap(context, bitmap, "adjusted")
    }

    fun getAdjustedBitmap(context: Context, uri: Uri, adjustment: ImageAdjustment): Bitmap? {
        val originalBitmap = loadBitmap(context, uri) ?: return null
        return if (!adjustment.hasChanges()) {
            originalBitmap
        } else {
            applyAdjustments(
                originalBitmap,
                adjustment.brightness,
                adjustment.contrast,
                adjustment.rotation,
                adjustment.filter,
                adjustment.sharpness
            )
        }
    }
}
