package com.example.gridsurge.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.res.painterResource
import com.example.gridsurge.ui.components.CrispRankCrestImage
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gridsurge.R
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.leaderboard.data.LeaderboardRepository
import com.example.gridsurge.leaderboard.ui.CyberLeaderboardScreen
import com.example.gridsurge.leaderboard.ui.LeaderboardViewModel
import com.example.gridsurge.meta.CyberTitleRegistry
import com.example.gridsurge.meta.CyberTitleSpec
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.meta.TitleRarity
import com.example.gridsurge.ui.clash.components.OperatorCardData
import com.example.gridsurge.ui.clash.components.OperatorFeatBadge
import com.example.gridsurge.ui.clash.components.TacticalOperatorCard
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import kotlin.random.Random

private enum class PrestigeTab {
    TITLES, LADDER, MODE_LEADERBOARDS
}

private enum class TitleFilter(val displayName: String) {
    ALL("ALL TITLES"),
    UNLOCKED("UNLOCKED"),
    PVP_CLASH("PVP / CLASH"),
    ACCOLADE_SLOTS("3-SLOT ACCOLADES"),
    LEGENDARY("LEGENDARY"),
    MYTHIC("MYTHIC")
}

private data class RankedDivisionSpec(
    val name: String,
    val minMmr: Int,
    val maxMmr: Int?,
    val crestResId: Int,
    val color: Color
)

private val RANKED_DIVISIONS = listOf(
    RankedDivisionSpec("APEX SOVEREIGN", 2300, null, R.drawable.ic_rank_crest_apex_sovereign, Color(0xFF00FF66)),
    RankedDivisionSpec("DIAMOND", 2000, 2299, R.drawable.ic_rank_crest_diamond, Color(0xFFFF9100)),
    RankedDivisionSpec("PLATINUM", 1700, 1999, R.drawable.ic_rank_crest_platinum, Color(0xFF00E5FF)),
    RankedDivisionSpec("GOLD", 1400, 1699, R.drawable.ic_rank_crest_gold, Color(0xFFFFD600)),
    RankedDivisionSpec("SILVER", 1100, 1399, R.drawable.ic_rank_crest_silver, Color(0xFFC0C0C0)),
    RankedDivisionSpec("BRONZE", 500, 1099, R.drawable.ic_rank_crest_bronze, Color(0xFFCD7F32))
)

private fun getAvatarResId(key: String): Int {
    return when (key) {
        "avatar_asian_male" -> R.drawable.avatar_asian_male
        "avatar_asian_female" -> R.drawable.avatar_asian_female
        "avatar_black_male" -> R.drawable.avatar_black_male
        "avatar_black_female" -> R.drawable.avatar_black_female
        "avatar_caucasian_female" -> R.drawable.avatar_caucasian_female
        "avatar_latino_male" -> R.drawable.avatar_latino_male
        "avatar_latina_female" -> R.drawable.avatar_latina_female
        "avatar_middle_eastern_male" -> R.drawable.avatar_middle_eastern_male
        "avatar_middle_eastern_female" -> R.drawable.avatar_middle_eastern_female
        else -> R.drawable.avatar_caucasian_male
    }
}

@Composable
fun OperatorPrestigeScreen(
    profileManager: PlayerProfileManager,
    onNavigateBack: () -> Unit
) {
    BackHandler {
        SfxManager.playSfx(SfxType.UI_CANCEL)
        onNavigateBack()
    }

    LaunchedEffect(Unit) {
        CyberTitleRegistry.syncUnlockedTitles(profileManager)
    }

    val activeTitleName by profileManager.activeTitle.collectAsState()
    val callsign by profileManager.callsign.collectAsState()
    val mmr by profileManager.ratingPoints.collectAsState()
    val clashWins by profileManager.clashWins.collectAsState()
    val clashLosses by profileManager.clashLosses.collectAsState()
    val winStreak by profileManager.clashWinStreak.collectAsState()
    val bestWinStreak by profileManager.bestClashWinStreak.collectAsState()
    val totalRuns by profileManager.totalRuns.collectAsState()
    val avatarKey by profileManager.avatarKey.collectAsState()

    var selectedTab by remember { mutableStateOf(PrestigeTab.TITLES) }
    var selectedFilter by remember { mutableStateOf(TitleFilter.ALL) }

    val initialTitle = remember(activeTitleName) {
        CyberTitleRegistry.getTitleByName(activeTitleName) ?: CyberTitleRegistry.GRID_INITIATE
    }
    var previewedTitle by remember { mutableStateOf(initialTitle) }

    val topGlowColor by animateColorAsState(
        targetValue = previewedTitle.rarity.color,
        animationSpec = tween(durationMillis = 500),
        label = "TopGlowColor"
    )

    val topCutoutInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topStatusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topSafeDrawingInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val safeTopInset = maxOf(topCutoutInset, topStatusInset, topSafeDrawingInset, 32.dp) + 10.dp

    val rankInfo = remember(mmr) { ClashRankCalculator.getRankInfo(mmr) }
    val winLossText = remember(clashWins, clashLosses) {
        ClashRankCalculator.formatWinLossRecord(clashWins, clashLosses)
    }

    val unlockedBadgesSet by profileManager.unlockedBadgeIds.collectAsState()
    val equippedBadgeIdsList by profileManager.equippedBadgeIds.collectAsState()

    val equippedBadges = remember(unlockedBadgesSet, equippedBadgeIdsList) {
        profileManager.getEquippedFeatBadges().mapNotNull { OperatorFeatBadge.fromId(it) }
    }

    val operatorCardData = remember(callsign, totalRuns, rankInfo, mmr, winLossText, equippedBadges, avatarKey, previewedTitle, winStreak) {
        OperatorCardData(
            callsign = callsign,
            level = (totalRuns / 5) + 1,
            tierTitle = rankInfo.tierTitle,
            mmr = mmr,
            winLossRatio = winLossText,
            equippedBadges = equippedBadges,
            isLocalPlayer = true,
            avatarResId = getAvatarResId(avatarKey),
            rankCrestResId = rankInfo.badgeCrestResId,
            activeTitle = previewedTitle.name,
            winStreak = winStreak
        )
    }

    val unlockedCount = remember(profileManager) {
        CyberTitleRegistry.getUnlockedCount(profileManager)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040711))
    ) {
        // 1. Living Holographic Backdrop Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Top radial glow tinted to selected Title rarity color
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        topGlowColor.copy(alpha = 0.22f),
                        topGlowColor.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = Offset(w / 2f, h * 0.15f),
                    radius = w * 0.85f
                ),
                center = Offset(w / 2f, h * 0.15f),
                radius = w * 0.85f
            )

            // Holographic perspective grid lines
            val gridLines = 14
            for (i in 0..gridLines) {
                val y = (h / gridLines) * i
                drawLine(
                    color = topGlowColor.copy(alpha = 0.04f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }
            val verticalLines = 8
            for (i in 0..verticalLines) {
                val x = (w / verticalLines) * i
                drawLine(
                    color = topGlowColor.copy(alpha = 0.03f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
            }
        }

        // Ambient Floating Cyber Motes
        AmbientPrestigeMotes(glowColor = topGlowColor)

        // Vignette Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x9905070E), Color(0x3305070E), Color(0xF205070E))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = safeTopInset)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ==================== COMMAND HEADER ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back Button
                Surface(
                    shape = CutCornerShape(4.dp),
                    color = Color(0xCC0D1424),
                    border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.6f)),
                    modifier = Modifier.clickable {
                        SfxManager.playSfx(SfxType.UI_CANCEL)
                        onNavigateBack()
                    }
                ) {
                    Text(
                        text = "< BACK",
                        color = Color(0xFF00E5FF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OrbitronFontFamily,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                // Title Header
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "OPERATOR PRESTIGE",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = OrbitronFontFamily,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "TITLES & RANKED LADDER",
                        color = Color(0xFF00E5FF).copy(alpha = 0.8f),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Unlocked Badge
                Surface(
                    shape = CutCornerShape(4.dp),
                    color = Color(0xCC091220),
                    border = BorderStroke(1.dp, topGlowColor.copy(alpha = 0.7f))
                ) {
                    Text(
                        text = "$unlockedCount/${CyberTitleRegistry.titles.size}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OrbitronFontFamily,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // ==================== STICKY CALLING CARD PREVIEW ====================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                TacticalOperatorCard(data = operatorCardData)

                // Holographic Foil Sheen for LEGENDARY and MYTHIC titles
                if (previewedTitle.rarity == TitleRarity.LEGENDARY || previewedTitle.rarity == TitleRarity.MYTHIC) {
                    val infiniteTransition = rememberInfiniteTransition(label = "HoloFoil")
                    val sheenOffset by infiniteTransition.animateFloat(
                        initialValue = -300f,
                        targetValue = 900f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 2600, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "SheenOffset"
                    )

                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp))
                    ) {
                        val foilColors = listOf(
                            Color.Transparent,
                            previewedTitle.rarity.color.copy(alpha = 0.12f),
                            Color(0xFF00E5FF).copy(alpha = 0.22f),
                            Color(0xFFE040FB).copy(alpha = 0.22f),
                            Color(0xFFFFD600).copy(alpha = 0.18f),
                            previewedTitle.rarity.color.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = foilColors,
                                start = Offset(sheenOffset, 0f),
                                end = Offset(sheenOffset + 350f, size.height)
                            ),
                            blendMode = BlendMode.Screen
                        )
                    }
                }
            }

            // ==================== ACTION BAR ====================
            ActionBarSection(
                previewedTitle = previewedTitle,
                activeTitleName = activeTitleName,
                profileManager = profileManager,
                onEquip = { titleToEquip ->
                    profileManager.saveCyberProfile(title = titleToEquip.name)
                    profileManager.setActiveTitle(titleToEquip.name)
                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // ==================== TAB NAVIGATION BAR ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrestigeTabButton(
                    label = "TITLES",
                    isSelected = selectedTab == PrestigeTab.TITLES,
                    accentColor = Color(0xFF00E5FF),
                    onClick = {
                        SfxManager.playSfx(SfxType.UI_CLICK)
                        selectedTab = PrestigeTab.TITLES
                    },
                    modifier = Modifier.weight(1f)
                )

                PrestigeTabButton(
                    label = "MMR LADDER",
                    isSelected = selectedTab == PrestigeTab.LADDER,
                    accentColor = Color(0xFFFF9100),
                    onClick = {
                        SfxManager.playSfx(SfxType.UI_CLICK)
                        selectedTab = PrestigeTab.LADDER
                    },
                    modifier = Modifier.weight(1f)
                )

                PrestigeTabButton(
                    label = "MODE RANKS",
                    isSelected = selectedTab == PrestigeTab.MODE_LEADERBOARDS,
                    accentColor = Color(0xFF00FF66),
                    onClick = {
                        SfxManager.playSfx(SfxType.UI_CLICK)
                        selectedTab = PrestigeTab.MODE_LEADERBOARDS
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ==================== TAB CONTENT ====================
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    PrestigeTab.TITLES -> TitlesTabContent(
                        profileManager = profileManager,
                        selectedFilter = selectedFilter,
                        onFilterSelected = { selectedFilter = it },
                        previewedTitle = previewedTitle,
                        activeTitleName = activeTitleName,
                        onSelectTitle = { title ->
                            SfxManager.playSfx(SfxType.UI_CLICK)
                            previewedTitle = title
                        }
                    )
                    PrestigeTab.LADDER -> RankedLadderTabContent(
                        playerMmr = mmr,
                        clashWins = clashWins,
                        clashLosses = clashLosses,
                        bestWinStreak = bestWinStreak
                    )
                    PrestigeTab.MODE_LEADERBOARDS -> {
                        val leaderboardRepository = remember { LeaderboardRepository() }
                        val leaderboardVm: LeaderboardViewModel = viewModel(
                            factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                                    return LeaderboardViewModel(leaderboardRepository, profileManager, profileManager.accountUid) as T
                                }
                            }
                        )
                        CyberLeaderboardScreen(
                            viewModel = leaderboardVm,
                            profileManager = profileManager,
                            onNavigateBack = { selectedTab = PrestigeTab.TITLES },
                            showBackButton = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionBarSection(
    previewedTitle: CyberTitleSpec,
    activeTitleName: String,
    profileManager: PlayerProfileManager,
    onEquip: (CyberTitleSpec) -> Unit
) {
    val isEquipped = previewedTitle.name.equals(activeTitleName, ignoreCase = true)
    val isUnlocked = previewedTitle.isUnlocked(profileManager)
    val progress = previewedTitle.computeProgress(profileManager)
    val target = previewedTitle.targetProgress

    Surface(
        shape = CutCornerShape(6.dp),
        color = Color(0xF5080E1A),
        border = BorderStroke(1.dp, previewedTitle.rarity.color.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Title Identity Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(previewedTitle.rarity.color)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = previewedTitle.name,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OrbitronFontFamily
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CutCornerShape(2.dp),
                        color = previewedTitle.rarity.color.copy(alpha = 0.15f),
                        border = BorderStroke(0.5.dp, previewedTitle.rarity.color)
                    ) {
                        Text(
                            text = previewedTitle.rarity.displayName,
                            color = previewedTitle.rarity.color,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }

                // Equip / Status Action Button
                if (isEquipped) {
                    Surface(
                        shape = CutCornerShape(4.dp),
                        color = Color(0x3300FF66),
                        border = BorderStroke(1.dp, Color(0xFF00FF66))
                    ) {
                        Text(
                            text = "✓ EQUIPPED",
                            color = Color(0xFF00FF66),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = OrbitronFontFamily,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                } else if (isUnlocked) {
                    Surface(
                        shape = CutCornerShape(4.dp),
                        color = previewedTitle.rarity.color.copy(alpha = 0.25f),
                        border = BorderStroke(1.5.dp, previewedTitle.rarity.color),
                        modifier = Modifier.clickable { onEquip(previewedTitle) }
                    ) {
                        Text(
                            text = "⚡ EQUIP TITLE",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = OrbitronFontFamily,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = CutCornerShape(4.dp),
                        color = Color(0x33202838),
                        border = BorderStroke(1.dp, Color(0x44FFFFFF))
                    ) {
                        Text(
                            text = "🔒 LOCKED",
                            color = Color.Gray,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OrbitronFontFamily,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Directive & Progress Information
            Text(
                text = previewedTitle.directive,
                color = Color.LightGray,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!isUnlocked) {
                Spacer(modifier = Modifier.height(6.dp))
                val progressFraction = (progress.toFloat() / target).coerceIn(0f, 1f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0x55101A2B))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            previewedTitle.rarity.color.copy(alpha = 0.6f),
                                            previewedTitle.rarity.color
                                        )
                                    )
                                )
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${progress.coerceAtMost(target)} / $target",
                        color = previewedTitle.rarity.color,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun PrestigeTabButton(
    label: String,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CutCornerShape(6.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.2f) else Color(0x66080E18),
        border = BorderStroke(
            1.dp,
            if (isSelected) accentColor else Color(0x33FFFFFF)
        ),
        modifier = modifier.clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp)
        ) {
            Text(
                text = label,
                color = if (isSelected) Color.White else Color.Gray,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OrbitronFontFamily,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TitlesTabContent(
    profileManager: PlayerProfileManager,
    selectedFilter: TitleFilter,
    onFilterSelected: (TitleFilter) -> Unit,
    previewedTitle: CyberTitleSpec,
    activeTitleName: String,
    onSelectTitle: (CyberTitleSpec) -> Unit
) {
    val allTitles = CyberTitleRegistry.titles
    val pvpTitleIds = remember {
        setOf(
            "CIRCUIT_RUNNER", "ARENA_CHALLENGER", "FIRST_BLOOD", "VANGUARD_STRIKER",
            "DUELIST", "STREAK_RUNNER", "GOLDEN_GUARDIAN", "RIVAL_BREAKER",
            "BLITZ_VETERAN", "PLATINUM_VANGUARD", "UNSTOPPABLE_FORCE", "BLITZ_WARLORD",
            "DIAMOND_SENTINEL", "APEX_SOVEREIGN", "THE_UNTOUCHABLE"
        )
    }

    val filteredTitles = remember(selectedFilter, profileManager, allTitles) {
        when (selectedFilter) {
            TitleFilter.ALL -> allTitles
            TitleFilter.UNLOCKED -> allTitles.filter { it.isUnlocked(profileManager) }
            TitleFilter.PVP_CLASH -> allTitles.filter { it.id in pvpTitleIds }
            TitleFilter.LEGENDARY -> allTitles.filter { it.rarity == TitleRarity.LEGENDARY }
            TitleFilter.MYTHIC -> allTitles.filter { it.rarity == TitleRarity.MYTHIC }
            TitleFilter.ACCOLADE_SLOTS -> emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Filter Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TitleFilter.entries.forEach { filter ->
                val isSelected = filter == selectedFilter
                Surface(
                    shape = CutCornerShape(4.dp),
                    color = if (isSelected) Color(0xFF00E5FF).copy(alpha = 0.25f) else Color(0x33080E18),
                    border = BorderStroke(
                        0.8.dp,
                        if (isSelected) Color(0xFF00E5FF) else Color(0x22FFFFFF)
                    ),
                    modifier = Modifier.clickable { onFilterSelected(filter) }
                ) {
                    Text(
                        text = filter.displayName,
                        color = if (isSelected) Color.White else Color.Gray,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OrbitronFontFamily,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (selectedFilter == TitleFilter.ACCOLADE_SLOTS) {
            AccoladeSlotsManagerSection(profileManager = profileManager)
        } else {
            // 2-Column Grid of Titles
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredTitles) { title ->
                    val isUnlocked = title.isUnlocked(profileManager)
                    val isEquipped = title.name.equals(activeTitleName, ignoreCase = true)
                    val isPreviewed = title.id == previewedTitle.id
                    val progress = title.computeProgress(profileManager)

                    TitleCardItem(
                        title = title,
                        isUnlocked = isUnlocked,
                        isEquipped = isEquipped,
                        isPreviewed = isPreviewed,
                        progress = progress,
                        onClick = { onSelectTitle(title) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AccoladeSlotsManagerSection(
    profileManager: PlayerProfileManager
) {
    val unlockedSet by profileManager.unlockedBadgeIds.collectAsState()
    val equippedList by profileManager.equippedBadgeIds.collectAsState()
    val equippedBadges = remember(unlockedSet, equippedList) {
        profileManager.getEquippedFeatBadges()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 3-Slot Visual Header
        Surface(
            shape = CutCornerShape(6.dp),
            color = Color(0xCC0D1424),
            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "3-SLOT ACCOLADE SELECTION (${equippedBadges.size}/3 EQUIPPED)",
                    color = Color(0xFF00E5FF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OrbitronFontFamily
                )
                Text(
                    text = "Tap unlocked accolades below to assign or replace slots on your VS Calling Card.",
                    color = Color(0xFF8FA3BF),
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (i in 0..2) {
                        val slotBadgeId = equippedBadges.getOrNull(i)
                        val slotBadge = slotBadgeId?.let { OperatorFeatBadge.fromId(it) }
                        Surface(
                            shape = CutCornerShape(4.dp),
                            color = if (slotBadge != null) slotBadge.badgeColor.copy(alpha = 0.15f) else Color(0x33000000),
                            border = BorderStroke(1.dp, slotBadge?.badgeColor ?: Color(0x33FFFFFF)),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(2.dp)) {
                                if (slotBadge != null) {
                                    Text(
                                        text = "SLOT ${i + 1}: ${slotBadge.title.uppercase()}",
                                        color = slotBadge.badgeColor,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = "SLOT ${i + 1}: UNASSIGNED",
                                        color = Color(0xFF4A5D78),
                                        fontSize = 8.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // All 12 Operator Badges Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(OperatorFeatBadge.entries) { badge ->
                val isUnlocked = unlockedSet.contains(badge.badgeId.uppercase())
                val equippedIndex = equippedBadges.indexOf(badge.badgeId.uppercase())
                val isEquipped = equippedIndex != -1

                Surface(
                    shape = CutCornerShape(6.dp),
                    color = when {
                        isEquipped -> badge.badgeColor.copy(alpha = 0.2f)
                        isUnlocked -> Color(0x440B1320)
                        else -> Color(0x22050810)
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            isEquipped -> badge.badgeColor
                            isUnlocked -> badge.badgeColor.copy(alpha = 0.5f)
                            else -> Color(0x22FFFFFF)
                        }
                    ),
                    modifier = Modifier.clickable(enabled = isUnlocked) {
                        SfxManager.playSfx(SfxType.UI_CONFIRM)
                        profileManager.toggleEquipBadge(badge.badgeId)
                    }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = badge.title.uppercase(),
                                color = if (isUnlocked) Color.White else Color.Gray,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OrbitronFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isEquipped) {
                                Surface(
                                    shape = CutCornerShape(2.dp),
                                    color = badge.badgeColor,
                                    modifier = Modifier.padding(start = 4.dp)
                                ) {
                                    Text(
                                        text = "SLOT ${equippedIndex + 1}",
                                        color = Color.Black,
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = badge.description,
                            color = if (isUnlocked) Color(0xFF8FA3BF) else Color(0xFF4A5D78),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        if (isEquipped) {
                            Text("✓ EQUIPPED (TAP TO REMOVE)", color = Color(0xFF00FF66), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        } else if (isUnlocked) {
                            Text("+ TAP TO ASSIGN SLOT", color = badge.badgeColor, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        } else {
                            Text("🔒 LOCKED REQUIREMENT", color = Color(0xFFFF5252), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleCardItem(
    title: CyberTitleSpec,
    isUnlocked: Boolean,
    isEquipped: Boolean,
    isPreviewed: Boolean,
    progress: Int,
    onClick: () -> Unit
) {
    val borderColor = when {
        isPreviewed -> title.rarity.color
        isEquipped -> Color(0xFF00FF66)
        isUnlocked -> title.rarity.color.copy(alpha = 0.5f)
        else -> Color(0x33FFFFFF)
    }

    val backgroundColor = when {
        isPreviewed -> title.rarity.color.copy(alpha = 0.15f)
        isUnlocked -> Color(0xF50A101C)
        else -> Color(0xF5060A12)
    }

    Surface(
        shape = CutCornerShape(6.dp),
        color = backgroundColor,
        border = BorderStroke(if (isPreviewed) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            // Rarity Tag & Status Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CutCornerShape(2.dp),
                    color = title.rarity.color.copy(alpha = 0.2f),
                    border = BorderStroke(0.5.dp, title.rarity.color)
                ) {
                    Text(
                        text = title.rarity.displayName,
                        color = title.rarity.color,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }

                Text(
                    text = when {
                        isEquipped -> "✓ EQUIPPED"
                        isUnlocked -> "⚡ UNLOCKED"
                        else -> "🔒 LOCKED"
                    },
                    color = when {
                        isEquipped -> Color(0xFF00FF66)
                        isUnlocked -> title.rarity.color
                        else -> Color.Gray
                    },
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Title Name
            Text(
                text = title.name,
                color = if (isUnlocked) Color.White else Color.Gray,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OrbitronFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Description / Directive Shortened
            Text(
                text = title.description,
                color = Color.LightGray.copy(alpha = 0.7f),
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 11.sp
            )

            // Progress bar if locked
            if (!isUnlocked) {
                Spacer(modifier = Modifier.height(6.dp))
                val fraction = (progress.toFloat() / title.targetProgress).coerceIn(0f, 1f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0x44000000))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction)
                                .background(title.rarity.color.copy(alpha = 0.8f))
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${progress.coerceAtMost(title.targetProgress)}/${title.targetProgress}",
                        color = Color.Gray,
                        fontSize = 7.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun RankedLadderTabContent(
    playerMmr: Int,
    clashWins: Int,
    clashLosses: Int,
    bestWinStreak: Int
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Summary Header Card
        item {
            Surface(
                shape = CutCornerShape(8.dp),
                color = Color(0xF508101E),
                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "COMPETITIVE STATUS",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OrbitronFontFamily
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$playerMmr MMR",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = OrbitronFontFamily
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "RECORD: ${clashWins}W - ${clashLosses}L",
                            color = Color.LightGray,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "BEST STREAK: 🔥 $bestWinStreak",
                            color = Color(0xFFFF9100),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Division Cards
        items(RANKED_DIVISIONS) { div ->
            val isActive = playerMmr >= div.minMmr && (div.maxMmr == null || playerMmr <= div.maxMmr)
            val isNextDivision = !isActive && playerMmr < div.minMmr && (RANKED_DIVISIONS.findLast { playerMmr < it.minMmr } == div)

            RankedDivisionCardItem(
                division = div,
                isActive = isActive,
                isNextDivision = isNextDivision,
                playerMmr = playerMmr
            )
        }
    }
}

@Composable
private fun RankedDivisionCardItem(
    division: RankedDivisionSpec,
    isActive: Boolean,
    isNextDivision: Boolean,
    playerMmr: Int
) {
    val infiniteTransition = rememberInfiniteTransition(label = "BeaconPulse")
    val beaconAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "BeaconAlpha"
    )

    Surface(
        shape = CutCornerShape(8.dp),
        color = if (isActive) division.color.copy(alpha = 0.12f) else Color(0xF5060A12),
        border = BorderStroke(
            if (isActive) 1.5.dp else 1.dp,
            if (isActive) division.color else Color(0x22FFFFFF)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Crest Graphic
            CrispRankCrestImage(
                resId = division.crestResId,
                contentDescription = division.name,
                modifier = Modifier.size(42.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Division Information
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = division.name,
                        color = if (isActive) Color.White else Color.Gray,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OrbitronFontFamily
                    )
                    if (isActive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(division.color.copy(alpha = 0.25f * beaconAlpha))
                                .border(0.5.dp, division.color.copy(alpha = beaconAlpha), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "⚡ ACTIVE",
                                color = division.color,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = OrbitronFontFamily
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                val rangeText = if (division.maxMmr != null) {
                    "${division.minMmr} - ${division.maxMmr} MMR"
                } else {
                    "${division.minMmr}+ MMR"
                }

                Text(
                    text = rangeText,
                    color = division.color.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )

                if (isNextDivision) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val neededRp = division.minMmr - playerMmr
                    Text(
                        text = "PROMOTION: $neededRp RP NEEDED",
                        color = Color(0xFFFFD600),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun AmbientPrestigeMotes(glowColor: Color) {
    val particles = remember {
        List(18) {
            PrestigeParticle(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                speed = Random.nextFloat() * 0.001f + 0.0003f,
                radius = Random.nextFloat() * 2.5f + 1f,
                alpha = Random.nextFloat() * 0.4f + 0.1f
            )
        }
    }

    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { frameTimeNanos ->
                tick = frameTimeNanos
                particles.forEach { p ->
                    p.y -= p.speed
                    if (p.y < 0f) p.y = 1f
                }
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Suppress tick unused warning while updating canvas frame
        if (tick != 0L) {
            particles.forEach { p ->
                drawCircle(
                    color = glowColor.copy(alpha = p.alpha),
                    radius = p.radius,
                    center = Offset(p.x * w, p.y * h)
                )
            }
        }
    }
}

private class PrestigeParticle(
    var x: Float,
    var y: Float,
    val speed: Float,
    val radius: Float,
    val alpha: Float
)
