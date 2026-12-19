package com.example.gridsurge.adlabs

import com.example.gridsurge.features.adventure.model.AdventureHazardType
import com.example.gridsurge.features.adventure.model.HazardCellState
import com.example.gridsurge.game.GridSurgeGameView
import com.example.gridsurge.game.model.PolyOffset
import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.theme.ThemeNormalizer

/*
 * DEBUG-ONLY Ad Labs stage fixtures.
 *
 * All hardcoded ad-recording boards live here so they are never compiled into
 * release builds. Each fixture starts from a clean recording state and is
 * reset by the bottom control strip (RESET / SKIN / HIDE).
 */

/**
 * Ad Labs: Cascade Hook.
 * Loads a guaranteed 2-drop Quad Cross-Clear + Double 3x3 Pulse Surge shot.
 */
fun GridSurgeGameView.loadAdLabsCascadeHook(skinKey: String = "singularity") {
    resetModeLifecycleState()
    isAdventureModeActive = false
    isGlitchModeActive = false
    isTimeBlitzModeActive = false
    isClashModeActive = false
    engine.allowPulseNodes = true

    activeThemeKey = ThemeNormalizer.normalize(skinKey)
    engine.resetGame()

    val palette = intArrayOf(
        0xFF00E5FF.toInt(), // Cyan
        0xFFD500F9.toInt(), // Magenta
        0xFFFFD600.toInt(), // Gold
        0xFF00E676.toInt(), // Emerald
        0xFFFF1744.toInt()  // Crimson
    )
    fun putBlock(x: Int, y: Int, colorIdx: Int) {
        engine.setGridValue(x, y, 1)
        engine.setCellColor(x, y, palette[colorIdx % palette.size])
    }

    // Row 3 & Row 4: leave exact 2x2 pocket at (3,3)..(4,4)
    for (x in listOf(0, 1, 2, 5, 6, 7)) {
        putBlock(x, 3, x)
        putBlock(x, 4, x + 1)
    }
    // Col 3 & Col 4: leave exact 2x2 pocket at (3,3)..(4,4)
    for (y in listOf(0, 1, 2, 5, 6, 7)) {
        putBlock(3, y, y + 2)
        putBlock(4, y, y + 3)
    }
    // Row 2 setup for Move 2 (leaves (5,2) open until Move 1 clears Col 3 & 4, opening (3..5, 2))
    for (x in listOf(0, 1, 2, 6, 7)) {
        putBlock(x, 2, x + 3)
    }
    // Surrounding decorative clusters (verified no pre-full rows/cols)
    listOf(
        0 to 0, 0 to 5, 0 to 7,
        1 to 1, 1 to 5, 1 to 6,
        6 to 1, 6 to 5, 6 to 6, 6 to 7,
        7 to 1, 7 to 5, 7 to 7
    ).forEachIndexed { idx, (x, y) -> putBlock(x, y, idx) }

    // Pre-arm two Pulse Nodes along Row 2 for Move 2's Double 3x3 Chain Blast
    engine.setPulseNode(2, 2, true)
    engine.setPulseNode(6, 2, true)

    currentScore = 12_450L
    engine.score = currentScore
    engine.comboManager.onMoveCommitted(4)
    classicController.seedLinesCleared(12)
    elapsedSeconds = 48
    maxComboInMatch = 4

    // Scripted 3-piece dock tray
    dockShapes[0] = PolyShape(
        id = "ad_square_2x2",
        offsets = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(0, 1), PolyOffset(1, 1)),
        color = 0xFF00E5FF.toInt()
    )
    dockShapes[1] = PolyShape(
        id = "ad_bar_1x3",
        offsets = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(2, 0)),
        color = 0xFFFFD600.toInt()
    )
    dockShapes[2] = PolyShape(
        id = "ad_l_corner",
        offsets = listOf(PolyOffset(0, 0), PolyOffset(0, 1), PolyOffset(1, 1)),
        color = 0xFFD500F9.toInt()
    )
    syncDockFromEngine()

    recomputeLayoutIfMeasured()
    textureCache.refreshCache(currentCellSizePx, activeThemeKey)
    notifyAdventureState()
    onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
    matchTimer.startFrom(48L)
    invalidate()
    postInvalidateOnAnimation()
}

/**
 * Ad Labs: 57K Score Challenge.
 * Same Cascade Hook board but pre-staged at 56,450 with a hot streak so the
 * scripted clears push the score past 57K on camera.
 */
fun GridSurgeGameView.loadAdLabsScore57k(skinKey: String = "supernova") {
    loadAdLabsCascadeHook(skinKey)

    currentScore = 56_450L
    engine.score = currentScore
    engine.comboManager.onMoveCommitted(8)
    classicController.seedLinesCleared(41)
    elapsedSeconds = 71
    maxComboInMatch = 8

    onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
    matchTimer.startFrom(71L)
    invalidate()
    postInvalidateOnAnimation()
}

/**
 * Ad Labs: Lead Lost / Lead Secured Comeback.
 * Blitz Clash 1v1 "The Deficit Flip":
 * - VOID skin, 11s left, Rival leads 21,900 vs You 18,400 (-3,500 deficit).
 * - Red Stasis Jammer at (5, 4) locking Row 4.
 * - Move 1: Drop 1x3 horizontal bar (Slot 0) at (3, 4) -> clears Row 4 & DEFUSES Jammer (+500).
 * - Move 2: Drop 2x2 square (Slot 1) at (3, 2) -> clears Row 2/3 & Col 3/4 cross-blast to flip LEAD SECURED.
 */
fun GridSurgeGameView.loadAdLabsClashComeback(skinKey: String = "void") {
    resetModeLifecycleState()
    isClashModeActive = true
    isAdventureModeActive = false
    isGlitchModeActive = false
    isTimeBlitzModeActive = false
    engine.allowPulseNodes = true

    activeThemeKey = ThemeNormalizer.normalize(skinKey)
    engine.resetGame()

    val palette = intArrayOf(
        0xFFD500F9.toInt(), // Magenta
        0xFFFF1744.toInt(), // Crimson
        0xFF00E5FF.toInt(), // Cyan
        0xFFFFD600.toInt()  // Gold
    )
    fun putBlock(x: Int, y: Int, colorIdx: Int) {
        engine.setGridValue(x, y, 1)
        engine.setCellColor(x, y, palette[colorIdx % palette.size])
    }

    // Row 4: Fill 0,1,2,6,7 leaving (3,4,5) open — Stasis Jammer sits at (5,4) so 1x3 at (3,4) clears & defuses!
    for (x in listOf(0, 1, 2, 6, 7)) {
        putBlock(x, 4, x)
    }
    // Row 2 & 3: Leave (3,2)..(4,3) open for Move 2's 2x2 cross-clear
    for (x in listOf(0, 1, 2, 5, 6, 7)) {
        putBlock(x, 2, x + 1)
        putBlock(x, 3, x + 2)
    }
    // Col 3 & 4: Leave (3,2)..(4,4) open
    for (y in listOf(0, 1, 5, 6, 7)) {
        putBlock(3, y, y)
        putBlock(4, y, y + 1)
    }
    // Surrounding tension clusters
    listOf(
        0 to 0, 1 to 1, 6 to 1, 7 to 0,
        0 to 6, 1 to 7, 6 to 6, 7 to 7
    ).forEachIndexed { idx, (x, y) -> putBlock(x, y, idx) }

    // Place red Stasis Jammer on Row 4 at col 5
    progressionEngine.hazardGrid[4][5] = HazardCellState(hazardType = AdventureHazardType.EMP_LOCK)
    empJamOccurredThisStage = true

    // Scores & clock: trailing by -3,500 with 11s left
    currentScore = 18_400L
    engine.score = currentScore
    engine.comboManager.onMoveCommitted(3)
    elapsedSeconds = 11
    maxComboInMatch = 3
    previousScoreDelta = -3_500L
    liveClashDurationSec = 90
    liveStartEpochMs = System.currentTimeMillis() - 79_000L

    // Start duel engine in stasis-synced state with rival leading at 21,900
    ghostDuelEngine.reset()
    ghostDuelEngine.onLiveRivalTelemetryReceived(
        remoteScore = 21_900L,
        remoteLines = 9,
        remoteCombo = 4,
        isFever = false,
        isTko = false
    )
    onRivalScoreChanged?.invoke(21_900L)

    // Scripted tray for the 2-move comeback
    dockShapes[0] = PolyShape(
        id = "ad_clash_bar_1x3",
        offsets = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(2, 0)),
        color = 0xFF00E5FF.toInt()
    )
    dockShapes[1] = PolyShape(
        id = "ad_clash_square_2x2",
        offsets = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(0, 1), PolyOffset(1, 1)),
        color = 0xFFFFD600.toInt()
    )
    dockShapes[2] = PolyShape(
        id = "ad_clash_l_corner",
        offsets = listOf(PolyOffset(0, 0), PolyOffset(0, 1), PolyOffset(1, 1)),
        color = 0xFFD500F9.toInt()
    )
    syncDockFromEngine()

    recomputeLayoutIfMeasured()
    textureCache.refreshCache(currentCellSizePx, activeThemeKey)
    notifyAdventureState()
    onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
    invalidate()
    postInvalidateOnAnimation()
}

/**
 * Ad Labs: Skin Showcase.
 * Clean-start Classic board so the SKIN button can cycle block skins on camera.
 */
fun GridSurgeGameView.loadAdLabsSkinShowcase(skinKey: String = "singularity") {
    startClassicMatch()
    setTheme(skinKey)
    textureCache.refreshCache(currentCellSizePx, activeThemeKey)
    invalidate()
    postInvalidateOnAnimation()
}

/**
 * Ad Labs: Overdrive / Pulse Node.
 * Cascade Hook board with extra armed Pulse Nodes and an active Overdrive streak.
 */
fun GridSurgeGameView.loadAdLabsOverdrivePulse(skinKey: String = "tesseract") {
    loadAdLabsCascadeHook(skinKey)

    // Extra armed Pulse Nodes for a wider chain-reaction capture
    engine.setPulseNode(2, 5, true)
    engine.setPulseNode(5, 2, true)
    engine.setPulseNode(5, 5, true)

    currentScore = 34_800L
    engine.score = currentScore
    engine.comboManager.onMoveCommitted(9)
    classicController.seedLinesCleared(27)
    elapsedSeconds = 55
    maxComboInMatch = 6

    onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
    matchTimer.startFrom(55L)
    invalidate()
    postInvalidateOnAnimation()
}
