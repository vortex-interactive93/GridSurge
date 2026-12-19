package com.example.gridsurge.game.replay

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ReplayMove(
    val timestampMs: Long,
    val slotIndex: Int,
    val shapeId: Int,
    val targetRow: Int,
    val targetCol: Int,
    val occupiedOffsets: List<Pair<Int, Int>>,
    val colorInt: Int,
    val linesCleared: Int,
    val scoreAfterMove: Long,
    val comboStreak: Int
)

data class BestTurnSummary(
    val turnIndex: Int,
    val timestampMs: Long,
    val pointsScored: Long,
    val linesCleared: Int,
    val comboStreak: Int
)

data class MatchReplayData(
    val matchId: String,
    val matchSeed: Long,
    val gameMode: String,
    val matchDurationSec: Int,
    val finalPlayerScore: Long,
    val finalRivalScore: Long,
    val isVictory: Boolean,
    val playerMoves: List<ReplayMove>,
    val rivalMoves: List<ReplayMove>,
    val bestTurnIndex: Int = -1,
    val bestTurnPoints: Long = 0L,
    val bestTurnLines: Int = 0,
    val bestTurnCombo: Int = 1
) {
    /**
     * Resolves the highest-scoring turn, computing dynamically for legacy/deserialized payloads.
     */
    fun resolveBestTurn(): BestTurnSummary? {
        if (playerMoves.isEmpty()) return null
        if (bestTurnIndex in playerMoves.indices && bestTurnPoints > 0L) {
            val move = playerMoves[bestTurnIndex]
            return BestTurnSummary(
                turnIndex = bestTurnIndex,
                timestampMs = move.timestampMs,
                pointsScored = bestTurnPoints,
                linesCleared = bestTurnLines.coerceAtLeast(move.linesCleared),
                comboStreak = bestTurnCombo.coerceAtLeast(move.comboStreak)
            )
        }
        var prevScore = 0L
        var bestIdx = 0
        var bestPts = -1L
        var bestLines = 0
        var bestCombo = 1
        playerMoves.forEachIndexed { idx, move ->
            val delta = (move.scoreAfterMove - prevScore).coerceAtLeast(0L)
            prevScore = move.scoreAfterMove
            val better = delta > bestPts ||
                (delta == bestPts && (move.linesCleared > bestLines ||
                    (move.linesCleared == bestLines && move.comboStreak > bestCombo)))
            if (better) {
                bestIdx = idx
                bestPts = delta
                bestLines = move.linesCleared
                bestCombo = move.comboStreak
            }
        }
        val chosen = playerMoves[bestIdx]
        return BestTurnSummary(
            turnIndex = bestIdx,
            timestampMs = chosen.timestampMs,
            pointsScored = bestPts.coerceAtLeast(0L),
            linesCleared = chosen.linesCleared,
            comboStreak = chosen.comboStreak
        )
    }
    /**
     * Serializes telemetry into a compressed Base64 string for 1-tap deep links or clipboard sharing (~1.5 KB).
     */
    fun toReplayCode(): String {
        val root = JSONObject().apply {
            put("id", matchId)
            put("seed", matchSeed)
            put("mode", gameMode)
            put("dur", matchDurationSec)
            put("pScore", finalPlayerScore)
            put("rScore", finalRivalScore)
            put("win", isVictory)

            val pMovesArray = JSONArray()
            playerMoves.forEach { move ->
                pMovesArray.put(JSONArray().apply {
                    put(move.timestampMs)
                    put(move.slotIndex)
                    put(move.shapeId)
                    put(move.targetRow)
                    put(move.targetCol)
                    
                    val offsetsArr = JSONArray()
                    move.occupiedOffsets.forEach { (dr, dc) ->
                        offsetsArr.put(dr)
                        offsetsArr.put(dc)
                    }
                    put(offsetsArr)
                    
                    put(move.colorInt)
                    put(move.linesCleared)
                    put(move.scoreAfterMove)
                    put(move.comboStreak)
                })
            }
            put("pMoves", pMovesArray)

            val rMovesArray = JSONArray()
            rivalMoves.forEach { move ->
                rMovesArray.put(JSONArray().apply {
                    put(move.timestampMs)
                    put(move.slotIndex)
                    put(move.shapeId)
                    put(move.targetRow)
                    put(move.targetCol)

                    val offsetsArr = JSONArray()
                    move.occupiedOffsets.forEach { (dr, dc) ->
                        offsetsArr.put(dr)
                        offsetsArr.put(dc)
                    }
                    put(offsetsArr)

                    put(move.colorInt)
                    put(move.linesCleared)
                    put(move.scoreAfterMove)
                    put(move.comboStreak)
                })
            }
            put("rMoves", rMovesArray)
        }

        return Base64.encodeToString(root.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    companion object {
        fun fromReplayCode(code: String): MatchReplayData? {
            return try {
                val jsonStr = String(Base64.decode(code, Base64.DEFAULT), Charsets.UTF_8)
                val root = JSONObject(jsonStr)

                val pMovesList = mutableListOf<ReplayMove>()
                val pArray = root.getJSONArray("pMoves")
                for (i in 0 until pArray.length()) {
                    val m = pArray.getJSONArray(i)
                    
                    val offArr = m.getJSONArray(5)
                    val offsets = mutableListOf<Pair<Int, Int>>()
                    for (j in 0 until offArr.length() step 2) {
                        offsets.add(offArr.getInt(j) to offArr.getInt(j+1))
                    }

                    pMovesList.add(
                        ReplayMove(
                            timestampMs = m.getLong(0),
                            slotIndex = m.getInt(1),
                            shapeId = m.getInt(2),
                            targetRow = m.getInt(3),
                            targetCol = m.getInt(4),
                            occupiedOffsets = offsets,
                            colorInt = m.getInt(6),
                            linesCleared = m.getInt(7),
                            scoreAfterMove = m.getLong(8),
                            comboStreak = m.getInt(9)
                        )
                    )
                }

                val rMovesList = mutableListOf<ReplayMove>()
                val rArray = root.getJSONArray("rMoves")
                for (i in 0 until rArray.length()) {
                    val m = rArray.getJSONArray(i)

                    val offArr = m.getJSONArray(5)
                    val offsets = mutableListOf<Pair<Int, Int>>()
                    for (j in 0 until offArr.length() step 2) {
                        offsets.add(offArr.getInt(j) to offArr.getInt(j+1))
                    }

                    rMovesList.add(
                        ReplayMove(
                            timestampMs = m.getLong(0),
                            slotIndex = m.getInt(1),
                            shapeId = m.getInt(2),
                            targetRow = m.getInt(3),
                            targetCol = m.getInt(4),
                            occupiedOffsets = offsets,
                            colorInt = m.getInt(6),
                            linesCleared = m.getInt(7),
                            scoreAfterMove = m.getLong(8),
                            comboStreak = m.getInt(9)
                        )
                    )
                }

                MatchReplayData(
                    matchId = root.getString("id"),
                    matchSeed = root.getLong("seed"),
                    gameMode = root.getString("mode"),
                    matchDurationSec = root.getInt("dur"),
                    finalPlayerScore = root.getLong("pScore"),
                    finalRivalScore = root.getLong("rScore"),
                    isVictory = root.getBoolean("win"),
                    playerMoves = pMovesList,
                    rivalMoves = rMovesList
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

object MatchTelemetryRecorder {

    private var activeMatchId: String = ""
    private var activeMatchSeed: Long = 0L
    private var activeMode: String = "BLITZ_CLASH"
    private var matchStartTimeMs: Long = 0L
    private var isRecording: Boolean = false

    private val playerMoveBuffer = mutableListOf<ReplayMove>()
    private val rivalMoveBuffer = mutableListOf<ReplayMove>()
    private var lastRecordedPlayerScore: Long = 0L
    private var trackedBestTurnIndex: Int = -1
    private var trackedBestTurnPoints: Long = 0L
    private var trackedBestTurnLines: Int = 0
    private var trackedBestTurnCombo: Int = 1

    /**
     * Initializes match recording buffer in RAM.
     */
    fun startSession(matchSeed: Long, gameMode: String = "BLITZ_CLASH") {
        reset()
        activeMatchId = UUID.randomUUID().toString()
        activeMatchSeed = matchSeed
        activeMode = gameMode
        matchStartTimeMs = System.currentTimeMillis()
        isRecording = true
    }

    /**
     * Records a player polyomino placement.
     */
    fun logPlayerMove(
        slotIndex: Int,
        shapeId: Int,
        targetRow: Int,
        targetCol: Int,
        occupiedOffsets: List<Pair<Int, Int>>,
        colorInt: Int,
        linesCleared: Int,
        scoreAfterMove: Long,
        comboStreak: Int
    ) {
        if (!isRecording) return
        val offsetMs = (System.currentTimeMillis() - matchStartTimeMs).coerceAtLeast(0L)
        val turnIndex = playerMoveBuffer.size
        val turnPoints = (scoreAfterMove - lastRecordedPlayerScore).coerceAtLeast(0L)
        lastRecordedPlayerScore = maxOf(lastRecordedPlayerScore, scoreAfterMove)

        val isBetterTurn = trackedBestTurnIndex < 0 ||
            turnPoints > trackedBestTurnPoints ||
            (turnPoints == trackedBestTurnPoints && (linesCleared > trackedBestTurnLines ||
                (linesCleared == trackedBestTurnLines && comboStreak > trackedBestTurnCombo)))
        if (isBetterTurn) {
            trackedBestTurnIndex = turnIndex
            trackedBestTurnPoints = turnPoints
            trackedBestTurnLines = linesCleared
            trackedBestTurnCombo = comboStreak
        }

        playerMoveBuffer.add(
            ReplayMove(
                timestampMs = offsetMs,
                slotIndex = slotIndex,
                shapeId = shapeId,
                targetRow = targetRow,
                targetCol = targetCol,
                occupiedOffsets = occupiedOffsets,
                colorInt = colorInt,
                linesCleared = linesCleared,
                scoreAfterMove = scoreAfterMove,
                comboStreak = comboStreak
            )
        )
    }

    /**
     * Records a simulated or live rival action.
     */
    fun logRivalMove(
        slotIndex: Int,
        shapeId: Int,
        targetRow: Int,
        targetCol: Int,
        occupiedOffsets: List<Pair<Int, Int>>,
        colorInt: Int,
        linesCleared: Int,
        scoreAfterMove: Long,
        comboStreak: Int
    ) {
        if (!isRecording) return
        val offsetMs = (System.currentTimeMillis() - matchStartTimeMs).coerceAtLeast(0L)
        rivalMoveBuffer.add(
            ReplayMove(
                timestampMs = offsetMs,
                slotIndex = slotIndex,
                shapeId = shapeId,
                targetRow = targetRow,
                targetCol = targetCol,
                occupiedOffsets = occupiedOffsets,
                colorInt = colorInt,
                linesCleared = linesCleared,
                scoreAfterMove = scoreAfterMove,
                comboStreak = comboStreak
            )
        )
    }

    /**
     * Captures a non-destructive snapshot of the active recording session for post-match highlight playback.
     */
    fun snapshotCurrentSession(
        finalPlayerScore: Long,
        finalRivalScore: Long = 0L,
        matchDurationSec: Int = 0
    ): MatchReplayData? {
        if (playerMoveBuffer.isEmpty()) return null
        val maxMoveMs = maxOf(
            playerMoveBuffer.lastOrNull()?.timestampMs ?: 0L,
            rivalMoveBuffer.lastOrNull()?.timestampMs ?: 0L
        )
        val elapsedSec = if (matchStartTimeMs > 0L) {
            ((System.currentTimeMillis() - matchStartTimeMs) / 1000L).toInt().coerceAtLeast(1)
        } else 1
        val derivedSec = maxOf(matchDurationSec, ((maxMoveMs + 1200L) / 1000L).toInt(), elapsedSec).coerceAtLeast(1)
        return MatchReplayData(
            matchId = activeMatchId.ifBlank { UUID.randomUUID().toString() },
            matchSeed = activeMatchSeed,
            gameMode = activeMode,
            matchDurationSec = derivedSec,
            finalPlayerScore = finalPlayerScore,
            finalRivalScore = finalRivalScore,
            isVictory = finalPlayerScore >= finalRivalScore,
            playerMoves = playerMoveBuffer.toList(),
            rivalMoves = rivalMoveBuffer.toList(),
            bestTurnIndex = trackedBestTurnIndex,
            bestTurnPoints = trackedBestTurnPoints,
            bestTurnLines = trackedBestTurnLines,
            bestTurnCombo = trackedBestTurnCombo
        )
    }

    /**
     * Finalizes match recording and generates a frozen MatchReplayData payload.
     */
    fun finishSession(
        finalPlayerScore: Long,
        finalRivalScore: Long,
        matchDurationSec: Int = 75
    ): MatchReplayData {
        isRecording = false
        val isVictory = finalPlayerScore >= finalRivalScore
        val maxMoveMs = maxOf(
            playerMoveBuffer.lastOrNull()?.timestampMs ?: 0L,
            rivalMoveBuffer.lastOrNull()?.timestampMs ?: 0L
        )
        val safeDurationSec = maxOf(matchDurationSec, ((maxMoveMs + 1200L) / 1000L).toInt()).coerceAtLeast(1)

        return MatchReplayData(
            matchId = activeMatchId,
            matchSeed = activeMatchSeed,
            gameMode = activeMode,
            matchDurationSec = safeDurationSec,
            finalPlayerScore = finalPlayerScore,
            finalRivalScore = finalRivalScore,
            isVictory = isVictory,
            playerMoves = playerMoveBuffer.toList(),
            rivalMoves = rivalMoveBuffer.toList(),
            bestTurnIndex = trackedBestTurnIndex,
            bestTurnPoints = trackedBestTurnPoints,
            bestTurnLines = trackedBestTurnLines,
            bestTurnCombo = trackedBestTurnCombo
        )
    }

    /**
     * Wipes memory buffer when match is aborted or dismissed without saving.
     */
    fun reset() {
        isRecording = false
        playerMoveBuffer.clear()
        rivalMoveBuffer.clear()
        matchStartTimeMs = 0L
        activeMatchSeed = 0L
        lastRecordedPlayerScore = 0L
        trackedBestTurnIndex = -1
        trackedBestTurnPoints = 0L
        trackedBestTurnLines = 0
        trackedBestTurnCombo = 1
    }
}
