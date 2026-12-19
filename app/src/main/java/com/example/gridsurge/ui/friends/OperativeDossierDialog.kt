package com.example.gridsurge.ui.friends

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.model.CasualDuelRuleset
import com.example.gridsurge.friends.model.HeadToHeadSummary
import com.example.gridsurge.friends.model.PresenceActivityStatus
import com.example.gridsurge.friends.model.TacticalPingType
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.clash.network.ClashProfileDto
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.meta.ThemeCatalog
import com.example.gridsurge.theme.ThemeNormalizer
import com.example.gridsurge.ui.clash.components.FeatSigilIcon
import com.example.gridsurge.ui.clash.components.OperatorFeatBadge
import com.example.gridsurge.ui.dialogs.CyberAvatarRegistry
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily

private val DossierCyan = Color(0xFF00E5FF)
private val DossierGold = Color(0xFFFFD600)
private val DossierEmerald = Color(0xFF00E676)
private val DossierCrimson = Color(0xFFFF1744)

@Composable
fun OperativeDossierDialog(
    profile: ClashProfileDto,
    isFriend: Boolean,
    isRequestPending: Boolean = false,
    h2hSummary: HeadToHeadSummary? = null,
    myUserId: String,
    myClassicBest: Long,
    myBlitzBest: Long,
    myGlitchBest: Long,
    myClashBest: Long,
    canSendSparkToday: Boolean = false,
    onDuel: (() -> Unit)? = null,
    onSendSpark: (() -> Unit)? = null,
    onSendPing: ((TacticalPingType) -> Unit)? = null,
    onAddFriend: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val avatarPreset = remember(profile.avatarId) {
        CyberAvatarRegistry.getPresetById(profile.avatarId)
    }
    val rankInfo = remember(profile.ratingMmr) {
        ClashRankCalculator.getRankInfo(profile.ratingMmr)
    }
    val normalizedSkinKey = remember(profile.equippedSkinId) {
        ThemeNormalizer.normalize(profile.equippedSkinId)
    }
    val themeBundle = remember(normalizedSkinKey) {
        ThemeCatalog.THEMES.firstOrNull { it.id == normalizedSkinKey } ?: ThemeCatalog.THEMES.first()
    }
    val presenceStatus = remember(profile.lastSeenMs, profile.activityStatus) {
        FriendsRepository.resolvePresenceStatus(profile.lastSeenMs, profile.activityStatus)
    }
    val badges = remember(profile.equippedBadges) {
        profile.equippedBadges.mapNotNull { OperatorFeatBadge.fromId(it) }.distinct().take(3)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "dossierAnim")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dossierPulse"
    )
    val skinScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "skinScale"
    )
    val nebulaTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(tween(15000, easing = LinearEasing), RepeatMode.Restart),
        label = "dossierNebula"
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

    val skinPrimary = Color(themeBundle.primaryAccent)
    val skinSecondary = Color(themeBundle.secondaryAccent)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEE03060C))
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 460.dp)
                    .fillMaxHeight(0.88f)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val cut = 18.dp.toPx()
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
                        brush = Brush.verticalGradient(listOf(Color(0xFF0A1626), Color(0xFF050812)))
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        nebulaShader != null &&
                        nebulaBrush != null &&
                        w > 1f &&
                        h > 1f
                    ) {
                        nebulaShader.setFloatUniform("uResolution", w, h)
                        nebulaShader.setFloatUniform("uTime", nebulaTimeSec)
                        nebulaShader.setFloatUniform("uPrimaryColor", skinPrimary.red, skinPrimary.green, skinPrimary.blue)
                        nebulaShader.setFloatUniform("uSecondaryColor", DossierGold.red, DossierGold.green, DossierGold.blue)
                        clipPath(framePath) {
                            drawRect(brush = nebulaBrush)
                        }
                    }
                    drawPath(
                        path = framePath,
                        brush = Brush.linearGradient(listOf(DossierCyan.copy(alpha = pulse), skinPrimary, DossierGold)),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "OPERATIVE DOSSIER // RECON",
                                color = DossierGold,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = profile.callsign.ifBlank { "OPERATIVE" },
                                color = Color.White,
                                fontSize = 20.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x660E182B))
                                .border(1.dp, Color(0xFF284266), RoundedCornerShape(8.dp))
                                .clickable {
                                    SfxManager.playBackAction()
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = Color(0xFFA9BDD8), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Identity + Rank + Live Presence Card
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x990B1424))
                                .border(1.dp, DossierCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = avatarPreset.iconRes),
                                contentDescription = profile.callsign,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, skinPrimary, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = rankInfo.badgeCrestResId),
                                        contentDescription = rankInfo.tierTitle,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "${rankInfo.tierTitle} • ${profile.ratingMmr} MMR",
                                        color = DossierCyan,
                                        fontSize = 11.sp,
                                        fontFamily = OrbitronFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${profile.terminalId.ifBlank { "#GS" }} • ${profile.activeTitle.ifBlank { "GRID INITIATE" }}",
                                    color = Color(0xFF9AB4D1),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                PresenceBadgePill(status = presenceStatus)
                            }
                            if (badges.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    badges.forEach { badge ->
                                        FeatSigilIcon(badge = badge, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                        }

                        // Live Equipped Block Skin Preview
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(skinSecondary.copy(alpha = 0.25f), Color(0x990A1220))
                                    )
                                )
                                .border(1.dp, skinPrimary.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "EQUIPPED ARMORY SKIN",
                                    color = Color(0xFF8AA5C4),
                                    fontSize = 8.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = themeBundle.name.uppercase(),
                                    color = skinPrimary,
                                    fontSize = 14.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "RARITY: ${themeBundle.rarity.name}",
                                    color = DossierGold,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            // Animated 2x2 L-cluster skin showcase
                            Column(
                                modifier = Modifier
                                    .scale(skinScale)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xAA060B14))
                                    .border(1.dp, skinPrimary.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Image(
                                        painter = painterResource(id = themeBundle.blockSkinRes),
                                        contentDescription = themeBundle.name,
                                        modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    Spacer(modifier = Modifier.size(20.dp))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Image(
                                        painter = painterResource(id = themeBundle.blockSkinRes),
                                        contentDescription = themeBundle.name,
                                        modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    Image(
                                        painter = painterResource(id = themeBundle.blockSkinRes),
                                        contentDescription = themeBundle.name,
                                        modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                        }

                        // Score Comparison Matrix
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x8808101C))
                                .border(1.dp, Color(0xFF1E3250), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "TACTICAL RECORD COMPARISON (THEIRS VS YOURS)",
                                color = DossierCyan,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black
                            )
                            DossierCompareRow("CLASSIC SURGE", profile.highScore.toLong(), myClassicBest)
                            DossierCompareRow("TIME BLITZ", profile.blitzHighScore, myBlitzBest)
                            DossierCompareRow("DAILY GLITCH", profile.glitchBestScore, myGlitchBest)
                            DossierCompareRow("BLITZ CLASH", profile.bestClashHighScore, myClashBest)
                        }

                        // Head-to-Head Ledger
                        if (h2hSummary != null && (h2hSummary.wins + h2hSummary.losses) > 0) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x880D1628))
                                    .border(1.dp, DossierGold.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "HEAD-TO-HEAD DUEL RECORD",
                                        color = DossierGold,
                                        fontSize = 9.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        text = "${h2hSummary.wins}W - ${h2hSummary.losses}L" +
                                            if (h2hSummary.currentWinStreak >= 2) " • ${h2hSummary.currentWinStreak}🔥" else "",
                                        color = if (h2hSummary.wins >= h2hSummary.losses) DossierEmerald else DossierCrimson,
                                        fontSize = 11.sp,
                                        fontFamily = OrbitronFontFamily,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                h2hSummary.recentMatches.take(3).forEach { match ->
                                    val iWon = match.winnerId == myUserId
                                    val myPts = if (match.playerAId == myUserId) match.playerAScore else match.playerBScore
                                    val theirPts = if (match.playerAId == myUserId) match.playerBScore else match.playerAScore
                                    val modeTag = CasualDuelRuleset.fromWire(match.ruleset).shortBadge
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${if (iWon) "WIN" else "LOSS"} [$modeTag]",
                                            color = if (iWon) DossierEmerald else Color(0xFFFF8A9D),
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${FriendsRepository.formatCompactScore(myPts)} vs ${FriendsRepository.formatCompactScore(theirPts)}",
                                            color = Color(0xFFA9C0DA),
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }

                        // Quick Tactical Pings (Friends only)
                        if (isFriend && onSendPing != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x66091322))
                                    .border(1.dp, Color(0xFF1E3250), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "SEND TACTICAL PING",
                                    color = Color(0xFF8AA5C4),
                                    fontSize = 8.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        TacticalPingType.UP_FOR_DUEL,
                                        TacticalPingType.BEAT_MY_GLITCH,
                                        TacticalPingType.GG
                                    ).forEach { ping ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0x3300E5FF))
                                                .border(1.dp, DossierCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                                .clickable {
                                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                                    onSendPing(ping)
                                                }
                                                .padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${ping.icon} ${ping.label.substringBefore("!")}",
                                                color = DossierCyan,
                                                fontSize = 8.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Bottom Action Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isFriend && onDuel != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DossierCyan.copy(alpha = 0.22f))
                                    .border(1.dp, DossierCyan, RoundedCornerShape(8.dp))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                                        onDuel()
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⚔ DUEL FRIEND",
                                    color = DossierCyan,
                                    fontSize = 11.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        } else if (!isFriend && !isRequestPending && onAddFriend != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DossierEmerald.copy(alpha = 0.22f))
                                    .border(1.dp, DossierEmerald, RoundedCornerShape(8.dp))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onAddFriend()
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+ ADD TO SQUAD",
                                    color = DossierEmerald,
                                    fontSize = 11.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        } else if (isRequestPending) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x33FFD600))
                                    .border(1.dp, DossierGold, RoundedCornerShape(8.dp))
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "REQUEST PENDING",
                                    color = DossierGold,
                                    fontSize = 10.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (isFriend && onSendSpark != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (canSendSparkToday) Color(0x33FFD600) else Color(0x22334455))
                                    .border(
                                        1.dp,
                                        if (canSendSparkToday) DossierGold else Color(0xFF334455),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = canSendSparkToday) {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onSendSpark()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (canSendSparkToday) "★ SPARK" else "✓ SENT",
                                    color = if (canSendSparkToday) DossierGold else Color(0xFF6B84A3),
                                    fontSize = 10.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PresenceBadgePill(status: PresenceActivityStatus) {
    val (dotColor, bgColor) = when (status) {
        PresenceActivityStatus.IN_HUB -> DossierEmerald to Color(0x2600E676)
        PresenceActivityStatus.IN_CLASH -> Color(0xFFFF6D00) to Color(0x26FF6D00)
        PresenceActivityStatus.IN_DAILY_GLITCH -> DossierGold to Color(0x26FFD600)
        PresenceActivityStatus.IN_MATCH -> DossierCyan to Color(0x2600E5FF)
        PresenceActivityStatus.OFFLINE -> Color(0xFF5D728C) to Color(0x222A3A4F)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(0.7.dp, dotColor.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = status.label,
            color = dotColor,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun DossierCompareRow(
    modeLabel: String,
    theirScore: Long,
    myScore: Long
) {
    val delta = theirScore - myScore
    val (deltaText, deltaColor) = when {
        theirScore == 0L && myScore == 0L -> "—" to Color(0xFF6B84A3)
        delta > 0L -> "+${FriendsRepository.formatCompactScore(delta)} AHEAD" to DossierCrimson
        delta < 0L -> "+${FriendsRepository.formatCompactScore(-delta)} YOU LEAD" to DossierEmerald
        else -> "TIED" to DossierGold
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = modeLabel,
            color = Color(0xFF9EB5CF),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1.1f)
        )
        Text(
            text = FriendsRepository.formatCompactScore(theirScore),
            color = Color.White,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Black,
            modifier = Modifier.weight(0.8f)
        )
        Text(
            text = deltaText,
            color = deltaColor,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}
