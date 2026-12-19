package com.example.gridsurge.adlabs

import com.example.gridsurge.ui.Screen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * DEBUG-ONLY state holder for the Ad Labs hub and scripted ad-capture stages.
 * Never compiled into release builds.
 */
object AdLabsSessionHolder {

    val skinKeys: List<String> = listOf("singularity", "supernova", "void", "tesseract")

    private val _hubVisible = MutableStateFlow(false)
    val hubVisible: StateFlow<Boolean> = _hubVisible.asStateFlow()

    @Volatile
    private var pendingLaunch: AdLabsLaunch? = null

    fun openHub() {
        _hubVisible.value = true
    }

    fun closeHub() {
        _hubVisible.value = false
    }

    fun launch(preset: AdLabsPreset, skinKey: String = preset.defaultSkinKey) {
        pendingLaunch = AdLabsLaunch(
            presetId = preset.id,
            isClash = preset.isClash,
            skinKey = skinKey
        )
        _hubVisible.value = false
    }

    fun consumePendingLaunch(screen: Screen): AdLabsLaunch? {
        val current = pendingLaunch ?: return null
        val expected = if (current.isClash) Screen.BLITZ_CLASH else Screen.GAME_CLASSIC
        if (screen != expected) return null
        pendingLaunch = null
        return current
    }

    fun clear() {
        pendingLaunch = null
        _hubVisible.value = false
    }
}
