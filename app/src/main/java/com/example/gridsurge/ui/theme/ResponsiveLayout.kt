package com.example.gridsurge.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class ResponsiveMetrics(
    val widthDp: Float,
    val heightDp: Float,
    val widthScale: Float,
    val heightScale: Float,
    val hudScale: Float,
    val fontScale: Float,
    val safeFontScale: Float,
    val isCompactWidth: Boolean,
    val isMediumWidth: Boolean,
    val isLargeWidth: Boolean,
    val isFoldableOrTablet: Boolean
) {
    fun responsiveSp(baseSp: Float): TextUnit {
        val scaled = (baseSp * hudScale) / safeFontScale
        return scaled.coerceAtLeast(baseSp * 0.70f).sp
    }

    fun responsiveDp(baseDp: Float): Dp {
        return (baseDp * hudScale).dp
    }
}

@Composable
fun rememberResponsiveMetrics(
    maxWidthDp: Float? = null,
    maxHeightDp: Float? = null
): ResponsiveMetrics {
    val config = LocalConfiguration.current
    val density = LocalDensity.current

    val wDp = maxWidthDp ?: config.screenWidthDp.toFloat()
    val hDp = maxHeightDp ?: config.screenHeightDp.toFloat()

    val widthScale = (wDp / 412f).coerceIn(0.82f, 1.25f)
    val heightScale = (hDp / 892f).coerceIn(0.80f, 1.25f)
    val hudScale = minOf(widthScale, heightScale)

    val fontScale = density.fontScale
    val safeFontScale = fontScale.coerceIn(0.85f, 1.15f)

    return ResponsiveMetrics(
        widthDp = wDp,
        heightDp = hDp,
        widthScale = widthScale,
        heightScale = heightScale,
        hudScale = hudScale,
        fontScale = fontScale,
        safeFontScale = safeFontScale,
        isCompactWidth = wDp < 380f,
        isMediumWidth = wDp in 380f..412f,
        isLargeWidth = wDp > 412f,
        isFoldableOrTablet = wDp >= 600f
    )
}

/**
 * Universal safe screen container wrapping top/bottom system bars and display cutouts.
 */
@Composable
fun SafeScreenContainer(
    modifier: Modifier = Modifier,
    useSafeDrawingPadding: Boolean = true,
    content: @Composable BoxWithConstraintsScope.(ResponsiveMetrics) -> Unit
) {
    val baseModifier = modifier
        .fillMaxSize()
        .then(if (useSafeDrawingPadding) Modifier.safeDrawingPadding() else Modifier)

    BoxWithConstraints(modifier = baseModifier) {
        val metrics = rememberResponsiveMetrics(
            maxWidthDp = maxWidth.value,
            maxHeightDp = maxHeight.value
        )
        content(metrics)
    }
}

// Backward-compatibility wrappers for existing specs
@Immutable
data class ResponsiveLayoutSpecs(
    val screenWidthDp: Int,
    val screenHeightDp: Int,
    val fontScale: Float,
    val isCompactWidth: Boolean,
    val scaleFactor: Float
) {
    fun responsiveSp(baseSp: Float): TextUnit {
        val adjusted = (baseSp * scaleFactor) / fontScale.coerceAtLeast(1.0f)
        return adjusted.coerceAtLeast(baseSp * 0.72f).sp
    }

    fun responsiveDp(baseDp: Float): Dp {
        return (baseDp * scaleFactor).dp
    }
}

@Composable
fun rememberResponsiveSpecs(): ResponsiveLayoutSpecs {
    val config = LocalConfiguration.current
    val widthDp = config.screenWidthDp
    val heightDp = config.screenHeightDp
    val fontScale = config.fontScale

    val scaleFactor = when {
        widthDp < 360 -> 0.82f
        widthDp <= 390 -> 0.88f
        widthDp <= 412 -> 0.94f
        else -> 1.0f
    }

    return ResponsiveLayoutSpecs(
        screenWidthDp = widthDp,
        screenHeightDp = heightDp,
        fontScale = fontScale,
        isCompactWidth = widthDp <= 412,
        scaleFactor = scaleFactor
    )
}

// ==================== MULTI-DEVICE PREVIEW CONFIGURATIONS ====================

@Preview(name = "1. Compact Phone (360x800)", widthDp = 360, heightDp = 800)
@Preview(name = "2. Pixel 6 / S25+ (412x915)", widthDp = 412, heightDp = 915)
@Preview(name = "3. S25+ High Zoom (360x780, Font x1.3)", widthDp = 360, heightDp = 780, fontScale = 1.3f)
@Preview(name = "4. Foldable (673x841)", widthDp = 673, heightDp = 841)
@Composable
private fun ResponsiveLayoutPreview() {
    SafeScreenContainer { metrics ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF06090F))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "GRID SURGE RESPONSIVE MATRIX",
                    color = Color(0xFF00E5FF),
                    fontSize = metrics.responsiveSp(14f),
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Width: ${metrics.widthDp.toInt()}dp | Height: ${metrics.heightDp.toInt()}dp | HUD Scale: ${"%.2f".format(metrics.hudScale)}",
                    color = Color.White,
                    fontSize = metrics.responsiveSp(11f),
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
