package com.example.gridsurge.ui.friends

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.util.QrMatrixEncoder
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily

@Composable
fun SquadShareQrDialog(
    callsign: String,
    terminalId: String,
    onPasteFriendCode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cleanId = terminalId.ifBlank { "#GS-LOCAL" }
    val deepLinkUrl = "gridsurge://add/${cleanId.removePrefix("#")}"
    val qrMatrix = remember(deepLinkUrl) {
        runCatching { QrMatrixEncoder.encode(deepLinkUrl) }.getOrNull()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xE802050B))
                .safeDrawingPadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 380.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF07111F))
                    .border(1.5.dp, Color(0xFF00E5FF), RoundedCornerShape(16.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "RECRUIT UPLINK // QR CODE",
                            color = Color(0xFFFFD600),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = callsign,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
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

                // Scannable QR Card with clean white quiet zone
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(2.dp, Color(0xFF00E5FF), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (qrMatrix != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val dim = qrMatrix.size
                            val cell = size.width / dim
                            for (r in 0 until dim) {
                                for (c in 0 until dim) {
                                    if (qrMatrix[r][c]) {
                                        drawRect(
                                            color = Color(0xFF050A14),
                                            topLeft = Offset(c * cell, r * cell),
                                            size = Size(cell + 0.4f, cell + 0.4f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "ID: $cleanId\nScan with any phone camera to jump straight to adding $callsign!",
                    color = Color(0xFFA9C0DA),
                    fontSize = 11.sp,
                    fontFamily = ChakraPetchFontFamily,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x3300E5FF))
                            .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(8.dp))
                            .clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                val shareMsg = "Add me on Grid Surge! Operative: $callsign ($cleanId) — Tap: $deepLinkUrl"
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareMsg)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Invite Operative"))
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SHARE LINK",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x33FFD600))
                            .border(1.dp, Color(0xFFFFD600), RoundedCornerShape(8.dp))
                            .clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                val clipText = clipboard.getText()?.text.orEmpty()
                                val extracted = FriendsRepository.extractTerminalIdFromDeepLink(clipText)
                                if (extracted != null) {
                                    onPasteFriendCode(extracted)
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Copy a friend's #GS-XXXX ID or invite link first.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PASTE CODE",
                            color = Color(0xFFFFD600),
                            fontSize = 10.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
