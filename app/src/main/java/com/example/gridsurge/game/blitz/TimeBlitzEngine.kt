package com.example.gridsurge.game.blitz

import com.example.gridsurge.game.blitz.model.BlitzEngineState
import com.example.gridsurge.game.blitz.model.BlitzPhase
import com.example.gridsurge.game.blitz.model.FeverExtensionResult
import com.example.gridsurge.game.blitz.model.TimeBlitzState

data class BlitzMoveResult(
    val scoreDelta: Long,
    val isFeverTriggered: Boolean,
    val timeRefundSec: Float
)

class TimeBlitzEngine(val initialTimeSec: Float = 90.0f) {

    private var _score: Long = 0L
    var secondsRemaining: Float = initialTimeSec
        private set
    var feverMeter: Float = 0.0f
        private set
    var isFeverActive: Boolean = false
        private set
    private var currentMultiplier: Int = 1
    private var linesClearedTotal: Int = 0
    private var piecesPlacedTotal: Int = 0
    private var maxComboStreak: Int = 0
    private var totalTimeRefundedSec: Int = 0
    private var feverUptimeSeconds: Float = 0.0f
    private var phase: BlitzPhase = BlitzPhase.ACTIVE_RUN
    private var engineState: BlitzEngineState = BlitzEngineState.ACTIVE_RUN
    private var lastScoreDelta: Long = 0L
    private var hasTriggeredCriticalChrono: Boolean = false

    val state: TimeBlitzState
        get() = TimeBlitzState(
            score = _score,
            secondsRemaining = secondsRemaining,
            initialTimeSec = initialTimeSec,
            feverMeter = feverMeter,
            isFeverActive = isFeverActive,
            currentMultiplier = currentMultiplier,
            linesClearedTotal = linesClearedTotal,
            piecesPlacedTotal = piecesPlacedTotal,
            maxComboStreak = maxComboStreak,
            totalTimeRefundedSec = totalTimeRefundedSec,
            feverUptimeSeconds = feverUptimeSeconds,
            phase = phase,
            engineState = engineState
        )

    val blitzScore: Long get() = _score
    val lastMoveScoreDelta: Long get() = lastScoreDelta
    val isTimeExpired: Boolean get() = phase == BlitzPhase.SESSION_COMPLETE || engineState == BlitzEngineState.TIME_EXPIRED

    var onFeverActivated: (() -> Unit)? = null
    var onFeverDeactivated: (() -> Unit)? = null
    var onFeverExtended: ((FeverExtensionResult) -> Unit)? = null
    var onChronoRefundAwarded: ((secondsAwarded: Int) -> Unit)? = null
    var onCriticalChronoEntered: (() -> Unit)? = null
    var onTimeExpired: (() -> Unit)? = null

    private val feverDrainRatePerSec = 0.125f // Base: 1.0 / 8.0s duration

    fun startBlitz() {
        _score = 0L
        secondsRemaining = initialTimeSec
        feverMeter = 0.0f
        isFeverActive = false
        currentMultiplier = 1
        linesClearedTotal = 0
        piecesPlacedTotal = 0
        maxComboStreak = 0
        totalTimeRefundedSec = 0
        feverUptimeSeconds = 0.0f
        phase = BlitzPhase.ACTIVE_RUN
        engineState = BlitzEngineState.ACTIVE_RUN
        lastScoreDelta = 0L
        hasTriggeredCriticalChrono = false
    }

    fun update(dt: Float) {
        if (engineState == BlitzEngineState.TIME_EXPIRED || engineState == BlitzEngineState.IDLE) return

        val newTime = secondsRemaining - dt
        var newFever = feverMeter
        var isFever = isFeverActive
        var uptimeAcc = feverUptimeSeconds

        // 1. Accumulate Fever Uptime and Drain Gauge
        if (isFever) {
            uptimeAcc += dt
            newFever = (newFever - (feverDrainRatePerSec * dt)).coerceAtLeast(0f)

            if (newFever <= 0f) {
                isFever = false
                newFever = 0f
                onFeverDeactivated?.invoke()
            }
        }

        // 2. Resolve Global Engine State
        val newPhase = when {
            newTime <= 0f -> BlitzPhase.SESSION_COMPLETE
            isFever -> BlitzPhase.FEVER_OVERDRIVE
            newTime <= 15.0f -> {
                if (!hasTriggeredCriticalChrono) {
                    hasTriggeredCriticalChrono = true
                    onCriticalChronoEntered?.invoke()
                }
                BlitzPhase.CRITICAL_CHRONO
            }
            else -> BlitzPhase.ACTIVE_RUN
        }

        val newEngineState = when {
            newTime <= 0f -> BlitzEngineState.TIME_EXPIRED
            isFever -> BlitzEngineState.FEVER_ACTIVE
            newTime <= 15.0f -> BlitzEngineState.CRITICAL_CHRONO
            else -> BlitzEngineState.ACTIVE_RUN
        }

        if (newTime <= 0f) {
            secondsRemaining = 0f
            feverMeter = 0f
            isFeverActive = false
            feverUptimeSeconds = uptimeAcc
            currentMultiplier = 1
            phase = BlitzPhase.SESSION_COMPLETE
            engineState = BlitzEngineState.TIME_EXPIRED
            onTimeExpired?.invoke()
            return
        }

        secondsRemaining = newTime
        feverMeter = newFever
        isFeverActive = isFever
        feverUptimeSeconds = uptimeAcc
        currentMultiplier = if (isFever) 3 else 1
        phase = newPhase
        engineState = newEngineState
    }

    fun updateFrame(dtSec: Float): BlitzPhase {
        update(dtSec)
        return phase
    }

    /**
     * Line-Clear Evaluator:
     * Handles both initial Fever charge AND active Fever extensions (Overdrive Siphon Rule).
     */
    fun onLinesCleared(lines: Int, currentStreak: Int, pulseBonusPoints: Int = 0): Int {
        if (lines <= 0) {
            lastScoreDelta = 0L
            return 0
        }

        // 1. Chrono Refund for the Match Timer
        var matchSecondsRefund = when (lines) {
            2 -> 2
            3 -> 4
            else -> if (lines >= 4) 7 else 0
        }
        if (currentStreak >= 4) matchSecondsRefund += 1

        val updatedMatchTime = (secondsRemaining + matchSecondsRefund).coerceAtMost(99.0f)
        var updatedFever = feverMeter
        var feverActivatedThisTurn = false

        // 2. Resolve Fever Meter & Overdrive Extension
        if (isFeverActive) {
            // === FEVER EXTENSION LOGIC (OVERDRIVE SIPHON FORMULA) ===
            // 1 line = +25% (+2.0s), 2 lines = +50% (+4.0s), 3+ lines = +75% (+6.0s)
            val extensionCharge = when (lines) {
                1 -> 0.25f + (currentStreak * 0.03f)
                2 -> 0.50f + (currentStreak * 0.05f)
                else -> 0.75f + (currentStreak * 0.06f)
            }

            updatedFever = (updatedFever + extensionCharge).coerceAtMost(1.0f)
            val addedSeconds = extensionCharge / feverDrainRatePerSec

            val tag = if (lines >= 2) "+${addedSeconds.toInt()}s OVERDRIVE!" else "+${addedSeconds.toInt()}s FEVER EXTEND"
            onFeverExtended?.invoke(
                FeverExtensionResult(
                    secondsAdded = addedSeconds,
                    resultingMeter = updatedFever,
                    comboStreak = currentStreak,
                    displayTag = tag
                )
            )
        } else {
            // === NORMAL CHARGE TO TRIGGER FEVER ===
            val normalCharge = (lines * 0.22f) + (currentStreak * 0.05f)
            updatedFever = (updatedFever + normalCharge).coerceAtMost(1.0f)

            if (updatedFever >= 1.0f) {
                feverActivatedThisTurn = true
                updatedFever = 1.0f
            }
        }

        val basePoints = when (lines) {
            1 -> 100L
            2 -> 300L
            3 -> 700L
            4 -> 1500L
            else -> (lines * 400L)
        }
        val multiplier = if (isFeverActive || feverActivatedThisTurn) 3.0f else 1.0f
        val comboMultiplier = 1.0f + (currentStreak * 0.25f)
        val scoreDelta = (basePoints * multiplier * comboMultiplier).toLong() + pulseBonusPoints.toLong()
        lastScoreDelta = scoreDelta

        if (matchSecondsRefund > 0) {
            onChronoRefundAwarded?.invoke(matchSecondsRefund)
        }

        _score += scoreDelta
        secondsRemaining = updatedMatchTime
        feverMeter = updatedFever
        isFeverActive = isFeverActive || feverActivatedThisTurn
        linesClearedTotal += lines
        maxComboStreak = maxOf(maxComboStreak, currentStreak)
        totalTimeRefundedSec += matchSecondsRefund
        currentMultiplier = if (isFeverActive) 3 else 1

        if (updatedMatchTime > 0f && isTimeExpired) {
            phase = if (isFeverActive) BlitzPhase.FEVER_OVERDRIVE else BlitzPhase.CRITICAL_CHRONO
            engineState = if (isFeverActive) BlitzEngineState.FEVER_ACTIVE else BlitzEngineState.CRITICAL_CHRONO
        }

        if (feverActivatedThisTurn) {
            onFeverActivated?.invoke()
        }

        return matchSecondsRefund
    }

    fun onMoveResolved(linesCleared: Int, comboStreak: Int): BlitzMoveResult {
        if (linesCleared <= 0) {
            lastScoreDelta = 0L
        }
        val secondsRefund = onLinesCleared(linesCleared, comboStreak)
        return BlitzMoveResult(_score, isFeverActive, secondsRefund.toFloat())
    }

    fun onPieceCommitted() {
        piecesPlacedTotal += 1
    }

    fun reset() {
        startBlitz()
    }
}
