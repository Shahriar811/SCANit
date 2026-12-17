package com.example.scanit.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.rememberAsyncImagePainter
import com.example.scanit.ui.common.IosBackButton
import com.example.scanit.ui.common.LiquidGlassCard
import com.example.scanit.ui.common.LiquidGlassIconButton
import com.example.scanit.ui.common.LiquidGlassPillButton
import com.example.scanit.ui.common.LiquidGlassTileButton
import com.example.scanit.ui.common.PageEditorCard
import com.example.scanit.ui.viewmodel.AiSummaryUiState
import com.example.scanit.ui.viewmodel.AiSummaryViewModel
import com.example.scanit.ui.viewmodel.SettingsViewModel
import com.example.scanit.util.FileUtil
import com.example.scanit.util.SummaryStyle
import com.example.scanit.util.SummaryTextFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSummaryScreen(
    viewModel: AiSummaryViewModel,
    settingsViewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onExportSummary: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboardManager = LocalClipboardManager.current

    val uiState by viewModel.uiState.collectAsState()
    val groqApiKey = settingsViewModel.groqApiKey
    val groqModel = SettingsViewModel.GROQ_MODEL
    val ocrIgnoreNumbers by settingsViewModel.ocrIgnoreNumbers.collectAsState(initial = false)

    var showCameraScanner by remember { mutableStateOf(false) }
    var cropTargetIndex by remember { mutableStateOf<Int?>(null) }
    var showRecentPicker by remember { mutableStateOf(false) }
    var isArticleTextExpanded by remember { mutableStateOf(false) }

    val recentImageFiles = remember(uiState.stagedImages, uiState.hasProcessedInput) {
        FileUtil.getScannedFiles(context)
            .filter { it.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp") }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                scope.launch {
                    val savedUris = withContext(Dispatchers.IO) {
                        uris.map { uri ->
                            Uri.fromFile(FileUtil.saveImageFromUri(context, uri))
                        }
                    }
                    viewModel.addImages(savedUris)
                }
            }
        }
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (isGranted) {
                showCameraScanner = true
            } else {
                Toast.makeText(context, "Camera permission is required", Toast.LENGTH_SHORT).show()
            }
        }
    )

    fun launchCamera() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            showCameraScanner = true
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "AI Summary",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IosBackButton(onClick = onNavigateBack)
                    },
                    actions = {
                        if (uiState.hasProcessedInput || uiState.stagedImages.isNotEmpty()) {
                            LiquidGlassIconButton(
                                icon = Icons.Default.RestartAlt,
                                contentDescription = "New Summary",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    viewModel.resetSession()
                                    isArticleTextExpanded = false
                                },
                                modifier = Modifier.padding(end = 10.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when {
                    uiState.isExtractingText || uiState.isSummarizing -> {
                        SummaryLoadingView(
                            isExtractingText = uiState.isExtractingText,
                            pageCount = uiState.stagedImages.size,
                            style = uiState.selectedStyle
                        )
                    }

                    uiState.hasProcessedInput -> {
                        SummaryResultView(
                            uiState = uiState,
                            isArticleTextExpanded = isArticleTextExpanded,
                            onToggleArticleExpanded = { isArticleTextExpanded = !isArticleTextExpanded },
                            onStyleSelected = { style ->
                                viewModel.setStyle(style)
                                if (uiState.extractedText.isNotBlank()) {
                                    viewModel.regenerateSummary(
                                        apiKey = groqApiKey,
                                        model = groqModel,
                                        style = style
                                    )
                                }
                            },
                            onExtractedTextChanged = { viewModel.updateExtractedText(it) },
                            onRegenerate = {
                                viewModel.regenerateSummary(
                                    apiKey = groqApiKey,
                                    model = groqModel,
                                    style = uiState.selectedStyle
                                )
                            },
                            onCopySummary = {
                                val plainSummary = SummaryTextFormatter.toPlainText(uiState.summaryText)
                                clipboardManager.setText(AnnotatedString(plainSummary))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            onShareSummary = {
                                val plainSummary = SummaryTextFormatter.toPlainText(uiState.summaryText)
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, plainSummary)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Summary"))
                            },
                            onExportSummary = {
                                val plainSummary = SummaryTextFormatter.toPlainText(uiState.summaryText)
                                if (plainSummary.isNotBlank()) {
                                    onExportSummary(plainSummary)
                                }
                            }
                        )
                    }

                    else -> {
                        SummaryInputView(
                            uiState = uiState,
                            hasRecentImages = recentImageFiles.isNotEmpty(),
                            onTakePhoto = ::launchCamera,
                            onSelectGallery = { galleryLauncher.launch("image/*") },
                            onOpenRecentPicker = { showRecentPicker = true },
                            onStyleSelected = { viewModel.setStyle(it) },
                            onAdjustmentChanged = { index, adj ->
                                val current = uiState.stagedImages[index]
                                viewModel.updateStagedImage(index, current.copy(adjustment = adj))
                            },
                            onCropImage = { index -> cropTargetIndex = index },
                            onRemoveImage = { index ->
                                val removed = viewModel.removeStagedImage(index)
                                if (removed != null) {
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Page removed",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.insertImage(index, removed)
                                        }
                                    }
                                }
                            },
                            onMoveUp = { index -> viewModel.moveStagedImage(index, index - 1) },
                            onMoveDown = { index -> viewModel.moveStagedImage(index, index + 1) },
                            onExtractAndSummarize = {
                                viewModel.extractAndSummarize(
                                    context = context,
                                    apiKey = groqApiKey,
                                    model = groqModel,
                                    ignoreNumbers = ocrIgnoreNumbers,
                                    style = uiState.selectedStyle
                                )
                            }
                        )
                    }
                }
            }
        }

        if (showCameraScanner) {
            CameraScanScreen(
                title = "Scan Article",
                onCancel = { showCameraScanner = false },
                onPagesCaptured = { uris ->
                    viewModel.addImages(uris)
                    showCameraScanner = false
                }
            )
        }

        cropTargetIndex?.let { index ->
            if (index in uiState.stagedImages.indices) {
                ImageCropScreen(
                    imageUri = uiState.stagedImages[index].uri,
                    onNavigateBack = { cropTargetIndex = null },
                    onCropCompleted = { croppedUri ->
                        val current = uiState.stagedImages[index]
                        viewModel.updateStagedImage(index, current.copy(uri = croppedUri))
                        cropTargetIndex = null
                    }
                )
            } else {
                cropTargetIndex = null
            }
        }
    }

    if (showRecentPicker) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { showRecentPicker = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Recent Scans",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(recentImageFiles, key = { it.absolutePath }) { file ->
                        RecentScanPickRow(
                            file = file,
                            onClick = {
                                showRecentPicker = false
                                val uri = Uri.fromFile(file)
                                if (uiState.stagedImages.isEmpty()) {
                                    viewModel.startWithImageUri(
                                        context = context,
                                        uri = uri,
                                        sourceLabel = file.name,
                                        apiKey = groqApiKey,
                                        model = groqModel,
                                        ignoreNumbers = ocrIgnoreNumbers,
                                        style = uiState.selectedStyle
                                    )
                                } else {
                                    viewModel.addImages(listOf(uri))
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryInputView(
    uiState: AiSummaryUiState,
    hasRecentImages: Boolean,
    onTakePhoto: () -> Unit,
    onSelectGallery: () -> Unit,
    onOpenRecentPicker: () -> Unit,
    onStyleSelected: (SummaryStyle) -> Unit,
    onAdjustmentChanged: (Int, com.example.scanit.util.ImageAdjustment) -> Unit,
    onCropImage: (Int) -> Unit,
    onRemoveImage: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onExtractAndSummarize: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (uiState.errorMessage != null) {
            item {
                ErrorBannerCard(
                    message = uiState.errorMessage,
                    onRetry = null
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassTileButton(
                    label = "Camera",
                    icon = Icons.Default.PhotoCamera,
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f),
                    accentTint = MaterialTheme.colorScheme.primary
                )
                LiquidGlassTileButton(
                    label = "Gallery",
                    icon = Icons.Default.Image,
                    onClick = onSelectGallery,
                    modifier = Modifier.weight(1f),
                    accentTint = MaterialTheme.colorScheme.secondary
                )
                if (hasRecentImages) {
                    LiquidGlassTileButton(
                        label = "Recent",
                        icon = Icons.Default.History,
                        onClick = onOpenRecentPicker,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            SummaryStyleRow(
                selectedStyle = uiState.selectedStyle,
                onStyleSelected = onStyleSelected
            )
        }

        if (uiState.stagedImages.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Selected Pages",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${uiState.stagedImages.size} page${if (uiState.stagedImages.size > 1) "s" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            itemsIndexed(
                items = uiState.stagedImages,
                key = { _, item -> item.id }
            ) { index, scannedImage ->
                PageEditorCard(
                    scannedImage = scannedImage,
                    pageIndex = index,
                    totalCount = uiState.stagedImages.size,
                    onAdjustmentChanged = { adj -> onAdjustmentChanged(index, adj) },
                    onCrop = { onCropImage(index) },
                    onDelete = { onRemoveImage(index) },
                    onMoveUp = { onMoveUp(index) },
                    onMoveDown = { onMoveDown(index) }
                )
            }

            item {
                LiquidGlassPillButton(
                    text = "Summarize (${uiState.stagedImages.size} Page${if (uiState.stagedImages.size > 1) "s" else ""})",
                    icon = Icons.Default.AutoAwesome,
                    onClick = onExtractAndSummarize,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            item {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(26.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Scan an article to summarize",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Take a photo, select from gallery, or pick a recent scan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryLoadingView(
    isExtractingText: Boolean,
    pageCount: Int,
    style: SummaryStyle
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            shape = RoundedCornerShape(26.dp),
            contentPadding = PaddingValues(horizontal = 30.dp, vertical = 32.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(44.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 4.dp
                )
                Text(
                    text = if (isExtractingText) "Extracting text..." else "Summarizing...",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isExtractingText) {
                        val count = pageCount.coerceAtLeast(1)
                        "$count page${if (count > 1) "s" else ""}"
                    } else {
                        style.label
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SummaryResultView(
    uiState: AiSummaryUiState,
    isArticleTextExpanded: Boolean,
    onToggleArticleExpanded: () -> Unit,
    onStyleSelected: (SummaryStyle) -> Unit,
    onExtractedTextChanged: (String) -> Unit,
    onRegenerate: () -> Unit,
    onCopySummary: () -> Unit,
    onShareSummary: () -> Unit,
    onExportSummary: () -> Unit
) {
    val wordCount = remember(uiState.extractedText) {
        uiState.extractedText.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
    }
    val formattedSummary = remember(uiState.summaryText) {
        SummaryTextFormatter.toAnnotatedString(uiState.summaryText)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SummaryStyleRow(
            selectedStyle = uiState.selectedStyle,
            onStyleSelected = onStyleSelected
        )

        if (uiState.errorMessage != null) {
            ErrorBannerCard(
                message = uiState.errorMessage,
                onRetry = onRegenerate
            )
        }

        if (uiState.summaryText.isNotBlank()) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Summary (${uiState.selectedStyle.label})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row {
                            IconButton(onClick = onCopySummary) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = onRegenerate) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Regenerate",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    SelectionContainer {
                        Text(
                            text = formattedSummary,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onCopySummary,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy", maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onShareSummary,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", maxLines = 1)
                }

                Button(
                    onClick = onExportSummary,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export", maxLines = 1)
                }
            }
        }

        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            onClick = onToggleArticleExpanded,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Scanned Text",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val sourceInfo = listOfNotNull(
                            uiState.sourceLabel,
                            "$wordCount words"
                        ).joinToString(" • ")
                        Text(
                            text = sourceInfo,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = if (isArticleTextExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isArticleTextExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = isArticleTextExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = uiState.extractedText,
                            onValueChange = onExtractedTextChanged,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 280.dp),
                            shape = RoundedCornerShape(14.dp),
                            textStyle = MaterialTheme.typography.bodyMedium
                        )
                        FilledTonalButton(
                            onClick = onRegenerate,
                            enabled = uiState.extractedText.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Re-summarize")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SummaryStyleRow(
    selectedStyle: SummaryStyle,
    onStyleSelected: (SummaryStyle) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Style:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp)
        )
        SummaryStyle.values().forEach { style ->
            val selected = selectedStyle == style
            FilterChip(
                selected = selected,
                onClick = { onStyleSelected(style) },
                label = { Text(style.label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
}

@Composable
private fun ErrorBannerCard(
    message: String,
    onRetry: (() -> Unit)?
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tintColor = MaterialTheme.colorScheme.error,
        tintStrength = 0.35f,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun RecentScanPickRow(
    file: File,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        onClick = onClick,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = rememberAsyncImagePainter(file),
                contentDescription = file.name,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${(file.length() / 1024).coerceAtLeast(1)} KB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "Summarize",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
