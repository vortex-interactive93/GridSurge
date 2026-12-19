package com.example.gridsurge.game.logic

import kotlin.random.Random

/**
 * Generates start-of-match tactical seed layouts for Classic Mode.
 * 40% Pristine empty board / 60% Pre-Filled Tactical Opening Boards
 * (Scatter, Corners, Center Island, Pillars, Cross Chamber, Diamond Vault, Twin Conduits).
 */
object ClassicSeedGenerator {

    enum class SeedType {
        PRISTINE,        // Pure empty 8x8 grid
        SCATTER_SEED,    // 5-6 isolated single blocks
        CORNER_ANCHORS,  // 4 corner block clusters
        CENTER_ISLAND,   // 2x2 central block cluster
        PILLAR_COLUMNS,  // Two 2-cell vertical pillars
        CROSS_CHAMBER,   // 4 inner-quadrant pockets + pre-armed center Pulse Node
        DIAMOND_VAULT,   // Neon diamond ring enclosing a clean 2x2 center pocket
        TWIN_CONDUITS,   // Two parallel near-complete corridors inviting double clears
        WALKTHROUGH_SEED // Interactive 2-step FTUE: Cross-Clear (3,3) -> Pulse Surge Blast on Row 5!
    }

    data class SeedResult(
        val seedType: SeedType,
        val initialBlockCount: Int,
        val grid: Array<IntArray>, // 8x8 color IDs
        val preSeededMask: Array<BooleanArray>, // 8x8 discrete pre-seeded tile tracking mask
        val preArmedPulseNodes: List<Pair<Int, Int>> = emptyList() // (row, col) pairs
    )

    fun generateSeed(prng: Random = Random.Default): SeedResult {
        val roll = prng.nextInt(100)
        val grid = Array(8) { IntArray(8) { 0 } }
        val mask = Array(8) { BooleanArray(8) { false } }

        if (roll < 40) {
            return SeedResult(SeedType.PRISTINE, 0, grid, mask)
        }

        val type = SeedType.entries
            .filter { it != SeedType.PRISTINE && it != SeedType.WALKTHROUGH_SEED }
            .random(prng)
        var count = 0
        val pulseNodes = mutableListOf<Pair<Int, Int>>()

        val seedColors = intArrayOf(1, 2, 3, 4, 5)

        fun placeTile(r: Int, c: Int, colorId: Int = seedColors.random(prng)) {
            if (r in 0..7 && c in 0..7 && grid[r][c] == 0) {
                grid[r][c] = colorId
                mask[r][c] = true
                count++
            }
        }

        when (type) {
            SeedType.SCATTER_SEED -> {
                val targets = listOf(
                    1 to 2, 2 to 5, 5 to 1, 6 to 4, 3 to 6, 4 to 3
                ).shuffled(prng).take(5)
                targets.forEach { (r, c) -> placeTile(r, c) }
            }
            SeedType.CORNER_ANCHORS -> {
                listOf(0 to 0, 0 to 7, 7 to 0, 7 to 7).forEach { (r, c) -> placeTile(r, c) }
            }
            SeedType.CENTER_ISLAND -> {
                listOf(3 to 3, 3 to 4, 4 to 3, 4 to 4).forEach { (r, c) -> placeTile(r, c) }
            }
            SeedType.PILLAR_COLUMNS -> {
                listOf(2 to 1, 3 to 1, 4 to 6, 5 to 6).forEach { (r, c) -> placeTile(r, c) }
            }
            SeedType.CROSS_CHAMBER -> {
                // Symmetric quadrant anchors leaving center cross lanes clear + pre-armed center Pulse Node
                val coords = listOf(
                    1 to 1, 1 to 2, 2 to 1,
                    1 to 6, 1 to 5, 2 to 6,
                    6 to 1, 5 to 1, 6 to 2,
                    6 to 6, 5 to 6, 6 to 5
                )
                coords.forEachIndexed { idx, (r, c) ->
                    placeTile(r, c, seedColors[(idx / 3) % seedColors.size])
                }
                pulseNodes.add(3 to 3)
            }
            SeedType.DIAMOND_VAULT -> {
                // Diamond ring framing an empty center 2x2 pocket
                val coords = listOf(
                    1 to 3, 1 to 4,
                    2 to 2, 2 to 5,
                    5 to 2, 5 to 5,
                    6 to 3, 6 to 4,
                    3 to 1, 4 to 1,
                    3 to 6, 4 to 6
                )
                coords.forEachIndexed { idx, (r, c) ->
                    placeTile(r, c, seedColors[idx % seedColors.size])
                }
            }
            SeedType.TWIN_CONDUITS -> {
                // Two parallel 6-tile corridors waiting for 1x2 / 2x2 combo clears
                for (c in intArrayOf(0, 1, 2, 5, 6, 7)) {
                    placeTile(2, c, 1) // Cyan corridor
                    placeTile(5, c, 3) // Gold corridor
                }
            }
            else -> {}
        }

        return SeedResult(type, count, grid, mask, pulseNodes)
    }

    /**
     * Interactive 2-Move Walkthrough Opening Board:
     * Move 1: Drop 1x1 into (row=3, col=3) -> Instant Row 3 + Col 3 Cross-Clear + Arms Pulse Node!
     * Move 2: Drop 1x2 into (row=5, col=3..4) -> Clears Row 5 through pre-armed Pulse Node (5,1) for a 3x3 Surge Blast!
     */
    fun generateWalkthroughSeed(): SeedResult {
        val grid = Array(8) { IntArray(8) { 0 } }
        val mask = Array(8) { BooleanArray(8) { false } }
        var count = 0

        fun seed(r: Int, c: Int, colorId: Int) {
            if (grid[r][c] == 0) {
                grid[r][c] = colorId
                mask[r][c] = true
                count++
            }
        }

        // Fill Row 3 except Col 3
        for (c in 0 until 8) {
            if (c != 3) seed(3, c, 1) // Cyan
        }

        // Fill Col 3 except Row 3
        for (r in 0 until 8) {
            if (r != 3) seed(r, 3, 2) // Emerald
        }

        // Fill Row 5 except Col 3 (cleared on Move 1) and Col 4 -> leaves exact 1x2 pocket at (5,3)-(5,4)
        for (c in intArrayOf(0, 1, 2, 5, 6, 7)) {
            seed(5, c, 3) // Gold
        }

        return SeedResult(
            seedType = SeedType.WALKTHROUGH_SEED,
            initialBlockCount = count,
            grid = grid,
            preSeededMask = mask,
            preArmedPulseNodes = listOf(5 to 1)
        )
    }
}
