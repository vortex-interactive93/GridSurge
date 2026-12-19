package com.example.gridsurge.ui.replay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.replay.MatchReplayData
import com.example.gridsurge.game.replay.ReplayMove
import com.example.gridsurge.game.share.CyberShareCardGenerator
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ReplayTheaterScreen(
    replayData: MatchReplayData,
    initialMoveIndex: Int? = null,
    onClose: () -> Unit
) {
    val lastMoveTimestampMs = maxOf(
        replayData.playerMoves.lastOrNull()?.timestampMs ?: 0L,
        replayData.rivalMoves.lastOrNull()?.timestampMs ?: 0L
    )
    val totalDurationMs = maxOf(
        replayData.matchDurationSec * 1000L,
        lastMoveTimestampMs + 1200L
    ).coerceAtLeast(1000L)

    val bestTurn = remember(replayData) { replayData.resolveBestTurn() }
    val peakLeadInMs = remember(replayData, bestTurn, totalDurationMs) {
        bestTurn?.let { summary ->
            val targetMs = summary.timestampMs
            val prevMs = if (summary.turnIndex > 0) {
                replayData.playerMoves.getOrNull(summary.turnIndex - 1)?.timestampMs ?: 0L
            } else {
                0L
            }
            (targetMs - 260L).coerceAtLeast(prevMs).coerceIn(0L, totalDurationMs)
        } ?: 0L
    }

    val initialPlaybackTimeMs = remember(replayData, initialMoveIndex, peakLeadInMs, totalDurationMs) {
        if (initialMoveIndex != null && initialMoveIndex in replayData.playerMoves.indices) {
            val targetMs = replayData.playerMoves[initialMoveIndex].timestampMs
            val prevMs = if (initialMoveIndex > 0) {
                replayData.playerMoves[initialMoveIndex - 1].timestampMs
            } else {
                0L
            }
            (targetMs - 260L).coerceAtLeast(prevMs).coerceIn(0L, totalDurationMs)
        } else {
            0L
        }
    }

    var currentPlaybackTimeMs by remember(replayData.matchId, initialMoveIndex) {
        mutableLongStateOf(initialPlaybackTimeMs)
    }
    var isPlaying by remember { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    // Playback loop
    LaunchedEffect(isPlaying, playbackSpeed, totalDurationMs) {
        val frameIntervalMs = 33L // ~30 FPS timeline refresh
        while (isPlaying) {
            delay(frameIntervalMs)
            currentPlaybackTimeMs = (currentPlaybackTimeMs + (frameIntervalMs * playbackSpeed).toLong())
            if (currentPlaybackTimeMs >= totalDurationMs) {
                currentPlaybackTimeMs = totalDurationMs
                isPlaying = false
            }
        }
    }

    // Reconstruct board states and telemetry at the current timestamp
    val playerActiveMoves = remember(currentPlaybackTimeMs, replayData) {
        replayData.playerMoves.filter { it.timestampMs <= currentPlaybackTimeMs }
    }
    val rivalActiveMoves = remember(currentPlaybackTimeMs, replayData) {
        replayData.rivalMoves.filter { it.timestampMs <= currentPlaybackTimeMs }
    }

    val currentPlayerScore = playerActiveMoves.lastOrNull()?.scoreAfterMove ?: 0L
    val currentRivalScore = rivalActiveMoves.lastOrNull()?.scoreAfterMove ?: 0L
    val lastMove = playerActiveMoves.lastOrNull()
    val currentMoveIndex = playerActiveMoves.size - 1
    val isAtPeakTurn = bestTurn != null && currentMoveIndex == bestTurn.turnIndex
    val hasRivalDuel = replayData.gameMode == "BLITZ_CLASH" ||
        replayData.rivalMoves.isNotEmpty() ||
        replayData.finalRivalScore > 0L

    // 8x8 Board Reconstruction
    val gridState = remember(playerActiveMoves) {
        reconstructGrid(playerActiveMoves)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF03070E))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // --- 1. HEADER & META ---
            val context = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialMoveIndex != null) "NEURAL HIGHLIGHT // PEAK TURN" else "NEURAL REPLAY THEATER",
                        color = if (initialMoveIndex != null) Color(0xFFFFD700) else Color(0xFF00E5FF),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "${replayData.gameMode.replace('_', ' ')} // ID ${replayData.matchId.take(12)}",
                        color = Color(0xFF8090A0),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (bestTurn != null) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x2BFFD700))
                            .border(1.dp, Color(0xFFFFD700).copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                            .clickable {
                                val peakMove = replayData.playerMoves.getOrNull(bestTurn.turnIndex) ?: return@clickable
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                val prePeakGrid = reconstructGrid(replayData.playerMoves.take(bestTurn.turnIndex))
                                CyberShareCardGenerator.generateAndSharePeakTurnCard(
                                    context = context,
                                    modeLabel = replayData.gameMode.replace('_', ' '),
                                    prePeakGrid = prePeakGrid,
                                    peakOffsets = peakMove.occupiedOffsets,
                                    targetRow = peakMove.targetRow,
                                    targetCol = peakMove.targetCol,
                                    peakColorInt = peakMove.colorInt,
                                    peakPoints = bestTurn.pointsScored,
                                    linesCleared = bestTurn.linesCleared,
                                    comboStreak = bestTurn.comboStreak,
                                    finalScore = replayData.finalPlayerScore
                                )
                            }
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Peak Turn",
                            tint = Color(0xFFFFD700),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "SHARE",
                            color = Color(0xFFFFD700),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                IconButton(
                    onClick = {
                        SfxManager.playBackAction()
                        onClose()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Replay",
                        tint = Color(0xFF00E5FF)
                    )
                }
            }

            // --- 2. LIVE TELEMETRY BAR ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "YOU: ${String.format(Locale.US, "%,d", currentPlayerScore)}",
                        color = Color(0xFF00E5FF),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    if (hasRivalDuel) {
                        Text(
                            text = "RIVAL: ${String.format(Locale.US, "%,d", currentRivalScore)}",
                            color = Color(0xFFFF0055),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    } else if (bestTurn != null) {
                        Text(
                            text = "PEAK: +${String.format(Locale.US, "%,d", bestTurn.pointsScored)} (${bestTurn.linesCleared}L)",
                            color = Color(0xFFFFD700),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (hasRivalDuel) {
                    Spacer(modifier = Modifier.height(6.dp))

                // Momentum Delta Rail
                val delta = (currentPlayerScore - currentRivalScore).coerceIn(-3000L, 3000L)
                val railNormalized = (delta + 3000f) / 6000f

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                ) {
                    drawRoundRect(
                        color = Color(0xFF101B2B),
                        size = size,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    val pinX = size.width * railNormalized
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF00E5FF), Color(0xFF007799))),
                        topLeft = Offset(0f, 0f),
                        size = Size(pinX, size.height)
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF990033), Color(0xFFFF0055))),
                        topLeft = Offset(pinX, 0f),
                        size = Size(size.width - pinX, size.height)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 6.dp.toPx(),
                        center = Offset(pinX, size.height / 2f)
                    )
                }

                    Spacer(modifier = Modifier.height(4.dp))

                    val trueDelta = currentPlayerScore - currentRivalScore
                    Text(
                        text = if (trueDelta >= 0) "[ +$trueDelta LEAD ]" else "[ $trueDelta DEFICIT ]",
                        color = if (trueDelta >= 0) Color(0xFF00E5FF) else Color(0xFFFF0055),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // --- 3. REPLAY BOARD CANVAS (8x8 Grid) ---
            ReplayBoardGrid(gridState = gridState)

            // Last Event Action Pill
            val pillBorderColors = if (isAtPeakTurn) {
                listOf(Color(0xFFFFD700), Color(0xFFFF6D00))
            } else {
                listOf(Color(0xFF00E5FF), Color(0xFFEA80FC))
            }
            Surface(
                color = if (isAtPeakTurn) Color(0xFF1F1604) else Color(0xFF0F1B2C),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Brush.horizontalGradient(pillBorderColors)),
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                val pillText = when {
                    lastMove == null -> "MATCH INITIALIZED"
                    isAtPeakTurn -> "★ PEAK SURGE MOVE #${playerActiveMoves.size} // ${lastMove.linesCleared}L (x${lastMove.comboStreak})"
                    lastMove.linesCleared > 0 -> "MOVE #${playerActiveMoves.size} // ${lastMove.linesCleared} LINE CLEAR! (x${lastMove.comboStreak})"
                    else -> "MOVE #${playerActiveMoves.size} // DROP"
                }
                Text(
                    text = pillText,
                    color = if (isAtPeakTurn) Color(0xFFFFD700) else Color.White,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isAtPeakTurn) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            // --- 4. PLAYBACK CONTROLS & TIMELINE ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF070F1E), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Time Readout
                val currentSec = currentPlaybackTimeMs / 1000
                val totalSec = totalDurationMs / 1000
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", currentSec / 60, currentSec % 60),
                        color = Color(0xFF00E5FF),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60),
                        color = Color(0xFF8090A0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }

                // Interactive Scrub Slider
                Slider(
                    value = currentPlaybackTimeMs.toFloat(),
                    onValueChange = {
                        isPlaying = false
                        currentPlaybackTimeMs = it.toLong()
                    },
                    valueRange = 0f..totalDurationMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF00E5FF),
                        activeTrackColor = Color(0xFF00E5FF),
                        inactiveTrackColor = Color(0xFF16253B)
                    )
                )

                // Control Buttons: Restart, Peak Jump (if available), Play/Pause, Speed Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Reset / Jump to Start
                    TextButton(
                        onClick = {
                            currentPlaybackTimeMs = 0L
                            isPlaying = true
                        }
                    ) {
                        Text("RESTART", color = Color(0xFF8090A0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    if (bestTurn != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF1F1604),
                            border = BorderStroke(1.dp, Color(0xFFFFD700).copy(alpha = 0.7f)),
                            modifier = Modifier.clickable {
                                currentPlaybackTimeMs = peakLeadInMs
                                isPlaying = true
                            }
                        ) {
                            Text(
                                text = "★ PEAK",
                                color = Color(0xFFFFD700),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Play / Pause FAB
                    IconButton(
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF00E5FF), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.Black
                        )
                    }

                    // 1x / 2x / 4x Speed Multiplier Toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF101B2B),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.clickable {
                            playbackSpeed = when (playbackSpeed) {
                                1.0f -> 2.0f
                                2.0f -> 4.0f
                                else -> 1.0f
                            }
                        }
                    ) {
                        Text(
                            text = "${playbackSpeed.toInt()}x SPEED",
                            color = Color(0xFF00E5FF),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reconstructs the exact 8x8 grid color layout by placing full polyominoes
 * with their captured colors and sweeping cleared lines sequentially.
 */
fun reconstructGrid(moves: List<ReplayMove>): IntArray {
    val grid = IntArray(64) { 0 }

    for (move in moves) {
        // 1. Place every cell belonging to the polyomino with its original theme color
        for ((dr, dc) in move.occupiedOffsets) {
            val r = move.targetRow + dr
            val c = move.targetCol + dc
            if (r in 0 until 8 && c in 0 until 8) {
                grid[r * 8 + c] = move.colorInt
            }
        }

        // 2. Identify all completed rows & columns simultaneously
        val rowsToClear = mutableListOf<Int>()
        val colsToClear = mutableListOf<Int>()

        for (r in 0 until 8) {
            if ((0 until 8).all { c -> grid[r * 8 + c] != 0 }) {
                rowsToClear.add(r)
            }
        }
        for (c in 0 until 8) {
            if ((0 until 8).all { r -> grid[r * 8 + c] != 0 }) {
                colsToClear.add(c)
            }
        }

        // 3. Clear intersecting full lines
        for (r in rowsToClear) {
            for (c in 0 until 8) {
                grid[r * 8 + c] = 0
            }
        }
        for (c in colsToClear) {
            for (r in 0 until 8) {
                grid[r * 8 + c] = 0
            }
        }
    }

    return grid
}

@Composable
fun ReplayBoardGrid(
    gridState: IntArray,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(320.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(2.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .background(Color(0xFF060D1A)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellSize = size.width / 8f
            val padding = 2.dp.toPx()
            val tileSize = cellSize - (padding * 2)

            // 1. Draw Empty Slot Backgrounds
            for (r in 0 until 8) {
                for (c in 0 until 8) {
                    drawRoundRect(
                        color = Color(0xFF0A1526),
                        topLeft = Offset(c * cellSize + padding, r * cellSize + padding),
                        size = Size(tileSize, tileSize),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }

            // 2. Draw Multi-Colored Blocks with Beveled Outlines
            for (r in 0 until 8) {
                for (c in 0 until 8) {
                    val colorInt = gridState[r * 8 + c]
                    if (colorInt != 0) {
                        val baseColor = Color(colorInt)
                        val tileTopLeft = Offset(c * cellSize + padding, r * cellSize + padding)

                        // Main Block Fill
                        drawRoundRect(
                            color = baseColor,
                            topLeft = tileTopLeft,
                            size = Size(tileSize, tileSize),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )

                        // Inner Beveled Highlight (Gives Depth to Polyomino Shapes)
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.35f),
                            topLeft = tileTopLeft,
                            size = Size(tileSize, tileSize),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            style = Stroke(width = 1.5.dp.toPx())
                        )

                        // Outer Glow Ring
                        drawRoundRect(
                            color = baseColor.copy(alpha = 0.5f),
                            topLeft = Offset(c * cellSize + 0.5f, r * cellSize + 0.5f),
                            size = Size(cellSize - 1f, cellSize - 1f),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}
