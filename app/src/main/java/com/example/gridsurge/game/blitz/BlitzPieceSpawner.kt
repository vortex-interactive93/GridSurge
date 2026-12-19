package com.example.gridsurge.game.blitz

import com.example.gridsurge.game.engine.TraySolvabilityEngine
import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.game.model.PolyominoCatalog
import com.example.gridsurge.game.model.ShapeBlueprint
import com.example.gridsurge.game.spawner.PieceSpawner
import kotlin.random.Random

/**
 * Fair-RNG High-Velocity Spawner for Time Blitz:
 * - Weighted tetromino pool keeping S/Z overhangs lower-frequency and capped at max 1 per tray
 * - Zero duplicate shape families in the same 3-piece tray
 * - Sequential 3-piece bitboard solvability verification so Blitz momentum never stalls on impossible RNG
 */
class BlitzPieceSpawner : PieceSpawner {

    companion object {
        private const val MAX_SOLVABLE_ROLLS = 16
        private const val MAX_RESCUE_ROLLS = 8
    }

    private val prng = Random.Default

    private val weightedTetroPool: List<Pair<List<ShapeBlueprint>, Int>> = listOf(
        PolyominoCatalog.FAMILY_TETRO_I to 3,
        PolyominoCatalog.FAMILY_TETRO_O to 3,
        PolyominoCatalog.FAMILY_TETRO_L to 3,
        PolyominoCatalog.FAMILY_TETRO_J to 3,
        PolyominoCatalog.FAMILY_TETRO_T to 2,
        PolyominoCatalog.FAMILY_TETRO_S to 1,
        PolyominoCatalog.FAMILY_TETRO_Z to 1
    )

    private val fallbackOrder: List<List<ShapeBlueprint>> = listOf(
        PolyominoCatalog.FAMILY_DOT,
        PolyominoCatalog.FAMILY_DOMINO,
        PolyominoCatalog.FAMILY_TRIO_LINE,
        PolyominoCatalog.FAMILY_TRIO_CORNER,
        PolyominoCatalog.FAMILY_TETRO_O,
        PolyominoCatalog.FAMILY_TETRO_I
    )

    override fun nextTray(boardOccupancy: Float, comboStreak: Int, boardMask: ULong): Array<PolyShape?> {
        var chosen: List<ShapeBlueprint>? = null

        for (attempt in 0 until MAX_SOLVABLE_ROLLS) {
            val candidate = rollBlitzCandidate(boardOccupancy)
            if (TraySolvabilityEngine.isTraySequentiallySolvable(boardMask, candidate.map { it.offsets })) {
                chosen = candidate
                break
            }
        }

        if (chosen == null) {
            for (attempt in 0 until MAX_RESCUE_ROLLS) {
                val candidate = rollBlitzCandidate(boardOccupancy = 0.70f)
                if (TraySolvabilityEngine.isTraySequentiallySolvable(boardMask, candidate.map { it.offsets })) {
                    chosen = candidate
                    break
                }
            }
        }

        val resolved = chosen ?: buildFittingFallback(boardMask)
        val shuffledIndices = listOf(0, 1, 2).shuffled(prng)
        val tray = arrayOfNulls<PolyShape>(3)
        for (i in 0..2) {
            tray[i] = PolyominoCatalog.instantiate(resolved[shuffledIndices[i]])
        }
        return tray
    }

    private fun rollBlitzCandidate(boardOccupancy: Float): List<ShapeBlueprint> {
        val chosenKeys = mutableSetOf<String>()
        var overhangCount = 0
        val result = ArrayList<ShapeBlueprint>(3)

        val microSlots = if (boardOccupancy >= 0.50f) 2 else 1
        repeat(microSlots) {
            val availableMicros = PolyominoCatalog.MICRO_FAMILIES.filterNot {
                getFamilyKey(it.first().id) in chosenKeys
            }.ifEmpty { PolyominoCatalog.MICRO_FAMILIES }
            val bp = availableMicros.random(prng).random(prng)
            chosenKeys.add(getFamilyKey(bp.id))
            result.add(bp)
        }

        while (result.size < 3) {
            val tetroFamily = pickWeightedTetro(chosenKeys, allowOverhang = overhangCount == 0)
            val bp = tetroFamily.random(prng)
            val key = getFamilyKey(bp.id)
            chosenKeys.add(key)
            if (isOverhangKey(key)) overhangCount++
            result.add(bp)
        }

        return result
    }

    private fun pickWeightedTetro(excludedKeys: Set<String>, allowOverhang: Boolean): List<ShapeBlueprint> {
        val candidates = weightedTetroPool.filter { (family, _) ->
            val key = getFamilyKey(family.first().id)
            key !in excludedKeys && (allowOverhang || !isOverhangKey(key))
        }.ifEmpty { weightedTetroPool }

        val totalWeight = candidates.sumOf { it.second }
        var roll = prng.nextInt(totalWeight)
        for ((family, weight) in candidates) {
            roll -= weight
            if (roll < 0) return family
        }
        return candidates.first().first
    }

    private fun buildFittingFallback(boardMask: ULong): List<ShapeBlueprint> {
        val chosen = ArrayList<ShapeBlueprint>(3)
        val chosenKeys = mutableSetOf<String>()
        for (family in fallbackOrder) {
            val key = getFamilyKey(family.first().id)
            if (key in chosenKeys) continue
            val fitting = family.shuffled(prng).firstOrNull { bp ->
                TraySolvabilityEngine.canPlaceAnywhere(boardMask, bp.offsets)
            }
            if (fitting != null) {
                chosen.add(fitting)
                chosenKeys.add(key)
                if (chosen.size == 3) break
            }
        }
        while (chosen.size < 3) {
            chosen.add(PolyominoCatalog.MONOMINO_1X1)
        }
        return chosen
    }

    private fun getFamilyKey(shapeId: String): String {
        return when {
            shapeId.startsWith("dot") -> "dot"
            shapeId.startsWith("domino") -> "domino"
            shapeId.startsWith("trio") -> "trio_line"
            shapeId.startsWith("corner") -> "corner"
            shapeId.startsWith("tetro_") -> shapeId.split("_").take(2).joinToString("_")
            else -> shapeId
        }
    }

    private fun isOverhangKey(key: String): Boolean {
        return key == "tetro_t" || key == "tetro_s" || key == "tetro_z"
    }

    override fun onMoveCommitted() {}
    override fun reset() {}
}
