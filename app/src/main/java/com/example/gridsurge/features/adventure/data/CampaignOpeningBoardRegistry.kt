package com.example.gridsurge.features.adventure.data

import com.example.gridsurge.features.adventure.model.AdventureLevelBlueprint

/**
 * Provides deterministic, handcrafted pre-filled opening block layouts for Campaign stages
 * so blank non-boss boards immediately offer spatial combo opportunities from move 1.
 */
object CampaignOpeningBoardRegistry {

    /**
     * Returns a list of `(row, col, colorInt)` starter blocks guaranteed to:
     * 1. Skip Boss encounters (levelNumber % 9 == 0).
     * 2. Never overlap any initial Guardian Core coordinate.
     * 3. Never pre-complete an 8-cell row or column.
     */
    fun resolveOpeningBlocks(blueprint: AdventureLevelBlueprint): List<Triple<Int, Int, Int>> {
        if (blueprint.levelNumber % 9 == 0) return emptyList()

        val coreCoords = blueprint.initialCores.mapTo(HashSet()) { it.row to it.col }
        val palette = when (blueprint.sectorId) {
            2 -> intArrayOf(0xFFFFD600.toInt(), 0xFFFF9100.toInt(), 0xFFFF6D00.toInt())
            3 -> intArrayOf(0xFFFF4081.toInt(), 0xFFEA80FC.toInt(), 0xFF00E5FF.toInt())
            4 -> intArrayOf(0xFF00FF66.toInt(), 0xFF00E5FF.toInt(), 0xFFFFD600.toInt())
            5 -> intArrayOf(0xFF7C4DFF.toInt(), 0xFFEA80FC.toInt(), 0xFF00E5FF.toInt())
            else -> intArrayOf(0xFF00E5FF.toInt(), 0xFF2979FF.toInt(), 0xFF00FF66.toInt())
        }

        val candidates: List<Pair<Int, Int>> = when {
            blueprint.initialCores.isEmpty() -> {
                when (blueprint.levelNumber % 4) {
                    0 -> listOf(
                        // TWIN_CONDUITS
                        2 to 0, 2 to 1, 2 to 2, 2 to 5, 2 to 6, 2 to 7,
                        5 to 0, 5 to 1, 5 to 2, 5 to 5, 5 to 6, 5 to 7
                    )
                    1 -> listOf(
                        // DIAMOND_VAULT
                        1 to 3, 1 to 4, 2 to 2, 2 to 5,
                        5 to 2, 5 to 5, 6 to 3, 6 to 4
                    )
                    2 -> listOf(
                        // CORNER_POCKETS
                        0 to 0, 0 to 1, 1 to 0,
                        0 to 7, 0 to 6, 1 to 7,
                        7 to 0, 6 to 0, 7 to 1,
                        7 to 7, 6 to 7, 7 to 6
                    )
                    else -> listOf(
                        // CHEVRON_GATE
                        2 to 2, 2 to 3, 3 to 1, 4 to 1,
                        5 to 4, 5 to 5, 3 to 6, 4 to 6
                    )
                }
            }
            blueprint.initialCores.size <= 2 && blueprint.levelNumber > 1 -> {
                // Light framing blocks near the perimeter for 1-2 core stages (leaves Stage 1 clean)
                listOf(1 to 1, 1 to 6, 6 to 1, 6 to 6)
            }
            else -> emptyList()
        }

        if (candidates.isEmpty()) return emptyList()

        // Filter out core overlaps and enforce <= 6 tiles in any row or column
        val rowCounts = IntArray(8)
        val colCounts = IntArray(8)
        coreCoords.forEach { (r, c) ->
            if (r in 0..7 && c in 0..7) {
                rowCounts[r]++
                colCounts[c]++
            }
        }

        val result = ArrayList<Triple<Int, Int, Int>>(candidates.size)
        candidates.forEachIndexed { idx, (r, c) ->
            if (r in 0..7 && c in 0..7 && (r to c) !in coreCoords && rowCounts[r] < 6 && colCounts[c] < 6) {
                rowCounts[r]++
                colCounts[c]++
                result.add(Triple(r, c, palette[idx % palette.size]))
            }
        }
        return result
    }
}
