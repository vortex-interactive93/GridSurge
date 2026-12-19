package com.example.gridsurge.ui.friends

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.friends.model.CasualDuelRuleset
import com.example.gridsurge.friends.model.FriendDuelInviteDto
import com.example.gridsurge.friends.model.FriendPingDto
import com.example.gridsurge.friends.model.TacticalPingType
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import kotlinx.coroutines.delay
import java.time.Instant

private val InviteGold = Color(0xFFFFD600)
private val InviteCyan = Color(0xFF00E5FF)
private val InviteEmerald = Color(0xFF00E676)
private val InviteCrimson = Color(0xFFFF1744)

@Composable
fun FloatingDuelInviteBanner(
    invite: FriendDuelInviteDto?,
    isBusy: Boolean,
    onAccept: (FriendDuelInviteDto) -> Unit,
    onDecline: (FriendDuelInviteDto) -> Unit,
    modifier: Modifier = Modifier
) {
    var progressFraction by remember(invite?.id) { mutableFloatStateOf(1f) }

    LaunchedEffect(invite?.id) {
        val active = invite ?: return@LaunchedEffect
        val totalWindowMs = 35_000f
        val parsedCreatedMs = runCatching {
            if (active.createdAt.isNotBlank()) Instant.parse(active.createdAt).toEpochMilli() else 0L
        }.getOrDefault(0L)
        val initialRemainingMs = if (parsedCreatedMs > 0L) {
            val age = (System.currentTimeMillis() - parsedCreatedMs).coerceAtLeast(0L)
            (totalWindowMs - age).coerceIn(1000f, totalWindowMs)
        } else {
            totalWindowMs
        }
        val anchorMonoMs = SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = (SystemClock.elapsedRealtime() - anchorMonoMs).toFloat()
            val remaining = (initialRemainingMs - elapsed).coerceAtLeast(0f)
            progressFraction = (remaining / totalWindowMs).coerceIn(0f, 1f)
            if (remaining <= 0f) break
            delay(80L)
        }
    }

    AnimatedVisibility(
        visible = invite != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        val activeInvite = invite ?: return@AnimatedVisibility
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .shadow(14.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xF50B1D2E), Color(0xF507101C))
                        )
                    )
                    .border(1.4.dp, InviteGold, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val ruleset = CasualDuelRuleset.fromWire(activeInvite.ruleset)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "⚔ CASUAL DUEL // UNRANKED",
                                color = InviteGold,
                                fontSize = 8.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.6.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(InviteCyan.copy(alpha = 0.2f))
                                    .border(0.7.dp, InviteCyan, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = ruleset.shortBadge,
                                    color = InviteCyan,
                                    fontSize = 7.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${activeInvite.senderCallsign} (${activeInvite.senderMmr} MMR)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(InviteEmerald.copy(alpha = 0.22f))
                                .border(1.dp, InviteEmerald, RoundedCornerShape(7.dp))
                                .clickable(enabled = !isBusy) { onAccept(activeInvite) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (isBusy) "..." else "ACCEPT DUEL",
                                color = InviteEmerald,
                                fontSize = 9.5.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0x33FF1744))
                                .border(1.dp, InviteCrimson.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                                .clickable(enabled = !isBusy) { onDecline(activeInvite) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "✕",
                                color = Color(0xFFFF8A9D),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                // Live 35s countdown progress bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x331B2E48))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(
                                Brush.horizontalGradient(listOf(InviteCyan, InviteGold))
                            )
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingTacticalPingToast(
    ping: FriendPingDto?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePingType = remember(ping?.pingCode) {
        TacticalPingType.fromCode(ping?.pingCode)
    }

    LaunchedEffect(ping?.id) {
        if (ping != null) {
            delay(4500L)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = ping != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        val currentPing = ping ?: return@AnimatedVisibility
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .shadow(12.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xF5091829))
                    .border(1.3.dp, InviteCyan, RoundedCornerShape(12.dp))
                    .clickable { onDismiss() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = activePingType.icon,
                    fontSize = 16.sp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SQUAD PING // ${currentPing.senderCallsign}",
                        color = InviteCyan,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = activePingType.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "✕",
                    color = Color(0xFF8AA5C4),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
