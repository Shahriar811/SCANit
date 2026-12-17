package com.example.scanit.ui.common

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.scanit.util.ImageAdjustment
import com.example.scanit.util.ImageProcessor
import com.example.scanit.util.ScanFilter
import java.util.UUID

data class ScannedImage(
    val uri: Uri,
    val adjustment: ImageAdjustment = ImageAdjustment(),
    val id: String = UUID.randomUUID().toString()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageEditorCard(
    scannedImage: ScannedImage,
    pageIndex: Int,
    totalCount: Int,
    onAdjustmentChanged: (ImageAdjustment) -> Unit,
    onCrop: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var previewBitmap by remember(scannedImage.id) { mutableStateOf<Bitmap?>(null) }
    var showFineTune by remember(scannedImage.id) { mutableStateOf(false) }

    LaunchedEffect(scannedImage.uri, scannedImage.adjustment) {
        previewBitmap = ImageProcessor.loadAdjustedPreview(
            context = context,
            uri = scannedImage.uri,
            adjustment = scannedImage.adjustment,
            maxDimension = 1080
        )
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
            ) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = "Page ${pageIndex + 1}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Image(
                        painter = rememberAsyncImagePainter(scannedImage.uri),
                        contentDescription = "Page ${pageIndex + 1}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }

                // Page number glass pill
                LiquidGlassCard(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    shape = CircleShape,
                    tintColor = Color.Black,
                    tintStrength = 0.4f,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Page ${pageIndex + 1}/$totalCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }

                // Overlay action icons: Crop/Area, Rotate, Fine-Tune, Delete
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OverlayGlassAction(
                        icon = Icons.Default.Crop,
                        contentDescription = "Crop & Area",
                        onClick = onCrop
                    )
                    OverlayGlassAction(
                        icon = Icons.Default.RotateRight,
                        contentDescription = "Rotate 90°",
                        onClick = {
                            val nextRot = (scannedImage.adjustment.rotation + 90) % 360
                            onAdjustmentChanged(scannedImage.adjustment.copy(rotation = nextRot))
                        }
                    )
                    OverlayGlassAction(
                        icon = Icons.Default.Tune,
                        contentDescription = "Adjustments",
                        tint = if (showFineTune) MaterialTheme.colorScheme.primary else Color.White,
                        onClick = { showFineTune = !showFineTune }
                    )
                    OverlayGlassAction(
                        icon = Icons.Default.Delete,
                        contentDescription = "Remove Page",
                        tint = Color(0xFFFF7A7A),
                        onClick = onDelete
                    )
                }

                if (totalCount > 1) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onMoveUp != null && pageIndex > 0) {
                            OverlayGlassAction(
                                icon = Icons.Default.ArrowUpward,
                                contentDescription = "Move Up",
                                onClick = onMoveUp
                            )
                        }
                        if (onMoveDown != null && pageIndex < totalCount - 1) {
                            OverlayGlassAction(
                                icon = Icons.Default.ArrowDownward,
                                contentDescription = "Move Down",
                                onClick = onMoveDown
                            )
                        }
                    }
                }
            }

            // Preset Filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScanFilter.values().forEach { filterOption ->
                    val selected = scannedImage.adjustment.filter == filterOption
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onAdjustmentChanged(scannedImage.adjustment.copy(filter = filterOption))
                        },
                        label = {
                            Text(
                                text = filterOption.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(32.dp)
                    )
                }
            }

            // Expandable Fine-Tune Sliders
            AnimatedVisibility(visible = showFineTune) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdjustmentSliderRow(
                        label = "Brightness",
                        value = scannedImage.adjustment.brightness,
                        valueRange = -100f..100f,
                        onValueChange = {
                            onAdjustmentChanged(scannedImage.adjustment.copy(brightness = it))
                        }
                    )
                    AdjustmentSliderRow(
                        label = "Contrast",
                        value = scannedImage.adjustment.contrast,
                        valueRange = -100f..100f,
                        onValueChange = {
                            onAdjustmentChanged(scannedImage.adjustment.copy(contrast = it))
                        }
                    )
                    AdjustmentSliderRow(
                        label = "Sharpness",
                        value = scannedImage.adjustment.sharpness,
                        valueRange = 0f..100f,
                        onValueChange = {
                            onAdjustmentChanged(scannedImage.adjustment.copy(sharpness = it))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayGlassAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        tintColor = Color.Black,
        tintStrength = 0.45f,
        modifier = Modifier.size(36.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AdjustmentSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${value.toInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
