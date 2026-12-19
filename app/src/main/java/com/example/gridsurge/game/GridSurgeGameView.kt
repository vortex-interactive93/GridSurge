package com.example.gridsurge.game

import android.app.Activity
import android.content.Context
import android.graphics.*
import com.example.gridsurge.ads.AdManager
import android.os.SystemClock
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.View
import com.example.gridsurge.features.adventure.engine.RelicCyberWareManager
import com.example.gridsurge.features.adventure.engine.StarRatingEvaluator
import com.example.gridsurge.features.adventure.model.*
import com.example.gridsurge.features.adventure.data.AdventureSectorRegistry
import com.example.gridsurge.features.adventure.core.AdventureEventListener
import com.example.gridsurge.features.adventure.core.AdventureBoardManager
import com.example.gridsurge.features.adventure.core.AdventureMatchTimer
import com.example.gridsurge.audio.BgmManager
import com.example.gridsurge.audio.HapticType
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.audio.VoxAction
import com.example.gridsurge.core.CellType
import com.example.gridsurge.core.ClearResult
import com.example.gridsurge.core.GridEngine
import com.example.gridsurge.game.blitz.model.BlitzPhase
import com.example.gridsurge.game.blitz.model.BlitzTerminalPhase
import com.example.gridsurge.game.blitz.model.BlitzTerminalSequenceState
import com.example.gridsurge.game.blitz.TimeBlitzEngine
import com.example.gridsurge.monetization.engine.FirewallJammerManager
import com.example.gridsurge.monetization.engine.SmartAdPacingEngine
import com.example.gridsurge.monetization.model.AdEligibilityResult
import com.example.gridsurge.game.fx.*
import com.example.gridsurge.game.glitch.GlitchEngine
import com.example.gridsurge.game.glitch.SeededGlitchMatchController
import com.example.gridsurge.game.glitch.model.DailyGlitchMutator
import com.example.gridsurge.game.glitch.model.DailySeedMetadata
import com.example.gridsurge.game.model.*
import kotlin.random.Random
import com.example.gridsurge.game.particle.CyberParticleSystem
import com.example.gridsurge.game.render.*
import com.example.gridsurge.features.adventure.rendering.*
import com.example.gridsurge.game.clash.network.engine.DeterministicPieceStream
import com.example.gridsurge.game.engine.BitboardFeasibilityEngine
import com.example.gridsurge.game.engine.GhostDuelEngine
import com.example.gridsurge.game.input.InteractionHandler
import com.example.gridsurge.game.input.InteractionListener
import com.example.gridsurge.game.logic.AdventureModeController
import com.example.gridsurge.game.logic.BlitzModeController
import com.example.gridsurge.game.logic.GlitchModeController
import com.example.gridsurge.game.logic.ClassicModeController
import com.example.gridsurge.game.replay.MatchReplayData
import com.example.gridsurge.game.replay.MatchTelemetryRecorder
import com.example.gridsurge.game.ui.ModalOrchestrator
import com.example.gridsurge.game.util.DisplayMetricsPreloader
import com.example.gridsurge.meta.quests.QuestType
import com.example.gridsurge.settings.SettingsManager
import com.example.gridsurge.theme.ThemeNormalizer
import kotlinx.coroutines.*
import kotlinx.coroutines.delay
import java.util.Locale

class GridSurgeGameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), AdventureEventListener, InteractionListener {

    private var _mainScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val mainScope: CoroutineScope
        get() {
            if (!CoroutineScope(_mainScope.coroutineContext).isActive) {
                _mainScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
            }
            return _mainScope
        }
    private val density = DisplayMetricsPreloader.normalizedDensity(context)

    // --- Engines & Systems ---
    val engine = GridEngine().apply { resetGame() }
    val blitzEngine = TimeBlitzEngine(initialTimeSec = 90f)
    private val _internalGlitchEngine = GlitchEngine(gridSize = 8)
    val glitchEngine: GlitchEngine get() = seededGlitchController?.glitchEngine ?: _internalGlitchEngine
    private var seededGlitchController: SeededGlitchMatchController? = null

    val bossEngine = com.example.gridsurge.features.adventure.engine.BossBattleEngine()
    val adventureBoard = AdventureBoardManager(eventListener = this)
    val progressionEngine = com.example.gridsurge.features.adventure.engine.AdventureProgressionEngine()
    val runState = AdventureRunState()
    var highestSectorCleared: Int = 0
        set(value) {
            field = value
            runState.isWarpUnlocked = value >= 1
        }
    var relicManager: RelicCyberWareManager? = null
    var activeAugments: List<com.example.gridsurge.features.adventure.model.NeuralAugment> = emptyList()
        set(value) {
            field = value
            runState.installedAugments = value.toMutableList()
            applyAugmentModifiers()
        }

    private fun applyAugmentModifiers() {
        val extraGrace = if (runState.hasAugment(com.example.gridsurge.features.adventure.model.AugmentType.BUFFER_OPTIMIZER)) 2 else 0
        engine.comboManager.maxGraceMoves = 2 + extraGrace
    }

    // --- Visual Systems ---
    private val textureCache = BlockTextureCache(context)
    private val sectorCoreRenderer = SectorCoreTextureRenderer(context, density)
    private val particleSystem = CyberParticleSystem(density, maxParticles = 240)
    private val scorePopupManager = FloatingScoreManager(density, maxPopups = 16)
    private val overdriveFx = OverdriveChassisFx(density)
    private val juiceFx = JuiceFxEngine(density)
    private val glitchSpriteVfx = GlitchSpriteVfx(context)
    private val warpVortexFx = WarpVortexFxEngine(density)
    private val spriteVfxEngine = OneShotSpriteVfxEngine(context)
    private val agslVfxEngine = AgslVectorVfxEngine(density)
    private val vfxPool = VfxPoolManager()
    private val vfxRenderer = VfxCanvasRenderer()
    private val juiceCoordinator = JuiceCoordinator(density, vfxPool, juiceFx, spriteVfxEngine, particleSystem, scorePopupManager, warpVortexFx, agslVfxEngine).apply {
        onTriggerShake = { trauma = it }
    }
    private val warpController = WarpBlockController(density, textureCache).apply {
        onAnimationComplete = { gx, gy -> finalizeWarpDrop(gx, gy) }
        onPlaySound = { cue ->
            when (cue) {
                "vacuum_whoosh" -> SfxManager.playSfx(SfxType.MODAL_WHOOSH, overridePitch = 0.6f)
                "snap_pop" -> SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 0.5f)
                "mega_blitz" -> {
                    SfxManager.playSfx(SfxType.MEGA_BLITZ)
                    trauma = 0.55f
                }
            }
        }
    }
    private val solarCrossLaserController = SolarCrossLaserController(density).apply {
        onAnimationEnd = {
            if (isAdventureModeActive) {
                adventureBoard.isAnimationDeferred = false
                adventureBoard.flushPendingWave2IfReady()
                adventureBoard.checkVictoryConditions(elapsedSeconds)
            }
            checkGameOverOrVictory()
        }
        onTriggerShake = { shake -> trauma = shake }
        onTriggerHaptic = { hapticType -> SfxManager.triggerHaptic(hapticType) }
    }
    private val abyssalNovaController = AbyssalNovaController(density).apply {
        onAnimationEnd = {
            if (isAdventureModeActive) {
                adventureBoard.isAnimationDeferred = false
                adventureBoard.flushPendingWave2IfReady()
                adventureBoard.checkVictoryConditions(elapsedSeconds)
            }
            checkGameOverOrVictory()
        }
        onTriggerShake = { shake -> trauma = shake }
        onTriggerHaptic = { hapticType -> SfxManager.triggerHaptic(hapticType) }
    }

    val matchTimer = AdventureMatchTimer(mainScope) { _, seconds ->
        elapsedSeconds = seconds.toInt()
        notifyAdventureState()
    }

    // --- Extracted Controllers ---
    private val renderer = MasterRenderer(context, density)
    private val clashHudRenderer = BlitzClashHudRenderer(density)
    private val interactionHandler = InteractionHandler(density, this)
    private val adventureController = AdventureModeController(engine, adventureBoard, bossEngine, runState, juiceCoordinator)
    val blitzController = BlitzModeController(engine, blitzEngine, juiceCoordinator)
    private val glitchController = GlitchModeController(engine, glitchEngine, juiceCoordinator)
    private val classicController = ClassicModeController(engine, juiceCoordinator)

    init {
        engine.activeThemeKey = ThemeNormalizer.GLASS
        blitzEngine.onFeverActivated = {
            SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
            SfxManager.playVox(VoxAction.OVERDRIVE)
            SfxManager.triggerHaptic(HapticType.SURGE_EXPLOSION)
            BgmManager.setOverdrivePresence(true)
            trauma = 0.60f
            onDirectiveEvent?.invoke("dir_fever_surge", 1)
        }
        blitzEngine.onFeverDeactivated = {
            renderer.exhaustRenderer.triggerExhaustVent(boardRect)
            SfxManager.playSfx(SfxType.MODAL_WHOOSH, overridePitch = 0.5f)
            SfxManager.triggerHaptic(HapticType.MAGNETIC_SNAP)
            BgmManager.setOverdrivePresence(false)
        }
        blitzEngine.onFeverExtended = { event ->
            juiceCoordinator.spawnPopup(
                boardRect.centerX(),
                boardRect.bottom - (26f * density),
                event.displayTag,
                Color.parseColor("#FFFFD600"),
                animationTimeMs
            )
            SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.45f)
            trauma = (trauma + 0.35f).coerceAtMost(1.0f)
        }
        bossEngine.onShieldShattered = {
            triggerMicroHitStop(42L)
            juiceFx.triggerNeonFractureFlash(
                originX = boardRect.centerX(),
                originY = boardRect.centerY(),
                boardRect = boardRect,
                color = Color.parseColor("#FF1744"),
                nowMs = SystemClock.uptimeMillis(),
                durationMs = 180L
            )
            SfxManager.playBossPhaseBreak()
            trauma = (trauma + 0.65f).coerceAtMost(1.0f)
            activeMilestoneBanner.isActive = false
            juiceCoordinator.spawnPopup(
                boardRect.centerX(),
                boardRect.centerY(),
                "SHIELD SHATTERED // CORE EXPOSED",
                Color.parseColor("#FF1744"),
                animationTimeMs
            )
        }
    }

    private val settingsManager = SettingsManager.getInstance(context)
    val smartAdPacingEngine = SmartAdPacingEngine()
    var activePreloaderElapsedMs = 0L
    var isAdBreakPending: Boolean = false
        private set
    var onAdBreakStateChanged: ((Boolean) -> Unit)? = null
    private var adPreloaderJob: Job? = null
    private var previousScoreDelta = 0L

    // Pre-allocated closure reference for zero-GC render loop
    private val pieceFitChecker: (List<PolyOffset>) -> Boolean = { offsets -> canPieceFitOnGrid(offsets) }

    // --- State ---
    var isAdventureModeActive = false
    var isGlitchModeActive = false
    var isTimeBlitzModeActive = false
    var isClashModeActive = false
    var isEnginePaused = false
    var isTouchLocked = false
    var matchPhase = MatchPhase.IN_PROGRESS
    var isObjectiveMet = false
    private var meltdownJob: Job? = null
    private var isGlitchBreachEnding = false
    private var hasWarnedCriticalPurity = false
    private var lastAnnouncedGlitchWave: Int = 1
    var lastGlitchPurityBonus: Long = 0L
    private var rebootTimerJob: Job? = null
    private var victoryBonusJob: Job? = null
    private var pulseChainJob: Job? = null
    private var buzzerGraceTimer = 0.5f
    private var hasBuzzerBeaterGraceExpired = false
    private var rebootStrikeCount = 0
    var isRebootLockoutActive = false
    var rebootTimerSec = 0f
    val blitzTerminalSequenceState = BlitzTerminalSequenceState()
    var currentScore: Long = 0L
    var movesPlayedThisStage = 0
    var elapsedSeconds = 0
    private var matchElapsedAccSec = 0f
    var isNoAdsOwned: Boolean = false
    var activeThemeKey: String = ThemeNormalizer.GLASS
        set(value) {
            val canonical = ThemeNormalizer.normalize(value)
            field = canonical
            engine.activeThemeKey = canonical
            textureCache.refreshCache(currentCellSizePx, canonical)
            invalidate()
        }

    private var currentCellSizePx = 0
    private val boardRect = RectF()
    private val dockSlotBounds = Array(3) { RectF() }
    private val dockShapes = arrayOfNulls<PolyShape>(3)
    private val reserveSlotBounds = RectF()
    private var reservedShape: PolyShape? = null
    private var reserveCooldownRefills: Int = 0
    private var reserveSwapAnimStartMs: Long = 0L
    private val isPhaseReserveSupported: Boolean
        get() = !isClashModeActive && !isGlitchModeActive
    private val landingStartTimes = LongArray(64)
    private var trauma = 0f
    private var lastFrameTime = System.nanoTime()
    private var lastRealTimeMs = 0L
    private var animationTimeMs = 0L
    private var maxSimultaneousLinesCleared = 0
    var maxComboStreakInStage = 1
        private set
    private var relicActivationsCountThisStage = 0
    private var empJamOccurredThisStage = false
    private var activeMilestoneBanner = MilestoneBannerState("", Color.CYAN, 0L, 1400L, false)
    var onRivalScoreChanged: ((Long) -> Unit)? = null
    val ghostDuelEngine = GhostDuelEngine(
        mainScope,
        { newRivalScore ->
            onRivalScoreChanged?.invoke(newRivalScore)
            postInvalidateOnAnimation()
        },
        { if(it) SfxManager.playVox(VoxAction.LEAD_SECURED) else SfxManager.playVox(VoxAction.LEAD_LOST) },
        { w, p, r -> handleDuelFinished(w, p, r) },
        { t -> handleDuelTimer(t) },
        { s -> triggerClashJammer(s) },
        { s, c -> logRivalMove(s, c) }
    )

    var hasUsedReviveThisRun = false
    var currentAdventureLevelNumber: Int = 1
    val activeBlueprint: AdventureLevelBlueprint? get() = adventureBoard.activeBlueprint
    val currentRivalScore: Long get() = ghostDuelEngine.rivalScore
    val currentDuelRemainingSeconds: Int get() = ghostDuelEngine.matchSecondsRemaining
    private var liveStartEpochMs: Long = 0L
    private var liveClashDurationSec: Int = 90
    private var clashSabotageMultiplier: Int = 1

    private var lastDropPxX: Float = 0f
    private var lastDropPxY: Float = 0f

    private var maxComboInMatch = 1
    private var totalLinesInMatch = 0
    private var hasTriggeredFeverSurgeInCurrentStreak = false
    var walkthroughStep: Int = 0
        private set

    // --- Reactive Callbacks ---
    var onWalkthroughStepChanged: ((Int) -> Unit)? = null
    var onAdventureStateUpdated: ((Int, Long, Int, Int, Boolean, Int, Int, Int, Int, Int, Int, Float, Float, Float, Float) -> Unit)? = null
    var onScoreChanged: ((Long, Int) -> Unit)? = null
    var onLinesCleared: ((Int) -> Unit)? = null
    var onGameOver: (() -> Unit)? = null
    var onStageVictoryEvaluated: ((Int, Long, StarEvaluationResult, Int) -> Unit)? = null
    var onStageDefeat: (() -> Unit)? = null
    var onClashFinished: ((Boolean, Long, Long, Int, Int, Int, Int, MatchReplayData) -> Unit)? = null
    var onBroadcastLiveMove: ((Long, Int, Int, Boolean, Boolean) -> Unit)? = null
    var onMissionEvent: ((QuestType, Int) -> Unit)? = null
    var onDirectiveEvent: ((String, Int) -> Unit)? = null
    var onVectorLineClear: ((List<ClearedLineEvent>) -> Unit)? = null
    var onPulseNodeArmed: (() -> Unit)? = null
    var onPhaseReserveUnlocked: (() -> Unit)? = null

    init {
        ghostDuelEngine.playerScoreProvider = { currentScore }
        adventureBoard.onCoreHarvested = {
            if (isAdventureModeActive) {
                runState.addResonance(AdventureRunState.CORE_HARVEST_ENERGY)
                notifyAdventureState()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeBoardLayout(w, h)
    }

    private fun recomputeLayoutIfMeasured() {
        if (width > 0 && height > 0) {
            computeBoardLayout(width, height)
        }
    }

    private fun computeBoardLayout(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return

        val horizontalMargin = 16f * density
        val cellSpacing = 3f * density
        val maxAvailableWidth = (w - horizontalMargin * 2f).coerceAtLeast(100f * density)

        // Mode-aware top clearance so TimeBlitz gauges/banners, Combo pills, and Boss HUD never clip off-screen
        val isBossStage = isAdventureModeActive && (
                runState.isBossActive ||
                        ((adventureBoard.activeBlueprint?.levelNumber ?: 0) % 9 == 0)
                )
        val topClearance = when {
            isTimeBlitzModeActive -> 78f * density
            isBossStage -> 68f * density
            else -> 52f * density
        }

        val dockReservedHeight = 85f * density
        val bottomMargin = 20f * density
        val dockTop = (h - dockReservedHeight - bottomMargin).coerceAtLeast(topClearance + 140f * density)
        val boardBottomGap = 16f * density
        val availableHeight = (dockTop - topClearance - boardBottomGap).coerceAtLeast(100f * density)

        // Constrain Cell Size safely across 360dp compact phones and 600dp+ foldables/tablets
        val cellSizeFromWidth = (maxAvailableWidth - (cellSpacing * 9f)) / 8f
        val cellSizeFromHeight = (availableHeight - (cellSpacing * 9f)) / 8f

        val calculatedCellSize = minOf(cellSizeFromWidth, cellSizeFromHeight).coerceAtLeast(16f * density)
        val boardSideLength = calculatedCellSize * 8f + cellSpacing * 9f

        // Center the board inside the available zone
        val verticalRemainder = (availableHeight - boardSideLength).coerceAtLeast(0f)
        val boardLeft = (w - boardSideLength) / 2f
        val boardTop = topClearance + (verticalRemainder / 2f)

        interactionHandler.cellSize = calculatedCellSize
        currentCellSizePx = calculatedCellSize.toInt()
        renderer.stagedAnomalyBitmapRenderer.prewarmBitmaps(currentCellSizePx)
        interactionHandler.cellSpacing = cellSpacing

        interactionHandler.boardRect.set(boardLeft, boardTop, boardLeft + boardSideLength, boardTop + boardSideLength)
        boardRect.set(interactionHandler.boardRect)
        scorePopupManager.updateSafeVerticalBounds(boardRect.top + 16f * density, boardRect.bottom - 16f * density)
        juiceCoordinator.boardRect.set(boardRect)
        juiceCoordinator.cellSize = calculatedCellSize
        juiceCoordinator.cellSpacing = cellSpacing

        // Anchor Dock centered underneath the board with bounded width on foldables/tablets
        val dockWidth = minOf(maxAvailableWidth, maxOf(boardSideLength, 320f * density))
        val dockLeft = (w - dockWidth) / 2f

        interactionHandler.isReserveEnabled = isPhaseReserveSupported
        if (isPhaseReserveSupported) {
            val slotSpacing = 6f * density
            val holdWidth = minOf(68f * density, dockWidth * 0.21f)
            val slotWidth = ((dockWidth - holdWidth - slotSpacing * 3f) / 3f).coerceAtLeast(36f * density)

            for (i in 0 until 3) {
                val left = dockLeft + i * (slotWidth + slotSpacing)
                interactionHandler.dockSlotBounds[i].set(left, dockTop, left + slotWidth, dockTop + dockReservedHeight)
                dockSlotBounds[i].set(interactionHandler.dockSlotBounds[i])
            }
            val holdLeft = dockLeft + 3f * (slotWidth + slotSpacing)
            reserveSlotBounds.set(holdLeft, dockTop, holdLeft + holdWidth, dockTop + dockReservedHeight)
            interactionHandler.reserveSlotBounds.set(reserveSlotBounds)
        } else {
            val slotSpacing = 8f * density
            val slotWidth = (dockWidth - slotSpacing * 2f) / 3f
            for (i in 0 until 3) {
                val left = dockLeft + i * (slotWidth + slotSpacing)
                interactionHandler.dockSlotBounds[i].set(left, dockTop, left + slotWidth, dockTop + dockReservedHeight)
                dockSlotBounds[i].set(interactionHandler.dockSlotBounds[i])
            }
            reserveSlotBounds.setEmpty()
            interactionHandler.reserveSlotBounds.setEmpty()
        }

        textureCache.refreshCache(currentCellSizePx, activeThemeKey)
        sectorCoreRenderer.prepareBitmaps(currentCellSizePx)
    }

    private var hitStopLockoutEndMs: Long = 0L

    fun triggerMicroHitStop(durationMs: Long = 45L) {
        hitStopLockoutEndMs = SystemClock.uptimeMillis() + durationMs
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0 || boardRect.width() <= 0) return

        val now = SystemClock.uptimeMillis()
        val isHitStopActive = now < hitStopLockoutEndMs
        if (!isEnginePaused && !isHitStopActive && lastRealTimeMs > 0) animationTimeMs += (now - lastRealTimeMs)
        lastRealTimeMs = now
        val rawDt = if (isEnginePaused || isHitStopActive) 0f else (System.nanoTime() - lastFrameTime) / 1_000_000_000f
        lastFrameTime = System.nanoTime()
        val dt = rawDt.coerceIn(0f, 0.1f)

        if (!isEnginePaused && dt > 0f) {
            vfxPool.update(dt)
            agslVfxEngine.update(dt)
            juiceFx.updateFrame(dt)
            interactionHandler.updatePhysics(dt)
            solarCrossLaserController.update(dt)
            abyssalNovaController.update(dt)

            // Live Time Blitz countdown or elapsed match timer
            if (isTimeBlitzModeActive) {
                val phase = blitzEngine.updateFrame(dt)
                val updatedSec = blitzEngine.secondsRemaining.toInt()
                if (updatedSec != elapsedSeconds) {
                    elapsedSeconds = updatedSec
                    notifyAdventureState()
                }

                if (phase == BlitzPhase.SESSION_COMPLETE || blitzEngine.isTimeExpired) {
                    val isActivelyDragging = interactionHandler.dragState.isDragging
                    if (isActivelyDragging && !hasBuzzerBeaterGraceExpired) {
                        buzzerGraceTimer -= dt
                        if (buzzerGraceTimer <= 0f) {
                            hasBuzzerBeaterGraceExpired = true
                        }
                    }

                    if (!isActivelyDragging || hasBuzzerBeaterGraceExpired) {
                        if (blitzTerminalSequenceState.phase == BlitzTerminalPhase.RUNNING) {
                            blitzTerminalSequenceState.phase = BlitzTerminalPhase.FREEZE_STASIS
                            blitzTerminalSequenceState.sequenceElapsedSec = 0f
                            isTouchLocked = true
                            trauma = 0.55f
                            SfxManager.playSfx(SfxType.MEGA_BLITZ)
                        } else if (blitzTerminalSequenceState.phase == BlitzTerminalPhase.FREEZE_STASIS) {
                            blitzTerminalSequenceState.sequenceElapsedSec += dt
                            if (blitzTerminalSequenceState.sequenceElapsedSec >= blitzTerminalSequenceState.freezeDurationSec) {
                                blitzTerminalSequenceState.phase = BlitzTerminalPhase.BOARD_SWEEP
                                blitzTerminalSequenceState.sequenceElapsedSec = 0f
                                SfxManager.playSfx(SfxType.LASER_SWEEP)
                            }
                        } else if (blitzTerminalSequenceState.phase == BlitzTerminalPhase.BOARD_SWEEP) {
                            blitzTerminalSequenceState.sequenceElapsedSec += dt
                            if (blitzTerminalSequenceState.sequenceElapsedSec >= blitzTerminalSequenceState.sweepDurationSec) {
                                blitzTerminalSequenceState.phase = BlitzTerminalPhase.DEBRIEF_MOUNTED
                                activeMilestoneBanner.isActive = false
                                vfxPool.clearAll()
                                juiceFx.clearAll()
                                spriteVfxEngine.clearAll()
                                agslVfxEngine.clearAll()
                                scorePopupManager.clearAll()
                                isEnginePaused = true
                                onGameOver?.invoke()
                            }
                        }
                    }
                } else {
                    buzzerGraceTimer = 0.5f
                    hasBuzzerBeaterGraceExpired = false
                    blitzTerminalSequenceState.phase = BlitzTerminalPhase.RUNNING
                    blitzTerminalSequenceState.sequenceElapsedSec = 0f
                }
            }
        }

        val rootSaveCount = canvas.save()
        try {
            val settings = settingsManager.settingsState.value
            renderer.render(
                canvas = canvas,
                engine = engine,
                adventureGrid = adventureBoard.grid,
                hazardGrid = progressionEngine.hazardGrid,
                bossThreatState = progressionEngine.bossState,
                bossBattleState = bossEngine.state,
                bossEngineState = bossEngine.state,
                blitzEngine = blitzEngine,
                glitchEngine = glitchEngine,
                dragState = interactionHandler.dragState,
                boardRect = boardRect,
                dockSlotBounds = dockSlotBounds,
                dockShapes = dockShapes,
                cellSize = interactionHandler.cellSize,
                cellSpacing = interactionHandler.cellSpacing,
                dockCellSizePx = (currentCellSizePx * 0.70f).toInt(),
                activeThemeKey = activeThemeKey,
                textureCache = textureCache,
                vfxPool = vfxPool,
                vfxRenderer = vfxRenderer,
                spriteVfxEngine = spriteVfxEngine,
                agslVfxEngine = agslVfxEngine,
                warpVortexFx = warpVortexFx,
                juiceFx = juiceFx,
                scorePopupManager = scorePopupManager,
                particleSystem = particleSystem,
                overdriveFx = overdriveFx,
                glitchSpriteVfx = glitchSpriteVfx,
                sectorCoreRenderer = sectorCoreRenderer,
                comboStreak = engine.comboManager.currentStreak,
                comboState = engine.comboManager.currentState,
                graceMovesRemaining = engine.comboManager.graceMovesRemaining,
                maxGraceMoves = engine.comboManager.maxGraceMoves,
                activeAugments = activeAugments,
                isAdventureModeActive = isAdventureModeActive,
                isGlitchModeActive = isGlitchModeActive,
                isTimeBlitzModeActive = isTimeBlitzModeActive,
                isClashModeActive = isClashModeActive,
                isCurrentStageBoss = isAdventureModeActive && ((adventureBoard.activeBlueprint?.levelNumber ?: 0) % 9 == 0),
                trauma = if (settings.isScreenShakeEnabled) trauma else 0f,
                boardFillRatio = engine.getOccupiedRatio(),
                activeMilestoneBanner = activeMilestoneBanner,
                landingStartTimes = landingStartTimes,
                canPieceFit = pieceFitChecker,
                warpController = warpController,
                solarCrossLaserController = solarCrossLaserController,
                abyssalNovaController = abyssalNovaController,
                sectorId = if (isAdventureModeActive) (adventureBoard.activeBlueprint?.sectorId ?: 1) else 1,
                now = animationTimeMs,
                dt = dt,
                blitzTerminalSequenceState = blitzTerminalSequenceState,
                activePreloaderElapsedMs = activePreloaderElapsedMs,
                isRebootLockoutActive = isRebootLockoutActive,
                rebootTimerSec = rebootTimerSec,
                isReducedFlash = settings.isReducedFlashEnabled,
                wallClockNowMs = now,
                reserveSlotBounds = reserveSlotBounds,
                reservedShape = reservedShape,
                isReserveEnabled = isPhaseReserveSupported,
                reserveCooldownRefills = reserveCooldownRefills,
                isHoveringReserve = interactionHandler.isHoveringReserveSlot,
                reserveSwapAnimStartMs = reserveSwapAnimStartMs,
                walkthroughStep = walkthroughStep
            )

            if (isClashModeActive) {
                if (liveStartEpochMs > 0L) {
                    ghostDuelEngine.updateLiveTimer(startEpochMs = liveStartEpochMs, totalSeconds = liveClashDurationSec)
                }
            }
        } catch (e: Throwable) {
            Log.e("GridSurgeGameView", "Non-fatal rendering exception caught: ${e.message}", e)
        } finally {
            canvas.restoreToCount(rootSaveCount)
        }

        if (!isEnginePaused) {
            trauma = (trauma - dt * 3.2f).coerceAtLeast(0f)
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        interactionHandler.dockShapes = dockShapes
        return interactionHandler.handleTouchEvent(event)
    }

    // --- InteractionListener Implementation ---
    override fun onCommitDrop(shape: PolyShape, slotIndex: Int, col: Int, row: Int) {
        if (!isAdventureModeActive && !isTimeBlitzModeActive && !isGlitchModeActive && !isClashModeActive) {
            if (walkthroughStep == 1 && (col != 3 || row != 3 || shape.offsets.size != 1)) {
                SfxManager.playSfx(SfxType.INVALID_MOVE)
                val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                val tx = boardRect.left + interactionHandler.cellSpacing + 3f * stride + interactionHandler.cellSize * 0.5f
                val ty = boardRect.top + interactionHandler.cellSpacing + 3f * stride + interactionHandler.cellSize * 0.5f
                juiceCoordinator.spawnPopup(tx, ty, "DROP 1x1 AT CENTER!", 0xFF00E5FF.toInt(), animationTimeMs)
                invalidate()
                return
            }
            if (walkthroughStep == 2 && (col != 3 || row != 5 || shape.offsets.size != 2)) {
                SfxManager.playSfx(SfxType.INVALID_MOVE)
                val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                val tx = boardRect.left + interactionHandler.cellSpacing + 3.5f * stride + interactionHandler.cellSize * 0.5f
                val ty = boardRect.top + interactionHandler.cellSpacing + 5f * stride + interactionHandler.cellSize * 0.5f
                juiceCoordinator.spawnPopup(tx, ty, "DROP 1x2 IN GOLD POCKET!", 0xFFFFD600.toInt(), animationTimeMs)
                invalidate()
                return
            }
        }

        movesPlayedThisStage++

        // 1. Tick Spawners
        when {
            isAdventureModeActive -> adventureController.spawner.onMoveCommitted()
            isTimeBlitzModeActive -> blitzController.spawner.onMoveCommitted()
            isGlitchModeActive -> glitchController.spawner.onMoveCommitted()
            else -> classicController.spawner.onMoveCommitted()
        }

        if (shape.specialType == SpecialBlockType.NOVA_CORE_EXPLOSION) {
            SfxManager.playPlacementSound(isSpecial = true)
            if (slotIndex == InteractionHandler.RESERVE_SLOT_INDEX) {
                reservedShape = null
                interactionHandler.reservedShape = null
            } else if (slotIndex >= 0) {
                consumePiece(slotIndex)
            }
            handleAbyssalNovaDetonation(col, row)
        } else if (shape.specialType == SpecialBlockType.QUANTUM_WARP_VORTEX) {
            SfxManager.playSfx(SfxType.WARP_VORTEX)
            if (slotIndex == InteractionHandler.RESERVE_SLOT_INDEX) {
                reservedShape = null
                interactionHandler.reservedShape = null
            } else if (slotIndex >= 0) {
                consumePiece(slotIndex)
            }
            handleWarpBlockDetonation(col, row, shape.color)
            if (isAdventureModeActive) {
                relicManager?.resetEnergy()
                runState.consumeWarp()
                // Chrono Burst is a FREE ACTION (+2 bonus moves!)
                adventureBoard.movesRemaining += 2
                notifyAdventureState()
            }
        } else if (shape.specialType == SpecialBlockType.CATALYST_CROSSHAIR) {
            SfxManager.playPlacementSound(isSpecial = true)
            if (slotIndex == InteractionHandler.RESERVE_SLOT_INDEX) {
                reservedShape = null
                interactionHandler.reservedShape = null
            } else if (slotIndex >= 0) {
                consumePiece(slotIndex)
            }
            handleCatalystCrosshairDetonation(col, row)
        } else {
            val isFromReserve = slotIndex == InteractionHandler.RESERVE_SLOT_INDEX
            if (!isFromReserve && slotIndex !in 0..2) return
            // Track drop cell pixel coordinates: Offset 1 cell UP and 1 cell RIGHT on boardRect
            val targetRow = (row - 1).coerceAtLeast(0)
            val targetCol = (col + 1).coerceAtMost(7)
            lastDropPxX = boardRect.left + (targetCol + 0.5f) * currentCellSizePx
            lastDropPxY = boardRect.top + (targetRow + 0.5f) * currentCellSizePx

            // Commit drop (GridEngine places cell colors and evaluates line clears + pulse nodes)
            val placedCoords = shape.offsets.map { offset -> Pair(col + offset.x, row + offset.y) }
            val result = if (isFromReserve) {
                reservedShape = null
                interactionHandler.reservedShape = null
                engine.placeExternalShape(shape, col, row)
            } else {
                engine.placeShape(slotIndex, col, row)
            }
            if (isFromReserve) {
                SfxManager.playPhaseReserveSwap(isDeployingFromReserve = true)
            } else if (result.totalLines == 0) {
                SfxManager.playPlacementSound(isSpecial = shape.specialType != SpecialBlockType.NONE, skinId = activeThemeKey)
            } else {
                SfxManager.triggerHaptic(HapticType.LIGHT_TICK)
            }
            juiceCoordinator.onPiecePlaced(placedCoords, shape.color)

            // Record telemetry for replay theater
            MatchTelemetryRecorder.logPlayerMove(
                slotIndex = slotIndex,
                shapeId = shape.id.hashCode(),
                targetRow = row,
                targetCol = col,
                occupiedOffsets = shape.offsets.map { Pair(it.y, it.x) },
                colorInt = shape.color,
                linesCleared = result.totalLines,
                scoreAfterMove = engine.score,
                comboStreak = engine.comboManager.currentStreak
            )

            if (isAdventureModeActive) {
                val hasWarp = runState.hasAugment(com.example.gridsurge.features.adventure.model.AugmentType.WARP_INJECTOR)
                relicManager?.onPiecePlaced(engine.getOccupiedRatio(), hasWarpInjector = hasWarp)
            }
            if (!isFromReserve) {
                consumePiece(slotIndex)
            } else if (dockShapes.all { it == null }) {
                replenishDock()
            }
            completeCommitCycle(result, placedCoords)

            // 2. Tick Board state AFTER resolution (allows "last move" saves)
            if (isAdventureModeActive) {
                adventureBoard.onMoveCommitted(elapsedSeconds)
                val isCrit = adventureBoard.isAnyFurnaceCritical()
                runState.isPityActive = isCrit
                runState.isCriticalState = isCrit
            }
        }
        notifyAdventureState()
    }

    override fun onInvalidMove() {}
    override fun requestInvalidate() { invalidate() }
    override fun triggerHaptic(constant: Int) {
        if (!SfxManager.isHapticsMuted) performHapticFeedback(constant)
    }
    override fun isJammed(slotIndex: Int) = slotIndex in 0..2 && bossEngine.state.jammedSlotIndex == slotIndex
    override fun getFlatGrid() = IntArray(64) { if (engine.getGridValue(it % 8, it / 8) == 0) 0 else 1 }
    override fun getHazardGrid() = progressionEngine.hazardGrid
    override fun isInteractionLocked() = isEnginePaused || matchPhase == MatchPhase.STAGE_COMPLETED || isObjectiveMet || isTouchLocked
    override fun getCurrentTimeMs() = animationTimeMs
    override fun getComboStreak(): Int = engine.comboManager.currentStreak
    override fun getComboMultiplier(): Int = engine.comboManager.comboMultiplier
    override fun isTimeBlitzMode(): Boolean = isTimeBlitzModeActive
    override fun isTimeBlitzFeverActive(): Boolean = isTimeBlitzModeActive && blitzEngine.isFeverActive
    override fun canSwapPhaseReserve(): Boolean = isPhaseReserveSupported && reserveCooldownRefills == 0
    override fun onSwapPhaseReserve(sourceDockSlotIndex: Int): Boolean {
        if (!canSwapPhaseReserve()) {
            SfxManager.playSfx(SfxType.INVALID_MOVE)
            return false
        }

        if (sourceDockSlotIndex == InteractionHandler.RESERVE_SLOT_INDEX) {
            val parked = reservedShape ?: return false
            val emptyIdx = dockShapes.indexOfFirst { it == null }
            if (emptyIdx >= 0) {
                dockShapes[emptyIdx] = parked
                reservedShape = null
            } else {
                val displaced = dockShapes[2]
                dockShapes[2] = parked
                reservedShape = displaced
            }
        } else if (sourceDockSlotIndex in 0..2) {
            val trayShape = dockShapes[sourceDockSlotIndex] ?: return false
            if (isJammed(sourceDockSlotIndex)) {
                SfxManager.playSfx(SfxType.INVALID_MOVE)
                return false
            }
            val prevReserved = reservedShape
            reservedShape = trayShape
            dockShapes[sourceDockSlotIndex] = prevReserved
        } else {
            return false
        }

        interactionHandler.reservedShape = reservedShape
        syncDockFromEngine()
        reserveCooldownRefills = 2
        reserveSwapAnimStartMs = animationTimeMs

        SfxManager.playPhaseReserveSwap(isDeployingFromReserve = false)
        if (!reserveSlotBounds.isEmpty) {
            juiceFx.spawnLandingShockwave(reserveSlotBounds.centerX(), reserveSlotBounds.centerY(), 0xFFEA80FC.toInt())
            val srcX = if (sourceDockSlotIndex in 0..2 && !dockSlotBounds[sourceDockSlotIndex].isEmpty) {
                dockSlotBounds[sourceDockSlotIndex].centerX()
            } else {
                boardRect.centerX()
            }
            val srcY = if (sourceDockSlotIndex in 0..2 && !dockSlotBounds[sourceDockSlotIndex].isEmpty) {
                dockSlotBounds[sourceDockSlotIndex].centerY()
            } else {
                boardRect.bottom
            }
            agslVfxEngine.spawnPhasePortal(
                fromX = srcX,
                fromY = srcY,
                toX = reserveSlotBounds.centerX(),
                toY = reserveSlotBounds.centerY(),
                color = 0xFFEA80FC.toInt()
            )
        }
        juiceCoordinator.spawnPopup(
            boardRect.centerX(),
            boardRect.bottom - 24f * density,
            "PHASE RESERVE SWAPPED",
            0xFFEA80FC.toInt(),
            animationTimeMs
        )

        if (dockShapes.all { it == null }) {
            replenishDock(skipCooldownDecrement = true)
        }
        checkGameOverOrVictory()
        invalidate()
        return true
    }

    // --- AdventureEventListener Implementation ---
    override fun onSectorInitialized(initialHp: Int, totalCores: Int) {
        runState.isWarpUnlocked = highestSectorCleared >= 1
        for (r in 0 until 8) for (c in 0 until 8) engine.setGridValue(c, r, adventureBoard.grid[r][c].toCellTypeValue())
    }

    override fun onCoresCracked(crackedCells: List<GridCell>) {
        crackedCells.forEach { cell ->
            engine.setGridValue(cell.col, cell.row, cell.toCellTypeValue())
            if (cell.coreIntegrity == CoreIntegrity.DESTROYED) {
                spawnShatterVfx(cell)
                if (isAdventureModeActive && (adventureBoard.activeBlueprint?.levelNumber ?: 0) % 9 == 0) bossEngine.onPylonsDestroyed(setOf(cell.row * 8 + cell.col))
            }
        }
    }

    override fun onCoreWaveSpawned(newCores: List<GridCell>) {
        newCores.forEach { engine.setGridValue(it.col, it.row, it.toCellTypeValue()) }
    }

    override fun onCrossBlastTriggered(originRow: Int, originCol: Int, clearedCells: List<GridCell>) {}
    override fun onBossDamaged(currentHp: Int, damageDealt: Int) { juiceCoordinator.spawnPopup(boardRect.centerX(), boardRect.centerY(), "-$damageDealt% HP", Color.RED, animationTimeMs) }
    override fun onCoreCountUpdated(remainingCores: Int) {}
    override fun onMilestoneReached(percent: Int) {
        if (isAdventureModeActive && ((adventureBoard.activeBlueprint?.levelNumber ?: 0) % 9 == 0)) return
        activeMilestoneBanner.isActive = true
        activeMilestoneBanner.text = "$percent% SYNC"
        activeMilestoneBanner.startTimeMs = animationTimeMs
    }
    override fun onTimeRefundAwarded(seconds: Int) { matchTimer.refundSeconds(seconds) }
    override fun onClutchDefuse(row: Int, col: Int) {
        val rx = boardRect.left + (col + 0.5f) * currentCellSizePx
        val ry = boardRect.top + (row + 0.5f) * currentCellSizePx
        juiceCoordinator.spawnPopup(rx, ry, "CLUTCH DEFUSE", Color.parseColor("#FFD600"), animationTimeMs)
        currentScore += 1000
        engine.score = currentScore
        SfxManager.playSfx(SfxType.MEGA_BLITZ)
    }
    override fun onLockedCipherHit(row: Int, col: Int) {
        val rx = boardRect.left + (col + 0.5f) * currentCellSizePx
        val ry = boardRect.top + (row + 0.5f) * currentCellSizePx
        juiceCoordinator.spawnPopup(rx, ry, "LOCKED // 2x COMBO", Color.parseColor("#FF1744"), animationTimeMs)
        SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.45f)
    }
    override fun onCriticalMeltdownExplosion(row: Int, col: Int, onFinished: () -> Unit) {
        isTouchLocked = true
        trauma = 1.0f

        val rect = RectF()
        calculateCellRect(row, col, interactionHandler.cellSize, interactionHandler.cellSpacing, boardRect, rect)

        // Large explosion VFX
        agslVfxEngine.spawnRadialBlast(
            cx = rect.centerX(),
            cy = rect.centerY(),
            maxRadius = interactionHandler.cellSize * 2.8f,
            colorA = 0xFFFF1744.toInt(),
            colorB = 0xFFFFD600.toInt(),
            style = BlastVfxStyle.SUPERNOVA_FLARE,
            intensity = 1.9f,
            isCrossIntersection = false,
            durationSec = 0.55f
        )
        agslVfxEngine.spawnCellShards(rect.centerX(), rect.centerY(), interactionHandler.cellSize, Color.RED, count = 24)
        juiceCoordinator.spawnBurstParticles(rect.centerX(), rect.centerY(), Color.RED, 40)

        SfxManager.playSfx(SfxType.EMP_SHOCKWAVE)
        SfxManager.playVox(VoxAction.GRID_CRITICAL)

        mainScope.launch {
            delay(800L)
            isTouchLocked = false
            onFinished()
        }
    }
    override fun onRelicArsenalInjected(specialType: SpecialBlockType) { dockShapes[2] = PolyominoCatalog.instantiateSpecial(specialType); engine.dock[2] = dockShapes[2]; syncDockFromEngine() }
    override fun onSlagTransmutationTriggered(originRow: Int, originCol: Int, clearedSlag: List<GridCell>) {
        engine.setGridValue(originCol, originRow, CellType.STANDARD_BLOCK.id)
        engine.setCellColor(originCol, originRow, 9)
        juiceCoordinator.triggerSlagTransmutationVfx(
            originRow = originRow,
            originCol = originCol,
            clearedCoords = clearedSlag.map { it.col to it.row }
        )
    }
    override fun onSupernovaCollapseTriggered(originRow: Int, originCol: Int) {
        juiceCoordinator.triggerSupernovaCollapseVfx(originRow, originCol)
    }
    override fun onCoreHitRegistered(row: Int, col: Int, isWarp: Boolean) = if (isAdventureModeActive) progressionEngine.registerCoreHit(row, col, isWarp) else true
    override fun onCoreNeutralized(row: Int, col: Int) {
        if (isAdventureModeActive) {
            progressionEngine.onPylonNeutralized(row, col)
            if ((adventureBoard.activeBlueprint?.levelNumber ?: 0) % 9 == 0) {
                bossEngine.onPylonsDestroyed(setOf(row * 8 + col))
            }
        }
    }
    override fun onSectorVictory(stars: Int, elapsed: Int) { handleVictory(elapsed) }
    override fun onSectorDefeat() { onStageDefeat?.invoke() }

    // --- Private Helpers ---
    private fun consumePiece(idx: Int) {
        if (idx in 0..2) { dockShapes[idx] = null; engine.dock[idx] = null }
        smartAdPacingEngine.recordPiecePlaced()
        if (dockShapes.all { it == null }) {
            if (isClashModeActive && livePieceStream != null) {
                replenishLiveSeededDock()
            } else {
                checkSmartAdOrReplenishDock()
            }
        }
    }

    private fun checkSmartAdOrReplenishDock() {
        if (isAdBreakPending) return
        val jammerActive = FirewallJammerManager.getInstance(context).isInterstitialBlocked()
        val eligibility = smartAdPacingEngine.evaluateEligibility(
            isNoAdsOwned = isNoAdsOwned || jammerActive,
            isRankedOrPvP = isClashModeActive,
            activeComboStreak = engine.comboManager.currentStreak,
            isDraggingPiece = interactionHandler.dragState.isDragging
        )

        if (eligibility == AdEligibilityResult.ELIGIBLE) {
            val activity = context as? Activity
            if (activity != null) {
                adPreloaderJob?.cancel()
                isAdBreakPending = true
                onAdBreakStateChanged?.invoke(true)
                isTouchLocked = true
                isEnginePaused = true
                activePreloaderElapsedMs = 1L

                adPreloaderJob = mainScope.launch {
                    val startTime = SystemClock.elapsedRealtime()
                    while (isActive && SystemClock.elapsedRealtime() - startTime < 1200L) {
                        activePreloaderElapsedMs = (SystemClock.elapsedRealtime() - startTime).coerceAtLeast(1L)
                        postInvalidateOnAnimation()
                        delay(16L)
                    }

                    activePreloaderElapsedMs = 0L
                    AdManager.showInterstitialAd(
                        activity = activity,
                        isNoAdsPurchased = isNoAdsOwned,
                        onAdShown = {
                            smartAdPacingEngine.recordInterstitialShown()
                        },
                        onAdDismissed = {
                            isAdBreakPending = false
                            adPreloaderJob = null
                            onAdBreakStateChanged?.invoke(false)
                            replenishDock()
                            lastRealTimeMs = SystemClock.elapsedRealtime()
                            lastFrameTime = System.nanoTime()
                            isTouchLocked = false
                            isEnginePaused = false
                            checkGameOverOrVictory()
                            postInvalidateOnAnimation()
                        }
                    )
                }
                return
            }
        }

        replenishDock()
    }

    private fun replenishDock(skipCooldownDecrement: Boolean = false) {
        if (!skipCooldownDecrement && reserveCooldownRefills > 0) {
            reserveCooldownRefills--
        }
        val occupancy = engine.getOccupiedRatio()
        val streak = engine.comboManager.currentStreak
        val boardMask = BitboardFeasibilityEngine.calculateBoardMask(engine.getGridArray())

        val newTray = when {
            isAdventureModeActive -> {
                val gridArray = engine.getGridArray()
                val cores = adventureBoard.grid.flatMapIndexed { r, row ->
                    row.mapIndexedNotNull { c, cell ->
                        if (cell.isCore && cell.coreIntegrity != com.example.gridsurge.game.model.CoreIntegrity.DESTROYED) Pair(r, c) else null
                    }
                }
                val sectorId = adventureBoard.activeBlueprint?.sectorId ?: 1
                val movesRemaining = adventureBoard.movesRemaining
                adventureController.spawner.generateTacticalTray(
                    grid = gridArray,
                    activeCores = cores,
                    sectorId = sectorId,
                    movesRemaining = movesRemaining,
                    boardOccupancy = occupancy,
                    comboStreak = streak,
                    boardMask = boardMask
                )
            }
            isTimeBlitzModeActive -> blitzController.spawner.nextTray(occupancy, streak, boardMask)
            isGlitchModeActive -> glitchController.spawner.nextTray(occupancy, streak, boardMask)
            else -> classicController.spawner.nextTray(occupancy, streak, boardMask)
        }

        for (i in 0 until 3) {
            dockShapes[i] = newTray.getOrNull(i)
            engine.dock[i] = dockShapes[i]
        }
        syncDockFromEngine()
    }

    private fun syncDockFromEngine() {
        for (i in 0 until 3) engine.dock[i] = dockShapes[i]
    }

    private fun completeCommitCycle(result: ClearResult, placedCoords: List<Pair<Int, Int>> = emptyList()) {
        maxSimultaneousLinesCleared = maxOf(maxSimultaneousLinesCleared, result.totalLines)
        maxComboStreakInStage = maxOf(maxComboStreakInStage, engine.comboManager.currentStreak)

        var displayResult = result
        if (isTimeBlitzModeActive) {
            val wasExpiredBeforeDrop = blitzEngine.isTimeExpired
            currentScore = blitzController.processMove(result, engine.comboManager.currentStreak, animationTimeMs)
            engine.score = currentScore
            if (result.totalLines > 0) {
                displayResult = result.copy(pointsEarned = blitzController.lastMoveScoreDelta.toInt())
                if (wasExpiredBeforeDrop) {
                    if (!blitzEngine.isTimeExpired) {
                        blitzTerminalSequenceState.phase = BlitzTerminalPhase.RUNNING
                        blitzTerminalSequenceState.sequenceElapsedSec = 0f
                        buzzerGraceTimer = 0.5f
                        hasBuzzerBeaterGraceExpired = false
                        isTouchLocked = false
                        elapsedSeconds = blitzEngine.secondsRemaining.toInt()
                        notifyAdventureState()
                        trauma = 0.65f
                        juiceCoordinator.spawnPopup(
                            boardRect.centerX(),
                            boardRect.top + 54f * density,
                            "★ OVERTIME SAVED (+${blitzController.lastMoveSecondsRefunded}s)! ★",
                            Color.parseColor("#FFFFD600"),
                            animationTimeMs
                        )
                        SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                    } else {
                        juiceCoordinator.spawnPopup(
                            boardRect.centerX(),
                            boardRect.top + 44f * density,
                            "★ BUZZER BEATER! ★",
                            Color.parseColor("#FFFFD600"),
                            animationTimeMs
                        )
                        SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                    }
                }
            }
        }

        if (result.totalLines > 0) {
            if (result.totalLines >= 3) {
                triggerMicroHitStop(48L)
            }
            juiceCoordinator.onLinesCleared(
                result = displayResult,
                comboStreak = engine.comboManager.currentStreak,
                now = animationTimeMs,
                placedCoords = placedCoords,
                postClearGrid = engine.getGridArray(),
                activeThemeKey = activeThemeKey
            )
            onLinesCleared?.invoke(result.totalLines)
            val hasWarp = isAdventureModeActive && runState.hasAugment(com.example.gridsurge.features.adventure.model.AugmentType.WARP_INJECTOR)
            relicManager?.onLinesCleared(result.totalLines, engine.comboManager.currentStreak, engine.getOccupiedRatio(), hasWarpInjector = hasWarp)
        }

        if (isAdventureModeActive) {
            adventureController.processMove(result, elapsedSeconds, currentScore)

            // --- Neural Augment / Skill Execution ---
            if (result.totalLines > 0) {
                // MOLTEN HARVEST: Multi-line clears grant +2.5x score multiplier
                if (result.totalLines >= 2 && runState.hasAugment(AugmentType.MOLTEN_HARVEST)) {
                    val bonusScore = (result.pointsEarned * 1.5f).toLong()
                    currentScore += bonusScore
                    engine.score = currentScore
                    juiceCoordinator.triggerMoltenHarvestVfx()
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(), boardRect.centerY(),
                        "+$bonusScore // MOLTEN HARVEST", Color.parseColor("#FFD600"), animationTimeMs
                    )
                }

                // CHRONO SIPHON: Multi-line clears refund +10s
                if (result.totalLines >= 2 && runState.hasAugment(AugmentType.CHRONO_SIPHON)) {
                    matchTimer.refundSeconds(10)
                    juiceCoordinator.triggerChronoSiphonVfx()
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(), boardRect.centerY(),
                        "+10s // CHRONO SIPHON", Color.parseColor("#00E5FF"), animationTimeMs
                    )
                }

                // CARDINAL OVERCLOCK & KINETIC BURST
                val payload = com.example.gridsurge.game.engine.OverclockExecutionEngine.resolvePostClearAugments(
                    result, runState, engine, adventureBoard, elapsedSeconds, placedCoords
                )

                val overclockBonusLines = if (runState.hasAugment(AugmentType.CARDINAL_OVERCLOCK)) payload.bonusLinesCleared else 0
                if (overclockBonusLines > 0) {
                    val effectiveLinesCleared = result.totalLines + overclockBonusLines
                    maxSimultaneousLinesCleared = maxOf(maxSimultaneousLinesCleared, effectiveLinesCleared)
                }

                if (payload.pointsAwarded > 0) {
                    currentScore += payload.pointsAwarded
                    engine.score = currentScore
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(), boardRect.centerY(),
                        "+${payload.pointsAwarded} // OVERCLOCK BURST", Color.parseColor("#00E5FF"), animationTimeMs
                    )
                }

                if (payload.secondaryLaserRows.isNotEmpty() || payload.secondaryLaserCols.isNotEmpty()) {
                    SfxManager.playSfx(SfxType.LASER_SWEEP)
                    juiceCoordinator.triggerShake(0.3f)

                    val rowsMask = payload.secondaryLaserRows.fold(0) { mask, r -> mask or (1 shl r) }
                    val colsMask = payload.secondaryLaserCols.fold(0) { mask, c -> mask or (1 shl c) }
                    juiceCoordinator.spawnLaserVfx(rowsMask, colsMask, Color.parseColor("#00E5FF"))
                }
            }

            // --- Phase Resonance Engine Logic ---
            val totalLines = result.totalLines
            if (totalLines > 0) {
                // Base Energy
                var baseEnergy = when (totalLines) {
                    1 -> 15f
                    2 -> 35f
                    else -> 60f
                }
                if (runState.hasAugment(com.example.gridsurge.features.adventure.model.AugmentType.WARP_INJECTOR)) {
                    baseEnergy *= 1.5f
                }
                // Streak Multiplier: base * (1 + 0.5 * (streak-1))
                val streakMult = 1.0f + (0.5f * (engine.comboManager.currentStreak - 1))
                runState.addResonance(baseEnergy * streakMult)
            } else {
                // Decay on non-clear
                runState.applyDecay()
            }

            // Desperation Pulse
            if (engine.getOccupiedRatio() >= AdventureRunState.DANGER_OCCUPANCY_THRESHOLD) {
                runState.addResonance(AdventureRunState.DESPERATION_PULSE_ENERGY)
            }
        }

        // --- MISSION & DIRECTIVE PROGRESS DISPATCH ---
        onDirectiveEvent?.invoke("dir_place_blocks", 1)
        if (result.totalLines > 0) {
            totalLinesInMatch += result.totalLines
            maxComboInMatch = maxOf(maxComboInMatch, engine.comboManager.currentStreak)
            onMissionEvent?.invoke(QuestType.LINES, result.totalLines)
            if (result.totalLines >= 2) {
                onDirectiveEvent?.invoke("dir_clear_lines", 1)
            }
            // Defuse Stasis Jammers on cleared rows or columns
            for (r in result.clearedRows) {
                for (c in 0..7) {
                    if (progressionEngine.hazardGrid[r][c].hazardType == AdventureHazardType.EMP_LOCK) {
                        progressionEngine.hazardGrid[r][c] = HazardCellState(hazardType = AdventureHazardType.NONE)
                        val cx = boardRect.left + (c + 0.5f) * currentCellSizePx
                        val cy = boardRect.top + (r + 0.5f) * currentCellSizePx
                        juiceCoordinator.spawnPopup(cx, cy, "JAMMER DEFUSED!", Color.parseColor("#FFD600"), animationTimeMs)
                        SfxManager.playSfx(SfxType.CORE_EXPLOSION)
                    }
                }
            }
            for (c in result.clearedCols) {
                for (r in 0..7) {
                    if (progressionEngine.hazardGrid[r][c].hazardType == AdventureHazardType.EMP_LOCK) {
                        progressionEngine.hazardGrid[r][c] = HazardCellState(hazardType = AdventureHazardType.NONE)
                        val cx = boardRect.left + (c + 0.5f) * currentCellSizePx
                        val cy = boardRect.top + (r + 0.5f) * currentCellSizePx
                        juiceCoordinator.spawnPopup(cx, cy, "JAMMER DEFUSED!", Color.parseColor("#FFD600"), animationTimeMs)
                        SfxManager.playSfx(SfxType.CORE_EXPLOSION)
                    }
                }
            }
            val vectorEvents = mutableListOf<ClearedLineEvent>()
            result.clearedRows.forEach { r ->
                vectorEvents.add(ClearedLineEvent(index = r, isRow = true, colorLong = 0xFF00E5FFL, progress = 0f))
            }
            result.clearedCols.forEach { c ->
                vectorEvents.add(ClearedLineEvent(index = c, isRow = false, colorLong = 0xFF00E5FFL, progress = 0f))
            }
            if (vectorEvents.isNotEmpty()) {
                onVectorLineClear?.invoke(vectorEvents)
            }
            if (result.totalLines >= 3) {
                val originX: Float
                val originY: Float
                if (placedCoords.isNotEmpty()) {
                    var sumCol = 0f
                    var sumRow = 0f
                    for (i in placedCoords.indices) {
                        sumCol += placedCoords[i].first
                        sumRow += placedCoords[i].second
                    }
                    val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                    originX = boardRect.left + interactionHandler.cellSpacing + (sumCol / placedCoords.size) * stride + interactionHandler.cellSize * 0.5f
                    originY = boardRect.top + interactionHandler.cellSpacing + (sumRow / placedCoords.size) * stride + interactionHandler.cellSize * 0.5f
                } else {
                    originX = boardRect.centerX()
                    originY = boardRect.centerY()
                }
                triggerMicroHitStop(40L) // 40ms freeze-frame impact
                juiceFx.triggerNeonFractureFlash(
                    originX = originX,
                    originY = originY,
                    boardRect = boardRect,
                    color = Color.parseColor("#00E5FF"),
                    nowMs = SystemClock.uptimeMillis(),
                    durationMs = 155L
                )
            }

            // Pulse Node Detonation (synchronous board state + staggered 90ms chain reaction waves)
            if (result.detonatedPulseNodes.isNotEmpty()) {
                for (i in result.detonatedPulseNodes.indices) {
                    val pIdx = result.detonatedPulseNodes[i]
                    val pr = pIdx / 8
                    val pc = pIdx % 8

                    for (dr in -1..1) {
                        for (dc in -1..1) {
                            val nr = pr + dr
                            val nc = pc + dc
                            if (nr !in 0..7 || nc !in 0..7) continue
                            if (progressionEngine.hazardGrid[nr][nc].hazardType == AdventureHazardType.EMP_LOCK) {
                                progressionEngine.hazardGrid[nr][nc] = HazardCellState(hazardType = AdventureHazardType.NONE)
                            }
                            if (isAdventureModeActive &&
                                !result.clearedRows.contains(nr) &&
                                !result.clearedCols.contains(nc) &&
                                adventureBoard.grid[nr][nc].isCore &&
                                adventureBoard.grid[nr][nc].coreIntegrity != CoreIntegrity.DESTROYED
                            ) {
                                val cell = adventureBoard.grid[nr][nc]
                                val destroyed = adventureBoard.applyPulseBlastDamageAt(nr, nc, elapsedSeconds)
                                engine.setGridValue(nc, nr, cell.toCellTypeValue())
                                if (destroyed) {
                                    spawnShatterVfx(cell)
                                }
                            }
                        }
                    }
                }

                if (isGlitchModeActive && result.pulseCrossClearedCells.isNotEmpty()) {
                    val purgedByPulse = glitchEngine.purgeInfectedIndices(result.pulseCrossClearedCells.map { it.y * 8 + it.x })
                    if (purgedByPulse > 0) {
                        onDirectiveEvent?.invoke("dir_anomaly_seed", glitchEngine.totalPurgedCount)
                    }
                }

                val waves = result.pulseDetonationWaves.sortedBy { it.waveDepth }
                val waveZero = waves.filter { it.waveDepth == 0 }
                val chainedWaves = waves.filter { it.waveDepth >= 1 }
                val currentCombo = engine.comboManager.currentStreak

                if (waveZero.isNotEmpty()) {
                    val firstNode = waveZero.first().nodeIndex
                    val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                    val originX = boardRect.left + interactionHandler.cellSpacing + (firstNode % 8) * stride + interactionHandler.cellSize * 0.5f
                    val originY = boardRect.top + interactionHandler.cellSpacing + (firstNode / 8) * stride + interactionHandler.cellSize * 0.5f
                    triggerMicroHitStop(38L)
                    juiceFx.triggerNeonFractureFlash(
                        originX = originX,
                        originY = originY,
                        boardRect = boardRect,
                        color = 0xFFFFD600.toInt(),
                        nowMs = SystemClock.uptimeMillis(),
                        durationMs = 165L
                    )
                    waveZero.forEach { wave ->
                        juiceCoordinator.triggerPulseChainWaveVfx(
                            nodeIndex = wave.nodeIndex,
                            waveDepth = 0,
                            bonusPoints = wave.bonusPoints,
                            now = animationTimeMs,
                            activeThemeKey = activeThemeKey
                        )
                    }
                    SfxManager.playPulseChainShockwave(chainDepth = 0, comboStreak = currentCombo)
                    trauma = (trauma + 0.45f).coerceAtMost(1.0f)
                }

                if (chainedWaves.isNotEmpty()) {
                    val depthGroups = chainedWaves.groupBy { it.waveDepth }.toSortedMap()
                    pulseChainJob?.cancel()
                    pulseChainJob = mainScope.launch {
                        for ((depth, depthWaves) in depthGroups) {
                            delay(90L)
                            if (!isActive || matchPhase != MatchPhase.IN_PROGRESS) break
                            val leadNode = depthWaves.first().nodeIndex
                            val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                            val originX = boardRect.left + interactionHandler.cellSpacing + (leadNode % 8) * stride + interactionHandler.cellSize * 0.5f
                            val originY = boardRect.top + interactionHandler.cellSpacing + (leadNode / 8) * stride + interactionHandler.cellSize * 0.5f
                            val flashColor = if (depth >= 2) 0xFFFF4081.toInt() else 0xFF00E5FF.toInt()
                            juiceFx.triggerNeonFractureFlash(
                                originX = originX,
                                originY = originY,
                                boardRect = boardRect,
                                color = flashColor,
                                nowMs = SystemClock.uptimeMillis(),
                                durationMs = 150L
                            )
                            val sourceNode = waveZero.firstOrNull()?.nodeIndex ?: -1
                            depthWaves.forEach { wave ->
                                juiceCoordinator.triggerPulseChainWaveVfx(
                                    nodeIndex = wave.nodeIndex,
                                    waveDepth = depth,
                                    bonusPoints = wave.bonusPoints,
                                    now = animationTimeMs,
                                    activeThemeKey = activeThemeKey,
                                    sourceNodeIndex = sourceNode
                                )
                            }
                            SfxManager.playPulseChainShockwave(chainDepth = depth, comboStreak = currentCombo)
                            trauma = (trauma + 0.35f).coerceAtMost(1.0f)
                            postInvalidateOnAnimation()
                        }
                    }
                }
            }

            // Pulse Node Armed at Row+Col Intersection
            if (result.spawnedPulseNodes.isNotEmpty()) {
                val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                val firstNode = result.spawnedPulseNodes.first()
                val nr = firstNode / 8
                val nc = firstNode % 8
                val nx = boardRect.left + interactionHandler.cellSpacing + nc * stride + interactionHandler.cellSize * 0.5f
                val ny = boardRect.top + interactionHandler.cellSpacing + nr * stride + interactionHandler.cellSize * 0.5f
                juiceFx.spawnLandingShockwave(nx, ny, 0xFF00E5FF.toInt())
                SfxManager.playPulseNodeArmed()
                juiceCoordinator.spawnPopup(
                    nx,
                    ny,
                    "PULSE NODE ARMED",
                    0xFF00E5FF.toInt(),
                    animationTimeMs
                )
                onPulseNodeArmed?.invoke()
            }
        }
        if (engine.comboManager.currentStreak > 1) {
            onMissionEvent?.invoke(QuestType.COMBO, engine.comboManager.currentStreak)
        }
        if (engine.comboManager.currentStreak >= 3) {
            if (isPhaseReserveSupported) {
                onPhaseReserveUnlocked?.invoke()
                if (reserveCooldownRefills > 0) {
                    reserveCooldownRefills = 0
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(),
                        boardRect.bottom - 24f * density,
                        "PHASE RESERVE READY",
                        0xFFEA80FC.toInt(),
                        animationTimeMs
                    )
                }
            }
            if (!hasTriggeredFeverSurgeInCurrentStreak) {
                hasTriggeredFeverSurgeInCurrentStreak = true
                onDirectiveEvent?.invoke("dir_fever_surge", 1)
            }
        } else {
            hasTriggeredFeverSurgeInCurrentStreak = false
        }
        if (isGlitchModeActive && glitchEngine.totalPurgedCount > 0) {
            onDirectiveEvent?.invoke("dir_anomaly_seed", glitchEngine.totalPurgedCount)
        }

        if (isGlitchModeActive) {
            val placedIndices = placedCoords.map { (c, r) -> r * 8 + c }
            val stunnedIndices = glitchEngine.checkAdjacentContainmentStunIndices(placedIndices)
            if (stunnedIndices.isNotEmpty()) {
                SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.35f)
                val firstStun = stunnedIndices.first()
                val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
                val sx = boardRect.left + interactionHandler.cellSpacing + (firstStun % 8) * stride + interactionHandler.cellSize * 0.5f
                val sy = boardRect.top + interactionHandler.cellSpacing + (firstStun / 8) * stride + interactionHandler.cellSize * 0.5f
                val stunLabel = if (glitchEngine.activeMutator == DailyGlitchMutator.CRYO_LOCK) "CRYO STUN +2" else "STUNNED +1"
                juiceFx.spawnLandingShockwave(sx, sy, 0xFF00E5FF.toInt())
                juiceCoordinator.spawnPopup(
                    sx,
                    sy,
                    stunLabel,
                    0xFF00E5FF.toInt(),
                    animationTimeMs
                )
            }

            val turnResult = glitchController.processMove(result)
            if (turnResult.bonusPoints > 0L) {
                engine.score += turnResult.bonusPoints
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(),
                    boardRect.bottom - 28f * density,
                    "+${turnResult.bonusPoints} // ${glitchEngine.activeMutator.displayName}",
                    glitchEngine.activeMutator.colorInt,
                    animationTimeMs
                )
            }
            currentScore = engine.score

            val targetPurge = GlitchEngine.TARGET_PURGE_COUNT
            if (glitchEngine.totalPurgedCount >= targetPurge && !isObjectiveMet) {
                val purityPct = glitchEngine.purityPercent.coerceIn(0, 100)
                val purityBonus = purityPct * 50L
                lastGlitchPurityBonus = purityBonus
                if (purityBonus > 0L) {
                    engine.score += purityBonus
                    currentScore = engine.score
                    val bonusMsg = if (purityPct >= 100) "PERFECT CONTAINMENT +5,000" else "PURITY BONUS +$purityBonus"
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(),
                        boardRect.centerY(),
                        bonusMsg,
                        0xFF00FF66.toInt(),
                        animationTimeMs
                    )
                }
                isObjectiveMet = true
                isTouchLocked = true
                matchTimer.stop()
                onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
                notifyAdventureState()
                SfxManager.playSfx(SfxType.LEVEL_COMPLETE)
                SfxManager.playVox(VoxAction.OBJECTIVE_DONE)

                mainScope.launch {
                    delay(650L) // Allow line clear particle explosions & beam sweeps to finish animating
                    activeMilestoneBanner.isActive = false
                    vfxPool.clearAll()
                    juiceFx.clearAll()
                    spriteVfxEngine.clearAll()
                    agslVfxEngine.clearAll()
                    scorePopupManager.clearAll()
                    isEnginePaused = true
                    onGameOver?.invoke()
                }
                return
            }

            if (glitchEngine.currentWave > lastAnnouncedGlitchWave) {
                lastAnnouncedGlitchWave = glitchEngine.currentWave
                activeMilestoneBanner.isActive = true
                activeMilestoneBanner.text = if (lastAnnouncedGlitchWave >= 5) {
                    "FINAL WAVE 05 // CONTAIN THE BREACH"
                } else {
                    "WAVE 0$lastAnnouncedGlitchWave // OUTBREAK ESCALATING"
                }
                activeMilestoneBanner.color = if (lastAnnouncedGlitchWave >= 5) 0xFFFF0055.toInt() else 0xFF00E5FF.toInt()
                activeMilestoneBanner.startTimeMs = animationTimeMs
                trauma = (trauma + 0.35f).coerceAtMost(1.0f)
                SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
            }

            onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
            notifyAdventureState()
            checkPurityState(glitchEngine.purity)
        }
        if (!isAdventureModeActive && !isTimeBlitzModeActive && !isGlitchModeActive && !isClashModeActive) {
            classicController.processMove(result, animationTimeMs)
            if (walkthroughStep == 1 && (result.totalLines > 0 || result.spawnedPulseNodes.isNotEmpty())) {
                walkthroughStep = 2
                onWalkthroughStepChanged?.invoke(2)
                activeMilestoneBanner.isActive = false
            } else if (walkthroughStep == 2 && (result.detonatedPulseNodes.isNotEmpty() || result.totalLines > 0)) {
                walkthroughStep = 0
                onWalkthroughStepChanged?.invoke(0)
                activeMilestoneBanner.isActive = true
                activeMilestoneBanner.text = "TRAINING COMPLETE // ARENA UNLOCKED!"
                activeMilestoneBanner.color = 0xFF00FF66.toInt()
                activeMilestoneBanner.startTimeMs = animationTimeMs
            }
        }

        // Resonance Overclock: +25% score bonus while Warp is ready
        if (isAdventureModeActive && runState.isWarpReady && result.pointsEarned > 0) {
            val bonus = (result.pointsEarned * 0.25f).toInt()
            engine.score += bonus
        }

        if (!isTimeBlitzModeActive) {
            currentScore = engine.score
        }
        if (isClashModeActive) {
            ghostDuelEngine.evaluateLead(currentScore)

            // Counterplay check: Neutralize telegraphing jammers on player line clears
            if (result.totalLines > 0 && ghostDuelEngine.evaluateSabotageCounter(result.totalLines)) {
                currentScore += 500L
                engine.score = currentScore
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(),
                    boardRect.centerY(),
                    "[ CLUTCH DEFUSE // +500 PTS ]",
                    Color.parseColor("#FFD600"),
                    animationTimeMs
                )
            }

            // 1. Broadcast move to opponent
            onBroadcastLiveMove?.invoke(
                currentScore,
                result.totalLines,
                engine.comboManager.currentStreak,
                blitzEngine.state.isFeverActive,
                false
            )

            // 2. Kinetic attack volleys toward rival HUD on multi-clears
            if (result.totalLines >= 2) {
                renderer.clashAttackEmitter.spawnAttackVolley(
                    originX = lastDropPxX,
                    originY = lastDropPxY,
                    targetX = width * 0.82f,
                    targetY = 32f * density,
                    lineCount = result.totalLines
                )
                SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.5f)
                trauma = (trauma + 0.35f).coerceAtMost(1.0f)
            }

            val currentDelta = currentScore - currentRivalScore
            if (previousScoreDelta < 0 && currentDelta >= 0) {
                trauma = 0.45f
                SfxManager.playSfx(SfxType.LEVEL_COMPLETE, overridePitch = 1.6f)
            } else if (previousScoreDelta >= 0 && currentDelta < 0) {
                trauma = 0.35f
                SfxManager.playSfx(SfxType.EMP_SHOCKWAVE, overridePitch = 0.85f)
            }
            previousScoreDelta = currentDelta
        }
        onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)

        // --- PRIORITY RESOLUTION: Check Win / Terminal Breach Condition FIRST ---
        if (isObjectiveMet || isGlitchBreachEnding) return

        checkGameOverOrVictory()
    }

    fun forceRefillFreshDock() {
        for (i in 0 until 3) {
            dockShapes[i] = null
            engine.dock[i] = null
        }
        if (livePieceStream != null) {
            replenishLiveSeededDock()
        } else {
            replenishDock()
        }
    }

    private fun checkGameOverOrVictory() {
        if (isObjectiveMet || isGlitchBreachEnding || isRebootLockoutActive || isAdBreakPending) return // Guard: Do not run during active breach, reboot, or ad break!

        if (!canAnyPieceBePlaced()) {
            if (isClashModeActive) {
                // --- 1v1 PvP BLITZ CLASH: EMERGENCY OVERRIDE // GRID FLUSH ---
                rebootStrikeCount++
                isTouchLocked = true
                isRebootLockoutActive = true
                rebootTimerSec = 2.0f
                trauma = 0.85f
                SfxManager.playSfx(SfxType.SYSTEM_OFFLINE)
                SfxManager.playVox(VoxAction.GRID_CRITICAL)

                try {
                    // 1. Deduct 20% score tax & reset combo streak to 0
                    val penaltyTax = (currentScore * 0.20f).toLong()
                    currentScore = (currentScore - penaltyTax).coerceAtLeast(0L)
                    engine.score = currentScore
                    engine.comboManager.reset()

                    // 2. Vaporize center 4x4 core and clear any EMP_LOCK hazards in center 4x4
                    engine.clearCenter4x4()
                    for (r in 2..5) {
                        for (c in 2..5) {
                            progressionEngine.hazardGrid[r][c] = HazardCellState(hazardType = AdventureHazardType.NONE)
                        }
                    }

                    // Vector line clear disintegration effect for center 4x4
                    val flushEvents = mutableListOf<ClearedLineEvent>()
                    val orangeColor = 0xFFFF6D00L
                    for (r in 2..5) {
                        flushEvents.add(ClearedLineEvent(index = r, isRow = true, colorLong = orangeColor, progress = 0f))
                    }
                    for (c in 2..5) {
                        flushEvents.add(ClearedLineEvent(index = c, isRow = false, colorLong = orangeColor, progress = 0f))
                    }
                    onVectorLineClear?.invoke(flushEvents)

                    val taxFormatted = if (penaltyTax > 0) "-${String.format(Locale.US, "%,d", penaltyTax)}" else "0"
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(),
                        boardRect.centerY(),
                        "[ $taxFormatted // EMERGENCY OVERRIDE TAX ]",
                        Color.RED,
                        animationTimeMs
                    )

                    // 3. Discard dead pieces & generate 3 fresh playable pieces
                    forceRefillFreshDock()
                } catch (e: Exception) {
                    Log.e("GridSurgeGameView", "Error in Emergency Grid Flush: ${e.message}", e)
                }

                // 4. Start 2.0s System Reboot Timer
                rebootTimerJob?.cancel()
                rebootTimerJob = mainScope.launch {
                    try {
                        val startMs = SystemClock.uptimeMillis()
                        while (rebootTimerSec > 0f && isRebootLockoutActive) {
                            delay(100L)
                            val elapsedSec = (SystemClock.uptimeMillis() - startMs) / 1000f
                            rebootTimerSec = (2.0f - elapsedSec).coerceAtLeast(0f)
                            postInvalidateOnAnimation()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("GridSurgeGameView", "Error in Reboot Timer: ${e.message}", e)
                    } finally {
                        isRebootLockoutActive = false
                        isTouchLocked = false
                        postInvalidateOnAnimation()
                    }
                }
                return
            }

            // --- SINGLE PLAYER (CLASSIC / ADVENTURE / BLITZ / GLITCH): REVIVE MODAL ---
            isTouchLocked = true
            matchTimer.stop()
            activeMilestoneBanner.isActive = false
            SfxManager.playSfx(SfxType.SYSTEM_OFFLINE)
            ModalOrchestrator.clearAll()

            mainScope.launch {
                try {
                    delay(300L) // Allow placement VFX to complete
                    activeMilestoneBanner.isActive = false
                    vfxPool.clearAll()
                    juiceFx.clearAll()
                    spriteVfxEngine.clearAll()
                    agslVfxEngine.clearAll()
                    scorePopupManager.clearAll()
                    isEnginePaused = true

                    if (isAdventureModeActive) {
                        onStageDefeat?.invoke()
                    } else if (isClashModeActive) {
                        onBroadcastLiveMove?.invoke(currentScore, 0, 0, false, true)
                        ghostDuelEngine.concludeMatchWithDefeat(currentScore)
                    } else {
                        onGameOver?.invoke()
                    }
                } catch (e: Exception) {
                    Log.e("GridSurgeGameView", "Error in Game Over dispatch: ${e.message}", e)
                }
            }
        }
    }

    private fun canAnyPieceBePlaced(): Boolean {
        val trayFits = com.example.gridsurge.game.engine.PlacementSafetyEngine.canAnyPieceBePlaced(
            dockShapes,
            engine.getGridArray(),
            if (isAdventureModeActive) adventureBoard.grid else null,
            if (isAdventureModeActive || isClashModeActive) progressionEngine.hazardGrid else null
        )
        if (trayFits) return true
        val parked = reservedShape
        return isPhaseReserveSupported && parked != null && canPieceFitOnGrid(parked.offsets)
    }

    private fun canPieceFitOnGrid(offsets: List<PolyOffset>): Boolean {
        for (r in 0..7) for (c in 0..7) {
            var fits = true
            for (o in offsets) {
                val br = r + o.y; val bc = c + o.x
                if (bc !in 0..7 || br !in 0..7 || engine.getGridValue(bc, br) != 0 || ((isAdventureModeActive || isClashModeActive) && progressionEngine.hazardGrid[br][bc].hazardType == AdventureHazardType.EMP_LOCK)) {
                    fits = false
                    break
                }
            }
            if (fits) return true
        }
        return false
    }

    private fun handleWarpBlockDetonation(c: Int, r: Int, color: Int) {
        if (isAdventureModeActive) {
            adventureBoard.isAnimationDeferred = true
        }

        val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
        val targetPixelX = boardRect.left + interactionHandler.cellSpacing + c * stride + interactionHandler.cellSize * 0.5f
        val targetPixelY = boardRect.top + interactionHandler.cellSpacing + r * stride + interactionHandler.cellSize * 0.5f

        // Snapshot cells into WarpBlockController before clearing grid values
        warpController.startImplosion(
            c, r, targetPixelX, targetPixelY,
            interactionHandler.cellSize, interactionHandler.cellSpacing,
            engine, color, activeThemeKey
        )

        val targets = engine.resolveWarpDetonation(c, r)
        var totalDetonationPoints = 0
        relicActivationsCountThisStage++

        val distinctRows = targets.map { it.row }.toSet()
        val distinctCols = targets.map { it.col }.toSet()
        val clearedLinesCount = maxOf(distinctRows.size, distinctCols.size)
        if (targets.isNotEmpty()) {
            maxSimultaneousLinesCleared = maxOf(maxSimultaneousLinesCleared, clearedLinesCount)
        }

        targets.forEach { t ->
            if (t.effect == DetonationEffect.STRAIN) {
                val wasDestroyed = if (isAdventureModeActive) {
                    adventureBoard.damageCore(t.row, t.col, elapsedSeconds, isWarp = true)
                } else {
                    engine.damageCore(t.row * 8 + t.col)
                }

                if (wasDestroyed) {
                    totalDetonationPoints += 1000
                    engine.setGridValue(t.col, t.row, 0)
                    engine.setCellColor(t.col, t.row, 0)
                    if (isAdventureModeActive) {
                        adventureBoard.grid[t.row][t.col].isFilled = false
                        adventureBoard.grid[t.row][t.col].blockColor = 0
                    }
                } else {
                    totalDetonationPoints += 500
                    if (isAdventureModeActive) {
                        engine.setGridValue(t.col, t.row, adventureBoard.grid[t.row][t.col].toCellTypeValue())
                    }
                }
            } else {
                engine.setGridValue(t.col, t.row, 0)
                engine.setCellColor(t.col, t.row, 0)
                if (isAdventureModeActive) {
                    adventureBoard.grid[t.row][t.col].isFilled = false
                    adventureBoard.grid[t.row][t.col].blockColor = 0
                }
                totalDetonationPoints += 50
            }
        }

        if (totalDetonationPoints > 0) {
            currentScore += totalDetonationPoints
            engine.score = currentScore
            juiceCoordinator.spawnPopup(
                targetPixelX, targetPixelY,
                "+$totalDetonationPoints // +2 MOVES", Color.parseColor("#FFEA80FC"), animationTimeMs
            )
            onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
        }

        juiceCoordinator.triggerShake(0.55f)
    }

    var onRelicConsumed: (() -> Unit)? = null

    private fun handleAbyssalNovaDetonation(c: Int, r: Int) {
        if (isAdventureModeActive) {
            adventureBoard.isAnimationDeferred = true
        }

        abyssalNovaController.onDetonation = {
            var totalDetonationPoints = 0
            relicActivationsCountThisStage++

            // 1. Global Cipher Breach
            if (isAdventureModeActive) {
                adventureBoard.unlockCrimsonCiphers()
            }

            // 2. Iterate the 13 starburst cells around (c, r)
            val starburstCells = mutableSetOf<Pair<Int, Int>>()

            // 3x3 surrounding
            for (dy in -1..1) {
                for (dx in -1..1) {
                    val sc = c + dx
                    val sr = r + dy
                    if (sc in 0..7 && sr in 0..7) {
                        starburstCells.add(Pair(sc, sr))
                    }
                }
            }

            // 4 cardinal spikes 2 cells out
            val spikes = arrayOf(
                Pair(c, r - 2),
                Pair(c, r + 2),
                Pair(c - 2, r),
                Pair(c + 2, r)
            )
            for ((sc, sr) in spikes) {
                if (sc in 0..7 && sr in 0..7) {
                    starburstCells.add(Pair(sc, sr))
                }
            }

            starburstCells.forEach { (col, row) ->
                val isCore = isAdventureModeActive &&
                        adventureBoard.grid[row][col].isCore &&
                        adventureBoard.grid[row][col].coreIntegrity != CoreIntegrity.DESTROYED

                if (isCore) {
                    if (col == c && row == r) {
                        // Epicenter: apply up to 2 hits
                        val hit1Destroyed = adventureBoard.damageCore(row, col, elapsedSeconds, isWarp = true)
                        if (hit1Destroyed) {
                            totalDetonationPoints += 1000
                            engine.setGridValue(col, row, 0)
                            engine.setCellColor(col, row, 0)
                            adventureBoard.grid[row][col].isFilled = false
                        } else {
                            // 2nd hit to instakill 2-HP Core
                            val hit2Destroyed = adventureBoard.damageCore(row, col, elapsedSeconds, isWarp = true)
                            if (hit2Destroyed) {
                                totalDetonationPoints += 1000
                                engine.setGridValue(col, row, 0)
                                engine.setCellColor(col, row, 0)
                                adventureBoard.grid[row][col].isFilled = false
                            } else {
                                totalDetonationPoints += 500
                            }
                        }
                    } else {
                        // Other 12 cells: apply 1 hit
                        val hitDestroyed = adventureBoard.damageCore(row, col, elapsedSeconds, isWarp = true)
                        if (hitDestroyed) {
                            totalDetonationPoints += 1000
                            engine.setGridValue(col, row, 0)
                            engine.setCellColor(col, row, 0)
                            adventureBoard.grid[row][col].isFilled = false
                        } else {
                            totalDetonationPoints += 500
                        }
                    }
                } else if (engine.getGridValue(col, row) != 0 || (isAdventureModeActive && adventureBoard.grid[row][col].isFilled)) {
                    totalDetonationPoints += 50
                    engine.setGridValue(col, row, 0)
                    engine.setCellColor(col, row, 0)
                    if (isAdventureModeActive) {
                        adventureBoard.grid[row][col].isFilled = false
                    }
                }
            }

            // 3. Compute dead-center pixel coordinates using exact stride (cellSize + cellSpacing)
            val stride = interactionHandler.cellSize + interactionHandler.cellSpacing
            val centerPixelX = boardRect.left + interactionHandler.cellSpacing + c * stride + interactionHandler.cellSize * 0.5f
            val centerPixelY = boardRect.top + interactionHandler.cellSpacing + r * stride + interactionHandler.cellSize * 0.5f

            if (totalDetonationPoints > 0) {
                currentScore += totalDetonationPoints
                engine.score = currentScore
                juiceCoordinator.spawnPopup(
                    centerPixelX, centerPixelY,
                    "+$totalDetonationPoints // ABYSSAL NOVA", Color.parseColor("#FF0055"), animationTimeMs
                )
                onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
            }

            juiceCoordinator.triggerRelicDetonationFloorRipple(r, c, Color.parseColor("#FF0055"), intensity = 1.9f)
            relicManager?.resetEnergy()
            onRelicConsumed?.invoke()
            notifyAdventureState()
        }

        abyssalNovaController.startNova(
            c, r, boardRect, interactionHandler.cellSize, interactionHandler.cellSpacing,
            engine, if (isAdventureModeActive) adventureBoard.grid else null, activeThemeKey
        )
    }

    private fun handleCatalystCrosshairDetonation(c: Int, r: Int) {
        if (isAdventureModeActive) {
            adventureBoard.isAnimationDeferred = true
        }

        solarCrossLaserController.onBeamDischarge = {
            var totalDetonationPoints = 0
            relicActivationsCountThisStage++
            maxSimultaneousLinesCleared = maxOf(maxSimultaneousLinesCleared, 2)

            if (isAdventureModeActive && adventureBoard.activeBlueprint?.objective?.type == com.example.gridsurge.features.adventure.model.ObjectiveType.LINE_CLEANSE) {
                adventureBoard.linesClearedThisStage += 2
            }

            val stride = interactionHandler.cellSize + interactionHandler.cellSpacing

            val uniqueCells = mutableSetOf<Pair<Int, Int>>()
            for (col in 0 until 8) {
                uniqueCells.add(Pair(col, r))
            }
            for (row in 0 until 8) {
                uniqueCells.add(Pair(c, row))
            }

            uniqueCells.forEach { (col, row) ->
                val targetPixelX = boardRect.left + interactionHandler.cellSpacing + col * stride + interactionHandler.cellSize * 0.5f
                val targetPixelY = boardRect.top + interactionHandler.cellSpacing + row * stride + interactionHandler.cellSize * 0.5f

                val isCore = isAdventureModeActive &&
                        adventureBoard.grid[row][col].isCore &&
                        adventureBoard.grid[row][col].coreIntegrity != CoreIntegrity.DESTROYED

                if (isCore) {
                    val wasDestroyed = adventureBoard.damageCore(row, col, elapsedSeconds, isWarp = true)
                    if (wasDestroyed) {
                        totalDetonationPoints += 1000
                        engine.setGridValue(col, row, 0)
                        engine.setCellColor(col, row, 0)
                        if (isAdventureModeActive) {
                            adventureBoard.grid[row][col].isFilled = false
                        }
                        juiceCoordinator.spawnBurstParticles(targetPixelX, targetPixelY, Color.parseColor("#FFD600"), 30)
                    } else {
                        totalDetonationPoints += 500
                        juiceCoordinator.spawnBurstParticles(targetPixelX, targetPixelY, Color.parseColor("#FFD600"), 15)
                    }
                } else if (engine.getGridValue(col, row) != 0) {
                    totalDetonationPoints += 50
                    engine.setGridValue(col, row, 0)
                    engine.setCellColor(col, row, 0)
                    if (isAdventureModeActive) {
                        adventureBoard.grid[row][col].isFilled = false
                    }
                    juiceCoordinator.spawnBurstParticles(targetPixelX, targetPixelY, Color.parseColor("#FF6D00"), 20)
                }
            }

            val centerPixelX = boardRect.left + interactionHandler.cellSpacing + c * stride + interactionHandler.cellSize * 0.5f
            val centerPixelY = boardRect.top + interactionHandler.cellSpacing + r * stride + interactionHandler.cellSize * 0.5f

            if (totalDetonationPoints > 0) {
                currentScore += totalDetonationPoints
                engine.score = currentScore
                juiceCoordinator.spawnPopup(
                    centerPixelX, centerPixelY,
                    "+$totalDetonationPoints // SOLAR CROSS", Color.parseColor("#FFD600"), animationTimeMs
                )
                onScoreChanged?.invoke(currentScore, engine.comboManager.currentStreak)
            }

            juiceCoordinator.triggerRelicDetonationFloorRipple(r, c, Color.parseColor("#FFD600"), intensity = 1.85f)
            relicManager?.resetEnergy()
            onRelicConsumed?.invoke()
            notifyAdventureState()
        }

        solarCrossLaserController.startLaser(
            c, r, boardRect, interactionHandler.cellSize, interactionHandler.cellSpacing,
            engine, if (isAdventureModeActive) adventureBoard.grid else null, activeThemeKey
        )
    }

    private fun windowToLocalCoords(x: Float, y: Float): Pair<Float, Float> {
        val location = IntArray(2)
        getLocationInWindow(location)
        return Pair(x - location[0], y - location[1])
    }

    fun startRelicDrag(windowX: Float, windowY: Float) {
        val (localX, localY) = windowToLocalCoords(windowX, windowY)
        val activeAbility = relicManager?.relicState?.value?.abilityType ?: RelicAbilityType.NONE
        val specialType = when (activeAbility) {
            RelicAbilityType.SOLAR_CROSS_LASER -> SpecialBlockType.CATALYST_CROSSHAIR
            RelicAbilityType.WARP_INJECTION -> SpecialBlockType.NOVA_CORE_EXPLOSION
            else -> SpecialBlockType.QUANTUM_WARP_VORTEX
        }
        interactionHandler.startExternalDrag(localX, localY, PolyominoCatalog.instantiateSpecial(specialType))
    }

    fun updateRelicDrag(windowX: Float, windowY: Float) {
        val (localX, localY) = windowToLocalCoords(windowX, windowY)
        interactionHandler.updateExternalDrag(localX, localY)
    }

    fun endRelicDrag() {
        val wasDragging = interactionHandler.dragState.isDragging
        val isValid = interactionHandler.dragState.isValidPlacement
        interactionHandler.endExternalDrag()
        if (wasDragging && !isValid) {
            android.widget.Toast.makeText(context, "DRAG RELIC ONTO BOARD TO DEPLOY", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun cancelRelicDrag() {
        interactionHandler.cancelExternalDrag()
    }

    private fun finalizeWarpDrop(gx: Int, gy: Int) {
        juiceCoordinator.triggerRelicDetonationFloorRipple(gy, gx, Color.parseColor("#00E5FF"), intensity = 1.75f)
        if (isAdventureModeActive) {
            adventureBoard.isAnimationDeferred = false
            adventureBoard.flushPendingWave2IfReady()
            adventureBoard.checkVictoryConditions(elapsedSeconds)
        }
        checkGameOverOrVictory()
    }

    private fun spawnShatterVfx(cell: GridCell) {
        val rect = RectF(); calculateCellRect(cell.row, cell.col, interactionHandler.cellSize, interactionHandler.cellSpacing, boardRect, rect)
        val primaryCol = if (isGlitchModeActive) Color.parseColor("#00FF88") else Color.CYAN
        val accentCol = if (isGlitchModeActive) Color.parseColor("#FFD600") else Color.parseColor("#D500F9")
        agslVfxEngine.spawnRadialBlast(
            cx = rect.centerX(),
            cy = rect.centerY(),
            maxRadius = interactionHandler.cellSize * 1.9f,
            colorA = primaryCol,
            colorB = accentCol,
            style = BlastVfxStyle.QUANTUM_SHATTER,
            intensity = 1.4f,
            isCrossIntersection = false,
            durationSec = 0.42f
        )
        agslVfxEngine.spawnCellShards(rect.centerX(), rect.centerY(), interactionHandler.cellSize, primaryCol, count = 12)
        juiceCoordinator.spawnBurstParticles(rect.centerX(), rect.centerY(), if (isGlitchModeActive) Color.parseColor("#FFD600") else Color.CYAN, 25)
        juiceCoordinator.triggerShake(0.3f)
    }

    private fun calculateCellRect(r: Int, c: Int, s: Float, sp: Float, b: RectF, out: RectF) {
        val left = b.left + sp + c * (s + sp); val top = b.top + sp + r * (s + sp)
        out.set(left, top, left + s, top + s)
    }

    private fun notifyAdventureState() {
        val authoritativeLines = if (isAdventureModeActive) adventureBoard.linesClearedThisStage else classicController.linesClearedTotal
        val authoritativeMovesRemaining = if (isAdventureModeActive) adventureBoard.movesRemaining else movesPlayedThisStage
        onAdventureStateUpdated?.invoke(
            authoritativeMovesRemaining,
            currentScore,
            authoritativeLines,
            adventureBoard.totalPurgedThisStage,
            isObjectiveMet,
            adventureBoard.bossHp,
            elapsedSeconds,
            adventureBoard.activeCoresRemaining,
            glitchEngine.totalPurgedCount,
            adventureBoard.synthesisCount,
            adventureBoard.maxStreakReached,
            runState.resonanceEnergy,
            engine.getOccupiedRatio(),
            lastDropPxX,
            lastDropPxY
        )
    }

    private fun checkPurityState(newPurity: Float) {
        if (isGlitchBreachEnding || isObjectiveMet) return
        meltdownJob?.cancel()
        meltdownJob = null

        if (newPurity <= 0f) {
            isGlitchBreachEnding = true
            isTouchLocked = true
            matchTimer.stop()
            trauma = 0.9f
            SfxManager.playSfx(SfxType.SYSTEM_OFFLINE)
            notifyAdventureState()
            meltdownJob = mainScope.launch {
                try {
                    delay(480L) // Let active line-clear flash beams & shatter VFX finish cleanly
                    activeMilestoneBanner.isActive = false
                    vfxPool.clearAll()
                    juiceFx.clearAll()
                    spriteVfxEngine.clearAll()
                    agslVfxEngine.clearAll()
                    scorePopupManager.clearAll()
                    isEnginePaused = true
                    onGameOver?.invoke()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("GridSurgeGameView", "Error in Glitch breach dispatch: ${e.message}", e)
                }
            }
        } else if (newPurity <= GlitchEngine.CRITICAL_PURITY_THRESHOLD) {
            if (!hasWarnedCriticalPurity) {
                hasWarnedCriticalPurity = true
                trauma = 0.65f
                SfxManager.playSfx(SfxType.EMP_SHOCKWAVE, overridePitch = 0.55f)
                SfxManager.playVox(VoxAction.GRID_CRITICAL)
            }
        } else {
            hasWarnedCriticalPurity = false
        }
    }

    private fun handleVictory(elapsedSec: Int) {
        isTouchLocked = true
        isObjectiveMet = true
        matchTimer.stop()

        victoryBonusJob?.cancel()
        victoryBonusJob = mainScope.launch {
            val unusedMoves = adventureBoard.movesRemaining
            if (unusedMoves > 0) {
                for (m in unusedMoves downTo 1) {
                    delay(90L)
                    val bonus = 250L
                    currentScore += bonus
                    engine.score = currentScore
                    adventureBoard.movesRemaining = m - 1
                    notifyAdventureState()

                    trauma = 0.35f
                    SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.0f + (unusedMoves - m) * 0.05f)
                    juiceCoordinator.spawnPopup(
                        boardRect.centerX(), boardRect.centerY(),
                        "+$bonus OVERDRIVE", Color.parseColor("#00FF66"), animationTimeMs
                    )
                }
                delay(400L)
            }

            isTouchLocked = false
            matchPhase = MatchPhase.STAGE_COMPLETED
            val levelNum = adventureBoard.activeBlueprint?.levelNumber ?: currentAdventureLevelNumber
            val benchmark = AdventureSectorRegistry.getBenchmark(levelNum)
            val telemetry = MatchTelemetrySnapshot(
                true, movesPlayedThisStage, elapsedSec, currentScore,
                maxComboStreakInStage, maxSimultaneousLinesCleared,
                relicActivationsCountThisStage, empJamOccurredThisStage
            )
            val evaluation = StarRatingEvaluator.evaluateMatch(benchmark, telemetry)
            onStageVictoryEvaluated?.invoke(levelNum, currentScore, evaluation, elapsedSec)
        }
    }

    private fun handleDuelFinished(w: Boolean, p: Long, r: Long) {
        isTouchLocked = true
        isEnginePaused = true
        val replay = MatchTelemetryRecorder.finishSession(
            finalPlayerScore = p,
            finalRivalScore = r,
            matchDurationSec = 90
        )
        onClashFinished?.invoke(
            w,
            p,
            r,
            if (w) 50 else 15,
            maxComboInMatch,
            totalLinesInMatch,
            rebootStrikeCount,
            replay
        )
    }

    private fun handleDuelTimer(t: Int) {
        if (t != elapsedSeconds) {
            elapsedSeconds = t
            if (isClashModeActive) {
                notifyAdventureState()
            }
        }
    }

    fun hasActiveClashJammer(): Boolean {
        for (r in 0..7) {
            for (c in 0..7) {
                if (progressionEngine.hazardGrid[r][c].hazardType == AdventureHazardType.EMP_LOCK) {
                    return true
                }
            }
        }
        return false
    }

    fun applyClashJammerToBoard() {
        if (isClashModeActive && clashSabotageMultiplier <= 0) return
        // MAX 1 ACTIVE JAMMER RULE: If an EMP Lock Jammer is already active on the board, skip spawning additional Jammers
        if (hasActiveClashJammer()) return

        empJamOccurredThisStage = true

        val emptyCells = mutableListOf<Pair<Int, Int>>()
        for (r in 0..7) {
            for (c in 0..7) {
                if (engine.getGridValue(c, r) == 0 &&
                    progressionEngine.hazardGrid[r][c].hazardType == AdventureHazardType.NONE) {
                    emptyCells.add(Pair(c, r))
                }
            }
        }

        if (emptyCells.isNotEmpty()) {
            val (jamCol, jamRow) = emptyCells.random()
            progressionEngine.hazardGrid[jamRow][jamCol] = HazardCellState(hazardType = AdventureHazardType.EMP_LOCK)

            SfxManager.playSfx(SfxType.EMP_SHOCKWAVE)
            SfxManager.playSfx(SfxType.STASIS_FIELD)
            trauma = 0.65f

            val jamPxY = (boardRect.top + (jamRow + 0.5f) * currentCellSizePx)
                .coerceIn(boardRect.top + 34f * density, boardRect.bottom - 34f * density)
            juiceCoordinator.spawnPopup(
                boardRect.centerX(),
                jamPxY,
                "JAMMED! CLEAR ROW OR COL TO DEFUSE",
                Color.RED,
                animationTimeMs
            )
        }
    }

    private fun triggerClashJammer(s: Int) {
        applyClashJammerToBoard()
    }

    private fun logRivalMove(s: Long, c: Int) {
        MatchTelemetryRecorder.logRivalMove(
            slotIndex = 0,
            shapeId = 1,
            targetRow = 0,
            targetCol = 0,
            occupiedOffsets = emptyList(),
            colorInt = Color.RED,
            linesCleared = 0,
            scoreAfterMove = s,
            comboStreak = c
        )
    }

    fun resumeEngine() {
        isEnginePaused = false
        lastFrameTime = System.nanoTime()
        lastRealTimeMs = SystemClock.uptimeMillis()
        if (!isTimeBlitzModeActive && !isClashModeActive) {
            matchTimer.resume()
        }
        postInvalidateOnAnimation()
    }
    fun pauseEngine() { isEnginePaused = true; matchTimer.pause(); invalidate() }
    fun setTheme(t: String) { activeThemeKey = ThemeNormalizer.normalize(t) }

    private fun resetModeLifecycleState() {
        ModalOrchestrator.clearAll()
        BgmManager.setOverdrivePresence(false)
        matchTimer.stop()
        matchTimer.reset()
        adPreloaderJob?.cancel()
        adPreloaderJob = null
        isAdBreakPending = false
        onAdBreakStateChanged?.invoke(false)
        meltdownJob?.cancel()
        meltdownJob = null
        isGlitchBreachEnding = false
        hasWarnedCriticalPurity = false
        engine.allowPulseNodes = true
        lastAnnouncedGlitchWave = 1
        lastGlitchPurityBonus = 0L
        rebootTimerJob?.cancel()
        rebootTimerJob = null
        victoryBonusJob?.cancel()
        victoryBonusJob = null
        pulseChainJob?.cancel()
        pulseChainJob = null

        matchPhase = MatchPhase.IN_PROGRESS
        isEnginePaused = false
        isTouchLocked = false
        isObjectiveMet = false
        hasUsedReviveThisRun = false
        isRebootLockoutActive = false
        rebootTimerSec = 0f
        rebootStrikeCount = 0
        activePreloaderElapsedMs = 0L
        buzzerGraceTimer = 0.5f
        hasBuzzerBeaterGraceExpired = false
        blitzTerminalSequenceState.phase = BlitzTerminalPhase.RUNNING
        blitzTerminalSequenceState.sequenceElapsedSec = 0f
        livePieceStream = null
        liveStartEpochMs = 0L

        reservedShape = null
        interactionHandler.reservedShape = null
        interactionHandler.isReserveEnabled = false
        interactionHandler.isHoveringReserveSlot = false
        reserveCooldownRefills = 0
        reserveSwapAnimStartMs = 0L

        currentScore = 0L
        movesPlayedThisStage = 0
        matchElapsedAccSec = 0f
        elapsedSeconds = 0
        previousScoreDelta = 0L
        maxComboInMatch = 1
        totalLinesInMatch = 0
        hasTriggeredFeverSurgeInCurrentStreak = false
        walkthroughStep = 0
        onWalkthroughStepChanged?.invoke(0)
        activeMilestoneBanner.isActive = false
        trauma = 0f

        ghostDuelEngine.reset()
        progressionEngine.clearHazards()
        vfxPool.clearAll()
        juiceFx.clearAll()
        spriteVfxEngine.clearAll()
        agslVfxEngine.clearAll()
        scorePopupManager.clearAll()
        warpVortexFx.clearAll()
    }

    fun startAdventureMatch(levelSpec: LevelNodeSpec) {
        resetModeLifecycleState()
        isAdventureModeActive = true
        isGlitchModeActive = false
        isTimeBlitzModeActive = false
        isClashModeActive = false

        MatchTelemetryRecorder.startSession(System.currentTimeMillis(), "ADVENTURE")

        currentAdventureLevelNumber = levelSpec.levelNumber
        maxSimultaneousLinesCleared = 0
        maxComboStreakInStage = 1
        relicActivationsCountThisStage = 0
        empJamOccurredThisStage = false

        runState.isBossActive = levelSpec.isBossLevel
        engine.resetGame()
        val bp = AdventureSectorRegistry.getLevelBlueprint(levelSpec.levelNumber)
        adventureBoard.loadBlueprint(bp)
        applyCampaignOpeningBlocks(bp)
        bossEngine.initializeBoss(levelSpec.sectorIndex, levelSpec.isBossLevel, bp)
        progressionEngine.initializeStage(bp, levelSpec.isBossLevel)

        (adventureController.spawner as? com.example.gridsurge.features.adventure.engine.AdventurePieceSpawner)?.apply {
            currentLevelNumber = levelSpec.levelNumber
            reset()
        }

        matchTimer.start()
        recomputeLayoutIfMeasured()
        notifyAdventureState()
        replenishDock()
        postInvalidateOnAnimation()
    }

    fun startAdventureLevel(blueprint: AdventureLevelBlueprint) {
        resetModeLifecycleState()
        // --- 0. Pre-Transition Surface Flush ---
        isEnginePaused = true
        invalidate() // Force a final frame if needed

        isAdventureModeActive = true
        isGlitchModeActive = false
        isTimeBlitzModeActive = false
        isClashModeActive = false

        MatchTelemetryRecorder.startSession(System.currentTimeMillis(), "ADVENTURE")

        currentAdventureLevelNumber = blueprint.levelNumber
        maxSimultaneousLinesCleared = 0
        maxComboStreakInStage = 1
        relicActivationsCountThisStage = 0
        empJamOccurredThisStage = false

        // 1. Explicit Engine & Board Purge (Removes saturated Classic Grid)
        engine.resetGame()
        runState.reset()
        runState.isBossActive = blueprint.levelNumber % 9 == 0

        // 2. Load Adventure Blueprint & Cores
        adventureBoard.loadBlueprint(blueprint)
        applyCampaignOpeningBlocks(blueprint)
        bossEngine.initializeBoss(blueprint.sectorId, blueprint.levelNumber % 9 == 0, blueprint)
        progressionEngine.initializeStage(blueprint, blueprint.levelNumber % 9 == 0)

        // 3. Configure Adventure Spawner
        (adventureController.spawner as? com.example.gridsurge.features.adventure.engine.AdventurePieceSpawner)?.apply {
            currentLevelNumber = blueprint.levelNumber
            reset()
        }

        // 4. Start Timer & Populate Fresh Trays
        matchTimer.start()
        recomputeLayoutIfMeasured()
        notifyAdventureState()
        replenishDock()

        isEnginePaused = false
        postInvalidateOnAnimation()
    }

    fun advanceToNextAdventureLevel() {
        val nextLevelNumber = currentAdventureLevelNumber + 1
        val nextBp = AdventureSectorRegistry.getLevelBlueprint(nextLevelNumber)
        startAdventureLevel(nextBp)
    }

    fun startClassicMatch(isWalkthrough: Boolean = false) {
        resetModeLifecycleState()
        isAdventureModeActive = false
        isGlitchModeActive = false
        isTimeBlitzModeActive = false
        isClashModeActive = false

        val seed = System.currentTimeMillis()
        MatchTelemetryRecorder.startSession(seed, "CLASSIC")

        engine.resetGame()

        if (isWalkthrough) {
            classicController.spawner.isWalkthroughTray = true
            classicController.initializeMatch(isWalkthrough = true)
            walkthroughStep = 1
            onWalkthroughStepChanged?.invoke(1)
            activeMilestoneBanner.isActive = false
        } else {
            walkthroughStep = 0
            onWalkthroughStepChanged?.invoke(0)
            classicController.initializeMatch(isWalkthrough = false)
            val seedLabel = when (classicController.currentSeedType) {
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.SCATTER_SEED -> "SCATTER"
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.CORNER_ANCHORS -> "CORNERS"
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.CENTER_ISLAND -> "CENTER ISLAND"
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.PILLAR_COLUMNS -> "PILLARS"
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.CROSS_CHAMBER -> "CROSS CHAMBER"
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.DIAMOND_VAULT -> "DIAMOND VAULT"
                com.example.gridsurge.game.logic.ClassicSeedGenerator.SeedType.TWIN_CONDUITS -> "TWIN CONDUITS"
                else -> null
            }
            if (seedLabel != null) {
                activeMilestoneBanner.isActive = true
                activeMilestoneBanner.text = "SEED: $seedLabel // PURGE +2,000"
                activeMilestoneBanner.color = 0xFFFFD600.toInt()
                activeMilestoneBanner.startTimeMs = animationTimeMs
            }
        }

        matchTimer.start()
        recomputeLayoutIfMeasured()
        notifyAdventureState()

        replenishDock()
        postInvalidateOnAnimation()
    }

    fun dismissWalkthrough() {
        walkthroughStep = 0
        onWalkthroughStepChanged?.invoke(0)
        activeMilestoneBanner.isActive = false
        invalidate()
    }

    private fun applyCampaignOpeningBlocks(blueprint: AdventureLevelBlueprint) {
        val blocks = com.example.gridsurge.features.adventure.data.CampaignOpeningBoardRegistry
            .resolveOpeningBlocks(blueprint)
        blocks.forEach { (r, c, color) ->
            if (r in 0..7 && c in 0..7 && !adventureBoard.grid[r][c].isCore) {
                engine.setGridValue(c, r, CellType.STANDARD_BLOCK.id)
                engine.setCellColor(c, r, color)
            }
        }
    }

    fun startTimeBlitzMatch() {
        resetModeLifecycleState()
        isTimeBlitzModeActive = true
        isAdventureModeActive = false
        isGlitchModeActive = false
        isClashModeActive = false

        val seed = System.currentTimeMillis()
        MatchTelemetryRecorder.startSession(seed, "TIME_BLITZ")

        lastFrameTime = System.nanoTime()
        lastRealTimeMs = SystemClock.uptimeMillis()

        elapsedSeconds = 90
        engine.resetGame()
        blitzController.reset()
        recomputeLayoutIfMeasured()
        notifyAdventureState()
        replenishDock()
        postInvalidateOnAnimation()
    }

    fun startGlitchMode() {
        resetModeLifecycleState()
        isGlitchBreachEnding = false
        hasWarnedCriticalPurity = false
        lastAnnouncedGlitchWave = 1
        lastGlitchPurityBonus = 0L
        isGlitchModeActive = true
        isAdventureModeActive = false
        isTimeBlitzModeActive = false
        isClashModeActive = false

        val dailyMeta = DailySeedMetadata.currentUtc()
        val dailyMutator = DailyGlitchMutator.forSeed(dailyMeta.seedNumeric)
        MatchTelemetryRecorder.startSession(dailyMeta.seedNumeric, "DAILY_GLITCH")

        engine.resetGame()
        engine.allowPulseNodes = false
        glitchController.spawner.seed(dailyMeta.seedNumeric xor 0x51A7E2L)
        glitchEngine.initializeGlitchMatch(Random(dailyMeta.seedNumeric), dailyMutator)
        glitchEngine.activeInfections.keys.forEach { idx ->
            engine.setGridValue(idx % 8, idx / 8, 9)
        }
        activeMilestoneBanner.isActive = true
        activeMilestoneBanner.text = "${dailyMutator.displayName} // PURGE 25"
        activeMilestoneBanner.color = dailyMutator.colorInt
        activeMilestoneBanner.startTimeMs = animationTimeMs

        matchTimer.start()
        recomputeLayoutIfMeasured()
        notifyAdventureState()
        replenishDock()
        postInvalidateOnAnimation()
    }

    fun deployEmpSurgeRevive() {
        hasUsedReviveThisRun = true
        isTouchLocked = false
        isEnginePaused = false
        isObjectiveMet = false
        matchPhase = MatchPhase.IN_PROGRESS
        if (isAdventureModeActive) {
            adventureBoard.resetDefeatState()
            adventureBoard.movesRemaining = adventureBoard.movesRemaining.coerceAtLeast(0) + 8
            notifyAdventureState()
            for (r in 2..5) {
                for (c in 2..5) {
                    val cell = adventureBoard.grid[r][c]
                    if (!cell.isCore) {
                        cell.isFilled = false
                        cell.blockColor = 0
                        engine.setGridValue(c, r, 0)
                        engine.setCellColor(c, r, 0)
                    } else {
                        // Cores remain intact and synced
                        engine.setGridValue(c, r, cell.toCellTypeValue())
                    }
                }
            }
            replenishDock()
        } else {
            // Purely reactive call: Delegate game state mutation & tray re-roll to controller
            val freshTray = classicController.executeEmpRevive(animationTimeMs)
            for (i in 0..2) {
                dockShapes[i] = freshTray.getOrNull(i)
                engine.dock[i] = dockShapes[i]
            }
            syncDockFromEngine()
        }
        if (!isTimeBlitzModeActive && !isClashModeActive) {
            matchTimer.resume()
        }
        postInvalidateOnAnimation()
    }

    fun quickRestartMatch() {
        if (isAdventureModeActive && adventureBoard.activeBlueprint != null) {
            startAdventureLevel(adventureBoard.activeBlueprint!!)
        } else if (isTimeBlitzModeActive) {
            startTimeBlitzMatch()
        } else if (isGlitchModeActive) {
            startGlitchMode()
        } else {
            startClassicMatch()
        }
    }

    fun startBlitzClashDuel(rivalReplay: MatchReplayData? = null) {
        resetModeLifecycleState()
        isClashModeActive = true
        isAdventureModeActive = false
        isGlitchModeActive = false
        isTimeBlitzModeActive = false

        elapsedSeconds = 90
        engine.resetGame()

        val seed = System.currentTimeMillis()
        MatchTelemetryRecorder.startSession(seed, "BLITZ_CLASH")
        recomputeLayoutIfMeasured()
        ghostDuelEngine.startDuel(seed, rivalReplay, totalSeconds = 90)

        replenishDock()
        postInvalidateOnAnimation()
    }

    /**
     * DEBUG-ONLY Ad Capture Stage: loads a guaranteed 2-drop Quad Cross-Clear + Double 3x3 Pulse Surge shot.
     */
    fun loadAdDirectorCascadeStage(skinKey: String = "singularity") {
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
     * DEBUG-ONLY Ad Capture Stage: Blitz Clash 1v1 "The Deficit Flip".
     * - VOID skin, 11s left, Rival leads 21,900 vs You 18,400 (-3,500 deficit).
     * - Red Stasis Jammer at (5, 4) locking Row 4.
     * - Move 1: Drop 1x3 horizontal bar (Slot 0) at (3, 4) -> clears Row 4 & DEFUSES Jammer (+500).
     * - Move 2: Drop 2x2 square (Slot 1) at (3, 2) -> clears Row 2/3 & Col 3/4 cross-blast to flip LEAD SECURED.
     */
    fun loadAdDirectorClashDeficitFlip(skinKey: String = "void") {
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

    private var livePieceStream: DeterministicPieceStream? = null

    /**
     * STEP 1: Pre-populates the board and tray in RAM while the countdown modal is STILL SHOWN.
     * Eliminates the 5-10 second empty tray lag entirely.
     */
    fun prepareLiveClashDuel(
        sharedSeed: Long,
        startEpochMs: Long = 0L,
        totalSeconds: Int = 90,
        sabotageMultiplier: Int = 1
    ) {
        resetModeLifecycleState()
        isClashModeActive = true
        isAdventureModeActive = false
        isGlitchModeActive = false
        isTimeBlitzModeActive = false

        liveClashDurationSec = totalSeconds
        clashSabotageMultiplier = sabotageMultiplier

        // Hold engine in stasis until countdown finishes
        isEnginePaused = true
        isTouchLocked = true

        elapsedSeconds = totalSeconds
        liveStartEpochMs = startEpochMs

        // Wipe previous game state
        engine.resetGame()
        recomputeLayoutIfMeasured()

        // Start Telemetry Recording Session for Live Match Replay
        MatchTelemetryRecorder.startSession(sharedSeed, "BLITZ_CLASH")

        // Initialize Deterministic Stream with Server Seed
        livePieceStream = DeterministicPieceStream(sharedSeed)

        // PRE-POPULATE DOCK PIECES IMMEDIATELY
        replenishLiveSeededDock()

        // Force immediate layout invalidation so pieces are ready on GPU
        invalidate()
    }

    /**
     * STEP 2: Launches the live clock and unlocks touch the exact millisecond countdown hits 0.
     */
    fun launchLiveClashDuel(
        sharedSeed: Long,
        startEpochMs: Long = System.currentTimeMillis(),
        totalSeconds: Int = 90,
        sabotageMultiplier: Int = 1
    ) {
        liveClashDurationSec = totalSeconds
        clashSabotageMultiplier = sabotageMultiplier
        liveStartEpochMs = startEpochMs
        ghostDuelEngine.reset()
        ghostDuelEngine.startLiveDuel(seed = sharedSeed, startEpochMs = startEpochMs, totalSeconds = totalSeconds)

        // Unlock board for active combat
        isTouchLocked = false
        isEnginePaused = false
        lastFrameTime = System.nanoTime()
        lastRealTimeMs = SystemClock.uptimeMillis()

        postInvalidateOnAnimation()
    }

    /**
     * Starts an authoritative LIVE 1v1 Clash Match against a real player.
     */
    fun startLiveClashDuel(
        sharedSeed: Long,
        matchDurationSec: Int = 90
    ) {
        prepareLiveClashDuel(sharedSeed = sharedSeed, totalSeconds = matchDurationSec)
        launchLiveClashDuel(sharedSeed, totalSeconds = matchDurationSec)
    }

    /**
     * Ingests live telemetry broadcast from opponent's device.
     */
    fun onRemoteCombatTelemetryReceived(
        remoteScore: Long,
        remoteLines: Int,
        remoteCombo: Int,
        isFever: Boolean,
        isTko: Boolean
    ) {
        ghostDuelEngine.onLiveRivalTelemetryReceived(remoteScore, remoteLines, remoteCombo, isFever, isTko)

        // Record live rival move in replay recorder
        MatchTelemetryRecorder.logRivalMove(
            slotIndex = 0,
            shapeId = 1,
            targetRow = 0,
            targetCol = 0,
            occupiedOffsets = emptyList(),
            colorInt = Color.RED,
            linesCleared = remoteLines,
            scoreAfterMove = remoteScore,
            comboStreak = remoteCombo
        )

        if (clashSabotageMultiplier > 0 && remoteLines >= 2) {
            val rivalHudX = width * 0.82f
            val rivalHudY = 32f * density
            renderer.clashAttackEmitter.spawnAttackVolley(
                originX = rivalHudX,
                originY = rivalHudY,
                targetX = boardRect.centerX(),
                targetY = boardRect.centerY(),
                lineCount = remoteLines
            )
            trauma = (trauma + 0.40f).coerceAtMost(1.0f)
            SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 0.8f)
        }

        val shouldSabotage = when {
            clashSabotageMultiplier <= 0 -> false
            clashSabotageMultiplier >= 2 -> (remoteLines >= 2 || remoteCombo >= 3)
            else -> (remoteLines >= 4 || remoteCombo >= 5)
        }
        if (shouldSabotage) {
            applyClashJammerToBoard()
        }

        if (isTko) {
            isTouchLocked = true
            isEnginePaused = true
            SfxManager.playSfx(SfxType.LEVEL_COMPLETE, overridePitch = 1.3f)
        }

        postInvalidateOnAnimation()
    }

    /**
     * Deterministically populates the dock from the shared PRNG seed.
     */
    private fun replenishLiveSeededDock() {
        val stream = livePieceStream ?: run {
            replenishDock()
            return
        }

        val trio = stream.nextTrayTrioShapes()
        for (i in 0 until 3) {
            dockShapes[i] = trio[i]
            engine.dock[i] = trio[i]
        }
        syncDockFromEngine()
    }

    fun executeRelicCyberWareAbility(a: RelicAbilityType) {
        when (a) {
            RelicAbilityType.CHRONO_BURST -> {
                matchTimer.refundSeconds(15)
                dockShapes[2] = PolyominoCatalog.instantiateSpecial(SpecialBlockType.QUANTUM_WARP_VORTEX)
                engine.dock[2] = dockShapes[2]
                syncDockFromEngine()

                SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(), boardRect.centerY(),
                    "+15s // NOVA CORE READY", Color.parseColor("#00E5FF"), animationTimeMs
                )
                juiceCoordinator.triggerShake(0.4f)
                postInvalidateOnAnimation()
            }
            RelicAbilityType.SOLAR_CROSS_LASER -> {
                dockShapes[2] = PolyominoCatalog.instantiateSpecial(SpecialBlockType.CATALYST_CROSSHAIR)
                engine.dock[2] = dockShapes[2]
                syncDockFromEngine()

                SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(), boardRect.centerY(),
                    "CROSS-LASER READY", Color.parseColor("#FFD600"), animationTimeMs
                )
                juiceCoordinator.triggerShake(0.4f)
                postInvalidateOnAnimation()
            }
            RelicAbilityType.WARP_INJECTION -> {
                runState.addResonance(50f)
                dockShapes[2] = PolyominoCatalog.instantiateSpecial(SpecialBlockType.NOVA_CORE_EXPLOSION)
                engine.dock[2] = dockShapes[2]
                syncDockFromEngine()

                SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(), boardRect.centerY(),
                    "ABYSSAL NOVA READY", Color.parseColor("#FF0055"), animationTimeMs
                )
                juiceCoordinator.triggerShake(0.4f)
                postInvalidateOnAnimation()
            }
            RelicAbilityType.SLAG_TRANSMUTATION -> {
                var transmutedCount = 0
                for (r in 0 until 8) {
                    for (c in 0 until 8) {
                        val cell = adventureBoard.grid[r][c]
                        if (cell.isFilled && !cell.isCore) {
                            cell.isFilled = false
                            cell.blockColor = 0
                            engine.setGridValue(c, r, CellType.EMPTY.id)
                            engine.setCellColor(c, r, 0)
                            transmutedCount++
                        }
                    }
                }
                if (transmutedCount > 0) {
                    maxSimultaneousLinesCleared = maxOf(maxSimultaneousLinesCleared, if (transmutedCount >= 2) 2 else 1)
                }
                SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(), boardRect.centerY(),
                    "BIO TRANSMUTATION // $transmutedCount TILES TRANSMUTED", Color.parseColor("#00FF66"), animationTimeMs
                )
                juiceCoordinator.triggerShake(0.5f)
                postInvalidateOnAnimation()
            }
            RelicAbilityType.SUPERNOVA_IMPLOSION -> {
                var purgedCount = 0
                for (r in 2..5) {
                    for (c in 2..5) {
                        val cell = adventureBoard.grid[r][c]
                        if (!cell.isCore && cell.isFilled) {
                            cell.isFilled = false
                            cell.blockColor = 0
                            engine.setGridValue(c, r, CellType.EMPTY.id)
                            engine.setCellColor(c, r, 0)
                            purgedCount++
                        }
                    }
                }
                if (purgedCount > 0) {
                    maxSimultaneousLinesCleared = maxOf(maxSimultaneousLinesCleared, if (purgedCount >= 2) 4 else 1)
                }
                SfxManager.playSfx(SfxType.OVERDRIVE_ACTIVATE)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                juiceCoordinator.spawnPopup(
                    boardRect.centerX(), boardRect.centerY(),
                    "SUPERNOVA IMPLOSION // MATRIX CLEANSED", Color.parseColor("#EA80FC"), animationTimeMs
                )
                juiceCoordinator.triggerShake(0.6f)
                postInvalidateOnAnimation()
            }
            else -> {}
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        BgmManager.setOverdrivePresence(false)
        matchTimer.stop()
        adPreloaderJob?.cancel()
        adPreloaderJob = null
        isAdBreakPending = false
        onAdBreakStateChanged?.invoke(false)
        meltdownJob?.cancel()
        rebootTimerJob?.cancel()
        victoryBonusJob?.cancel()
        pulseChainJob?.cancel()
        textureCache.recycle()
        spriteVfxEngine.recycle()
        mainScope.cancel()
    }
}
