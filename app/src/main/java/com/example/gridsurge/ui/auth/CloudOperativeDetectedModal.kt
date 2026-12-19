package com.example.gridsurge.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.clash.network.ClashProfileDto
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale

@Composable
fun CloudOperativeDetectedModal(
    cloudProfile: ClashProfileDto,
    isFreshGuest: Boolean,
    localStars: Int = 0,
    localHighScore: Int = 0,
    localMmr: Int = 1000,
    localWins: Int = 0,
    localLosses: Int = 0,
    localSessionToken: String = "",
    onRestoreCloud: () -> Unit,
    onOverwriteCloudWithLocal: () -> Unit,
    onConfirmResetNewProfile: () -> Unit
) {
    var isConfirmingReset by remember { mutableStateOf(false) }
    val hasLocalProgress = !isFreshGuest && (localStars > 0 || localHighScore > 0 || localWins > 0 || localLosses > 0)

    val isOtherDeviceActive = remember(cloudProfile, localSessionToken) {
        val now = System.currentTimeMillis()
        cloudProfile.activeSessionToken.isNotBlank() &&
        cloudProfile.activeSessionToken != localSessionToken &&
        (now - cloudProfile.activeSessionUpdatedAt) < 10 * 60 * 1000L
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .safeDrawingPadding()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0C111C))
                .border(
                    1.dp,
                    if (isConfirmingReset) Color(0xFFFF5252) else Color(0xFF00E5FF),
                    RoundedCornerShape(16.dp)
                )
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isConfirmingReset) {
                    // ================= DOUBLE-CONFIRMATION GUARDRAIL =================
                    Text(
                        text = "CONFIRM PROFILE RESET",
                        color = Color(0xFFFF5252),
                        fontSize = 14.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x22FF5252))
                            .border(1.dp, Color(0x66FF5252), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "This will permanently replace ${cloudProfile.callsign.ifBlank { "Cloud Profile" }} (${cloudProfile.starCurrency} ★ • ${cloudProfile.ratingMmr} MMR) on this Google account. Paid Google Play purchases (VIP No-Ads) will be preserved.",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            fontFamily = ChakraPetchFontFamily,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Cancel / Go back button
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x2200E5FF))
                                .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(8.dp))
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    isConfirmingReset = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "CANCEL / GO BACK",
                                color = Color(0xFF00E5FF),
                                fontSize = 11.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Confirm Reset button (crimson)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFFF5252))
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    if (hasLocalProgress) {
                                        onOverwriteCloudWithLocal()
                                    } else {
                                        onConfirmResetNewProfile()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "CONFIRM RESET",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                } else {
                    // ================= NORMAL SELECTION VIEW =================
                    Text(
                        text = "CLOUD OPERATIVE DETECTED",
                        color = Color(0xFF00E5FF),
                        fontSize = 14.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )

                    Text(
                        text = if (isFreshGuest) "EXISTING PROFILE LINKED TO THIS ACCOUNT" else "PROFILE CONFLICT DETECTED",
                        color = if (isFreshGuest) Color(0xFF00E5FF) else Color(0xFFFFB300),
                        fontSize = 10.sp,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        textAlign = TextAlign.Center
                    )

                    if (isOtherDeviceActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x22FFB300))
                                .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "⚠ ACTIVE ON ANOTHER DEVICE — RESTORING HERE WILL DISCONNECT THE OTHER DEVICE.",
                                color = Color(0xFFFFB300),
                                fontSize = 10.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (isFreshGuest) {
                        // CASE A: FRESH GUEST
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x33101A2B))
                                .border(1.dp, Color(0xFF1E283D), RoundedCornerShape(10.dp))
                                .padding(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cloudProfile.callsign.ifBlank { "OPERATIVE_X" },
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontFamily = OrbitronFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "TERMINAL ID ${cloudProfile.terminalId.ifBlank { "#GS-1000" }}",
                                        color = Color(0xFF00E5FF),
                                        fontSize = 10.sp,
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                HorizontalDivider(color = Color(0xFF1B263B), thickness = 1.dp)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("STARS", color = Color(0xFF8FA3BF), fontSize = 9.sp, fontFamily = ChakraPetchFontFamily, maxLines = 1, softWrap = false)
                                        Text(String.format(Locale.US, "%,d ★", cloudProfile.starCurrency), color = Color(0xFFFFD600), fontSize = 11.5.sp, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("TOP SCORE", color = Color(0xFF8FA3BF), fontSize = 9.sp, fontFamily = ChakraPetchFontFamily, maxLines = 1, softWrap = false)
                                        Text(String.format(Locale.US, "%,d", maxOf(cloudProfile.highScore.toLong(), cloudProfile.blitzHighScore)), color = Color.White, fontSize = 11.5.sp, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text("CLASH RANK", color = Color(0xFF8FA3BF), fontSize = 9.sp, fontFamily = ChakraPetchFontFamily, maxLines = 1, softWrap = false)
                                        Text("${cloudProfile.ratingMmr.coerceAtLeast(1000)} MMR", color = Color(0xFF00E5FF), fontSize = 11.5.sp, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // CTAs
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF00E5FF))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onRestoreCloud()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⚡ RESTORE OPERATIVE",
                                    color = Color(0xFF06090F),
                                    fontSize = 12.sp,
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.5.sp
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x22141926))
                                    .border(1.dp, Color(0xFF26334D), RoundedCornerShape(8.dp))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        isConfirmingReset = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "START NEW PROFILE",
                                    color = Color(0xFF78909C),
                                    fontSize = 11.sp,
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    } else {
                        // CASE B: HAS REAL LOCAL PROGRESS (Side-by-side comparison)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Local Guest Card
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x33101A2B))
                                    .border(1.dp, Color(0xFF1E283D), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("LOCAL GUEST", color = Color(0xFF8FA3BF), fontSize = 10.sp, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold)
                                    HorizontalDivider(color = Color(0xFF1B263B), thickness = 1.dp)
                                    Text("Stars: $localStars ★", color = Color(0xFFFFD600), fontSize = 10.sp, fontFamily = ChakraPetchFontFamily)
                                    Text("Top Score: ${String.format(Locale.US, "%,d", localHighScore)}", color = Color.White, fontSize = 10.sp, fontFamily = ChakraPetchFontFamily)
                                    Text("MMR: $localMmr ($localWins W - $localLosses L)", color = Color(0xFF00E5FF), fontSize = 9.5.sp, fontFamily = ChakraPetchFontFamily)
                                }
                            }

                            // Cloud Operative Card
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x3300E5FF))
                                    .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("CLOUD OPERATIVE", color = Color(0xFF00E5FF), fontSize = 10.sp, fontFamily = OrbitronFontFamily, fontWeight = FontWeight.Bold)
                                    HorizontalDivider(color = Color(0x4400E5FF), thickness = 1.dp)
                                    Text("Stars: ${cloudProfile.starCurrency} ★", color = Color(0xFFFFD600), fontSize = 10.sp, fontFamily = ChakraPetchFontFamily)
                                    Text("Top Score: ${String.format(Locale.US, "%,d", maxOf(cloudProfile.highScore.toLong(), cloudProfile.blitzHighScore))}", color = Color.White, fontSize = 10.sp, fontFamily = ChakraPetchFontFamily)
                                    Text("MMR: ${cloudProfile.ratingMmr} (${cloudProfile.victories}W - ${cloudProfile.defeats}L)", color = Color(0xFF00E5FF), fontSize = 9.5.sp, fontFamily = ChakraPetchFontFamily)
                                }
                            }
                        }

                        // CTAs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF00E5FF))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        onRestoreCloud()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "KEEP CLOUD OPERATIVE",
                                    color = Color(0xFF06090F),
                                    fontSize = 10.sp,
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x22FF5252))
                                    .border(1.dp, Color(0xFFFF5252), RoundedCornerShape(8.dp))
                                    .clickable {
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        isConfirmingReset = true
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "REPLACE WITH LOCAL GUEST",
                                    color = Color(0xFFFF5252),
                                    fontSize = 10.sp,
                                    fontFamily = ChakraPetchFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
