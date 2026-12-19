package com.example.gridsurge.ui.campaign.dialogs

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.campaign.model.CampaignStageNode
import com.example.gridsurge.game.campaign.model.StageHazardType
import com.example.gridsurge.ui.CyberChamferShape
import com.example.gridsurge.ui.modifiers.cyberBorderGlow
import com.example.gridsurge.ui.theme.ChakraPetchFontFamily
import com.example.gridsurge.ui.theme.OrbitronFontFamily
import java.util.Locale

@Composable
fun TacticalStageBriefingDialog(
    stage: CampaignStageNode,
    sectorColor: Color = Color(0xFF00E5FF),
    onDeploy: () -> Unit,
    onDismiss: () -> Unit,
    isNoAdsPurchased: Boolean = false,
    augmentDraftSlot: Int? = null,
    onWatchAdForAugmentDraft: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "deployScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "briefingSheen")
    val sheenProgress by infiniteTransition.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "sheen"
    )

    val isMastered = stage.starsEarned >= 3
    val isCompleted = stage.starsEarned > 0

    val headerBadgeText = when {
        isMastered -> "STATUS: SECURED // ALL DIRECTIVES MASTERED"
        isCompleted -> "STATUS: COMPLETED // ${stage.starsEarned}/3 DIRECTIVES SECURED"
        else -> "THREAT CLASS: BETA // VOLATILITY: HIGH"
    }
    val headerBadgeColor = when {
        isMastered -> Color(0xFF00FF66)
        isCompleted -> Color(0xFFFFD600)
        else -> Color(0xFFFFD600)
    }

    val stageTypeBadgeText = when {
        stage.hazardType == StageHazardType.CORE_ANOMALY_BOSS || stage.stageId % 9 == 0 -> "SECTOR BOSS"
        stage.stageId % 9 == 3 || stage.stageId % 9 == 6 -> "DRAFT STAGE"
        stage.hazardType != StageHazardType.NONE -> stage.hazardType.label
        else -> "STANDARD STAGE"
    }
    val stageTypeBadgeColor = when {
        stage.hazardType == StageHazardType.CORE_ANOMALY_BOSS || stage.stageId % 9 == 0 -> Color(0xFFFF0055)
        stage.stageId % 9 == 3 || stage.stageId % 9 == 6 -> Color(0xFFFFD600)
        stage.hazardType != StageHazardType.NONE -> stage.hazardType.badgeColor
        else -> Color(0xFF00FF66)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xE602050A))
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .cyberBorderGlow(
                        colors = listOf(sectorColor.copy(alpha = 0.8f), sectorColor.copy(alpha = 0.2f)),
                        strokeWidth = 1.5.dp,
                        cornerRadius = 16.dp
                    )
                    .clip(CyberChamferShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xF0091424), Color(0xF003070E))
                        )
                    )
                    .border(1.5.dp, sectorColor.copy(alpha = 0.8f), CyberChamferShape)
            ) {
                // Top radial glow & tactical corner brackets
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height

                    // Faint top radial glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(sectorColor.copy(alpha = 0.22f), Color.Transparent),
                            center = Offset(w / 2f, 0f),
                            radius = w * 0.75f
                        ),
                        center = Offset(w / 2f, 0f),
                        radius = w * 0.75f
                    )

                    // Corner brackets framing the outer chamfered border
                    val chamferInset = 14.dp.toPx()
                    val edgeInset = 6.dp.toPx()
                    val bracketLen = 10.dp.toPx()
                    val bracketStroke = 1.5.dp.toPx()
                    val bracketColor = sectorColor.copy(alpha = 0.7f)

                    // Top-Left bracket
                    drawLine(bracketColor, Offset(chamferInset, edgeInset), Offset(chamferInset + bracketLen, edgeInset), bracketStroke)
                    drawLine(bracketColor, Offset(edgeInset, chamferInset), Offset(edgeInset, chamferInset + bracketLen), bracketStroke)

                    // Top-Right bracket
                    drawLine(bracketColor, Offset(w - chamferInset - bracketLen, edgeInset), Offset(w - chamferInset, edgeInset), bracketStroke)
                    drawLine(bracketColor, Offset(w - edgeInset, chamferInset), Offset(w - edgeInset, chamferInset + bracketLen), bracketStroke)

                    // Bottom-Left bracket
                    drawLine(bracketColor, Offset(chamferInset, h - edgeInset), Offset(chamferInset + bracketLen, h - edgeInset), bracketStroke)
                    drawLine(bracketColor, Offset(edgeInset, h - chamferInset - bracketLen), Offset(edgeInset, h - chamferInset), bracketStroke)

                    // Bottom-Right bracket
                    drawLine(bracketColor, Offset(w - chamferInset - bracketLen, h - edgeInset), Offset(w - chamferInset, h - edgeInset), bracketStroke)
                    drawLine(bracketColor, Offset(w - edgeInset, h - chamferInset - bracketLen), Offset(w - edgeInset, h - chamferInset), bracketStroke)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header: Classified Transmission Badge & Close Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(RoundedCornerShape(1.dp)).background(headerBadgeColor))
                            Text(
                                text = headerBadgeText,
                                color = headerBadgeColor,
                                fontSize = 8.5.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF0F1B2C))
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_BACK)
                                    onDismiss()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF8FA3BF), modifier = Modifier.size(14.dp))
                        }
                    }

                    Text(
                        text = stage.stageTitle,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontFamily = OrbitronFontFamily,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp
                    )

                    // ==================== 1. HOLOGRAPHIC GRID BLUEPRINT PREVIEW ====================
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(82.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC091220))
                            .border(1.dp, Color(0xFF172840), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Micro Wireframe Grid Canvas
                        Canvas(modifier = Modifier.size(66.dp)) {
                            val cells = 8
                            val cellSize = size.width / cells
                            for (r in 0 until cells) {
                                for (c in 0 until cells) {
                                    val isCore = stage.blueprint.initialGlitchCoords.contains(Pair(c, r))
                                    val isObstacle = stage.blueprint.prefilledBlockCoords.contains(Pair(c, r))

                                    val cellBgColor = when {
                                        isCore -> sectorColor.copy(alpha = 0.45f)
                                        isObstacle -> Color(0x66FF0055)
                                        else -> Color(0xFF0D1C2E)
                                    }

                                    val cellBorderColor = when {
                                        isCore -> sectorColor
                                        isObstacle -> Color(0xFFFF0055)
                                        else -> Color(0xFF152A42)
                                    }

                                    drawRoundRect(
                                        color = cellBgColor,
                                        topLeft = Offset(c * cellSize + 1f, r * cellSize + 1f),
                                        size = Size(cellSize - 2f, cellSize - 2f),
                                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                    )

                                    drawRoundRect(
                                        color = cellBorderColor,
                                        topLeft = Offset(c * cellSize + 1f, r * cellSize + 1f),
                                        size = Size(cellSize - 2f, cellSize - 2f),
                                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                                        style = Stroke(width = 0.8.dp.toPx())
                                    )

                                    if (isCore || isObstacle) {
                                        val coreColor = if (isCore) sectorColor else Color(0xFFFF0055)
                                        // Brightened target core glow
                                        drawCircle(
                                            color = coreColor.copy(alpha = 0.6f),
                                            radius = cellSize * 0.55f,
                                            center = Offset(c * cellSize + cellSize / 2f, r * cellSize + cellSize / 2f)
                                        )
                                        drawCircle(
                                            color = coreColor,
                                            radius = cellSize * 0.32f,
                                            center = Offset(c * cellSize + cellSize / 2f, r * cellSize + cellSize / 2f)
                                        )
                                        drawCircle(
                                            color = Color.White,
                                            radius = cellSize * 0.14f,
                                            center = Offset(c * cellSize + cellSize / 2f, r * cellSize + cellSize / 2f)
                                        )
                                    }
                                }
                            }
                        }

                        // Hazard Intel Description & Fixed Badge Text
                        val hazardIntelCopy = when (stage.hazardType) {
                            StageHazardType.CRIMSON_CIPHER -> "Chain a 2x Combo or Dual Clear to decrypt locked Crimson Ciphers."
                            StageHazardType.OBSIDIAN_SLAG -> "High-threat volcanic slag core. Clear surrounding perimeter lines to neutralize catalysts before meltdown."
                            StageHazardType.REPLICATING_GLITCH -> "Replicating glitch anomaly detected. Purge viral nodes before they replicate across the matrix."
                            StageHazardType.CHRONO_LEAK -> "Temporal distortion field active. Complete directives before chrono instability collapses."
                            StageHazardType.CORE_ANOMALY_BOSS -> "Phase 1: Shatter shield pylons. Phase 2: Destroy central anomaly master core."
                            StageHazardType.NONE -> "Standard matrix sector. Fulfill primary directive and maximize surge score efficiency."
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(stageTypeBadgeColor.copy(alpha = 0.2f))
                                    .border(0.6.dp, stageTypeBadgeColor, RoundedCornerShape(3.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stageTypeBadgeText,
                                    color = stageTypeBadgeColor,
                                    fontSize = 7.5.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Text(
                                text = hazardIntelCopy,
                                color = Color(0xFF8FA3BF),
                                fontSize = 8.5.sp,
                                fontFamily = ChakraPetchFontFamily,
                                lineHeight = 11.sp
                            )
                        }
                    }

                    // ==================== 2. STAR DIRECTIVE CARDS ====================
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        stage.objectives.forEach { objective ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (objective.isCompleted) Color(0x3300FF66) else Color(0xFF0A1322))
                                    .border(0.8.dp, if (objective.isCompleted) Color(0xFF00FF66) else Color(0xFF1B2B42), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (objective.isCompleted) Color(0xFFFFD600) else Color(0xFF4A5C74),
                                        modifier = Modifier.size(14.dp).padding(top = 1.dp)
                                    )
                                    Text(
                                        text = objective.description,
                                        color = if (objective.isCompleted) Color.White else Color(0xFF8FA3BF),
                                        fontSize = 9.sp,
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 12.sp
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Text(
                                    text = if (objective.isCompleted) "ACHIEVED" else "+1 ★",
                                    color = if (objective.isCompleted) Color(0xFF00FF66) else Color(0xFF556980),
                                    fontSize = 8.sp,
                                    fontFamily = OrbitronFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Stage High Score Pill
                    if (stage.highScore > 0L) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF0A1424))
                                .border(1.dp, Color(0xFF1B2C45), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "STAGE APEX RECORD",
                                color = Color(0xFF5C8599),
                                fontSize = 8.5.sp,
                                fontFamily = ChakraPetchFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = String.format(Locale.US, "%,d PTS", stage.highScore),
                                color = Color(0xFFFFD600),
                                fontSize = 11.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    // ==================== 3. OPTIONAL PER-SLOT AUGMENT DRAFT BUTTON ====================
                    if (onWatchAdForAugmentDraft != null && augmentDraftSlot != null) {
                        val draftBtnText = if (isNoAdsPurchased) {
                            "⚡ DRAFT AUGMENT SLOT #$augmentDraftSlot"
                        } else {
                            "▶ WATCH AD // DRAFT AUGMENT #$augmentDraftSlot"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .height(42.dp)
                                .clip(CyberChamferShape)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF23133A), Color(0xFF130B24))
                                    )
                                )
                                .border(1.2.dp, Color(0xFFEA80FC), CyberChamferShape)
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM)
                                    onWatchAdForAugmentDraft()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = draftBtnText,
                                color = Color(0xFFF3E5F5),
                                fontSize = 10.sp,
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp,
                                maxLines = 1
                            )
                        }
                    }

                    // ==================== 4. ENGAGE / DEPLOY BUTTON ====================
                    val deployText = if (isCompleted) "RE-ENGAGE STAGE // REPLAY" else "DEPLOY TO SECTOR // ENGAGE"
                    val deployBrush = if (isCompleted) {
                        Brush.horizontalGradient(listOf(Color(0xFFFFD600), Color(0xFFFF9100)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFF00FF66), Color(0xFF008833)))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(CyberChamferShape)
                            .background(deployBrush)
                            .border(1.dp, Color.White.copy(alpha = 0.4f), CyberChamferShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                onDeploy()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val w = size.width
                            val h = size.height
                            val sheenX = w * sheenProgress
                            val sheenW = w * 0.35f
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.38f), Color.Transparent),
                                    start = Offset(sheenX, 0f),
                                    end = Offset(sheenX + sheenW, h)
                                ),
                                size = Size(w, h)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color(0xFF03070E), modifier = Modifier.size(18.dp))
                            Text(
                                text = deployText,
                                color = Color(0xFF03070E),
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
    }
}
