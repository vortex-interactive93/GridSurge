package com.example.gridsurge.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import com.example.gridsurge.game.render.shaders.AgslVfxShaders
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.R
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.audio.VoxAction
import com.example.gridsurge.settings.SettingsManager
import com.example.gridsurge.ui.settings.SettingsDialog
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private val CyberDark = Color(0xFF12141C)
private val NeonCyan = Color(0xFF00E5FF)

private val NeonCrimson = Color(0xFFFF0055)
private val CardBorder = Color(0xFF1B2A4A)

// 45-Degree Chamfered Corner Cyber Polygon Shape
val CyberChamferShape = GenericShape { size, _ ->
    val cut = 16f
    moveTo(cut, 0f)
    lineTo(size.width - cut, 0f)
    lineTo(size.width, cut)
    lineTo(size.width, size.height - cut)
    lineTo(size.width - cut, size.height)
    lineTo(cut, size.height)
    lineTo(0f, size.height - cut)
    lineTo(0f, cut)
    close()
}

@Composable
fun PauseDialog(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onQuit: () -> Unit,
    agentCallsign: String = "AGENT_001"
) {
    var showSettingsDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onResume,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CyberDark,
            border = BorderStroke(2.dp, NeonCyan)
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "PAUSED",
                    color = NeonCyan,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                )
                Spacer(modifier = Modifier.height(32.dp))
                CyberButton("RESUME", NeonCyan, {
                    SfxManager.playSfx(SfxType.BUTTON_CLICK)
                    onResume()
                })
                Spacer(modifier = Modifier.height(16.dp))
                CyberButton("SETTINGS", Color.White, {
                    SfxManager.playSfx(SfxType.BUTTON_CLICK)
                    showSettingsDialog = true
                })
                Spacer(modifier = Modifier.height(16.dp))
                CyberButton("RESTART", Color.White, {
                    SfxManager.playSfx(SfxType.BUTTON_CLICK)
                    onRestart()
                })
                Spacer(modifier = Modifier.height(16.dp))
                CyberButton("QUIT", Color.Red, {
                    SfxManager.playSfx(SfxType.BUTTON_CLICK)
                    onQuit()
                })
            }
        }

        if (showSettingsDialog) {
            SettingsDialog(
                settingsManager = SettingsManager.getInstance(context),
                agentCallsign = agentCallsign,
                onDismiss = { showSettingsDialog = false }
            )
        }
    }
}

@Composable
fun GameOverDialog(
    score: Long,
    bestScore: Long,
    isNewRecord: Boolean,
    onRestart: () -> Unit,
    onExitToHub: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC03060C))
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            // Main Vector Cyber Card Frame
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .wrapContentHeight()
            ) {
                // Vector Canvas: Cyber Borders, Glowing Conduits & Scanlines
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val cut = 24.dp.toPx()

                    val framePath = Path().apply {
                        moveTo(cut, 0f)
                        lineTo(w - cut, 0f)
                        lineTo(w, cut)
                        lineTo(w, h - cut)
                        lineTo(w - cut, h)
                        lineTo(cut, h)
                        lineTo(0f, h - cut)
                        lineTo(0f, cut)
                        close()
                    }

                    // 1. Dark Backdrop Fill
                    drawPath(
                        path = framePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF0F1524), Color(0xFF070B12))
                        )
                    )

                    // 2. Glowing Vector Stroke
                    drawPath(
                        path = framePath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                NeonCrimson.copy(alpha = glowAlpha),
                                CardBorder,
                                NeonCyan.copy(alpha = glowAlpha * 0.7f)
                            )
                        ),
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // 3. Tech Corner Accents
                    val cornerLen = 18.dp.toPx()

                    // Top-Left Accent
                    drawLine(NeonCrimson, Offset(0f, cut + cornerLen), Offset(0f, cut), 3.dp.toPx())
                    drawLine(NeonCrimson, Offset(0f, cut), Offset(cut, 0f), 3.dp.toPx())
                    drawLine(NeonCrimson, Offset(cut, 0f), Offset(cut + cornerLen, 0f), 3.dp.toPx())

                    // Bottom-Right Accent
                    drawLine(NeonCyan, Offset(w, h - cut - cornerLen), Offset(w, h - cut), 3.dp.toPx())
                    drawLine(NeonCyan, Offset(w, h - cut), Offset(w - cut, h), 3.dp.toPx())
                    drawLine(NeonCyan, Offset(w - cut, h), Offset(w - cut - cornerLen, h), 3.dp.toPx())
                }

                // Foreground Content Layout (Strict Column Hierarchy)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header Status
                    Text(
                        text = "CRITICAL FAILURE",
                        color = NeonCrimson,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 3.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "MATRIX LOCKED",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Dedicated New Record Banner (Placed Above Scores, Never Overlapping)
                    if (isNewRecord) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    brush = Brush.horizontalGradient(
                                        listOf(Color.Transparent, Color(0x3300E5FF), Color.Transparent)
                                    )
                                )
                                .padding(vertical = 6.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "★ NEW ALL-TIME RECORD ★",
                                color = NeonCyan.copy(alpha = glowAlpha),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    // Score Readout Container
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x5503060C), shape = CyberChamferShape)
                            .padding(vertical = 16.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "FINAL SCORE",
                            color = Color(0xFF6B7D99),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )

                        Text(
                            text = String.format("%,d", score),
                            color = NeonCyan,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "PERSONAL BEST: ",
                                color = Color(0xFF8A99AD),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = String.format("%,d", bestScore),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // Primary Action: Reboot Matrix
                    CyberActionButton(
                        text = "REBOOT MATRIX",
                        primaryColor = NeonCyan,
                        isPrimary = true,
                        onClick = {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            onRestart()
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Secondary Action: Abort to Hub
                    CyberActionButton(
                        text = "ABORT TO HUB",
                        primaryColor = Color(0xFF8A99AD),
                        isPrimary = false,
                        onClick = {
                            SfxManager.playBackAction()
                            onExitToHub()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CyberActionButton(
    text: String,
    primaryColor: Color,
    isPrimary: Boolean,
    outlineBrush: Brush? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cyberBtnScale"
    )
    val haptics = LocalHapticFeedback.current
    val primaryFillTop = Color(
        red = (primaryColor.red * 0.78f).coerceIn(0f, 1f),
        green = (primaryColor.green * 0.78f).coerceIn(0f, 1f),
        blue = (primaryColor.blue * 0.78f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val primaryTextColor = if (primaryColor.luminance() > 0.45f) Color(0xFF050811) else Color.White

    val ctaSweepTime by if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isPrimary && enabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "ctaSweep")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 100f,
            animationSpec = infiniteRepeatable(
                animation = tween(100_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ctaSweepTime"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val ctaShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(AgslVfxShaders.UI_CTA_SWEEP_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val ctaShaderBrush = remember(ctaShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && ctaShader != null) {
            ShaderBrush(ctaShader)
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .scale(scale)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val cut = 12.dp.toPx()
            val w = size.width
            val h = size.height

            val btnPath = Path().apply {
                moveTo(cut, 0f)
                lineTo(w - cut, 0f)
                lineTo(w, cut)
                lineTo(w, h - cut)
                lineTo(w - cut, h)
                lineTo(cut, h)
                lineTo(0f, h - cut)
                lineTo(0f, cut)
                close()
            }

            if (isPrimary && enabled) {
                drawPath(
                    path = btnPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(primaryFillTop, primaryColor)
                    )
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ctaShader != null &&
                    ctaShaderBrush != null &&
                    w > 4f &&
                    h > 4f
                ) {
                    ctaShader.setFloatUniform("uResolution", w, h)
                    ctaShader.setFloatUniform("uTime", ctaSweepTime)
                    ctaShader.setFloatUniform(
                        "uPrimaryColor",
                        primaryColor.red,
                        primaryColor.green,
                        primaryColor.blue,
                        1f
                    )
                    clipPath(btnPath) {
                        drawRect(brush = ctaShaderBrush)
                    }
                }
                drawPath(
                    path = btnPath,
                    color = primaryColor,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                // Crisp inner chamfer specular corner ticks
                val tick = 4.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(cut, tick),
                    end = Offset(w - cut, tick),
                    strokeWidth = 1.dp.toPx()
                )
            } else {
                drawPath(
                    path = btnPath,
                    color = if (enabled) Color(0x33101624) else Color(0x220A0F1A)
                )
                if (outlineBrush != null && enabled) {
                    drawPath(
                        path = btnPath,
                        brush = outlineBrush,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                } else {
                    drawPath(
                        path = btnPath,
                        color = Color(0xFF26354D),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = when {
                    !enabled -> Color(0xFF5C8599)
                    isPrimary -> primaryTextColor
                    else -> primaryColor
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                fontFamily = OrbitronFontFamily,
                letterSpacing = 1.2.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.Gray, fontSize = 14.sp)
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun CyberButton(text: String, color: Color, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        border = BorderStroke(1.dp, color),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color)
    ) {
        Text(text, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
    }
}

enum class TacticalMicroTooltipType {
    PULSE_NODE,
    PHASE_RESERVE
}

@Composable
fun TacticalMechanicMicroTooltip(
    type: TacticalMicroTooltipType,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(type) {
        delay(5500.milliseconds)
        onDismiss()
    }

    val accentColor = when (type) {
        TacticalMicroTooltipType.PULSE_NODE -> Color(0xFF00E5FF)
        TacticalMicroTooltipType.PHASE_RESERVE -> Color(0xFFEA80FC)
    }
    val title = when (type) {
        TacticalMicroTooltipType.PULSE_NODE -> "PULSE NODE ARMED"
        TacticalMicroTooltipType.PHASE_RESERVE -> "PHASE RESERVE UNLOCKED"
    }
    val body = when (type) {
        TacticalMicroTooltipType.PULSE_NODE -> "Cross-clear a Row + Col to arm nodes. Place a block & clear through it for a 3x3 Blast."
        TacticalMicroTooltipType.PHASE_RESERVE -> "Drag a piece into HOLD or tap HOLD to swap later at 3x+ streak."
    }

    Row(
        modifier = modifier
            .widthIn(max = 330.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xF207101E))
            .border(1.2.dp, accentColor.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
            .clickable { onDismiss() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = accentColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = body,
                color = Color(0xFFE2ECF8),
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(accentColor.copy(alpha = 0.2f))
                .border(0.8.dp, accentColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "GOT IT",
                color = Color.White,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
