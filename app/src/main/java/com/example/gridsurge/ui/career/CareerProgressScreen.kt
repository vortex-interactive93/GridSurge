package com.example.gridsurge.ui.career

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.career.data.CareerCatalog
import com.example.gridsurge.career.model.DirectiveCategory
import com.example.gridsurge.career.model.OperativeClearance
import com.example.gridsurge.career.model.OperativeDossierState
import com.example.gridsurge.career.model.TieredCareerDirective
import com.example.gridsurge.meta.CyberTitleRegistry
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.ui.career.components.CinematicOperativeCard
import com.example.gridsurge.ui.career.components.LiveCombatTelemetryMatrix
import com.example.gridsurge.ui.career.components.TacticalCategoryDock
import com.example.gridsurge.ui.components.StarVaultPill
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CareerProgressScreen(
    profileManager: PlayerProfileManager? = null,
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val stars by (profileManager?.starCurrency ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val callsign by (profileManager?.callsign ?: remember { kotlinx.coroutines.flow.MutableStateFlow("OPERATIVE") }).collectAsState()
    val terminalId by (profileManager?.terminalId ?: remember { kotlinx.coroutines.flow.MutableStateFlow("GS-000-ALPHA") }).collectAsState()
    val highScore by (profileManager?.highScore ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val totalRuns by (profileManager?.totalRuns ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val totalLines by (profileManager?.totalLinesCleared ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val maxCombo by (profileManager?.maxCombo ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val feverActivations by (profileManager?.feverActivations ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val blitzRunsCount by (profileManager?.blitzRunsCount ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val glitchSeedsCompleted by (profileManager?.glitchSeedsCompleted ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val clashWins by (profileManager?.clashWins ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0) }).collectAsState()
    val claimedAchievements by (profileManager?.claimedAchievementIds ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptySet()) }).collectAsState()

    val unlockedTitlesCount = remember(profileManager, claimedAchievements) {
        if (profileManager != null) CyberTitleRegistry.getUnlockedCount(profileManager) else 1
    }

    val dossierState = remember(callsign, terminalId, highScore, totalRuns, totalLines, maxCombo) {
        val totalXp = (totalRuns * 50L + highScore / 50L)
        val level = ((totalXp / 500L).toInt() + 1).coerceAtLeast(1)
        val xpInLevel = totalXp % 500L

        val clearance = when {
            level >= 5 -> OperativeClearance.OVERLORD
            level >= 4 -> OperativeClearance.VANGUARD
            level >= 3 -> OperativeClearance.SPECIALIST
            level >= 2 -> OperativeClearance.OPERATIVE
            else -> OperativeClearance.RECRUIT
        }

        val grade = when {
            highScore >= 50000 -> "S-TIER"
            highScore >= 25000 -> "A-TIER"
            highScore >= 10000 -> "B-TIER"
            totalRuns > 0 -> "C-TIER"
            else -> "UNRANKED"
        }

        OperativeDossierState(
            callsign = callsign,
            uidTag = terminalId,
            clearance = clearance,
            currentLevel = level,
            currentXp = xpInLevel,
            xpForNextLevel = 500L,
            lifetimeSorties = totalRuns,
            apexHighScore = highScore.toLong(),
            totalGridClears = totalLines,
            maxComboMultiplier = maxCombo,
            combatEfficiencyGrade = grade
        )
    }

    var selectedCategory by remember { mutableStateOf(DirectiveCategory.ALL) }

    val tieredDirectives = remember(
        totalRuns, highScore, totalLines, maxCombo, feverActivations,
        blitzRunsCount, glitchSeedsCompleted, dossierState.currentLevel,
        clashWins, unlockedTitlesCount
    ) {
        CareerCatalog.DIRECTIVES.map { directive ->
            val progress = when (directive.id) {
                "car_sorties" -> totalRuns
                "car_score" -> highScore
                "car_grid_clears" -> totalLines
                "car_combo" -> maxCombo
                "car_fever" -> feverActivations
                "car_blitz_runs" -> blitzRunsCount
                "car_glitch_runs" -> glitchSeedsCompleted
                "car_level" -> dossierState.currentLevel
                "car_clash_wins" -> clashWins
                "car_titles" -> unlockedTitlesCount
                else -> 0
            }
            directive.copy(currentProgress = progress)
        }
    }

    // Stagger Cascade Orchestrator
    var isLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        SfxManager.playSfx(SfxType.MODE_DRAWER_OPEN, volume = 0.65f, pitchRate = 1.15f)
        delay(30)
        isLoaded = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040711))
    ) {
        // Perspective Ambient Grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val lines = 16
            for (i in 0..lines) {
                val y = (h / lines) * i
                drawLine(
                    color = Color(0xFF00E5FF).copy(alpha = 0.025f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }
        }

        val topCutoutInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        val topStatusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val topSafeDrawingInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val safeTopInset = maxOf(topCutoutInset, topStatusInset, topSafeDrawingInset, 32.dp) + 8.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = safeTopInset + 6.dp)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
        ) {
            // ==================== 1. TOP TELEMETRY ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC0D1424))
                        .border(1.dp, Color(0xFF1E2D44), RoundedCornerShape(8.dp))
                        .clickable {
                            SfxManager.playSfx(SfxType.UI_BACK)
                            onBack()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "HUB",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "CAREER VAULT",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "PROGRESSIVE MILESTONES & TELEMETRY",
                        color = Color(0xFF00E5FF),
                        fontSize = 8.sp,
                        fontFamily = ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                StarVaultPill(
                    stars = stars,
                    onClick = {
                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                    }
                )
            }

            // ==================== 2. DOSSIER STREAM ====================
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                // Cascading ID Card
                item {
                    val cardOffset by animateFloatAsState(
                        targetValue = if (isLoaded) 0f else 40f,
                        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                        label = "cardOffset"
                    )
                    val cardAlpha by animateFloatAsState(
                        targetValue = if (isLoaded) 1f else 0f,
                        animationSpec = tween(400, easing = LinearOutSlowInEasing),
                        label = "cardAlpha"
                    )

                    CinematicOperativeCard(
                        state = dossierState,
                        modifier = Modifier.graphicsLayer {
                            translationY = cardOffset
                            alpha = cardAlpha
                        }
                    )
                }

                // Cascading Telemetry 2x2 Matrix
                item {
                    val teleOffset by animateFloatAsState(
                        targetValue = if (isLoaded) 0f else 50f,
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                        label = "teleOffset"
                    )
                    val teleAlpha by animateFloatAsState(
                        targetValue = if (isLoaded) 1f else 0f,
                        animationSpec = tween(450, delayMillis = 60, easing = LinearOutSlowInEasing),
                        label = "teleAlpha"
                    )

                    LiveCombatTelemetryMatrix(
                        state = dossierState,
                        modifier = Modifier.graphicsLayer {
                            translationY = teleOffset
                            alpha = teleAlpha
                        }
                    )
                }

                // Sliding Tactical Category Filter Dock
                item {
                    TacticalCategoryDock(
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategory = it }
                    )
                }

                val readyVaultClaims = buildList {
                    if (profileManager != null) {
                        for (directive in tieredDirectives) {
                            val claimedLevel = profileManager.getDirectiveClaimedTierLevel(directive.id, claimedAchievements)
                            for (tier in directive.tiers) {
                                if (tier.tierLevel > claimedLevel && directive.currentProgress >= tier.targetProgress) {
                                    add("${directive.id}_t${tier.tierLevel}" to tier.rewardStars)
                                }
                            }
                        }
                    }
                }
                if (readyVaultClaims.size >= 2) {
                    val totalReadyStars = readyVaultClaims.sumOf { it.second }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x26FFB300))
                                .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(10.dp))
                                .clickable {
                                    var claimedAny = false
                                    for ((achId, starReward) in readyVaultClaims) {
                                        if (profileManager?.claimAchievement(achId, starReward) == true) {
                                            claimedAny = true
                                        }
                                    }
                                    if (claimedAny) {
                                        SfxManager.playSfx(SfxType.LEVEL_COMPLETE)
                                        coroutineScope.launch {
                                            profileManager?.syncCurrentProfileToCloud()
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${readyVaultClaims.size} TIER REWARDS READY",
                                color = Color(0xFFFFD600),
                                fontSize = 10.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "CLAIM ALL (+$totalReadyStars ★)",
                                color = Color(0xFF040810),
                                fontSize = 10.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFFFB300))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Filtered Directives Stream with Cinematic Crossfade & Slide
                item {
                    AnimatedContent(
                        targetState = selectedCategory,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(220, easing = LinearOutSlowInEasing)) +
                                    slideInVertically(
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        initialOffsetY = { 18 }
                                    )).togetherWith(
                                fadeOut(animationSpec = tween(140, easing = FastOutLinearInEasing))
                            )
                        },
                        label = "directiveFilterTransition"
                    ) { currentCategory ->
                        val filtered = remember(currentCategory, tieredDirectives) {
                            tieredDirectives.filter {
                                currentCategory == DirectiveCategory.ALL || it.category == currentCategory
                            }
                        }

                        var lastTierClaimSfxMs by remember { mutableLongStateOf(0L) }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            filtered.forEach { directive ->
                                val claimedLevel = profileManager?.getDirectiveClaimedTierLevel(directive.id, claimedAchievements) ?: 0
                                val isAllComplete = directive.isAllTiersClaimed(claimedLevel)
                                val activeTier = directive.getActiveTier(claimedLevel)
                                val isCompleted = directive.currentProgress >= activeTier.targetProgress

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xDD090F1B))
                                        .border(
                                            1.dp,
                                            if (isAllComplete) Color(0xFF00FF66).copy(alpha = 0.5f) else if (isCompleted) Color(0xFFFFB300) else Color(0xFF182638),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(12.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = directive.title,
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontFamily = OrbitronFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(if (isAllComplete) Color(0x3300FF66) else Color(0x3300E5FF))
                                                        .border(0.5.dp, if (isAllComplete) Color(0xFF00FF66) else Color(0xFF00E5FF), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = if (isAllComplete) "TIER 4/4 ✓" else "TIER ${activeTier.tierLevel}/4",
                                                        color = if (isAllComplete) Color(0xFF00FF66) else Color(0xFF00E5FF),
                                                        fontSize = 8.sp,
                                                        fontFamily = OrbitronFontFamily,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            if (isAllComplete) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0x2200FF66))
                                                        .border(0.8.dp, Color(0xFF00FF66), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "CLAIMED ✓",
                                                        color = Color(0xFF00FF66),
                                                        fontSize = 9.sp,
                                                        fontFamily = OrbitronFontFamily,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else if (isCompleted) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFFFFB300))
                                                        .clickable {
                                                            val claimed = profileManager?.claimAchievement(
                                                                "${directive.id}_t${activeTier.tierLevel}",
                                                                activeTier.rewardStars
                                                            ) == true
                                                            if (claimed) {
                                                                val nowMs = System.currentTimeMillis()
                                                                if (nowMs - lastTierClaimSfxMs > 450L) {
                                                                    lastTierClaimSfxMs = nowMs
                                                                    SfxManager.playSfx(SfxType.LEVEL_COMPLETE)
                                                                } else {
                                                                    SfxManager.playSfx(SfxType.UI_CONFIRM, overridePitch = 1.15f)
                                                                }
                                                                coroutineScope.launch {
                                                                    profileManager?.syncCurrentProfileToCloud()
                                                                }
                                                            }
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "CLAIM TIER ${activeTier.tierLevel} (+${activeTier.rewardStars} ★)",
                                                        color = Color(0xFF040810),
                                                        fontSize = 9.5.sp,
                                                        fontFamily = OrbitronFontFamily,
                                                        fontWeight = FontWeight.Black
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = "+${activeTier.rewardStars} ★",
                                                    color = Color(0xFFFFB300),
                                                    fontSize = 10.sp,
                                                    fontFamily = OrbitronFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        Text(
                                            text = directive.description,
                                            color = Color(0xFF8FA3BF),
                                            fontSize = 10.sp,
                                            fontFamily = ChakraPetchFontFamily
                                        )

                                        // Progress Bar
                                        val activeTarget = if (isAllComplete) directive.tiers.last().targetProgress else activeTier.targetProgress
                                        val displayProgress = directive.currentProgress.coerceAtMost(activeTarget)
                                        val progressFraction = (displayProgress.toFloat() / activeTarget).coerceIn(0f, 1f)

                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(Color(0x66101B2B))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(progressFraction)
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(
                                                            Brush.horizontalGradient(
                                                                if (isAllComplete) listOf(Color(0xFF00FF66), Color(0xFF00C853))
                                                                else if (isCompleted) listOf(Color(0xFFFFB300), Color(0xFFFF8F00))
                                                                else listOf(Color(0xFF00E5FF), Color(0xFF0091EA))
                                                            )
                                                        )
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (isAllComplete) "ALL TIERS UNLOCKED" else "PROGRESS: $displayProgress / $activeTarget",
                                                    color = if (isAllComplete) Color(0xFF00FF66) else if (isCompleted) Color(0xFFFFB300) else Color(0xFF00E5FF),
                                                    fontSize = 8.5.sp,
                                                    fontFamily = OrbitronFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "${(progressFraction * 100).toInt()}%",
                                                    color = Color(0xFF8FA3BF),
                                                    fontSize = 8.5.sp,
                                                    fontFamily = OrbitronFontFamily
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
