package com.example.gridsurge.leaderboard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.gridsurge.R
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.game.blitz.WeeklyCycleManager
import com.example.gridsurge.game.clash.network.ClashProfileDto
import com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry
import com.example.gridsurge.leaderboard.model.GameModeType
import com.example.gridsurge.leaderboard.model.LeaderboardScopeFilter
import com.example.gridsurge.leaderboard.model.LeaderboardSyncState
import com.example.gridsurge.meta.PlayerProfileManager
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.friends.OperativeDossierDialog
import com.example.gridsurge.ui.modifiers.agslCyberBackdrop
import kotlinx.coroutines.launch
import java.util.Locale

private val NeonCyan = Color(0xFF00E5FF)
private val NeonGold = Color(0xFFFFD600)
private val NeonRed = Color(0xFFFF0055)
private val DarkVoidBackdrop = Color(0xFF03070E)
private val CardBackground = Color(0x66080E1A)
private val CardBorder = Color(0xFF1B2A42)

@Composable
fun CyberLeaderboardScreen(
    viewModel: LeaderboardViewModel,
    profileManager: PlayerProfileManager,
    onNavigateBack: () -> Unit = {},
    showBackButton: Boolean = true
) {
    val selectedMode by viewModel.selectedMode.collectAsState()
    val scopeFilter by viewModel.scopeFilter.collectAsState()
    val syncState by viewModel.syncState.collectAsState()

    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val friendsRepo = remember { FriendsRepository() }
    var inspectedProfile by remember { mutableStateOf<ClashProfileDto?>(null) }
    var friendUserIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val myClassicBest by profileManager.highScore.collectAsState()
    val myBlitzBest by profileManager.blitzHighScore.collectAsState()
    val myGlitchBest by profileManager.glitchBestScore.collectAsState()
    val myClashBest by profileManager.bestClashHighScore.collectAsState()

    val openDossier: (CloudLeaderboardEntry) -> Unit = { entry ->
        if (entry.userId.isNotBlank() && !entry.isCurrentUser && entry.callsign != "UNCLAIMED") {
            SfxManager.playSfx(SfxType.UI_CONFIRM)
            uiScope.launch {
                val overview = friendsRepo.fetchFriendsOverview(profileManager.accountUid).getOrNull()
                if (overview != null) {
                    friendUserIds = overview.friendUserIds
                    pendingIds = buildSet {
                        overview.incomingRequests.forEach { add(it.profile.userId) }
                        overview.outgoingRequests.forEach { add(it.profile.userId) }
                    }
                }
                val fetched = friendsRepo.fetchOperativeProfile(entry.userId).getOrNull()
                inspectedProfile = fetched ?: ClashProfileDto(
                    userId = entry.userId,
                    callsign = entry.callsign,
                    activeTitle = entry.title
                )
            }
        }
    }

    val currentWeekKey = remember { WeeklyCycleManager.getCurrentWeekKey() }
    var weeklyCountdownText by remember { mutableStateOf(WeeklyCycleManager.formatDurationDhm(WeeklyCycleManager.getMillisUntilWeeklyReset())) }

    LaunchedEffect(Unit) {
        WeeklyCycleManager.createWeeklyTickerFlow().collect { (_, formatted) ->
            weeklyCountdownText = formatted
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .agslCyberBackdrop(
                primaryColor = NeonCyan,
                secondaryColor = Color(0xFF7C4DFF)
            )
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showBackButton) {
                        Modifier
                            .displayCutoutPadding()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    } else {
                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    }
                )
        ) {
            // Header Bar (Standalone screen only)
            if (showBackButton) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(CardBackground, CyberChamferShape)
                            .border(1.dp, CardBorder, CyberChamferShape)
                            .clickable {
                                SfxManager.playBackAction()
                                onNavigateBack()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("< BACK", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "WEEKLY CYCLE // $currentWeekKey",
                            color = NeonCyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = "LEADERBOARD",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.sp
                        )
                    }

                    // Weekly Reset Countdown
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "PAYOUT IN",
                            color = Color(0xFF7E8B9B),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = weeklyCountdownText,
                            color = Color(0xFF00FF66),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Game Mode Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GameModeType.entries.forEach { mode ->
                    val isSelected = selectedMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (isSelected) Color(0x3300E5FF) else CardBackground, CyberChamferShape)
                            .border(1.dp, if (isSelected) NeonCyan else CardBorder, CyberChamferShape)
                            .clickable { viewModel.selectMode(mode) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.displayName,
                            color = if (isSelected) NeonCyan else Color(0xFF7E8B9B),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Scope Filter Tabs: GLOBAL | FRIENDS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LeaderboardScopeFilter.entries.forEach { scope ->
                    val isScopeSelected = scopeFilter == scope
                    val accent = if (scope == LeaderboardScopeFilter.FRIENDS) NeonGold else NeonCyan
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (isScopeSelected) accent.copy(alpha = 0.16f) else CardBackground, CyberChamferShape)
                            .border(1.dp, if (isScopeSelected) accent else CardBorder, CyberChamferShape)
                            .clickable { viewModel.selectScope(scope) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (scope == LeaderboardScopeFilter.FRIENDS) "SQUAD // FRIENDS" else "GLOBAL SECTOR",
                            color = if (isScopeSelected) accent else Color(0xFF7E8B9B),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Main List & Content State
            when (val state = syncState) {
                is LeaderboardSyncState.Loading -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = NeonCyan, strokeWidth = 3.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("SYNCHRONIZING REPLAY UPLINK...", color = Color(0xFF8FA3BF), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                is LeaderboardSyncState.Error -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("UPLINK INTERRUPTED", color = NeonRed, fontSize = 14.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(state.message, color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(14.dp))
                            CyberActionButton("RETRY UPLINK", NeonCyan, isPrimary = true) {
                                viewModel.loadLeaderboard(selectedMode)
                            }
                        }
                    }
                }

                is LeaderboardSyncState.Success -> {
                    val top3List = remember(state.topEntries) {
                        val list = state.topEntries.take(3).toMutableList()
                        val placeholders = listOf(
                            CloudLeaderboardEntry(rank = 1, callsign = "UNCLAIMED", score = 0L, title = "TOP RANK", verified = false),
                            CloudLeaderboardEntry(rank = 2, callsign = "UNCLAIMED", score = 0L, title = "TOP RANK", verified = false),
                            CloudLeaderboardEntry(rank = 3, callsign = "UNCLAIMED", score = 0L, title = "TOP RANK", verified = false)
                        )
                        for (i in list.size until 3) {
                            list.add(placeholders[i.coerceIn(0, 2)])
                        }
                        list
                    }

                    val remainingRows = remember(state.topEntries) {
                        state.topEntries.drop(3)
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        // Top 3 Podium (Always visible across all modes)
                        PodiumSection(top3 = top3List, onSelectEntry = openDossier)
                        Spacer(modifier = Modifier.height(10.dp))

                        // Scrollable Leaderboard Rows (Ranks 4..100)
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(CardBackground, CyberChamferShape)
                                .border(1.dp, CardBorder, CyberChamferShape)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (remainingRows.isEmpty()) {
                                item {
                                    val realEntriesCount = state.topEntries.count { it.score > 0L && it.callsign != "UNCLAIMED" }
                                    val nextRank = (realEntriesCount + 1).coerceAtMost(100)
                                    val promptRankText = String.format(Locale.US, "#%02d", nextRank)
                                    val promptCopy = when {
                                        scopeFilter == LeaderboardScopeFilter.FRIENDS && realEntriesCount == 0 ->
                                            "NO FRIENDS SCORED IN ${selectedMode.displayName} YET // ADD SQUAD ON HUB"
                                        scopeFilter == LeaderboardScopeFilter.FRIENDS ->
                                            "SQUAD PODIUM COMPLETE // INVITE MORE FRIENDS TO COMPETE"
                                        realEntriesCount < 3 ->
                                            "PODIUM SLOT $promptRankText OPEN IN ${selectedMode.displayName}"
                                        else ->
                                            "NO FURTHER RANKINGS // CLAIM RANK $promptRankText IN ${selectedMode.displayName}"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = promptCopy,
                                            color = Color(0xFF5C8599),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            } else {
                                items(remainingRows) { entry ->
                                    CloudLeaderboardRow(entry = entry, onClick = { openDossier(entry) })
                                }
                            }
                        }
                    }

                    // Sticky User Rank Pinned Footer
                    Spacer(modifier = Modifier.height(10.dp))
                    if (state.currentUserEntry != null) {
                        StickyUserFooter(
                            entry = state.currentUserEntry,
                            profileManager = profileManager,
                            selectedMode = selectedMode
                        )
                    } else {
                        StickyUnlinkedUserFooter(
                            profileManager = profileManager,
                            selectedMode = selectedMode
                        )
                    }
                }

                LeaderboardSyncState.Idle -> {}
            }
        }

        inspectedProfile?.let { targetProfile ->
            OperativeDossierDialog(
                profile = targetProfile,
                isFriend = targetProfile.userId in friendUserIds,
                isRequestPending = targetProfile.userId in pendingIds,
                myUserId = profileManager.accountUid,
                myClassicBest = myClassicBest.toLong(),
                myBlitzBest = myBlitzBest,
                myGlitchBest = myGlitchBest,
                myClashBest = myClashBest,
                onAddFriend = {
                    uiScope.launch {
                        friendsRepo.sendFriendRequest(profileManager.accountUid, targetProfile.userId)
                            .onSuccess {
                                pendingIds = pendingIds + targetProfile.userId
                                Toast.makeText(context, "✓ Request sent to ${targetProfile.callsign}!", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    context,
                                    FriendsRepository.sanitizeErrorMessage(err, "Sign in to add friends."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                    }
                },
                onDismiss = { inspectedProfile = null }
            )
        }
    }
}

@Composable
private fun PodiumSection(top3: List<CloudLeaderboardEntry>, onSelectEntry: (CloudLeaderboardEntry) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // #2 Diamond (Left)
        PodiumCard(
            entry = top3[1],
            titleTier = "DIAMOND",
            crestRes = R.drawable.ic_rank_crest_diamond,
            color = Color(0xFF00E5FF),
            onClick = { onSelectEntry(top3[1]) },
            modifier = Modifier.weight(1f).height(120.dp)
        )
        // #1 Apex Sovereign (Center, Taller)
        PodiumCard(
            entry = top3[0],
            titleTier = "APEX SOVEREIGN",
            crestRes = R.drawable.ic_rank_crest_apex_sovereign,
            color = Color(0xFF00FF66),
            onClick = { onSelectEntry(top3[0]) },
            modifier = Modifier.weight(1.05f).height(132.dp)
        )
        // #3 Platinum (Right)
        PodiumCard(
            entry = top3[2],
            titleTier = "PLATINUM",
            crestRes = R.drawable.ic_rank_crest_platinum,
            color = Color(0xFF00FFCC),
            onClick = { onSelectEntry(top3[2]) },
            modifier = Modifier.weight(1f).height(114.dp)
        )
    }
}

@Composable
private fun PodiumCard(
    entry: CloudLeaderboardEntry,
    titleTier: String,
    crestRes: Int,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color(0x66080E1A))),
                shape = CyberChamferShape
            )
            .border(1.5.dp, color.copy(alpha = 0.85f), CyberChamferShape)
            .clickable(enabled = entry.userId.isNotBlank() && !entry.isCurrentUser && entry.callsign != "UNCLAIMED") {
                onClick()
            }
            .padding(6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(46.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = crestRes),
                    contentDescription = "$titleTier Crest",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = entry.callsign,
                    color = if (entry.callsign == "UNCLAIMED") Color(0xFF5C8599) else Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Text(
                    text = titleTier,
                    color = color,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.5.sp
                )
            }
            Text(
                text = if (entry.score == 0L) "-- PTS" else String.format(Locale.US, "%,d", entry.score),
                color = if (entry.score == 0L) color.copy(alpha = 0.5f) else color,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun CloudLeaderboardRow(entry: CloudLeaderboardEntry, onClick: () -> Unit) {
    val rowBg = if (entry.isCurrentUser) Color(0x3300E5FF) else Color(0x1A0F172A)
    val rowBorder = if (entry.isCurrentUser) NeonCyan else Color.Transparent

    val (tierCrestRes, rankColor) = when (entry.rank) {
        1 -> Pair(R.drawable.ic_rank_crest_apex_sovereign, Color(0xFF00FF66))
        2 -> Pair(R.drawable.ic_rank_crest_diamond, Color(0xFF00E5FF))
        3 -> Pair(R.drawable.ic_rank_crest_platinum, Color(0xFF00FFCC))
        4 -> Pair(R.drawable.ic_rank_crest_gold, Color(0xFFFFD600))
        5 -> Pair(R.drawable.ic_rank_crest_silver, Color(0xFFC0C0C0))
        6 -> Pair(R.drawable.ic_rank_crest_bronze, Color(0xFFFF8A65))
        else -> Pair(null, Color(0xFF7E8B9B))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg, CyberChamferShape)
            .border(1.dp, rowBorder, CyberChamferShape)
            .clickable(enabled = entry.userId.isNotBlank() && !entry.isCurrentUser) { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = String.format(Locale.US, "#%02d", entry.rank),
                color = rankColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )

            if (tierCrestRes != null) {
                Image(
                    painter = painterResource(id = tierCrestRes),
                    contentDescription = "Rank #${entry.rank} Tier Crest",
                    modifier = Modifier.size(18.dp),
                    contentScale = ContentScale.Fit
                )
            } else if (entry.badgeResId != 0) {
                Image(
                    painter = painterResource(id = entry.badgeResId),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    contentScale = ContentScale.Fit
                )
            }

            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = entry.callsign,
                        color = if (entry.isCurrentUser) NeonCyan else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (entry.isCurrentUser) FontWeight.Black else FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    if (entry.verified) {
                        Text("✓", color = Color(0xFF00FF66), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (entry.title.isNotEmpty()) {
                    Text(
                        text = entry.title,
                        color = Color(0xFF5C8599),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Text(
            text = String.format(Locale.US, "%,d", entry.score),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun StickyUserFooter(
    entry: CloudLeaderboardEntry,
    profileManager: PlayerProfileManager,
    selectedMode: GameModeType
) {
    val projectedPayoutText = when {
        entry.rank <= 0 || entry.score <= 0L -> "WEEKLY RANKED CYCLE // AUTO-PAYOUT AT RESET"
        entry.rank == 1 -> "PROJECTED PAYOUT: 500 ★ + APEX SOVEREIGN"
        entry.rank <= 5 -> "PROJECTED PAYOUT: 300 ★ + PLATINUM VANGUARD"
        entry.rank <= 20 -> "PROJECTED PAYOUT: 150 ★ + DIAMOND SENTINEL"
        else -> "WEEKLY RANKED CYCLE // AUTO-PAYOUT AT RESET"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.horizontalGradient(listOf(Color(0x3300E5FF), Color(0x1A080D1A))),
                shape = CyberChamferShape
            )
            .border(1.5.dp, NeonCyan, CyberChamferShape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (entry.badgeResId != 0) {
                    Image(
                        painter = painterResource(id = entry.badgeResId),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Column {
                    Text("YOUR GLOBAL STANDING", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(entry.callsign, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                        if (entry.title.isNotEmpty()) {
                            Text("[${entry.title}]", color = Color(0xFF5C8599), fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                    Text(
                        text = projectedPayoutText,
                        color = Color(0xFF00FF66),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text("RANK #${entry.rank}", color = NeonGold, fontSize = 14.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
                Text("${String.format(Locale.US, "%,d", entry.score)} PTS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("PAYOUT AT RESET", color = Color(0xFF8FA3BF), fontSize = 7.5.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun StickyUnlinkedUserFooter(
    profileManager: PlayerProfileManager,
    selectedMode: GameModeType
) {
    val isLinked = profileManager.isAccountLinked

    val statusText = if (!isLinked) {
        "UNLINKED OPERATIVE // LINK GOOGLE ACCOUNT TO LOG CLOUD LEADERBOARD RANKS"
    } else {
        "WEEKLY RANKED CYCLE // DEPLOY RUN IN ${selectedMode.displayName} TO CLAIM RANK"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.horizontalGradient(listOf(Color(0x2200E5FF), Color(0x1A080D1A))),
                shape = CyberChamferShape
            )
            .border(1.dp, if (!isLinked) Color(0xFFFF9100) else NeonCyan, CyberChamferShape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (!isLinked) "AUTHENTICATION REQUIRED" else "NO WEEKLY SCORE LOGGED",
                    color = if (!isLinked) Color(0xFFFF9100) else NeonCyan,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = statusText,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
