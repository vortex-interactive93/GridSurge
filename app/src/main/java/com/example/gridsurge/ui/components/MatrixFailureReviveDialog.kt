package com.example.gridsurge.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.core.model.LevelObjectiveFormatter
import com.example.gridsurge.features.adventure.model.ObjectiveType
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.modifiers.cyberBorderGlow
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale

@Composable
fun MatrixFailureReviveDialog(
    finalScore: Long,
    canRevive: Boolean,
    starBalance: Int,
    starReviveCost: Int = 50,
    objectiveType: ObjectiveType = ObjectiveType.INFECTED_PURGE,
    adventureCoreProgress: Pair<Int, Int>? = null, // (neutralized, total)
    failureSubtitle: String? = null,
    isGlitchMode: Boolean = false,
    isNoAdsVip: Boolean = false,
    isOutOfMoves: Boolean = false,
    personalBest: Long = 0L,
    revivesRemaining: Int = 1,
    linesCleared: Int = 0,
    maxCombo: Int = 1,
    elapsedSeconds: Int = 0,
    estimatedStars: Int = 0,
    globalRank: Int? = null,
    isSyncingRank: Boolean = false,
    bestTurnLabel: String? = null,
    onViewBestTurn: (() -> Unit)? = null,
    onDeployEmp: () -> Unit,
    onWatchAdToRevive: () -> Unit = {},
    onReboot: () -> Unit,
    onAbort: () -> Unit
) {
    val accentCrimson = Color(0xFFFF0055)
    val accentCyan = Color(0xFF00E5FF)

    val infiniteTransition = rememberInfiniteTransition(label = "failureDialogNebula")
    val nebulaTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "failureNebulaTime"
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

    val scoreRoll = remember { Animatable(0f) }
    LaunchedEffect(finalScore) {
        scoreRoll.snapTo(0f)
        if (finalScore > 0L) {
            scoreRoll.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing)
            )
        }
    }
    val displayedScore = (finalScore * scoreRoll.value).toLong()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE603060E))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {}
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 440.dp)
                .cyberBorderGlow(
                    colors = listOf(accentCrimson, accentCyan),
                    cornerRadius = 16.dp
                )
                .clip(CyberChamferShape)
                .background(
                    brush = Brush.verticalGradient(listOf(Color(0xF50D1527), Color(0xEE050914))),
                    shape = CyberChamferShape
                )
                .border(1.5.dp, accentCrimson, CyberChamferShape)
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && nebulaShader != null && nebulaBrush != null) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    if (size.width > 1f && size.height > 1f) {
                        nebulaShader.setFloatUniform("uResolution", size.width, size.height)
                        nebulaShader.setFloatUniform("uTime", nebulaTimeSec)
                        nebulaShader.setFloatUniform("uPrimaryColor", accentCrimson.red, accentCrimson.green, accentCrimson.blue)
                        nebulaShader.setFloatUniform("uSecondaryColor", accentCyan.red, accentCyan.green, accentCyan.blue)
                        drawRect(brush = nebulaBrush)
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                Text(
                    text = "CRITICAL FAILURE",
                    color = accentCrimson,
                    fontSize = 11.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Text(
                    text = if (isOutOfMoves) "MOVES EXHAUSTED" else "MATRIX LOCKED",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Black
                )

                if (failureSubtitle != null) {
                    Text(
                        text = failureSubtitle,
                        color = Color(0xFF90A4AE),
                        fontSize = 11.sp,
                        fontFamily = ChakraPetchFontFamily,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (adventureCoreProgress == null && finalScore > 0L) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x66060B18), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0x3300E5FF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%,d", displayedScore),
                            color = Color.White,
                            fontSize = 26.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black
                        )
                        if (personalBest > 0L) {
                            val isNewBest = finalScore >= personalBest
                            val delta = (personalBest - finalScore).coerceAtLeast(0L)
                            val badgeColor = if (isNewBest) Color(0xFFFFD600) else accentCyan
                            val badgeText = when {
                                isNewBest -> "NEW PERSONAL BEST ★"
                                delta <= maxOf(500L, personalBest / 10L) -> "NEAR MISS // ${String.format(Locale.US, "%,d", delta)} PTS TO BEST"
                                else -> "BEST: ${String.format(Locale.US, "%,d", personalBest)}"
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = badgeText,
                                color = badgeColor,
                                fontSize = 10.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val formattedTime = String.format(Locale.US, "%d:%02d", elapsedSeconds / 60, elapsedSeconds % 60)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x55081122), RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0x2600E5FF), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ClassicRunMetricCell(label = "LINES", value = "$linesCleared", valueColor = Color.White)
                        ClassicRunMetricCell(label = "MAX COMBO", value = "x${maxOf(1, maxCombo)}", valueColor = accentCyan)
                        ClassicRunMetricCell(label = "TIME", value = formattedTime, valueColor = Color(0xFFB0C4DE))
                        ClassicRunMetricCell(label = "EST. STARS", value = "+$estimatedStars ★", valueColor = Color(0xFFFFD600))
                    }

                    if (isSyncingRank || globalRank != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x5506101F), RoundedCornerShape(8.dp))
                                .border(
                                    1.dp,
                                    if (isSyncingRank) Color(0x4400E5FF) else Color(0x44FFD600),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "GLOBAL STANDING",
                                color = Color(0xFF8CA8C0),
                                fontSize = 10.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = if (isSyncingRank) "SYNCING..." else "#$globalRank",
                                color = if (isSyncingRank) accentCyan else Color(0xFFFFD600),
                                fontSize = 12.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Adventure Core Progress Indicator
                if (adventureCoreProgress != null) {
                    val (neutralized, total) = adventureCoreProgress
                    val pct = if (total > 0) (neutralized.toFloat() / total) else 0f
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = LevelObjectiveFormatter.formatFailureProgress(objectiveType, neutralized, total).substringBefore(":"),
                                color = Color(0xFF8CA8C0),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "$neutralized / $total (${(pct * 100).toInt()}%)",
                                color = accentCyan,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth().height(6.dp).background(Color(0xFF162238), RoundedCornerShape(3.dp))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(pct).fillMaxHeight().background(accentCyan, RoundedCornerShape(3.dp))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // REVIVE OPTIONS
                if (canRevive && !isGlitchMode) {
                    if (revivesRemaining > 0) {
                        Text(
                            text = "REVIVES REMAINING THIS RUN: $revivesRemaining",
                            color = Color(0xFFFFD600),
                            fontSize = 9.sp,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    TacticalButton(
                        label = if (isNoAdsVip) "VIP EMP REVIVE [NO-ADS ✓]" else "WATCH AD // EMP REVIVE",
                        color = Color(0xFFFFD600),
                        onClick = onWatchAdToRevive
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    TacticalButton(
                        label = "DEPLOY EMP SURGE [$starReviveCost ★]",
                        color = accentCyan,
                        enabled = starBalance >= starReviveCost,
                        onClick = onDeployEmp
                    )
                    Text(
                        text = "VAULT BALANCE: ${String.format(Locale.US, "%,d", starBalance)} ★",
                        color = if (starBalance >= starReviveCost) Color(0xFF8CA8C0) else Color(0xFFFF5252),
                        fontSize = 9.5.sp,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        text = if (adventureCoreProgress != null || isOutOfMoves) "Clears center 4x4 & grants +8 moves to continue" else "Clears center 4x4 matrix to continue",
                        color = Color(0xFF7D95AA),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (bestTurnLabel != null && onViewBestTurn != null) {
                    TacticalButton(
                        label = bestTurnLabel,
                        color = accentCyan,
                        onClick = onViewBestTurn
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (!isGlitchMode) {
                    TacticalButton(
                        label = "REBOOT MATRIX",
                        color = Color(0xFF00FF66),
                        onClick = onReboot
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                }

                TacticalButton(
                    label = "ABORT TO HUB",
                    color = Color(0xFF8CA8C0),
                    onClick = onAbort
                )
            }
        }
    }
}

@Composable
private fun ClassicRunMetricCell(
    label: String,
    value: String,
    valueColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = Color(0xFF7D95AA),
            fontSize = 8.5.sp,
            fontFamily = ChakraPetchFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold
        )
    }
}
