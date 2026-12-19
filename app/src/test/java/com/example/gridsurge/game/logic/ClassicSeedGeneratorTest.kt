package com.example.gridsurge.game.logic

import com.example.gridsurge.features.adventure.data.AdventureSectorRegistry
import com.example.gridsurge.features.adventure.data.CampaignOpeningBoardRegistry
import com.example.gridsurge.features.adventure.model.AdventureLevelBlueprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ClassicSeedGeneratorTest {

    @Test
    fun walkthroughSeed_setsUpCenterCrossClearAndRow5PulseBlast() {
        val seed = ClassicSeedGenerator.generateWalkthroughSeed()
        assertEquals(ClassicSeedGenerator.SeedType.WALKTHROUGH_SEED, seed.seedType)

        // (3,3) is open intersection of filled Row 3 (7 cells) and filled Col 3 (7 cells)
        assertEquals(0, seed.grid[3][3])
        val row3Filled = (0..7).count { c -> seed.grid[3][c] > 0 }
        val col3Filled = (0..7).count { r -> seed.grid[r][3] > 0 }
        assertEquals(7, row3Filled)
        assertEquals(7, col3Filled)

        // Row 5 has 7 cells initially (missing only col 4); clearing Col 3 opens (5,3) for the 1x2 Domino!
        val row5FilledBeforeMove1 = (0..7).count { c -> seed.grid[5][c] > 0 }
        assertEquals(7, row5FilledBeforeMove1)
        assertEquals(0, seed.grid[5][4])
        assertTrue(seed.grid[5][3] > 0)

        // Row 5 has a pre-armed Pulse Node at (row=5, col=1)
        assertTrue(seed.preArmedPulseNodes.contains(5 to 1))
    }

    @Test
    fun generateSeed_neverPreCompletesFullRowOrColumn() {
        val prng = Random(42)
        repeat(100) {
            val seed = ClassicSeedGenerator.generateSeed(prng)
            for (r in 0..7) {
                val filledInRow = (0..7).count { c -> seed.grid[r][c] > 0 }
                assertTrue("Row $r pre-filled completely in ${seed.seedType}", filledInRow < 8)
            }
            for (c in 0..7) {
                val filledInCol = (0..7).count { r -> seed.grid[r][c] > 0 }
                assertTrue("Col $c pre-filled completely in ${seed.seedType}", filledInCol < 8)
            }
        }
    }

    @Test
    fun campaignOpeningBoard_skipsBossAndRespectsCoresAndMaxLineFill() {
        for (levelNum in 1..27) {
            val bp: AdventureLevelBlueprint = AdventureSectorRegistry.getLevelBlueprint(levelNum)
            val blocks = CampaignOpeningBoardRegistry.resolveOpeningBlocks(bp)

            if (levelNum % 9 == 0) {
                assertTrue("Boss stage $levelNum should have no starter tiles", blocks.isEmpty())
                continue
            }

            val coreCoords = bp.initialCores.map { it.row to it.col }.toSet()
            val rowCounts = IntArray(8)
            val colCounts = IntArray(8)
            coreCoords.forEach { (r, c) ->
                if (r in 0..7 && c in 0..7) {
                    rowCounts[r]++
                    colCounts[c]++
                }
            }

            blocks.forEach { (r, c, _) ->
                assertFalse("Starter block overlaps core on stage $levelNum", (r to c) in coreCoords)
                rowCounts[r]++
                colCounts[c]++
            }

            for (i in 0..7) {
                assertTrue("Row $i overfilled on stage $levelNum", rowCounts[i] < 8)
                assertTrue("Col $i overfilled on stage $levelNum", colCounts[i] < 8)
            }
        }
    }
}
