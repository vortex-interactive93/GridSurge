package com.example.gridsurge.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gridsurge.features.adventure.data.AdventureRepository
import com.example.gridsurge.features.adventure.model.LevelNodeSpec
import com.example.gridsurge.features.adventure.ui.AdventureViewModel
import com.example.gridsurge.features.adventure.ui.SectorMapScreen
import com.example.gridsurge.armory.data.ArmoryDataStoreRepository
import com.example.gridsurge.armory.ui.ArmoryViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.adlabs.AdLabsBridge
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import com.example.gridsurge.armory.ui.CyberArmoryScreen
import com.example.gridsurge.leaderboard.data.LeaderboardRepository
import com.example.gridsurge.leaderboard.model.GameModeType
import com.example.gridsurge.leaderboard.ui.CyberLeaderboardScreen
import com.example.gridsurge.leaderboard.ui.LeaderboardViewModel
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.meta.data.DailyLoginRepository
import com.example.gridsurge.meta.data.DailyMissionsRepository
import com.example.gridsurge.ui.auth.CyberAuthScreen
import com.example.gridsurge.ui.career.CareerProgressScreen
import com.example.gridsurge.ui.dialogs.CyberProfileSetupDialog
import com.example.gridsurge.ui.quests.DailyMissionsScreen
import com.example.gridsurge.ui.quests.DailyMissionsViewModel
import android.widget.Toast
import com.example.gridsurge.ads.AdManager
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.model.FriendDuelInviteDto
import com.example.gridsurge.friends.model.FriendDuelSessionHolder
import com.example.gridsurge.friends.model.FriendPingDto
import com.example.gridsurge.friends.model.PresenceActivityStatus
import com.example.gridsurge.ui.friends.FloatingDuelInviteBanner
import com.example.gridsurge.ui.friends.FloatingTacticalPingToast
import com.example.gridsurge.ui.screens.OperativeHonorsScreen
import com.example.gridsurge.ui.screens.OperatorPrestigeScreen
import com.example.gridsurge.ui.screens.TierAchievementsScreen
import com.example.gridsurge.ui.screens.StudioSplashScreen
import com.example.gridsurge.ui.store.CyberStoreScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Screen { STUDIO_SPLASH, MAIN_MENU, GAME_CLASSIC, GAME_ADVENTURE, ARMORY, CAREER, DAILY_GLITCH, TIME_BLITZ, BLITZ_CLASH, LEADERBOARD, QUESTS, SETTINGS, ADVENTURE_MAP, STORE, ACHIEVEMENTS, AUTH, OPERATIVE_HONORS, PRESTIGE_VAULT }

@Composable
fun NavigationRoot(
    profileManager: PlayerProfileManager
) {
    val context = LocalContext.current
    val armoryRepository = remember { ArmoryDataStoreRepository(context) }
    val adventureRepository = remember { AdventureRepository(context) }
    val dailyLoginRepository = remember { DailyLoginRepository(context, profileManager) }
    val dailyMissionsRepository = remember { DailyMissionsRepository(context) }
    val leaderboardRepository = remember { LeaderboardRepository() }
    
    val scope = rememberCoroutineScope()
    var currentScreen by remember { mutableStateOf(Screen.STUDIO_SPLASH) }
    var selectedLeaderboardMode by remember { mutableStateOf(GameModeType.DAILY_GLITCH) }
    var selectedLevelSpec by remember { mutableStateOf<LevelNodeSpec?>(null) }
    var pendingRelicMatrix by remember { mutableStateOf(false) }
    
    val stars by profileManager.starCurrency.collectAsState()
    val linkedEmail by profileManager.linkedEmail.collectAsState()
    val armoryState by armoryRepository.userStateFlow.collectAsState(initial = null)
    val equippedSkinId = armoryState?.equippedBlockSkinId ?: "glass"
    val isSessionDisplaced by profileManager.sessionDisplacedState.collectAsState()
    val isAdShowing by AdManager.isAdShowing.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    val globalFriendsRepo = remember { FriendsRepository() }
    var globalIncomingDuelInvite by remember { mutableStateOf<FriendDuelInviteDto?>(null) }
    var globalIncomingPing by remember { mutableStateOf<FriendPingDto?>(null) }
    var isHandlingGlobalInvite by remember { mutableStateOf(false) }
    var seenGlobalInviteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var seenGlobalPingIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    DisposableEffect(lifecycleOwner) {
        var sessionGuardCheckJob: Job? = null
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (profileManager.isSessionClaimInProgress.value) return@LifecycleEventObserver
                val linkedEmail = profileManager.linkedEmail.value
                val authUid = profileManager.accountUid
                if (!linkedEmail.isNullOrBlank() && authUid.isNotBlank() && !authUid.startsWith("GUEST_")) {
                    sessionGuardCheckJob?.cancel()
                    sessionGuardCheckJob = scope.launch {
                        val stillValid = profileManager.verifyActiveSessionValidity()
                        if (stillValid && !profileManager.isSessionClaimInProgress.value) {
                            profileManager.startSessionGuardListener(authUid)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            sessionGuardCheckJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var lastTransitionMs by remember { mutableLongStateOf(0L) }
    val navigateTo: (Screen) -> Unit = { targetScreen ->
        if (targetScreen != currentScreen) {
            lastTransitionMs = android.os.SystemClock.elapsedRealtime()
            currentScreen = targetScreen
        }
    }

    BackHandler(enabled = isAdShowing || currentScreen != Screen.MAIN_MENU) {
        if (isAdShowing || currentScreen == Screen.STUDIO_SPLASH) return@BackHandler
        if (android.os.SystemClock.elapsedRealtime() - lastTransitionMs < 400L) return@BackHandler
        SfxManager.playBackAction()
        navigateTo(Screen.MAIN_MENU)
    }

    val isInviteOverlayEligibleScreen = currentScreen != Screen.STUDIO_SPLASH &&
        currentScreen != Screen.GAME_CLASSIC &&
        currentScreen != Screen.GAME_ADVENTURE &&
        currentScreen != Screen.DAILY_GLITCH &&
        currentScreen != Screen.TIME_BLITZ &&
        currentScreen != Screen.BLITZ_CLASH &&
        currentScreen != Screen.AUTH

    val presenceStatus = when (currentScreen) {
        Screen.BLITZ_CLASH -> PresenceActivityStatus.IN_CLASH
        Screen.DAILY_GLITCH -> PresenceActivityStatus.IN_DAILY_GLITCH
        Screen.GAME_CLASSIC, Screen.GAME_ADVENTURE, Screen.TIME_BLITZ -> PresenceActivityStatus.IN_MATCH
        else -> PresenceActivityStatus.IN_HUB
    }

    LaunchedEffect(linkedEmail, currentScreen, equippedSkinId, profileManager.accountUid) {
        if (linkedEmail.isNullOrBlank() || currentScreen == Screen.STUDIO_SPLASH) return@LaunchedEffect
        while (true) {
            globalFriendsRepo.updatePresenceHeartbeat(
                activityStatus = presenceStatus.wireValue,
                equippedSkinId = equippedSkinId
            )
            delay(25_000L)
        }
    }

    LaunchedEffect(linkedEmail, isInviteOverlayEligibleScreen, profileManager.accountUid) {
        if (linkedEmail.isNullOrBlank() || !isInviteOverlayEligibleScreen) {
            globalIncomingDuelInvite = null
            globalIncomingPing = null
            return@LaunchedEffect
        }
        while (true) {
            globalFriendsRepo.fetchFriendsOverview(profileManager.accountUid).onSuccess { overview ->
                val top = overview.incomingDuelInvites.firstOrNull()
                if (top != null && top.id !in seenGlobalInviteIds) {
                    seenGlobalInviteIds = seenGlobalInviteIds + top.id
                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                }
                globalIncomingDuelInvite = top

                val nextPing = overview.unseenPings.firstOrNull { it.id !in seenGlobalPingIds }
                if (nextPing != null) {
                    seenGlobalPingIds = seenGlobalPingIds + nextPing.id
                    globalIncomingPing = nextPing
                    SfxManager.playSfx(SfxType.SNAP_TICK)
                    scope.launch {
                        globalFriendsRepo.markPingSeen(nextPing.id)
                    }
                }
            }
            delay(2500L)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = currentScreen,
            animationSpec = tween(durationMillis = 300),
            label = "ScreenTransition"
        ) { screen ->
        when (screen) {
            Screen.STUDIO_SPLASH -> StudioSplashScreen(
                onSplashFinished = {
                    if (currentScreen == Screen.STUDIO_SPLASH) {
                        val isFtueDone = profileManager.isFtueCompleted.value
                        if (!isFtueDone) {
                            navigateTo(Screen.GAME_CLASSIC)
                        } else {
                            navigateTo(Screen.MAIN_MENU)
                        }
                    }
                }
            )
            Screen.MAIN_MENU -> MainMenuScreen(
                profileManager = profileManager,
                armoryRepository = armoryRepository,
                dailyLoginRepository = dailyLoginRepository,
                dailyMissionsRepository = dailyMissionsRepository,
                onOpenLeaderboard = { mode ->
                    selectedLeaderboardMode = mode
                    navigateTo(Screen.LEADERBOARD)
                },
                onNavigate = { nextScreen ->
                    if (nextScreen == Screen.GAME_ADVENTURE) {
                        navigateTo(Screen.ADVENTURE_MAP)
                    } else {
                        navigateTo(nextScreen)
                    }
                }
            )
            Screen.GAME_CLASSIC -> {
                val advVm: AdventureViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return AdventureViewModel(adventureRepository, profileManager) as T
                        }
                    }
                )
                GameScreen(
                    profileManager = profileManager,
                    armoryRepository = armoryRepository,
                    dailyMissionsRepository = dailyMissionsRepository,
                    adventureViewModel = advVm,
                    gameMode = Screen.GAME_CLASSIC,
                    onNavigateBack = { _ -> navigateTo(Screen.MAIN_MENU) }
                )
            }
            Screen.GAME_ADVENTURE -> {
                val advVm: AdventureViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return AdventureViewModel(adventureRepository, profileManager) as T
                        }
                    }
                )
                GameScreen(
                    profileManager = profileManager,
                    armoryRepository = armoryRepository,
                    dailyMissionsRepository = dailyMissionsRepository,
                    adventureViewModel = advVm,
                    gameMode = Screen.GAME_ADVENTURE,
                    adventureLevel = selectedLevelSpec,
                    onNavigateBack = { showRelic ->
                        pendingRelicMatrix = showRelic
                        navigateTo(Screen.ADVENTURE_MAP)
                    }
                )
            }
            Screen.ADVENTURE_MAP -> {
                val adventureViewModel: AdventureViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return AdventureViewModel(adventureRepository, profileManager) as T
                        }
                    }
                )
                val uiState by adventureViewModel.uiState.collectAsState()
                val activeAugmentIds by profileManager.activeSectorAugmentIds.collectAsState()
                val slot1AugmentId by profileManager.sectorAugmentSlot1.collectAsState()
                val slot2AugmentId by profileManager.sectorAugmentSlot2.collectAsState()
                val equippedRelicName by profileManager.equippedRelicAbilityName.collectAsState()
                val isNoAdsPurchased by profileManager.isNoAdsPurchased.collectAsState()
                val activity = context as? android.app.Activity
                
                SectorMapScreen(
                    currentSector = uiState.baseMapState.activeSector,
                    allSectors = uiState.baseMapState.allSectors,
                    progressMap = uiState.baseMapState.progressMap,
                    totalStarsCollected = uiState.baseMapState.totalStarsCollected,
                    claimedRelicReward = uiState.claimedRelicReward,
                    isRelicClaimed = uiState.sectorRecords[uiState.baseMapState.activeSector.sectorId]?.isRelicClaimed ?: false,
                    equippedRelicName = equippedRelicName,
                    activeAugmentIds = activeAugmentIds,
                    slot1AugmentId = slot1AugmentId,
                    slot2AugmentId = slot2AugmentId,
                    showMatrixOnArrival = pendingRelicMatrix,
                    isNoAdsPurchased = isNoAdsPurchased,
                    onWatchAdForAugmentSlot = { onRewardEarned ->
                        if (activity != null) {
                            AdManager.showRewardedAd(
                                activity = activity,
                                isNoAdsPurchased = isNoAdsPurchased,
                                onRewardEarned = onRewardEarned,
                                onAdNotReady = {
                                    android.widget.Toast.makeText(
                                        context,
                                        "REWARDED AD LOADING — TRY AGAIN IN A MOMENT",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        } else {
                            onRewardEarned()
                        }
                    },
                    onAugmentSlotSelected = { slot, augmentId ->
                        profileManager.setSectorAugmentSlot(slot, augmentId)
                    },
                    onResetSectorRun = {
                        profileManager.clearActiveSectorAugments()
                    },
                    onLevelSelected = { node ->
                        if (node.levelInSector == 1) {
                            profileManager.clearActiveSectorAugments()
                        }
                        selectedLevelSpec = node
                        pendingRelicMatrix = false
                        navigateTo(Screen.GAME_ADVENTURE)
                    },
                    onClaimRelic = { relic ->
                        adventureViewModel.claimSectorRelic(relic)
                    },
                    onSectorChanged = { sectorId ->
                        profileManager.clearActiveSectorAugments()
                        adventureViewModel.selectSector(sectorId)
                    },
                    onDismissReward = {
                        adventureViewModel.dismissRewardClaimDialog()
                    },
                    onEquipRelic = { relicAbilityName ->
                        profileManager.equipRelicAbility(relicAbilityName)
                    },
                    onNavigateBack = { navigateTo(Screen.MAIN_MENU) }
                )
            }
            Screen.ARMORY -> {
                CyberArmoryScreen(
                    profileManager = profileManager,
                    onNavigate = { navigateTo(it) }
                )
            }
            Screen.STORE -> CyberStoreScreen(
                profileManager = profileManager,
                onBack = { navigateTo(Screen.MAIN_MENU) },
                onOpenArmory = { navigateTo(Screen.ARMORY) }
            )
            Screen.QUESTS -> {
                val missionsVm: DailyMissionsViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return DailyMissionsViewModel(dailyMissionsRepository, profileManager) as T
                        }
                    }
                )
                DailyMissionsScreen(
                    viewModel = missionsVm,
                    profileManager = profileManager,
                    onNavigateToStore = { navigateTo(Screen.STORE) },
                    onDeployDirective = { target ->
                        if (target == Screen.DAILY_GLITCH) {
                            profileManager.recordLastPlayedMode("DAILY_GLITCH")
                            navigateTo(Screen.MAIN_MENU)
                        } else {
                            navigateTo(target)
                        }
                    },
                    onNavigateBack = { navigateTo(Screen.MAIN_MENU) }
                )
            }
            Screen.SETTINGS -> {
                LaunchedEffect(Unit) {
                    navigateTo(Screen.MAIN_MENU)
                }
            }
            Screen.CAREER -> CareerProgressScreen(
                profileManager = profileManager,
                onBack = { navigateTo(Screen.MAIN_MENU) }
            )
            Screen.DAILY_GLITCH -> {
                val advVm: AdventureViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return AdventureViewModel(adventureRepository, profileManager) as T
                        }
                    }
                )
                GameScreen(
                    profileManager = profileManager,
                    armoryRepository = armoryRepository,
                    dailyMissionsRepository = dailyMissionsRepository,
                    adventureViewModel = advVm,
                    gameMode = Screen.DAILY_GLITCH,
                    onNavigateBack = { _ -> navigateTo(Screen.MAIN_MENU) },
                    onNavigateToLeaderboard = {
                        selectedLeaderboardMode = GameModeType.DAILY_GLITCH
                        navigateTo(Screen.LEADERBOARD)
                    }
                )
            }
            Screen.TIME_BLITZ -> {
                val advVm: AdventureViewModel = viewModel(
                    factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                            return AdventureViewModel(adventureRepository, profileManager) as T
                        }
                    }
                )
                GameScreen(
                    profileManager = profileManager,
                    armoryRepository = armoryRepository,
                    dailyMissionsRepository = dailyMissionsRepository,
                    adventureViewModel = advVm,
                    gameMode = Screen.TIME_BLITZ,
                    onNavigateBack = { _ -> navigateTo(Screen.MAIN_MENU) },
                    onNavigateToLeaderboard = {
                        selectedLeaderboardMode = GameModeType.TIME_BLITZ
                        navigateTo(Screen.LEADERBOARD)
                    }
                )
            }
            Screen.BLITZ_CLASH -> {
                val advVm: AdventureViewModel = viewModel(
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return AdventureViewModel(adventureRepository, profileManager) as T
                        }
                    }
                )
                GameScreen(
                    profileManager = profileManager,
                    armoryRepository = armoryRepository,
                    dailyMissionsRepository = dailyMissionsRepository,
                    adventureViewModel = advVm,
                    gameMode = Screen.BLITZ_CLASH,
                    onNavigateBack = { _ -> navigateTo(Screen.MAIN_MENU) },
                    onNavigateToAuth = { navigateTo(Screen.AUTH) }
                )
            }
            Screen.ACHIEVEMENTS -> {
                TierAchievementsScreen(
                    profileManager = profileManager,
                    onBackToHub = { navigateTo(Screen.MAIN_MENU) }
                )
            }
            Screen.AUTH -> {
                CyberAuthScreen(
                    profileManager = profileManager,
                    onNavigateBack = { navigateTo(Screen.MAIN_MENU) }
                )
            }
            Screen.OPERATIVE_HONORS -> {
                OperativeHonorsScreen(
                    profileManager = profileManager,
                    onNavigate = { navigateTo(it) }
                )
            }
            Screen.LEADERBOARD -> {
                val leaderboardVm: LeaderboardViewModel = viewModel(
                    key = "LeaderboardViewModel_${selectedLeaderboardMode.name}",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            return LeaderboardViewModel(leaderboardRepository, profileManager, profileManager.accountUid, selectedLeaderboardMode) as T
                        }
                    }
                )
                CyberLeaderboardScreen(
                    viewModel = leaderboardVm,
                    profileManager = profileManager,
                    onNavigateBack = { navigateTo(Screen.MAIN_MENU) }
                )
            }
            Screen.PRESTIGE_VAULT -> {
                OperatorPrestigeScreen(
                    profileManager = profileManager,
                    onNavigateBack = { navigateTo(Screen.MAIN_MENU) }
                )
            }
        }
        }

        if (isInviteOverlayEligibleScreen && !isAdShowing) {
            FloatingTacticalPingToast(
                ping = if (globalIncomingDuelInvite == null) globalIncomingPing else null,
                onDismiss = { globalIncomingPing = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
            FloatingDuelInviteBanner(
                invite = globalIncomingDuelInvite,
                isBusy = isHandlingGlobalInvite,
                onAccept = { invite ->
                    scope.launch {
                        isHandlingGlobalInvite = true
                        globalFriendsRepo.acceptDuelInvite(invite).onSuccess { cfg ->
                            globalIncomingDuelInvite = null
                            FriendDuelSessionHolder.stage(cfg)
                            SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                            navigateTo(Screen.BLITZ_CLASH)
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                FriendsRepository.sanitizeErrorMessage(err, "Duel invite expired."),
                                Toast.LENGTH_SHORT
                            ).show()
                            globalIncomingDuelInvite = null
                        }
                        isHandlingGlobalInvite = false
                    }
                },
                onDecline = { invite ->
                    scope.launch {
                        globalIncomingDuelInvite = null
                        globalFriendsRepo.updateDuelInviteStatus(invite.id, "declined")
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
        AdLabsBridge.HubOverlay(onNavigate = navigateTo)
    }

    if (isSessionDisplaced) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnClickOutside = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0C111C))
                    .border(1.dp, Color(0xFFFF5252), RoundedCornerShape(16.dp))
                    .padding(20.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "SESSION TRANSFERRED",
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
                            text = "This operative account was signed into on another device. Your cloud progress is safe.",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            fontFamily = ChakraPetchFontFamily,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF00E5FF))
                            .clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                profileManager.dismissSessionDisplacedModal()
                                navigateTo(Screen.MAIN_MENU)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "CONTINUE AS GUEST",
                            color = Color(0xFF06090F),
                            fontSize = 12.sp,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }
        }
    }
}
