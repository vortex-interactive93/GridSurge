package com.example.gridsurge.adlabs

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.gridsurge.game.GridSurgeGameView
import com.example.gridsurge.ui.Screen

/**
 * Release-safe stub for the Ad Labs bridge.
 *
 * Release builds compile this instead of the debug implementation, so no Ad
 * Labs UI, routes, fixtures or strings exist in release APKs.
 */
internal object AdLabsBridge {

    val isEnabled: Boolean get() = false

    fun consumePendingLaunch(screen: Screen): AdLabsLaunch? = null

    fun applyPreset(view: GridSurgeGameView, launch: AdLabsLaunch) = Unit

    fun clear() = Unit

    @Composable
    fun MainMenuEntry() = Unit

    @Composable
    fun HubOverlay(onNavigate: (Screen) -> Unit) = Unit

    @Composable
    fun ControlStrip(
        launch: AdLabsLaunch,
        onReload: (AdLabsLaunch) -> Unit,
        modifier: Modifier = Modifier
    ) = Unit
}
