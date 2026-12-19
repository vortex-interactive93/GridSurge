package com.example.gridsurge.ui.dialogs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.R
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily

private val NeonRed = Color(0xFFFF1744)
private val NeonCyan = Color(0xFF00E5FF)
private val DarkModalBackdrop = Color(0xD903060C)
private val CardBackground = Color(0x990A101C)
private val CardBorder = Color(0xFF1B2A42)

@Composable
fun BlitzClashLinkRequiredDialog(
    onNavigateToAuth: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkModalBackdrop)
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .widthIn(max = 440.dp)
                    .wrapContentHeight()
                    .verticalScroll(rememberScrollState())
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
                            colors = listOf(
                                Color(0xF50D1526),
                                Color(0xFD060A14)
                            )
                        )
                    )

                    drawPath(
                        path = framePath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                NeonRed,
                                NeonCyan.copy(alpha = 0.5f),
                                NeonRed.copy(alpha = 0.3f)
                            )
                        ),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header Glyph & Badge
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x22FF1744))
                            .border(1.dp, Color(0x66FF1744), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_hud_cross_device),
                            contentDescription = "Neural Link Required",
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x33FF1744))
                                .border(1.dp, NeonRed.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "GUEST PROTOCOL RESTRICTION",
                                color = NeonRed,
                                fontSize = 9.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }

                        Text(
                            text = "NEURAL LINK REQUIRED",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "BLITZ CLASH // 1V1 PVP DUEL",
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    // Body Message Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CyberChamferShape)
                            .background(CardBackground)
                            .border(1.dp, CardBorder, CyberChamferShape)
                            .padding(14.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Blitz Clash PvP requires an authenticated Neural Link account before entering live competitive duels.",
                                color = Color(0xFFC0D1E5),
                                fontSize = 12.5.sp,
                                fontFamily = ChakraPetchFontFamily,
                                lineHeight = 17.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RequirementPill("1V1 PVP MATCHES", "LINK REQUIRED")
                                RequirementPill("MMR & REPLAYS", "CLOUD SYNC")
                            }
                        }
                    }

                    // Action Buttons
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CyberActionButton(
                            text = "OPEN NEURAL LINK PROTOCOL",
                            primaryColor = NeonCyan,
                            isPrimary = true,
                            onClick = {
                                SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                                onNavigateToAuth()
                            }
                        )

                        CyberActionButton(
                            text = "CANCEL",
                            primaryColor = Color(0xFF556980),
                            isPrimary = false,
                            onClick = {
                                SfxManager.playSfx(SfxType.BUTTON_CLICK)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequirementPill(label: String, status: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x22101A2B))
            .border(0.8.dp, Color(0xFF1E2D44), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = Color(0xFF6B82A6),
                fontSize = 8.sp,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = status,
                color = NeonRed,
                fontSize = 9.sp,
                fontFamily = OrbitronFontFamily,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
