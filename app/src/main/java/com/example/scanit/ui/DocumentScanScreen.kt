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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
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
fun DocumentScanScreen(
    onNavigateBack: () -> Unit,
    onNavigateToExport: (List<Uri>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val scannedImages = remember { mutableStateListOf<ScannedImage>() }
    var showCameraScanner by remember { mutableStateOf(false) }
    var cropTargetIndex by remember { mutableStateOf<Int?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    val multipleGalleryLauncher = rememberLauncherForActivityResult(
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
                    scannedImages.addAll(saved)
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
                Toast.makeText(context, "Camera permission is required to scan documents.", Toast.LENGTH_SHORT).show()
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
                            "Document Scanner",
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
                if (scannedImages.isNotEmpty() && !showCameraScanner && cropTargetIndex == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        LiquidGlassPillButton(
                            text = if (isProcessing) "Preparing Document..." else "Export ${scannedImages.size} Page${if (scannedImages.size > 1) "s" else ""}",
                            icon = Icons.Default.Save,
                            enabled = !isProcessing,
                            onClick = {
                                isProcessing = true
                                scope.launch {
                                    val preparedUris = withContext(Dispatchers.IO) {
                                        scannedImages.map { scannedImage ->
                                            if (scannedImage.adjustment.hasChanges()) {
                                                val adjusted = ImageProcessor.getAdjustedBitmap(
                                                    context,
                                                    scannedImage.uri,
                                                    scannedImage.adjustment
                                                )
                                                if (adjusted != null) {
                                                    val uri = ImageProcessor.saveAdjustedBitmap(context, adjusted, "doc_ready")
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
                if (scannedImages.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            contentPadding = PaddingValues(28.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Icon(
                                    Icons.Default.PhotoCamera,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Scan Documents",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Scan pages to create a PDF or Word document",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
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
                                        label = "Gallery",
                                        icon = Icons.Default.Image,
                                        onClick = { multipleGalleryLauncher.launch("image/*") },
                                        modifier = Modifier.weight(1f),
                                        accentTint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(
                            items = scannedImages,
                            key = { _, item -> item.id }
                        ) { index, scannedImage ->
                            PageEditorCard(
                                scannedImage = scannedImage,
                                pageIndex = index,
                                totalCount = scannedImages.size,
                                onAdjustmentChanged = { adj ->
                                    scannedImages[index] = scannedImage.copy(adjustment = adj)
                                },
                                onCrop = { cropTargetIndex = index },
                                onDelete = {
                                    val removed = scannedImages.removeAt(index)
                                    scope.launch {
                                        val result = snackbarHostState.showSnackbar(
                                            message = "Page removed",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            scannedImages.add(index.coerceIn(0, scannedImages.size), removed)
                                        }
                                    }
                                },
                                onMoveUp = {
                                    if (index > 0) {
                                        val item = scannedImages.removeAt(index)
                                        scannedImages.add(index - 1, item)
                                    }
                                },
                                onMoveDown = {
                                    if (index < scannedImages.lastIndex) {
                                        val item = scannedImages.removeAt(index)
                                        scannedImages.add(index + 1, item)
                                    }
                                }
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LiquidGlassCard(
                                    onClick = ::openCamera,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(84.dp),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Add Camera", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                LiquidGlassCard(
                                    onClick = { multipleGalleryLauncher.launch("image/*") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(84.dp),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Add Gallery", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCameraScanner) {
            CameraScanScreen(
                title = "Document Scanner",
                onCancel = { showCameraScanner = false },
                onPagesCaptured = { uris ->
                    scannedImages.addAll(uris.map { ScannedImage(it) })
                    showCameraScanner = false
                }
            )
        }

        cropTargetIndex?.let { index ->
            if (index in scannedImages.indices) {
                ImageCropScreen(
                    imageUri = scannedImages[index].uri,
                    onNavigateBack = { cropTargetIndex = null },
                    onCropCompleted = { croppedUri ->
                        scannedImages[index] = scannedImages[index].copy(uri = croppedUri)
                        cropTargetIndex = null
                    }
                )
            } else {
                cropTargetIndex = null
            }
        }
    }
}
