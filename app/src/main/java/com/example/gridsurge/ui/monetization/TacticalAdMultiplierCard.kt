package com.example.gridsurge.ui.monetization

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily

@Composable
fun TacticalAdMultiplierCard(
    bonusStarAmount: Int,
    isNoAdsVip: Boolean,
    isAdReady: Boolean,
    isClaimed: Boolean = false,
    onClaimMultiplier: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !isClaimed) 0.97f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "adCardScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "adGlow")
    val sheenProgress by infiniteTransition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "sheen"
    )

    val primaryColor = when {
        isClaimed -> Color(0xFF00FF66)
        isNoAdsVip -> Color(0xFF00FF66)
        else -> Color(0xFFFFD600)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.horizontalGradient(
                    if (isClaimed || isNoAdsVip) listOf(Color(0xFF003816), Color(0xFF001F0D))
                    else listOf(Color(0xFF332600), Color(0xFF1A1400))
                )
            )
            .border(1.2.dp, primaryColor.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isClaimed && (isAdReady || isNoAdsVip)
            ) {
                SfxManager.playSfx(SfxType.UI_CONFIRM)
                onClaimMultiplier()
            },
        contentAlignment = Alignment.Center
    ) {
        // Specular Sheen Pass
        if (!isClaimed) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val sheenX = w * sheenProgress
                val sheenWidth = w * 0.35f

                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent),
                        start = Offset(sheenX, 0f),
                        end = Offset(sheenX + sheenWidth, h)
                    ),
                    size = Size(w, h)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(primaryColor.copy(alpha = 0.2f))
                        .border(1.dp, primaryColor, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isClaimed || isNoAdsVip) Icons.Default.Star else Icons.Default.Tv,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column {
                    Text(
                        text = if (isClaimed) "STARS DOUBLED ✓" else if (isNoAdsVip) "VIP PRIVILEGE // NO ADS" else "NEURAL TRANSMISSION // AD",
                        color = Color(0xFF8FA3BF),
                        fontSize = 8.sp,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isClaimed) "+$bonusStarAmount ★ ACCREDITED" else "DOUBLE STARS (+$bonusStarAmount ★)",
                        color = primaryColor,
                        fontSize = 11.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(primaryColor)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isClaimed) "CLAIMED" else if (isNoAdsVip) "INSTANT 2X" else if (isAdReady) "WATCH 2X" else "LOADING",
                    color = Color(0xFF03070E),
                    fontSize = 9.5.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
