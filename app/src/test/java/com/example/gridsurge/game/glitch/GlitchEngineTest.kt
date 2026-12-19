package com.example.gridsurge.game.glitch

import com.example.gridsurge.game.glitch.model.DailyGlitchMutator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GlitchEngineTest {

    @Test
    fun `initial match starts at full 100 percent purity with 2 catalysts`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(1234L))

        assertEquals(1.0f, engine.purity, 0.0001f)
        assertEquals(2, engine.activeInfections.size)
        assertEquals(1, engine.currentWave)
        assertEquals(0, engine.totalPurgedCount)
    }

    @Test
    fun `ruptured slag spreads only once and never re-deducts purity on later turns`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(42L))
        val grid = IntArray(64)
        engine.activeInfections.keys.forEach { grid[it] = 9 }

        // 3 moves with no line clears -> both initial catalysts rupture on turn 3
        repeat(3) {
            engine.onTurnResolved(emptyList(), emptyList(), grid)
        }

        val purityRightAfterInitialRupture = engine.purity
        // 2 initial catalysts ruptured (-0.12f each) -> 0.76f
        assertEquals(1.0f - (2 * GlitchEngine.RUPTURE_PURITY_PENALTY), purityRightAfterInitialRupture, 0.0001f)
        assertEquals(2, engine.activeInfections.values.count { it.hasRuptured })

        // On Turn 4, newly spawned catalysts have turnsRemaining == 4 (drop to 3),
        // and already-ruptured slag MUST NOT re-spread or deduct purity again.
        val turn4 = engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertTrue(turn4.spreadEvents.isEmpty())
        assertEquals(purityRightAfterInitialRupture, engine.purity, 0.0001f)
    }

    @Test
    fun `adjacent stun adds 1 turn and shields countdown for that turn`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(99L))
        val grid = IntArray(64)
        engine.activeInfections.keys.forEach { grid[it] = 9 }

        val targetIdx = engine.activeInfections.keys.first()
        val cell = engine.activeInfections[targetIdx]!!
        cell.turnsRemaining = 2

        val adjacentIdx = if (targetIdx % 8 > 0) targetIdx - 1 else targetIdx + 1
        val stunned = engine.checkAdjacentContainmentStunIndices(listOf(adjacentIdx))

        assertTrue(targetIdx in stunned)
        assertEquals(3, cell.turnsRemaining)
        assertEquals(InfectionPhase.STUNNED, cell.phase)

        // Turning resolves without decrementing stunned cell's countdown
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(3, cell.turnsRemaining)
    }

    @Test
    fun `purging catalysts restores purity capped at 100 percent and advances wave every 5 purges`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(7L))
        val grid = IntArray(64)
        engine.activeInfections.keys.forEach { grid[it] = 9 }

        // Force 2 ruptures to lower purity to 0.76f
        repeat(3) { engine.onTurnResolved(emptyList(), emptyList(), grid) }
        val loweredPurity = engine.purity
        assertTrue(loweredPurity < 1.0f)

        // Seed 5 active catalysts across row 0 and clear row 0
        for (c in 0 until 5) {
            if (!engine.activeInfections.containsKey(c)) {
                engine.activeInfections[c] = InfectedCell(c)
                grid[c] = 9
            }
        }
        val res = engine.onTurnResolved(listOf(0), emptyList(), grid)

        assertTrue(res.purgedCount >= 5)
        assertTrue(engine.purity > loweredPurity)
        assertTrue(engine.purity <= 1.0f)
        assertTrue(engine.currentWave >= 2)
    }

    @Test
    fun `seeded GlitchPieceSpawner produces identical trays across instances and reset`() {
        val microSizes = listOf(1, 2, 4)
        val tetroSizes = listOf(2, 4, 4, 1)
        val s1 = GlitchPieceSpawner().apply { seed(20261217L) }
        val s2 = GlitchPieceSpawner().apply { seed(20261217L) }

        val firstRun = (0 until 4).map { s1.rollNextTrayPlan(microSizes, tetroSizes, true) }
        val secondRun = (0 until 4).map { s2.rollNextTrayPlan(microSizes, tetroSizes, true) }
        assertEquals(firstRun, secondRun)

        s1.reset()
        val resetRun = (0 until 4).map { s1.rollNextTrayPlan(microSizes, tetroSizes, true) }
        assertEquals(firstRun, resetRun)
    }

    @Test
    fun `DailyGlitchMutator forSeed is deterministic even for negative hashes`() {
        assertEquals(DailyGlitchMutator.forSeed(-987654321L), DailyGlitchMutator.forSeed(-987654321L))
        assertEquals(DailyGlitchMutator.forSeed(-1L), DailyGlitchMutator.forSeed(-1L))
    }

    @Test
    fun `CRYO_LOCK grants 2 turns on stun`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(55L), DailyGlitchMutator.CRYO_LOCK)

        val targetIdx = engine.activeInfections.keys.first()
        val cell = engine.activeInfections[targetIdx]!!
        cell.turnsRemaining = 2

        val adjacentIdx = if (targetIdx % 8 > 0) targetIdx - 1 else targetIdx + 1
        engine.checkAdjacentContainmentStunIndices(listOf(adjacentIdx))

        assertEquals(4, cell.turnsRemaining)
        assertEquals(InfectionPhase.STUNNED, cell.phase)
    }

    @Test
    fun `HIGH_VOLTAGE spawns 2 turn catalysts and awards 500 bonus points per active purge`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(11L), DailyGlitchMutator.HIGH_VOLTAGE)
        val grid = IntArray(64)
        engine.activeInfections.values.forEach {
            assertEquals(2, it.turnsRemaining)
            grid[it.index] = 9
        }

        val targetRow = engine.activeInfections.keys.first() / 8
        val expectedPurgesInRow = engine.activeInfections.keys.count { (it / 8) == targetRow }
        val res = engine.onTurnResolved(listOf(targetRow), emptyList(), grid)

        assertEquals(expectedPurgesInRow * 500L, res.bonusPoints)
    }

    @Test
    fun `OVERCLOCKED_CORE restores extra purity on multi line clears`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(33L), DailyGlitchMutator.OVERCLOCKED_CORE)
        val grid = IntArray(64)
        engine.activeInfections.keys.forEach { grid[it] = 9 }

        // Trigger initial ruptures so purity drops to 0.76f
        repeat(3) { engine.onTurnResolved(emptyList(), emptyList(), grid) }
        val purityBefore = engine.purity

        // Multi-line clear with no purged cells inside row 0 / col 0 should still restore +12% purity
        engine.activeInfections.keys.filter { (it / 8) == 0 || (it % 8) == 0 }.toList().forEach {
            engine.activeInfections.remove(it)
            grid[it] = 0
        }
        engine.onTurnResolved(listOf(0), listOf(0), grid)

        assertEquals((purityBefore + 0.12f).coerceAtMost(1.0f), engine.purity, 0.0001f)
    }

    @Test
    fun `EMP_CASCADE stuns orthogonal neighbors when an adjacent catalyst is purged`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(77L), DailyGlitchMutator.EMP_CASCADE)
        engine.activeInfections.clear()
        val grid = IntArray(64)

        // Place one catalyst on row 0 (idx 2 -> r=0, c=2) and an orthogonal neighbor below it (idx 10 -> r=1, c=2)
        engine.activeInfections[2] = InfectedCell(2)
        engine.activeInfections[10] = InfectedCell(10)
        grid[2] = 9
        grid[10] = 9

        // Clear row 0 -> idx 2 is purged and EMP_CASCADE stuns idx 10
        engine.onTurnResolved(listOf(0), emptyList(), grid)

        assertEquals(InfectionPhase.STUNNED, engine.activeInfections[10]?.phase)
    }

    @Test
    fun `exact integer purity arithmetic reaches exact zero percent without float epsilon drift`() {
        val engine = GlitchEngine(gridSize = 8)
        engine.initializeGlitchMatch(Random(101L), DailyGlitchMutator.OVERCLOCKED_CORE)
        val grid = IntArray(64)

        // Helper to clear active catalysts/slag so each step is isolated
        fun resetBoard(vararg cells: Pair<Int, InfectedCell>) {
            engine.activeInfections.clear()
            grid.fill(0)
            for ((idx, cell) in cells) {
                engine.activeInfections[idx] = cell
                grid[idx] = 9
            }
        }

        // 100% -> 2 ruptures (-24%) = 76%
        resetBoard(
            18 to InfectedCell(18).apply { turnsRemaining = 1 },
            21 to InfectedCell(21).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(76, engine.purityPercent)

        // +6% active catalyst purge + 3% slag clear + 12% OVERCLOCKED_CORE multi-line = 97%
        resetBoard(
            0 to InfectedCell(0), // on row 0 (active)
            9 to InfectedCell(9).apply { hasRuptured = true } // on col 1 (slag)
        )
        engine.onTurnResolved(listOf(0), listOf(1), grid)
        assertEquals(97, engine.purityPercent)

        // Drain via mixed ruptures & clears down to 1%:
        // 8 ruptures (-96%) -> could overshoot to 0 if done at once, so step carefully:
        // -24% (2 ruptures) = 73%
        // -36% (3 ruptures) = 37%
        // -36% (3 ruptures) = 1%
        resetBoard(
            18 to InfectedCell(18).apply { turnsRemaining = 1 },
            21 to InfectedCell(21).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(73, engine.purityPercent)

        resetBoard(
            18 to InfectedCell(18).apply { turnsRemaining = 1 },
            21 to InfectedCell(21).apply { turnsRemaining = 1 },
            42 to InfectedCell(42).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(37, engine.purityPercent)

        // 37% - 24% (2 ruptures) = 13%
        resetBoard(
            18 to InfectedCell(18).apply { turnsRemaining = 1 },
            21 to InfectedCell(21).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(13, engine.purityPercent)

        // +12% OVERCLOCKED_CORE - 12% rupture -> exact cancellation back to 13%
        resetBoard(
            18 to InfectedCell(18).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(listOf(0), listOf(0), grid)
        assertEquals(13, engine.purityPercent)

        // 13% - 12% (1 rupture) = exact 1% (never truncates to 0%)
        resetBoard(
            18 to InfectedCell(18).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(1, engine.purityPercent)
        assertTrue(engine.purity > 0.0f)

        // Final rupture from 1% -> exact 0% and 0.0f with zero epsilon leftover
        resetBoard(
            28 to InfectedCell(28).apply { turnsRemaining = 1 }
        )
        engine.onTurnResolved(emptyList(), emptyList(), grid)
        assertEquals(0, engine.purityPercent)
        assertEquals(0.0f, engine.purity, 0.0f)
        assertTrue(engine.purity <= 0.0f)
    }

    @Test
    fun `DailyGlitchCountdownManager rolls header date and remaining millis cleanly across UTC midnight`() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val beforeMidnight = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.DECEMBER, 17, 23, 59, 55)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterMidnight = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.DECEMBER, 18, 0, 0, 5)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals("PROTOCOL SEED // 2026.12.17", DailyGlitchCountdownManager.getSeedHeaderDate(beforeMidnight))
        assertEquals(5_000L, DailyGlitchCountdownManager.getMillisUntilNextUtcMidnight(beforeMidnight))
        assertEquals("PROTOCOL SEED // 2026.12.18", DailyGlitchCountdownManager.getSeedHeaderDate(afterMidnight))
        assertEquals(86_395_000L, DailyGlitchCountdownManager.getMillisUntilNextUtcMidnight(afterMidnight))
    }
}
