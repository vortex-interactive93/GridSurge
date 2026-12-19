package com.example.gridsurge.features.adventure.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.features.adventure.data.AdventureSectorRegistry
import com.example.gridsurge.features.adventure.data.RelicCatalog
import com.example.gridsurge.features.adventure.engine.NeuralAugmentDraftManager
import com.example.gridsurge.features.adventure.model.*
import com.example.gridsurge.features.adventure.ui.dialogs.*
import com.example.gridsurge.features.adventure.ui.dialogs.NeuralAugmentDraftDialog
import com.example.gridsurge.game.campaign.model.*
import com.example.gridsurge.ui.CyberActionButton
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.campaign.dialogs.TacticalStageBriefingDialog
import java.util.Locale

@Composable
fun SectorMapScreen(
    currentSector: SectorSpec,
    allSectors: List<SectorSpec>,
    progressMap: Map<Int, LevelProgressRecord>,
    totalStarsCollected: Int,
    claimedRelicReward: RelicSpec?,
    isRelicClaimed: Boolean,
    equippedRelicName: String = "NONE",
    activeAugmentIds: Set<String> = emptySet(),
    slot1AugmentId: String? = null,
    slot2AugmentId: String? = null,
    onLevelSelected: (LevelNodeSpec) -> Unit,
    onClaimRelic: (RelicSpec) -> Unit,
    onSectorChanged: (Int) -> Unit,
    onDismissReward: () -> Unit,
    onEquipRelic: (String) -> Unit,
    onNavigateBack: () -> Unit,
    onResetSectorRun: (() -> Unit)? = null,
    showMatrixOnArrival: Boolean = false,
    isNoAdsPurchased: Boolean = false,
    onWatchAdForAugmentSlot: ((onRewardEarned: () -> Unit) -> Unit)? = null,
    onAugmentSlotSelected: ((slot: Int, augmentId: String) -> Unit)? = null
) {
    var showMatrixDialog by remember { mutableStateOf(showMatrixOnArrival) }
    var showSkillIntelDialog by remember { mutableStateOf(false) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }
    var showTeaserModalForSector by remember { mutableStateOf<Int?>(null) }
    var selectedLevelForBriefing by remember { mutableStateOf<LevelNodeSpec?>(null) }
    val sectorDraftManager = remember { NeuralAugmentDraftManager() }
    var pendingDraftSlot by remember { mutableStateOf<Int?>(null) }
    var pendingDraftOptions by remember { mutableStateOf<List<NeuralAugment>>(emptyList()) }

    val sectorStars = remember(progressMap, currentSector) {
        currentSector.levels.sumOf { progressMap[it.levelNumber]?.starsEarned ?: 0 }
    }

    val currentRelic = remember(currentSector) {
        RelicCatalog.getRelicForSector(currentSector.sectorId)
    }

    val totalSectorPossibleStars = currentSector.levels.size * 3

    val hasAllThreeStarsInSector = remember(currentSector, progressMap) {
        currentSector.levels.all { level ->
            (progressMap[level.levelNumber]?.starsEarned ?: 0) >= 3
        }
    }

    val matrixState = remember(currentRelic, sectorStars, isRelicClaimed, totalSectorPossibleStars, progressMap, hasAllThreeStarsInSector) {
        val completedCount = currentSector.levels.count { progressMap[it.levelNumber]?.isCompleted == true }
        NeuralMatrixState(
            relic = currentRelic,
            totalStarsEarnedInSector = sectorStars,
            totalStarsInSector = totalSectorPossibleStars,
            completedStagesCount = completedCount,
            totalStagesInSector = currentSector.levels.size,
            isBossDefeated = progressMap[currentSector.levels.lastOrNull { it.isBossLevel }?.levelNumber]?.isCompleted ?: false,
            isRewardClaimed = isRelicClaimed,
            hasAllThreeStarsInSector = hasAllThreeStarsInSector
        )
    }

    val listState = rememberLazyListState()

    // Frontier stage (first unlocked & uncompleted stage, or last stage)
    val frontierLevelNode = remember(currentSector, progressMap) {
        currentSector.levels.firstOrNull { level ->
            val record = progressMap[level.levelNumber] ?: LevelProgressRecord(level.levelNumber)
            record.isUnlocked && !record.isCompleted
        } ?: currentSector.levels.lastOrNull { level ->
            val record = progressMap[level.levelNumber] ?: LevelProgressRecord(level.levelNumber)
            record.isUnlocked
        } ?: currentSector.levels.first()
    }

    var focusedLevelNode by remember(currentSector, frontierLevelNode) { mutableStateOf(frontierLevelNode) }

    // Smooth Infinite Animations for Radar Rings, Scanner Beam, and Energy Conduit Packets
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "radar"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow"
    )
    val scanBeamProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "scanBeam"
    )

    // Calculate camera cutout top inset clearance
    val safeTopInset = maxOf(
        WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding(),
        28.dp
    ) + 6.dp

    // Derive scroll offset for parallax background
    val scrollOffsetPx by remember {
        derivedStateOf {
            val firstIndex = listState.firstVisibleItemIndex
            val firstOffset = listState.firstVisibleItemScrollOffset
            (firstIndex * 260f) + firstOffset.toFloat()
        }
    }

    // Auto-scroll to frontier stage on sector load
    val frontierIndex = remember(currentSector, frontierLevelNode) {
        currentSector.levels.indexOf(frontierLevelNode).coerceAtLeast(0)
    }

    LaunchedEffect(currentSector.sectorId) {
        listState.scrollToItem(frontierIndex)
    }

    val slot1Augment = remember(slot1AugmentId) {
        slot1AugmentId?.let { id ->
            SkillIntelRegistry.ALL_SKILLS.map { it.augment }.firstOrNull {
                it.id == id || id.contains(it.id, ignoreCase = true)
            }
        }
    }
    val slot2Augment = remember(slot2AugmentId) {
        slot2AugmentId?.let { id ->
            SkillIntelRegistry.ALL_SKILLS.map { it.augment }.firstOrNull {
                it.id == id || id.contains(it.id, ignoreCase = true)
            }
        }
    }
    val activeAugmentList = remember(activeAugmentIds) {
        SkillIntelRegistry.ALL_SKILLS.map { it.augment }.filter {
            it.id in activeAugmentIds || activeAugmentIds.any { id -> id.contains(it.id, ignoreCase = true) }
        }
    }

    val isBossDefeatedInCurrent = progressMap[currentSector.levels.lastOrNull { it.isBossLevel }?.levelNumber]?.isCompleted == true
    val isNextUnlockedForCurrent = sectorStars >= 18 || isBossDefeatedInCurrent

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Sector Thematic Wallpaper Background
        Image(
            painter = painterResource(id = currentSector.backgroundDrawableRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // 2. Multi-layered 60fps Parallax Backdrop Canvas
        SectorParallaxBackdrop(
            sector = currentSector,
            scrollOffsetPx = scrollOffsetPx,
            pulseProgress = pulseProgress,
            scanBeamProgress = scanBeamProgress,
            modifier = Modifier.fillMaxSize()
        )

        // Main Vertical Layout Container
        Column(modifier = Modifier.fillMaxSize()) {
            // Streamlined Floating Top Command Header
            SectorTopHeaderBar(
                sector = currentSector,
                allSectors = allSectors,
                sectorStars = sectorStars,
                totalSectorPossibleStars = totalSectorPossibleStars,
                isNextUnlocked = isNextUnlockedForCurrent,
                matrixState = matrixState,
                slot1Augment = slot1Augment,
                slot2Augment = slot2Augment,
                safeTopInset = safeTopInset,
                onSectorChanged = onSectorChanged,
                onShowTeaserModal = { teaserSectorId -> showTeaserModalForSector = teaserSectorId },
                onOpenMatrix = { showMatrixDialog = true },
                onOpenIntel = { showSkillIntelDialog = true },
                onResetRun = if (slot1Augment != null || slot2Augment != null || activeAugmentList.isNotEmpty()) {
                    { showResetConfirmDialog = true }
                } else null,
                onBack = onNavigateBack
            )

            // Scrollable Map Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    reverseLayout = true,
                    contentPadding = PaddingValues(top = 30.dp, bottom = 100.dp)
                ) {
                    itemsIndexed(currentSector.levels) { index, levelNode ->
                        val progress = progressMap[levelNode.levelNumber] ?: LevelProgressRecord(levelNode.levelNumber)
                        val nextNode = currentSector.levels.getOrNull(index + 1)
                        val nextProgress = nextNode?.let { progressMap[it.levelNumber] ?: LevelProgressRecord(it.levelNumber) }

                        StageNodeItemRow(
                            levelNode = levelNode,
                            nextNode = nextNode,
                            progress = progress,
                            nextProgress = nextProgress,
                            frontierNode = frontierLevelNode,
                            sectorColor = currentSector.primaryColor,
                            pulseProgress = pulseProgress,
                            glowAlpha = glowAlpha,
                            onClick = {
                                focusedLevelNode = levelNode
                                if (progress.isUnlocked) {
                                    SfxManager.playSfx(SfxType.SNAP_TICK)
                                    selectedLevelForBriefing = levelNode
                                } else {
                                    SfxManager.playSfx(SfxType.INVALID_MOVE)
                                }
                            }
                        )
                    }
                }
            }
        }

        // 3. Floating Bottom Quick Deploy Command Dock
        SectorQuickDeployDock(
            focusedNode = focusedLevelNode,
            progress = progressMap[focusedLevelNode.levelNumber] ?: LevelProgressRecord(focusedLevelNode.levelNumber),
            sectorColor = currentSector.primaryColor,
            onDeployClick = {
                val target = focusedLevelNode
                val record = progressMap[target.levelNumber] ?: LevelProgressRecord(target.levelNumber)
                if (record.isUnlocked) {
                    selectedLevelForBriefing = target
                } else {
                    SfxManager.playSfx(SfxType.INVALID_MOVE)
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Neural Matrix Relic Dialog
        val currentRelicAbility = RelicAbilityType.getRelicForSector(currentSector.sectorId)
        val isCurrentRelicEquipped = (equippedRelicName == currentRelicAbility.name)

        if (showMatrixDialog) {
            NeuralMatrixRelicDialog(
                matrixState = matrixState,
                isEquipped = isCurrentRelicEquipped,
                onDismiss = { showMatrixDialog = false },
                onEngageBoss = {
                    showMatrixDialog = false
                    val bossLevel = currentSector.levels.find { it.isBossLevel }
                    if (bossLevel != null) {
                        onLevelSelected(bossLevel)
                    }
                },
                onClaimReward = {
                    onClaimRelic(currentRelic)
                    showMatrixDialog = false
                },
                onEquipRelic = {
                    onEquipRelic(currentRelicAbility.name)
                    showMatrixDialog = false
                }
            )
        }

        // Level Briefing Dialog
        selectedLevelForBriefing?.let { levelNode ->
            val progress = progressMap[levelNode.levelNumber] ?: LevelProgressRecord(levelNode.levelNumber)
            val bp = AdventureSectorRegistry.getLevelBlueprint(levelNode.levelNumber)
            val benchmark = AdventureSectorRegistry.getBenchmark(levelNode.levelNumber)

            val hazard = when {
                levelNode.isBossLevel -> StageHazardType.CORE_ANOMALY_BOSS
                bp.objective.type == com.example.gridsurge.features.adventure.model.ObjectiveType.LINE_CLEANSE || bp.initialCores.isEmpty() -> StageHazardType.NONE
                bp.sectorId == 3 || bp.initialCores.any { it.coreType == SectorCoreType.CRIMSON_CIPHER_SEC3 } -> StageHazardType.CRIMSON_CIPHER
                bp.sectorId == 2 && levelNode.levelInSector % 2 == 0 -> StageHazardType.OBSIDIAN_SLAG
                levelNode.levelInSector == 3 || levelNode.levelInSector == 6 -> StageHazardType.REPLICATING_GLITCH
                else -> StageHazardType.NONE
            }

            val objectives = listOf(
                StarObjective("Clear Stage Objective: ${bp.directive}", progress.starsEarned >= 1),
                StarObjective("Move Budget: <= ${benchmark.moveBudgetStar2} Moves", progress.starsEarned >= 2),
                StarObjective("Mastery Feat: ${benchmark.masteryFeat.description}", progress.starsEarned >= 3)
            )

            val coreCoords = bp.initialCores.map { Pair(it.col, it.row) }

            val campaignNode = CampaignStageNode(
                stageId = levelNode.levelNumber,
                stageCode = "STAGE %02d".format(Locale.US, levelNode.levelInSector),
                stageTitle = bp.stageName,
                xNorm = levelNode.normalizedX,
                yNorm = 0.5f,
                status = if (progress.isCompleted) StageNodeStatus.MASTERED_THREE_STAR else StageNodeStatus.CURRENT_ACTIVE,
                hazardType = hazard,
                starsEarned = progress.starsEarned,
                highScore = progress.highScore,
                objectives = objectives,
                blueprint = StageBlueprintPreview(
                    initialGlitchCoords = coreCoords,
                    prefilledBlockCoords = if (levelNode.isBossLevel) listOf(1 to 1, 1 to 6, 6 to 1, 6 to 6) else emptyList()
                )
            )

            val eligibleDraftSlot: Int? = when {
                progress.starsEarned < 1 -> null // Must have earned at least 1 star on this level
                levelNode.levelInSector == 3 && slot1Augment == null -> 1
                levelNode.levelInSector == 6 && slot2Augment == null -> 2
                else -> null
            }

            TacticalStageBriefingDialog(
                stage = campaignNode,
                sectorColor = currentSector.primaryColor,
                onDeploy = {
                    val target = selectedLevelForBriefing!!
                    selectedLevelForBriefing = null
                    onLevelSelected(target)
                },
                onDismiss = { selectedLevelForBriefing = null },
                isNoAdsPurchased = isNoAdsPurchased,
                augmentDraftSlot = eligibleDraftSlot,
                onWatchAdForAugmentDraft = if (eligibleDraftSlot != null && onWatchAdForAugmentSlot != null) {
                    {
                        val slotToDraft = eligibleDraftSlot
                        onWatchAdForAugmentSlot {
                            selectedLevelForBriefing = null
                            sectorDraftManager.syncFromSavedAugmentIds(activeAugmentIds)
                            val rolled = sectorDraftManager.rollAugmentDraft(sectorId = currentSector.sectorId)
                            if (rolled.isNotEmpty()) {
                                pendingDraftSlot = slotToDraft
                                pendingDraftOptions = rolled
                            }
                        }
                    }
                } else null
            )
        }

        // Per-Slot Rewarded Ad Augment Selection Dialog (returns straight to SectorMapScreen)
        val activeDraftSlot = pendingDraftSlot
        if (activeDraftSlot != null && pendingDraftOptions.isNotEmpty()) {
            NeuralAugmentDraftDialog(
                options = pendingDraftOptions,
                onAugmentSelected = { chosen ->
                    onAugmentSlotSelected?.invoke(activeDraftSlot, chosen.id)
                    pendingDraftSlot = null
                    pendingDraftOptions = emptyList()
                }
            )
        }

        // Relic Success Toast
        claimedRelicReward?.let { rewardedRelic ->
            RelicUnlockedSuccessDialog(
                relic = rewardedRelic,
                onDismiss = { onDismissReward() }
            )
        }

        // Classified Teaser Modal (Sectors 4 & 5 Soft Launch Cap)
        if (showTeaserModalForSector != null) {
            val relicsCount = progressMap.values.count { it.isCompleted && it.levelNumber % 9 == 0 }
            SectorTeaserModal(
                sectorNumber = showTeaserModalForSector!!,
                totalStarsCollected = totalStarsCollected,
                relicsClaimedCount = relicsCount,
                onDismiss = { showTeaserModalForSector = null }
            )
        }

        // System Skills / Neural Intel Dialog
        if (showSkillIntelDialog) {
            NeuralCyberwareIntelDialog(
                activeAugmentIds = activeAugmentIds,
                onDismiss = { showSkillIntelDialog = false },
                onResetSectorRun = if (activeAugmentIds.isNotEmpty()) {
                    {
                        showSkillIntelDialog = false
                        onResetSectorRun?.invoke()
                    }
                } else null
            )
        }

        // Confirmation Dialog for Resetting Sector Run
        if (showResetConfirmDialog) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { showResetConfirmDialog = false }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .clip(CyberChamferShape)
                        .background(Color(0xF0080D1A))
                        .border(1.5.dp, Color(0xFFFF0055), CyberChamferShape)
                        .padding(20.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "RESTART SECTOR RUN?",
                            color = Color(0xFFFF0055),
                            fontSize = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "This will purge all installed Neural Augments & Relics for this Sector run, allowing you to re-draft new augments.",
                            color = Color(0xFFB0BEC5),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                CyberActionButton(
                                    text = "CANCEL",
                                    primaryColor = Color(0xFF5C8599),
                                    isPrimary = false,
                                    onClick = { showResetConfirmDialog = false }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                CyberActionButton(
                                    text = "RESET RUN ↺",
                                    primaryColor = Color(0xFFFF0055),
                                    isPrimary = true,
                                    onClick = {
                                        showResetConfirmDialog = false
                                        SfxManager.playSfx(SfxType.MODAL_WHOOSH)
                                        onResetSectorRun?.invoke()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 1. STREAMLINED TOP TACTICAL COMMAND HEADER
// ---------------------------------------------------------------------------

@Composable
private fun SectorTopHeaderBar(
    sector: SectorSpec,
    allSectors: List<SectorSpec>,
    sectorStars: Int,
    totalSectorPossibleStars: Int,
    isNextUnlocked: Boolean,
    matrixState: NeuralMatrixState,
    slot1Augment: NeuralAugment?,
    slot2Augment: NeuralAugment?,
    safeTopInset: Dp,
    onSectorChanged: (Int) -> Unit,
    onShowTeaserModal: (Int) -> Unit,
    onOpenMatrix: () -> Unit,
    onOpenIntel: () -> Unit,
    onResetRun: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val completionRatio = (sectorStars.toFloat() / totalSectorPossibleStars.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = safeTopInset, start = 12.dp, end = 12.dp, bottom = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CyberChamferShape)
                .background(Color(0xF0050B14))
                .border(1.dp, Color(0xFF1B2A42), CyberChamferShape)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Row 1: Nav & Sector Switcher Carousel & Mastery Star Counter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Chamfered < HUB Button
                    Box(
                        modifier = Modifier
                            .clip(CyberChamferShape)
                            .background(Color(0x3300E5FF))
                            .border(1.dp, Color(0xFF00E5FF), CyberChamferShape)
                            .clickable {
                                SfxManager.playBackAction()
                                onBack()
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "< HUB",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    // Center: Sector Carousel (◄ SECTOR 01 // CHRONO NEXUS ►)
                    val prevSectorId = sector.sectorId - 1
                    val nextSectorId = sector.sectorId + 1

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (prevSectorId >= 1) {
                            Box(
                                modifier = Modifier
                                    .clip(CyberChamferShape)
                                    .background(Color(0x3300E5FF))
                                    .border(1.dp, Color(0xFF00E5FF), CyberChamferShape)
                                    .clickable {
                                        SfxManager.playSfx(SfxType.SNAP_TICK)
                                        onSectorChanged(prevSectorId)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "◀",
                                    color = Color(0xFF00E5FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "SECTOR %02d".format(Locale.US, sector.sectorId),
                                color = sector.primaryColor,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.8.sp
                            )
                            Text(
                                text = sector.codename,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = sector.subtitle,
                                color = Color(0xFF7E8B9B),
                                fontSize = 7.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (nextSectorId <= allSectors.size) {
                            val isTeaserSector = nextSectorId > 3
                            val chevronBgColor = if (isTeaserSector) Color(0x33FFD600) else Color(0x3300E5FF)
                            val chevronBorderColor = if (isTeaserSector) Color(0xFFFFD600) else Color(0xFF00E5FF)
                            val chevronTextColor = if (isTeaserSector) Color(0xFFFFD600) else Color(0xFF00E5FF)

                            Box(
                                modifier = Modifier
                                    .clip(CyberChamferShape)
                                    .background(chevronBgColor)
                                    .border(1.dp, chevronBorderColor, CyberChamferShape)
                                    .clickable {
                                        if (isTeaserSector) {
                                            SfxManager.playSfx(SfxType.MODAL_WHOOSH)
                                            onShowTeaserModal(nextSectorId)
                                        } else if (isNextUnlocked) {
                                            SfxManager.playSfx(SfxType.SNAP_TICK)
                                            onSectorChanged(nextSectorId)
                                        } else {
                                            SfxManager.playSfx(SfxType.INVALID_MOVE)
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isTeaserSector) "🔒" else "▶",
                                    color = chevronTextColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    // Right: Star Mastery Counter Pill (★ 5 / 27)
                    Row(
                        modifier = Modifier
                            .clip(CyberChamferShape)
                            .background(Color(0x33FFD600))
                            .border(1.dp, Color(0xFFFFD600), CyberChamferShape)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "★",
                            color = Color(0xFFFFD600),
                            fontSize = 11.sp
                        )
                        Text(
                            text = "$sectorStars / $totalSectorPossibleStars",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Row 2: Combined Glassmorphic Action & Augment Strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xCC030812))
                        .border(1.dp, Color(0x331B2A42))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hasClaimable = !matrixState.isRewardClaimed && matrixState.completedStagesCount >= matrixState.totalStagesInSector
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (hasClaimable) Color(0x3300FF66) else Color(0x2200E5FF))
                                    .border(1.dp, if (hasClaimable) Color(0xFF00FF66) else Color(0xFF00E5FF), RoundedCornerShape(4.dp))
                                    .clickable { onOpenMatrix() }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (hasClaimable) {
                                        Text(text = "●", color = Color(0xFF00FF66), fontSize = 8.sp)
                                    }
                                    Text(
                                        text = if (matrixState.isRewardClaimed) "RELIC" else "MATRIX [${matrixState.unlockedFragmentsCount}/9]",
                                        color = if (hasClaimable) Color(0xFF00FF66) else Color(0xFF00E5FF),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    if (matrixState.isRewardClaimed) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFF00E5FF),
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x22FFD600))
                                    .border(1.dp, Color(0xFFFFD600), RoundedCornerShape(4.dp))
                                    .clickable { onOpenIntel() }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "⚡ INTEL",
                                    color = Color(0xFFFFD600),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MiniAugmentBadge(slotLabel = "S3", augment = slot1Augment)
                            MiniAugmentBadge(slotLabel = "S6", augment = slot2Augment)

                            if (onResetRun != null && (slot1Augment != null || slot2Augment != null)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0x33FF0055))
                                        .border(1.dp, Color(0xFFFF0055), RoundedCornerShape(4.dp))
                                        .clickable { onResetRun() }
                                        .padding(horizontal = 5.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "↺",
                                        color = Color(0xFFFF0055),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Sector Completion Progress Underline
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                ) {
                    val w = size.width
                    drawRect(color = Color(0xFF1B2A42))
                    if (completionRatio > 0f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(sector.primaryColor, Color(0xFFFFD600))
                            ),
                            size = Size(w * completionRatio, size.height)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniAugmentBadge(slotLabel: String, augment: NeuralAugment?) {
    if (augment != null) {
        val borderColor = Color(augment.rarity.colorHex)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF0A1325))
                .border(1.dp, borderColor, RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Image(
                painter = painterResource(id = augment.iconRes),
                contentDescription = augment.title,
                modifier = Modifier.size(10.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = augment.title.take(6).uppercase(Locale.US),
                color = Color.White,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0x2206101E))
                .border(1.dp, Color(0x665C8599), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 3.dp)
        ) {
            Text(
                text = "$slotLabel AUGMENT",
                color = Color(0xFF5C8599),
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 2. LIVING PARALLAX SECTOR BACKDROP CANVAS
// ---------------------------------------------------------------------------

@Composable
private fun SectorParallaxBackdrop(
    sector: SectorSpec,
    scrollOffsetPx: Float,
    pulseProgress: Float,
    scanBeamProgress: Float,
    modifier: Modifier = Modifier
) {
    val (primaryColor, secondaryColor, nebulaCoreColor, deepVoidColor) = remember(sector.sectorId) {
        when (sector.sectorId) {
            1 -> Quadruple(Color(0xFF00E5FF), Color(0xFF004080), Color(0xFF0A1936), Color(0xFF030712)) // Chrono Nexus
            2 -> Quadruple(Color(0xFFFF9100), Color(0xFF802000), Color(0xFF361405), Color(0xFF0B0301)) // Solar Foundry
            3 -> Quadruple(Color(0xFFFF0055), Color(0xFF660022), Color(0xFF2B0515), Color(0xFF080105)) // Crimson Breach
            4 -> Quadruple(Color(0xFF00E676), Color(0xFF004D26), Color(0xFF052B18), Color(0xFF010B06)) // Toxic Surge
            5 -> Quadruple(Color(0xFFD500F9), Color(0xFF520066), Color(0xFF23052D), Color(0xFF06000B)) // Quantum Singularity
            else -> Quadruple(sector.primaryColor, sector.secondaryColor, Color(0xFF0A1936), Color(0xFF030712))
        }
    }

    val particles = remember(sector.sectorId) {
        List(32) { i ->
            val seed = (sector.sectorId * 100 + i)
            val rx = ((seed * 37) % 1000) / 1000f
            val ry = ((seed * 73) % 1000) / 1000f
            val rsize = 2f + ((seed * 13) % 4)
            val ralpha = 0.2f + ((seed * 19) % 50) / 100f
            val rspeed = 0.1f + ((seed * 29) % 40) / 100f
            BackdropParticle(rx, ry, rsize, ralpha, rspeed)
        }
    }

    var nebulaTimeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                nebulaTimeSec = (((frameNanos - startNanos) / 1_000_000_000.0) % 62831.853).toFloat()
            }
        }
    }
    val nebulaShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(CyberSkinShaders.SECTOR_MAP_NEBULA_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val nebulaPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Layer 1: Deep Space Obsidian Base + Volumetric Nebula Radial Blooms (0.25x scroll parallax)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(deepVoidColor, nebulaCoreColor, deepVoidColor)
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && nebulaShader != null && w > 1f && h > 1f) {
            drawIntoCanvas { canvas ->
                val nativeCanvas = canvas.nativeCanvas
                if (nativeCanvas.isHardwareAccelerated) {
                    nebulaShader.setFloatUniform("uResolution", w, h)
                    nebulaShader.setFloatUniform("uTime", nebulaTimeSec)
                    nebulaShader.setFloatUniform("uScroll", scrollOffsetPx)
                    nebulaShader.setFloatUniform("uPrimaryColor", primaryColor.red, primaryColor.green, primaryColor.blue)
                    nebulaShader.setFloatUniform("uSecondaryColor", secondaryColor.red, secondaryColor.green, secondaryColor.blue)
                    nebulaPaint.shader = nebulaShader
                    nativeCanvas.drawRect(0f, 0f, w, h, nebulaPaint)
                    nebulaPaint.shader = null
                }
            }
        }

        val nebula1Y = h * 0.25f + scrollOffsetPx * 0.15f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryColor.copy(alpha = 0.18f), primaryColor.copy(alpha = 0.04f), Color.Transparent),
                center = Offset(w * 0.25f, nebula1Y),
                radius = w * 0.7f
            ),
            center = Offset(w * 0.25f, nebula1Y),
            radius = w * 0.7f
        )

        val nebula2Y = h * 0.7f - scrollOffsetPx * 0.2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryColor.copy(alpha = 0.22f), secondaryColor.copy(alpha = 0.05f), Color.Transparent),
                center = Offset(w * 0.8f, nebula2Y),
                radius = w * 0.85f
            ),
            center = Offset(w * 0.8f, nebula2Y),
            radius = w * 0.85f
        )

        // Layer 2: Cyber-Grid & Concentric Radar Rings & Edge Tick Marks (0.5x scroll parallax)
        val gridYOffset = (scrollOffsetPx * 0.5f) % 60.dp.toPx()

        val gridCols = 6
        val colWidth = w / gridCols
        for (col in 1 until gridCols) {
            drawLine(
                color = primaryColor.copy(alpha = 0.04f),
                start = Offset(col * colWidth, 0f),
                end = Offset(col * colWidth, h),
                strokeWidth = 1.dp.toPx()
            )
        }

        var gy = -gridYOffset
        while (gy < h + 60.dp.toPx()) {
            if (gy >= 0f) {
                drawLine(
                    color = primaryColor.copy(alpha = 0.04f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1.dp.toPx()
                )
            }
            gy += 60.dp.toPx()
        }

        val radarCenter = Offset(w * 0.5f, h * 0.4f - scrollOffsetPx * 0.1f)
        val radarRadii = floatArrayOf(w * 0.25f, w * 0.5f, w * 0.75f)
        for (r in radarRadii) {
            drawCircle(
                color = primaryColor.copy(alpha = 0.06f),
                radius = r,
                center = radarCenter,
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 10.dp.toPx()))
                )
            )
        }

        val tickSpacing = 40.dp.toPx()
        var tickY = -(scrollOffsetPx * 0.5f) % tickSpacing
        while (tickY < h + tickSpacing) {
            if (tickY >= 0f && tickY <= h) {
                drawLine(
                    color = primaryColor.copy(alpha = 0.25f),
                    start = Offset(0f, tickY),
                    end = Offset(10.dp.toPx(), tickY),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = primaryColor.copy(alpha = 0.25f),
                    start = Offset(w - 10.dp.toPx(), tickY),
                    end = Offset(w, tickY),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
            tickY += tickSpacing
        }

        // Layer 3: Floating Ambient Data Particles
        particles.forEach { p ->
            val px = p.xNorm * w
            val py = ((p.yNorm * h + pulseProgress * p.speed * h) % h)
            val pAlpha = (p.baseAlpha * (0.6f + 0.4f * kotlin.math.sin(pulseProgress * 6.28f * p.speed))).coerceIn(0.1f, 0.8f)

            drawCircle(
                color = primaryColor.copy(alpha = pAlpha),
                radius = p.sizeDp.dp.toPx(),
                center = Offset(px, py)
            )
        }

        // Layer 4: Sweeping Holographic Horizontal Scan Beam
        val scanY = scanBeamProgress * (h + 100.dp.toPx()) - 50.dp.toPx()
        if (scanY in -20.dp.toPx()..h + 20.dp.toPx()) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        primaryColor.copy(alpha = 0.12f),
                        primaryColor.copy(alpha = 0.35f),
                        primaryColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    startY = scanY - 24.dp.toPx(),
                    endY = scanY + 8.dp.toPx()
                ),
                topLeft = Offset(0f, scanY - 24.dp.toPx()),
                size = Size(w, 32.dp.toPx())
            )
            drawLine(
                color = primaryColor.copy(alpha = 0.6f),
                start = Offset(0f, scanY),
                end = Offset(w, scanY),
                strokeWidth = 1.5.dp.toPx()
            )
        }
    }
}

private data class BackdropParticle(
    val xNorm: Float,
    val yNorm: Float,
    val sizeDp: Float,
    val baseAlpha: Float,
    val speed: Float
)

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

// ---------------------------------------------------------------------------
// 3. STAGE NODE ITEM ROW & BEZIER CONDUIT PATH
// ---------------------------------------------------------------------------

@Composable
private fun StageNodeItemRow(
    levelNode: LevelNodeSpec,
    nextNode: LevelNodeSpec?,
    progress: LevelProgressRecord,
    nextProgress: LevelProgressRecord?,
    frontierNode: LevelNodeSpec,
    sectorColor: Color,
    pulseProgress: Float,
    glowAlpha: Float,
    onClick: () -> Unit
) {
    val isCurrentActive = levelNode.levelNumber == frontierNode.levelNumber

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
    ) {
        // 1. Bezier Conduit Spline (Rendered strictly BEHIND node backplate)
        if (nextNode != null) {
            val isConqueredRoute = progress.isCompleted
            val isNextUnlocked = nextProgress?.isUnlocked == true

            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val startX = levelNode.normalizedX * w
                val startY = h / 2f
                val endX = nextNode.normalizedX * w
                val endY = -h / 2f

                val cp1y = startY - (h * 0.5f)
                val cp2y = endY + (h * 0.5f)
                val conduit = Path().apply {
                    moveTo(startX, startY)
                    cubicTo(startX, cp1y, endX, cp2y, endX, endY)
                }

                if (isConqueredRoute) {
                    // Cleared / Active Path: Dual-pass glowing neon beam + flowing photon packets
                    drawPath(
                        path = conduit,
                        color = sectorColor.copy(alpha = 0.35f * glowAlpha),
                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = conduit,
                        color = sectorColor,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(16.dp.toPx(), 12.dp.toPx()),
                                pulseProgress * 28.dp.toPx()
                            )
                        )
                    )
                    for (k in 0 until 3) {
                        val t = (pulseProgress + k / 3f) % 1f
                        val u = 1f - t
                        val tt = t * t
                        val uu = u * u
                        val px = (uu * u) * startX + 3f * uu * t * startX + 3f * u * tt * endX + (tt * t) * endX
                        val py = (uu * u) * startY + 3f * uu * t * cp1y + 3f * u * tt * cp2y + (tt * t) * endY
                        drawCircle(
                            color = sectorColor.copy(alpha = 0.55f),
                            radius = 4.5.dp.toPx(),
                            center = Offset(px, py)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 2.dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                } else if (isNextUnlocked) {
                    // Unlocked but not cleared path: Outer aura + flowing pulse + beacon orb
                    drawPath(
                        path = conduit,
                        color = sectorColor.copy(alpha = 0.16f),
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = conduit,
                        color = sectorColor.copy(alpha = 0.5f),
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(8.dp.toPx(), 8.dp.toPx()),
                                -pulseProgress * 16.dp.toPx()
                            )
                        )
                    )
                    val t = pulseProgress
                    val u = 1f - t
                    val tt = t * t
                    val uu = u * u
                    val px = (uu * u) * startX + 3f * uu * t * startX + 3f * u * tt * endX + (tt * t) * endX
                    val py = (uu * u) * startY + 3f * uu * t * cp1y + 3f * u * tt * cp2y + (tt * t) * endY
                    drawCircle(
                        color = sectorColor.copy(alpha = 0.45f),
                        radius = 3.5.dp.toPx(),
                        center = Offset(px, py)
                    )
                } else {
                    // Locked path: Refined thin dashed blueprint trace with micro-ticks
                    drawPath(
                        path = conduit,
                        color = Color(0x475C8599),
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(6.dp.toPx(), 6.dp.toPx())
                            )
                        )
                    )
                }
            }
        }

        // 2. Node Anchor & Archetype Tile (strictly opaque backplate hides conduit lines!)
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = BiasAlignment(
                horizontalBias = levelNode.normalizedX * 2 - 1,
                verticalBias = 0f
            )
        ) {
            StageNodeArchetype(
                node = levelNode,
                progress = progress,
                isCurrentActive = isCurrentActive,
                sectorColor = sectorColor,
                pulseProgress = pulseProgress,
                glowAlpha = glowAlpha,
                onClick = onClick
            )
        }

        // 3. Holographic Stage Name Callout telemetry
        HolographicStageCallout(
            node = levelNode,
            progress = progress,
            isCurrentActive = isCurrentActive,
            sectorColor = sectorColor,
            onClick = onClick
        )
    }
}

// ---------------------------------------------------------------------------
// 4. THE 4 DISTINCT NODE ARCHETYPES
// ---------------------------------------------------------------------------

@Composable
private fun StageNodeArchetype(
    node: LevelNodeSpec,
    progress: LevelProgressRecord,
    isCurrentActive: Boolean,
    sectorColor: Color,
    pulseProgress: Float,
    glowAlpha: Float,
    onClick: () -> Unit
) {
    val isDraftNode = node.levelInSector == 3 || node.levelInSector == 6
    val isBossNode = node.isBossLevel

    val nodeSize = when {
        isBossNode -> 66.dp
        isCurrentActive -> 56.dp
        isDraftNode -> 52.dp
        else -> 46.dp
    }

    val nodeShape = when {
        isBossNode -> CutCornerShape(16.dp)
        isDraftNode -> CutCornerShape(12.dp)
        else -> CutCornerShape(10.dp)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(
                onClick = onClick,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
            .padding(4.dp)
    ) {
        // Micro-Badge Anchored Above Node
        when {
            isBossNode -> {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFFF0055))
                        .border(1.dp, Color(0xFFFF2A6D), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "⚠ SECTOR BOSS",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black
                    )
                }
            }
            isDraftNode -> {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x33FFD600))
                        .border(1.dp, Color(0xFFFFD600), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "⚡ AUGMENT",
                        color = Color(0xFFFFD600),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            isCurrentActive -> {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(sectorColor.copy(alpha = 0.3f))
                        .border(1.dp, sectorColor, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "▶ NEXT TARGET",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Hero Node Tile Box with Opaque Backplate
        Box(
            modifier = Modifier.size(nodeSize + 24.dp),
            contentAlignment = Alignment.Center
        ) {
            // Dual Counter-Rotating Holographic Targeting Rings for Active Frontier Stage
            if (isCurrentActive) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f

                    drawCircle(
                        color = sectorColor.copy(alpha = (1f - pulseProgress) * 0.6f),
                        radius = maxR * pulseProgress,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    rotate(pulseProgress * 360f, pivot = center) {
                        drawCircle(
                            color = sectorColor.copy(alpha = 0.8f),
                            radius = maxR - 2.dp.toPx(),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 18.dp.toPx()))
                            )
                        )
                    }

                    rotate(-pulseProgress * 360f, pivot = center) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.6f),
                            radius = maxR - 8.dp.toPx(),
                            style = Stroke(
                                width = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 10.dp.toPx()))
                            )
                        )
                    }
                }
            }

            val borderColor = when {
                isBossNode -> if (progress.isCompleted) Color(0xFFFFD600) else Color(0xFFFF0055)
                isDraftNode -> if (progress.isCompleted) Color(0xFFFFD600) else Color(0xFFFFD600)
                progress.isCompleted -> Color(0xFFFFD600)
                progress.isUnlocked -> sectorColor.copy(alpha = glowAlpha)
                else -> Color(0xFF1F2B40)
            }

            val coreBgColor = when {
                progress.isCompleted -> Color(0x33FFD600)
                isCurrentActive -> sectorColor.copy(alpha = 0.35f)
                progress.isUnlocked -> Color(0x2200E5FF)
                else -> Color(0xF0080D1A)
            }

            Box(
                modifier = Modifier
                    .size(nodeSize)
                    .background(Color(0xFF060B17), nodeShape) // Solid backplate hiding path behind!
                    .background(coreBgColor, nodeShape)
                    .border(
                        width = if (isBossNode || isCurrentActive || isDraftNode) 2.dp else 1.5.dp,
                        color = borderColor,
                        shape = nodeShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Inner Specular Bevel Highlight
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                        .border(
                            1.dp,
                            Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.3f), Color.Transparent)
                            ),
                            nodeShape
                        )
                )

                // Inset Vector Inner Frame & Boss Crown Brackets
                if (progress.isCompleted || isCurrentActive || isBossNode) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val inset = 5.dp.toPx()
                        val w = size.width
                        val h = size.height
                        val cut = if (isBossNode) 8.dp.toPx() else 6.dp.toPx()
                        val frameColor = when {
                            isBossNode && !progress.isCompleted -> Color(0xFFFF0055).copy(alpha = 0.55f + 0.25f * glowAlpha)
                            progress.isCompleted -> Color(0xFFFFD600).copy(alpha = 0.45f)
                            else -> sectorColor.copy(alpha = 0.55f)
                        }
                        val innerFrame = Path().apply {
                            moveTo(inset + cut, inset)
                            lineTo(w - inset - cut, inset)
                            lineTo(w - inset, inset + cut)
                            lineTo(w - inset, h - inset - cut)
                            lineTo(w - inset - cut, h - inset)
                            lineTo(inset + cut, h - inset)
                            lineTo(inset, h - inset - cut)
                            lineTo(inset, inset + cut)
                            close()
                        }
                        drawPath(
                            path = innerFrame,
                            color = frameColor,
                            style = Stroke(width = 1.dp.toPx())
                        )

                        if (isBossNode && progress.isUnlocked) {
                            val cx = w / 2f
                            val crownColor = if (progress.isCompleted) Color(0xFFFFD600) else Color(0xFFFF0055)
                            val crownPath = Path().apply {
                                moveTo(cx - 8.dp.toPx(), inset + 4.dp.toPx())
                                lineTo(cx, inset - 1.dp.toPx())
                                lineTo(cx + 8.dp.toPx(), inset + 4.dp.toPx())
                            }
                            drawPath(
                                path = crownPath,
                                color = crownColor.copy(alpha = 0.85f),
                                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }

                when {
                    !progress.isUnlocked -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "🔒",
                                fontSize = 11.sp,
                                color = Color(0xFF5C8599)
                            )
                        }
                    }
                    isBossNode -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "BOSS",
                                color = if (progress.isCompleted) Color(0xFFFFD600) else Color(0xFFFF0055),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "CORE",
                                color = Color.White,
                                fontSize = 7.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "%02d".format(Locale.US, node.levelInSector),
                            color = if (progress.isCompleted) Color(0xFFFFD600) else Color.White,
                            fontSize = if (isCurrentActive) 17.sp else 15.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Earned Star Indicators (0..3) Underneath Node
        NodeStarPips(
            starsEarned = progress.starsEarned,
            isUnlocked = progress.isUnlocked
        )
    }
}

@Composable
private fun NodeStarPips(
    starsEarned: Int,
    isUnlocked: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.offset(y = (-6).dp)
    ) {
        for (s in 1..3) {
            val isEarned = isUnlocked && starsEarned >= s
            val starColor = when {
                !isUnlocked -> Color(0x331F2B40) // Ultra-dim locked slot (alpha = 0.2)
                isEarned -> Color(0xFFFFD600)    // Glowing gold/amber filled star
                else -> Color(0xFF1F2B40)        // Dim hollow dark-slate outline for unearned
            }

            Text(
                text = if (isEarned) "★" else "☆",
                color = starColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun HolographicStageCallout(
    node: LevelNodeSpec,
    progress: LevelProgressRecord,
    isCurrentActive: Boolean,
    sectorColor: Color,
    onClick: () -> Unit
) {
    val isOnRight = node.normalizedX < 0.5f

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = BiasAlignment(
            horizontalBias = if (isOnRight) (node.normalizedX * 2 - 1) + 0.45f else (node.normalizedX * 2 - 1) - 0.45f,
            verticalBias = 0f
        )
    ) {
        Box(
            modifier = Modifier
                .offset(x = if (isOnRight) 26.dp else (-26).dp)
                .widthIn(max = 146.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xE6060C17))
                .border(
                    1.dp,
                    if (isCurrentActive) sectorColor else Color(0xFF1B2A42),
                    RoundedCornerShape(4.dp)
                )
                .clickable { onClick() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Column {
                Text(
                    text = "%02d // %s".format(Locale.US, node.levelInSector, node.title.uppercase(Locale.US)),
                    color = if (progress.isUnlocked) Color.White else Color(0xFF64748B),
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val statusText = when {
                        progress.isCompleted -> "CLEARED"
                        progress.isUnlocked -> "READY"
                        else -> "LOCKED"
                    }
                    val statusColor = when {
                        progress.isCompleted -> Color(0xFF00FF66)
                        progress.isUnlocked -> sectorColor
                        else -> Color(0xFFFF0055)
                    }
                    Text(
                        text = "● $statusText",
                        color = statusColor,
                        fontSize = 7.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 5. FLOATING BOTTOM QUICK DEPLOY COMMAND DOCK
// ---------------------------------------------------------------------------

@Composable
private fun SectorQuickDeployDock(
    focusedNode: LevelNodeSpec,
    progress: LevelProgressRecord,
    sectorColor: Color,
    onDeployClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bp = remember(focusedNode) {
        AdventureSectorRegistry.getLevelBlueprint(focusedNode.levelNumber)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0xF2030711), Color(0xFE030711))
                )
            )
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CutCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(Color(0xF2080E1C))
                .border(
                    1.5.dp,
                    Brush.horizontalGradient(listOf(sectorColor, Color(0xFF1B2A42))),
                    CutCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "SECTOR 0%d PROTOCOL".format(Locale.US, bp.sectorId),
                            color = sectorColor,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (s in 1..3) {
                                Text(
                                    text = if (progress.starsEarned >= s) "★" else "☆",
                                    color = if (progress.starsEarned >= s) Color(0xFFFFD600) else Color(0xFF1F2B40),
                                    fontSize = 9.sp
                                )
                            }
                        }
                    }

                    Text(
                        text = "STAGE %02d // %s".format(Locale.US, focusedNode.levelInSector, bp.stageName.uppercase(Locale.US)),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = bp.directive.uppercase(Locale.US),
                        color = Color(0xFFB0BEC5),
                        fontSize = 8.5.sp,
                        lineHeight = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier
                        .clip(CyberChamferShape)
                        .background(if (progress.isUnlocked) sectorColor else Color(0xFF1F2B40))
                        .clickable(enabled = progress.isUnlocked) {
                            SfxManager.playSfx(SfxType.UI_CONFIRM)
                            onDeployClick()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (progress.isUnlocked) "▶ DEPLOY STAGE %02d".format(Locale.US, focusedNode.levelInSector) else "🔒 LOCKED",
                        color = if (progress.isUnlocked) Color(0xFF030711) else Color(0xFF64748B),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
    }
}
