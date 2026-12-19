package com.example.gridsurge.ui

import android.app.Activity
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import com.example.gridsurge.ads.AdManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.gridsurge.R
import com.example.gridsurge.analytics.GridSurgeAnalytics
import com.example.gridsurge.game.ui.ModalOrchestrator
import com.example.gridsurge.game.ui.ModalType
import com.example.gridsurge.features.adventure.engine.NeuralAugmentDraftManager
import com.example.gridsurge.features.adventure.engine.RelicCyberWareManager
import com.example.gridsurge.features.adventure.model.LevelNodeSpec
import com.example.gridsurge.features.adventure.model.MatchPhase
import com.example.gridsurge.features.adventure.model.NeuralAugment
import com.example.gridsurge.features.adventure.model.ObjectiveType
import com.example.gridsurge.features.adventure.model.RelicAbilityType
import com.example.gridsurge.features.adventure.model.StarEvaluationResult
import com.example.gridsurge.features.adventure.ui.dialogs.AdventureVictoryDialog
import com.example.gridsurge.features.adventure.ui.AdventureViewModel
import com.example.gridsurge.features.adventure.ui.dialogs.NeuralAugmentDraftDialog
import com.example.gridsurge.armory.data.ArmoryDataStoreRepository
import com.example.gridsurge.audio.BgmManager
import com.example.gridsurge.audio.BgmTrack
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.audio.VoxAction
import com.example.gridsurge.meta.model.ClaimTriggerReason
import com.example.gridsurge.ui.modal.CallsignClaimModal
import com.example.gridsurge.clash.data.ClashReplayRepository
import com.example.gridsurge.game.clash.network.SupabaseClashRepository
import com.example.gridsurge.game.clash.network.SupabaseProfileRepository
import com.example.gridsurge.game.clash.network.ClashProfileDto
import com.example.gridsurge.game.clash.network.model.LiveMatchmakingPhase
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.gridsurge.ui.clash.components.BlitzClashActiveVisor
import com.example.gridsurge.ui.clash.components.BlitzClashTacticalHud
import com.example.gridsurge.ui.clash.components.ClashEmote
import com.example.gridsurge.ui.clash.components.ClashEmoteController
import com.example.gridsurge.ui.clash.components.OperatorCardData
import com.example.gridsurge.ui.clash.components.OperatorFeatBadge
import com.example.gridsurge.ui.clash.components.LiveClashMatchmakingTerminal
import com.example.gridsurge.ui.clash.components.OverchargeMomentumBar
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.debug.AdDirectorSessionHolder
import com.example.gridsurge.game.TutorialReplaySessionHolder
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.model.CasualDuelRuleset
import com.example.gridsurge.friends.model.FriendDuelSessionHolder
import com.example.gridsurge.friends.model.HeadToHeadSummary
import com.example.gridsurge.friends.model.TacticalPingType
import com.example.gridsurge.game.GridSurgeGameView
import com.example.gridsurge.game.engine.BitboardFeasibilityEngine
import com.example.gridsurge.features.adventure.data.AdventureSectorRegistry
import com.example.gridsurge.features.adventure.ui.components.SegmentedRelicEnergyBar
import com.example.gridsurge.game.blitz.model.BlitzScorecardDebrief
import com.example.gridsurge.game.clash.engine.RivalMatchmakingRegistry
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.clash.model.ClashMmrSettlement
import com.example.gridsurge.game.clash.model.RivalCombatant
import com.example.gridsurge.game.clash.network.model.MatchFindResponse
import com.example.gridsurge.game.glitch.model.DailyGlitchDebriefState
import com.example.gridsurge.game.glitch.model.DailySeedMetadata
import com.example.gridsurge.game.render.ClearedLineEvent
import com.example.gridsurge.game.render.VectorLineClearOverlay
import com.example.gridsurge.game.replay.MatchReplayData
import com.example.gridsurge.game.replay.MatchTelemetryRecorder
import com.example.gridsurge.leaderboard.data.LeaderboardRepository
import com.example.gridsurge.leaderboard.model.GameModeType
import com.example.gridsurge.leaderboard.model.MatchReplayEnvelope
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.meta.data.DailyMissionsRepository
import com.example.gridsurge.meta.data.TacticalTooltipPreferences
import com.example.gridsurge.meta.data.TacticalTooltipState
import com.example.gridsurge.meta.quests.QuestType
import com.example.gridsurge.settings.SettingsManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.example.gridsurge.theme.BackgroundThemeManager
import com.example.gridsurge.theme.ThemeNormalizer
import com.example.gridsurge.ui.components.*
import com.example.gridsurge.ui.dialogs.BlitzClashResultDialog
import com.example.gridsurge.ui.dialogs.BlitzResultDialog
import com.example.gridsurge.ui.dialogs.BlitzClashLinkRequiredDialog
import com.example.gridsurge.ui.dialogs.CyberAvatarRegistry
import com.example.gridsurge.ui.glitch.DailyGlitchResultDialog
import com.example.gridsurge.ui.pause.TacticalPauseTerminalDialog
import com.example.gridsurge.ui.pause.model.PauseMissionTelemetry
import com.example.gridsurge.ui.replay.ReplayTheaterScreen
import com.example.gridsurge.ui.settings.SettingsDialog
import com.example.gridsurge.ui.util.ImmersiveModeHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@Composable
fun GameScreen(
    profileManager: PlayerProfileManager,
    armoryRepository: ArmoryDataStoreRepository,
    dailyMissionsRepository: DailyMissionsRepository,
    adventureViewModel: AdventureViewModel,
    gameMode: Screen,
    levelNumber: Int = 1,
    adventureLevel: LevelNodeSpec? = null,
    onNavigateBack: (Boolean) -> Unit,
    onNavigateToLeaderboard: (() -> Unit)? = null,
    onNavigateToAuth: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isNoAdsPurchased by profileManager.isNoAdsPurchased.collectAsState()

    DisposableEffect(activity) {
        if (activity != null) {
            ImmersiveModeHelper.setKeepScreenOn(activity, true)
        }
        onDispose {
            if (activity != null) {
                ImmersiveModeHelper.setKeepScreenOn(activity, false)
            }
        }
    }

    // Resolve true initial level: prioritize passed LevelNodeSpec over default parameter
    val initialResolvedLevel = remember(levelNumber, adventureLevel) {
        adventureLevel?.levelNumber ?: levelNumber
    }

    var currentStageIndex by remember(initialResolvedLevel) {
        mutableIntStateOf(initialResolvedLevel)
    }

    // Dynamic Single-Source Blueprint & Benchmark Resolution
    val activeBlueprint = remember(currentStageIndex, gameMode) {
        if (gameMode == Screen.GAME_ADVENTURE) {
            AdventureSectorRegistry.getLevelBlueprint(currentStageIndex)
        } else null
    }

    val activeBenchmark = remember(currentStageIndex, gameMode) {
        if (gameMode == Screen.GAME_ADVENTURE) {
            AdventureSectorRegistry.getBenchmark(currentStageIndex)
        } else null
    }

    val relicManager = remember { RelicCyberWareManager() }
    val relicState by relicManager.relicState.collectAsState()
    val draftManager = remember { NeuralAugmentDraftManager() }
    val savedAugmentIds by profileManager.activeSectorAugmentIds.collectAsState()

    LaunchedEffect(savedAugmentIds) {
        draftManager.syncFromSavedAugmentIds(savedAugmentIds)
    }

    val draftOptions by draftManager.draftOptions.collectAsState()
    val activeAugments by draftManager.activeAugments.collectAsState()

    val globalHighScore by profileManager.highScore.collectAsState()
    val blitzHighScore by profileManager.blitzHighScore.collectAsState()
    val glitchBestScore by profileManager.glitchBestScore.collectAsState()
    val highestSectorCleared by profileManager.highestSectorCleared.collectAsState(initial = 0)
    val rawEquippedSkinId by profileManager.equippedBlockSkinId.collectAsState()

    val activeThemeToApply = remember(rawEquippedSkinId) {
        ThemeNormalizer.normalize(rawEquippedSkinId)
    }

    val backgroundRes = remember(gameMode, activeBlueprint, activeThemeToApply) {
        if (activeBlueprint != null) {
            when (activeBlueprint.sectorId) {
                1 -> R.drawable.bg_sector_neon_grid
                2 -> R.drawable.bg_sector_solar_flare
                3 -> R.drawable.bg_sector_crimson_breach
                4 -> R.drawable.bg_sector_toxic_surge
                5 -> R.drawable.bg_sector_quantum_singularity
                else -> R.drawable.bg_sector_neon_grid
            }
        } else {
            val internalMode = when (gameMode) {
                Screen.TIME_BLITZ -> GameModeType.TIME_BLITZ
                Screen.DAILY_GLITCH -> GameModeType.DAILY_GLITCH
                else -> GameModeType.CLASSIC_SURGE
            }
            BackgroundThemeManager.getBackgroundForMode(internalMode, equippedThemeKey = activeThemeToApply)
        }
    }

    val advUiState by adventureViewModel.uiState.collectAsState()
    val equippedRelicName by profileManager.equippedRelicAbilityName.collectAsState()

    val isRelicClaimedForSector = remember(activeBlueprint?.sectorId, advUiState.sectorRecords) {
        val sectorIdx = activeBlueprint?.sectorId ?: 1
        advUiState.sectorRecords[sectorIdx]?.isRelicClaimed ?: false
    }

    val activeRelicAbility = remember<RelicAbilityType>(equippedRelicName, isRelicClaimedForSector, activeBlueprint?.sectorId) {
        val sectorIdx = activeBlueprint?.sectorId ?: 1
        val equipped = try {
            RelicAbilityType.valueOf(equippedRelicName)
        } catch (_: Exception) {
            RelicAbilityType.NONE
        }
        if (equipped != RelicAbilityType.NONE) {
            equipped
        } else if (isRelicClaimedForSector) {
            RelicAbilityType.getRelicForSector(sectorIdx)
        } else {
            RelicAbilityType.NONE
        }
    }

    LaunchedEffect(activeRelicAbility) {
        relicManager.configureRelic(activeRelicAbility)
    }

    LaunchedEffect(gameMode, activeBlueprint) {
        val track = when (gameMode) {
            Screen.GAME_CLASSIC -> BgmTrack.CLASSIC_ENDLESS
            Screen.TIME_BLITZ -> BgmTrack.TIME_BLITZ
            Screen.DAILY_GLITCH -> BgmTrack.DAILY_GLITCH
            Screen.BLITZ_CLASH -> BgmTrack.BLITZ_CLASH
            Screen.GAME_ADVENTURE -> when (activeBlueprint?.sectorId) {
                2 -> BgmTrack.SECTOR_02_SOLAR
                3 -> BgmTrack.SECTOR_03_CRIMSON
                4 -> BgmTrack.SECTOR_04_TOXIC
                5 -> BgmTrack.SECTOR_05_SINGULARITY
                else -> BgmTrack.SECTOR_01_NEON
            }
            else -> BgmTrack.CLASSIC_ENDLESS
        }
        BgmManager.playTrack(context, track)
    }

    val activeModal by ModalOrchestrator.currentModal.collectAsState()

    val scope = rememberCoroutineScope()
    val playerMmr by profileManager.ratingPoints.collectAsState()
    val currentCallsign by profileManager.callsign.collectAsState()
    val starsCount by profileManager.perfectStarsCount.collectAsState()
    val latestBlueprint by rememberUpdatedState(activeBlueprint)
    val latestPlayerMmr by rememberUpdatedState(playerMmr)

    var score by remember { mutableLongStateOf(0L) }
    var combo by remember { mutableIntStateOf(1) }
    var linesClearedTotal by remember { mutableIntStateOf(0) }
    var coresDestroyedTotal by remember { mutableIntStateOf(0) }
    var movesRemaining by remember { mutableIntStateOf(0) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var activeProgressCount by remember { mutableIntStateOf(0) }
    var boardOccupancy by remember { mutableFloatStateOf(0f) }
    var glitchPurged by remember { mutableIntStateOf(0) }
    var resonanceEnergy by remember { mutableFloatStateOf(0f) }
    var lastDropNormX by remember { mutableFloatStateOf(0.5f) }
    var lastDropNormY by remember { mutableFloatStateOf(0.5f) }
    var reviveCountThisRun by remember { mutableIntStateOf(0) }
    var hasRecordedCurrentRun by remember { mutableStateOf(false) }
    var peakComboInRun by remember { mutableIntStateOf(1) }
    var classicGlobalRank by remember { mutableStateOf<Int?>(null) }
    var isClassicRankSyncing by remember { mutableStateOf(false) }
    var isExitingToHub by remember { mutableStateOf(false) }
    var isAdBreakPending by remember { mutableStateOf(false) }
    var showInitialSetupCallsignClaim by remember { mutableStateOf(false) }
    var pendingFtueExitCompleted by remember { mutableStateOf(false) }
    var activeWalkthroughStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(currentStageIndex) {
        reviveCountThisRun = 0
        hasRecordedCurrentRun = false
    }
    val isFtueCompleted by profileManager.isFtueCompleted.collectAsState()

    val isAdDirectorMode = remember(gameMode) {
        (gameMode == Screen.GAME_CLASSIC || gameMode == Screen.BLITZ_CLASH) &&
                BuildConfig.DEBUG &&
                AdDirectorSessionHolder.consumeIsActive()
    }
    val isTutorialReplayMode = remember(gameMode) {
        gameMode == Screen.GAME_CLASSIC && TutorialReplaySessionHolder.consumeReplay()
    }
    var adDirectorSkinIndex by remember { mutableIntStateOf(0) }
    var adDirectorBarVisible by remember { mutableStateOf(true) }
    val adDirectorSkins = remember { listOf("singularity", "supernova", "void", "tesseract") }

    val exitToHub: (Boolean) -> Unit = exit@{ completed ->
        if (isExitingToHub) return@exit
        if (isAdDirectorMode) {
            isExitingToHub = true
            onNavigateBack(false)
            return@exit
        }
        if (!hasRecordedCurrentRun && score > 0L &&
            (gameMode == Screen.GAME_CLASSIC || gameMode == Screen.TIME_BLITZ || gameMode == Screen.DAILY_GLITCH)
        ) {
            hasRecordedCurrentRun = true
            val peakCombo = maxOf(combo, peakComboInRun)
            val earnedStars = when (gameMode) {
                Screen.TIME_BLITZ -> (score / 1000L).toInt().coerceIn(10, 150)
                Screen.DAILY_GLITCH -> (score / 2000L).toInt().coerceIn(5, 50)
                else -> (score / 1500L).toInt().coerceIn(5, 50)
            }
            profileManager.recordGameResult(score.toInt(), peakCombo, earnedStars, gameModeName = gameMode.name)
            GridSurgeAnalytics.logMatchCompleted(gameMode.name, score, if (completed) "COMPLETED" else "FORFEIT")

            val storageKey = when (gameMode) {
                Screen.TIME_BLITZ -> GameModeType.TIME_BLITZ.storageKey
                Screen.DAILY_GLITCH -> GameModeType.DAILY_GLITCH.storageKey
                else -> GameModeType.CLASSIC_SURGE.storageKey
            }
            val matchEnvelope = MatchReplayEnvelope(
                matchId = "MATCH_${System.currentTimeMillis()}",
                userId = profileManager.accountUid,
                callsign = profileManager.callsign.value,
                mode = storageKey,
                seed = System.currentTimeMillis(),
                claimedScore = score,
                totalLinesCleared = linesClearedTotal,
                maxComboReached = peakCombo,
                durationMs = elapsedSeconds * 1000L,
                moves = emptyList(),
                clientSignature = ""
            )
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                LeaderboardRepository().submitVerifiedMatch(matchEnvelope)
            }
        }

        val hasCustomCallsign = currentCallsign.isNotBlank() &&
            currentCallsign != "AGENT_001" &&
            currentCallsign != "OPERATIVE" &&
            currentCallsign != "OPERATIVE_X"
        if (!isFtueCompleted && !hasCustomCallsign) {
            ModalOrchestrator.clearAll()
            pendingFtueExitCompleted = completed
            showInitialSetupCallsignClaim = true
            return@exit
        }

        if (!isFtueCompleted) {
            profileManager.markFtueCompleted()
        }
        if (activity != null && !isNoAdsPurchased && isFtueCompleted) {
            isExitingToHub = true
            AdManager.showInterstitialAd(
                activity = activity,
                isNoAdsPurchased = false,
                onAdDismissed = {
                    onNavigateBack(completed)
                }
            )
        } else {
            isExitingToHub = true
            onNavigateBack(completed)
        }
    }
    var glitchDebriefState by remember { mutableStateOf<DailyGlitchDebriefState?>(null) }
    var pendingGlitchDebriefForReplay by remember { mutableStateOf<DailyGlitchDebriefState?>(null) }
    var blitzDebriefState by remember { mutableStateOf<BlitzScorecardDebrief?>(null) }
    var topDailyGlitchScore by remember { mutableStateOf<Long?>(null) }
    var hasCelebratedDailyCrown by remember { mutableStateOf(false) }
    var activeVectorClears by remember { mutableStateOf<List<ClearedLineEvent>>(emptyList()) }

    LaunchedEffect(gameMode) {
        if (gameMode == Screen.DAILY_GLITCH) {
            hasCelebratedDailyCrown = false
            val (entries, _) = withContext(Dispatchers.IO) {
                LeaderboardRepository()
                    .fetchLeaderboard(GameModeType.DAILY_GLITCH, profileManager.accountUid)
                    .getOrDefault(Pair(emptyList(), null))
            }
            topDailyGlitchScore = entries.firstOrNull()?.score?.takeIf { it > 0L }
        }
    }

    LaunchedEffect(score, topDailyGlitchScore) {
        val targetTop = topDailyGlitchScore
        if (gameMode == Screen.DAILY_GLITCH && targetTop != null && score > targetTop && !hasCelebratedDailyCrown) {
            hasCelebratedDailyCrown = true
            SfxManager.playSfx(SfxType.AUGMENT_DRAFTED)
        }
    }

    val tooltipPrefs = remember(context) { TacticalTooltipPreferences(context) }
    val tooltipState by tooltipPrefs.stateFlow.collectAsState(initial = TacticalTooltipState(isLoaded = false))
    val latestTooltipState by rememberUpdatedState(tooltipState)
    var activeMicroTooltip by remember { mutableStateOf<TacticalMicroTooltipType?>(null) }
    val onFirstPulseNodeArmed: () -> Unit = {
        val ts = latestTooltipState
        if (ts.isLoaded && !ts.hasSeenPulseNode && activeMicroTooltip == null) {
            activeMicroTooltip = TacticalMicroTooltipType.PULSE_NODE
            scope.launch(Dispatchers.IO) {
                tooltipPrefs.markPulseNodeSeen()
            }
        }
    }
    val onFirstPhaseReserveUnlocked: () -> Unit = {
        val ts = latestTooltipState
        if (ts.isLoaded && !ts.hasSeenPhaseReserve && activeMicroTooltip == null) {
            activeMicroTooltip = TacticalMicroTooltipType.PHASE_RESERVE
            scope.launch(Dispatchers.IO) {
                tooltipPrefs.markPhaseReserveSeen()
            }
        }
    }

    var rivalScore by remember { mutableLongStateOf(0L) }
    var maxComboInClash by remember { mutableIntStateOf(0) }
    var linesClearedInClash by remember { mutableIntStateOf(0) }
    var playerFlushesInClash by remember { mutableIntStateOf(0) }
    var playerApmInClash by remember { mutableIntStateOf(0) }
    var rivalLinesInClash by remember { mutableIntStateOf(0) }
    var rivalMaxComboInClash by remember { mutableIntStateOf(0) }
    var rivalApmInClash by remember { mutableIntStateOf(0) }
    var rivalFlushesInClash by remember { mutableIntStateOf(0) }
    var rivalBoardOccupancy by remember { mutableFloatStateOf(0f) }
    var rivalBoardMask by remember { mutableLongStateOf(0L) }
    var activeRivalEmote by remember { mutableStateOf<ClashEmote?>(null) }
    var leadEdgeGlowState by remember { mutableIntStateOf(0) }
    var lastClashLeadSign by remember { mutableIntStateOf(0) }
    var matchReplayData by remember { mutableStateOf<MatchReplayData?>(null) }
    var replayInitialMoveIndex by remember { mutableStateOf<Int?>(null) }
    var replayOriginMode by remember { mutableStateOf("CLASH") }
    var ratingDelta by remember { mutableIntStateOf(0) }
    var preMatchMmrInClash by remember { mutableIntStateOf(playerMmr) }
    var starsEarnedInClash by remember { mutableIntStateOf(0) }
    var finalTimeSec by remember { mutableIntStateOf(0) }
    var gameViewRef by remember { mutableStateOf<GridSurgeGameView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestGameViewRef by rememberUpdatedState(gameViewRef)
    val latestActiveModal by rememberUpdatedState(activeModal)
    var pausedByLifecycle by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    val view = latestGameViewRef
                    if (view != null &&
                        !view.isClashModeActive &&
                        view.matchPhase == MatchPhase.IN_PROGRESS &&
                        !view.isEnginePaused
                    ) {
                        view.pauseEngine()
                        pausedByLifecycle = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (pausedByLifecycle) {
                        pausedByLifecycle = false
                        val view = latestGameViewRef
                        if (view != null &&
                            latestActiveModal == ModalType.NONE &&
                            view.matchPhase == MatchPhase.IN_PROGRESS
                        ) {
                            view.resumeEngine()
                        }
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    var victoryEvaluationResult by remember { mutableStateOf<StarEvaluationResult?>(null) }
    var isWinner by remember { mutableStateOf(false) }
    var isForfeitVictory by remember { mutableStateOf(false) }

    val linkedEmail by profileManager.linkedEmail.collectAsState()
    var showBlitzClashLinkRequiredDialog by remember { mutableStateOf(false) }

    var isBlitzSearching by remember { mutableStateOf(gameMode == Screen.BLITZ_CLASH) }
    var blitzMatchmakingPhase by remember {
        mutableStateOf(
            if (gameMode == Screen.BLITZ_CLASH && FriendDuelSessionHolder.hasPending()) {
                LiveMatchmakingPhase.STAGING_COUNTDOWN
            } else {
                LiveMatchmakingPhase.SEARCHING_QUEUE
            }
        )
    }
    var blitzElapsedSec by remember { mutableIntStateOf(0) }
    var blitzSearchWindowMmr by remember { mutableIntStateOf(60) }
    var blitzMatchedRival by remember { mutableStateOf<RivalCombatant?>(null) }
    var blitzCountdownRemainingSec by remember { mutableIntStateOf(3) }
    var activeLiveRoomId by remember { mutableStateOf<String?>(null) }
    var rivalActionTickerText by remember { mutableStateOf<String?>(null) }
    var activePlayerCard by remember { mutableStateOf<OperatorCardData?>(null) }
    var activeRivalCard by remember { mutableStateOf<OperatorCardData?>(null) }
    var clashSearchTrigger by remember { mutableIntStateOf(0) }
    var hasSettledCurrentClash by remember { mutableStateOf(false) }
    var isCasualFriendDuel by remember {
        mutableStateOf(gameMode == Screen.BLITZ_CLASH && FriendDuelSessionHolder.hasPending())
    }
    var activeCasualRuleset by remember { mutableStateOf(CasualDuelRuleset.STANDARD) }
    var activeCasualH2H by remember { mutableStateOf<HeadToHeadSummary?>(null) }
    var activeFriendInviteId by remember { mutableStateOf<String?>(null) }
    var lastCasualRivalProfile by remember { mutableStateOf<ClashProfileDto?>(null) }
    var casualRematchWaitingInviteId by remember { mutableStateOf<String?>(null) }
    var casualRematchWaitSec by remember { mutableIntStateOf(0) }
    var sentPostMatchPingCode by remember { mutableStateOf<String?>(null) }
    var friendRequestSentToRival by remember { mutableStateOf(false) }
    var isRivalAlreadyFriend by remember { mutableStateOf(false) }
    val clashRepo = remember { SupabaseClashRepository() }
    val friendsRepo = remember { FriendsRepository() }

    LaunchedEffect(casualRematchWaitingInviteId) {
        val inviteId = casualRematchWaitingInviteId ?: return@LaunchedEffect
        val rivalProfile = lastCasualRivalProfile ?: run {
            casualRematchWaitingInviteId = null
            return@LaunchedEffect
        }
        casualRematchWaitSec = 0
        val waitStartMs = SystemClock.elapsedRealtime()
        while (casualRematchWaitingInviteId == inviteId) {
            val elapsedSec = ((SystemClock.elapsedRealtime() - waitStartMs) / 1000L).toInt()
            casualRematchWaitSec = elapsedSec
            if (elapsedSec >= 35) {
                friendsRepo.updateDuelInviteStatus(inviteId, "expired")
                casualRematchWaitingInviteId = null
                Toast.makeText(context, "Rematch request timed out.", Toast.LENGTH_SHORT).show()
                break
            }
            val pollResult = friendsRepo.pollDuelInviteStatus(inviteId, rivalProfile)
            val pair = pollResult.getOrNull()
            if (pair != null) {
                val (status, cfg) = pair
                if (status == "accepted" && cfg != null) {
                    casualRematchWaitingInviteId = null
                    FriendDuelSessionHolder.stage(cfg)
                    ModalOrchestrator.dismissModal(ModalType.CLASH_RESULT)
                    replayInitialMoveIndex = null
                    hasSettledCurrentClash = false
                    hasRecordedCurrentRun = false
                    score = 0L
                    rivalScore = 0L
                    combo = 1
                    linesClearedTotal = 0
                    maxComboInClash = 0
                    linesClearedInClash = 0
                    playerFlushesInClash = 0
                    playerApmInClash = 0
                    rivalLinesInClash = 0
                    rivalMaxComboInClash = 0
                    rivalApmInClash = 0
                    rivalFlushesInClash = 0
                    rivalBoardOccupancy = 0f
                    rivalBoardMask = 0L
                    activeRivalEmote = null
                    leadEdgeGlowState = 0
                    lastClashLeadSign = 0
                    isForfeitVictory = false
                    activeLiveRoomId = null
                    blitzMatchedRival = null
                    blitzElapsedSec = 0
                    sentPostMatchPingCode = null
                    blitzMatchmakingPhase = LiveMatchmakingPhase.STAGING_COUNTDOWN
                    isBlitzSearching = true
                    clashSearchTrigger++
                    break
                } else if (status == "declined" || status == "cancelled" || status == "expired") {
                    casualRematchWaitingInviteId = null
                    Toast.makeText(
                        context,
                        "${rivalProfile.callsign} ${if (status == "declined") "declined rematch." else "unavailable."}",
                        Toast.LENGTH_SHORT
                    ).show()
                    break
                }
            }
            delay(600L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ModalOrchestrator.clearAll()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                if (gameMode == Screen.BLITZ_CLASH) {
                    clashRepo.cancelQueue(profileManager.accountUid)
                }
                clashRepo.disconnectRoom()
            }
        }
    }

    LaunchedEffect(clashSearchTrigger) {
        if (gameMode == Screen.BLITZ_CLASH) {
            hasSettledCurrentClash = false
            if (linkedEmail.isNullOrBlank()) {
                isBlitzSearching = false
                showBlitzClashLinkRequiredDialog = true
                return@LaunchedEffect
            }
            val isValidSession = profileManager.verifyActiveSessionValidity()
            if (!isValidSession) return@LaunchedEffect

            val localUserId = profileManager.accountUid
            val localCallsign = profileManager.callsign.value.ifBlank { "OPERATOR" }
            val localMmr = profileManager.ratingPoints.value.coerceAtLeast(500)
            val localAvatarKey = profileManager.avatarKey.value.ifBlank { "avatar_caucasian_male" }
            val localEquippedBadgesStr = profileManager.getEquippedFeatBadges().take(3).joinToString(",")

            // Make sure previous socket session is disconnected cleanly
            clashRepo.disconnectRoom()

            val pendingFriendDuel = FriendDuelSessionHolder.consume()
            val matchResult = if (pendingFriendDuel != null) {
                isCasualFriendDuel = pendingFriendDuel.isCasualFriendDuel
                activeFriendInviteId = pendingFriendDuel.inviteId
                lastCasualRivalProfile = pendingFriendDuel.rivalProfile
                activeCasualRuleset = pendingFriendDuel.ruleset
                activeCasualH2H = pendingFriendDuel.h2hSummary
                sentPostMatchPingCode = null
                MatchFindResponse(
                    status = "MATCH_FOUND",
                    room_id = pendingFriendDuel.roomId,
                    shared_seed = pendingFriendDuel.sharedSeed,
                    start_epoch_ms = pendingFriendDuel.startEpochMs,
                    server_now_ms = pendingFriendDuel.serverNowMs,
                    rival_id = pendingFriendDuel.rivalProfile.userId,
                    rival_callsign = pendingFriendDuel.rivalProfile.callsign,
                    rival_mmr = pendingFriendDuel.rivalProfile.ratingMmr,
                    rival_avatar_key = pendingFriendDuel.rivalProfile.avatarId,
                    rival_equipped_badges = pendingFriendDuel.rivalProfile.equippedBadges.joinToString(",")
                )
            } else {
                isCasualFriendDuel = false
                activeFriendInviteId = null
                activeCasualRuleset = CasualDuelRuleset.STANDARD
                activeCasualH2H = null
                sentPostMatchPingCode = null
                try {
                    withTimeout(14_000L) {
                        clashRepo.findMatch(
                            userId = localUserId,
                            callsign = localCallsign,
                            currentMmr = localMmr,
                            avatarKey = localAvatarKey,
                            equippedBadges = localEquippedBadgesStr,
                            onSearching = { window, elapsed ->
                                blitzSearchWindowMmr = window
                                blitzElapsedSec = elapsed
                            }
                        )
                    }
                } catch (e: Exception) {
                    Log.w("GameScreen", "Match search ended: ${e.message}")
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        clashRepo.cancelQueue(localUserId)
                    }
                    null
                }
            }

            if (matchResult != null && matchResult.status == "MATCH_FOUND" && matchResult.room_id != null) {
                activeLiveRoomId = matchResult.room_id
                val seed = matchResult.shared_seed ?: 1337L
                val rawStart = matchResult.start_epoch_ms ?: 0L
                val serverNowMs = matchResult.server_now_ms ?: 0L

                val remainingUntilStartMs = FriendsRepository.computeSynchronizedRemainingMs(
                    startEpochMs = rawStart,
                    serverNowMs = serverNowMs,
                    capturedAtMonoMs = pendingFriendDuel?.capturedAtMonoMs ?: 0L,
                    currentMonoMs = SystemClock.elapsedRealtime(),
                    isCasualFriendDuel = isCasualFriendDuel
                )

                val localStartEpoch = System.currentTimeMillis() + remainingUntilStartMs

                withContext(Dispatchers.Main) {
                    val rivalId = matchResult.rival_id
                    val rivalProfile: ClashProfileDto? = pendingFriendDuel?.rivalProfile
                        ?: if (!rivalId.isNullOrBlank()) {
                            SupabaseProfileRepository.fetchOpponentProfile(rivalId).getOrNull()
                        } else null

                    val rivalMmrVal = rivalProfile?.ratingMmr ?: matchResult.rival_mmr ?: 500
                    val rivalTier = ClashRankCalculator.getRankInfo(rivalMmrVal).tierTitle
                    val rivalAvatar = rivalProfile?.avatarId?.ifEmpty { null } ?: matchResult.rival_avatar_key ?: "avatar_cyber_ninja"
                    val rivalBadgesList = if (rivalProfile != null && rivalProfile.equippedBadges.isNotEmpty()) {
                        rivalProfile.equippedBadges
                    } else if (!matchResult.rival_equipped_badges.isNullOrBlank()) {
                        matchResult.rival_equipped_badges.split(",").map { it.trim() }
                    } else {
                        emptyList()
                    }

                    val rivalVictoriesVal = rivalProfile?.victories ?: 0
                    val rivalDefeatsVal = rivalProfile?.defeats ?: 0
                    val rivalTotalClashes = rivalVictoriesVal + rivalDefeatsVal
                    val computedRivalLevel = if (rivalProfile != null && rivalProfile.matchesPlayed > 0 && rivalTotalClashes > 0) {
                        ((rivalProfile.matchesPlayed / 5) + 1).coerceIn(1, 99)
                    } else if (rivalTotalClashes > 0) {
                        ((rivalTotalClashes / 5) + 1).coerceIn(1, 99)
                    } else {
                        1
                    }

                    blitzMatchedRival = RivalCombatant(
                        rivalId = rivalId ?: "",
                        callsign = rivalProfile?.callsign?.ifEmpty { null } ?: matchResult.rival_callsign ?: "RIVAL_OPERATOR",
                        tierTitle = rivalTier,
                        currentMmr = rivalMmrVal,
                        targetScore = 0L,
                        avgPpm = 35,
                        avatarKey = rivalAvatar,
                        equippedBadgeIds = rivalBadgesList,
                        victories = rivalVictoriesVal,
                        defeats = rivalDefeatsVal,
                        level = computedRivalLevel
                    )
                    blitzMatchmakingPhase = LiveMatchmakingPhase.STAGING_COUNTDOWN
                    friendRequestSentToRival = false
                    isRivalAlreadyFriend = false
                    if (!rivalId.isNullOrBlank() && !isCasualFriendDuel) {
                        scope.launch {
                            val ids = friendsRepo.fetchFriendUserIds(localUserId)
                            isRivalAlreadyFriend = rivalId in ids
                        }
                    }

                    val matchDurSec = if (isCasualFriendDuel) activeCasualRuleset.durationSec else 90
                    val matchSabotageMult = if (isCasualFriendDuel) activeCasualRuleset.sabotageMultiplier else 1
                    gameViewRef?.prepareLiveClashDuel(
                        sharedSeed = seed,
                        startEpochMs = localStartEpoch,
                        totalSeconds = matchDurSec,
                        sabotageMultiplier = matchSabotageMult
                    )

                    clashRepo.onRemoteCombatReceived = { packet ->
                        rivalScore = packet.score
                        if (packet.tko) {
                            isForfeitVictory = true
                        }
                        gameViewRef?.onRemoteCombatTelemetryReceived(
                            packet.score, packet.lines, packet.combo, packet.fever, packet.tko
                        )

                        rivalLinesInClash += packet.lines
                        rivalMaxComboInClash = maxOf(rivalMaxComboInClash, packet.combo)
                        if (packet.apm > 0) rivalApmInClash = packet.apm
                        if (packet.flushes > 0) rivalFlushesInClash += packet.flushes
                        rivalBoardMask = packet.boardMask
                        rivalBoardOccupancy = if (packet.boardOccupancy > 0f) {
                            packet.boardOccupancy.coerceIn(0f, 1f)
                        } else {
                            ((rivalBoardOccupancy * 0.65f) + 0.14f - (packet.lines * 0.12f)).coerceIn(0.10f, 0.92f)
                        }

                        val actionTag = when {
                            packet.lines >= 4 -> "[ RIVAL // QUAD NULLIFIER ]"
                            packet.lines >= 2 -> "[ RIVAL // DUAL CLEAR ]"
                            packet.combo >= 3 -> "[ RIVAL // OVERDRIVE x${packet.combo} ]"
                            else -> null
                        }

                        if (actionTag != null) {
                            rivalActionTickerText = actionTag
                            scope.launch {
                                delay(1800L)
                                if (rivalActionTickerText == actionTag) {
                                    rivalActionTickerText = null
                                }
                            }
                        }
                    }
                    clashRepo.onRemoteEmoteReceived = { emoteId ->
                        val emote = ClashEmote.entries.firstOrNull { it.id.equals(emoteId, ignoreCase = true) }
                        if (emote != null) {
                            activeRivalEmote = emote
                            SfxManager.playSfx(SfxType.EMOTE_HOVER)
                            scope.launch {
                                delay(2600L)
                                if (activeRivalEmote == emote) {
                                    activeRivalEmote = null
                                }
                            }
                        }
                    }
                    clashRepo.onRemoteHandshakeReceived = { rivalAvatarKey, rivalBadgesStr ->
                        val rivalBadgesList = if (rivalBadgesStr.isNotBlank()) {
                            rivalBadgesStr.split(",").map { it.trim() }
                        } else {
                            emptyList()
                        }

                        blitzMatchedRival = blitzMatchedRival?.copy(
                            avatarKey = rivalAvatarKey,
                            equippedBadgeIds = rivalBadgesList
                        )
                    }

                    clashRepo.onOpponentDropped = {
                        isForfeitVictory = true
                        gameViewRef?.let { view ->
                            view.isTouchLocked = true
                            view.isEnginePaused = true
                            SfxManager.playSfx(SfxType.LEVEL_COMPLETE, overridePitch = 1.3f)
                            view.ghostDuelEngine.concludeMatchWithVictory(view.currentScore)
                        }
                    }
                }

                scope.launch(Dispatchers.IO) {
                    clashRepo.joinMatchRoom(matchResult.room_id, localUserId)
                    clashRepo.broadcastHandshake(localAvatarKey, localEquippedBadgesStr)
                }

                withContext(Dispatchers.Main) {
                    SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                    var lastStep = -1
                    while (System.currentTimeMillis() < localStartEpoch) {
                        val remainingMs = localStartEpoch - System.currentTimeMillis()
                        val step = ((remainingMs + 999) / 1000).toInt().coerceIn(1, 6)
                        if (step != lastStep) {
                            lastStep = step
                            blitzCountdownRemainingSec = step
                            SfxManager.playSfx(SfxType.SNAP_TICK)
                        }
                        delay(30L)
                    }
                }

                withContext(Dispatchers.Main) {
                    isBlitzSearching = false
                    blitzMatchmakingPhase = LiveMatchmakingPhase.DUEL_ACTIVE
                    val matchDurSec = if (isCasualFriendDuel) activeCasualRuleset.durationSec else 90
                    val matchSabotageMult = if (isCasualFriendDuel) activeCasualRuleset.sabotageMultiplier else 1
                    gameViewRef?.launchLiveClashDuel(
                        sharedSeed = seed,
                        startEpochMs = localStartEpoch,
                        totalSeconds = matchDurSec,
                        sabotageMultiplier = matchSabotageMult
                    )
                }
            } else {
                withContext(Dispatchers.Main) {
                    isBlitzSearching = false
                    val generatedRival = RivalMatchmakingRegistry.generateOpponent(playerMmr)
                    blitzMatchedRival = generatedRival
                    val ghostReplay = ClashReplayRepository.fetchRandomRivalReplay(
                        excludeCallsign = profileManager.callsign.value
                    )
                    gameViewRef?.startBlitzClashDuel(ghostReplay)
                }
            }
        }
    }

    LaunchedEffect(highestSectorCleared, gameViewRef) {
        gameViewRef?.highestSectorCleared = highestSectorCleared
    }

    LaunchedEffect(activeAugments, gameViewRef) {
        gameViewRef?.activeAugments = activeAugments
    }

    val starsBalance by profileManager.starCurrency.collectAsState()
    val hasUsedRevive = gameViewRef?.hasUsedReviveThisRun ?: false
    val isAdShowing by AdManager.isAdShowing.collectAsState()

    BackHandler(enabled = true) {
        if (isAdShowing || isAdBreakPending || isExitingToHub || showInitialSetupCallsignClaim) {
            return@BackHandler
        }
        if (glitchDebriefState != null) {
            SfxManager.playBackAction()
            glitchDebriefState = null
            exitToHub(true)
            return@BackHandler
        }
        if (gameMode == Screen.BLITZ_CLASH && isBlitzSearching) {
            SfxManager.playBackAction()
            val localUserId = profileManager.accountUid
            isBlitzSearching = false
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                clashRepo.cancelQueue(localUserId)
                clashRepo.disconnectRoom()
            }
            onNavigateBack(false)
            return@BackHandler
        }
        when (activeModal) {
            ModalType.SETTINGS -> {
                SfxManager.playBackAction()
                ModalOrchestrator.dismissModal(ModalType.SETTINGS)
                ModalOrchestrator.showModal(ModalType.PAUSE)
            }
            ModalType.PAUSE -> {
                SfxManager.playBackAction()
                ModalOrchestrator.dismissModal(ModalType.PAUSE)
                gameViewRef?.resumeEngine()
            }
            ModalType.REPLAY_THEATER -> {
                SfxManager.playBackAction()
                ModalOrchestrator.dismissModal(ModalType.REPLAY_THEATER)
                replayInitialMoveIndex = null
                when (replayOriginMode) {
                    "BLITZ", "CLASSIC" -> ModalOrchestrator.showModal(ModalType.GAME_OVER)
                    "GLITCH" -> {
                        glitchDebriefState = pendingGlitchDebriefForReplay
                        pendingGlitchDebriefForReplay = null
                    }
                    else -> ModalOrchestrator.showModal(ModalType.CLASH_RESULT)
                }
            }
            ModalType.CLASH_RESULT -> {
                SfxManager.playBackAction()
                ModalOrchestrator.clearAll()
                exitToHub(false)
            }
            ModalType.GAME_OVER, ModalType.VICTORY -> {
                SfxManager.playBackAction()
                val isVic = activeModal == ModalType.VICTORY
                ModalOrchestrator.clearAll()
                exitToHub(isVic)
            }
            ModalType.AUGMENT_DRAFT -> {
                // Deliberately consume Back during augment draft selection
            }
            ModalType.NONE -> {
                SfxManager.playSfx(SfxType.MODAL_WHOOSH)
                ModalOrchestrator.showModal(ModalType.PAUSE)
                gameViewRef?.pauseEngine()
            }
        }
    }

    val blurEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activeModal == ModalType.PAUSE) {
        RenderEffect.createBlurEffect(14f, 14f, Shader.TileMode.CLAMP).asComposeRenderEffect()
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { renderEffect = blurEffect }
    ) {
        Image(
            painter = painterResource(id = backgroundRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Box(modifier = Modifier.fillMaxSize().background(Color(0x990A0C14)))

        // The Compose-aware clock ticker for Blitz Clash
        var liveDuelSecondsState by remember { mutableIntStateOf(90) }

        LaunchedEffect(blitzMatchmakingPhase, activeLiveRoomId) {
            if (blitzMatchmakingPhase == LiveMatchmakingPhase.DUEL_ACTIVE) {
                while (isActive) {
                    val actualSeconds = gameViewRef?.currentDuelRemainingSeconds ?: 0
                    if (liveDuelSecondsState != actualSeconds) {
                        liveDuelSecondsState = actualSeconds
                    }
                    delay(250L) // Poll rapidly so the UI clock updates every second
                }
            }
        }

        // Critical PvP Deficit Warning Vignette
        val settingsState by SettingsManager.getInstance(context).settingsState.collectAsState()
        val isReducedFlash = settingsState.isReducedFlashEnabled

        if (gameMode == Screen.BLITZ_CLASH && !isBlitzSearching) {
            val currentRivalScore = gameViewRef?.currentRivalScore ?: 0L
            val isCriticalDeficit = (currentRivalScore - score) >= 2000L || liveDuelSecondsState <= 10
            val infiniteTransition = rememberInfiniteTransition(label = "dangerVignette")
            val dangerAlpha by infiniteTransition.animateFloat(
                initialValue = 0.08f,
                targetValue = if (isCriticalDeficit) 0.35f else 0.0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dangerAlpha"
            )

            if (isCriticalDeficit) {
                val alpha = if (isReducedFlash) 0.12f else dangerAlpha
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color.Transparent, Color(0xFFFF0055).copy(alpha = alpha)),
                                radius = 1400f
                            )
                        )
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            val currentRivalScore = gameViewRef?.currentRivalScore ?: 0L

            if (gameMode == Screen.BLITZ_CLASH && !isBlitzSearching) {
                val userLevel = profileManager.getOperativeLevel()
                val playerWins by profileManager.clashWins.collectAsState()
                val playerLosses by profileManager.clashLosses.collectAsState()
                val playerWinLossStr = ClashRankCalculator.formatWinLossRecord(playerWins, playerLosses)
                val playerActiveTitle by profileManager.activeTitle.collectAsState()
                val playerWinStreak by profileManager.clashWinStreak.collectAsState()

                val playerAvatarKey by profileManager.avatarKey.collectAsState()
                val localAvatarPreset = CyberAvatarRegistry.getPresetById(playerAvatarKey)
                val localCrestResId = ClashRankCalculator.getRankInfo(playerMmr).badgeCrestResId

                val localBadges = remember(profileManager) {
                    profileManager.getEquippedFeatBadges().mapNotNull { OperatorFeatBadge.fromId(it) }.distinct()
                }

                val playerCard = OperatorCardData(
                    callsign = currentCallsign.ifBlank { "OPERATOR" },
                    level = userLevel,
                    tierTitle = ClashRankCalculator.getRankInfo(playerMmr).tierTitle,
                    mmr = playerMmr,
                    winLossRatio = playerWinLossStr,
                    equippedBadges = localBadges,
                    isLocalPlayer = true,
                    avatarResId = localAvatarPreset.iconRes,
                    rankCrestResId = localCrestResId,
                    activeTitle = playerActiveTitle,
                    winStreak = playerWinStreak
                )
                activePlayerCard = playerCard

                val rivalMmrVal = blitzMatchedRival?.currentMmr ?: playerMmr
                val rivalCallsignStr = blitzMatchedRival?.callsign ?: "RIVAL"
                val rivalVictories = blitzMatchedRival?.victories ?: 0
                val rivalDefeats = blitzMatchedRival?.defeats ?: 0
                val rivalTotalGames = rivalVictories + rivalDefeats
                val rivalLevel = blitzMatchedRival?.level?.takeIf { it > 0 } ?: if (rivalTotalGames > 0) ((rivalTotalGames / 5) + 1).coerceIn(1, 99) else 1
                val rivalWinLossStr = ClashRankCalculator.formatWinLossRecord(rivalVictories, rivalDefeats)

                val rivalBadges = remember(blitzMatchedRival?.equippedBadgeIds) {
                    blitzMatchedRival?.equippedBadgeIds?.mapNotNull { OperatorFeatBadge.fromId(it) }?.distinct() ?: emptyList()
                }

                val rivalAvatarPreset = remember(blitzMatchedRival?.avatarKey) {
                    val key = blitzMatchedRival?.avatarKey
                    if (!key.isNullOrBlank()) {
                        CyberAvatarRegistry.getPresetById(key)
                    } else {
                        val presets = CyberAvatarRegistry.PRESETS
                        val index = Math.abs(rivalCallsignStr.hashCode()) % presets.size
                        presets[index]
                    }
                }
                val rivalCrestResId = ClashRankCalculator.getRankInfo(rivalMmrVal).badgeCrestResId

                val rivalCard = OperatorCardData(
                    callsign = rivalCallsignStr,
                    level = rivalLevel,
                    tierTitle = ClashRankCalculator.getRankInfo(rivalMmrVal).tierTitle,
                    mmr = rivalMmrVal,
                    winLossRatio = rivalWinLossStr,
                    equippedBadges = rivalBadges,
                    isLocalPlayer = false,
                    avatarResId = rivalAvatarPreset.iconRes,
                    rankCrestResId = rivalCrestResId,
                    activeTitle = blitzMatchedRival?.tierTitle ?: "GRID INITIATE"
                )
                activeRivalCard = rivalCard

                val displaySecondsRemaining = remember(elapsedSeconds, liveDuelSecondsState) {
                    val duelSec = gameViewRef?.currentDuelRemainingSeconds ?: 0
                    if (gameMode == Screen.BLITZ_CLASH) {
                        duelSec.coerceIn(0, 90)
                    } else if (duelSec in 1..90) {
                        duelSec
                    } else {
                        (90 - elapsedSeconds).coerceAtLeast(0)
                    }
                }

                LaunchedEffect(score, rivalScore, blitzMatchmakingPhase, gameMode) {
                    if (gameMode != Screen.BLITZ_CLASH || blitzMatchmakingPhase != LiveMatchmakingPhase.DUEL_ACTIVE) return@LaunchedEffect
                    val sign = when {
                        score > rivalScore -> 1
                        score < rivalScore -> -1
                        else -> 0
                    }
                    if (sign != 0 && lastClashLeadSign != 0 && sign != lastClashLeadSign) {
                        leadEdgeGlowState = sign
                        SfxManager.playVox(if (sign > 0) VoxAction.LEAD_SECURED else VoxAction.LEAD_LOST)
                        delay(950L)
                        leadEdgeGlowState = 0
                    }
                    if (sign != 0) {
                        lastClashLeadSign = sign
                    }
                }

                BlitzClashTacticalHud(
                    playerCard = playerCard,
                    rivalCard = rivalCard,
                    playerScore = score,
                    rivalScore = rivalScore,
                    secondsRemaining = displaySecondsRemaining,
                    boardOccupancy = boardOccupancy,
                    rivalBoardOccupancy = rivalBoardOccupancy,
                    rivalBoardMask = rivalBoardMask,
                    rivalActionTickerText = rivalActionTickerText,
                    activeRivalEmote = activeRivalEmote,
                    modifier = Modifier
                )
            } else if (gameMode != Screen.BLITZ_CLASH) {
                val headerMode = when (gameMode) {
                    Screen.GAME_CLASSIC -> VisorGameMode.CLASSIC
                    Screen.GAME_ADVENTURE -> VisorGameMode.ADVENTURE
                    Screen.TIME_BLITZ -> VisorGameMode.TIME_BLITZ
                    Screen.DAILY_GLITCH -> VisorGameMode.DAILY_GLITCH
                    else -> VisorGameMode.CLASSIC
                }

                val blitz = gameViewRef?.blitzEngine
                val visorTimeRemaining = if (gameMode == Screen.TIME_BLITZ) (blitz?.secondsRemaining ?: 90f) else 0f
                val stageNum = activeBlueprint?.levelNumber ?: currentStageIndex
                val stageDef = AdventureSectorRegistry.getStageByGlobalIndex(stageNum)
                val modePersonalBest = when (gameMode) {
                    Screen.TIME_BLITZ -> blitzHighScore
                    Screen.DAILY_GLITCH -> glitchBestScore
                    else -> globalHighScore.toLong()
                }

                AdaptiveCyberVisorHeader(
                    gameMode = headerMode,
                    score = score,
                    rivalScore = 0,
                    highScore = modePersonalBest,
                    linesCleared = linesClearedTotal,
                    elapsedSeconds = elapsedSeconds,
                    timeRemainingSec = visorTimeRemaining,
                    targetScore3Star = stageDef.benchmarks.targetScore3Star.toLong(),
                    timeLimit3Star = activeBlueprint?.objective?.star3TimeSec ?: 75,
                    purityIntegrity = gameViewRef?.glitchEngine?.purity ?: 1.0f,
                    topDailyScore = topDailyGlitchScore,
                    activeCores = activeProgressCount,
                    totalCores = activeBlueprint?.objective?.targetAmount ?: 1,
                    catalystsPurged = glitchPurged,
                    totalCatalysts = com.example.gridsurge.game.glitch.GlitchEngine.TARGET_PURGE_COUNT,
                    comboStreak = combo,
                    feverProgress = blitz?.feverMeter ?: 0f,
                    isFeverActive = blitz?.isFeverActive ?: false,
                    objectiveType = activeBlueprint?.objective?.type ?: ObjectiveType.INFECTED_PURGE,
                    movesRemaining = movesRemaining,
                    resonanceEnergy = resonanceEnergy,
                    isWarpReady = resonanceEnergy >= 100f,
                    boardOccupancy = boardOccupancy,
                    activeAugments = activeAugments,
                    relicState = if (relicState.isUnlocked) relicState else null,
                    onRelicActivate = {
                        val ability = relicManager.triggerActivation()
                        ability?.let { gameViewRef?.executeRelicCyberWareAbility(it) }
                    },
                    onRelicDragStart = { x, y -> gameViewRef?.startRelicDrag(x, y) },
                    onRelicDrag = { x, y -> gameViewRef?.updateRelicDrag(x, y) },
                    onRelicDragEnd = { gameViewRef?.endRelicDrag() },
                    onRelicDragCancel = { gameViewRef?.cancelRelicDrag() },
                    onPauseClick = {
                        SfxManager.playSfx(SfxType.MODAL_WHOOSH)
                        ModalOrchestrator.showModal(ModalType.PAUSE)
                        gameViewRef?.pauseEngine()
                    },
                    isEnabled = activeModal == ModalType.NONE,
                    modifier = Modifier
                )
            }

            if (gameMode == Screen.GAME_ADVENTURE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .background(Color(0xCC090F1B), shape = RoundedCornerShape(6.dp))
                        .border(
                            1.dp,
                            if (movesRemaining in 1..3) Color(0xFFFF0055) else Color(0x6600E5FF),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val stageNum = activeBlueprint?.levelNumber ?: currentStageIndex
                    val localStageNum = ((stageNum - 1) % 9) + 1
                    Text(
                        text = "STAGE 0$localStageNum",
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "MOVES LEFT:",
                            color = Color(0xFF5C8599),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$movesRemaining",
                            color = if (movesRemaining in 1..3) Color(0xFFFF0055) else Color(0xFF00FF66),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            if (gameMode == Screen.GAME_ADVENTURE && relicState.isUnlocked) {
                SegmentedRelicEnergyBar(
                    relicState = relicState,
                    onActivate = {
                        val ability = relicManager.triggerActivation()
                        ability?.let { gameViewRef?.executeRelicCyberWareAbility(it) }
                    },
                    onRelicDragStart = { x, y -> gameViewRef?.startRelicDrag(x, y) },
                    onRelicDrag = { x, y -> gameViewRef?.updateRelicDrag(x, y) },
                    onRelicDragEnd = { gameViewRef?.endRelicDrag() },
                    onRelicDragCancel = { gameViewRef?.cancelRelicDrag() },
                    isEnabled = activeModal == ModalType.NONE,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                )
            }

            if (gameMode == Screen.GAME_ADVENTURE && activeAugments.isNotEmpty()) {
                ActiveAugmentsLoadoutRow(
                    activeAugments = activeAugments,
                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        GridSurgeGameView(ctx).apply {
                            activeThemeKey = activeThemeToApply
                            onAdBreakStateChanged = { isAdBreakPending = it }
                            onMissionEvent = { type, delta ->
                                scope.launch(Dispatchers.IO) {
                                    val missionId = when (type) {
                                        QuestType.COMBO -> "q1"
                                        QuestType.LINES -> "q2"
                                        QuestType.SURGE_CORE -> "q3"
                                        QuestType.TIME_BLITZ -> "q4"
                                        QuestType.BLITZ_CLASH -> "q5"
                                    }
                                    if (type == QuestType.COMBO || type == QuestType.TIME_BLITZ) {
                                        dailyMissionsRepository.updateProgress(missionId, delta)
                                    } else {
                                        dailyMissionsRepository.incrementProgress(missionId, delta)
                                    }
                                }
                            }
                            onDirectiveEvent = { directiveId, delta ->
                                scope.launch(Dispatchers.IO) {
                                    dailyMissionsRepository.incrementProgress(directiveId, delta)
                                }
                            }
                            onVectorLineClear = { events ->
                                scope.launch {
                                    for (frame in 0..10) {
                                        val p = frame / 10f
                                        activeVectorClears = events.map { it.copy(progress = p) }
                                        delay(15L)
                                    }
                                    activeVectorClears = emptyList()
                                }
                            }
                            onAdventureStateUpdated = { remMoves, curScore, lines, nodes, _, _, elapsed, _, gPurged, synth, streak, resonance, occupancy, dropX, dropY ->
                                movesRemaining = remMoves
                                score = curScore
                                linesClearedTotal = lines
                                coresDestroyedTotal = nodes
                                elapsedSeconds = elapsed
                                glitchPurged = gPurged
                                resonanceEnergy = resonance
                                boardOccupancy = occupancy
                                lastDropNormX = dropX
                                lastDropNormY = dropY

                                // Resolve current blueprint from the view's actual active state to avoid closure capture issues
                                val activeBp = gameViewRef?.activeBlueprint ?: AdventureSectorRegistry.getLevelBlueprint(gameViewRef?.currentAdventureLevelNumber ?: currentStageIndex)
                                activeProgressCount = when (activeBp.objective.type) {
                                    ObjectiveType.LINE_CLEANSE -> lines
                                    ObjectiveType.CHROMA_SYNTHESIS -> synth
                                    ObjectiveType.SURGE_STREAK_TARGET -> streak
                                    ObjectiveType.INFECTED_PURGE -> nodes
                                    else -> nodes
                                }
                            }
                            onScoreChanged = { newScore, newCombo ->
                                score = newScore
                                combo = newCombo
                                peakComboInRun = maxOf(peakComboInRun, newCombo)
                                if (newCombo >= 10) {
                                    profileManager.unlockBadge(OperatorFeatBadge.DECA_SURGE.badgeId)
                                }
                            }
                            onRivalScoreChanged = { newRivalScore ->
                                rivalScore = newRivalScore
                            }
                            onLinesCleared = { clearedCount ->
                                linesClearedTotal += clearedCount
                                profileManager.recordLinesCleared(clearedCount)
                                if (clearedCount >= 4) {
                                    profileManager.unlockBadge(OperatorFeatBadge.GRID_NULLIFIER.badgeId)
                                }
                                if (clearedCount >= 2 && combo >= 3) {
                                    profileManager.unlockBadge(OperatorFeatBadge.KINETIC_BREACH.badgeId)
                                }
                            }
                            onRelicConsumed = {
                                relicManager.resetEnergy()
                            }
                            onGameOver = {
                                if (gameMode == Screen.DAILY_GLITCH) {
                                    if (!hasRecordedCurrentRun) {
                                        hasRecordedCurrentRun = true
                                        val dailySeed = DailySeedMetadata.currentUtc()
                                        val finalPurged = gameViewRef?.glitchEngine?.totalPurgedCount ?: glitchPurged
                                        val finalPurityPct = (gameViewRef?.glitchEngine?.purityPercent ?: 0).coerceIn(0, 100)
                                        val purityBonus = gameViewRef?.lastGlitchPurityBonus ?: 0L
                                        val authoritativeFinalScore = maxOf(score, gameViewRef?.currentScore ?: 0L)
                                        score = authoritativeFinalScore
                                        val stars = (authoritativeFinalScore / 1500).toInt().coerceIn(10, 100)
                                        val wavesCompleted = ((finalPurged / 5) + 1).coerceAtMost(5)
                                        val isContainmentComplete = finalPurged >= com.example.gridsurge.game.glitch.GlitchEngine.TARGET_PURGE_COUNT

                                        matchReplayData = MatchTelemetryRecorder.snapshotCurrentSession(
                                            finalPlayerScore = authoritativeFinalScore,
                                            finalRivalScore = 0L,
                                            matchDurationSec = elapsedSeconds
                                        )
                                        profileManager.addStarCurrency(stars)

                                        profileManager.recordGlitchResult(authoritativeFinalScore, finalPurged)
                                        profileManager.recordGlitchSeedCompleted()

                                        glitchDebriefState = DailyGlitchDebriefState(
                                            dateKey = dailySeed.dateKey,
                                            finalScore = authoritativeFinalScore,
                                            catalystsPurged = finalPurged,
                                            wavesCompleted = wavesCompleted,
                                            globalRank = null,
                                            percentileTier = "SYNCING...",
                                            starsAwarded = stars,
                                            isContainmentComplete = isContainmentComplete,
                                            purityBonusPoints = purityBonus,
                                            finalPurityPercent = finalPurityPct
                                        )

                                        scope.launch {
                                            try {
                                                val matchEnvelope = MatchReplayEnvelope(
                                                    matchId = "GLITCH_${System.currentTimeMillis()}",
                                                    userId = profileManager.accountUid,
                                                    callsign = profileManager.callsign.value,
                                                    mode = GameModeType.DAILY_GLITCH.storageKey,
                                                    seed = System.currentTimeMillis(),
                                                    claimedScore = authoritativeFinalScore,
                                                    totalLinesCleared = finalPurged,
                                                    maxComboReached = combo,
                                                    durationMs = elapsedSeconds * 1000L,
                                                    moves = emptyList(),
                                                    clientSignature = ""
                                                )
                                                LeaderboardRepository().submitVerifiedMatch(matchEnvelope)

                                                val (cloudEntries, userEntry) = LeaderboardRepository()
                                                    .fetchLeaderboard(GameModeType.DAILY_GLITCH, profileManager.accountUid)
                                                    .getOrDefault(Pair(emptyList(), null))

                                                withContext(Dispatchers.Main) {
                                                    val assignedRank = userEntry?.rank
                                                    val totalPlayers = cloudEntries.size.coerceAtLeast(1)

                                                    val bracketTier = when {
                                                        assignedRank == null -> "SCORE LOGGED"
                                                        assignedRank == 1 -> "TOP 1% // GRANDMASTER"
                                                        assignedRank <= maxOf(1, (totalPlayers * 0.05).toInt()) -> "TOP 5% // MASTER"
                                                        assignedRank <= maxOf(1, (totalPlayers * 0.20).toInt()) -> "TOP 20% // DIAMOND"
                                                        assignedRank <= maxOf(1, (totalPlayers * 0.50).toInt()) -> "TOP 50% // GOLD"
                                                        else -> "SCORE LOGGED"
                                                    }

                                                    glitchDebriefState = glitchDebriefState?.copy(
                                                        globalRank = assignedRank,
                                                        percentileTier = bracketTier
                                                    )
                                                }
                                            } catch (_: Exception) {
                                                withContext(Dispatchers.Main) {
                                                    glitchDebriefState = glitchDebriefState?.copy(
                                                        globalRank = null,
                                                        percentileTier = "SCORE LOGGED"
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else if (gameMode == Screen.TIME_BLITZ) {
                                    if (!hasRecordedCurrentRun) {
                                        hasRecordedCurrentRun = true
                                        SfxManager.playSfx(SfxType.SYSTEM_OFFLINE)
                                        val blitzEngine = gameViewRef?.blitzController?.blitzEngine
                                        val blitzState = blitzEngine?.state
                                        val isBoardLockup = !(blitzEngine?.isTimeExpired ?: false)
                                        val finalRecordedScore = maxOf(score, gameViewRef?.currentScore ?: 0L)
                                        score = finalRecordedScore
                                        val ppm = blitzState?.piecesPerMinute ?: 0
                                        val maxCombo = maxOf(combo, blitzState?.maxComboStreak ?: 0)
                                        val feverUptimePct = blitzState?.feverUptimePercent ?: 0
                                        val refundedSec = blitzState?.totalTimeRefundedSec ?: 0
                                        val starReward = if (finalRecordedScore <= 0L) 0 else (finalRecordedScore / 1000L).toInt().coerceIn(10, 150)

                                        val (isNewScorePb, isNewPpmPb, isNewComboPb) = profileManager.recordBlitzRunMetrics(
                                            score = finalRecordedScore,
                                            ppm = ppm,
                                            maxCombo = maxCombo
                                        )
                                        profileManager.recordGameResult(
                                            finalRecordedScore.toInt(),
                                            maxCombo,
                                            starReward,
                                            gameModeName = gameMode.name
                                        )

                                        val durationSec = (90 + refundedSec - (blitzState?.secondsRemaining?.toInt() ?: 0)).coerceAtLeast(90)
                                        matchReplayData = MatchTelemetryRecorder.snapshotCurrentSession(
                                            finalPlayerScore = finalRecordedScore,
                                            finalRivalScore = 0L,
                                            matchDurationSec = durationSec
                                        )

                                        blitzDebriefState = BlitzScorecardDebrief(
                                            finalScore = finalRecordedScore,
                                            linesCleared = linesClearedTotal,
                                            maxCombo = maxCombo,
                                            piecesPerMinute = ppm,
                                            feverUptimePercent = feverUptimePct,
                                            chronoRefundTotalSec = refundedSec,
                                            starReward = starReward,
                                            globalRank = null,
                                            isSyncingRank = finalRecordedScore > 0L,
                                            isBoardLockup = isBoardLockup,
                                            isNewPersonalBest = isNewScorePb,
                                            isNewPpmPb = isNewPpmPb,
                                            isNewComboPb = isNewComboPb
                                        )
                                        ModalOrchestrator.showModal(ModalType.GAME_OVER)

                                        if (finalRecordedScore > 0L) {
                                            scope.launch(Dispatchers.IO) {
                                                try {
                                                    val matchEnvelope = MatchReplayEnvelope(
                                                        matchId = "BLITZ_${System.currentTimeMillis()}",
                                                        userId = profileManager.accountUid,
                                                        callsign = profileManager.callsign.value,
                                                        mode = GameModeType.TIME_BLITZ.storageKey,
                                                        seed = System.currentTimeMillis(),
                                                        claimedScore = finalRecordedScore,
                                                        totalLinesCleared = linesClearedTotal,
                                                        maxComboReached = maxCombo,
                                                        durationMs = durationSec * 1000L,
                                                        moves = emptyList(),
                                                        clientSignature = ""
                                                    )
                                                    LeaderboardRepository().submitVerifiedMatch(matchEnvelope)

                                                    val (_, userEntry) = LeaderboardRepository()
                                                        .fetchLeaderboard(GameModeType.TIME_BLITZ, profileManager.accountUid)
                                                        .getOrDefault(Pair(emptyList(), null))

                                                    withContext(Dispatchers.Main) {
                                                        blitzDebriefState = blitzDebriefState?.copy(
                                                            globalRank = userEntry?.rank,
                                                            isSyncingRank = false
                                                        )
                                                    }
                                                } catch (_: Exception) {
                                                    withContext(Dispatchers.Main) {
                                                        blitzDebriefState = blitzDebriefState?.copy(
                                                            isSyncingRank = false
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        GridSurgeAnalytics.logMatchCompleted(gameMode.name, finalRecordedScore, "COMPLETED")
                                    }
                                } else if (latestBlueprint == null) {
                                    SfxManager.playSfx(SfxType.SYSTEM_OFFLINE)
                                    val finalRecordedScore = maxOf(score, gameViewRef?.currentScore ?: 0L)
                                    score = finalRecordedScore
                                    val peakCombo = maxOf(combo, peakComboInRun)

                                    if (gameMode == Screen.GAME_CLASSIC) {
                                        matchReplayData = MatchTelemetryRecorder.snapshotCurrentSession(
                                            finalPlayerScore = finalRecordedScore,
                                            finalRivalScore = 0L,
                                            matchDurationSec = elapsedSeconds.coerceAtLeast(1)
                                        )
                                        ModalOrchestrator.showModal(ModalType.GAME_OVER)

                                        val maxClassicRevives = if (isNoAdsPurchased) 2 else 3
                                        val revivesLeft = (maxClassicRevives - reviveCountThisRun).coerceAtLeast(0)
                                        if (revivesLeft == 0 && !hasRecordedCurrentRun) {
                                            hasRecordedCurrentRun = true
                                            val stars = if (finalRecordedScore <= 0L) 0 else (finalRecordedScore / 1500L).toInt().coerceIn(5, 50)
                                            profileManager.recordGameResult(
                                                finalRecordedScore.toInt(),
                                                peakCombo,
                                                stars,
                                                gameModeName = gameMode.name
                                            )
                                            GridSurgeAnalytics.logMatchCompleted(gameMode.name, finalRecordedScore, "LOSS")
                                            if (finalRecordedScore > 0L) {
                                                isClassicRankSyncing = true
                                                scope.launch(Dispatchers.IO) {
                                                    try {
                                                        val matchEnvelope = MatchReplayEnvelope(
                                                            matchId = "CLASSIC_${System.currentTimeMillis()}",
                                                            userId = profileManager.accountUid,
                                                            callsign = profileManager.callsign.value,
                                                            mode = GameModeType.CLASSIC_SURGE.storageKey,
                                                            seed = System.currentTimeMillis(),
                                                            claimedScore = finalRecordedScore,
                                                            totalLinesCleared = linesClearedTotal,
                                                            maxComboReached = peakCombo,
                                                            durationMs = elapsedSeconds * 1000L,
                                                            moves = emptyList(),
                                                            clientSignature = ""
                                                        )
                                                        LeaderboardRepository().submitVerifiedMatch(matchEnvelope)
                                                        val (_, userEntry) = LeaderboardRepository()
                                                            .fetchLeaderboard(GameModeType.CLASSIC_SURGE, profileManager.accountUid)
                                                            .getOrDefault(Pair(emptyList(), null))
                                                        withContext(Dispatchers.Main) {
                                                            classicGlobalRank = userEntry?.rank
                                                            isClassicRankSyncing = false
                                                        }
                                                    } catch (_: Exception) {
                                                        withContext(Dispatchers.Main) {
                                                            isClassicRankSyncing = false
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } else if (!hasRecordedCurrentRun) {
                                        hasRecordedCurrentRun = true
                                        if (gameMode == Screen.TIME_BLITZ) {
                                            matchReplayData = MatchTelemetryRecorder.snapshotCurrentSession(
                                                finalPlayerScore = finalRecordedScore,
                                                finalRivalScore = 0L,
                                                matchDurationSec = elapsedSeconds.coerceAtLeast(90)
                                            )
                                        }
                                        ModalOrchestrator.showModal(ModalType.GAME_OVER)
                                        val stars = if (finalRecordedScore <= 0L) 0 else when (gameMode) {
                                            Screen.TIME_BLITZ -> (finalRecordedScore / 1000L).toInt().coerceIn(10, 150)
                                            Screen.DAILY_GLITCH -> (finalRecordedScore / 2000L).toInt().coerceIn(5, 50)
                                            else -> (finalRecordedScore / 1500L).toInt().coerceIn(5, 50)
                                        }
                                        profileManager.recordGameResult(finalRecordedScore.toInt(), peakCombo, stars, gameModeName = gameMode.name)

                                        if (finalRecordedScore > 0L) {
                                            val storageKey = when (gameMode) {
                                                Screen.TIME_BLITZ -> GameModeType.TIME_BLITZ.storageKey
                                                Screen.DAILY_GLITCH -> GameModeType.DAILY_GLITCH.storageKey
                                                else -> GameModeType.CLASSIC_SURGE.storageKey
                                            }
                                            val matchEnvelope = MatchReplayEnvelope(
                                                matchId = "MATCH_${System.currentTimeMillis()}",
                                                userId = profileManager.accountUid,
                                                callsign = profileManager.callsign.value,
                                                mode = storageKey,
                                                seed = System.currentTimeMillis(),
                                                claimedScore = finalRecordedScore,
                                                totalLinesCleared = linesClearedTotal,
                                                maxComboReached = peakCombo,
                                                durationMs = elapsedSeconds * 1000L,
                                                moves = emptyList(),
                                                clientSignature = ""
                                            )
                                            scope.launch(Dispatchers.IO) {
                                                LeaderboardRepository().submitVerifiedMatch(matchEnvelope)
                                            }
                                        }

                                        GridSurgeAnalytics.logMatchCompleted(gameMode.name, finalRecordedScore, "LOSS")
                                    }
                                }
                            }
                            onStageVictoryEvaluated = { levelNum, finalScore, evalResult, time ->
                                if (gameMode == Screen.GAME_ADVENTURE) {
                                    score = finalScore
                                    finalTimeSec = time
                                    victoryEvaluationResult = evalResult

                                    val resolvedSectorId = gameViewRef?.activeBlueprint?.sectorId ?: latestBlueprint?.sectorId ?: 1
                                    adventureViewModel.onLevelCompleted(levelNum, finalScore, evalResult.totalStars, time.toLong())
                                    val stageInSec = ((levelNum - 1) % 9) + 1
                                    if ((stageInSec == 3 && !draftManager.isCheckpointClaimed(3)) || (stageInSec == 6 && !draftManager.isCheckpointClaimed(6))) {
                                        draftManager.rollAugmentDraft(sectorId = resolvedSectorId)
                                    }
                                    ModalOrchestrator.showModal(ModalType.VICTORY)

                                    if (evalResult.totalStars >= 3) {
                                        profileManager.recordPerfectStar()
                                    }
                                    profileManager.recordRelicWin()
                                    if (levelNum % 9 == 0) {
                                        profileManager.recordSectorCleared(resolvedSectorId)
                                        profileManager.clearActiveSectorAugments()
                                        draftManager.resetRun()
                                    }
                                    GridSurgeAnalytics.logMatchCompleted(gameMode.name, finalScore, "VICTORY")
                                }
                            }
                            onClashFinished = { winner, pScore, rScore, stars, mCombo, lines, reboots, replay ->
                                if (!hasSettledCurrentClash) {
                                    hasSettledCurrentClash = true

                                    isWinner = winner
                                    score = pScore
                                    rivalScore = rScore
                                    maxComboInClash = mCombo
                                    linesClearedInClash = lines
                                    playerFlushesInClash = reboots
                                    matchReplayData = replay

                                    val localUid = profileManager.accountUid
                                    val rivalUid = blitzMatchedRival?.rivalId?.takeIf { it.isNotBlank() }
                                        ?: blitzMatchedRival?.callsign
                                        ?: "RIVAL"
                                    val roomId = activeLiveRoomId

                                    if (isCasualFriendDuel) {
                                        val inviteToComplete = activeFriendInviteId
                                        val rulesetToRecord = activeCasualRuleset
                                        val winnerUid = if (winner) localUid else rivalUid
                                        scope.launch(Dispatchers.IO) {
                                            clashRepo.disconnectRoom()
                                            if (!inviteToComplete.isNullOrBlank()) {
                                                friendsRepo.updateDuelInviteStatus(inviteToComplete, "completed")
                                            }
                                            if (!roomId.isNullOrBlank() && rivalUid != "RIVAL") {
                                                friendsRepo.recordFriendDuelResult(
                                                    roomId = roomId,
                                                    myUserId = localUid,
                                                    rivalUserId = rivalUid,
                                                    winnerId = winnerUid,
                                                    myScore = pScore,
                                                    rivalScore = rScore,
                                                    ruleset = rulesetToRecord
                                                )
                                            }
                                        }
                                        activeLiveRoomId = null
                                        activeFriendInviteId = null

                                        val casualStars = if (winner) 20 else 10
                                        preMatchMmrInClash = latestPlayerMmr
                                        starsEarnedInClash = casualStars
                                        ratingDelta = 0
                                        ModalOrchestrator.showModal(ModalType.CLASH_RESULT)
                                        profileManager.addStarCurrency(casualStars)
                                        profileManager.saveCyberProfile()
                                    } else {
                                        profileManager.recordClashScore(pScore)
                                        if (winner) {
                                            profileManager.recordClashWin()
                                            val totalWins = profileManager.clashWins.value
                                            if (totalWins >= 10) {
                                                profileManager.unlockBadge(OperatorFeatBadge.APEX_PREDATOR.badgeId)
                                            }
                                            if (liveDuelSecondsState <= 5) {
                                                profileManager.unlockBadge(OperatorFeatBadge.CLUTCH_HERO.badgeId)
                                            }
                                            if (rScore == 0L && pScore > 0L && lines > 0 && !isForfeitVictory) {
                                                profileManager.unlockBadge(OperatorFeatBadge.FLAWLESS_VICTORY.badgeId)
                                            }
                                            if (boardOccupancy >= 0.85f) {
                                                profileManager.unlockBadge(OperatorFeatBadge.REDLINE_SURVIVOR.badgeId)
                                            }
                                        } else {
                                            profileManager.recordClashLoss()
                                        }

                                        if (roomId != null) {
                                            val winnerId = if (winner) localUid else rivalUid
                                            val localIsPlayerA = localUid <= rivalUid
                                            scope.launch(Dispatchers.IO) {
                                                clashRepo.concludeMatch(roomId, winnerId, pScore, rScore, isPlayerA = localIsPlayerA)
                                                clashRepo.disconnectRoom()
                                            }
                                            activeLiveRoomId = null
                                        }

                                        val baseMmr = latestPlayerMmr
                                        val rivalMmr = blitzMatchedRival?.currentMmr ?: baseMmr
                                        val currentStreak = profileManager.clashWinStreak.value
                                        val delta = if (winner) {
                                            ClashRankCalculator.calculateWinDelta(baseMmr, rivalMmr, currentStreak)
                                        } else {
                                            ClashRankCalculator.calculateLossDelta(baseMmr, rivalMmr)
                                        }
                                        preMatchMmrInClash = baseMmr
                                        starsEarnedInClash = stars
                                        ratingDelta = delta
                                        ModalOrchestrator.showModal(ModalType.CLASH_RESULT)
                                        profileManager.addStarCurrency(stars)
                                        profileManager.updateRatingPoints(delta)
                                        profileManager.saveCyberProfile()

                                        val matchEnvelope = MatchReplayEnvelope(
                                            matchId = "CLASH_${System.currentTimeMillis()}",
                                            userId = profileManager.accountUid,
                                            callsign = profileManager.callsign.value,
                                            mode = GameModeType.BLITZ_CLASH.storageKey,
                                            seed = System.currentTimeMillis(),
                                            claimedScore = pScore,
                                            totalLinesCleared = lines,
                                            maxComboReached = mCombo,
                                            durationMs = 90000L,
                                            moves = emptyList(),
                                            clientSignature = ""
                                        )

                                        scope.launch(Dispatchers.IO) {
                                            LeaderboardRepository().submitVerifiedMatch(matchEnvelope)
                                            ClashReplayRepository.uploadReplay(profileManager.callsign.value, replay)
                                        }
                                    }
                                }
                            }
                            onStageDefeat = { ModalOrchestrator.showModal(ModalType.GAME_OVER) }
                            onBroadcastLiveMove = { pScore, pLines, pCombo, pFever, pTko ->
                                val calcApm = if (elapsedSeconds > 0 && linesClearedTotal > 0) ((linesClearedTotal * 60) / elapsedSeconds).coerceIn(15, 180) else 0
                                playerApmInClash = calcApm
                                val occ = gameViewRef?.engine?.getOccupiedRatio() ?: 0f
                                val mask = gameViewRef?.engine?.getGridArray()?.let { BitboardFeasibilityEngine.calculateBoardMask(it).toLong() } ?: 0L
                                clashRepo.broadcastMove(pScore, pLines, pCombo, pFever, pTko, apm = calcApm, flushes = playerFlushesInClash, boardOccupancy = occ, boardMask = mask)
                            }
                            onPulseNodeArmed = onFirstPulseNodeArmed
                            onPhaseReserveUnlocked = onFirstPhaseReserveUnlocked
                            onWalkthroughStepChanged = { activeWalkthroughStep = it }
                            gameViewRef = this

                            when (gameMode) {
                                Screen.GAME_CLASSIC -> {
                                    if (isAdDirectorMode) {
                                        loadAdDirectorCascadeStage(adDirectorSkins[adDirectorSkinIndex])
                                    } else {
                                        val isFtue = !profileManager.isFtueCompleted.value
                                        startClassicMatch(isWalkthrough = isFtue || isTutorialReplayMode)
                                    }
                                }
                                Screen.TIME_BLITZ -> startTimeBlitzMatch()
                                Screen.DAILY_GLITCH -> startGlitchMode()
                                Screen.BLITZ_CLASH -> {
                                    if (isAdDirectorMode) {
                                        isBlitzSearching = false
                                        blitzMatchmakingPhase = LiveMatchmakingPhase.DUEL_ACTIVE
                                        rivalScore = 21_900L
                                        rivalBoardOccupancy = 0.80f
                                        loadAdDirectorClashDeficitFlip(adDirectorSkins[adDirectorSkinIndex])
                                    }
                                }

                                Screen.GAME_ADVENTURE -> {
                                    if (adventureLevel != null) {
                                        startAdventureMatch(adventureLevel)
                                    } else {
                                        val bp = AdventureSectorRegistry.getLevelBlueprint(currentStageIndex)
                                        startAdventureLevel(bp)
                                    }
                                }
                                else -> startClassicMatch()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { view ->
                        view.isNoAdsOwned = isNoAdsPurchased
                        view.highestSectorCleared = highestSectorCleared
                        view.relicManager = relicManager
                        view.activeAugments = activeAugments
                        view.onAdBreakStateChanged = { isAdBreakPending = it }
                        view.onPulseNodeArmed = onFirstPulseNodeArmed
                        view.onPhaseReserveUnlocked = onFirstPhaseReserveUnlocked
                        view.onBroadcastLiveMove = { pScore, pLines, pCombo, pFever, pTko ->
                            val calcApm = if (elapsedSeconds > 0 && linesClearedTotal > 0) ((linesClearedTotal * 60) / elapsedSeconds).coerceIn(15, 180) else 0
                            playerApmInClash = calcApm
                            val occ = gameViewRef?.engine?.getOccupiedRatio() ?: 0f
                            val mask = gameViewRef?.engine?.getGridArray()?.let { BitboardFeasibilityEngine.calculateBoardMask(it).toLong() } ?: 0L
                            clashRepo.broadcastMove(pScore, pLines, pCombo, pFever, pTko, apm = calcApm, flushes = playerFlushesInClash, boardOccupancy = occ, boardMask = mask)
                        }
                        if (gameMode == Screen.GAME_ADVENTURE && view.currentAdventureLevelNumber != currentStageIndex) {
                            if (adventureLevel != null && adventureLevel.levelNumber == currentStageIndex) {
                                view.startAdventureMatch(adventureLevel)
                            } else {
                                val bp = AdventureSectorRegistry.getLevelBlueprint(currentStageIndex)
                                view.startAdventureLevel(bp)
                            }
                        }
                        if (view.activeThemeKey != activeThemeToApply) {
                            view.activeThemeKey = activeThemeToApply
                            view.setTheme(activeThemeToApply)
                            view.invalidate()
                        }
                    }
                )

                VectorLineClearOverlay(
                    activeClears = activeVectorClears,
                    modifier = Modifier.fillMaxSize()
                )

                if (gameMode == Screen.BLITZ_CLASH &&
                    !isBlitzSearching &&
                    blitzMatchmakingPhase == LiveMatchmakingPhase.DUEL_ACTIVE &&
                    activeModal == ModalType.NONE
                ) {
                    ClashEmoteController(
                        onSendEmote = { emote ->
                            clashRepo.broadcastEmote(emote.id)
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 0.dp)
                            .padding(bottom = 112.dp)
                    )
                }

                if (leadEdgeGlowState != 0 && gameMode == Screen.BLITZ_CLASH) {
                    val glowColor = if (leadEdgeGlowState > 0) Color(0xFF00E5FF) else Color(0xFFFF0055)
                    val glowLabel = if (leadEdgeGlowState > 0) "LEAD SECURED" else "LEAD LOST"
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            color = glowColor.copy(alpha = 0.55f),
                            style = Stroke(width = 8.dp.toPx())
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(glowColor.copy(alpha = 0.20f), Color.Transparent, glowColor.copy(alpha = 0.22f))
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 166.dp)
                            .background(Color(0xE6050A14), RoundedCornerShape(8.dp))
                            .border(1.2.dp, glowColor, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = glowLabel,
                            color = glowColor,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp
                        )
                    }
                }

                ComboBadgeOverlay(
                    comboStreak = combo,
                    sectorId = if (gameMode == Screen.GAME_ADVENTURE) (activeBlueprint?.sectorId ?: 1) else 1,
                    hideDuringVictory = (activeModal != ModalType.NONE ||
                        (gameViewRef?.isObjectiveMet == true) ||
                        (gameMode == Screen.TIME_BLITZ && (gameViewRef?.blitzEngine?.isFeverActive == true)) ||
                        (gameMode == Screen.GAME_ADVENTURE && ((activeBlueprint?.levelNumber ?: 0) % 9 == 0))),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            top = when (gameMode) {
                                Screen.TIME_BLITZ -> 10.dp
                                Screen.BLITZ_CLASH -> 10.dp
                                Screen.GAME_ADVENTURE -> 6.dp
                                else -> 10.dp
                            }
                        )
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = activeWalkthroughStep in 1..2 && activeModal == ModalType.NONE && !isAdDirectorMode,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 42.dp, start = 14.dp, end = 14.dp)
                ) {
                    val accent = if (activeWalkthroughStep == 1) Color(0xFF00E5FF) else Color(0xFFFFD600)
                    val title = if (activeWalkthroughStep == 1) {
                        "TRAINING 1/2 // CROSS CLEAR"
                    } else {
                        "TRAINING 2/2 // PULSE SURGE BLAST"
                    }
                    val subtitle = if (activeWalkthroughStep == 1) {
                        "Drop the 1x1 unit into the glowing center socket to clear 2 lines & arm a Pulse Node."
                    } else {
                        "Drop the 1x2 bar into Row 5's pocket to detonate the Pulse Node for a 3x3 blast!"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xE8060D1A))
                            .border(1.2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = title,
                                color = accent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = subtitle,
                                color = Color(0xFFD6E4F0),
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                        Text(
                            text = "SKIP",
                            color = Color(0xFF8DA2B8),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, Color(0xFF2B3F5C), RoundedCornerShape(6.dp))
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_BACK)
                                    gameViewRef?.dismissWalkthrough()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 0.dp)
                        .padding(bottom = if (gameMode == Screen.BLITZ_CLASH) 166.dp else 136.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = activeMicroTooltip != null &&
                            activeModal == ModalType.NONE &&
                            !isBlitzSearching &&
                            glitchDebriefState == null,
                        enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                        exit = fadeOut(tween(150)) + slideOutVertically { it / 2 }
                    ) {
                        activeMicroTooltip?.let { tooltipType ->
                            TacticalMechanicMicroTooltip(
                                type = tooltipType,
                                onDismiss = { activeMicroTooltip = null }
                            )
                        }
                    }
                }
            }
        }

        // Modal Dialogs
        if (activeModal == ModalType.PAUSE) {
            val timerMm = (elapsedSeconds / 60).toString().padStart(2, '0')
            val timerSs = (elapsedSeconds % 60).toString().padStart(2, '0')
            val timeStr = "$timerMm:$timerSs"

            val pauseTelemetry = when (gameMode) {
                Screen.DAILY_GLITCH -> {
                    val seedMeta = DailySeedMetadata.currentUtc()
                    val purityPct = ((gameViewRef?.glitchEngine?.purity ?: 1.0f) * 100).toInt().coerceIn(0, 100)
                    PauseMissionTelemetry(
                        gameModeTitle = "DAILY GLITCH // CONTAINMENT",
                        sectorOrSeedTag = "SEED // ${seedMeta.dateKey}",
                        directive = "Purge 35 Anomaly Catalysts before System Purity reaches 0%",
                        currentScore = score,
                        timeElapsedFormatted = timeStr,
                        primaryMetricLabel = "SYSTEM PURITY",
                        primaryMetricValue = "$purityPct%",
                        primaryMetricColor = if (purityPct > 30) Color(0xFF00FF66) else Color(0xFFFF0055),
                        secondaryMetricLabel = "CATALYSTS PURGED",
                        secondaryMetricValue = "$glitchPurged / 35",
                        isRestartAvailable = false
                    )
                }
                Screen.GAME_ADVENTURE -> {
                    val stageNum = activeBlueprint?.levelNumber ?: currentStageIndex
                    val localStageNum = ((stageNum - 1) % 9) + 1
                    PauseMissionTelemetry(
                        gameModeTitle = "SECTOR 0${activeBlueprint?.sectorId ?: 1} // STAGE 0$localStageNum",
                        sectorOrSeedTag = activeBlueprint?.stageName ?: "SECTOR OPERATION",
                        directive = activeBlueprint?.directive ?: "Purge sector cores to secure the matrix.",
                        currentScore = score,
                        timeElapsedFormatted = timeStr,
                        primaryMetricLabel = "MOVES LEFT",
                        primaryMetricValue = "$movesRemaining",
                        primaryMetricColor = Color(0xFF00E5FF),
                        secondaryMetricLabel = "OBJECTIVE",
                        secondaryMetricValue = "$activeProgressCount / ${activeBlueprint?.objective?.targetAmount ?: 1}",
                        isRestartAvailable = true
                    )
                }
                Screen.BLITZ_CLASH -> {
                    val maxDurSec = if (isCasualFriendDuel) activeCasualRuleset.durationSec else 90
                    val remainingSec = (gameViewRef?.currentDuelRemainingSeconds ?: liveDuelSecondsState).coerceIn(0, maxDurSec)
                    val mm = (remainingSec / 60).toString().padStart(2, '0')
                    val ss = (remainingSec % 60).toString().padStart(2, '0')
                    PauseMissionTelemetry(
                        gameModeTitle = if (isCasualFriendDuel) "BLITZ CLASH // CASUAL" else "BLITZ CLASH // LIVE DUEL",
                        sectorOrSeedTag = if (isCasualFriendDuel) "FRIEND MATCH • ${activeCasualRuleset.shortBadge} • UNRANKED" else "ROOM // ${activeLiveRoomId?.take(8) ?: "ARENA"}",
                        directive = if (isCasualFriendDuel) activeCasualRuleset.description else "Out-score rival in 90s. Clear any row/col through a Stasis Jammer to defuse it. Lockup triggers 4x4 Flush (-20% tax).",
                        currentScore = score,
                        timeElapsedFormatted = "$mm:$ss",
                        primaryMetricLabel = "YOUR SCORE",
                        primaryMetricValue = String.format(Locale.US, "%,d", score),
                        primaryMetricColor = Color(0xFF00E5FF),
                        secondaryMetricLabel = "RIVAL SCORE",
                        secondaryMetricValue = String.format(Locale.US, "%,d", rivalScore),
                        isRestartAvailable = false
                    )
                }
                else -> {
                    PauseMissionTelemetry(
                        gameModeTitle = if (gameMode == Screen.TIME_BLITZ) "TIME BLITZ" else "CLASSIC SURGE",
                        sectorOrSeedTag = if (gameMode == Screen.TIME_BLITZ) "90S OVERDRIVE CLOCK" else "STANDARD MATRIX",
                        directive = if (gameMode == Screen.TIME_BLITZ) {
                            "Chain rapid clears to ignite 3x Fever Overdrive and earn +1s to +7s Chrono Refunds."
                        } else {
                            "Cross-clear a Row + Col to arm Pulse Nodes, then clear through them for 3x3 Surge Blasts."
                        },
                        currentScore = score,
                        timeElapsedFormatted = timeStr,
                        primaryMetricLabel = "LINES CLEARED",
                        primaryMetricValue = "$linesClearedTotal",
                        primaryMetricColor = Color(0xFF00FF66),
                        secondaryMetricLabel = "SURGE COMBO",
                        secondaryMetricValue = "${maxOf(1, combo)}x",
                        isRestartAvailable = true
                    )
                }
            }

            val isClash = gameMode == Screen.BLITZ_CLASH
            TacticalPauseTerminalDialog(
                telemetry = pauseTelemetry,
                isRestartAvailable = !isClash,
                abortActionLabel = if (isClash) "FORFEIT MATCH" else "ABORT RUN",
                onResume = {
                    ModalOrchestrator.dismissModal(ModalType.PAUSE)
                    gameViewRef?.resumeEngine()
                },
                onOpenSettings = {
                    ModalOrchestrator.dismissModal(ModalType.PAUSE)
                    ModalOrchestrator.showModal(ModalType.SETTINGS)
                },
                onRestartMatch = {
                    ModalOrchestrator.dismissModal(ModalType.PAUSE)
                    reviveCountThisRun = 0
                    hasRecordedCurrentRun = false
                    score = 0L
                    combo = 1
                    linesClearedTotal = 0
                    coresDestroyedTotal = 0
                    activeProgressCount = 0
                    relicManager.resetEnergy()
                    gameViewRef?.quickRestartMatch()
                },
                onAbortToHub = {
                    ModalOrchestrator.dismissModal(ModalType.PAUSE)
                    if (isClash) {
                        if (!hasSettledCurrentClash) {
                            hasSettledCurrentClash = true
                            clashRepo.broadcastMove(score, 0, 0, false, isTko = true)
                            if (isCasualFriendDuel) {
                                val localUid = profileManager.accountUid
                                val rivalUid = blitzMatchedRival?.rivalId?.takeIf { it.isNotBlank() } ?: ""
                                val roomId = activeLiveRoomId
                                val rulesetToRecord = activeCasualRuleset
                                activeFriendInviteId?.let { inviteId ->
                                    scope.launch(Dispatchers.IO) {
                                        friendsRepo.updateDuelInviteStatus(inviteId, "completed")
                                    }
                                }
                                scope.launch(Dispatchers.IO) {
                                    if (!roomId.isNullOrBlank() && rivalUid.isNotBlank()) {
                                        friendsRepo.recordFriendDuelResult(
                                            roomId = roomId,
                                            myUserId = localUid,
                                            rivalUserId = rivalUid,
                                            winnerId = rivalUid,
                                            myScore = score,
                                            rivalScore = rivalScore,
                                            ruleset = rulesetToRecord
                                        )
                                    }
                                    clashRepo.disconnectRoom()
                                }
                            } else {
                                val localUid = profileManager.accountUid
                                val rivalUid = blitzMatchedRival?.rivalId?.takeIf { it.isNotBlank() }
                                    ?: blitzMatchedRival?.callsign
                                    ?: "RIVAL"
                                val localIsPlayerA = localUid <= rivalUid
                                activeLiveRoomId?.let { roomId ->
                                    scope.launch(Dispatchers.IO) {
                                        clashRepo.concludeMatch(
                                            roomId = roomId,
                                            winnerId = rivalUid,
                                            pScore = score,
                                            rScore = rivalScore,
                                            isPlayerA = localIsPlayerA
                                        )
                                        clashRepo.disconnectRoom()
                                    }
                                }
                                val rivalMmr = blitzMatchedRival?.currentMmr ?: playerMmr
                                val lossDelta = ClashRankCalculator.calculateLossDelta(playerMmr, rivalMmr)
                                profileManager.recordClashLoss()
                                profileManager.recordClashScore(score)
                                profileManager.updateRatingPoints(lossDelta)
                                profileManager.saveCyberProfile()
                            }
                        }
                    }
                    if (isClash && isCasualFriendDuel) {
                        isExitingToHub = true
                        onNavigateBack(false)
                    } else {
                        exitToHub(false)
                    }
                }
            )
        }

        if (activeModal == ModalType.SETTINGS) {
            SettingsDialog(
                settingsManager = SettingsManager.getInstance(context),
                agentCallsign = currentCallsign,
                onDismiss = {
                    ModalOrchestrator.dismissModal(ModalType.SETTINGS)
                    ModalOrchestrator.showModal(ModalType.PAUSE)
                }
            )
        }

        if (activeModal == ModalType.GAME_OVER) {
            if (gameMode == Screen.TIME_BLITZ) {
                val blitzEngine = gameViewRef?.blitzController?.blitzEngine
                val blitzState = blitzEngine?.state
                val isBoardLockup = !(blitzEngine?.isTimeExpired ?: false)
                val finalBlitzScore = maxOf(score, gameViewRef?.currentScore ?: 0L)
                val ppm = blitzState?.piecesPerMinute ?: 0
                val maxCombo = maxOf(combo, blitzState?.maxComboStreak ?: 0)
                val feverUptimePct = blitzState?.feverUptimePercent ?: 0
                val refundedSec = blitzState?.totalTimeRefundedSec ?: 0
                val starReward = if (finalBlitzScore <= 0L) 0 else (finalBlitzScore / 1000L).toInt().coerceIn(10, 150)

                val debrief = blitzDebriefState ?: BlitzScorecardDebrief(
                    finalScore = finalBlitzScore,
                    linesCleared = linesClearedTotal,
                    maxCombo = maxCombo,
                    piecesPerMinute = ppm,
                    feverUptimePercent = feverUptimePct,
                    chronoRefundTotalSec = refundedSec,
                    starReward = starReward,
                    isBoardLockup = isBoardLockup
                )

                val blitzBestTurn = remember(matchReplayData) { matchReplayData?.resolveBestTurn() }

                BlitzResultDialog(
                    debrief = debrief,
                    isNoAdsVip = isNoAdsPurchased,
                    bestTurnLabel = blitzBestTurn?.let { summary ->
                        val surge = maxOf(1, summary.comboStreak)
                        if (summary.linesCleared > 0) "REPLAY BEST TURN (x$surge • ${summary.linesCleared}L)"
                        else "REPLAY BEST TURN (x$surge)"
                    },
                    onViewBestTurn = blitzBestTurn?.let { summary ->
                        {
                            replayOriginMode = "BLITZ"
                            replayInitialMoveIndex = summary.turnIndex
                            ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                            ModalOrchestrator.showModal(ModalType.REPLAY_THEATER)
                        }
                    },
                    onClaimDoubler = {
                        profileManager.addStarCurrency(debrief.starReward)
                        Toast.makeText(context, "STARS DOUBLED // +${debrief.starReward} ★", Toast.LENGTH_SHORT).show()
                    },
                    onPlayAgain = {
                        ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                        blitzDebriefState = null
                        hasRecordedCurrentRun = false
                        replayInitialMoveIndex = null
                        matchReplayData = null
                        reviveCountThisRun = 0
                        peakComboInRun = 1
                        score = 0L
                        combo = 1
                        linesClearedTotal = 0
                        coresDestroyedTotal = 0
                        activeProgressCount = 0
                        relicManager.resetEnergy()
                        gameViewRef?.startTimeBlitzMatch()
                    },
                    onReturnToHub = {
                        ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                        blitzDebriefState = null
                        replayInitialMoveIndex = null
                        exitToHub(true)
                    }
                )
            } else if (gameMode == Screen.BLITZ_CLASH) {
                LaunchedEffect(Unit) {
                    ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                    if (!hasSettledCurrentClash) {
                        gameViewRef?.ghostDuelEngine?.concludeMatch(score)
                    } else {
                        ModalOrchestrator.showModal(ModalType.CLASH_RESULT)
                    }
                }
            } else {
                val failureSubtitle = when {
                    gameViewRef?.isAdventureModeActive == true -> {
                        val obj = activeBlueprint?.objective
                        when (obj?.type) {
                            ObjectiveType.SURGE_STREAK_TARGET -> {
                                val currentMaxStreak = gameViewRef?.adventureBoard?.maxStreakReached ?: 0
                                "STREAK FAILED: $currentMaxStreak / ${obj.targetAmount} COMBO"
                            }
                            ObjectiveType.CHROMA_SYNTHESIS -> {
                                val synth = gameViewRef?.adventureBoard?.synthesisCount ?: 0
                                "CIRCUITS SYNTHESIZED: $synth / ${obj.targetAmount}"
                            }
                            ObjectiveType.LINE_CLEANSE -> {
                                val lines = gameViewRef?.adventureBoard?.linesClearedThisStage ?: 0
                                "LINES CLEARED: $lines / ${obj.targetAmount}"
                            }
                            else -> {
                                val purged = coresDestroyedTotal
                                val target = obj?.targetAmount ?: 1
                                val pct = if (target > 0) ((purged.toFloat() / target.toFloat()) * 100f).toInt() else 0
                                "CORES PURGED: $purged / $target ($pct%)"
                            }
                        }
                    }
                    else -> "MATRIX SATURATION // LINES CLEARED: $linesClearedTotal"
                }

                val maxRevives = if (isNoAdsPurchased) 2 else 3
                val revivesRemaining = (maxRevives - reviveCountThisRun).coerceAtLeast(0)
                val currentStarReviveCost = 50 * (1 shl reviveCountThisRun.coerceAtMost(5))
                val modeBestScore = when (gameMode) {
                    Screen.TIME_BLITZ -> blitzHighScore
                    Screen.DAILY_GLITCH -> glitchBestScore
                    else -> globalHighScore.toLong()
                }
                val isClassicMode = (gameMode == Screen.GAME_CLASSIC && activeBlueprint == null)
                val classicPeakCombo = maxOf(combo, gameViewRef?.maxComboStreakInStage ?: 1)
                val classicEstimatedStars = if (score <= 0L) 0 else (score / 1500L).toInt().coerceIn(5, 50)
                val classicBestTurn = remember(matchReplayData, isClassicMode) {
                    if (isClassicMode) matchReplayData?.resolveBestTurn() else null
                }

                MatrixFailureReviveDialog(
                    finalScore = score,
                    canRevive = revivesRemaining > 0,
                    starBalance = starsBalance,
                    starReviveCost = currentStarReviveCost,
                    objectiveType = activeBlueprint?.objective?.type ?: ObjectiveType.INFECTED_PURGE,
                    adventureCoreProgress = if (activeBlueprint != null) Pair(coresDestroyedTotal, activeBlueprint.objective.targetAmount) else null,
                    failureSubtitle = failureSubtitle,
                    isGlitchMode = (gameMode == Screen.DAILY_GLITCH),
                    isNoAdsVip = isNoAdsPurchased,
                    isOutOfMoves = (gameMode == Screen.GAME_ADVENTURE && movesRemaining <= 0),
                    personalBest = modeBestScore,
                    revivesRemaining = revivesRemaining,
                    linesCleared = linesClearedTotal,
                    maxCombo = classicPeakCombo,
                    elapsedSeconds = elapsedSeconds,
                    estimatedStars = classicEstimatedStars,
                    globalRank = if (isClassicMode) classicGlobalRank else null,
                    isSyncingRank = if (isClassicMode) isClassicRankSyncing else false,
                    bestTurnLabel = classicBestTurn?.let { summary ->
                        val surge = maxOf(1, summary.comboStreak)
                        if (summary.linesCleared > 0) "REPLAY BEST TURN (x$surge • ${summary.linesCleared}L)"
                        else "REPLAY BEST TURN (x$surge)"
                    },
                    onViewBestTurn = classicBestTurn?.let { summary ->
                        {
                            replayOriginMode = "CLASSIC"
                            replayInitialMoveIndex = summary.turnIndex
                            ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                            ModalOrchestrator.showModal(ModalType.REPLAY_THEATER)
                        }
                    },
                    onWatchAdToRevive = {
                        if (activeModal != ModalType.GAME_OVER) return@MatrixFailureReviveDialog
                        val currentActivity = context as? Activity ?: return@MatrixFailureReviveDialog
                        gameViewRef?.isTouchLocked = true
                        gameViewRef?.isEnginePaused = true
                        BgmManager.pause()

                        AdManager.showRewardedAd(
                            activity = currentActivity,
                            isNoAdsPurchased = profileManager.isNoAdsPurchased.value,
                            onRewardEarned = {
                                ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                                BgmManager.resume()
                                gameViewRef?.isTouchLocked = false
                                gameViewRef?.isEnginePaused = false
                                classicGlobalRank = null
                                isClassicRankSyncing = false
                                matchReplayData = null
                                reviveCountThisRun++
                                gameViewRef?.deployEmpSurgeRevive()
                            },
                            onAdNotReady = {
                                BgmManager.resume()
                                gameViewRef?.isTouchLocked = false
                                gameViewRef?.isEnginePaused = false
                                Toast.makeText(context, "Ad loading... Please tap again in a moment.", Toast.LENGTH_SHORT).show()
                            },
                            onAdDismissed = {
                                BgmManager.resume()
                                gameViewRef?.isTouchLocked = false
                                gameViewRef?.isEnginePaused = false
                            }
                        )
                    },
                    onDeployEmp = {
                        if (activeModal != ModalType.GAME_OVER) return@MatrixFailureReviveDialog
                        if (starsBalance >= currentStarReviveCost) {
                            ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                            profileManager.addStarCurrency(-currentStarReviveCost)
                            classicGlobalRank = null
                            isClassicRankSyncing = false
                            matchReplayData = null
                            reviveCountThisRun++
                            gameViewRef?.deployEmpSurgeRevive()
                        }
                    },
                    onReboot = {
                        if (isClassicMode && !hasRecordedCurrentRun && score > 0L) {
                            hasRecordedCurrentRun = true
                            profileManager.recordGameResult(
                                score.toInt(),
                                classicPeakCombo,
                                classicEstimatedStars,
                                gameModeName = gameMode.name
                            )
                            GridSurgeAnalytics.logMatchCompleted(gameMode.name, score, "LOSS")
                            val rebootEnvelope = MatchReplayEnvelope(
                                matchId = "CLASSIC_${System.currentTimeMillis()}",
                                userId = profileManager.accountUid,
                                callsign = profileManager.callsign.value,
                                mode = GameModeType.CLASSIC_SURGE.storageKey,
                                seed = System.currentTimeMillis(),
                                claimedScore = score,
                                totalLinesCleared = linesClearedTotal,
                                maxComboReached = classicPeakCombo,
                                durationMs = elapsedSeconds * 1000L,
                                moves = emptyList(),
                                clientSignature = ""
                            )
                            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                                LeaderboardRepository().submitVerifiedMatch(rebootEnvelope)
                            }
                        }
                        ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                        hasRecordedCurrentRun = false
                        classicGlobalRank = null
                        isClassicRankSyncing = false
                        matchReplayData = null
                        replayInitialMoveIndex = null
                        reviveCountThisRun = 0
                        peakComboInRun = 1
                        score = 0L
                        combo = 1
                        linesClearedTotal = 0
                        coresDestroyedTotal = 0
                        activeProgressCount = 0
                        relicManager.resetEnergy()
                        gameViewRef?.quickRestartMatch()
                    },
                    onAbort = {
                        ModalOrchestrator.dismissModal(ModalType.GAME_OVER)
                        exitToHub(false)
                    }
                )
            }
        }

        if (activeModal == ModalType.AUGMENT_DRAFT && draftOptions.isNotEmpty()) {
            NeuralAugmentDraftDialog(
                options = draftOptions,
                onAugmentSelected = { chosenAugment: NeuralAugment ->
                    val stageInSec = ((currentStageIndex - 1) % 9) + 1
                    draftManager.selectAugment(chosenAugment, stageInSec)
                    profileManager.addActiveSectorAugment(chosenAugment.id)
                    gameViewRef?.runState?.installAugment(chosenAugment)
                    ModalOrchestrator.dismissModal(ModalType.AUGMENT_DRAFT)

                    currentStageIndex++
                    reviveCountThisRun = 0
                    hasRecordedCurrentRun = false
                    score = 0L
                    combo = 1
                    linesClearedTotal = 0
                    coresDestroyedTotal = 0
                    activeProgressCount = 0
                    elapsedSeconds = 0
                    relicManager.resetEnergy()

                    gameViewRef?.advanceToNextAdventureLevel()
                }
            )
        }

        if (activeModal == ModalType.VICTORY && victoryEvaluationResult != null) {
            AdventureVictoryDialog(
                levelNumber = currentStageIndex,
                score = score,
                evaluationResult = victoryEvaluationResult!!,
                finalTimeSeconds = finalTimeSec,
                isSectorBoss = (currentStageIndex % 9 == 0),
                onNextLevel = {
                    val wasBoss = (currentStageIndex % 9 == 0)
                    val stageInSec = ((currentStageIndex - 1) % 9) + 1
                    val isDraftStage = (stageInSec == 3 && !draftManager.isCheckpointClaimed(3)) || (stageInSec == 6 && !draftManager.isCheckpointClaimed(6))

                    ModalOrchestrator.dismissModal(ModalType.VICTORY)

                    if (wasBoss) {
                        onNavigateBack(true)
                    } else if (isDraftStage && draftOptions.isNotEmpty()) {
                        ModalOrchestrator.showModal(ModalType.AUGMENT_DRAFT)
                    } else {
                        currentStageIndex++
                        reviveCountThisRun = 0
                        hasRecordedCurrentRun = false
                        score = 0L
                        combo = 1
                        linesClearedTotal = 0
                        coresDestroyedTotal = 0
                        activeProgressCount = 0
                        elapsedSeconds = 0
                        relicManager.resetEnergy()

                        gameViewRef?.advanceToNextAdventureLevel()
                    }
                },
                onReplay = {
                    ModalOrchestrator.dismissModal(ModalType.VICTORY)
                    reviveCountThisRun = 0
                    hasRecordedCurrentRun = false
                    score = 0L
                    combo = 1
                    linesClearedTotal = 0
                    coresDestroyedTotal = 0
                    activeProgressCount = 0
                    relicManager.resetEnergy()
                    gameViewRef?.quickRestartMatch()
                },
                onReturnToMap = {
                    val stageInSec = ((currentStageIndex - 1) % 9) + 1
                    val isDraftStage = (stageInSec == 3 && !draftManager.isCheckpointClaimed(3)) || (stageInSec == 6 && !draftManager.isCheckpointClaimed(6))
                    ModalOrchestrator.dismissModal(ModalType.VICTORY)
                    if (isDraftStage && draftOptions.isNotEmpty()) {
                        ModalOrchestrator.showModal(ModalType.AUGMENT_DRAFT)
                    } else {
                        onNavigateBack(false)
                    }
                }
            )
        }

        if (activeModal == ModalType.CLASH_RESULT) {
            val clashBestTurn = remember(matchReplayData) { matchReplayData?.resolveBestTurn() }
            val rivalIdForFriend = blitzMatchedRival?.rivalId
            val showAddFriendOption = !isCasualFriendDuel &&
                !linkedEmail.isNullOrBlank() &&
                !rivalIdForFriend.isNullOrBlank() &&
                !rivalIdForFriend.startsWith("GHOST_") &&
                rivalIdForFriend != profileManager.accountUid &&
                !isRivalAlreadyFriend

            BlitzClashResultDialog(
                isWinner = isWinner,
                playerScore = score,
                rivalScore = rivalScore,
                starsEarned = starsEarnedInClash,
                ratingDelta = ratingDelta,
                maxCombo = maxComboInClash,
                linesCleared = linesClearedInClash,
                playerFlushes = playerFlushesInClash,
                playerApm = playerApmInClash,
                rivalApm = rivalApmInClash,
                rivalFlushes = rivalFlushesInClash,
                rivalLinesCleared = rivalLinesInClash,
                rivalMaxCombo = rivalMaxComboInClash,
                endedByForfeit = isForfeitVictory,
                oldMmr = preMatchMmrInClash,
                playerCard = activePlayerCard,
                rivalCard = activeRivalCard,
                replayData = matchReplayData,
                isCasualDuel = isCasualFriendDuel,
                canAddFriend = showAddFriendOption,
                friendRequestSent = friendRequestSentToRival,
                isWaitingCasualRematch = casualRematchWaitingInviteId != null,
                casualRematchWaitSec = casualRematchWaitSec,
                onCancelCasualRematch = {
                    val cancelId = casualRematchWaitingInviteId
                    casualRematchWaitingInviteId = null
                    if (!cancelId.isNullOrBlank()) {
                        scope.launch(Dispatchers.IO) {
                            friendsRepo.updateDuelInviteStatus(cancelId, "cancelled")
                        }
                    }
                },
                onSendPostMatchPing = { pingType ->
                    val targetUid = lastCasualRivalProfile?.userId ?: blitzMatchedRival?.rivalId
                    if (!targetUid.isNullOrBlank()) {
                        sentPostMatchPingCode = pingType.code
                        scope.launch {
                            friendsRepo.sendTacticalPing(
                                senderCallsign = profileManager.callsign.value,
                                receiverId = targetUid,
                                pingType = pingType
                            ).onFailure { err ->
                                sentPostMatchPingCode = null
                                Toast.makeText(
                                    context,
                                    FriendsRepository.sanitizeErrorMessage(err, "Unable to send ping."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                },
                sentPostMatchPingCode = sentPostMatchPingCode,
                onAddFriend = {
                    val targetId = rivalIdForFriend ?: return@BlitzClashResultDialog
                    friendRequestSentToRival = true
                    scope.launch {
                        val res = friendsRepo.sendFriendRequest(profileManager.accountUid, targetId)
                        withContext(Dispatchers.Main) {
                            if (res.isSuccess) {
                                Toast.makeText(context, "Friend request sent!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Could not send request.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                bestTurnLabel = clashBestTurn?.let { summary ->
                    val surge = maxOf(1, summary.comboStreak)
                    if (summary.linesCleared > 0) "VIEW BEST TURN (x$surge SURGE // ${summary.linesCleared}L)"
                    else "VIEW BEST TURN (x$surge SURGE)"
                },
                onViewBestTurn = clashBestTurn?.let { summary ->
                    {
                        replayOriginMode = "CLASH"
                        replayInitialMoveIndex = summary.turnIndex
                        ModalOrchestrator.dismissModal(ModalType.CLASH_RESULT)
                        ModalOrchestrator.showModal(ModalType.REPLAY_THEATER)
                    }
                },
                onWatchReplay = {
                    replayOriginMode = "CLASH"
                    replayInitialMoveIndex = null
                    ModalOrchestrator.dismissModal(ModalType.CLASH_RESULT)
                    ModalOrchestrator.showModal(ModalType.REPLAY_THEATER)
                },
                onRematch = {
                    if (isCasualFriendDuel) {
                        val targetRival = lastCasualRivalProfile
                        if (targetRival == null) {
                            Toast.makeText(context, "Rival profile unavailable.", Toast.LENGTH_SHORT).show()
                        } else if (casualRematchWaitingInviteId == null) {
                            scope.launch {
                                friendsRepo.sendDuelInvite(
                                    senderCallsign = profileManager.callsign.value,
                                    senderMmr = profileManager.ratingPoints.value,
                                    senderAvatarKey = profileManager.avatarKey.value,
                                    receiverId = targetRival.userId,
                                    ruleset = activeCasualRuleset
                                ).onSuccess { invite ->
                                    casualRematchWaitingInviteId = invite.id
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        FriendsRepository.sanitizeErrorMessage(err, "Unable to send rematch."),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    } else {
                        ModalOrchestrator.dismissModal(ModalType.CLASH_RESULT)
                        replayInitialMoveIndex = null
                        if (linkedEmail.isNullOrBlank()) {
                            showBlitzClashLinkRequiredDialog = true
                        } else {
                            // Reset game metrics & clash telemetry
                            hasSettledCurrentClash = false
                            hasRecordedCurrentRun = false
                            score = 0L
                            rivalScore = 0L
                            combo = 1
                            linesClearedTotal = 0
                            maxComboInClash = 0
                            linesClearedInClash = 0
                            playerFlushesInClash = 0
                            playerApmInClash = 0
                            rivalLinesInClash = 0
                            rivalMaxComboInClash = 0
                            rivalApmInClash = 0
                            rivalFlushesInClash = 0
                            rivalBoardOccupancy = 0f
                            rivalBoardMask = 0L
                            activeRivalEmote = null
                            leadEdgeGlowState = 0
                            lastClashLeadSign = 0
                            isForfeitVictory = false
                            activeLiveRoomId = null
                            blitzMatchedRival = null

                            // Reset search telemetry
                            blitzElapsedSec = 0
                            blitzSearchWindowMmr = 60
                            blitzMatchmakingPhase = LiveMatchmakingPhase.SEARCHING_QUEUE
                            isBlitzSearching = true

                            // Re-trigger the matchmaking coroutine
                            clashSearchTrigger++
                        }
                    }
                },
                onExit = {
                    ModalOrchestrator.clearAll()
                    onNavigateBack(false)
                }
            )
        }

        if (activeModal == ModalType.REPLAY_THEATER && matchReplayData != null) {
            ReplayTheaterScreen(
                replayData = matchReplayData!!,
                initialMoveIndex = replayInitialMoveIndex,
                onClose = {
                    ModalOrchestrator.dismissModal(ModalType.REPLAY_THEATER)
                    replayInitialMoveIndex = null
                    when (replayOriginMode) {
                        "BLITZ", "CLASSIC" -> ModalOrchestrator.showModal(ModalType.GAME_OVER)
                        "GLITCH" -> {
                            glitchDebriefState = pendingGlitchDebriefForReplay
                            pendingGlitchDebriefForReplay = null
                        }
                        else -> ModalOrchestrator.showModal(ModalType.CLASH_RESULT)
                    }
                }
            )
        }

        val terminalIdVal by profileManager.terminalId.collectAsState()

        if (showInitialSetupCallsignClaim) {
            CallsignClaimModal(
                suggestedCallsign = currentCallsign,
                triggerReason = ClaimTriggerReason.FIRST_TIME_ONBOARDING,
                terminalId = terminalIdVal,
                onCallsignConfirmed = { newCallsign ->
                    profileManager.saveCyberProfile(
                        callsignToSave = newCallsign,
                        avatarKeyToSave = profileManager.avatarKey.value,
                        titleToSave = profileManager.activeTitle.value
                    )
                    profileManager.markFtueCompleted()
                    showInitialSetupCallsignClaim = false
                    onNavigateBack(pendingFtueExitCompleted)
                },
                onDismissRequest = {
                    profileManager.markFtueCompleted()
                    showInitialSetupCallsignClaim = false
                    onNavigateBack(pendingFtueExitCompleted)
                }
            )
        }

        glitchDebriefState?.let { debrief ->
            val glitchBestTurn = remember(matchReplayData) { matchReplayData?.resolveBestTurn() }
            DailyGlitchResultDialog(
                debrief = debrief,
                bestTurnLabel = glitchBestTurn?.let { summary ->
                    val surge = maxOf(1, summary.comboStreak)
                    if (summary.linesCleared > 0) "REPLAY BEST TURN (x$surge • ${summary.linesCleared}L)"
                    else "REPLAY BEST TURN (x$surge)"
                },
                onViewBestTurn = glitchBestTurn?.let { summary ->
                    {
                        pendingGlitchDebriefForReplay = debrief
                        glitchDebriefState = null
                        replayOriginMode = "GLITCH"
                        replayInitialMoveIndex = summary.turnIndex
                        ModalOrchestrator.showModal(ModalType.REPLAY_THEATER)
                    }
                },
                onViewLeaderboard = {
                    glitchDebriefState = null
                    pendingGlitchDebriefForReplay = null
                    replayInitialMoveIndex = null
                    if (onNavigateToLeaderboard != null) {
                        onNavigateToLeaderboard()
                    } else {
                        onNavigateBack(false)
                    }
                },
                onReturnToHub = {
                    glitchDebriefState = null
                    pendingGlitchDebriefForReplay = null
                    replayInitialMoveIndex = null
                    exitToHub(true)
                }
            )
        }

        if (gameMode == Screen.BLITZ_CLASH && isBlitzSearching) {
            val userLevel = profileManager.getOperativeLevel()
            val playerWins by profileManager.clashWins.collectAsState()
            val playerLosses by profileManager.clashLosses.collectAsState()
            val playerWinLossStr = ClashRankCalculator.formatWinLossRecord(playerWins, playerLosses)

            val playerAvatarKey by profileManager.avatarKey.collectAsState()
            val localAvatarPreset = CyberAvatarRegistry.getPresetById(playerAvatarKey)

            val localBadges = remember(profileManager) {
                profileManager.getEquippedFeatBadges().mapNotNull { OperatorFeatBadge.fromId(it) }.distinct()
            }
            val activeTitle by profileManager.activeTitle.collectAsState()
            val winStreak by profileManager.clashWinStreak.collectAsState()

            val h2hText = activeCasualH2H?.takeIf { it.wins + it.losses > 0 }?.let { h2h ->
                val streakPart = if (h2h.currentWinStreak >= 2) " • ${h2h.currentWinStreak}🔥 STREAK" else ""
                "DUEL RECORD: ${h2h.wins}W - ${h2h.losses}L$streakPart"
            }

            LiveClashMatchmakingTerminal(
                phase = blitzMatchmakingPhase,
                elapsedSeconds = blitzElapsedSec,
                searchMmrWindow = blitzSearchWindowMmr,
                playerMmr = playerMmr,
                matchedRival = blitzMatchedRival,
                countdownRemainingSec = blitzCountdownRemainingSec,
                localCallsign = currentCallsign,
                playerLevel = userLevel,
                playerWinLoss = playerWinLossStr,
                localAvatarResId = localAvatarPreset.iconRes,
                localEquippedBadges = localBadges,
                localActiveTitle = activeTitle,
                localWinStreak = winStreak,
                isCasualDuel = isCasualFriendDuel,
                casualRuleset = activeCasualRuleset,
                h2hBannerText = h2hText,
                onCancelQueue = {
                    val localUserId = profileManager.accountUid
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        clashRepo.cancelQueue(localUserId)
                    }
                    onNavigateBack(false)
                }
            )
        }

        if (showBlitzClashLinkRequiredDialog) {
            BlitzClashLinkRequiredDialog(
                onNavigateToAuth = {
                    showBlitzClashLinkRequiredDialog = false
                    onNavigateBack(false)
                    onNavigateToAuth?.invoke()
                },
                onDismiss = {
                    showBlitzClashLinkRequiredDialog = false
                    onNavigateBack(false)
                }
            )
        }

        if (isExitingToHub) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF040812))
            )
        }

        if (isAdDirectorMode && BuildConfig.DEBUG && adDirectorBarVisible) {
            val activeSkin = adDirectorSkins[adDirectorSkinIndex]
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(bottom = 8.dp)
                    .background(Color(0xCC060B14), RoundedCornerShape(10.dp))
                    .border(1.dp, Color(0xFFD500F9), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "↻ RESET",
                    color = Color(0xFF00E5FF),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.clickable {
                        if (gameMode == Screen.BLITZ_CLASH) {
                            gameViewRef?.loadAdDirectorClashDeficitFlip(adDirectorSkins[adDirectorSkinIndex])
                        } else {
                            gameViewRef?.loadAdDirectorCascadeStage(adDirectorSkins[adDirectorSkinIndex])
                        }
                    }
                )
                Text(
                    text = "SKIN: ${activeSkin.uppercase()}",
                    color = Color(0xFFFFD600),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.clickable {
                        adDirectorSkinIndex = (adDirectorSkinIndex + 1) % adDirectorSkins.size
                        gameViewRef?.loadAdDirectorCascadeStage(adDirectorSkins[adDirectorSkinIndex])
                    }
                )
                Text(
                    text = "HIDE",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { adDirectorBarVisible = false }
                )
            }
        }
    }
}
