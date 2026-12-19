package com.example.gridsurge.ui.blitz

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.blitz.WeeklyCycleManager
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale

private val NeonPurple = Color(0xFFD500F9)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonGold = Color(0xFFFFD600)
private val DarkModalBackdrop = Color(0xF203060C)
private val CardBackground = Color(0x66080E1A)
private val CardBorder = Color(0xFF1B2A42)

data class TimeBlitzUiState(
    val userPersonalBestScore: Long = 0L,
    val userPersonalBestLines: Int = 0,
    val userRank: Int? = null,
    val leaderboardPreview: List<CloudLeaderboardEntry> = emptyList(),
    val userEntry: CloudLeaderboardEntry? = null,
    val isLoading: Boolean = false
)

@Composable
fun TimeBlitzEntryDialog(
    uiState: TimeBlitzUiState,
    onLaunchMission: () -> Unit,
    onViewFullLeaderboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentWeekKey = remember { WeeklyCycleManager.getCurrentWeekKey() }
    var weeklyCountdownText by remember { mutableStateOf(WeeklyCycleManager.formatDurationDhm(WeeklyCycleManager.getMillisUntilWeeklyReset())) }

    LaunchedEffect(Unit) {
        WeeklyCycleManager.createWeeklyTickerFlow().collect { (_, formatted) ->
            weeklyCountdownText = formatted
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blitzPulse"
    )
    val nebulaTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blitzEntryNebulaTime"
    )
    val nebulaShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CyberSkinShaders.BLITZ_SPEED_NEBULA_AGSL) }.getOrNull()
        } else null
    }
    val nebulaBrush = remember(nebulaShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && nebulaShader != null) {
            ShaderBrush(nebulaShader)
        } else null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkModalBackdrop),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.88f)
            ) {
                // Vector Chamfer Frame Canvas
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val cut = 20.dp.toPx()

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

                    drawPath(
                        path = framePath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF12071B), Color(0xFF05030E))
                        )
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        nebulaShader != null &&
                        nebulaBrush != null &&
                        w > 1f &&
                        h > 1f
                    ) {
                        nebulaShader.setFloatUniform("uResolution", w, h)
                        nebulaShader.setFloatUniform("uTime", nebulaTimeSec)
                        nebulaShader.setFloatUniform("uPrimaryColor", NeonPurple.red, NeonPurple.green, NeonPurple.blue)
                        nebulaShader.setFloatUniform("uSecondaryColor", NeonCyan.red, NeonCyan.green, NeonCyan.blue)
                        clipPath(framePath) {
                            drawRect(brush = nebulaBrush)
                        }
                    }

                    drawPath(
                        path = framePath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                NeonPurple.copy(alpha = pulseAlpha),
                                CardBorder,
                                NeonCyan.copy(alpha = pulseAlpha * 0.8f)
                            )
                        ),
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Corner Tech Accents
                    val cornerLen = 16.dp.toPx()
                    drawLine(NeonPurple, Offset(0f, cut + cornerLen), Offset(0f, cut), 3.dp.toPx())
                    drawLine(NeonPurple, Offset(0f, cut), Offset(cut, 0f), 3.dp.toPx())
                    drawLine(NeonPurple, Offset(cut, 0f), Offset(cut + cornerLen, 0f), 3.dp.toPx())

                    drawLine(NeonGold, Offset(w, h - cut - cornerLen), Offset(w, h - cut), 3.dp.toPx())
                    drawLine(NeonGold, Offset(w, h - cut), Offset(w - cut, h), 3.dp.toPx())
                    drawLine(NeonGold, Offset(w - cut, h), Offset(w - cut - cornerLen, h), 3.dp.toPx())
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 22.dp)
                ) {
                    // Header Section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "WEEKLY CYCLE // $currentWeekKey",
                                color = NeonPurple,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = ChakraPetchFontFamily,
                                letterSpacing = 1.5.sp
                            )
                            Text(
                                text = "TIME BLITZ",
                                color = Color.White,
                                fontSize = 23.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "PAYOUT IN",
                                color = Color(0xFF7E8B9B),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = ChakraPetchFontFamily
                            )
                            Text(
                                text = weeklyCountdownText,
                                color = NeonGold.copy(alpha = pulseAlpha),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = OrbitronFontFamily
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "HIGH-VELOCITY TIME TRIAL • APEX SPEED CLEARS",
                        color = Color(0xFF8FA3BF),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Personal Best & Weekly Bounty Status Card
                    TimeBlitzStatusCard(
                        score = uiState.userPersonalBestScore,
                        userRank = uiState.userRank
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Tiered Rewards Preview Strip
                    TimeBlitzRewardsPreviewStrip()

                    Spacer(modifier = Modifier.height(14.dp))

                    // Leaderboard Preview Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SECTOR LEADERBOARD",
                            color = Color(0xFF7E8B9B),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = "TOP 100 UPLINK",
                            color = NeonPurple,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                onViewFullLeaderboard()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Leaderboard Rows
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(CardBackground, CyberChamferShape)
                            .border(1.dp, CardBorder, CyberChamferShape)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.leaderboardPreview.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (uiState.isLoading) "LOADING UPLINK DATA..." else "BE THE FIRST TO LOG A TIME BLITZ RUN",
                                        color = Color(0xFF8FA3BF),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }
                        } else {
                            items(uiState.leaderboardPreview) { entry ->
                                CloudLeaderboardRowItem(entry = entry)
                            }

                            if (uiState.userEntry != null && uiState.leaderboardPreview.none { it.isCurrentUser }) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = "• • •", color = Color(0xFF475569), fontSize = 12.sp)
                                    }
                                    CloudLeaderboardRowItem(entry = uiState.userEntry)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action Controls
                    CyberActionButton(
                        text = "ENGAGE TIME BLITZ",
                        primaryColor = NeonPurple,
                        isPrimary = true,
                        onClick = {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            onLaunchMission()
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberActionButton(
                        text = "RETURN TO HUB",
                        primaryColor = Color(0xFF8A99AD),
                        isPrimary = false,
                        onClick = {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeBlitzStatusCard(
    score: Long,
    userRank: Int?
) {
    val projectedBountyText = when {
        userRank == null || userRank <= 0 -> "WEEKLY RANKED CYCLE // AUTO-PAYOUT AT RESET"
        userRank == 1 -> "PROJECTED: 500 ★ + APEX SOVEREIGN"
        userRank <= 5 -> "PROJECTED: 300 ★ + DIAMOND"
        userRank <= 20 -> "PROJECTED: 150 ★ + PLATINUM"
        else -> "WEEKLY RANKED CYCLE // AUTO-PAYOUT AT RESET"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.horizontalGradient(
                    listOf(NeonPurple.copy(alpha = 0.20f), Color(0x10000000))
                ),
                shape = CyberChamferShape
            )
            .border(1.dp, NeonPurple.copy(alpha = 0.55f), CyberChamferShape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TIME TRIAL PROTOCOL ACTIVE",
                    color = NeonPurple,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (score > 0L) "Personal Best: ${String.format(Locale.US, "%,d", score)} PTS" else "No score logged yet for Time Blitz",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = projectedBountyText,
                    color = Color(0xFF00FF66),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (userRank != null && userRank > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "GLOBAL RANK",
                        color = Color(0xFF7E8B9B),
                        fontSize = 8.sp,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "#$userRank",
                        color = NeonGold,
                        fontSize = 18.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "PAYOUT AT RESET",
                        color = Color(0xFF8FA3BF),
                        fontSize = 7.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeBlitzRewardsPreviewStrip() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x44080D18), CyberChamferShape)
            .border(1.dp, CardBorder, CyberChamferShape)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RewardBadge(
            tier = "TOP 1%",
            stars = "500 ★",
            title = "APEX SOVEREIGN",
            color = Color(0xFF00FF66),
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(32.dp)
                .background(CardBorder)
        )
        RewardBadge(
            tier = "TOP 5%",
            stars = "300 ★",
            title = "DIAMOND",
            color = Color(0xFFFFD600),
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(32.dp)
                .background(CardBorder)
        )
        RewardBadge(
            tier = "TOP 20%",
            stars = "150 ★",
            title = "PLATINUM",
            color = Color(0xFF00E5FF),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun RewardBadge(
    tier: String,
    stars: String,
    title: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 2.dp)
    ) {
        Text(
            text = tier,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = stars,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
        Text(
            text = title,
            color = color.copy(alpha = 0.95f),
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.2.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun CloudLeaderboardRowItem(entry: CloudLeaderboardEntry) {
    val rowBackground = if (entry.isCurrentUser) Color(0x33D500F9) else Color(0x1A0F172A)
    val rowBorder = if (entry.isCurrentUser) NeonPurple else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBackground, CyberChamferShape)
            .border(1.dp, rowBorder, CyberChamferShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = String.format(Locale.US, "#%02d", entry.rank),
                color = when (entry.rank) {
                    1 -> Color(0xFFFFD600)
                    2 -> Color(0xFFE0E0E0)
                    3 -> Color(0xFFFF8A65)
                    else -> Color(0xFF7E8B9B)
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = entry.callsign,
                        color = if (entry.isCurrentUser) NeonPurple else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (entry.isCurrentUser) FontWeight.Black else FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    if (entry.verified) {
                        Text("✓", color = Color(0xFF00FF66), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (entry.title.isNotEmpty()) {
                    Text(
                        text = entry.title,
                        color = Color(0xFF5C8599),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
            text = String.format(Locale.US, "%,d", entry.score),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
    }
}
