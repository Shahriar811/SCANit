package com.example.scanit.ui.common

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.scanit.ui.theme.LocalLiquidGlassSpec

@RequiresApi(Build.VERSION_CODES.S)
private fun createBlurComposeEffect(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect {
    return RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP).asComposeRenderEffect()
}

/**
 * Full-screen atmospheric liquid-glass backdrop with sculptural organic curves
 * whose optical softness responds to the user's Glass Intensity setting (25/50/75/100%).
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLiquidGlassSpec.current
    val density = LocalDensity.current
    val infiniteTransition = rememberInfiniteTransition(label = "liquid_backdrop")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    val blurPx = with(density) { (glass.blurRadiusDp * 1.1f).dp.toPx() }.coerceAtLeast(1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        glass.backdropTop,
                        glass.backdropMid,
                        glass.backdropBottom
                    )
                )
            )
    ) {
        // Organic curved liquid glass ribbons & luminous orbs behind frosted surfaces
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        renderEffect = createBlurComposeEffect(blurPx)
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val shiftY = (drift - 0.5f) * h * 0.05f
            val shiftX = (drift - 0.5f) * w * 0.04f

            // Upper sculptural teal/frost glow orb (visible in both Day & Night for refraction)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glass.curvePrimary.copy(alpha = if (glass.isDark) 0.55f else 0.42f),
                        glass.curveSecondary.copy(alpha = if (glass.isDark) 0.22f else 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.78f + shiftX, h * 0.14f + shiftY),
                    radius = w * 0.75f
                ),
                radius = w * 0.75f,
                center = Offset(w * 0.78f + shiftX, h * 0.14f + shiftY)
            )

            // Sweeping translucent ribbon arc on left-center
            val ribbonPath = Path().apply {
                moveTo(-w * 0.15f, h * 0.32f - shiftY)
                cubicTo(
                    w * 0.35f + shiftX, h * 0.18f,
                    w * 0.18f, h * 0.62f + shiftY,
                    w * 0.72f, h * 0.78f
                )
            }
            drawPath(
                path = ribbonPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        glass.curvePrimary.copy(alpha = if (glass.isDark) 0.42f else 0.38f),
                        glass.curveSecondary.copy(alpha = if (glass.isDark) 0.18f else 0.25f)
                    )
                ),
                style = Stroke(width = w * 0.24f, cap = StrokeCap.Round)
            )

            // Lower right deep translucent curve
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        glass.curveSecondary.copy(alpha = if (glass.isDark) 0.48f else 0.42f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.22f - shiftX, h * 0.82f - shiftY),
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = Offset(w * 0.22f - shiftX, h * 0.82f - shiftY)
            )
        }

        // Subtle crisp specular glass rim curves
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val rimAlpha = (if (glass.isDark) 0.08f else 0.38f) + glass.intensityFraction * 0.16f
            val arcPath = Path().apply {
                moveTo(-w * 0.1f, h * 0.26f)
                cubicTo(w * 0.35f, h * 0.12f, w * 0.75f, h * 0.36f, w * 1.1f, h * 0.2f)
            }
            drawPath(
                path = arcPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        glass.glassBorderTopTint.copy(alpha = rimAlpha),
                        Color.Transparent
                    )
                ),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        content()
    }
}

/**
 * Reusable Apple-style liquid glass surface with diagonal frost fill, specular border,
 * and subtle spring press animation when clickable.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color? = null,
    tintStrength: Float = 0.35f,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLiquidGlassSpec.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glass_card_scale"
    )

    val topFill = if (tintColor != null) {
        tintColor.copy(alpha = (glass.cardTopAlpha * 0.75f + tintStrength * 0.28f).coerceIn(0.10f, 0.72f))
    } else {
        glass.glassTintBase.copy(alpha = glass.cardTopAlpha)
    }

    val bottomFill = if (tintColor != null) {
        tintColor.copy(alpha = (glass.cardBottomAlpha * 0.75f + tintStrength * 0.16f).coerceIn(0.05f, 0.56f))
    } else {
        glass.glassTintBase.copy(alpha = glass.cardBottomAlpha)
    }

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            glass.glassBorderTopTint.copy(alpha = glass.borderTopAlpha),
            glass.glassBorderTopTint.copy(alpha = glass.borderTopAlpha * 0.30f),
            glass.glassBorderBottomTint.copy(alpha = glass.borderBottomAlpha)
        )
    )

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(topFill, bottomFill)
                ),
                shape = shape
            )
            .border(BorderStroke(1.dp, borderBrush), shape)
            .then(clickableModifier)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Square-pill frosted glass quick action tile (mirrors Top Up / Transfer / Pay by QR tiles).
 */
@Composable
fun LiquidGlassTileButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTint: Color? = null
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(18.dp),
            tintColor = accentTint,
            tintStrength = 0.18f,
            onClick = onClick
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Compact rounded-square frosted glass icon button for top app bars.
 */
@Composable
fun LiquidGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 42.dp
) {
    LiquidGlassCard(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(14.dp),
        onClick = onClick
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Pill-shaped frosted button for primary actions and section badges.
 */
@Composable
fun LiquidGlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accentTint: Color? = MaterialTheme.colorScheme.primary
) {
    val effectiveTint = if (enabled) accentTint else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
    LiquidGlassCard(
        modifier = modifier.height(54.dp),
        shape = CircleShape,
        tintColor = effectiveTint,
        tintStrength = if (enabled) 0.52f else 0.1f,
        onClick = if (enabled) onClick else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
