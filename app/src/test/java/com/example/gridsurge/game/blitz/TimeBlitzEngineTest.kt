package com.example.gridsurge.game.blitz

import com.example.gridsurge.game.blitz.model.BlitzPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeBlitzEngineTest {

    @Test
    fun `3x fever activates on full charge, extends on clears, and decays back to 1x`() {
        val engine = TimeBlitzEngine(initialTimeSec = 90.0f)
        var activatedCount = 0
        var deactivatedCount = 0
        var extendedTags = mutableListOf<String>()

        engine.onFeverActivated = { activatedCount++ }
        engine.onFeverDeactivated = { deactivatedCount++ }
        engine.onFeverExtended = { extendedTags.add(it.displayTag) }
        engine.startBlitz()

        // First 3-line clear at streak 1 -> 3*0.22 + 0.05 = 0.71f (not yet Fever)
        engine.onLinesCleared(lines = 3, currentStreak = 1)
        assertFalse(engine.isFeverActive)
        assertEquals(1, engine.state.currentMultiplier)

        // Second 2-line clear at streak 2 -> +0.44 + 0.10 >= 1.0 -> Fever triggers!
        engine.onLinesCleared(lines = 2, currentStreak = 2)
        assertTrue(engine.isFeverActive)
        assertEquals(1, activatedCount)
        assertEquals(3, engine.state.currentMultiplier)
        assertEquals(1.0f, engine.feverMeter, 0.0001f)

        // Drain 4 seconds -> feverMeter drops from 1.0 to 0.5
        engine.update(4.0f)
        assertTrue(engine.isFeverActive)
        assertEquals(0.5f, engine.feverMeter, 0.001f)

        // 1-line clear during Fever extends meter (+0.25 + 3*0.03 = +0.34 -> 0.84)
        engine.onLinesCleared(lines = 1, currentStreak = 3)
        assertTrue(engine.isFeverActive)
        assertEquals(0.84f, engine.feverMeter, 0.001f)
        assertEquals(1, extendedTags.size)

        // Drain remaining 7 seconds (> 0.84 / 0.125 = 6.72s) -> exits Fever back to 1x
        engine.update(7.0f)
        assertFalse(engine.isFeverActive)
        assertEquals(1, deactivatedCount)
        assertEquals(1, engine.state.currentMultiplier)
        assertEquals(0.0f, engine.feverMeter, 0.0001f)
    }

    @Test
    fun `chrono refunds match line and streak rules cleanly`() {
        val engine = TimeBlitzEngine(initialTimeSec = 90.0f)
        engine.startBlitz()
        engine.update(20.0f) // Drop to 70.0s so refunds don't hit 99s cap

        assertEquals(0, engine.onLinesCleared(lines = 1, currentStreak = 1))
        assertEquals(1, engine.onLinesCleared(lines = 1, currentStreak = 4))
        assertEquals(2, engine.onLinesCleared(lines = 2, currentStreak = 2))
        assertEquals(4, engine.onLinesCleared(lines = 3, currentStreak = 2))
        assertEquals(7, engine.onLinesCleared(lines = 4, currentStreak = 2))
        assertEquals(8, engine.onLinesCleared(lines = 4, currentStreak = 4))
    }

    @Test
    fun `lastMoveScoreDelta tracks exact awarded points including pulseBonusPoints and resets on 0 lines`() {
        val engine = TimeBlitzEngine(initialTimeSec = 90.0f)
        engine.startBlitz()

        // 2 lines (300 base) * 1x * (1 + 2*0.25 = 1.5x) + 350 pulse = 450 + 350 = 800
        engine.onLinesCleared(lines = 2, currentStreak = 2, pulseBonusPoints = 350)
        assertEquals(800L, engine.lastMoveScoreDelta)
        assertEquals(800L, engine.blitzScore)

        // Non-clearing move clears delta without altering total score
        engine.onMoveResolved(linesCleared = 0, comboStreak = 0)
        assertEquals(0L, engine.lastMoveScoreDelta)
        assertEquals(800L, engine.blitzScore)
    }

    @Test
    fun `critical chrono callback fires at most once even across fever transitions below 15 seconds`() {
        val engine = TimeBlitzEngine(initialTimeSec = 20.0f)
        var criticalEnteredCount = 0
        engine.onCriticalChronoEntered = { criticalEnteredCount++ }
        engine.startBlitz()

        // Advance past 15s threshold (to 14s remaining) -> triggers once
        engine.update(6.0f)
        assertEquals(1, criticalEnteredCount)
        assertEquals(BlitzPhase.CRITICAL_CHRONO, engine.state.phase)

        // Activate Fever while under 15s, advance 1s (FEVER_OVERDRIVE), then drain out back below 15s
        engine.onLinesCleared(lines = 4, currentStreak = 4) // triggers Fever
        engine.update(1.0f)
        assertEquals(BlitzPhase.FEVER_OVERDRIVE, engine.state.phase)

        engine.update(8.0f) // Fever ends (~5s remaining, back into CRITICAL_CHRONO)
        assertEquals(BlitzPhase.CRITICAL_CHRONO, engine.state.phase)
        assertEquals(1, criticalEnteredCount)
    }

    @Test
    fun `buzzer beater chrono refund revives expired clock into critical overtime while zero refund keeps expired`() {
        val engine = TimeBlitzEngine(initialTimeSec = 5.0f)
        engine.startBlitz()

        // Run clock down to 00:00
        engine.update(6.0f)
        assertTrue(engine.isTimeExpired)
        assertEquals(0.0f, engine.secondsRemaining, 0.0001f)

        // 1-line clear at streak 1 -> 0s refund: awards score, keeps match expired
        val zeroRefund = engine.onLinesCleared(lines = 1, currentStreak = 1)
        assertEquals(0, zeroRefund)
        assertTrue(engine.isTimeExpired)
        assertEquals(0.0f, engine.secondsRemaining, 0.0001f)
        assertTrue(engine.blitzScore > 0L)

        // 2-line clear (+2s refund) -> revives expired clock into CRITICAL_CHRONO overtime!
        val twoLineRefund = engine.onLinesCleared(lines = 2, currentStreak = 2)
        assertEquals(2, twoLineRefund)
        assertFalse(engine.isTimeExpired)
        assertEquals(2.0f, engine.secondsRemaining, 0.0001f)
        assertEquals(BlitzPhase.CRITICAL_CHRONO, engine.state.phase)
    }
}
