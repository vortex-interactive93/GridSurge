package com.example.gridsurge.ui.dialogs

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.R
import com.example.gridsurge.analytics.GridSurgeAnalytics
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.friends.model.TacticalPingType
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.replay.MatchReplayData
import com.example.gridsurge.game.share.CyberShareCardGenerator
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.clash.components.OperatorCardData
import com.example.gridsurge.ui.clash.components.OperatorFeatBadge
import com.example.gridsurge.ui.clash.components.OverflowSafeFeatRibbon
import java.util.Locale
import kotlin.math.abs

data class TelemetryMetric(
    val label: String,
    val playerValue: Int,
    val rivalValue: Int,
    val unit: String = "",
    val higherIsBetter: Boolean = true
)

@Composable
fun BlitzClashResultDialog(
    isWinner: Boolean,
    playerScore: Long,
    rivalScore: Long,
    starsEarned: Int,
    ratingDelta: Int,
    maxCombo: Int,
    linesCleared: Int,
    playerCard: OperatorCardData? = null,
    rivalCard: OperatorCardData? = null,
    playerApm: Int = 0,
    rivalApm: Int = 0,
    playerFlushes: Int = 0,
    rivalFlushes: Int = 0,
    rivalLinesCleared: Int = 0,
    rivalMaxCombo: Int = 0,
    endedByForfeit: Boolean = false,
    oldMmr: Int = 1000,
    replayData: MatchReplayData? = null,
    bestTurnLabel: String? = null,
    isCasualDuel: Boolean = false,
    canAddFriend: Boolean = false,
    friendRequestSent: Boolean = false,
    isWaitingCasualRematch: Boolean = false,
    casualRematchWaitSec: Int = 0,
    onCancelCasualRematch: (() -> Unit)? = null,
    onSendPostMatchPing: ((TacticalPingType) -> Unit)? = null,
    sentPostMatchPingCode: String? = null,
    onAddFriend: (() -> Unit)? = null,
    onViewBestTurn: (() -> Unit)? = null,
    onWatchReplay: () -> Unit,
    onRematch: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current

    // Pulsing aura for victory/defeat header
    val infiniteTransition = rememberInfiniteTransition(label = "resultPulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "glow"
    )

    val neonTheme = if (isWinner) Color(0xFF00E5FF) else Color(0xFFFF0055)
    val headerBannerText = when {
        isCasualDuel && isWinner -> "[ CASUAL DUEL // VICTORY ]"
        isCasualDuel -> "[ CASUAL DUEL // DEFEAT ]"
        isWinner -> "[ SECTOR DOMINATED // VICTORY ]"
        else -> "[ CORE OVERCLOCKED // DEFEAT ]"
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.88f))
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .widthIn(max = 440.dp)
                    .wrapContentHeight(),
                shape = CyberChamferShape,
                color = Color(0xFF060A14),
                border = BorderStroke(1.5.dp, neonTheme.copy(alpha = glowAlpha))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Status Banner Header
                        Text(
                            text = headerBannerText,
                            color = neonTheme,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )

                        if (isCasualDuel) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x2600E5FF))
                                    .border(0.8.dp, Color(0xFF00E5FF), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "FRIEND DUEL // UNRANKED",
                                    color = Color(0xFF00E5FF),
                                    fontSize = 8.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        if (endedByForfeit) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x33FF0055))
                                    .border(0.8.dp, Color(0xFFFF0055), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "RIVAL FORFEITED // SIGNAL TERMINATED",
                                    color = Color(0xFFFF0055),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // --- SECTION 1: SPLIT-PODIUM OPERATOR CLASH ---
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A1220))
                                .border(1.dp, Color(0xFF16263B), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Player Podium Card (Left)
                            PodiumOperatorAvatar(
                                callsign = playerCard?.callsign ?: "OPERATOR",
                                isLocalPlayer = true,
                                avatarResId = playerCard?.avatarResId ?: R.drawable.avatar_caucasian_male,
                                rankCrestResId = playerCard?.rankCrestResId ?: R.drawable.ic_rank_crest_gold,
                                score = playerScore,
                                isWinner = isWinner,
                                themeColor = Color(0xFF00E5FF),
                                modifier = Modifier.weight(1f)
                            )

                            // Central Angled Slash Divider
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "//",
                                    color = Color(0xFFFFD600),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            // Rival Podium Card (Right)
                            PodiumOperatorAvatar(
                                callsign = rivalCard?.callsign ?: "RIVAL",
                                isLocalPlayer = false,
                                avatarResId = rivalCard?.avatarResId ?: R.drawable.avatar_asian_female,
                                rankCrestResId = rivalCard?.rankCrestResId ?: R.drawable.ic_rank_crest_silver,
                                score = rivalScore,
                                isWinner = !isWinner,
                                themeColor = Color(0xFFFF0055),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // --- SECTION 2: COMPARATIVE COMBAT TELEMETRY MATRIX ---
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF080D1A),
                            border = BorderStroke(1.dp, Color(0xFF1A2A3F)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "COMBAT TELEMETRY MATRIX",
                                    color = Color(0xFF5C8599),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 1.2.sp,
                                    modifier = Modifier.padding(bottom = 6.dp)
                                )

                                val metrics = listOf(
                                    TelemetryMetric("FINAL SCORE", playerScore.toInt(), rivalScore.toInt(), "PTS"),
                                    TelemetryMetric("LINES CLEARED", linesCleared, rivalLinesCleared, "LINES"),
                                    TelemetryMetric("PEAK OVERDRIVE", maxCombo, rivalMaxCombo, "x"),
                                    TelemetryMetric("PLACEMENT APM", playerApm, rivalApm, "APM"),
                                    TelemetryMetric("GRID FLUSHES", playerFlushes, rivalFlushes, "REBOOTS", higherIsBetter = false)
                                )

                                metrics.forEach { metric ->
                                    TelemetryRow(metric = metric)
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // --- SECTION 3: ACTIVE OPERATOR LOADOUT ---
                        val equippedBadges = playerCard?.equippedBadges ?: emptyList()

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0A1220),
                            border = BorderStroke(1.dp, Color(0xFF18283E)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ACTIVE OPERATOR LOADOUT",
                                        color = Color(0xFF8FA3BF),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "+$starsEarned ★ EARNED",
                                        color = Color(0xFFFFD600),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    equippedBadges.take(3).forEach { badge ->
                                        OverflowSafeFeatRibbon(badge = badge, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // --- SECTION 4: RANK RATING & ANIMATED PROGRESSION BAR ---
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF080E1B),
                            border = BorderStroke(1.dp, Color(0xFF1C2C45)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = playerCard?.rankCrestResId ?: R.drawable.ic_rank_crest_gold),
                                            contentDescription = "Rank Crest",
                                            modifier = Modifier.size(26.dp)
                                        )
                                        Column {
                                            Text(
                                                text = if (isCasualDuel) "MATCH MODE" else "RATING ADJUSTMENT",
                                                color = Color(0xFF8FA3BF),
                                                fontSize = 8.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = when {
                                                    isCasualDuel -> "UNRANKED (0 RP)"
                                                    else -> "${if (ratingDelta >= 0) "+" else ""}$ratingDelta RP"
                                                },
                                                color = when {
                                                    isCasualDuel -> Color(0xFF00E5FF)
                                                    ratingDelta >= 0 -> Color(0xFF00FF66)
                                                    else -> Color(0xFFFF0055)
                                                },
                                                fontSize = 13.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "STARS ACCREDITED",
                                            color = Color(0xFF8FA3BF),
                                            fontSize = 8.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "+$starsEarned ★",
                                            color = Color(0xFFFFD600),
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }

                                if (!isCasualDuel) {
                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Animated Rating Progress Bar
                                    AnimatedRatingBar(ratingDelta = ratingDelta, oldMmr = oldMmr)
                                }
                            }
                        }
                    }

                    // --- SECTION 5: TACTICAL ACTION DOCK ---
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Primary Action: Re-Engage (Ranked) or Casual Rematch (Friend Duel)
                        if (!isCasualDuel) {
                            CyberActionButton(
                                text = "RE-ENGAGE // DUEL AGAIN",
                                primaryColor = neonTheme,
                                isPrimary = true,
                                onClick = {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    onRematch()
                                }
                            )
                        } else if (isWaitingCasualRematch) {
                            CyberActionButton(
                                text = "WAITING (${casualRematchWaitSec}S / 35S) // CANCEL",
                                primaryColor = Color(0xFFFF1744),
                                isPrimary = false,
                                outlineBrush = Brush.linearGradient(listOf(Color(0xFFFFD600), Color(0xFFFF1744))),
                                onClick = {
                                    SfxManager.playBackAction()
                                    onCancelCasualRematch?.invoke()
                                }
                            )
                        } else {
                            CyberActionButton(
                                text = "⚔ REMATCH FRIEND (CASUAL)",
                                primaryColor = Color(0xFFFFD600),
                                isPrimary = true,
                                onClick = {
                                    SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                                    onRematch()
                                }
                            )
                        }

                        if (canAddFriend && onAddFriend != null) {
                            CyberActionButton(
                                text = if (friendRequestSent) "✓ FRIEND REQUEST SENT" else "+ ADD RIVAL TO SQUAD",
                                primaryColor = if (friendRequestSent) Color(0xFF00FF66) else Color(0xFF00E5FF),
                                isPrimary = false,
                                outlineBrush = Brush.linearGradient(
                                    listOf(Color(0xFF00E5FF), if (friendRequestSent) Color(0xFF00FF66) else Color(0xFFFFD600))
                                ),
                                onClick = {
                                    if (!friendRequestSent) {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onAddFriend()
                                    }
                                }
                            )
                        }

                        if (onViewBestTurn != null) {
                            CyberActionButton(
                                text = bestTurnLabel ?: "VIEW BEST TURN (x1 SURGE)",
                                primaryColor = Color(0xFFFFD700),
                                isPrimary = false,
                                outlineBrush = Brush.linearGradient(listOf(Color(0xFFFFD700), Color(0xFFFF6D00))),
                                onClick = {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    onViewBestTurn()
                                }
                            )
                        }

                        if (isCasualDuel && onSendPostMatchPing != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(TacticalPingType.GG, TacticalPingType.ONE_MORE).forEach { pingType ->
                                    val isSent = sentPostMatchPingCode == pingType.code
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSent) Color(0x3300E676) else Color(0x660B1526))
                                            .border(
                                                width = 1.dp,
                                                color = if (isSent) Color(0xFF00E676) else Color(0xFF28466B),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable(enabled = !isSent) {
                                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                                onSendPostMatchPing(pingType)
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (isSent) "✓ PING SENT" else "${pingType.icon} ${pingType.label}",
                                            color = if (isSent) Color(0xFF00E676) else Color(0xFFB5CCE6),
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Secondary Actions: Replay & Share
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                CyberActionButton(
                                    text = "REPLAY",
                                    primaryColor = Color(0xFFEA80FC),
                                    isPrimary = false,
                                    outlineBrush = Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFFEA80FC))),
                                    onClick = {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onWatchReplay()
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                CyberActionButton(
                                    text = "SHARE CARD",
                                    primaryColor = Color(0xFF00E5FF),
                                    isPrimary = false,
                                    outlineBrush = Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFF8A99AD))),
                                    onClick = {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        GridSurgeAnalytics.logShareEvent("CLASH_CARD")
                                        CyberShareCardGenerator.generateAndShareClashCard(
                                            context = context,
                                            playerScore = playerScore,
                                            rivalScore = rivalScore,
                                            maxCombo = maxCombo,
                                            linesCleared = linesCleared,
                                            isVictory = isWinner
                                        )
                                    }
                                )
                            }
                        }

                        // Tertiary Action: Return to Hub
                        CyberActionButton(
                            text = "RETURN TO TERMINAL HUB",
                            primaryColor = Color(0xFF8A99AD),
                            isPrimary = false,
                            onClick = {
                                SfxManager.playBackAction()
                                onExit()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedRatingBar(ratingDelta: Int, oldMmr: Int = 1000) {
    val newMmr = (oldMmr + ratingDelta).coerceAtLeast(500)
    val oldRank = ClashRankCalculator.getRankInfo(oldMmr)
    val newRank = ClashRankCalculator.getRankInfo(newMmr)
    val isPromoted = newRank.minMmr > oldRank.minMmr && ratingDelta > 0

    var isLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        isLoaded = true
    }

    val startRatio = ((oldMmr - oldRank.minMmr).toFloat() / (oldRank.maxMmr - oldRank.minMmr).toFloat()).coerceIn(0.1f, 1.0f)
    val targetRatio = ((newMmr - newRank.minMmr).toFloat() / (newRank.maxMmr - newRank.minMmr).toFloat()).coerceIn(0.05f, 1.0f)

    val progress by animateFloatAsState(
        targetValue = if (isLoaded) targetRatio else startRatio,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "rpProgress"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isPromoted) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFFFD600).copy(alpha = 0.2f))
                    .border(1.dp, Color(0xFFFFD600), RoundedCornerShape(4.dp))
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "★ RANK PROMOTION: ${newRank.tierTitle} ★",
                    color = Color(0xFFFFD600),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF101C2E))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        Brush.horizontalGradient(
                            if (ratingDelta >= 0) listOf(Color(0xFF00E5FF), Color(0xFF00FF66))
                            else listOf(Color(0xFFFF0055), Color(0xFFFF9100))
                        )
                    )
            )
        }
    }
}

@Composable
private fun PodiumOperatorAvatar(
    callsign: String,
    isLocalPlayer: Boolean,
    avatarResId: Int,
    rankCrestResId: Int,
    score: Long,
    isWinner: Boolean,
    themeColor: Color,
    modifier: Modifier = Modifier
) {
    val avatarSize = if (isWinner) 54.dp else 42.dp
    val avatarAlpha = if (isWinner) 1.0f else 0.60f
    val displayCallsign = if (isLocalPlayer) "$callsign (YOU)" else callsign

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Watermark rank crest behind winner
        if (isWinner) {
            Image(
                painter = painterResource(id = rankCrestResId),
                contentDescription = null,
                alpha = 0.12f,
                modifier = Modifier.size(80.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (isWinner) {
                Surface(
                    shape = CutCornerShape(2.dp),
                    color = themeColor.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, themeColor),
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Text(
                        text = "[ VICTOR ]",
                        color = themeColor,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            // Chamfered Avatar Portrait
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(avatarSize)
                    .shadow(
                        elevation = if (isWinner) 12.dp else 2.dp,
                        shape = CutCornerShape(6.dp),
                        ambientColor = themeColor,
                        spotColor = themeColor
                    )
                    .clip(CutCornerShape(6.dp))
                    .background(Color(0xFF0B1424))
                    .border(
                        width = if (isWinner) 2.dp else 1.dp,
                        color = if (isWinner) themeColor else Color(0x668FA3BF),
                        shape = CutCornerShape(6.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = avatarResId),
                    contentDescription = callsign,
                    contentScale = ContentScale.Crop,
                    alpha = avatarAlpha,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = displayCallsign.uppercase(),
                color = if (isLocalPlayer) Color(0xFF00E5FF) else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )

            Text(
                text = String.format(Locale.US, "%,d", score),
                color = if (isWinner) Color.White else Color(0xFF8FA3BF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun TelemetryRow(metric: TelemetryMetric) {
    val delta = metric.playerValue - metric.rivalValue
    val isPlayerWin = if (metric.higherIsBetter) delta > 0 else delta < 0
    val isTie = delta == 0

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .padding(horizontal = 4.dp)
    ) {
        // Metric Name
        Text(
            text = metric.label.uppercase(),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF94A3B8),
            modifier = Modifier.weight(1.3f)
        )

        // Player (You) Value - Always Absolute
        Text(
            text = "${abs(metric.playerValue)} ${metric.unit}".trim(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = Color.White,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f)
        )

        // Comparison Pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(1f)
        ) {
            val (pillColor, pillText) = when {
                isTie -> Color(0xFF64748B) to "TIED"
                isPlayerWin -> Color(0xFF00E5FF) to "+${abs(delta)} ${metric.unit}".trim()
                else -> Color(0xFFFF0055) to "-${abs(delta)} ${metric.unit}".trim()
            }

            Surface(
                shape = CutCornerShape(2.dp),
                color = pillColor.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, pillColor.copy(alpha = 0.7f))
            ) {
                Text(
                    text = pillText,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = pillColor,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        // Rival Value (Always Absolute, Never Negative)
        Text(
            text = "${abs(metric.rivalValue)} ${metric.unit}".trim(),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF94A3B8),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f)
        )
    }
}
