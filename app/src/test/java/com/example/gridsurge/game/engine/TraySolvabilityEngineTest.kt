package com.example.gridsurge.game.engine

import com.example.gridsurge.game.glitch.GlitchPieceSpawner
import com.example.gridsurge.game.model.PolyOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TraySolvabilityEngineTest {

    private fun maskOf(vararg coords: Pair<Int, Int>): ULong {
        var mask = 0uL
        for ((c, r) in coords) {
            mask = mask or (1uL shl (r * 8 + c))
        }
        return mask
    }

    @Test
    fun `empty board is trivially solvable for standard 3 piece tray`() {
        val square2x2 = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(0, 1), PolyOffset(1, 1))
        val line4H = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(2, 0), PolyOffset(3, 0))
        val corner = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(0, 1))

        assertTrue(
            TraySolvabilityEngine.isTraySequentiallySolvable(
                boardMask = 0uL,
                shapeOffsets = listOf(square2x2, line4H, corner)
            )
        )
    }

    @Test
    fun `sequential solver detects tray unlocked only after intermediate line clear in non-sorted order`() {
        // Build a board that is completely checkerboard-filled EXCEPT Row 0 cells (0,0) and (1,0)
        // Wait: if we fill rows 1..7 in a dense pattern where ONLY 2x2 doesn't fit anywhere right now,
        // and Row 0 & Row 1 have 7 cells filled so placing a 1x1 in (0,0) clears Row 0,
        // Wait cleanly: fill EVERY cell in rows 0..7 except:
        // - Row 0 has (0,0) empty (7 filled) -> placing 1x1 at (0,0) clears entire Row 0!
        // - Row 1 has (0,1) filled so BEFORE Row 0 clears, no 2x2 fits anywhere,
        //   AND Row 1 has (0,1),(1,1) ONLY empty? No: if Row 0 clears, cells (0,0) and (1,0) both become EMPTY!
        //   If (0,1) and (1,1) are ALSO empty, then once Row 0 clears, a 2x2 square fits at (0,0)-(1,1)!
        // Let's check BEFORE clear: (0,0) is empty, (1,0) is FILLED (Wait: then Row 0 has 7 filled -> (0,0) clears Row 0 -> BOTH (0,0) AND (1,0) become empty!).
        // If rows 2..7 have checkerboard holes or 1x1 gaps only (say filled except (0,1),(1,1) in row 1 so no 2x2 fits initially),
        // then before clearing Row 0, the ONLY empty cells are {(0,0), (0,1), (1,1)} -> a 2x2 CANNOT fit,
        // a 1x1 CAN clear Row 0 -> freeing ALL of Row 0 (cols 0..7), which unlocks BOTH 2x2 at (0,0)-(1,1) AND 4x1 in Row 0!
        var board = ULong.MAX_VALUE
        board = board and maskOf(0 to 0, 0 to 1, 1 to 1).inv()

        val dot1x1 = listOf(PolyOffset(0, 0))
        val square2x2 = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(0, 1), PolyOffset(1, 1))
        val line4H = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(2, 0), PolyOffset(3, 0))

        // Before Row 0 clears, neither square2x2 nor line4H can fit
        assertFalse(TraySolvabilityEngine.canPlaceAnywhere(board, square2x2))
        assertFalse(TraySolvabilityEngine.canPlaceAnywhere(board, line4H))

        // Placing square2x2 first fails, so solver must reorder [square2x2, line4H, dot1x1] -> dot1x1 -> Row 0 clears -> square2x2 -> line4H!
        assertTrue(
            TraySolvabilityEngine.isTraySequentiallySolvable(
                boardMask = board,
                shapeOffsets = listOf(square2x2, line4H, dot1x1)
            )
        )
    }

    @Test
    fun `genuinely choked board returns false when no permutation fits`() {
        // Leave isolated single-cell diagonal holes so no row or column has 8/8 filled
        // and no 2x1 domino or 2x2 square can ever fit anywhere (neither before nor after 1x1 drop).
        var board = ULong.MAX_VALUE
        for (i in 0 until 8) {
            board = board and maskOf(i to i, (i + 2) % 8 to i).inv()
        }
        // Now each row has 2 separated empty cells (distance >= 2 cyclically) -> max 6/8 filled per row and per col.
        // Neither a 1x1 dot nor clearing anything can open a 2x1 or 2x2 pocket!
        val domino2x1 = listOf(PolyOffset(0, 0), PolyOffset(1, 0))
        val square2x2 = listOf(PolyOffset(0, 0), PolyOffset(1, 0), PolyOffset(0, 1), PolyOffset(1, 1))
        val dot1x1 = listOf(PolyOffset(0, 0))

        assertFalse(TraySolvabilityEngine.canPlaceAnywhere(board, domino2x1))
        assertFalse(
            TraySolvabilityEngine.isTraySequentiallySolvable(
                boardMask = board,
                shapeOffsets = listOf(dot1x1, domino2x1, square2x2)
            )
        )
    }

    @Test
    fun `Daily Glitch seeded spawner enforces no duplicate tetro families and max 1 overhang across 200 trays`() {
        val microSizes = listOf(1, 2, 2, 4)
        val tetroSizes = listOf(2, 1, 4, 4, 4, 2, 2) // indices 2=T, 5=S, 6=Z
        val overhangIndices = setOf(2, 5, 6)

        val spawnerA = GlitchPieceSpawner().apply { seed(20261217L) }
        val spawnerB = GlitchPieceSpawner().apply { seed(20261217L) }

        repeat(200) {
            val planA = spawnerA.rollNextTrayPlan(microSizes, tetroSizes, catalystEnabled = true, overhangTetroIndices = overhangIndices)
            val planB = spawnerB.rollNextTrayPlan(microSizes, tetroSizes, catalystEnabled = true, overhangTetroIndices = overhangIndices)
            assertEquals(planA, planB)
            assertEquals(listOf(0, 1, 2), planA.slotOrder.sorted())

            if (!planA.isSlot2Special) {
                assertTrue(
                    "Duplicate tetro family ${planA.slot1Family} dealt in Daily Glitch tray",
                    planA.slot1Family != planA.slot2Family
                )
                val overhangs = listOf(planA.slot1Family, planA.slot2Family).count { it in overhangIndices }
                assertTrue("Dealt $overhangs overhang tetros in single Glitch tray", overhangs <= 1)
            }
        }
    }

    @Test
    fun `1v1 Clash SeededTrayGenerator enforces determinism, micro guarantee, family dedup, overhang cap, and heavy cooldown`() {
        val genA = SeededTrayGenerator(matchSeed = 99887766L)
        val genB = SeededTrayGenerator(matchSeed = 99887766L)

        var lastHeavyRound = -10
        repeat(200) { round ->
            val planA = genA.nextTrayPlan(hasObstacleCores = false)
            val planB = genB.nextTrayPlan(hasObstacleCores = false)
            assertEquals(planA, planB)
            assertEquals(3, planA.size)

            // Guarantee at least one micro (tier 0)
            assertTrue("Every Clash tray must include at least 1 micro", planA.any { it.tier == 0 })

            // Zero duplicate (tier, familyIndex) pairs within the tray
            val keys = planA.map { it.tier to it.familyIndex }
            assertEquals("Duplicate family in Clash tray: $planA", 3, keys.toSet().size)

            // Max 1 overhang (T=2, S=5, Z=6 in tier 1)
            val overhangs = planA.count { it.tier == 1 && it.familyIndex in SeededTrayGenerator.OVERHANG_TETRO_INDICES }
            assertTrue("Clash tray exceeded max-1 overhang cap: $overhangs", overhangs <= 1)

            // 2-tray heavy cooldown (no heavy within 2 rounds of previous heavy)
            val hasHeavy = planA.any { it.tier == 2 }
            if (hasHeavy) {
                assertTrue(
                    "Heavy piece spawned too soon at round $round (last was $lastHeavyRound)",
                    round - lastHeavyRound >= 3
                )
                lastHeavyRound = round
            }
        }
    }
}
