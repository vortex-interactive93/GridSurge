package com.example.gridsurge.ui.modifiers

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.gridsurge.game.render.shaders.AgslVfxShaders

fun Modifier.cyberBorderGlow(
    colors: List<Color> = listOf(Color(0xFF00E5FF), Color(0xFFFF0055), Color.Transparent),
    strokeWidth: Dp = 2.dp,
    cornerRadius: Dp = 12.dp
): Modifier = composed {
    val infiniteTransition = rememberInfiniteTransition(label = "borderGlow")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val safeStroke = strokeWidth.coerceIn(1.dp, 8.dp)
    val colorA = colors.firstOrNull() ?: Color(0xFF00E5FF)
    val colorB = colors.getOrElse(1) { colorA }.let { if (it == Color.Transparent) Color.White else it }
    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(AgslVfxShaders.UI_PLASMA_BORDER_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    this.drawWithCache {
        val strokePx = safeStroke.toPx()
        val cornerRadiusPx = cornerRadius.toPx()
        val radius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
        val strokeStyle = Stroke(width = strokePx)
        val shaderBrush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null) {
            ShaderBrush(agslShader)
        } else {
            null
        }

        onDrawWithContent {
            drawContent()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                agslShader != null &&
                shaderBrush != null &&
                size.width > 8f &&
                size.height > 8f
            ) {
                agslShader.setFloatUniform("uResolution", size.width, size.height)
                agslShader.setFloatUniform("uTime", phase * 6.28318f)
                agslShader.setFloatUniform("uColorA", colorA.red, colorA.green, colorA.blue, 1f)
                agslShader.setFloatUniform("uColorB", colorB.red, colorB.green, colorB.blue, 1f)
                agslShader.setFloatUniform("uStrokePx", strokePx.coerceAtLeast(2f))
                agslShader.setFloatUniform("uCornerRadiusPx", cornerRadiusPx)
                drawRect(brush = shaderBrush)
            } else {
                val gradient = Brush.linearGradient(
                    colors = colors,
                    start = Offset(size.width * phase, 0f),
                    end = Offset(size.width * (phase + 0.5f), size.height)
                )

                drawRoundRect(
                    brush = gradient,
                    size = size,
                    cornerRadius = radius,
                    style = strokeStyle
                )
            }
        }
    }
}

/**
 * Full-screen deep cyber nebula + perspective grid backdrop driven by AGSL on API 33+,
 * with a clean vertical dark gradient + grid fallback on older Android versions.
 */
fun Modifier.agslCyberBackdrop(
    primaryColor: Color = Color(0xFF00E5FF),
    secondaryColor: Color = Color(0xFF7C4DFF)
): Modifier = composed {
    val infiniteTransition = rememberInfiniteTransition(label = "agslBackdrop")
    val timeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 120f,
        animationSpec = infiniteRepeatable(
            animation = tween(120_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "backdropTime"
    )
    val backdropShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(AgslVfxShaders.UI_CYBER_BACKDROP_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val shaderBrush = remember(backdropShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdropShader != null) {
            ShaderBrush(backdropShader)
        } else {
            null
        }
    }

    this.drawBehind {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            backdropShader != null &&
            shaderBrush != null &&
            size.width > 4f &&
            size.height > 4f
        ) {
            backdropShader.setFloatUniform("uResolution", size.width, size.height)
            backdropShader.setFloatUniform("uTime", timeSec)
            backdropShader.setFloatUniform("uColorA", primaryColor.red, primaryColor.green, primaryColor.blue, 1f)
            backdropShader.setFloatUniform("uColorB", secondaryColor.red, secondaryColor.green, secondaryColor.blue, 1f)
            drawRect(brush = shaderBrush)
        } else {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.08f),
                        Color(0xFF040711),
                        secondaryColor.copy(alpha = 0.06f)
                    )
                )
            )
            val lines = 14
            for (i in 0..lines) {
                val y = (size.height / lines) * i
                drawLine(
                    color = primaryColor.copy(alpha = 0.035f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
            }
        }
    }
}

/**
 * Subtle AGSL holographic foil sheen overlay for Victory/Debrief cards and hero panels (API 33+).
 */
fun Modifier.agslHoloSurface(
    accentColor: Color
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@composed this

    val infiniteTransition = rememberInfiniteTransition(label = "agslHoloSurface")
    val holoTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 100f,
        animationSpec = infiniteRepeatable(
            animation = tween(100_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "holoSurfaceTime"
    )
    val holoShader = remember {
        runCatching { RuntimeShader(AgslVfxShaders.HUB_HOLO_CARD_AGSL) }.getOrNull()
    }
    val shaderBrush = remember(holoShader) {
        holoShader?.let { ShaderBrush(it) }
    }

    this.drawBehind {
        if (holoShader != null && shaderBrush != null && size.width > 4f && size.height > 4f) {
            holoShader.setFloatUniform("uResolution", size.width, size.height)
            holoShader.setFloatUniform("uTime", holoTimeSec)
            holoShader.setFloatUniform("uAccentColor", accentColor.red, accentColor.green, accentColor.blue, 1f)
            drawRect(brush = shaderBrush)
        }
    }
}
