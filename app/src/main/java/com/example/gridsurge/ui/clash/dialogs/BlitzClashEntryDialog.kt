package com.example.gridsurge.ui.clash.dialogs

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.R
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private val ClashCrimson = Color(0xFFFF1744)
private val ClashCyan = Color(0xFF00E5FF)
private val ClashGold = Color(0xFFFFD600)
private val ClashOrange = Color(0xFFFF6D00)
private val ClashBackdrop = Color(0xF203060C)

@Composable
fun BlitzClashEntryDialog(
    ratingMmr: Int,
    wins: Int,
    losses: Int,
    bestScore: Long,
    onEnterMatchmaking: () -> Unit,
    onChallengeFriend: (() -> Unit)? = null,
    onViewLeaderboard: () -> Unit,
    onDismiss: () -> Unit
) {
    val rankInfo = remember(ratingMmr) { ClashRankCalculator.getRankInfo(ratingMmr) }
    val totalDuels = wins + losses
    val winRate = if (totalDuels > 0) ((wins.toFloat() / totalDuels.toFloat()) * 100f).toInt() else 0

    val (nextTierName, nextTierMmr) = remember(ratingMmr) {
        val clean = ratingMmr.coerceAtLeast(500)
        when {
            clean >= 2300 -> null to 2300
            clean >= 2000 -> "APEX SOVEREIGN" to 2300
            clean >= 1700 -> "DIAMOND" to 2000
            clean >= 1400 -> "PLATINUM" to 1700
            clean >= 1100 -> "GOLD" to 1400
            else -> "SILVER" to 1100
        }
    }
    val mmrProgress = remember(ratingMmr, rankInfo, nextTierMmr) {
        if (nextTierName == null) 1f
        else ((ratingMmr.coerceAtLeast(500) - rankInfo.minMmr).toFloat() / (nextTierMmr - rankInfo.minMmr).coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "clashBriefingLoop")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clashBriefPulse"
    )
    val animCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "clashDiagramsCycle"
    )
    val nebulaTimeSec by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 62.8318f,
        animationSpec = infiniteRepeatable(
            animation = tween(13000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "clashNebulaTime"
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
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ClashBackdrop)
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 460.dp)
                    .fillMaxHeight(0.92f)
            ) {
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
                            colors = listOf(Color(0xFF170812), Color(0xFF050814))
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
                        nebulaShader.setFloatUniform("uPrimaryColor", ClashCrimson.red, ClashCrimson.green, ClashCrimson.blue)
                        nebulaShader.setFloatUniform("uSecondaryColor", ClashCyan.red, ClashCyan.green, ClashCyan.blue)
                        clipPath(framePath) {
                            drawRect(brush = nebulaBrush)
                        }
                    }

                    drawPath(
                        path = framePath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                ClashCrimson.copy(alpha = pulseAlpha),
                                ClashCyan.copy(alpha = 0.72f),
                                ClashCrimson.copy(alpha = pulseAlpha)
                            )
                        ),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Header Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1V1 LIVE ARENA // COMBAT MANUAL",
                                color = ClashCrimson,
                                fontSize = 9.5.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                            Text(
                                text = "BLITZ CLASH BRIEFING",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x26101B2D))
                                .border(1.dp, Color(0xFF283C5A), RoundedCornerShape(6.dp))
                                .clickable { onDismiss() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                color = Color(0xFF9EB4CC),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Operative Rank Standing Card with Promotion Bar
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x9908101E))
                            .border(1.dp, ClashCrimson.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = rankInfo.badgeCrestResId),
                                    contentDescription = rankInfo.tierTitle,
                                    modifier = Modifier.size(30.dp)
                                )
                                Column {
                                    Text(
                                        text = "${rankInfo.tierTitle} // $ratingMmr MMR",
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontFamily = OrbitronFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "RECORD: ${wins}W-${losses}L ($winRate%)",
                                        color = Color(0xFF90A4AE),
                                        fontSize = 9.sp,
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "APEX DUEL",
                                    color = Color(0xFF7D95AA),
                                    fontSize = 8.sp,
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = String.format(Locale.US, "%,d", bestScore),
                                    color = ClashGold,
                                    fontSize = 12.5.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFF132036))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(mmrProgress)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Brush.horizontalGradient(listOf(ClashCrimson, ClashCyan)))
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (nextTierName != null) "NEXT TIER: $nextTierName" else "APEX TIER ACHIEVED",
                                    color = Color(0xFF8CA8C0),
                                    fontSize = 8.sp,
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (nextTierName != null) "$ratingMmr / $nextTierMmr MMR" else "$ratingMmr MMR",
                                    color = ClashCyan,
                                    fontSize = 8.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Scrollable Visual Field Manual Cards
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                    ) {
                        ClashVisualRuleCard(
                            badgeTag = "SABOTAGE DEFENSE",
                            title = "STASIS JAMMER // CLEAR ROW OR COL",
                            body = "Triggered by rival 4+ line clears or 5x combos (max 1 active). Clear any Row or Column intersecting it to shatter.",
                            accentColor = ClashCrimson
                        ) {
                            StasisJammerMiniDemo(cycle = animCycle)
                        }

                        ClashVisualRuleCard(
                            badgeTag = "OFFENSE ESCALATION",
                            title = "KINETIC VOLLEYS & JAMMER STRIKES",
                            body = "Clear 2–3 lines to launch shockwave volleys at your rival. Land a 4+ line clear or 5x+ combo to drop a Stasis Jammer.",
                            accentColor = ClashGold
                        ) {
                            AttackVolleyMiniDemo(cycle = animCycle)
                        }

                        ClashVisualRuleCard(
                            badgeTag = "NO INSTANT KO",
                            title = "EMERGENCY GRID FLUSH (-20% TAX)",
                            body = "Out of moves? A 2s Override clears the center 4x4 (plus jammers inside), deals a fresh tray, and deducts 20% score.",
                            accentColor = ClashOrange
                        ) {
                            GridFlushMiniDemo(cycle = animCycle)
                        }

                        ClashVisualRuleCard(
                            badgeTag = "FAIR SEED // 90S",
                            title = "EQUAL DECK & TUG-OF-WAR",
                            body = "Both players deal from the same seed. Cyan edge = Leading; Crimson = Trailing. Highest score at 00:00 wins.",
                            accentColor = ClashCyan
                        ) {
                            TugOfWarMiniDemo(cycle = animCycle)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Compact Arena Stakes & Features Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ArenaStakeChip(
                            label = "VICTORY",
                            value = "+RP • +50 ★",
                            accentColor = ClashGold,
                            modifier = Modifier.weight(1f)
                        )
                        ArenaStakeChip(
                            label = "DEFEAT",
                            value = "+15 ★ BOUNTY",
                            accentColor = Color(0xFF9EB4CC),
                            modifier = Modifier.weight(1f)
                        )
                        ArenaStakeChip(
                            label = "HUD INTEL",
                            value = "RADAR & EMOTES",
                            accentColor = ClashCyan,
                            modifier = Modifier.weight(1.15f)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Action Footer
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CyberActionButton(
                            text = "▶ ENTER MATCHMAKING",
                            primaryColor = ClashCrimson,
                            isPrimary = true,
                            onClick = {
                                SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                                onEnterMatchmaking()
                            }
                        )

                        if (onChallengeFriend != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x551A1604))
                                    .border(1.dp, ClashGold.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onChallengeFriend()
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⚔ CHALLENGE FRIEND (CASUAL 1V1)",
                                    color = ClashGold,
                                    fontSize = 11.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x550B1424))
                                .border(1.dp, ClashCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    onViewLeaderboard()
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "VIEW CLASH STANDINGS",
                                color = ClashCyan,
                                fontSize = 11.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClashVisualRuleCard(
    badgeTag: String,
    title: String,
    body: String,
    accentColor: Color,
    visual: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xB3070D19))
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF070B14))
                .border(1.dp, accentColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            visual()
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = badgeTag,
                color = accentColor,
                fontSize = 7.5.sp,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = body,
                color = Color(0xFFB0C4DE),
                fontSize = 9.5.sp,
                fontFamily = ChakraPetchFontFamily,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun StasisJammerMiniDemo(cycle: Float) {
    // 0.00..0.48: Jammer pulses at center + middle row fills; 0.48..0.78: Laser sweep shatters it; 0.78..1.00: cleared flash
    val jammerVisibleAlpha = when {
        cycle < 0.55f -> 1f
        cycle < 0.70f -> (1f - ((cycle - 0.55f) / 0.15f)).coerceIn(0f, 1f)
        else -> 0f
    }

    Box(modifier = Modifier.fillMaxSize().padding(5.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = size.width / 3f
            val gap = 1.5.dp.toPx()
            for (r in 0..2) {
                for (c in 0..2) {
                    val left = c * cell + gap
                    val top = r * cell + gap
                    val side = cell - gap * 2f
                    val isCenter = (r == 1 && c == 1)
                    val isMiddleFlank = (r == 1 && c != 1)
                    val blockVisible = isMiddleFlank && cycle in 0.18f..0.62f

                    drawRoundRect(
                        color = if (blockVisible) ClashCyan.copy(alpha = 0.85f) else Color(0xFF141F33),
                        topLeft = Offset(left, top),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                    if (isCenter && jammerVisibleAlpha > 0.05f) {
                        drawRoundRect(
                            color = ClashCrimson.copy(alpha = 0.45f * jammerVisibleAlpha),
                            topLeft = Offset(left, top),
                            size = Size(side, side),
                            cornerRadius = CornerRadius(2.dp.toPx()),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                }
            }

            // Sweeping horizontal laser along middle row (r = 1)
            if (cycle in 0.45f..0.78f) {
                val beamProgress = ((cycle - 0.45f) / 0.33f).coerceIn(0f, 1f)
                val rowY = cell * 1.5f
                drawLine(
                    color = ClashGold,
                    start = Offset(0f, rowY),
                    end = Offset(size.width * beamProgress, rowY),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        if (jammerVisibleAlpha > 0.05f) {
            Image(
                painter = painterResource(id = R.drawable.stasis_jammer),
                contentDescription = "Stasis Jammer",
                modifier = Modifier
                    .size(13.dp)
                    .alpha(jammerVisibleAlpha)
            )
        }
    }
}

@Composable
private fun AttackVolleyMiniDemo(cycle: Float) {
    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
        val w = size.width
        val h = size.height

        // Target node reticle at top-right
        val target = Offset(w * 0.78f, h * 0.24f)
        drawCircle(
            color = ClashCrimson.copy(alpha = 0.35f),
            radius = 7.dp.toPx(),
            center = target
        )
        drawCircle(
            color = ClashCrimson,
            radius = 6.dp.toPx(),
            center = target,
            style = Stroke(width = 1.4.dp.toPx())
        )

        // Two rising kinetic beam arcs from bottom-left
        val t1 = ((cycle * 1.4f) % 1f)
        val t2 = (((cycle * 1.4f) + 0.35f) % 1f)
        val startA = Offset(w * 0.16f, h * 0.84f)
        val startB = Offset(w * 0.36f, h * 0.88f)
        val posA = Offset(startA.x + (target.x - startA.x) * t1, startA.y + (target.y - startA.y) * t1)
        val posB = Offset(startB.x + (target.x - startB.x) * t2, startB.y + (target.y - startB.y) * t2)

        drawLine(ClashCyan.copy(alpha = 0.35f), startA, target, strokeWidth = 1.2.dp.toPx())
        drawLine(ClashGold.copy(alpha = 0.35f), startB, target, strokeWidth = 1.2.dp.toPx())
        drawCircle(ClashCyan, radius = 2.8.dp.toPx(), center = posA)
        drawCircle(ClashGold, radius = 2.8.dp.toPx(), center = posB)
    }
}

@Composable
private fun GridFlushMiniDemo(cycle: Float) {
    Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
        val cell = size.width / 4f
        val gap = 1.2.dp.toPx()
        val pulse = 0.5f + 0.5f * sin(cycle * 2f * PI).toFloat()

        for (r in 0..3) {
            for (c in 0..3) {
                val isCenter2x2 = (r in 1..2 && c in 1..2)
                val color = if (isCenter2x2) {
                    ClashOrange.copy(alpha = 0.25f + 0.55f * pulse)
                } else {
                    Color(0xFF1E2D44)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(c * cell + gap, r * cell + gap),
                    size = Size(cell - gap * 2f, cell - gap * 2f),
                    cornerRadius = CornerRadius(1.5.dp.toPx())
                )
            }
        }
        drawRoundRect(
            color = ClashGold.copy(alpha = 0.45f + 0.55f * pulse),
            topLeft = Offset(cell, cell),
            size = Size(cell * 2f, cell * 2f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = 1.3.dp.toPx())
        )
    }
}

@Composable
private fun TugOfWarMiniDemo(cycle: Float) {
    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
        val w = size.width
        val h = size.height
        val barY = h * 0.56f
        val sway = 0.5f + 0.24f * sin(cycle * 2f * PI).toFloat()
        val splitX = w * sway

        // Mirrored Equal-Seed 3-tile mini tray icons above the tug-of-war rail
        val miniSize = 3.5.dp.toPx()
        val miniGap = 1.5.dp.toPx()
        val topY = h * 0.16f
        for (i in 0..2) {
            drawRoundRect(
                color = ClashCyan.copy(alpha = 0.8f),
                topLeft = Offset(w * 0.10f + i * (miniSize + miniGap), topY),
                size = Size(miniSize, miniSize),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
            drawRoundRect(
                color = ClashCrimson.copy(alpha = 0.8f),
                topLeft = Offset(w * 0.90f - (3 - i) * miniSize - (2 - i) * miniGap, topY),
                size = Size(miniSize, miniSize),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
        }

        // Cyan left side (YOU) & Crimson right side (RIVAL)
        drawLine(
            color = ClashCyan,
            start = Offset(2.dp.toPx(), barY),
            end = Offset(splitX, barY),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = ClashCrimson,
            start = Offset(splitX, barY),
            end = Offset(w - 2.dp.toPx(), barY),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(splitX, barY))
        drawCircle(ClashGold, radius = 2.dp.toPx(), center = Offset(splitX, barY))
    }
}

@Composable
private fun ArenaStakeChip(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x9908101E))
            .border(0.8.dp, accentColor.copy(alpha = 0.40f), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = Color(0xFF7D95AA),
            fontSize = 7.5.sp,
            fontFamily = ChakraPetchFontFamily,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            color = accentColor,
            fontSize = 8.5.sp,
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
