package com.example.scanit.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.itextpdf.io.font.constants.StandardFonts
import com.itextpdf.io.image.ImageDataFactory
import com.itextpdf.kernel.font.PdfFontFactory
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.pdf.PdfDocument
import com.itextpdf.kernel.pdf.PdfWriter
import com.itextpdf.kernel.pdf.canvas.PdfCanvas
import com.itextpdf.layout.Canvas
import com.itextpdf.layout.Document
import com.itextpdf.layout.element.AreaBreak
import com.itextpdf.layout.element.Paragraph
import com.itextpdf.layout.properties.AreaBreakType
import com.itextpdf.layout.properties.HorizontalAlignment
import com.itextpdf.layout.properties.TextAlignment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.util.Units
import org.apache.poi.xwpf.usermodel.LineSpacingRule
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.XWPFDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger

enum class ExportPageSize(val label: String, val widthPt: Float, val heightPt: Float) {
    A4("A4", 595f, 842f),
    LETTER("Letter", 612f, 792f),
    LEGAL("Legal", 612f, 1008f);

    fun toITextPageSize(): PageSize = when (this) {
        A4 -> PageSize.A4
        LETTER -> PageSize.LETTER
        LEGAL -> PageSize.LEGAL
    }

    companion object {
        fun fromName(value: String): ExportPageSize =
            values().firstOrNull { it.label.equals(value, ignoreCase = true) } ?: A4
    }
}

enum class ExportFontFamily(
    val label: String,
    val pdfRegularFont: String,
    val pdfBoldFont: String,
    val wordFontName: String
) {
    SANS("Sans Serif", StandardFonts.HELVETICA, StandardFonts.HELVETICA_BOLD, "Calibri"),
    SERIF("Serif", StandardFonts.TIMES_ROMAN, StandardFonts.TIMES_BOLD, "Georgia"),
    MONO("Monospace", StandardFonts.COURIER, StandardFonts.COURIER_BOLD, "Consolas")
}

enum class ExportTextAlignment(val label: String) {
    LEFT("Left"),
    JUSTIFIED("Justify"),
    CENTER("Center")
}

enum class ExportMarginPreset(val label: String, val marginPt: Float) {
    NONE("None", 12f),
    NARROW("Narrow", 32f),
    NORMAL("Normal", 54f),
    WIDE("Wide", 72f)
}

data class DocumentFormattingOptions(
    val pageSize: ExportPageSize = ExportPageSize.A4,
    val fontFamily: ExportFontFamily = ExportFontFamily.SANS,
    val fontSizePt: Float = 12f,
    val lineSpacing: Float = 1.4f,
    val alignment: ExportTextAlignment = ExportTextAlignment.LEFT,
    val margins: ExportMarginPreset = ExportMarginPreset.NORMAL,
    val title: String = "",
    val includePageNumbers: Boolean = true
)

data class ImagePdfOptions(
    val pageSize: ExportPageSize = ExportPageSize.A4,
    val margins: ExportMarginPreset = ExportMarginPreset.NARROW,
    val qualityPercent: Int = 90,
    val includePageNumbers: Boolean = true,
    val landscape: Boolean = false
)

class FileUtil {
    companion object {
        fun getOutputDirectory(context: Context): File {
            val mediaDir = context.externalMediaDirs.firstOrNull()?.let {
                File(it, "ScanIt").apply { mkdirs() }
            }
            return if (mediaDir != null && mediaDir.exists()) mediaDir else context.filesDir
        }

        fun createTempCameraImageUri(context: Context): Uri {
            val file = File(context.cacheDir, "temp_image_${System.currentTimeMillis()}.jpg")
            file.createNewFile()
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
        }

        fun getShareableUri(context: Context, file: File): Uri {
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
        }

        fun saveImageFromUri(context: Context, uri: Uri): File {
            val outputFile = File(getOutputDirectory(context), "IMG_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outputFile).use { output ->
                    input.copyTo(output)
                }
            }
            return outputFile
        }

        fun getScannedFiles(context: Context): List<File> {
            val supportedExtensions = setOf("pdf", "docx", "txt", "jpg", "jpeg", "png", "webp")
            return getOutputDirectory(context)
                .listFiles { file ->
                    file.isFile && file.extension.lowercase() in supportedExtensions
                }
                ?.sortedByDescending { it.lastModified() }
                ?: emptyList()
        }
    }
}

private fun sanitizeFileName(rawName: String, fallbackPrefix: String = "SCANit"): String {
    val cleaned = rawName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
    return cleaned.ifEmpty { "${fallbackPrefix}_${System.currentTimeMillis()}" }
}

private fun mirrorToPublicDocuments(
    context: Context,
    internalFile: File,
    mimeType: String
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, internalFile.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/SCANit")
        }
        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
        uri?.let { targetUri ->
            resolver.openOutputStream(targetUri)?.use { out ->
                FileInputStream(internalFile).use { input ->
                    input.copyTo(out)
                }
            }
        }
    } else {
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            "SCANit"
        ).apply { mkdirs() }
        val publicFile = File(publicDir, internalFile.name)
        FileInputStream(internalFile).use { input ->
            FileOutputStream(publicFile).use { out ->
                input.copyTo(out)
            }
        }
    }
}

suspend fun saveFormattedTextAsPdf(
    context: Context,
    text: String,
    fileName: String,
    formatting: DocumentFormattingOptions = DocumentFormattingOptions()
): File = withContext(Dispatchers.IO) {
    val safeName = sanitizeFileName(fileName, "SCANit_Doc")
    val outFile = File(FileUtil.getOutputDirectory(context), "$safeName.pdf")

    val writer = PdfWriter(outFile)
    val pdf = PdfDocument(writer)
    val pageSize = formatting.pageSize.toITextPageSize()
    val document = Document(pdf, pageSize, false)
    val margin = formatting.margins.marginPt
    document.setMargins(margin, margin, margin + if (formatting.includePageNumbers) 14f else 0f, margin)

    val regularFont = PdfFontFactory.createFont(formatting.fontFamily.pdfRegularFont)
    val boldFont = PdfFontFactory.createFont(formatting.fontFamily.pdfBoldFont)
    val pdfAlignment = when (formatting.alignment) {
        ExportTextAlignment.LEFT -> TextAlignment.LEFT
        ExportTextAlignment.JUSTIFIED -> TextAlignment.JUSTIFIED
        ExportTextAlignment.CENTER -> TextAlignment.CENTER
    }

    if (formatting.title.isNotBlank()) {
        val titleParagraph = Paragraph(formatting.title.trim())
            .setFont(boldFont)
            .setFontSize(formatting.fontSizePt + 6f)
            .setTextAlignment(pdfAlignment)
            .setMarginBottom(14f)
        document.add(titleParagraph)
    }

    val normalizedLines = text.replace("\r\n", "\n").split("\n")
    normalizedLines.forEach { line ->
        val paragraph = if (line.isBlank()) {
            Paragraph(" ")
                .setFont(regularFont)
                .setFontSize(formatting.fontSizePt * 0.6f)
                .setMarginBottom(2f)
        } else {
            Paragraph(line)
                .setFont(regularFont)
                .setFontSize(formatting.fontSizePt)
                .setMultipliedLeading(formatting.lineSpacing)
                .setTextAlignment(pdfAlignment)
                .setMarginBottom(6f)
        }
        document.add(paragraph)
    }

    if (formatting.includePageNumbers) {
        val totalPages = pdf.numberOfPages.coerceAtLeast(1)
        for (i in 1..totalPages) {
            val pdfPage = pdf.getPage(i)
            val pageRect = pdfPage.pageSize
            val canvas = Canvas(PdfCanvas(pdfPage), pageRect)
            canvas.setFont(regularFont).setFontSize(9f)
            canvas.showTextAligned(
                Paragraph("Page $i of $totalPages"),
                pageRect.width / 2f,
                20f,
                TextAlignment.CENTER
            )
            canvas.close()
        }
    }

    document.close()
    mirrorToPublicDocuments(context, outFile, "application/pdf")
    outFile
}

suspend fun saveFormattedTextAsWord(
    context: Context,
    text: String,
    fileName: String,
    formatting: DocumentFormattingOptions = DocumentFormattingOptions()
): File = withContext(Dispatchers.IO) {
    val safeName = sanitizeFileName(fileName, "SCANit_Doc")
    val outFile = File(FileUtil.getOutputDirectory(context), "$safeName.docx")
    val document = XWPFDocument()

    // Configure page dimensions and margins in twips (1 point = 20 twips).
    val sectPr = document.document.body.sectPr ?: document.document.body.addNewSectPr()
    val pgSz = sectPr.pgSz ?: sectPr.addNewPgSz()
    pgSz.w = BigInteger.valueOf((formatting.pageSize.widthPt * 20).toLong())
    pgSz.h = BigInteger.valueOf((formatting.pageSize.heightPt * 20).toLong())

    val pgMar = sectPr.pgMar ?: sectPr.addNewPgMar()
    val marginTwips = BigInteger.valueOf((formatting.margins.marginPt * 20).toLong())
    pgMar.top = marginTwips
    pgMar.bottom = marginTwips
    pgMar.left = marginTwips
    pgMar.right = marginTwips

    val wordAlignment = when (formatting.alignment) {
        ExportTextAlignment.LEFT -> ParagraphAlignment.LEFT
        ExportTextAlignment.JUSTIFIED -> ParagraphAlignment.BOTH
        ExportTextAlignment.CENTER -> ParagraphAlignment.CENTER
    }

    if (formatting.title.isNotBlank()) {
        val titleParagraph = document.createParagraph().apply {
            alignment = wordAlignment
            spacingAfter = 240
        }
        titleParagraph.createRun().apply {
            fontFamily = formatting.fontFamily.wordFontName
            fontSize = (formatting.fontSizePt + 6f).toInt()
            isBold = true
            setText(formatting.title.trim())
        }
    }

    text.replace("\r\n", "\n").split("\n").forEach { line ->
        val paragraph = document.createParagraph().apply {
            alignment = wordAlignment
            spacingLineRule = LineSpacingRule.AUTO
            setSpacingBetween(formatting.lineSpacing.toDouble())
            spacingAfter = if (line.isBlank()) 80 else 120
        }
        paragraph.createRun().apply {
            fontFamily = formatting.fontFamily.wordFontName
            fontSize = formatting.fontSizePt.toInt()
            setText(line)
        }
    }

    FileOutputStream(outFile).use { out ->
        document.write(out)
    }
    document.close()

    mirrorToPublicDocuments(
        context,
        outFile,
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )
    outFile
}

suspend fun saveFormattedTextAsTxt(
    context: Context,
    text: String,
    fileName: String,
    title: String = ""
): File = withContext(Dispatchers.IO) {
    val safeName = sanitizeFileName(fileName, "SCANit_Text")
    val outFile = File(FileUtil.getOutputDirectory(context), "$safeName.txt")
    val fullContent = if (title.isNotBlank()) {
        "${title.trim()}\n${"=".repeat(title.trim().length.coerceAtMost(48))}\n\n$text"
    } else {
        text
    }
    FileOutputStream(outFile).use { out ->
        out.write(fullContent.toByteArray(Charsets.UTF_8))
    }
    mirrorToPublicDocuments(context, outFile, "text/plain")
    outFile
}

suspend fun saveImagesAsPdf(
    context: Context,
    uris: List<Uri>,
    fileName: String,
    options: ImagePdfOptions = ImagePdfOptions()
): File = withContext(Dispatchers.IO) {
    val safeName = sanitizeFileName(fileName, "SCANit_Document")
    val outFile = File(FileUtil.getOutputDirectory(context), "$safeName.pdf")

    val writer = PdfWriter(outFile)
    val pdf = PdfDocument(writer)
    val baseSize = options.pageSize.toITextPageSize()
    val pageSize = if (options.landscape) baseSize.rotate() else baseSize
    val document = Document(pdf, pageSize, false)
    val margin = options.margins.marginPt
    val bottomMargin = margin + if (options.includePageNumbers) 14f else 0f
    document.setMargins(margin, margin, bottomMargin, margin)

    val availW = (pageSize.width - margin * 2f).coerceAtLeast(100f)
    val availH = (pageSize.height - margin - bottomMargin).coerceAtLeast(100f)

    uris.forEachIndexed { index, uri ->
        val bitmap = ImageProcessor.loadBitmap(context, uri, maxDimension = 2400) ?: return@forEachIndexed
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, options.qualityPercent.coerceIn(50, 100), stream)
        bitmap.recycle()

        if (index > 0) {
            document.add(AreaBreak(AreaBreakType.NEXT_PAGE))
        }
        val imageData = ImageDataFactory.create(stream.toByteArray())
        val pdfImage = com.itextpdf.layout.element.Image(imageData).apply {
            scaleToFit(availW, availH)
            setHorizontalAlignment(HorizontalAlignment.CENTER)
        }
        document.add(pdfImage)
    }

    if (options.includePageNumbers && pdf.numberOfPages > 0) {
        val font = PdfFontFactory.createFont(StandardFonts.HELVETICA)
        val total = pdf.numberOfPages
        for (i in 1..total) {
            val pdfPage = pdf.getPage(i)
            val rect = pdfPage.pageSize
            val canvas = Canvas(PdfCanvas(pdfPage), rect)
            canvas.setFont(font).setFontSize(9f)
            canvas.showTextAligned(
                Paragraph("Page $i of $total"),
                rect.width / 2f,
                16f,
                TextAlignment.CENTER
            )
            canvas.close()
        }
    }

    document.close()
    mirrorToPublicDocuments(context, outFile, "application/pdf")
    outFile
}

suspend fun saveImagesAsWord(
    context: Context,
    uris: List<Uri>,
    fileName: String,
    options: ImagePdfOptions = ImagePdfOptions()
): File = withContext(Dispatchers.IO) {
    val safeName = sanitizeFileName(fileName, "SCANit_Document")
    val outFile = File(FileUtil.getOutputDirectory(context), "$safeName.docx")
    val document = XWPFDocument()

    val baseSize = options.pageSize
    val pageW = if (options.landscape) baseSize.heightPt else baseSize.widthPt
    val pageH = if (options.landscape) baseSize.widthPt else baseSize.heightPt

    val sectPr = document.document.body.sectPr ?: document.document.body.addNewSectPr()
    val pgSz = sectPr.pgSz ?: sectPr.addNewPgSz()
    pgSz.w = BigInteger.valueOf((pageW * 20).toLong())
    pgSz.h = BigInteger.valueOf((pageH * 20).toLong())

    val pgMar = sectPr.pgMar ?: sectPr.addNewPgMar()
    val marginTwips = BigInteger.valueOf((options.margins.marginPt * 20).toLong())
    pgMar.top = marginTwips
    pgMar.bottom = marginTwips
    pgMar.left = marginTwips
    pgMar.right = marginTwips

    val maxTargetW = (pageW - options.margins.marginPt * 2f).coerceAtLeast(180f)
    val maxTargetH = (pageH - options.margins.marginPt * 2f).coerceAtLeast(240f)

    uris.forEachIndexed { index, uri ->
        val bitmap = ImageProcessor.loadBitmap(context, uri, maxDimension = 2200) ?: return@forEachIndexed
        val scale = minOf(
            maxTargetW / bitmap.width.toFloat().coerceAtLeast(1f),
            maxTargetH / bitmap.height.toFloat().coerceAtLeast(1f)
        )
        val drawW = (bitmap.width * scale).toDouble()
        val drawH = (bitmap.height * scale).toDouble()

        val bytesStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, options.qualityPercent.coerceIn(50, 100), bytesStream)
        bitmap.recycle()

        val paragraph = document.createParagraph().apply {
            alignment = ParagraphAlignment.CENTER
            if (index > 0) isPageBreak = true
        }
        val run = paragraph.createRun()
        ByteArrayInputStream(bytesStream.toByteArray()).use { imgInput ->
            run.addPicture(
                imgInput,
                XWPFDocument.PICTURE_TYPE_JPEG,
                "scan_page_${index + 1}.jpg",
                Units.toEMU(drawW),
                Units.toEMU(drawH)
            )
        }
    }

    FileOutputStream(outFile).use { out ->
        document.write(out)
    }
    document.close()

    mirrorToPublicDocuments(
        context,
        outFile,
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    )
    outFile
}
