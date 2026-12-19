package com.example.gridsurge.ui

import android.app.Activity
import android.graphics.RuntimeShader
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.*
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.ads.AdManager
import com.example.gridsurge.debug.AdDirectorSessionHolder
import com.example.gridsurge.game.TutorialReplaySessionHolder
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.model.FriendDeepLinkHolder
import com.example.gridsurge.friends.model.FriendsOverviewState
import com.example.gridsurge.game.render.shaders.AgslVfxShaders
import com.example.gridsurge.ui.friends.SquadFriendsDialog
import com.example.gridsurge.monetization.engine.FirewallJammerManager
import com.example.gridsurge.ui.hub.components.FirewallJammerCard
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.R
import com.example.gridsurge.armory.data.ArmoryDataStoreRepository
import com.example.gridsurge.audio.BgmManager
import com.example.gridsurge.audio.BgmTrack
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.glitch.DailyGlitchCountdownManager
import com.example.gridsurge.game.glitch.DailyGlitchUiState
import com.example.gridsurge.hub.model.GameMode
import com.example.gridsurge.hub.model.ModeTelemetry
import com.example.gridsurge.leaderboard.model.GameModeType
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.meta.data.DailyLoginRepository
import com.example.gridsurge.meta.data.DailyMissionsRepository
import kotlinx.coroutines.flow.flowOf
import com.example.gridsurge.settings.SettingsManager
import com.example.gridsurge.ui.components.StarVaultPill
import com.example.gridsurge.ui.components.SubspaceStarfield
import com.example.gridsurge.ui.clash.dialogs.BlitzClashEntryDialog
import com.example.gridsurge.ui.dialogs.BlitzClashLinkRequiredDialog
import com.example.gridsurge.ui.dialogs.CyberAvatarRegistry
import com.example.gridsurge.ui.dialogs.CyberProfileSetupDialog
import com.example.gridsurge.ui.dialogs.WeeklySettlementDialog
import com.example.gridsurge.ui.glitch.DailyGlitchEntryDialog
import com.example.gridsurge.ui.blitz.TimeBlitzEntryDialog
import com.example.gridsurge.ui.blitz.TimeBlitzUiState
import com.example.gridsurge.game.ui.ModalOrchestrator
import com.example.gridsurge.ui.modifiers.cyberBorderGlow
import com.example.gridsurge.ui.screens.DailyLoginDialog
import com.example.gridsurge.ui.settings.SettingsDialog
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun MainMenuScreen(
    profileManager: PlayerProfileManager,
    armoryRepository: ArmoryDataStoreRepository,
    dailyLoginRepository: DailyLoginRepository,
    dailyMissionsRepository: DailyMissionsRepository? = null,
    onOpenLeaderboard: (GameModeType) -> Unit = { _ -> },
    onNavigate: (Screen) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val claimableMissionsCount by remember(dailyMissionsRepository) {
        dailyMissionsRepository?.getClaimableMissionsCount() ?: flowOf(0)
    }.collectAsState(initial = 0)

    val dailyLoginState by dailyLoginRepository.loginStateFlow.collectAsState(initial = null)
    var showDailyLoginDialog by remember { mutableStateOf(false) }
    val isFtueCompleted by profileManager.isFtueCompleted.collectAsState()

    LaunchedEffect(dailyLoginState, isFtueCompleted) {
        if (isFtueCompleted && dailyLoginState?.canClaimToday == true) {
            showDailyLoginDialog = true
        }
    }

    val stars by profileManager.starCurrency.collectAsState()
    val callsign by profileManager.callsign.collectAsState()
    val terminalId by profileManager.terminalId.collectAsState()
    val avatarKey by profileManager.avatarKey.collectAsState()
    val linkedEmail by profileManager.linkedEmail.collectAsState()
    var showBlitzClashLinkRequiredDialog by remember { mutableStateOf(false) }
    val activeAvatar = CyberAvatarRegistry.getPresetById(avatarKey)

    val favModeKey by profileManager.favoriteMode.collectAsState()
    val lastModeKey by profileManager.lastPlayedMode.collectAsState()
    val startModeKey = lastModeKey.ifBlank { favModeKey }

    val modes = remember { GameMode.entries }
    val startModeIndex = remember(startModeKey) {
        val idx = modes.indexOfFirst { it.name == startModeKey }
        if (idx >= 0) idx else 0
    }

    val totalLoopCount = 10_000
    val initialPage = remember(startModeIndex) {
        (totalLoopCount / 2) * modes.size + startModeIndex
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { totalLoopCount * modes.size })

    var lastSettledPage by remember { mutableIntStateOf(pagerState.settledPage) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != lastSettledPage) {
            SfxManager.playSfx(SfxType.CAROUSEL_SWIPE, volume = 0.5f)
            lastSettledPage = pagerState.settledPage
            val actualIndex = Math.floorMod(pagerState.settledPage, modes.size)
            profileManager.recordLastPlayedMode(modes[actualIndex].name)
        }
    }

    val userHighScore by profileManager.highScore.collectAsState()
    val userTotalRuns by profileManager.totalRuns.collectAsState()
    val userGlitchScore by profileManager.glitchBestScore.collectAsState()
    val userBlitzScore by profileManager.blitzHighScore.collectAsState()
    val userRatingPoints by profileManager.ratingPoints.collectAsState()
    val userPerfectStars by profileManager.perfectStarsCount.collectAsState()
    val userHighestSector by profileManager.highestSectorCleared.collectAsState()
    val activeTitle by profileManager.activeTitle.collectAsState()

    val activeSectorId = userHighestSector.coerceIn(1, 5)
    val activeSectorName = when (activeSectorId) {
        1 -> "CHRONO NEXUS"
        2 -> "THERMAL MATRIX"
        3 -> "OVERLORD COFFER"
        4 -> "ANOMALY SPIRE"
        5 -> "QUANTUM MATRIX"
        else -> "CHRONO NEXUS"
    }

    val bestClashScore by profileManager.bestClashHighScore.collectAsState()
    val clashWins by profileManager.clashWins.collectAsState()
    val clashLosses by profileManager.clashLosses.collectAsState()
    val totalClashes = clashWins + clashLosses
    val clashWinPct = if (totalClashes > 0) ((clashWins.toFloat() / totalClashes) * 100).toInt() else 0
    val winLossText = ClashRankCalculator.formatWinLossRecord(clashWins, clashLosses)

    var todaySeedDate by remember { mutableStateOf(DailyGlitchCountdownManager.getSeedHeaderDate()) }
    var glitchResetCountdown by remember {
        mutableStateOf(DailyGlitchCountdownManager.formatDurationHms(DailyGlitchCountdownManager.getMillisUntilNextUtcMidnight()))
    }

    LaunchedEffect(Unit) {
        DailyGlitchCountdownManager.createTickerFlow().collect { (_, formatted) ->
            glitchResetCountdown = formatted
            val latestSeedDate = DailyGlitchCountdownManager.getSeedHeaderDate()
            if (latestSeedDate != todaySeedDate) {
                todaySeedDate = latestSeedDate
                profileManager.refreshGlitchDailyStateForCurrentAccount()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                todaySeedDate = DailyGlitchCountdownManager.getSeedHeaderDate()
                glitchResetCountdown = DailyGlitchCountdownManager.formatDurationHms(
                    DailyGlitchCountdownManager.getMillisUntilNextUtcMidnight()
                )
                profileManager.refreshGlitchDailyStateForCurrentAccount()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val telemetryMap = remember(userHighScore, userTotalRuns, userGlitchScore, glitchResetCountdown, userBlitzScore, userRatingPoints, userPerfectStars, bestClashScore, clashWins, clashLosses, activeSectorId) {
        mapOf(
            GameMode.CLASSIC to ModeTelemetry(userHighScore.toLong(), "SORTIES", userTotalRuns.toString()),
            GameMode.CAMPAIGN to ModeTelemetry(userPerfectStars.toLong(), "SECTOR PROGRESS", "SECTOR 0$activeSectorId // $userPerfectStars/45"),
            GameMode.DAILY_GLITCH to ModeTelemetry(userGlitchScore, "UTC RESET", glitchResetCountdown),
            GameMode.TIME_BLITZ to ModeTelemetry(userBlitzScore, "CYCLE RESET", "WEEKLY"),
            GameMode.BLITZ_CLASH to ModeTelemetry(
                apexScore = bestClashScore,
                secondaryLabel = "RANK RATING",
                secondaryValue = "$userRatingPoints MMR ($winLossText)",
                ratingMmr = userRatingPoints,
                wins = clashWins,
                losses = clashLosses,
                winPct = clashWinPct
            )
        )
    }

    val currentPosition = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val activeAccentColor = remember(currentPosition) {
        val baseIndex = Math.floorMod(currentPosition.toInt(), modes.size)
        val nextIndex = Math.floorMod(baseIndex + 1, modes.size)
        val fraction = (currentPosition - currentPosition.toInt()).coerceIn(0f, 1f)
        lerp(modes[baseIndex].primaryColor, modes[nextIndex].primaryColor, fraction)
    }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDailyGlitchDialog by remember { mutableStateOf(false) }
    var showTimeBlitzDialog by remember { mutableStateOf(false) }
    var showBlitzClashBriefingDialog by remember { mutableStateOf(false) }
    var showSquadDialog by remember { mutableStateOf(false) }
    var showProfileEditModal by remember { mutableStateOf(false) }
    var isNavigatingOut by remember { mutableStateOf(false) }

    val friendsRepo = remember { FriendsRepository() }
    var friendsOverview by remember { mutableStateOf(FriendsOverviewState()) }
    var pendingDeepLinkSearchCode by remember { mutableStateOf<String?>(null) }
    val armoryState by armoryRepository.userStateFlow.collectAsState(initial = null)
    val equippedSkinId = armoryState?.equippedBlockSkinId ?: "glass"

    LaunchedEffect(linkedEmail) {
        val code = FriendDeepLinkHolder.peek()
        if (!code.isNullOrBlank() && !linkedEmail.isNullOrBlank()) {
            pendingDeepLinkSearchCode = FriendDeepLinkHolder.consume()
            showSquadDialog = true
        }
    }

    LaunchedEffect(showDailyGlitchDialog, profileManager.accountUid) {
        profileManager.refreshGlitchDailyStateForCurrentAccount()
    }
    val lastGlitchDate by profileManager.lastGlitchSeedDate.collectAsState()
    val lastExtraRetryDate by profileManager.lastGlitchExtraRetryDate.collectAsState()
    val hasTicketToday = lastGlitchDate != todaySeedDate
    val hasExtraRetryToday = lastExtraRetryDate != todaySeedDate
    val isDailyGlitchLocked = !hasTicketToday && !hasExtraRetryToday

    var pendingWeeklyPayouts by remember { mutableStateOf<List<com.example.gridsurge.meta.WeeklySettlementPayout>>(emptyList()) }
    val leaderboardRepoForSettlement = remember { com.example.gridsurge.leaderboard.data.LeaderboardRepository() }

    val isAnyOverlayActive = showSettingsDialog ||
            showProfileEditModal ||
            showDailyGlitchDialog ||
            showTimeBlitzDialog ||
            showBlitzClashBriefingDialog ||
            showSquadDialog ||
            showBlitzClashLinkRequiredDialog
    val isBackdropAnimActive = !isAnyOverlayActive && pendingWeeklyPayouts.isEmpty() && !showDailyLoginDialog

    LaunchedEffect(linkedEmail, isAnyOverlayActive, isNavigatingOut, profileManager.accountUid) {
        if (linkedEmail.isNullOrBlank()) {
            friendsOverview = FriendsOverviewState()
            return@LaunchedEffect
        }
        while (!isNavigatingOut) {
            friendsRepo.fetchFriendsOverview(profileManager.accountUid).onSuccess { fresh ->
                friendsOverview = fresh
            }
            delay(3000L)
        }
    }

    BackHandler(enabled = isAnyOverlayActive || pendingWeeklyPayouts.isNotEmpty() || showDailyLoginDialog) {
        SfxManager.playBackAction()
        when {
            showSettingsDialog -> showSettingsDialog = false
            showProfileEditModal -> showProfileEditModal = false
            showSquadDialog -> {
                showSquadDialog = false
                ModalOrchestrator.clearAll()
            }
            showDailyGlitchDialog -> {
                showDailyGlitchDialog = false
                ModalOrchestrator.clearAll()
            }
            showTimeBlitzDialog -> {
                showTimeBlitzDialog = false
                ModalOrchestrator.clearAll()
            }
            showBlitzClashBriefingDialog -> {
                showBlitzClashBriefingDialog = false
                ModalOrchestrator.clearAll()
            }
            showBlitzClashLinkRequiredDialog -> showBlitzClashLinkRequiredDialog = false
            showDailyLoginDialog -> showDailyLoginDialog = false
            pendingWeeklyPayouts.isNotEmpty() -> pendingWeeklyPayouts = emptyList()
        }
    }

    LaunchedEffect(Unit) {
        BgmManager.playTrack(context, BgmTrack.MAIN_HUB)
        val accountUid = profileManager.accountUid
        if (accountUid.isNotBlank() && !accountUid.startsWith("GUEST_")) {
            val payouts = leaderboardRepoForSettlement.checkWeeklyRolloverSettlement(profileManager, accountUid)
            if (payouts.isNotEmpty()) {
                pendingWeeklyPayouts = payouts
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040711))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(activeAccentColor.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(w / 2f, h * 0.42f),
                    radius = w * 0.95f
                ),
                center = Offset(w / 2f, h * 0.42f),
                radius = w * 0.95f
            )

            val lines = 12
            for (i in 0..lines) {
                val y = (h / lines) * i
                drawLine(
                    color = activeAccentColor.copy(alpha = 0.025f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }
        }

        SubspaceStarfield(
            pagerOffset = currentPosition,
            accentColor = activeAccentColor
        )

        AmbientCyberMotes(accentColor = activeAccentColor, isAnimated = isBackdropAnimActive)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x9905070E), Color(0x3305070E), Color(0xF205070E))
                    )
                )
        )

        val topCutoutInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        val topStatusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val topSafeDrawingInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val safeTopInset = maxOf(topCutoutInset, topStatusInset, topSafeDrawingInset, 28.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = safeTopInset + 6.dp)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ==================== 1. TOP COMMAND TELEMETRY ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xCC0D1424))
                        .border(1.dp, activeAccentColor.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                        .clickable {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            showProfileEditModal = true
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Image(
                        painter = painterResource(id = activeAvatar.iconRes),
                        contentDescription = callsign,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                    )
                    Column {
                        Text(
                            text = callsign,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OrbitronFontFamily,
                            letterSpacing = 0.5.sp
                        )
                        if (activeTitle.isNotBlank()) {
                            Text(
                                text = activeTitle,
                                color = activeAccentColor,
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OrbitronFontFamily,
                                letterSpacing = 0.3.sp
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StarVaultPill(
                        stars = stars,
                        onClick = {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            onNavigate(Screen.STORE)
                        }
                    )

                    if (BuildConfig.DEBUG) {
                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC1A0D2E))
                                .border(1.dp, Color(0xFFD500F9), RoundedCornerShape(10.dp))
                                .clickable {
                                    if (!isNavigatingOut) {
                                        isNavigatingOut = true
                                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                                        AdDirectorSessionHolder.stageClashDeficitFlipShot("void")
                                        ModalOrchestrator.clearAll()
                                        onNavigate(Screen.BLITZ_CLASH)

                                    }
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

                    val squadBadgeCount = friendsOverview.incomingRequests.size +
                            friendsOverview.incomingDuelInvites.size +
                            friendsOverview.unclaimedSparksBySenderId.size
                    Box(
                        modifier = Modifier.size(38.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC0D1424))
                                .border(
                                    width = 1.dp,
                                    color = if (squadBadgeCount > 0) Color(0xFFFFD600) else Color(0xFF1E2D44),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    if (linkedEmail.isNullOrBlank()) {
                                        showBlitzClashLinkRequiredDialog = true
                                    } else {
                                        showSquadDialog = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(18.dp)) {
                                val w = size.width
                                val h = size.height
                                val primaryTint = Color(0xFF00E5FF)
                                val secondaryTint = Color(0xFF7EA2C6)
                                drawCircle(color = secondaryTint, radius = w * 0.14f, center = Offset(w * 0.68f, h * 0.34f))
                                drawArc(
                                    color = secondaryTint,
                                    startAngle = 180f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                    topLeft = Offset(w * 0.44f, h * 0.54f),
                                    size = Size(w * 0.48f, h * 0.38f)
                                )
                                drawCircle(color = primaryTint, radius = w * 0.17f, center = Offset(w * 0.36f, h * 0.31f))
                                drawArc(
                                    color = primaryTint,
                                    startAngle = 180f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                    topLeft = Offset(w * 0.08f, h * 0.53f),
                                    size = Size(w * 0.56f, h * 0.42f)
                                )
                            }
                        }
                        if (squadBadgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-3).dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF1744))
                                    .border(1.dp, Color(0xFF070B14), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (squadBadgeCount > 9) "9+" else "$squadBadgeCount",
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xCC0D1424))
                            .border(1.dp, Color(0xFF1E2D44), RoundedCornerShape(10.dp))
                            .clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                showSettingsDialog = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = Color(0xFF8FA3BF),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // ==================== 2. HERO TITLE & TACTICAL PIPS ====================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "GRID SURGE",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
                Text(
                    text = "QUANTUM PUZZLE PROTOCOL // SELECT VECTOR",
                    color = activeAccentColor,
                    fontSize = 8.sp,
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )

                TacticalModeQuickJumpRail(
                    modes = modes,
                    currentPage = Math.floorMod(pagerState.currentPage, modes.size),
                    activeSectorId = activeSectorId,
                    isDailyGlitchLocked = isDailyGlitchLocked,
                    onSelectPage = { targetPageIndex ->
                        scope.launch {
                            SfxManager.playSfx(SfxType.CAROUSEL_SNAP)
                            val currentBase = (pagerState.currentPage / modes.size) * modes.size
                            pagerState.animateScrollToPage(currentBase + targetPageIndex)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 2.dp)
                )
            }

            // ==================== 3. 3D CYLINDRICAL MODE CAROUSEL ====================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current.density
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 38.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val actualIndex = Math.floorMod(pageIndex, modes.size)
                    val mode = modes[actualIndex]
                    val telemetry = telemetryMap[mode] ?: ModeTelemetry(0L, if (mode == GameMode.TIME_BLITZ) "TOP SCORE" else "--", "0")

                    val pageOffset = (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                    val absOffset = abs(pageOffset)

                    val cardScale = (1.0f - (absOffset * 0.12f)).coerceIn(0.88f, 1.0f)
                    val cardAlpha = (1.0f - (absOffset * 0.45f)).coerceIn(0.40f, 1.0f)
                    val cardRotationY = (-pageOffset * 15f).coerceIn(-20f, 20f)
                    val isModeLocked = (mode == GameMode.DAILY_GLITCH) && isDailyGlitchLocked

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = cardScale
                                scaleY = cardScale
                                alpha = cardAlpha
                                rotationY = cardRotationY
                                cameraDistance = 12f * density
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        TacticalModeCard(
                            mode = mode,
                            telemetry = telemetry,
                            pageOffset = pageOffset,
                            isFavorite = favModeKey == mode.name,
                            isLocked = isModeLocked,
                            lockedLabel = if (mode == GameMode.DAILY_GLITCH) "RESETS IN $glitchResetCountdown (UTC)" else "DAILY LIMIT REACHED [LOCKED]",
                            animateIdle = isBackdropAnimActive && absOffset < 0.6f,
                            sectorSubtitle = "SECTOR 0$activeSectorId: $activeSectorName",
                            onToggleFavorite = {
                                SfxManager.playSfx(SfxType.STAR_TOGGLE)
                                profileManager.setFavoriteMode(mode.name)
                            },
                            onInitiate = {
                                if (isNavigatingOut) return@TacticalModeCard
                                if (mode == GameMode.BLITZ_CLASH && linkedEmail.isNullOrBlank()) {
                                    SfxManager.playSfx(SfxType.INVALID_MOVE)
                                    showBlitzClashLinkRequiredDialog = true
                                } else if (isModeLocked) {
                                    SfxManager.playSfx(SfxType.INVALID_MOVE)
                                    Toast.makeText(context, "Daily Glitch Limit Reached. Resets at UTC Midnight.", Toast.LENGTH_SHORT).show()
                                } else {
                                    SfxManager.playSfx(SfxType.MODE_LOCK_IN)
                                    profileManager.recordLastPlayedMode(mode.name)
                                    if (mode == GameMode.DAILY_GLITCH) {
                                        showDailyGlitchDialog = true
                                    } else if (mode == GameMode.TIME_BLITZ) {
                                        showTimeBlitzDialog = true
                                    } else if (mode == GameMode.BLITZ_CLASH) {
                                        showBlitzClashBriefingDialog = true
                                    } else {
                                        isNavigatingOut = true
                                        onNavigate(mode.targetScreen)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // ==================== 3.5. FIREWALL JAMMER SHIELD CARD ====================
            val jammerManager = remember(context) { FirewallJammerManager.getInstance(context) }
            val jammerState by jammerManager.jammerState.collectAsState()
            val isNoAdsPurchased by profileManager.isNoAdsPurchased.collectAsState()

            LaunchedEffect(isNoAdsPurchased) {
                jammerManager.setPermanentVip(isNoAdsPurchased)
            }

            FirewallJammerCard(
                state = jammerState,
                onWatchAdToExtend = {
                    val activity = context as? Activity ?: return@FirewallJammerCard
                    AdManager.showRewardedAd(
                        activity = activity,
                        isNoAdsPurchased = profileManager.isNoAdsPurchased.value,
                        onRewardEarned = {
                            jammerManager.stackJammerTime()
                            SfxManager.playSfx(SfxType.LEVEL_COMPLETE, overridePitch = 1.4f)
                        }
                    )
                },
                onVipUpgradeClick = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        onNavigate(Screen.STORE)
                    }
                },
                modifier = Modifier.padding(vertical = 4.dp)
            )

            val safeNavigate: (Screen) -> Unit = safe@{ targetScreen ->
                if (isNavigatingOut) return@safe
                isNavigatingOut = true
                showSettingsDialog = false
                showProfileEditModal = false
                showDailyGlitchDialog = false
                showTimeBlitzDialog = false
                showBlitzClashBriefingDialog = false
                showDailyLoginDialog = false
                showBlitzClashLinkRequiredDialog = false
                pendingWeeklyPayouts = emptyList()
                ModalOrchestrator.clearAll()
                onNavigate(targetScreen)
            }

            // ==================== 4. UNIFIED META NAVIGATION DOCK ====================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0A101C))
                    .border(1.dp, Color(0xFF1B2A40), RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockTabItem(
                        label = "ARMORY",
                        iconRes = R.drawable.ic_dock_armory,
                        accentColor = Color(0xFF00E5FF),
                        onClick = { safeNavigate(Screen.ARMORY) },
                        modifier = Modifier.weight(1f)
                    )

                    DockTabItem(
                        label = "MISSIONS",
                        iconRes = R.drawable.ic_dock_missions,
                        badgeCount = claimableMissionsCount,
                        accentColor = Color(0xFFFFB300),
                        onClick = { safeNavigate(Screen.QUESTS) },
                        modifier = Modifier.weight(1f)
                    )

                    DockTabItem(
                        label = "RANKS",
                        iconRes = R.drawable.ic_dock_ranks,
                        accentColor = Color(0xFFFF0055),
                        onClick = { safeNavigate(Screen.PRESTIGE_VAULT) },
                        modifier = Modifier.weight(1f)
                    )

                    DockTabItem(
                        label = "VAULT",
                        iconRes = R.drawable.ic_dock_vault,
                        accentColor = Color(0xFF00FF66),
                        onClick = { safeNavigate(Screen.CAREER) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Drawers & Overlays
        if (showBlitzClashLinkRequiredDialog) {
            BlitzClashLinkRequiredDialog(
                onNavigateToAuth = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        showBlitzClashLinkRequiredDialog = false
                        ModalOrchestrator.clearAll()
                        onNavigate(Screen.AUTH)
                    }
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showBlitzClashLinkRequiredDialog = false
                }
            )
        }

        if (showSettingsDialog) {
            SettingsDialog(
                settingsManager = SettingsManager.getInstance(LocalContext.current),
                agentCallsign = callsign,
                onReplayTutorial = {
                    showSettingsDialog = false
                    TutorialReplaySessionHolder.requestReplay()
                    onNavigate(Screen.GAME_CLASSIC)
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showSettingsDialog = false
                }
            )
        }

        if (showProfileEditModal) {
            CyberProfileSetupDialog(
                profileManager = profileManager,
                isPvpRequiredNotice = false,
                onProfileInitialized = { showProfileEditModal = false },
                onNavigateToAuth = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        showProfileEditModal = false
                        ModalOrchestrator.clearAll()
                        onNavigate(Screen.AUTH)
                    }
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showProfileEditModal = false
                }
            )
        }

        if (showDailyGlitchDialog) {
            val lastGlitchDate by profileManager.lastGlitchSeedDate.collectAsState()
            val lastExtraRetryDate by profileManager.lastGlitchExtraRetryDate.collectAsState()

            val hasTicketToday = lastGlitchDate != todaySeedDate
            val hasExtraRetryToday = lastExtraRetryDate != todaySeedDate

            val userGlitchScore by profileManager.glitchBestScore.collectAsState()
            val userGlitchWaves by profileManager.glitchBestWaves.collectAsState()

            val leaderboardRepo = remember { com.example.gridsurge.leaderboard.data.LeaderboardRepository() }
            var fetchedDailyEntries by remember { mutableStateOf<List<com.example.gridsurge.game.glitch.DailyLeaderboardEntry>>(emptyList()) }
            var fetchedUserEntry by remember { mutableStateOf<com.example.gridsurge.game.glitch.DailyLeaderboardEntry?>(null) }
            var isLoadingDailyLeaderboard by remember { mutableStateOf(true) }

            LaunchedEffect(showDailyGlitchDialog) {
                if (showDailyGlitchDialog) {
                    isLoadingDailyLeaderboard = true
                    try {
                        val accountUid = profileManager.accountUid
                        val result = leaderboardRepo.fetchLeaderboard(GameModeType.DAILY_GLITCH, accountUid)
                        val (cloudEntries, currentCloudEntry) = result.getOrDefault(Pair(emptyList(), null))
                        val activeCallsign = profileManager.callsign.value
                        val mappedDailyEntries = cloudEntries.map { cloud ->
                            val tier = when {
                                cloud.rank <= 1 -> com.example.gridsurge.game.glitch.DailyGlitchTier.GRANDMASTER
                                cloud.rank <= 5 -> com.example.gridsurge.game.glitch.DailyGlitchTier.MASTER
                                cloud.rank <= 20 -> com.example.gridsurge.game.glitch.DailyGlitchTier.DIAMOND
                                cloud.rank <= 50 -> com.example.gridsurge.game.glitch.DailyGlitchTier.GOLD
                                else -> com.example.gridsurge.game.glitch.DailyGlitchTier.BRONZE
                            }
                            val isUser = cloud.isCurrentUser || (accountUid.isNotBlank() && cloud.userId == accountUid)
                            com.example.gridsurge.game.glitch.DailyLeaderboardEntry(
                                rank = cloud.rank,
                                callsign = if (isUser) activeCallsign else cloud.callsign,
                                score = cloud.score,
                                wavesCleared = ((cloud.wavesOrLines / 5) + 1).coerceAtMost(5),
                                tier = tier,
                                isCurrentUser = isUser
                            )
                        }
                        fetchedDailyEntries = mappedDailyEntries
                        fetchedUserEntry = mappedDailyEntries.firstOrNull { it.isCurrentUser } ?: currentCloudEntry?.let { cloud ->
                            val tier = when {
                                cloud.rank <= 1 -> com.example.gridsurge.game.glitch.DailyGlitchTier.GRANDMASTER
                                cloud.rank <= 5 -> com.example.gridsurge.game.glitch.DailyGlitchTier.MASTER
                                cloud.rank <= 20 -> com.example.gridsurge.game.glitch.DailyGlitchTier.DIAMOND
                                cloud.rank <= 50 -> com.example.gridsurge.game.glitch.DailyGlitchTier.GOLD
                                else -> com.example.gridsurge.game.glitch.DailyGlitchTier.BRONZE
                            }
                            com.example.gridsurge.game.glitch.DailyLeaderboardEntry(
                                rank = cloud.rank,
                                callsign = activeCallsign,
                                score = cloud.score,
                                wavesCleared = ((cloud.wavesOrLines / 5) + 1).coerceAtMost(5),
                                tier = tier,
                                isCurrentUser = true
                            )
                        }
                    } finally {
                        isLoadingDailyLeaderboard = false
                    }
                }
            }

            val resolvedBestScore = maxOf(userGlitchScore, fetchedUserEntry?.score ?: 0L)
            val resolvedBestWaves = maxOf(userGlitchWaves.coerceAtMost(5), fetchedUserEntry?.wavesCleared ?: 0)
            val dailyUiState = remember(
                hasTicketToday,
                hasExtraRetryToday,
                todaySeedDate,
                resolvedBestScore,
                resolvedBestWaves,
                fetchedDailyEntries,
                fetchedUserEntry,
                isLoadingDailyLeaderboard
            ) {
                DailyGlitchUiState(
                    seedDateFormatted = todaySeedDate,
                    timeRemainingMillis = DailyGlitchCountdownManager.getMillisUntilNextUtcMidnight(),
                    formattedTimeRemaining = DailyGlitchCountdownManager.formatDurationHms(
                        DailyGlitchCountdownManager.getMillisUntilNextUtcMidnight()
                    ),
                    hasTicketAvailable = hasTicketToday,
                    hasExtraRetryAvailable = hasExtraRetryToday,
                    userPersonalBestScore = resolvedBestScore,
                    userPersonalBestWaves = resolvedBestWaves,
                    userRank = fetchedUserEntry?.rank,
                    retryStarCost = 100,
                    leaderboardPreview = fetchedDailyEntries,
                    userEntry = fetchedUserEntry,
                    isLoadingLeaderboard = isLoadingDailyLeaderboard
                )
            }

            val isNoAdsPurchased by profileManager.isNoAdsPurchased.collectAsState()

            DailyGlitchEntryDialog(
                uiState = dailyUiState,
                isNoAdsPurchased = isNoAdsPurchased,
                onLaunchMission = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        if (hasTicketToday) {
                            profileManager.consumeGlitchTicket(todaySeedDate)
                        } else {
                            profileManager.consumeGlitchExtraRetry(todaySeedDate)
                        }
                        showDailyGlitchDialog = false
                        ModalOrchestrator.clearAll()
                        onNavigate(Screen.DAILY_GLITCH)
                    }
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showDailyGlitchDialog = false
                    ModalOrchestrator.clearAll()
                }
            )
        }

        if (showTimeBlitzDialog) {
            val userBlitzScore by profileManager.blitzHighScore.collectAsState()
            val leaderboardRepo = remember { com.example.gridsurge.leaderboard.data.LeaderboardRepository() }
            var fetchedBlitzEntries by remember { mutableStateOf<List<com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry>>(emptyList()) }
            var fetchedUserEntry by remember { mutableStateOf<com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry?>(null) }
            var isLoadingBlitz by remember { mutableStateOf(true) }

            LaunchedEffect(showTimeBlitzDialog) {
                if (showTimeBlitzDialog) {
                    val accountUid = profileManager.accountUid
                    val activeCallsign = profileManager.callsign.value
                    val activeTitle = profileManager.activeTitle.value
                    val activeBadge = profileManager.activeBadgeRes.value

                    val result = leaderboardRepo.fetchLeaderboard(GameModeType.TIME_BLITZ, accountUid)
                    val (cloudEntries, currentCloudEntry) = result.getOrDefault(Pair(emptyList(), null))

                    val mappedBlitzEntries = cloudEntries.map { cloud ->
                        if (cloud.isCurrentUser || (accountUid.isNotBlank() && cloud.userId == accountUid)) {
                            cloud.copy(
                                callsign = activeCallsign,
                                title = activeTitle,
                                badgeResId = activeBadge,
                                isCurrentUser = true
                            )
                        } else {
                            cloud
                        }
                    }
                    fetchedBlitzEntries = mappedBlitzEntries

                    fetchedUserEntry = mappedBlitzEntries.firstOrNull { it.isCurrentUser } ?: currentCloudEntry?.copy(
                        callsign = activeCallsign,
                        title = activeTitle,
                        badgeResId = activeBadge,
                        isCurrentUser = true
                    )
                    isLoadingBlitz = false
                }
            }

            val resolvedBestBlitzScore = maxOf(userBlitzScore, fetchedUserEntry?.score ?: 0L)
            val blitzUiState = remember(resolvedBestBlitzScore, fetchedBlitzEntries, fetchedUserEntry, isLoadingBlitz) {
                TimeBlitzUiState(
                    userPersonalBestScore = resolvedBestBlitzScore,
                    userRank = fetchedUserEntry?.rank,
                    leaderboardPreview = fetchedBlitzEntries,
                    userEntry = fetchedUserEntry,
                    isLoading = isLoadingBlitz
                )
            }

            TimeBlitzEntryDialog(
                uiState = blitzUiState,
                onLaunchMission = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        showTimeBlitzDialog = false
                        ModalOrchestrator.clearAll()
                        onNavigate(Screen.TIME_BLITZ)
                    }
                },
                onViewFullLeaderboard = {
                    showTimeBlitzDialog = false
                    ModalOrchestrator.clearAll()
                    onOpenLeaderboard(GameModeType.TIME_BLITZ)
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showTimeBlitzDialog = false
                    ModalOrchestrator.clearAll()
                }
            )
        }

        if (showBlitzClashBriefingDialog) {
            BlitzClashEntryDialog(
                ratingMmr = userRatingPoints,
                wins = clashWins,
                losses = clashLosses,
                bestScore = bestClashScore,
                onEnterMatchmaking = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        showBlitzClashBriefingDialog = false
                        ModalOrchestrator.clearAll()
                        onNavigate(Screen.BLITZ_CLASH)
                    }
                },
                onChallengeFriend = {
                    showBlitzClashBriefingDialog = false
                    ModalOrchestrator.clearAll()
                    if (linkedEmail.isNullOrBlank()) {
                        showBlitzClashLinkRequiredDialog = true
                    } else {
                        showSquadDialog = true
                    }
                },
                onViewLeaderboard = {
                    showBlitzClashBriefingDialog = false
                    ModalOrchestrator.clearAll()
                    onOpenLeaderboard(GameModeType.BLITZ_CLASH)
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showBlitzClashBriefingDialog = false
                    ModalOrchestrator.clearAll()
                }
            )
        }

        if (showSquadDialog) {
            SquadFriendsDialog(
                myUserId = profileManager.accountUid,
                myCallsign = callsign,
                myTerminalId = terminalId,
                myMmr = userRatingPoints,
                myAvatarKey = avatarKey,
                myClassicBest = userHighScore.toLong(),
                myBlitzBest = userBlitzScore,
                myGlitchBest = userGlitchScore,
                myClashBest = bestClashScore,
                myEquippedSkinId = equippedSkinId,
                initialSearchCode = pendingDeepLinkSearchCode,
                initialOverview = friendsOverview,
                onOverviewUpdated = { updated -> friendsOverview = updated },
                onStarsClaimed = { granted -> profileManager.addStarCurrency(granted) },
                onLaunchCasualDuel = {
                    if (!isNavigatingOut) {
                        isNavigatingOut = true
                        showSquadDialog = false
                        pendingDeepLinkSearchCode = null
                        ModalOrchestrator.clearAll()
                        onNavigate(Screen.BLITZ_CLASH)
                    }
                },
                onDismiss = {
                    showSquadDialog = false
                    pendingDeepLinkSearchCode = null
                    ModalOrchestrator.clearAll()
                }
            )
        }

        if (!isAnyOverlayActive && pendingWeeklyPayouts.isNotEmpty()) {
            WeeklySettlementDialog(
                payouts = pendingWeeklyPayouts,
                onDismiss = {
                    SfxManager.playBackAction()
                    pendingWeeklyPayouts = emptyList()
                }
            )
        }

        if (!isAnyOverlayActive && pendingWeeklyPayouts.isEmpty() && showDailyLoginDialog && dailyLoginState != null) {
            DailyLoginDialog(
                currentDayStreak = dailyLoginState!!.currentStreak,
                canClaimToday = dailyLoginState!!.canClaimToday,
                onClaimDay = { reward ->
                    scope.launch {
                        dailyLoginRepository.claimReward(reward.starAmount)
                        showDailyLoginDialog = false
                    }
                },
                onDismiss = {
                    SfxManager.playBackAction()
                    showDailyLoginDialog = false
                }
            )
        }
    }
}

@Composable
private fun TacticalModeCard(
    mode: GameMode,
    telemetry: ModeTelemetry,
    pageOffset: Float,
    isFavorite: Boolean = false,
    isLocked: Boolean = false,
    lockedLabel: String = "DAILY LIMIT REACHED [LOCKED]",
    animateIdle: Boolean = true,
    sectorSubtitle: String = "",
    onToggleFavorite: () -> Unit = {},
    onInitiate: () -> Unit
) {
    val midLayerParallax = -pageOffset * 10f
    val deepGlyphParallax = -pageOffset * 26f

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val buttonScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btnScale"
    )

    val pulse: Float
    val radarAngle: Float
    val sheenProgress: Float
    val holoTimeSec: Float
    if (animateIdle) {
        val infiniteTransition = rememberInfiniteTransition(label = "cardMotion")
        pulse = infiniteTransition.animateFloat(
            initialValue = 0.75f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "corePulse"
        ).value

        radarAngle = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 6.283f,
            animationSpec = infiniteRepeatable(
                animation = tween(3800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "radarAngle"
        ).value

        sheenProgress = infiniteTransition.animateFloat(
            initialValue = -1f,
            targetValue = 2.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(3400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sheenProgress"
        ).value

        holoTimeSec = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 100f,
            animationSpec = infiniteRepeatable(
                animation = tween(100_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "holoTimeSec"
        ).value
    } else {
        pulse = 0.85f
        radarAngle = 0f
        sheenProgress = -1f
        holoTimeSec = 0f
    }

    val holoShader = remember(mode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(AgslVfxShaders.HUB_HOLO_CARD_AGSL) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 410.dp)
            .cyberBorderGlow(
                colors = listOf(mode.primaryColor, Color.Transparent),
                cornerRadius = 16.dp
            )
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF20F1829), Color(0xFD050912))
                )
            )
            .drawBehind {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && animateIdle && holoShader != null && size.width > 4f && size.height > 4f) {
                    holoShader.setFloatUniform("uResolution", size.width, size.height)
                    holoShader.setFloatUniform("uTime", holoTimeSec)
                    holoShader.setFloatUniform(
                        "uAccentColor",
                        mode.primaryColor.red,
                        mode.primaryColor.green,
                        mode.primaryColor.blue,
                        1f
                    )
                    drawRect(brush = ShaderBrush(holoShader))
                }
            }
            .border(1.4.dp, mode.primaryColor.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(mode.primaryColor.copy(alpha = 0.2f))
                            .border(0.5.dp, mode.primaryColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = mode.badgeLabel,
                            color = mode.primaryColor,
                            fontSize = 8.sp,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Favorite Mode",
                        tint = if (isFavorite) Color(0xFFFFD600) else Color(0x66FFFFFF),
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onToggleFavorite() }
                    )
                }

                Text(
                    text = if (isFavorite) "★ FAVORITE" else "SECTOR V4.2",
                    color = if (isFavorite) Color(0xFFFFD600) else Color(0xFF556980),
                    fontSize = 8.sp,
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = if (isFavorite) FontWeight.Bold else FontWeight.Normal
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = mode.title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontFamily = OrbitronFontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (mode == GameMode.CAMPAIGN && sectorSubtitle.isNotBlank()) sectorSubtitle else mode.subtitle,
                    color = mode.primaryColor,
                    fontSize = 9.sp,
                    fontFamily = ChakraPetchFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(135.dp)
                    .graphicsLayer {
                        translationX = midLayerParallax
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xCC070C17))
                    .border(1.dp, mode.primaryColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.width * 0.44f

                    drawCircle(
                        color = mode.primaryColor.copy(alpha = 0.15f * pulse),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(mode.primaryColor.copy(alpha = 0.35f * pulse), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = r
                        ),
                        radius = r,
                        center = Offset(cx, cy)
                    )

                    val endX = cx + r * cos(radarAngle)
                    val endY = cy + r * sin(radarAngle)
                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(mode.primaryColor.copy(alpha = 0.7f), Color.Transparent),
                            start = Offset(cx, cy),
                            end = Offset(endX, endY)
                        ),
                        start = Offset(cx, cy),
                        end = Offset(endX, endY),
                        strokeWidth = 1.8f
                    )
                }

                Image(
                    painter = painterResource(id = mode.glyphRes),
                    contentDescription = mode.title,
                    modifier = Modifier
                        .size(95.dp)
                        .graphicsLayer {
                            translationX = deepGlyphParallax
                            blendMode = BlendMode.Screen
                        },
                    contentScale = ContentScale.Fit
                )
            }

            Text(
                text = mode.description,
                color = Color(0xFF8FA3BF),
                fontSize = 10.sp,
                fontFamily = ChakraPetchFontFamily,
                textAlign = TextAlign.Center,
                lineHeight = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x990A101C))
                    .border(0.8.dp, Color(0xFF1B283C), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (mode == GameMode.CAMPAIGN) "STARS COLLECTED" else "APEX RECORD",
                        color = Color(0xFF556980),
                        fontSize = 8.sp,
                        fontFamily = ChakraPetchFontFamily
                    )
                    if (mode == GameMode.BLITZ_CLASH) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_dock_ranks),
                                contentDescription = "Clash Apex Record",
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%,d", telemetry.apexScore),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = if (mode == GameMode.CAMPAIGN) "${telemetry.apexScore} ★" else String.format(Locale.US, "%,d", telemetry.apexScore),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = telemetry.secondaryLabel,
                        color = Color(0xFF556980),
                        fontSize = 8.sp,
                        fontFamily = ChakraPetchFontFamily
                    )
                    if (mode == GameMode.BLITZ_CLASH) {
                        val crestRes = ClashRankCalculator.getRankInfo(telemetry.ratingMmr).badgeCrestResId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Image(
                                painter = painterResource(id = crestRes),
                                contentDescription = "Rank Crest",
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${telemetry.ratingMmr} MMR",
                                color = mode.primaryColor,
                                fontSize = 13.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${telemetry.wins}W-${telemetry.losses}L (${telemetry.winPct}%)",
                            color = Color(0xFF8FA3BF),
                            fontSize = 9.5.sp,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            text = telemetry.secondaryValue.ifBlank { "0" },
                            color = mode.primaryColor,
                            fontSize = 13.sp,
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val buttonBrush = if (isLocked) {
                Brush.horizontalGradient(listOf(Color(0xFF334155), Color(0xFF1E293B)))
            } else {
                Brush.horizontalGradient(listOf(mode.primaryColor, mode.primaryColor.copy(alpha = 0.85f)))
            }

            val buttonText = if (isLocked) lockedLabel else mode.ctaLabel

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .graphicsLayer {
                        scaleX = buttonScale
                        scaleY = buttonScale
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(buttonBrush)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) { onInitiate() },
                contentAlignment = Alignment.Center
            ) {
                if (!isLocked) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        val sheenX = w * sheenProgress
                        val sheenWidth = w * 0.35f

                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.28f),
                                    Color.Transparent
                                ),
                                start = Offset(sheenX, 0f),
                                end = Offset(sheenX + sheenWidth, h)
                            ),
                            size = Size(w, h)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isLocked) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Text(
                        text = buttonText,
                        color = if (isLocked) Color(0xFF94A3B8) else Color(0xFF040812),
                        fontSize = 11.5.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TacticalModeQuickJumpRail(
    modes: List<GameMode>,
    currentPage: Int,
    activeSectorId: Int,
    isDailyGlitchLocked: Boolean,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val sideBySideChips = maxWidth >= 440.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            modes.forEachIndexed { index, mode ->
                val isSelected = index == currentPage
                val shortName = when (mode) {
                    GameMode.CLASSIC -> "CLASSIC"
                    GameMode.CAMPAIGN -> "CAMPAIGN"
                    GameMode.DAILY_GLITCH -> "GLITCH"
                    GameMode.TIME_BLITZ -> "BLITZ"
                    GameMode.BLITZ_CLASH -> "CLASH"
                }
                val statusTag = when (mode) {
                    GameMode.CLASSIC -> "INF"
                    GameMode.CAMPAIGN -> "S0${activeSectorId}+"
                    GameMode.DAILY_GLITCH -> if (isDailyGlitchLocked) "DONE" else "LIVE"
                    GameMode.TIME_BLITZ -> "90S"
                    GameMode.BLITZ_CLASH -> "1V1"
                }
                val statusColor = when (mode) {
                    GameMode.DAILY_GLITCH -> if (isDailyGlitchLocked) Color(0xFF7B8FA8) else Color(0xFF00FF66)
                    else -> mode.primaryColor
                }

                val chipModifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isSelected) mode.primaryColor.copy(alpha = 0.22f) else Color(0xCC0A111F)
                    )
                    .border(
                        width = if (isSelected) 1.3.dp else 0.8.dp,
                        color = if (isSelected) mode.primaryColor else mode.primaryColor.copy(alpha = 0.30f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelectPage(index) }

                if (sideBySideChips) {
                    Row(
                        modifier = chipModifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = shortName,
                            color = if (isSelected) Color.White else Color(0xFF9EB2C9),
                            fontSize = 9.sp,
                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                            letterSpacing = 0.3.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(statusColor.copy(alpha = if (isSelected) 0.28f else 0.14f))
                                .border(0.6.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = statusTag,
                                color = if (isSelected) Color.White else statusColor,
                                fontSize = 7.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = chipModifier.padding(horizontal = 2.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = shortName,
                            color = if (isSelected) Color.White else Color(0xFF9EB2C9),
                            fontSize = 8.sp,
                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                            letterSpacing = 0.2.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(statusColor.copy(alpha = if (isSelected) 0.28f else 0.14f))
                                .border(0.5.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                        ) {
                            Text(
                                text = statusTag,
                                color = if (isSelected) Color.White else statusColor,
                                fontSize = 6.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    @DrawableRes iconRes: Int,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                SfxManager.playSfx(SfxType.UI_CONFIRM)
                onClick()
            }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = label,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            blendMode = BlendMode.Screen
                        }
                )
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 6.dp, y = (-4).dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFB300)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$badgeCount",
                            color = Color(0xFF060911),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = ChakraPetchFontFamily
                        )
                    }
                }
            }

            Text(
                text = label,
                color = accentColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = ChakraPetchFontFamily,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
private fun AmbientCyberMotes(accentColor: Color, isAnimated: Boolean = true) {
    val cycleProgress = if (isAnimated) {
        val infiniteTransition = rememberInfiniteTransition(label = "moteCycle")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "motes"
        ).value
    } else {
        0f
    }

    val motes = remember {
        List(18) {
            Triple(
                Random.nextFloat(),
                Random.nextFloat(),
                Random.nextFloat() * 2.5f + 1.5f
            )
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        motes.forEach { (xRatio, ySeed, radius) ->
            val curY = ((ySeed - cycleProgress + 1f) % 1f) * h
            val curX = (xRatio * w) + (sin((cycleProgress * 6.28f) + (xRatio * 10f)) * 16f)

            drawCircle(
                color = accentColor.copy(alpha = 0.18f),
                radius = radius,
                center = Offset(curX, curY)
            )
        }
    }
}
