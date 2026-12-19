package com.example.gridsurge.ui.glitch.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.glitch.model.GlitchVisorTelemetry
import com.example.gridsurge.game.glitch.model.PurityThreatLevel
import com.example.gridsurge.game.glitch.model.SpectrumAnalyzerState
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun TacticalGlitchVisor(
    telemetry: GlitchVisorTelemetry,
    onPauseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val purityClamped = telemetry.systemPurity.coerceIn(0f, 1f)
    val isCritical = purityClamped <= 0.25f || telemetry.isCritical

    val infiniteTransition = rememberInfiniteTransition(label = "visorLoop")

    val alertPulse by if (isCritical) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(220, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "alertGlow"
        )
    } else {
        remember { mutableFloatStateOf(0.85f) }
    }

    // High-speed oscilloscope phase ticker
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f * 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "oscilloscopePhase"
    )

    val sheenProgress by infiniteTransition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheenPass"
    )
    val barTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(10000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "purityBarTime"
    )
    val purityShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CyberSkinShaders.GLITCH_PURITY_BAR_AGSL) }.getOrNull()
        } else null
    }
    val purityShaderBrush = remember(purityShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && purityShader != null) {
            ShaderBrush(purityShader)
        } else null
    }

    val threatColor = when {
        purityClamped > 0.60f -> Color(0xFF00FF66) // Nominal Emerald
        purityClamped > 0.25f -> Color(0xFFFFD600) // Caution Amber
        else -> Color(0xFFFF0055)                           // Critical Crimson
    }

    val topCutoutInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topStatusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topSafeDrawingInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val safeTopInset = maxOf(topCutoutInset, topStatusInset, topSafeDrawingInset, 28.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = safeTopInset + 4.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // ==================== 1. UPPER HARDWARE TELEMETRY CONSOLE ====================
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xF0050A14))
                .border(1.2.dp, threatColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Top Row: Recessed Diegetic Data Tiles + Pause Control
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RecessedDataModule(
                        label = "SCORE",
                        value = String.format(Locale.US, "%,d", telemetry.score),
                        accentColor = Color.White,
                        modifier = Modifier.weight(1.1f)
                    )

                    RecessedDataModule(
                        label = "TIME",
                        value = telemetry.formattedTime,
                        accentColor = Color(0xFF00FF66),
                        modifier = Modifier.weight(0.9f)
                    )

                    RecessedDataModule(
                        label = "PURGED",
                        value = "${telemetry.catalystsPurged}/${telemetry.targetPurgeQuota}",
                        accentColor = threatColor,
                        modifier = Modifier.weight(1.0f)
                    )

                    // Chamfered Hexagonal Pause Button
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0C1626))
                            .border(1.dp, Color(0xFF1F3354), RoundedCornerShape(6.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                onPauseClick()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = "Pause",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // ==================== 2. SYSTEM PURITY REACTOR DISPLAY ====================
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(threatColor.copy(alpha = alertPulse))
                            )
                            Text(
                                text = when {
                                    purityClamped <= 0.25f -> "MELTDOWN IMMINENT // PURGE NOW"
                                    purityClamped <= 0.60f -> "VOLTAGE LEAKAGE"
                                    else -> "SYSTEM INTEGRITY // NOMINAL"
                                },
                                color = threatColor.copy(alpha = alertPulse),
                                fontSize = 8.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }

                        // Dynamically reflects true purity float
                        Text(
                            text = "${(purityClamped * 100).toInt()}%",
                            color = if (isCritical) threatColor else Color.White,
                            fontSize = 11.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    // 24-Segment LED Array with AGSL Reactor Flow on API 33+
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
                    ) {
                        val totalSegments = 24
                        val gap = 2.dp.toPx()
                        val segWidth = (size.width - (gap * (totalSegments - 1))) / totalSegments
                        val litCount = (purityClamped * totalSegments).toInt()
                        val activeBrush = if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            purityShader != null &&
                            purityShaderBrush != null &&
                            size.width > 1f &&
                            size.height > 1f
                        ) {
                            purityShader.setFloatUniform("uResolution", size.width, size.height)
                            purityShader.setFloatUniform("uTime", barTimeSec)
                            purityShader.setFloatUniform("uColor", threatColor.red, threatColor.green, threatColor.blue)
                            purityShader.setFloatUniform("uCritical", if (isCritical) 1f else 0f)
                            purityShaderBrush
                        } else null

                        for (i in 0 until totalSegments) {
                            val x = i * (segWidth + gap)
                            val isLit = i < litCount

                            if (isLit && activeBrush != null) {
                                drawRoundRect(
                                    brush = activeBrush,
                                    topLeft = Offset(x, 0f),
                                    size = Size(segWidth, size.height),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                    alpha = alertPulse
                                )
                            } else {
                                drawRoundRect(
                                    color = if (isLit) threatColor.copy(alpha = alertPulse) else Color(0xFF0A111C),
                                    topLeft = Offset(x, 0f),
                                    size = Size(segWidth, size.height),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                            }

                            if (!isLit) {
                                drawRoundRect(
                                    color = Color(0xFF142033),
                                    topLeft = Offset(x, 0f),
                                    size = Size(segWidth, size.height),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                    style = Stroke(0.8.dp.toPx())
                                )
                            }
                        }

                        // Specular Light Sweep
                        val sheenX = size.width * sheenProgress
                        val sheenW = size.width * 0.25f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                                start = Offset(sheenX, 0f),
                                end = Offset(sheenX + sheenW, size.height)
                            ),
                            size = size
                        )
                    }
                }
            }
        }

        // ==================== 3. ANOMALY SPECTRUM BRIDGE (ACCELERATED JITTER) ====================
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xBB040710))
                .border(0.8.dp, Color(0xFF142236), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "W0${telemetry.activeWave} • ${telemetry.activeMutator.displayName}",
                    color = Color(telemetry.activeMutator.colorInt),
                    fontSize = 8.sp,
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // High-Speed Live Audio-Reactive Spectrum Wave
                Canvas(
                    modifier = Modifier
                        .weight(0.85f)
                        .height(22.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val centerY = h / 2f
                    val points = 28
                    val step = w / (points - 1)

                    val path = Path()
                    val threatFactor = (1.0f - purityClamped).coerceIn(0f, 1f)

                    for (i in 0 until points) {
                        val x = i * step
                        val normX = i.toFloat() / points
                        val baseWave = sin(normX * 12f + wavePhase) * (h * 0.28f)
                        val harmonic = sin(normX * 24f - wavePhase * 1.5f) * (h * 0.15f)

                        // Noise jitter spikes on low purity
                        val jitter = if (isCritical) (Random.nextFloat() - 0.5f) * h * 0.45f else 0f
                        val y = centerY + (baseWave + harmonic + jitter) * (0.4f + threatFactor * 0.6f)

                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }

                    // Ambient glow stroke
                    drawPath(
                        path = path,
                        color = threatColor.copy(alpha = 0.4f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // High-contrast core stroke
                    drawPath(
                        path = path,
                        color = threatColor,
                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                val topTarget = telemetry.topDailyScore
                val isNewCrown = topTarget != null && telemetry.score > topTarget
                val rightTargetText = when {
                    isNewCrown -> "★ NEW #1 RECORD!"
                    topTarget != null -> "TARGET #1: ${String.format(Locale.US, "%,d", topTarget)}"
                    else -> "EQUAL SEED // #1 OPEN"
                }
                Text(
                    text = rightTargetText,
                    color = if (isNewCrown) Color(0xFFFFD600) else Color(0xFF00E5FF),
                    fontSize = 8.sp,
                    fontFamily = if (isNewCrown) OrbitronFontFamily else ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun RecessedDataModule(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xCC09101D))
            .border(0.8.dp, Color(0xFF17263C), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                color = Color(0xFF7D95AA),
                fontSize = 7.5.sp,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = accentColor,
                fontSize = 12.sp,
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
