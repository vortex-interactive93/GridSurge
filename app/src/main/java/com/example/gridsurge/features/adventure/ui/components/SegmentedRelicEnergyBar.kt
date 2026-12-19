package com.example.gridsurge.features.adventure.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.HapticType
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.features.adventure.model.RelicAbilityType
import com.example.gridsurge.features.adventure.model.RelicCyberWareState
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.ui.CyberChamferShape
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-Tech Segmented Sci-Fi Relic Energy Bar.
 * Renders a 16-pip vector battery meter with custom gradient glow and touch/drag controls.
 */
@Composable
fun SegmentedRelicEnergyBar(
    relicState: RelicCyberWareState,
    onActivate: () -> Unit,
    onRelicDragStart: (Float, Float) -> Unit = { _, _ -> },
    onRelicDrag: (Float, Float) -> Unit = { _, _ -> },
    onRelicDragEnd: () -> Unit = {},
    onRelicDragCancel: () -> Unit = {},
    isEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val ability = relicState.abilityType
    val accentColor = Color(ability.colorHex)
    val isReady = relicState.isReady && isEnabled && relicState.isUnlocked
    val chargePercent = (relicState.chargeProgress * 100).toInt().coerceIn(0, 100)

    val infiniteTransition = rememberInfiniteTransition(label = "pipGlow")
    val glowAlpha by if (isReady) {
        infiniteTransition.animateFloat(
            initialValue = 0.5f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow"
        )
    } else {
        remember { mutableFloatStateOf(1.0f) }
    }

    val pulseScale by if (isReady) {
        infiniteTransition.animateFloat(
            initialValue = 0.995f,
            targetValue = 1.015f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
    } else {
        remember { mutableFloatStateOf(1.0f) }
    }

    var barPosInWindow by remember { mutableStateOf(Offset.Zero) }
    var energyTimeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(relicState.chargeProgress > 0f) {
        if (relicState.chargeProgress <= 0f) return@LaunchedEffect
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                energyTimeSec = (((frameNanos - startNanos) / 1_000_000_000.0) % 62831.853).toFloat()
            }
        }
    }
    val energyShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CyberSkinShaders.RELIC_BAR_ENERGY_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val energyShaderPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    val energyLocalRect = remember { android.graphics.RectF() }
    val emblemRotation by if (isReady) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
            label = "emblemRot"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .scale(pulseScale)
            .clip(CyberChamferShape)
            .background(Color(0xF0060C18))
            .border(
                width = 1.dp,
                color = when {
                    isReady -> accentColor.copy(alpha = glowAlpha)
                    relicState.isOverclockDanger -> Color(0xFFFF0055).copy(alpha = glowAlpha)
                    else -> Color(0xFF1B2A42)
                },
                shape = CyberChamferShape
            )
            .onGloballyPositioned { coords -> barPosInWindow = coords.positionInWindow() }
            .pointerInput(isReady) {
                if (!isReady) return@pointerInput
                detectTapGestures {
                    SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                    SfxManager.triggerHaptic(HapticType.DOUBLE_CRACK)
                    onActivate()
                }
            }
            .pointerInput(isReady) {
                if (!isReady) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                        SfxManager.triggerHaptic(HapticType.DOUBLE_CRACK)
                        onRelicDragStart(barPosInWindow.x + offset.x, barPosInWindow.y + offset.y)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        onRelicDrag(barPosInWindow.x + change.position.x, barPosInWindow.y + change.position.y)
                    },
                    onDragEnd = onRelicDragEnd,
                    onDragCancel = onRelicDragCancel
                )
            }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Custom Vector Relic Emblem
            Canvas(modifier = Modifier.size(26.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.44f
                val glyphColor = if (isReady) accentColor else Color(0xFFFFD600)

                // Outer octagon/circle housing
                drawCircle(
                    color = glyphColor.copy(alpha = if (isReady) 0.22f else 0.10f),
                    radius = r + 2.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = glyphColor.copy(alpha = if (isReady) 0.9f else 0.45f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.3.dp.toPx())
                )

                rotate(emblemRotation, pivot = Offset(cx, cy)) {
                    when (ability) {
                        RelicAbilityType.CHRONO_BURST -> {
                            for (i in 0 until 8) {
                                val a = Math.toRadians((i * 45).toDouble())
                                drawLine(
                                    color = glyphColor,
                                    start = Offset(cx + (cos(a) * r * 0.55f).toFloat(), cy + (sin(a) * r * 0.55f).toFloat()),
                                    end = Offset(cx + (cos(a) * r * 0.85f).toFloat(), cy + (sin(a) * r * 0.85f).toFloat()),
                                    strokeWidth = 1.2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                            drawLine(
                                color = Color.White,
                                start = Offset(cx, cy),
                                end = Offset(cx, cy - r * 0.55f),
                                strokeWidth = 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                        RelicAbilityType.SOLAR_CROSS_LASER -> {
                            val arm = r * 0.82f
                            drawLine(color = glyphColor, start = Offset(cx - arm, cy), end = Offset(cx + arm, cy), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                            drawLine(color = glyphColor, start = Offset(cx, cy - arm), end = Offset(cx, cy + arm), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                            val d = r * 0.34f
                            val diamond = Path().apply {
                                moveTo(cx, cy - d)
                                lineTo(cx + d, cy)
                                lineTo(cx, cy + d)
                                lineTo(cx - d, cy)
                                close()
                            }
                            drawPath(diamond, color = Color.White)
                        }
                        RelicAbilityType.WARP_INJECTION -> {
                            val star = Path()
                            for (i in 0 until 16) {
                                val a = i * (Math.PI / 8.0)
                                val rad = if (i % 2 == 0) r * 0.82f else r * 0.28f
                                val px = cx + (cos(a) * rad).toFloat()
                                val py = cy + (sin(a) * rad).toFloat()
                                if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                            }
                            star.close()
                            drawPath(star, color = glyphColor)
                            drawCircle(color = Color.White, radius = r * 0.18f, center = Offset(cx, cy))
                        }
                        else -> {
                            drawCircle(color = glyphColor, radius = r * 0.4f, center = Offset(cx, cy))
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Header Line
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ABILITY: ${ability.title}",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (isReady) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accentColor.copy(alpha = 0.22f))
                                .border(0.8.dp, accentColor.copy(alpha = glowAlpha), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "DRAG / TAP",
                                color = Color.White,
                                fontSize = 7.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        val statusText = if (relicState.isOverclockDanger) "$chargePercent% - DANGER (2X)" else "$chargePercent% - CHARGING"
                        val statusColor = if (relicState.isOverclockDanger) Color(0xFFFF0055).copy(alpha = glowAlpha) else Color(0xFFFFD600)
                        Text(
                            text = statusText,
                            color = statusColor,
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // 16 Vector-Drawn Segmented Battery Pips with AGSL Flowing Energy
                val pipsCount = 16
                val filledPipsCount = ((relicState.chargeProgress) * pipsCount).toInt().coerceIn(0, pipsCount)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val pipSpacing = 3.dp.toPx()
                    val totalSpacing = (pipsCount - 1) * pipSpacing
                    val pipWidth = (w - totalSpacing) / pipsCount.toFloat()
                    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    val cornerPx = 2.dp.toPx()

                    var shaderReadyForFrame = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && energyShader != null && filledPipsCount > 0 && w > 1f && h > 1f) {
                        energyShader.setFloatUniform("uResolution", w, h)
                        energyShader.setFloatUniform("uTime", energyTimeSec)
                        energyShader.setFloatUniform("uAccentColor", accentColor.red, accentColor.green, accentColor.blue)
                        energyShader.setFloatUniform("uReady", if (isReady) 1f else 0f)
                        shaderReadyForFrame = true
                    }

                    for (i in 0 until pipsCount) {
                        val pipLeft = i * (pipWidth + pipSpacing)
                        val isPipFilled = i < filledPipsCount

                        if (isPipFilled) {
                            if (shaderReadyForFrame && energyShader != null) {
                                drawIntoCanvas { canvas ->
                                    val nativeCanvas = canvas.nativeCanvas
                                    if (nativeCanvas.isHardwareAccelerated) {
                                        energyShaderPaint.shader = energyShader
                                        energyLocalRect.set(pipLeft, 0f, pipLeft + pipWidth, h)
                                        nativeCanvas.drawRoundRect(energyLocalRect, cornerPx, cornerPx, energyShaderPaint)
                                        energyShaderPaint.shader = null
                                    } else {
                                        val startColor = if (isReady) accentColor else Color(0xFFFFD600)
                                        val endColor = if (isReady) Color.White else Color(0xFFFF9900)
                                        drawRoundRect(
                                            brush = Brush.verticalGradient(listOf(startColor, endColor)),
                                            topLeft = Offset(pipLeft, 0f),
                                            size = Size(pipWidth, h),
                                            cornerRadius = corner
                                        )
                                    }
                                }
                            } else {
                                val startColor = if (isReady) accentColor else Color(0xFFFFD600)
                                val endColor = if (isReady) Color.White else Color(0xFFFF9900)
                                drawRoundRect(
                                    brush = Brush.verticalGradient(listOf(startColor, endColor)),
                                    topLeft = Offset(pipLeft, 0f),
                                    size = Size(pipWidth, h),
                                    cornerRadius = corner
                                )
                            }

                            if (isReady) {
                                drawRoundRect(
                                    color = accentColor.copy(alpha = glowAlpha * 0.8f),
                                    topLeft = Offset(pipLeft - 0.5f, -0.5f),
                                    size = Size(pipWidth + 1f, h + 1f),
                                    cornerRadius = corner,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        } else {
                            drawRoundRect(
                                color = Color(0x33101E2E),
                                topLeft = Offset(pipLeft, 0f),
                                size = Size(pipWidth, h),
                                cornerRadius = corner
                            )
                            drawRoundRect(
                                color = Color(0x221B2A42),
                                topLeft = Offset(pipLeft, 0f),
                                size = Size(pipWidth, h),
                                cornerRadius = corner,
                                style = Stroke(width = 0.8.dp.toPx())
                            )
                        }
                    }
                }
            }
        }
    }
}
