package com.example.scanit.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.scanit.ui.common.IosBackButton
import com.example.scanit.ui.common.LiquidGlassCard
import com.example.scanit.ui.common.LiquidGlassPillButton
import com.example.scanit.ui.viewmodel.SettingsViewModel
import com.example.scanit.util.GroqSummaryService
import com.example.scanit.util.OcrHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiImageTextPreviewScreen(
    imageUris: List<Uri>,
    settingsViewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToNext: (String) -> Unit,
    onSummarizeText: (String) -> Unit = {}
) {
    var extractedText by remember { mutableStateOf("") }
    var rawBackupText by remember { mutableStateOf<String?>(null) }
    var isRecognizing by remember { mutableStateOf(true) }
    var isCleaningWithAi by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ocrIgnoreNumbers by settingsViewModel.ocrIgnoreNumbers.collectAsState(initial = false)
    val groqApiKey = settingsViewModel.groqApiKey
    val groqModel = SettingsViewModel.GROQ_MODEL

    LaunchedEffect(imageUris, ocrIgnoreNumbers) {
        isRecognizing = true
        extractedText = try {
            OcrHelper.extractTextFromImages(
                context = context,
                uris = imageUris,
                ignoreNumbers = ocrIgnoreNumbers
            )
        } catch (e: Exception) {
            Toast.makeText(context, "OCR error: ${e.message}", Toast.LENGTH_SHORT).show()
            ""
        }
        rawBackupText = null
        isRecognizing = false
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Extracted Text",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IosBackButton(onClick = onNavigateBack)
                    },
                    actions = {
                        if (!isRecognizing && extractedText.isNotBlank()) {
                            TextButton(
                                onClick = { onSummarizeText(extractedText) },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "AI Summary",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AI Summary")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            bottomBar = {
                if (!isRecognizing) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        LiquidGlassPillButton(
                            text = "Format & Export",
                            icon = Icons.Default.ArrowForward,
                            enabled = extractedText.isNotBlank() && !isCleaningWithAi,
                            onClick = { onNavigateToNext(extractedText) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        ) { paddingValues ->
            if (isRecognizing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    LiquidGlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(28.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(44.dp))
                            Text(
                                text = "Extracting text from ${imageUris.size} page${if (imageUris.size > 1) "s" else ""}...",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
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
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (imageUris.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(imageUris) { idx, uri ->
                                LiquidGlassCard(
                                    modifier = Modifier
                                        .width(156.dp)
                                        .height(176.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(8.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        Image(
                                            painter = rememberAsyncImagePainter(uri),
                                            contentDescription = "Scanned Page ${idx + 1}",
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (isCleaningWithAi || extractedText.isBlank()) return@FilledTonalButton
                                isCleaningWithAi = true
                                val previous = extractedText
                                scope.launch {
                                    val result = GroqSummaryService.cleanAndFormatOcrText(
                                        rawOcrText = previous,
                                        apiKey = groqApiKey,
                                        model = groqModel
                                    )
                                    isCleaningWithAi = false
                                    result.fold(
                                        onSuccess = { cleaned ->
                                            rawBackupText = previous
                                            extractedText = cleaned
                                            Toast.makeText(context, "OCR text refined with AI", Toast.LENGTH_SHORT).show()
                                        },
                                        onFailure = { err ->
                                            Toast.makeText(context, err.message ?: "AI cleanup failed", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            },
                            enabled = !isCleaningWithAi && extractedText.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isCleaningWithAi) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Refining...")
                            } else {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AI Clean OCR")
                            }
                        }

                        if (rawBackupText != null) {
                            OutlinedButton(
                                onClick = {
                                    extractedText = rawBackupText!!
                                    rawBackupText = null
                                },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Undo, contentDescription = "Revert", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Revert")
                            }
                        }
                    }

                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val wordCount = remember(extractedText) {
                                extractedText.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Edit Scanned Text",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$wordCount words",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedTextField(
                                value = extractedText,
                                onValueChange = { extractedText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 260.dp),
                                shape = RoundedCornerShape(16.dp),
                                textStyle = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }
        }
    }
