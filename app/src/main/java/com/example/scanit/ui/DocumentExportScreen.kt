package com.example.scanit.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.scanit.ui.common.IosBackButton
import com.example.scanit.ui.common.LiquidGlassCard
import com.example.scanit.ui.common.LiquidGlassPillButton
import com.example.scanit.ui.viewmodel.SettingsViewModel
import com.example.scanit.util.ExportMarginPreset
import com.example.scanit.util.ExportPageSize
import com.example.scanit.util.FileUtil
import com.example.scanit.util.ImagePdfOptions
import com.example.scanit.util.saveImagesAsPdf
import com.example.scanit.util.saveImagesAsWord
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentExportScreen(
    imageUris: List<Uri>,
    settingsViewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit,
    onExtractTextAndSummarize: (List<Uri>) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultPdfSize by settingsViewModel.pdfPageSize.collectAsState(initial = "A4")

    var fileName by remember { mutableStateOf("SCANit_Document_${System.currentTimeMillis()}") }
    var pageSize by remember(defaultPdfSize) { mutableStateOf(ExportPageSize.fromName(defaultPdfSize)) }
    var margins by remember { mutableStateOf(ExportMarginPreset.NARROW) }
    var qualityPercent by remember { mutableStateOf(90) }
    var landscape by remember { mutableStateOf(false) }
    var includePageNumbers by remember { mutableStateOf(true) }

    var isExporting by remember { mutableStateOf(false) }
    var savedFile by remember { mutableStateOf<File?>(null) }
    var savedMimeType by remember { mutableStateOf("application/pdf") }

    fun openFile(file: File, mimeType: String) {
        try {
            val uri = FileUtil.getShareableUri(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
        } catch (_: Exception) {
            Toast.makeText(context, "No viewer app found for ${file.extension}", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFile(file: File, mimeType: String) {
        try {
            val uri = FileUtil.getShareableUri(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        } catch (e: Exception) {
            Toast.makeText(context, "Share error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Document Export",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IosBackButton(onClick = onNavigateBack)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { paddingValues ->
            val currentSaved = savedFile
            if (currentSaved != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        contentPadding = PaddingValues(28.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Document Saved",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${currentSaved.name} • Documents/SCANit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { openFile(currentSaved, savedMimeType) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open")
                                }
                                FilledTonalButton(
                                    onClick = { shareFile(currentSaved, savedMimeType) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            LiquidGlassPillButton(
                                text = "Done • Back to Home",
                                onClick = onNavigateHome,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "${imageUris.size} scanned page${if (imageUris.size > 1) "s" else ""} ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = fileName,
                                onValueChange = { fileName = it },
                                label = { Text("File Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }

                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Layout & Compression",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            DocChipRow(
                                label = "Page Size",
                                options = ExportPageSize.values().toList(),
                                selected = pageSize,
                                titleOf = { it.label },
                                onSelected = { pageSize = it }
                            )

                            DocChipRow(
                                label = "Orientation",
                                options = listOf(false, true),
                                selected = landscape,
                                titleOf = { if (it) "Landscape" else "Portrait" },
                                onSelected = { landscape = it }
                            )

                            DocChipRow(
                                label = "Page Margins",
                                options = listOf(ExportMarginPreset.NONE, ExportMarginPreset.NARROW, ExportMarginPreset.NORMAL),
                                selected = margins,
                                titleOf = { it.label },
                                onSelected = { margins = it }
                            )

                            DocChipRow(
                                label = "Image Quality",
                                options = listOf(95, 85, 70),
                                selected = qualityPercent,
                                titleOf = {
                                    when (it) {
                                        95 -> "High (95%)"
                                        85 -> "Balanced (85%)"
                                        else -> "Compact (70%)"
                                    }
                                },
                                onSelected = { qualityPercent = it }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Page Numbers Footer (PDF)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Switch(
                                    checked = includePageNumbers,
                                    onCheckedChange = { includePageNumbers = it }
                                )
                            }
                        }
                    }

                    val options = ImagePdfOptions(
                        pageSize = pageSize,
                        margins = margins,
                        qualityPercent = qualityPercent,
                        includePageNumbers = includePageNumbers,
                        landscape = landscape
                    )

                    LiquidGlassPillButton(
                        text = if (isExporting) "Generating PDF..." else "Save as PDF (${pageSize.label})",
                        icon = Icons.Default.PictureAsPdf,
                        enabled = !isExporting && imageUris.isNotEmpty(),
                        onClick = {
                            isExporting = true
                            scope.launch {
                                try {
                                    val file = saveImagesAsPdf(context, imageUris, fileName, options)
                                    savedMimeType = "application/pdf"
                                    savedFile = file
                                } catch (e: Exception) {
                                    Toast.makeText(context, "PDF error: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    isExporting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    LiquidGlassPillButton(
                        text = "Save as Word (.docx)",
                        icon = Icons.Default.Description,
                        enabled = !isExporting && imageUris.isNotEmpty(),
                        accentTint = MaterialTheme.colorScheme.secondary,
                        onClick = {
                            isExporting = true
                            scope.launch {
                                try {
                                    val file = saveImagesAsWord(context, imageUris, fileName, options)
                                    savedMimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                    savedFile = file
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Word error: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    isExporting = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = { onExtractTextAndSummarize(imageUris) },
                        enabled = !isExporting && imageUris.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Extract Text & AI Summary")
                    }
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> DocChipRow(
    label: String,
    options: List<T>,
    selected: T,
    titleOf: (T) -> String,
    onSelected: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelected(option) },
                    label = { Text(titleOf(option)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }
    }
}
