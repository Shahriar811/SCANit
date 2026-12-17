package com.example.scanit.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scanit.ui.common.IosBackButton
import com.example.scanit.ui.common.LiquidGlassCard
import com.example.scanit.ui.common.LiquidGlassPillButton
import com.example.scanit.ui.viewmodel.ExportViewModel
import com.example.scanit.ui.viewmodel.SettingsViewModel
import com.example.scanit.util.ExportFontFamily
import com.example.scanit.util.ExportMarginPreset
import com.example.scanit.util.ExportPageSize
import com.example.scanit.util.ExportTextAlignment
import com.example.scanit.util.FileUtil
import com.example.scanit.util.GroqSummaryService
import com.example.scanit.util.saveFormattedTextAsPdf
import com.example.scanit.util.saveFormattedTextAsTxt
import com.example.scanit.util.saveFormattedTextAsWord
import kotlinx.coroutines.launch
import java.io.File

private enum class ExportTab(val label: String) {
    FORMAT_EXPORT("Format & Export"),
    EDIT_TEXT("Edit Text")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    exportViewModel: ExportViewModel,
    settingsViewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateHome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by exportViewModel.state.collectAsState()
    val groqApiKey = settingsViewModel.groqApiKey
    val groqModel = SettingsViewModel.GROQ_MODEL

    var activeTab by remember { mutableStateOf(ExportTab.FORMAT_EXPORT) }
    var isExporting by remember { mutableStateOf(false) }
    var isPolishing by remember { mutableStateOf(false) }
    var savedFile by remember { mutableStateOf<File?>(null) }
    var savedMimeType by remember { mutableStateOf("application/pdf") }

    val formatting = session.formatting

    fun openExportedFile(file: File, mimeType: String) {
        try {
            val uri = FileUtil.getShareableUri(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
        } catch (e: Exception) {
            Toast.makeText(context, "No viewer app found for ${file.extension}", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareExportedFile(file: File, mimeType: String) {
        try {
            val uri = FileUtil.getShareableUri(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share file: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Export Studio",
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
                                    onClick = { openExportedFile(currentSaved, savedMimeType) },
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
                                    onClick = { shareExportedFile(currentSaved, savedMimeType) },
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
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Tab pill toggle
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            ExportTab.values().forEach { tab ->
                                val selected = activeTab == tab
                                Surface(
                                    onClick = { activeTab = tab },
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (tab == ExportTab.EDIT_TEXT) Icons.Default.Edit else Icons.Default.Description,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeTab == ExportTab.EDIT_TEXT) {
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = formatting.title,
                                    onValueChange = {
                                        exportViewModel.updateFormatting(formatting.copy(title = it))
                                    },
                                    label = { Text("Document Title (Optional)") },
                                    placeholder = { Text("e.g., Weekly Market Report") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val words = remember(session.text) {
                                        session.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                                    }
                                    Text(
                                        text = "Body Content ($words words)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            if (isPolishing || session.text.isBlank()) return@FilledTonalButton
                                            isPolishing = true
                                            scope.launch {
                                                val res = GroqSummaryService.polishTextForDocument(
                                                    rawText = session.text,
                                                    apiKey = groqApiKey,
                                                    model = groqModel
                                                )
                                                isPolishing = false
                                                res.fold(
                                                    onSuccess = { polished ->
                                                        exportViewModel.updateText(polished)
                                                        Toast.makeText(context, "Text polished for export", Toast.LENGTH_SHORT).show()
                                                    },
                                                    onFailure = { err ->
                                                        Toast.makeText(context, err.message ?: "Polish failed", Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                            }
                                        },
                                        enabled = !isPolishing && session.text.isNotBlank(),
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        if (isPolishing) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Polishing...")
                                        } else {
                                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("AI Polish")
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = session.text,
                                    onValueChange = { exportViewModel.updateText(it) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 280.dp, max = 460.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    textStyle = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    } else {
                        // File Name + Optional Title
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = session.fileName,
                                    onValueChange = { exportViewModel.updateFileName(it) },
                                    label = { Text("File Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                OutlinedTextField(
                                    value = formatting.title,
                                    onValueChange = {
                                        exportViewModel.updateFormatting(formatting.copy(title = it))
                                    },
                                    label = { Text("Document Header Title (Optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                        }

                        // Rich Formatting Controls
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "Document Formatting",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                ChipOptionRow(
                                    label = "Page Size",
                                    options = ExportPageSize.values().toList(),
                                    selected = formatting.pageSize,
                                    titleOf = { it.label },
                                    onSelected = { exportViewModel.updateFormatting(formatting.copy(pageSize = it)) }
                                )

                                ChipOptionRow(
                                    label = "Font Style",
                                    options = ExportFontFamily.values().toList(),
                                    selected = formatting.fontFamily,
                                    titleOf = { it.label },
                                    onSelected = { exportViewModel.updateFormatting(formatting.copy(fontFamily = it)) }
                                )

                                ChipOptionRow(
                                    label = "Font Size",
                                    options = listOf(10f, 12f, 14f, 16f),
                                    selected = formatting.fontSizePt,
                                    titleOf = { "${it.toInt()} pt" },
                                    onSelected = { exportViewModel.updateFormatting(formatting.copy(fontSizePt = it)) }
                                )

                                ChipOptionRow(
                                    label = "Line Spacing",
                                    options = listOf(1.15f, 1.4f, 1.75f),
                                    selected = formatting.lineSpacing,
                                    titleOf = { "${it}x" },
                                    onSelected = { exportViewModel.updateFormatting(formatting.copy(lineSpacing = it)) }
                                )

                                ChipOptionRow(
                                    label = "Alignment",
                                    options = ExportTextAlignment.values().toList(),
                                    selected = formatting.alignment,
                                    titleOf = { it.label },
                                    onSelected = { exportViewModel.updateFormatting(formatting.copy(alignment = it)) }
                                )

                                ChipOptionRow(
                                    label = "Margins",
                                    options = listOf(
                                        ExportMarginPreset.NARROW,
                                        ExportMarginPreset.NORMAL,
                                        ExportMarginPreset.WIDE
                                    ),
                                    selected = formatting.margins,
                                    titleOf = { it.label },
                                    onSelected = { exportViewModel.updateFormatting(formatting.copy(margins = it)) }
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
                                        checked = formatting.includePageNumbers,
                                        onCheckedChange = {
                                            exportViewModel.updateFormatting(formatting.copy(includePageNumbers = it))
                                        }
                                    )
                                }
                            }
                        }

                        // Live Styled Preview
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Layout Preview",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val previewFamily = when (formatting.fontFamily) {
                                    ExportFontFamily.SANS -> FontFamily.SansSerif
                                    ExportFontFamily.SERIF -> FontFamily.Serif
                                    ExportFontFamily.MONO -> FontFamily.Monospace
                                }
                                val previewAlign = when (formatting.alignment) {
                                    ExportTextAlignment.LEFT -> TextAlign.Start
                                    ExportTextAlignment.JUSTIFIED -> TextAlign.Justify
                                    ExportTextAlignment.CENTER -> TextAlign.Center
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding((formatting.margins.marginPt * 0.28f).dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (formatting.title.isNotBlank()) {
                                            Text(
                                                text = formatting.title,
                                                fontFamily = previewFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = (formatting.fontSizePt + 3f).sp,
                                                textAlign = previewAlign,
                                                color = Color(0xFF102028),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Text(
                                            text = session.text.ifBlank { "Your formatted document preview appears here..." }.take(280),
                                            fontFamily = previewFamily,
                                            fontSize = formatting.fontSizePt.sp,
                                            lineHeight = (formatting.fontSizePt * formatting.lineSpacing).sp,
                                            textAlign = previewAlign,
                                            color = Color(0xFF1E293B),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        // Export Buttons
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            LiquidGlassPillButton(
                                text = if (isExporting) "Generating File..." else "Save as PDF (${formatting.pageSize.label})",
                                icon = Icons.Default.PictureAsPdf,
                                enabled = !isExporting && session.text.isNotBlank(),
                                onClick = {
                                    isExporting = true
                                    scope.launch {
                                        try {
                                            val file = saveFormattedTextAsPdf(
                                                context = context,
                                                text = session.text,
                                                fileName = session.fileName,
                                                formatting = formatting
                                            )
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
                                enabled = !isExporting && session.text.isNotBlank(),
                                accentTint = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    isExporting = true
                                    scope.launch {
                                        try {
                                            val file = saveFormattedTextAsWord(
                                                context = context,
                                                text = session.text,
                                                fileName = session.fileName,
                                                formatting = formatting
                                            )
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        isExporting = true
                                        scope.launch {
                                            try {
                                                val file = saveFormattedTextAsTxt(
                                                    context = context,
                                                    text = session.text,
                                                    fileName = session.fileName,
                                                    title = formatting.title
                                                )
                                                savedMimeType = "text/plain"
                                                savedFile = file
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "TXT error: ${e.message}", Toast.LENGTH_SHORT).show()
                                            } finally {
                                                isExporting = false
                                            }
                                        }
                                    },
                                    enabled = !isExporting && session.text.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.TextSnippet, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save .txt")
                                }

                                OutlinedButton(
                                    onClick = {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_TEXT, session.text)
                                            type = "text/plain"
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share text"))
                                    },
                                    enabled = session.text.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Text")
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChipOptionRow(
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
