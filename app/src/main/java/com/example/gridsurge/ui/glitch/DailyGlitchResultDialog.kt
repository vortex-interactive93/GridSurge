package com.example.gridsurge.ui.glitch

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.glitch.model.DailyGlitchDebriefState
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.modifiers.agslHoloSurface
import com.example.gridsurge.ui.modifiers.cyberBorderGlow
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale

@Composable
fun DailyGlitchResultDialog(
    debrief: DailyGlitchDebriefState,
    bestTurnLabel: String? = null,
    onViewBestTurn: (() -> Unit)? = null,
    onViewLeaderboard: () -> Unit,
    onReturnToHub: () -> Unit
) {
    val accentColor = if (debrief.isContainmentComplete) Color(0xFF00FF66) else Color(0xFFFF0055)
    val secondaryAccent = if (debrief.isContainmentComplete) Color(0xFF00E5FF) else Color(0xFFEA80FC)

    val infiniteTransition = rememberInfiniteTransition(label = "debriefFx")
    val sheenProgress by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheen"
    )
    val nebulaTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "debriefNebulaTime"
    )
    val nebulaShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CyberSkinShaders.GLITCH_MODAL_NEBULA_AGSL) }.getOrNull()
        } else null
    }
    val nebulaBrush = remember(nebulaShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && nebulaShader != null) {
            ShaderBrush(nebulaShader)
        } else null
    }

    Dialog(
        onDismissRequest = onReturnToHub,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF203060C))
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .widthIn(max = 440.dp)
                    .cyberBorderGlow(
                        colors = listOf(accentColor, secondaryAccent),
                        cornerRadius = 16.dp
                    )
                    .clip(CyberChamferShape)
                    .background(Color(0xFF070D18))
                    .agslHoloSurface(accentColor)
                    .border(1.5.dp, accentColor, CyberChamferShape)
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && nebulaShader != null && nebulaBrush != null) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        if (size.width > 1f && size.height > 1f) {
                            nebulaShader.setFloatUniform("uResolution", size.width, size.height)
                            nebulaShader.setFloatUniform("uTime", nebulaTimeSec)
                            nebulaShader.setFloatUniform("uPrimaryColor", accentColor.red, accentColor.green, accentColor.blue)
                            nebulaShader.setFloatUniform("uSecondaryColor", secondaryAccent.red, secondaryAccent.green, secondaryAccent.blue)
                            drawRect(brush = nebulaBrush)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header Tag
                    Text(
                        text = if (debrief.isContainmentComplete) "ANOMALY PROTOCOL // SECURED" else "ANOMALY PROTOCOL // BREACH DEBRIEF",
                        color = accentColor,
                        fontSize = 10.sp,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )

                    Text(
                        text = if (debrief.isContainmentComplete) "CONTAINMENT COMPLETE" else "CONTAINMENT BREACHED",
                        color = if (debrief.isContainmentComplete) Color.White else Color(0xFFFF80AB),
                        fontSize = 16.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Standing Badge Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC0D1626))
                            .border(1.dp, Color(0xFF1E2F4A), RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isSyncing = debrief.globalRank == null && debrief.percentileTier == "SYNCING..."
                        Column(modifier = Modifier.weight(0.40f)) {
                            Text(
                                text = "GLOBAL STANDING",
                                color = Color(0xFF7E8B9B),
                                fontSize = 8.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    debrief.globalRank != null -> "#${debrief.globalRank}"
                                    isSyncing -> "SYNCING..."
                                    else -> "LOGGED"
                                },
                                color = if (isSyncing) Color(0xFF00E5FF) else Color(0xFFFFD600),
                                fontSize = if (debrief.globalRank != null) 20.sp else 13.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                        }

                        Column(
                            modifier = Modifier.weight(0.60f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "BRACKET TIER",
                                color = Color(0xFF7E8B9B),
                                fontSize = 8.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = debrief.percentileTier,
                                color = Color(0xFF00E5FF),
                                fontSize = 12.5.sp,
                                lineHeight = 15.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.End,
                                maxLines = 2
                            )
                        }
                    }

                    // Metrics Matrix
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricCard(
                            label = "FINAL SCORE",
                            value = String.format(Locale.US, "%,d", debrief.finalScore),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = "CATALYSTS PURGED",
                            value = "${debrief.catalystsPurged}",
                            color = Color(0xFF00FF66),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Containment Purity Bonus Strip
                    if (debrief.purityBonusPoints > 0L) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF071A12))
                                .border(0.8.dp, Color(0xFF00FF66).copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PURITY BONUS (${debrief.finalPurityPercent}%):",
                                color = Color(0xFF9BE7B8),
                                fontSize = 9.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "+${String.format(Locale.US, "%,d", debrief.purityBonusPoints)} PTS",
                                color = Color(0xFF00FF66),
                                fontSize = 12.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    // Star Bounty Reward Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0A121F))
                            .border(0.8.dp, Color(0xFF1C2C45), RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SECTOR BOUNTY AWARD:",
                            color = Color(0xFF8FA3BF),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "+${debrief.starsAwarded} ★",
                            color = Color(0xFFFFD600),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Primary Action: View Leaderboard
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF00FF66), Color(0xFF00C853))
                                )
                            )
                            .clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                onViewLeaderboard()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val w = size.width
                            val h = size.height
                            val sheenX = w * sheenProgress
                            val sheenWidth = w * 0.35f

                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                                    start = Offset(sheenX, 0f),
                                    end = Offset(sheenX + sheenWidth, h)
                                ),
                                size = Size(w, h)
                            )
                        }

                        Text(
                            text = "VIEW 24H LEADERBOARD",
                            color = Color(0xFF03070E),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp
                        )
                    }

                    if (onViewBestTurn != null) {
                        CyberActionButton(
                            text = bestTurnLabel ?: "REPLAY BEST TURN (x1)",
                            primaryColor = Color(0xFFFFD700),
                            isPrimary = false,
                            outlineBrush = Brush.linearGradient(listOf(Color(0xFFFFD700), Color(0xFFFF6D00))),
                            onClick = {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                onViewBestTurn()
                            }
                        )
                    }

                    // Secondary Action: Return to Hub
                    CyberActionButton(
                        text = "RETURN TO COMMAND HUB",
                        primaryColor = Color(0xFF8A99AD),
                        isPrimary = false,
                        onClick = {
                            SfxManager.playBackAction()
                            onReturnToHub()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    color: Color = Color.White,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x990A111E))
            .border(0.8.dp, Color(0xFF172436), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column {
            Text(
                text = label,
                color = Color(0xFF556980),
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = value,
                color = color,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black
            )
        }
    }
}
