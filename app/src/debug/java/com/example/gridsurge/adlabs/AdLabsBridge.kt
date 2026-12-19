package com.example.gridsurge.adlabs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.GridSurgeGameView
import com.example.gridsurge.ui.Screen
import com.example.gridsurge.ui.theme.OrbitronFontFamily

/**
 * DEBUG-ONLY Ad Labs bridge. This is the real implementation used by debug
 * builds. The release source set provides a no-op stub with the same API.
 */
internal object AdLabsBridge {

    val isEnabled: Boolean get() = BuildConfig.DEBUG

    fun consumePendingLaunch(screen: Screen): AdLabsLaunch? =
        AdLabsSessionHolder.consumePendingLaunch(screen)

    fun applyPreset(view: GridSurgeGameView, launch: AdLabsLaunch) {
        val preset = AdLabsPresets.byId(launch.presetId) ?: return
        when (preset.fixture) {
            AdLabsFixture.CASCADE_HOOK -> view.loadAdLabsCascadeHook(launch.skinKey)
            AdLabsFixture.SCORE_57K -> view.loadAdLabsScore57k(launch.skinKey)
            AdLabsFixture.CLASH_COMEBACK -> view.loadAdLabsClashComeback(launch.skinKey)
            AdLabsFixture.SKIN_SHOWCASE -> view.loadAdLabsSkinShowcase(launch.skinKey)
            AdLabsFixture.OVERDRIVE_PULSE -> view.loadAdLabsOverdrivePulse(launch.skinKey)
        }
    }

    fun clear() {
        AdLabsSessionHolder.clear()
    }

    /** Small "AD LAB" entry pill shown in the main menu top bar on debug builds. */
    @Composable
    fun MainMenuEntry() {
        if (!BuildConfig.DEBUG) return
        Box(
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xCC1A0D2E))
                .border(1.dp, Color(0xFFD500F9), RoundedCornerShape(10.dp))
                .clickable {
                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                    AdLabsSessionHolder.openHub()
                }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "AD LAB",
                color = Color(0xFFEA80FC),
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                fontFamily = OrbitronFontFamily,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    /** Full-screen Ad Labs hub overlay. Calls [onNavigate] after a preset is picked. */
    @Composable
    fun HubOverlay(onNavigate: (Screen) -> Unit) {
        val visible by AdLabsSessionHolder.hubVisible.collectAsState()
        if (!visible) return
        BackHandler(enabled = true) {
            SfxManager.playBackAction()
            AdLabsSessionHolder.closeHub()
        }
        AdLabsHubScreen(
            onBack = { AdLabsSessionHolder.closeHub() },
            onLaunch = { preset, skinKey ->
                AdLabsSessionHolder.launch(preset, skinKey)
                onNavigate(if (preset.isClash) Screen.BLITZ_CLASH else Screen.GAME_CLASSIC)
            }
        )
    }

    /** Bottom recording control strip: RESET, SKIN, HIDE. */
    @Composable
    fun ControlStrip(
        launch: AdLabsLaunch,
        onReload: (AdLabsLaunch) -> Unit,
        modifier: Modifier = Modifier
    ) {
        if (!BuildConfig.DEBUG) return
        var visible by remember(launch.presetId) { mutableStateOf(true) }
        val skins = AdLabsSessionHolder.skinKeys
        var skinIndex by remember(launch.presetId) {
            val idx = skins.indexOf(launch.skinKey)
            mutableIntStateOf(if (idx >= 0) idx else 0)
        }
        if (!visible) return

        Row(
            modifier = modifier
                .safeDrawingPadding()
                .padding(bottom = 8.dp)
                .background(Color(0xCC060B14), RoundedCornerShape(10.dp))
                .border(1.dp, Color(0xFFD500F9), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "\u21BB RESET",
                color = Color(0xFF00E5FF),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable {
                    onReload(launch.copy(skinKey = skins[skinIndex]))
                }
            )
            Text(
                text = "SKIN: ${skins[skinIndex].uppercase()}",
                color = Color(0xFFFFD600),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                modifier = Modifier.clickable {
                    skinIndex = (skinIndex + 1) % skins.size
                    onReload(launch.copy(skinKey = skins[skinIndex]))
                }
            )
            Text(
                text = "HIDE",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { visible = false }
            )
        }
    }
}
