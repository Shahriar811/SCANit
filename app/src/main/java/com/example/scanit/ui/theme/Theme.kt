package com.example.scanit.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.scanit.ui.viewmodel.SettingsViewModel

@Immutable
data class LiquidGlassSpec(
    val isDark: Boolean = true,
    val intensityPercent: Int = SettingsViewModel.DEFAULT_GLASS_INTENSITY,
    val intensityFraction: Float = 0.75f,
    val blurRadiusDp: Float = 18f,
    val cardTopAlpha: Float = 0.20f,
    val cardBottomAlpha: Float = 0.10f,
    val borderTopAlpha: Float = 0.36f,
    val borderBottomAlpha: Float = 0.10f,
    val backdropTop: Color = PetrolDeepest,
    val backdropMid: Color = PetrolMid,
    val backdropBottom: Color = PetrolBase,
    val curvePrimary: Color = PetrolGlow,
    val curveSecondary: Color = SteelGlassBlue,
    val glassTintBase: Color = Color.White,
    val glassBorderTopTint: Color = Color.White,
    val glassBorderBottomTint: Color = Color.White,
    val positiveAccent: Color = EmeraldMint
)

val LocalLiquidGlassSpec = staticCompositionLocalOf { LiquidGlassSpec() }

private val DarkColorScheme = darkColorScheme(
    primary = FrostCyan,
    onPrimary = PetrolDeepest,
    primaryContainer = Color(0xFF1F4454),
    onPrimaryContainer = Color(0xFFD5F0FA),
    secondary = ChampagneSand,
    onSecondary = PetrolDeepest,
    secondaryContainer = Color(0xFF283C45),
    onSecondaryContainer = DarkInkPrimary,
    tertiary = EmeraldMint,
    onTertiary = PetrolDeepest,
    tertiaryContainer = Color(0xFF193C32),
    onTertiaryContainer = Color(0xFFD6F7E5),
    background = PetrolDeepest,
    onBackground = DarkInkPrimary,
    surface = PetrolBase,
    onSurface = DarkInkPrimary,
    surfaceVariant = Color(0xFF21353E),
    onSurfaceVariant = DarkInkSecondary,
    outline = Color(0xFF4E6A76),
    error = CoralErrorDark,
    onError = PetrolDeepest,
    errorContainer = Color(0xFF4B1E24),
    onErrorContainer = Color(0xFFFFD6D6)
)

private val LightColorScheme = lightColorScheme(
    primary = DeepTealAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC5E3EE),
    onPrimaryContainer = Color(0xFF0A3242),
    secondary = ChampagneSandDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E3E9),
    onSecondaryContainer = LightInkPrimary,
    tertiary = EmeraldDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFF2DF),
    onTertiaryContainer = Color(0xFF093A23),
    background = MistMid,
    onBackground = LightInkPrimary,
    surface = MistSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = MistTint,
    onSurfaceVariant = LightInkSecondary,
    outline = Color(0xFF6E8D9B),
    error = CoralErrorLight,
    onError = Color.White,
    errorContainer = Color(0xFFFCE2E2),
    onErrorContainer = Color(0xFF6B1515)
)

@Composable
fun SCANitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    glassIntensity: Int = SettingsViewModel.DEFAULT_GLASS_INTENSITY,
    content: @Composable () -> Unit
) {
    val targetColorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val themeAnimSpec = tween<Color>(durationMillis = 600, easing = FastOutSlowInEasing)

    val primary by animateColorAsState(targetColorScheme.primary, themeAnimSpec, label = "primary")
    val onPrimary by animateColorAsState(targetColorScheme.onPrimary, themeAnimSpec, label = "onPrimary")
    val primaryContainer by animateColorAsState(targetColorScheme.primaryContainer, themeAnimSpec, label = "primaryContainer")
    val onPrimaryContainer by animateColorAsState(targetColorScheme.onPrimaryContainer, themeAnimSpec, label = "onPrimaryContainer")
    val secondary by animateColorAsState(targetColorScheme.secondary, themeAnimSpec, label = "secondary")
    val onSecondary by animateColorAsState(targetColorScheme.onSecondary, themeAnimSpec, label = "onSecondary")
    val secondaryContainer by animateColorAsState(targetColorScheme.secondaryContainer, themeAnimSpec, label = "secondaryContainer")
    val onSecondaryContainer by animateColorAsState(targetColorScheme.onSecondaryContainer, themeAnimSpec, label = "onSecondaryContainer")
    val tertiary by animateColorAsState(targetColorScheme.tertiary, themeAnimSpec, label = "tertiary")
    val tertiaryContainer by animateColorAsState(targetColorScheme.tertiaryContainer, themeAnimSpec, label = "tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(targetColorScheme.onTertiaryContainer, themeAnimSpec, label = "onTertiaryContainer")
    val background by animateColorAsState(targetColorScheme.background, themeAnimSpec, label = "background")
    val onBackground by animateColorAsState(targetColorScheme.onBackground, themeAnimSpec, label = "onBackground")
    val surface by animateColorAsState(targetColorScheme.surface, themeAnimSpec, label = "surface")
    val onSurface by animateColorAsState(targetColorScheme.onSurface, themeAnimSpec, label = "onSurface")
    val surfaceVariant by animateColorAsState(targetColorScheme.surfaceVariant, themeAnimSpec, label = "surfaceVariant")
    val onSurfaceVariant by animateColorAsState(targetColorScheme.onSurfaceVariant, themeAnimSpec, label = "onSurfaceVariant")
    val outline by animateColorAsState(targetColorScheme.outline, themeAnimSpec, label = "outline")
    val error by animateColorAsState(targetColorScheme.error, themeAnimSpec, label = "error")
    val errorContainer by animateColorAsState(targetColorScheme.errorContainer, themeAnimSpec, label = "errorContainer")
    val onErrorContainer by animateColorAsState(targetColorScheme.onErrorContainer, themeAnimSpec, label = "onErrorContainer")

    val backdropTop by animateColorAsState(
        if (darkTheme) PetrolDeepest else MistTop,
        themeAnimSpec,
        label = "backdropTop"
    )
    val backdropMid by animateColorAsState(
        if (darkTheme) PetrolMid else MistMid,
        themeAnimSpec,
        label = "backdropMid"
    )
    val backdropBottom by animateColorAsState(
        if (darkTheme) PetrolBase else MistBottom,
        themeAnimSpec,
        label = "backdropBottom"
    )
    val curvePrimary by animateColorAsState(
        if (darkTheme) PetrolGlow else MistCurvePrimary,
        themeAnimSpec,
        label = "curvePrimary"
    )
    val curveSecondary by animateColorAsState(
        if (darkTheme) SteelGlassBlue else MistCurveSecondary,
        themeAnimSpec,
        label = "curveSecondary"
    )
    val glassBorderBottomTint by animateColorAsState(
        if (darkTheme) Color.White else Color(0xFF4F7888),
        themeAnimSpec,
        label = "glassBorderBottomTint"
    )
    val positiveAccent by animateColorAsState(
        if (darkTheme) EmeraldMint else EmeraldDeep,
        themeAnimSpec,
        label = "positiveAccent"
    )

    val snappedIntensity = SettingsViewModel.GLASS_INTENSITY_STEPS
        .minByOrNull { kotlin.math.abs(it - glassIntensity) }
        ?: SettingsViewModel.DEFAULT_GLASS_INTENSITY

    val animatedFraction by animateFloatAsState(
        targetValue = snappedIntensity / 100f,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "glassFraction"
    )

    // Calibrated optical glass properties for 25% -> 50% -> 75% -> 100% in both Day and Night modes
    val blurRadiusDp = 4f + animatedFraction * 24f
    val cardTopAlpha = if (darkTheme) {
        0.05f + animatedFraction * 0.24f
    } else {
        0.18f + animatedFraction * 0.46f
    }
    val cardBottomAlpha = if (darkTheme) {
        0.025f + animatedFraction * 0.13f
    } else {
        0.08f + animatedFraction * 0.30f
    }
    val borderTopAlpha = if (darkTheme) {
        0.14f + animatedFraction * 0.44f
    } else {
        0.50f + animatedFraction * 0.48f
    }
    val borderBottomAlpha = if (darkTheme) {
        0.04f + animatedFraction * 0.14f
    } else {
        0.14f + animatedFraction * 0.22f
    }

    val glassSpec = LiquidGlassSpec(
        isDark = darkTheme,
        intensityPercent = snappedIntensity,
        intensityFraction = animatedFraction,
        blurRadiusDp = blurRadiusDp,
        cardTopAlpha = cardTopAlpha,
        cardBottomAlpha = cardBottomAlpha,
        borderTopAlpha = borderTopAlpha,
        borderBottomAlpha = borderBottomAlpha,
        backdropTop = backdropTop,
        backdropMid = backdropMid,
        backdropBottom = backdropBottom,
        curvePrimary = curvePrimary,
        curveSecondary = curveSecondary,
        glassTintBase = Color.White,
        glassBorderTopTint = Color.White,
        glassBorderBottomTint = glassBorderBottomTint,
        positiveAccent = positiveAccent
    )

    val animatedColorScheme = targetColorScheme.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        outline = outline,
        error = error,
        errorContainer = errorContainer,
        onErrorContainer = onErrorContainer
    )

    var previousTheme by remember { mutableStateOf(darkTheme) }
    val sweepProgress = remember { Animatable(1f) }
    LaunchedEffect(darkTheme) {
        if (previousTheme != darkTheme) {
            previousTheme = darkTheme
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        }
    }

    CompositionLocalProvider(LocalLiquidGlassSpec provides glassSpec) {
        MaterialTheme(
            colorScheme = animatedColorScheme,
            typography = Typography
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
                if (sweepProgress.value < 0.99f) {
                    val alpha = (1f - sweepProgress.value) * 0.22f
                    val veilColor = if (darkTheme) FrostCyan else Color.White
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.maxDimension * (0.25f + sweepProgress.value * 1.15f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    veilColor.copy(alpha = alpha),
                                    veilColor.copy(alpha = alpha * 0.35f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.8f, size.height * 0.1f),
                                radius = radius
                            ),
                            radius = radius,
                            center = Offset(size.width * 0.8f, size.height * 0.1f)
                        )
                    }
                }
            }
        }
    }
}
