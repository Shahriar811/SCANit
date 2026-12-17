package com.example.scanit.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.scanit.ui.common.IosBackButton
import com.example.scanit.ui.common.LiquidGlassBackdrop
import com.example.scanit.ui.common.LiquidGlassCard
import com.example.scanit.util.DetectedTextRegion
import com.example.scanit.util.ImageProcessor
import com.example.scanit.util.NormalizedRect
import com.example.scanit.util.PageRegionDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

enum class DragTarget {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    TOP_EDGE,
    BOTTOM_EDGE,
    LEFT_EDGE,
    RIGHT_EDGE,
    BODY
}

enum class SelectionMode(val label: String) {
    AUTO_PAGE("Auto Area"),
    MANUAL_CROP("Manual Crop"),
    TEXT_BLOCKS("Text Blocks")
}

enum class AspectPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    A4("A4", 210f / 297f),
    LETTER("Letter", 8.5f / 11f),
    SQUARE("1:1", 1f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageCropScreen(
    imageUri: Uri,
    onNavigateBack: () -> Unit,
    onCropCompleted: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var displayBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotationDegrees by remember { mutableStateOf(0) }
    var selectionMode by remember { mutableStateOf(SelectionMode.AUTO_PAGE) }
    var aspectPreset by remember { mutableStateOf(AspectPreset.FREE) }

    var cropRect by remember { mutableStateOf<CropRect?>(null) }
    var autoPageBounds by remember { mutableStateOf<NormalizedRect?>(null) }
    var detectedRegions by remember { mutableStateOf<List<DetectedTextRegion>>(emptyList()) }
    var isDetecting by remember { mutableStateOf(false) }
    var isApplying by remember { mutableStateOf(false) }

    var isDragging by remember { mutableStateOf(false) }
    var activeDragTarget by remember { mutableStateOf(DragTarget.NONE) }
    var dragStartOffset by remember { mutableStateOf(Offset.Zero) }
    var dragStartCropRect by remember { mutableStateOf<CropRect?>(null) }
    var magnifierBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var imageOffset by remember { mutableStateOf(Offset.Zero) }
    var imageDisplaySize by remember { mutableStateOf(Size.Zero) }

    // Load scaled display bitmap and run Auto Page & Text Block detection off the UI thread.
    LaunchedEffect(imageUri, rotationDegrees) {
        isDetecting = true
        cropRect = null
        val loaded = withContext(Dispatchers.IO) {
            val base = ImageProcessor.loadBitmap(context, imageUri, maxDimension = 1600)
            if (base != null && rotationDegrees != 0) {
                ImageProcessor.rotateBitmap(base, rotationDegrees)
            } else {
                base
            }
        }
        displayBitmap = loaded
        if (loaded != null) {
            val detection = PageRegionDetector.detectPageAndTextRegions(loaded)
            autoPageBounds = detection.pageBounds
            detectedRegions = detection.textRegions
        }
        isDetecting = false
    }

    // Sync CropRect whenever image display dimensions or Auto Area bounds update.
    LaunchedEffect(imageDisplaySize, autoPageBounds, selectionMode) {
        if (imageDisplaySize.width <= 0f || imageDisplaySize.height <= 0f) return@LaunchedEffect
        val w = imageDisplaySize.width
        val h = imageDisplaySize.height

        if (selectionMode == SelectionMode.AUTO_PAGE && autoPageBounds != null) {
            val b = autoPageBounds!!
            cropRect = CropRect(
                left = (b.left * w).coerceIn(0f, w - 40f),
                top = (b.top * h).coerceIn(0f, h - 40f),
                right = (b.right * w).coerceIn(40f, w),
                bottom = (b.bottom * h).coerceIn(40f, h)
            )
        } else if (cropRect == null) {
            val marginX = w * 0.08f
            val marginY = h * 0.08f
            cropRect = CropRect(marginX, marginY, w - marginX, h - marginY)
        }
    }

    // Update magnifier zoom preview while dragging a crop handle.
    LaunchedEffect(isDragging, cropRect, activeDragTarget, displayBitmap, imageDisplaySize) {
        val bitmap = displayBitmap
        val rect = cropRect
        if (isDragging && bitmap != null && rect != null &&
            imageDisplaySize.width > 0f &&
            activeDragTarget != DragTarget.NONE && activeDragTarget != DragTarget.BODY
        ) {
            val handlePoint = when (activeDragTarget) {
                DragTarget.TOP_LEFT -> Offset(rect.left, rect.top)
                DragTarget.TOP_RIGHT -> Offset(rect.right, rect.top)
                DragTarget.BOTTOM_LEFT -> Offset(rect.left, rect.bottom)
                DragTarget.BOTTOM_RIGHT -> Offset(rect.right, rect.bottom)
                DragTarget.TOP_EDGE -> Offset((rect.left + rect.right) / 2f, rect.top)
                DragTarget.BOTTOM_EDGE -> Offset((rect.left + rect.right) / 2f, rect.bottom)
                DragTarget.LEFT_EDGE -> Offset(rect.left, (rect.top + rect.bottom) / 2f)
                DragTarget.RIGHT_EDGE -> Offset(rect.right, (rect.top + rect.bottom) / 2f)
                else -> null
            }
            if (handlePoint != null) {
                val scale = bitmap.width.toFloat() / imageDisplaySize.width
                val px = (handlePoint.x * scale).toInt()
                val py = (handlePoint.y * scale).toInt()
                val size = 180.coerceAtMost(minOf(bitmap.width, bitmap.height))
                if (size > 0) {
                    val left = (px - size / 2).coerceIn(0, (bitmap.width - size).coerceAtLeast(0))
                    val top = (py - size / 2).coerceIn(0, (bitmap.height - size).coerceAtLeast(0))
                    magnifierBitmap = Bitmap.createBitmap(bitmap, left, top, size, size)
                }
            }
        } else {
            magnifierBitmap = null
        }
    }

    LiquidGlassBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Crop & Area",
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IosBackButton(onClick = onNavigateBack)
                    },
                    actions = {
                        val canApply = !isApplying && displayBitmap != null && when (selectionMode) {
                            SelectionMode.TEXT_BLOCKS -> detectedRegions.any { it.isSelected }
                            else -> cropRect != null && imageDisplaySize.width > 0f
                        }
                        IconButton(
                            onClick = {
                                if (!canApply) return@IconButton
                                isApplying = true
                                scope.launch {
                                    val resultUri = withContext(Dispatchers.IO) {
                                        val fullRaw = ImageProcessor.loadBitmap(context, imageUri, maxDimension = 2600)
                                            ?: return@withContext imageUri
                                        val fullBitmap = if (rotationDegrees != 0) {
                                            ImageProcessor.rotateBitmap(fullRaw, rotationDegrees)
                                        } else {
                                            fullRaw
                                        }

                                        val outBitmap = if (selectionMode == SelectionMode.TEXT_BLOCKS) {
                                            val selected = detectedRegions
                                                .filter { it.isSelected }
                                                .map { it.bounds }
                                            PageRegionDetector.combineSelectedRegionsBitmap(fullBitmap, selected)
                                        } else {
                                            val rect = cropRect!!
                                            val scaleX = fullBitmap.width.toFloat() / imageDisplaySize.width
                                            val scaleY = fullBitmap.height.toFloat() / imageDisplaySize.height
                                            val left = (rect.left * scaleX).toInt()
                                            val top = (rect.top * scaleY).toInt()
                                            val right = (rect.right * scaleX).toInt()
                                            val bottom = (rect.bottom * scaleY).toInt()
                                            ImageProcessor.cropBitmap(fullBitmap, left, top, right, bottom)
                                        }
                                        ImageProcessor.saveAdjustedBitmap(context, outBitmap, "cropped")
                                    }
                                    isApplying = false
                                    onCropCompleted(resultUri)
                                }
                            },
                            enabled = canApply
                        ) {
                            if (isApplying) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Apply",
                                    tint = if (canApply) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Mode switch bar: Auto Area | Manual Crop | Text Blocks
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SelectionMode.values().forEach { mode ->
                        val selected = selectionMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectionMode = mode
                                if (mode == SelectionMode.AUTO_PAGE && autoPageBounds != null && imageDisplaySize.width > 0f) {
                                    val b = autoPageBounds!!
                                    cropRect = CropRect(
                                        b.left * imageDisplaySize.width,
                                        b.top * imageDisplaySize.height,
                                        b.right * imageDisplaySize.width,
                                        b.bottom * imageDisplaySize.height
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (mode) {
                                        SelectionMode.AUTO_PAGE -> Icons.Default.AutoAwesome
                                        SelectionMode.MANUAL_CROP -> Icons.Default.Crop
                                        SelectionMode.TEXT_BLOCKS -> Icons.Default.SelectAll
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                    if (isDetecting) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }

                // Canvas + Image Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    val bitmap = displayBitmap
                    if (bitmap != null) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val maxWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val maxHeight = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            val imageAspectRatio = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
                            val containerAspectRatio = maxWidth / maxHeight

                            val (displayWidth, displayHeight) = if (imageAspectRatio > containerAspectRatio) {
                                Pair(maxWidth, maxWidth / imageAspectRatio)
                            } else {
                                Pair(maxHeight * imageAspectRatio, maxHeight)
                            }

                            imageDisplaySize = Size(displayWidth, displayHeight)
                            imageOffset = Offset(
                                (maxWidth - displayWidth) / 2f,
                                (maxHeight - displayHeight) / 2f
                            )

                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Page to crop",
                                modifier = Modifier
                                    .size(
                                        with(density) { displayWidth.toDp() },
                                        with(density) { displayHeight.toDp() }
                                    )
                                    .offset(
                                        x = with(density) { imageOffset.x.toDp() },
                                        y = with(density) { imageOffset.y.toDp() }
                                    ),
                                contentScale = ContentScale.Fit
                            )

                            val currentCropRect by rememberUpdatedState(cropRect)
                            val currentAspect by rememberUpdatedState(aspectPreset)
                            val currentMode by rememberUpdatedState(selectionMode)
                            val currentRegions by rememberUpdatedState(detectedRegions)

                            val touchThreshold = with(density) { 26.dp.toPx() }
                            val minSize = with(density) { 48.dp.toPx() }
                            val primaryColor = MaterialTheme.colorScheme.primary

                            if (selectionMode == SelectionMode.TEXT_BLOCKS) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(imageDisplaySize, imageOffset) {
                                            detectTapGestures { tapOffset ->
                                                val relX = (tapOffset.x - imageOffset.x) / displayWidth
                                                val relY = (tapOffset.y - imageOffset.y) / displayHeight
                                                val hit = currentRegions.lastOrNull { region ->
                                                    relX in region.bounds.left..region.bounds.right &&
                                                        relY in region.bounds.top..region.bounds.bottom
                                                }
                                                if (hit != null) {
                                                    detectedRegions = currentRegions.map { region ->
                                                        if (region.id == hit.id) {
                                                            region.copy(isSelected = !region.isSelected)
                                                        } else {
                                                            region
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                ) {
                                    // Subtle dim backdrop
                                    drawRect(
                                        color = Color.Black.copy(alpha = 0.25f),
                                        topLeft = imageOffset,
                                        size = Size(displayWidth, displayHeight)
                                    )
                                    detectedRegions.forEach { region ->
                                        val left = imageOffset.x + region.bounds.left * displayWidth
                                        val top = imageOffset.y + region.bounds.top * displayHeight
                                        val w = (region.bounds.right - region.bounds.left) * displayWidth
                                        val h = (region.bounds.bottom - region.bounds.top) * displayHeight
                                        val fill = if (region.isSelected) {
                                            primaryColor.copy(alpha = 0.28f)
                                        } else {
                                            Color.Black.copy(alpha = 0.35f)
                                        }
                                        val stroke = if (region.isSelected) primaryColor else Color.White.copy(alpha = 0.55f)
                                        drawRoundRect(
                                            color = fill,
                                            topLeft = Offset(left, top),
                                            size = Size(w, h),
                                            cornerRadius = CornerRadius(8.dp.toPx())
                                        )
                                        drawRoundRect(
                                            color = stroke,
                                            topLeft = Offset(left, top),
                                            size = Size(w, h),
                                            cornerRadius = CornerRadius(8.dp.toPx()),
                                            style = Stroke(width = if (region.isSelected) 2.5.dp.toPx() else 1.dp.toPx())
                                        )
                                    }
                                }
                            } else {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(imageDisplaySize, imageOffset) {
                                            detectDragGestures(
                                                onDragStart = { offset ->
                                                    val rect = currentCropRect ?: return@detectDragGestures
                                                    val relative = offset - imageOffset
                                                    activeDragTarget = getDragTarget(relative, rect, touchThreshold)
                                                    if (activeDragTarget != DragTarget.NONE) {
                                                        isDragging = true
                                                        dragStartOffset = offset
                                                        dragStartCropRect = rect
                                                    }
                                                },
                                                onDrag = { change, _ ->
                                                    val rect = dragStartCropRect ?: return@detectDragGestures
                                                    val target = activeDragTarget
                                                    if (target == DragTarget.NONE) return@detectDragGestures
                                                    change.consume()

                                                    val totalDelta = change.position - dragStartOffset
                                                    var newLeft = rect.left
                                                    var newRight = rect.right
                                                    var newTop = rect.top
                                                    var newBottom = rect.bottom

                                                    when (target) {
                                                        DragTarget.TOP_LEFT -> {
                                                            newLeft = (rect.left + totalDelta.x).coerceIn(0f, rect.right - minSize)
                                                            newTop = (rect.top + totalDelta.y).coerceIn(0f, rect.bottom - minSize)
                                                        }
                                                        DragTarget.TOP_RIGHT -> {
                                                            newRight = (rect.right + totalDelta.x).coerceIn(rect.left + minSize, displayWidth)
                                                            newTop = (rect.top + totalDelta.y).coerceIn(0f, rect.bottom - minSize)
                                                        }
                                                        DragTarget.BOTTOM_LEFT -> {
                                                            newLeft = (rect.left + totalDelta.x).coerceIn(0f, rect.right - minSize)
                                                            newBottom = (rect.bottom + totalDelta.y).coerceIn(rect.top + minSize, displayHeight)
                                                        }
                                                        DragTarget.BOTTOM_RIGHT -> {
                                                            newRight = (rect.right + totalDelta.x).coerceIn(rect.left + minSize, displayWidth)
                                                            newBottom = (rect.bottom + totalDelta.y).coerceIn(rect.top + minSize, displayHeight)
                                                        }
                                                        DragTarget.TOP_EDGE -> {
                                                            newTop = (rect.top + totalDelta.y).coerceIn(0f, rect.bottom - minSize)
                                                        }
                                                        DragTarget.BOTTOM_EDGE -> {
                                                            newBottom = (rect.bottom + totalDelta.y).coerceIn(rect.top + minSize, displayHeight)
                                                        }
                                                        DragTarget.LEFT_EDGE -> {
                                                            newLeft = (rect.left + totalDelta.x).coerceIn(0f, rect.right - minSize)
                                                        }
                                                        DragTarget.RIGHT_EDGE -> {
                                                            newRight = (rect.right + totalDelta.x).coerceIn(rect.left + minSize, displayWidth)
                                                        }
                                                        DragTarget.BODY -> {
                                                            val w = rect.right - rect.left
                                                            val h = rect.bottom - rect.top
                                                            newLeft = (rect.left + totalDelta.x).coerceIn(0f, displayWidth - w)
                                                            newRight = newLeft + w
                                                            newTop = (rect.top + totalDelta.y).coerceIn(0f, displayHeight - h)
                                                            newBottom = newTop + h
                                                        }
                                                        else -> Unit
                                                    }

                                                    // Enforce optional aspect ratio preset
                                                    val ratio = currentAspect.ratio
                                                    if (ratio != null && target != DragTarget.BODY) {
                                                        val w = (newRight - newLeft).coerceAtLeast(minSize)
                                                        val targetH = (w / ratio).coerceIn(minSize, displayHeight)
                                                        if (target == DragTarget.TOP_LEFT || target == DragTarget.TOP_RIGHT || target == DragTarget.TOP_EDGE) {
                                                            newTop = (newBottom - targetH).coerceAtLeast(0f)
                                                        } else {
                                                            newBottom = (newTop + targetH).coerceAtMost(displayHeight)
                                                        }
                                                    }

                                                    if (currentMode == SelectionMode.AUTO_PAGE) {
                                                        selectionMode = SelectionMode.MANUAL_CROP
                                                    }
                                                    cropRect = CropRect(newLeft, newTop, newRight, newBottom)
                                                },
                                                onDragEnd = {
                                                    isDragging = false
                                                    activeDragTarget = DragTarget.NONE
                                                    dragStartCropRect = null
                                                },
                                                onDragCancel = {
                                                    isDragging = false
                                                    activeDragTarget = DragTarget.NONE
                                                    dragStartCropRect = null
                                                }
                                            )
                                        }
                                ) {
                                    cropRect?.let { rect ->
                                        // EvenOdd fill keeps the inside of the crop window completely clear!
                                        val maskPath = Path().apply {
                                            fillType = PathFillType.EvenOdd
                                            addRect(Rect(imageOffset, Size(displayWidth, displayHeight)))
                                            addRect(
                                                Rect(
                                                    Offset(rect.left + imageOffset.x, rect.top + imageOffset.y),
                                                    Size(rect.right - rect.left, rect.bottom - rect.top)
                                                )
                                            )
                                        }
                                        drawPath(path = maskPath, color = Color.Black.copy(alpha = 0.56f))

                                        // Subtle indicator of detected text blocks inside Auto Area mode
                                        if (selectionMode == SelectionMode.AUTO_PAGE) {
                                            detectedRegions.forEach { region ->
                                                drawRect(
                                                    color = primaryColor.copy(alpha = 0.25f),
                                                    topLeft = Offset(
                                                        imageOffset.x + region.bounds.left * displayWidth,
                                                        imageOffset.y + region.bounds.top * displayHeight
                                                    ),
                                                    size = Size(
                                                        (region.bounds.right - region.bounds.left) * displayWidth,
                                                        (region.bounds.bottom - region.bounds.top) * displayHeight
                                                    ),
                                                    style = Stroke(width = 1.dp.toPx())
                                                )
                                            }
                                        }

                                        drawRect(
                                            color = Color.White,
                                            topLeft = Offset(rect.left + imageOffset.x, rect.top + imageOffset.y),
                                            size = Size(rect.right - rect.left, rect.bottom - rect.top),
                                            style = Stroke(width = 2.dp.toPx())
                                        )

                                        if (isDragging) {
                                            val thirdW = (rect.right - rect.left) / 3f
                                            val thirdH = (rect.bottom - rect.top) / 3f
                                            val gridColor = Color.White.copy(alpha = 0.4f)
                                            drawLine(gridColor, Offset(rect.left + imageOffset.x + thirdW, rect.top + imageOffset.y), Offset(rect.left + imageOffset.x + thirdW, rect.bottom + imageOffset.y), 1.dp.toPx())
                                            drawLine(gridColor, Offset(rect.left + imageOffset.x + thirdW * 2, rect.top + imageOffset.y), Offset(rect.left + imageOffset.x + thirdW * 2, rect.bottom + imageOffset.y), 1.dp.toPx())
                                            drawLine(gridColor, Offset(rect.left + imageOffset.x, rect.top + imageOffset.y + thirdH), Offset(rect.right + imageOffset.x, rect.top + imageOffset.y + thirdH), 1.dp.toPx())
                                            drawLine(gridColor, Offset(rect.left + imageOffset.x, rect.top + imageOffset.y + thirdH * 2), Offset(rect.right + imageOffset.x, rect.top + imageOffset.y + thirdH * 2), 1.dp.toPx())
                                        }

                                        val corners = listOf(
                                            Offset(rect.left + imageOffset.x, rect.top + imageOffset.y),
                                            Offset(rect.right + imageOffset.x, rect.top + imageOffset.y),
                                            Offset(rect.left + imageOffset.x, rect.bottom + imageOffset.y),
                                            Offset(rect.right + imageOffset.x, rect.bottom + imageOffset.y)
                                        )
                                        corners.forEach { corner ->
                                            drawCircle(Color.Black.copy(alpha = 0.35f), 10.dp.toPx(), corner)
                                            drawCircle(Color.White, 8.dp.toPx(), corner)
                                            drawCircle(primaryColor, 3.5.dp.toPx(), corner)
                                        }

                                        val edges = listOf(
                                            Offset((rect.left + rect.right) / 2f + imageOffset.x, rect.top + imageOffset.y) to true,
                                            Offset((rect.left + rect.right) / 2f + imageOffset.x, rect.bottom + imageOffset.y) to true,
                                            Offset(rect.left + imageOffset.x, (rect.top + rect.bottom) / 2f + imageOffset.y) to false,
                                            Offset(rect.right + imageOffset.x, (rect.top + rect.bottom) / 2f + imageOffset.y) to false
                                        )
                                        edges.forEach { (mid, horizontal) ->
                                            val pillLen = 18.dp.toPx()
                                            val pillThick = 3.5.dp.toPx()
                                            if (horizontal) {
                                                drawRoundRect(
                                                    color = Color.White,
                                                    topLeft = Offset(mid.x - pillLen / 2f, mid.y - pillThick / 2f),
                                                    size = Size(pillLen, pillThick),
                                                    cornerRadius = CornerRadius(pillThick / 2f)
                                                )
                                            } else {
                                                drawRoundRect(
                                                    color = Color.White,
                                                    topLeft = Offset(mid.x - pillThick / 2f, mid.y - pillLen / 2f),
                                                    size = Size(pillThick, pillLen),
                                                    cornerRadius = CornerRadius(pillThick / 2f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    // Precision magnifier zoom bubble during handle drag
                    magnifierBitmap?.let { zoomBitmap ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Card(
                                modifier = Modifier.size(124.dp),
                                shape = CircleShape,
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Image(
                                        bitmap = zoomBitmap.asImageBitmap(),
                                        contentDescription = "Magnifier",
                                        modifier = Modifier
                                            .size(114.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.FillBounds
                                    )
                                    Canvas(modifier = Modifier.size(114.dp)) {
                                        val strokeWidth = 2.dp.toPx()
                                        val len = 8.dp.toPx()
                                        val center = Offset(size.width / 2f, size.height / 2f)
                                        drawLine(Color.Red, Offset(center.x, center.y - len), Offset(center.x, center.y + len), strokeWidth)
                                        drawLine(Color.Red, Offset(center.x - len, center.y), Offset(center.x + len, center.y), strokeWidth)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Liquid Glass Controls Bar (Aspect Presets / Block Selection + Rotate)
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectionMode == SelectionMode.TEXT_BLOCKS) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val selectedCount = detectedRegions.count { it.isSelected }
                                Text(
                                    text = if (detectedRegions.isEmpty()) {
                                        "No text blocks detected — switch to Manual Crop"
                                    } else {
                                        "$selectedCount of ${detectedRegions.size} blocks selected (tap to toggle)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                if (detectedRegions.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            detectedRegions = detectedRegions.map { it.copy(isSelected = true) }
                                        }) {
                                            Text("All")
                                        }
                                        TextButton(onClick = {
                                            detectedRegions = detectedRegions.map { it.copy(isSelected = false) }
                                        }) {
                                            Text("None")
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AspectPreset.values().forEach { preset ->
                                    FilterChip(
                                        selected = aspectPreset == preset,
                                        onClick = {
                                            aspectPreset = preset
                                            selectionMode = SelectionMode.MANUAL_CROP
                                            if (preset.ratio != null && imageDisplaySize.width > 0f) {
                                                val w = imageDisplaySize.width * 0.8f
                                                val h = (w / preset.ratio).coerceAtMost(imageDisplaySize.height * 0.85f)
                                                val finalW = h * preset.ratio
                                                val left = (imageDisplaySize.width - finalW) / 2f
                                                val top = (imageDisplaySize.height - h) / 2f
                                                cropRect = CropRect(left, top, left + finalW, top + h)
                                            }
                                        },
                                        label = { Text(preset.label) }
                                    )
                                }
                                TextButton(onClick = {
                                    if (imageDisplaySize.width > 0f) {
                                        selectionMode = SelectionMode.MANUAL_CROP
                                        aspectPreset = AspectPreset.FREE
                                        cropRect = CropRect(0f, 0f, imageDisplaySize.width, imageDisplaySize.height)
                                    }
                                }) {
                                    Text("Full")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Orientation (${rotationDegrees}°)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { rotationDegrees = (rotationDegrees + 270) % 360 }
                                ) {
                                    Icon(Icons.Default.RotateLeft, contentDescription = "Rotate Left")
                                }
                                IconButton(
                                    onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }
                                ) {
                                    Icon(Icons.Default.RotateRight, contentDescription = "Rotate Right")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun getDragTarget(
    offset: Offset,
    rect: CropRect,
    threshold: Float
): DragTarget {
    val x = offset.x
    val y = offset.y

    if (dist(x, y, rect.left, rect.top) < threshold) return DragTarget.TOP_LEFT
    if (dist(x, y, rect.right, rect.top) < threshold) return DragTarget.TOP_RIGHT
    if (dist(x, y, rect.left, rect.bottom) < threshold) return DragTarget.BOTTOM_LEFT
    if (dist(x, y, rect.right, rect.bottom) < threshold) return DragTarget.BOTTOM_RIGHT

    if (y >= rect.top - threshold && y <= rect.top + threshold && x >= rect.left && x <= rect.right) return DragTarget.TOP_EDGE
    if (y >= rect.bottom - threshold && y <= rect.bottom + threshold && x >= rect.left && x <= rect.right) return DragTarget.BOTTOM_EDGE
    if (x >= rect.left - threshold && x <= rect.left + threshold && y >= rect.top && y <= rect.bottom) return DragTarget.LEFT_EDGE
    if (x >= rect.right - threshold && x <= rect.right + threshold && y >= rect.top && y <= rect.bottom) return DragTarget.RIGHT_EDGE

    if (x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom) return DragTarget.BODY

    return DragTarget.NONE
}

private fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
    val dx = x1 - x2
    val dy = y1 - y2
    return sqrt(dx * dx + dy * dy)
}
