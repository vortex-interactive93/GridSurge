package com.example.gridsurge.ui.daily

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.ui.screens.DailyLoginReward
import com.example.gridsurge.ui.screens.UPLINK_REWARDS

@Composable
fun DailyUplinkProtocol(
    currentDayStreak: Int,
    canClaimToday: Boolean,
    onClaimDay: (DailyLoginReward) -> Unit
) {
    var isClaiming by remember(currentDayStreak, canClaimToday) { mutableStateOf(false) }

    val (gridRewards, grandRewards) = remember {
        UPLINK_REWARDS.withIndex().partition { it.index < 6 }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        gridRewards.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { indexed ->
                    val dayNum = indexed.index + 1
                    val isClaimed = dayNum < currentDayStreak || (dayNum == currentDayStreak && !canClaimToday) || isClaiming
                    val isCurrent = dayNum == currentDayStreak && canClaimToday && !isClaiming
                    DailyUplinkRewardCard(
                        dayNum = dayNum,
                        reward = indexed.value,
                        isClaimed = isClaimed,
                        isCurrent = isCurrent,
                        isGrandReward = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 84.dp),
                        onClick = {
                            isClaiming = true
                            SfxManager.playSfx(SfxType.STAR_REWARD)
                            onClaimDay(indexed.value)
                        }
                    )
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        grandRewards.forEach { indexed ->
            val dayNum = indexed.index + 1
            val isClaimed = dayNum < currentDayStreak || (dayNum == currentDayStreak && !canClaimToday) || isClaiming
            val isCurrent = dayNum == currentDayStreak && canClaimToday && !isClaiming
            DailyUplinkRewardCard(
                dayNum = dayNum,
                reward = indexed.value,
                isClaimed = isClaimed,
                isCurrent = isCurrent,
                isGrandReward = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp),
                onClick = {
                    isClaiming = true
                    SfxManager.playSfx(SfxType.STAR_REWARD)
                    onClaimDay(indexed.value)
                }
            )
        }
    }
}

@Composable
private fun DailyUplinkRewardCard(
    dayNum: Int,
    reward: DailyLoginReward,
    isClaimed: Boolean,
    isCurrent: Boolean,
    isGrandReward: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val labelPrefix = if (isGrandReward) "TERMINAL " else ""
    val valueText = when {
        isClaimed -> "CLAIMED"
        isGrandReward -> "GRAND TERMINAL REWARD // ${reward.starAmount} ★"
        else -> "+${reward.starAmount} ★"
    }

    Box(
        modifier = modifier
            .background(
                color = when {
                    isGrandReward && isCurrent -> Color(0x44FFD700)
                    isCurrent -> Color(0x3300E5FF)
                    isClaimed -> Color(0x22162238)
                    else -> Color(0x160D1527)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .border(
                width = if (isGrandReward && isCurrent) 2.dp else 1.dp,
                color = when {
                    isGrandReward && isCurrent -> Color(0xFFFFD700)
                    isCurrent -> Color(0xFF00E5FF)
                    isClaimed -> Color(0x3300E5FF)
                    else -> Color(0xFF1E2D4A)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(enabled = isCurrent, onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${labelPrefix}DAY 0$dayNum",
                color = Color(0xFF5C8599),
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = valueText,
                color = when {
                    isClaimed -> Color(0xFF5C8599)
                    isCurrent -> Color(0xFFFFD700)
                    else -> Color.White
                },
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}
