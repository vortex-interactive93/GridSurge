package com.example.gridsurge.game.logic

import android.graphics.Color
import android.os.SystemClock
import androidx.compose.ui.graphics.toArgb
import com.example.gridsurge.core.ClearResult
import com.example.gridsurge.core.GridEngine
import com.example.gridsurge.game.blitz.BlitzPieceSpawner
import com.example.gridsurge.game.blitz.TimeBlitzEngine
import com.example.gridsurge.game.blitz.model.ChronoRefundTier
import com.example.gridsurge.game.fx.JuiceCoordinator

class BlitzModeController(
    private val engine: GridEngine,
    val blitzEngine: TimeBlitzEngine,
    private val juiceCoordinator: JuiceCoordinator
) {
    val spawner = BlitzPieceSpawner()
    var lastMoveScoreDelta: Long = 0L
        private set
    var lastMoveSecondsRefunded: Int = 0
        private set

    fun processMove(
        result: ClearResult,
        comboStreak: Int,
        now: Long = SystemClock.uptimeMillis()
    ): Long {
        blitzEngine.onPieceCommitted()

        if (result.totalLines > 0) {
            val secondsRefund = blitzEngine.onLinesCleared(result.totalLines, comboStreak, result.pulseBonusPoints)
            lastMoveScoreDelta = blitzEngine.lastMoveScoreDelta
            lastMoveSecondsRefunded = secondsRefund
            if (secondsRefund > 0) {
                val tier = when {
                    result.totalLines >= 4 -> ChronoRefundTier.MEGA_BLITZ
                    result.totalLines == 3 -> ChronoRefundTier.TRIPLE_CLEAR
                    result.totalLines == 2 -> ChronoRefundTier.DOUBLE_CLEAR
                    else -> ChronoRefundTier.STREAK_CHRONO
                }
                val topLaneY = juiceCoordinator.boardRect.top + (juiceCoordinator.boardRect.height() * 0.08f)

                juiceCoordinator.spawnPopup(
                    juiceCoordinator.boardRect.centerX(),
                    topLaneY,
                    "+${secondsRefund}s ${tier.tag}",
                    tier.color.toArgb(),
                    now
                )
            }
        } else {
            blitzEngine.onMoveResolved(0, comboStreak)
            lastMoveScoreDelta = 0L
            lastMoveSecondsRefunded = 0
        }

        return blitzEngine.blitzScore
    }

    fun reset() {
        blitzEngine.reset()
        spawner.reset()
        lastMoveScoreDelta = 0L
        lastMoveSecondsRefunded = 0
    }
}
