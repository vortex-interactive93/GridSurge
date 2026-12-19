package com.example.gridsurge.adlabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily

/**
 * DEBUG-ONLY Ad Labs hub. Shows one card per scripted ad-recording stage.
 */
@Composable
fun AdLabsHubScreen(
    onBack: () -> Unit,
    onLaunch: (AdLabsPreset, String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050814))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AD LABS",
                        color = Color(0xFFEA80FC),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = OrbitronFontFamily,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "DEBUG-ONLY AD RECORDING STAGE PICKER",
                        color = Color(0xFF67E8F9),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = ChakraPetchFontFamily,
                        letterSpacing = 0.8.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC0D1424))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(8.dp))
                        .clickable {
                            SfxManager.playBackAction()
                            onBack()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CLOSE",
                        color = Color(0xFF94A3B8),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = OrbitronFontFamily,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(AdLabsPresets.all, key = { it.id }) { preset ->
                    AdLabsPresetCard(
                        preset = preset,
                        onClick = {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            onLaunch(preset, preset.defaultSkinKey)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdLabsPresetCard(
    preset: AdLabsPreset,
    onClick: () -> Unit
) {
    val accent = if (preset.isClash) Color(0xFFFF1744) else Color(0xFF22D3EE)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC0B1220))
            .border(1.dp, accent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.18f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = preset.tag,
                    color = accent,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = OrbitronFontFamily,
                    letterSpacing = 0.8.sp
                )
            }
            Text(
                text = preset.defaultSkinKey.uppercase(),
                color = Color(0xFF64748B),
                fontSize = 7.sp,
                fontFamily = ChakraPetchFontFamily,
                letterSpacing = 0.4.sp
            )
        }
        Text(
            text = preset.title,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            fontFamily = OrbitronFontFamily,
            letterSpacing = 0.4.sp,
            lineHeight = 15.sp
        )
        Text(
            text = preset.subtitle,
            color = Color(0xFF94A3B8),
            fontSize = 9.sp,
            fontFamily = ChakraPetchFontFamily,
            lineHeight = 12.sp
        )
        Text(
            text = "\u25B6 START RECORDING",
            color = Color(0xFFFFD600),
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            fontFamily = OrbitronFontFamily,
            letterSpacing = 0.5.sp
        )
    }
}
