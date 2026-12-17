package com.example.scanit.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.scanit.ui.common.IosBackButton
import com.example.scanit.ui.common.LiquidGlassCard
import com.example.scanit.ui.common.LiquidGlassPillButton
import com.example.scanit.ui.common.LiquidGlassTileButton
import com.example.scanit.ui.common.PageEditorCard
import com.example.scanit.ui.common.ScannedImage
import com.example.scanit.util.FileUtil
import com.example.scanit.util.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContinuousScanScreen(
    onNavigateBack: () -> Unit,
    onNavigateToExport: (List<Uri>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val capturedImages = remember { mutableStateListOf<ScannedImage>() }
    var showCameraScanner by remember { mutableStateOf(false) }
    var cropTargetIndex by remember { mutableStateOf<Int?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        uris.map { uri ->
                            val file = FileUtil.saveImageFromUri(context, uri)
                            ScannedImage(Uri.fromFile(file))
                        }
                    }
                    capturedImages.addAll(saved)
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
                Toast.makeText(context, "Camera permission is required to scan pages.", Toast.LENGTH_SHORT).show()
            }
        }
    )

    fun openCamera() {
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
                            "Text Scanner",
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
            },
            bottomBar = {
                if (capturedImages.isNotEmpty() && !showCameraScanner && cropTargetIndex == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        LiquidGlassPillButton(
                            text = if (isProcessing) "Preparing OCR..." else "Extract Text (${capturedImages.size} Page${if (capturedImages.size > 1) "s" else ""})",
                            icon = Icons.Default.ArrowForward,
                            enabled = !isProcessing,
                            onClick = {
                                isProcessing = true
                                scope.launch {
                                    val preparedUris = withContext(Dispatchers.IO) {
                                        capturedImages.map { scannedImage ->
                                            if (scannedImage.adjustment.hasChanges()) {
                                                val adjusted = ImageProcessor.getAdjustedBitmap(
                                                    context,
                                                    scannedImage.uri,
                                                    scannedImage.adjustment
                                                )
                                                if (adjusted != null) {
                                                    val uri = ImageProcessor.saveAdjustedBitmap(context, adjusted, "ocr_ready")
                                                    adjusted.recycle()
                                                    uri
                                                } else {
                                                    scannedImage.uri
                                                }
                                            } else {
                                                scannedImage.uri
                                            }
                                        }
                                    }
                                    isProcessing = false
                                    onNavigateToExport(preparedUris)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LiquidGlassTileButton(
                            label = "Live Camera",
                            icon = Icons.Default.PhotoCamera,
                            onClick = ::openCamera,
                            modifier = Modifier.weight(1f),
                            accentTint = MaterialTheme.colorScheme.primary
                        )
                        LiquidGlassTileButton(
                            label = "From Gallery",
                            icon = Icons.Default.Image,
                            onClick = { galleryLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            accentTint = MaterialTheme.colorScheme.secondary
                        )
                    }

                    if (capturedImages.isNotEmpty()) {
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
                                text = "${capturedImages.size} page${if (capturedImages.size > 1) "s" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            itemsIndexed(
                                items = capturedImages,
                                key = { _, item -> item.id }
                            ) { index, scannedImage ->
                                PageEditorCard(
                                    scannedImage = scannedImage,
                                    pageIndex = index,
                                    totalCount = capturedImages.size,
                                    onAdjustmentChanged = { adj ->
                                        capturedImages[index] = scannedImage.copy(adjustment = adj)
                                    },
                                    onCrop = { cropTargetIndex = index },
                                    onDelete = {
                                        val removed = capturedImages.removeAt(index)
                                        scope.launch {
                                            val result = snackbarHostState.showSnackbar(
                                                message = "Page removed",
                                                actionLabel = "Undo",
                                                duration = SnackbarDuration.Short
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                capturedImages.add(index.coerceIn(0, capturedImages.size), removed)
                                            }
                                        }
                                    },
                                    onMoveUp = {
                                        if (index > 0) {
                                            val item = capturedImages.removeAt(index)
                                            capturedImages.add(index - 1, item)
                                        }
                                    },
                                    onMoveDown = {
                                        if (index < capturedImages.lastIndex) {
                                            val item = capturedImages.removeAt(index)
                                            capturedImages.add(index + 1, item)
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(0.5f))
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            contentPadding = PaddingValues(28.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Default.PhotoCamera,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Capture or Import Pages",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Capture or choose pages to extract text",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (showCameraScanner) {
            CameraScanScreen(
                title = "Text Scanner",
                onCancel = { showCameraScanner = false },
                onPagesCaptured = { uris ->
                    capturedImages.addAll(uris.map { ScannedImage(it) })
                    showCameraScanner = false
                }
            )
        }

        cropTargetIndex?.let { index ->
            if (index in capturedImages.indices) {
                ImageCropScreen(
                    imageUri = capturedImages[index].uri,
                    onNavigateBack = { cropTargetIndex = null },
                    onCropCompleted = { croppedUri ->
                        capturedImages[index] = capturedImages[index].copy(uri = croppedUri)
                        cropTargetIndex = null
                    }
                )
            } else {
                cropTargetIndex = null
            }
        }
    }
}
