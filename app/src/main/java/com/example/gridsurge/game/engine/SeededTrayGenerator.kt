package com.example.gridsurge.game.engine

import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.game.model.PolyominoCatalog
import kotlin.random.Random

/**
 * 100% Equal-Seed Deterministic Piece Generator for 1v1 Blitz Clash & Synchronized Duels.
 * Unifies on PolyominoCatalog (including J-tetrominoes and clean 5-bar / 3x2 heavies instead of 3x3 bricks),
 * enforces zero duplicate families per tray, caps overhangs (T/S/Z) at max 1 per tray,
 * guarantees at least one micro (1-3 tile) slot, enforces a 2-tray heavy cooldown, and shuffles slots.
 */
class SeededTrayGenerator(matchSeed: Long) {
    private val rng = Random(matchSeed)
    private var heavyCooldownRounds = 0

    internal data class ClashSlotPlan(
        val tier: Int, // 0 = MICRO, 1 = TETRO, 2 = HEAVY
        val familyIndex: Int,
        val variantIndex: Int
    )

    internal fun nextTrayPlan(hasObstacleCores: Boolean = false): List<ClashSlotPlan> {
        val usedMicros = mutableSetOf<Int>()
        val usedTetros = mutableSetOf<Int>()
        var overhangCount = 0
        var heavySpawned = false

        // Slot A: Guaranteed Micro Lifeline (1-3 tiles)
        val mFam = rng.nextInt(MICRO_VARIANT_COUNTS.size)
        usedMicros.add(mFam)
        val slotA = ClashSlotPlan(tier = 0, familyIndex = mFam, variantIndex = rng.nextInt(MICRO_VARIANT_COUNTS[mFam]))

        // Slot B: Weighted Core Tetromino
        val t1Fam = pickWeightedTetroIndex(rng, usedTetros, allowOverhang = true)
        usedTetros.add(t1Fam)
        if (t1Fam in OVERHANG_TETRO_INDICES) overhangCount++
        val slotB = ClashSlotPlan(tier = 1, familyIndex = t1Fam, variantIndex = rng.nextInt(TETRO_VARIANT_COUNTS[t1Fam]))

        // Slot C: Tactical Wildcard (Heavy on cooldown, second distinct Micro, or second distinct non-overhang Tetro)
        val heavyChance = if (hasObstacleCores) 0.09f else 0.18f
        val roll = rng.nextFloat()
        val slotC = if (roll < heavyChance && heavyCooldownRounds <= 0) {
            heavySpawned = true
            val hFam = rng.nextInt(HEAVY_VARIANT_COUNTS.size)
            ClashSlotPlan(tier = 2, familyIndex = hFam, variantIndex = rng.nextInt(HEAVY_VARIANT_COUNTS[hFam]))
        } else if (roll < 0.55f) {
            val microCandidates = MICRO_VARIANT_COUNTS.indices.filter { it !in usedMicros }
            val m2Fam = microCandidates[rng.nextInt(microCandidates.size)]
            ClashSlotPlan(tier = 0, familyIndex = m2Fam, variantIndex = rng.nextInt(MICRO_VARIANT_COUNTS[m2Fam]))
        } else {
            val t2Fam = pickWeightedTetroIndex(rng, usedTetros, allowOverhang = overhangCount == 0)
            ClashSlotPlan(tier = 1, familyIndex = t2Fam, variantIndex = rng.nextInt(TETRO_VARIANT_COUNTS[t2Fam]))
        }

        heavyCooldownRounds = if (heavySpawned) {
            2
        } else {
            (heavyCooldownRounds - 1).coerceAtLeast(0)
        }

        return listOf(slotA, slotB, slotC).shuffled(rng)
    }

    fun nextTrayTrio(hasObstacleCores: Boolean = false): Array<PolyShape?> {
        val plan = nextTrayPlan(hasObstacleCores)
        return Array(3) { i -> instantiateFromPlan(plan[i]) }
    }

    private fun instantiateFromPlan(slot: ClashSlotPlan): PolyShape {
        val blueprint = when (slot.tier) {
            0 -> PolyominoCatalog.MICRO_FAMILIES[slot.familyIndex][slot.variantIndex]
            1 -> PolyominoCatalog.TETRO_FAMILIES[slot.familyIndex][slot.variantIndex]
            else -> if (slot.familyIndex == 0) {
                PolyominoCatalog.FAMILY_PENTO_LINE[slot.variantIndex]
            } else {
                PolyominoCatalog.FAMILY_HEAVY_RECT[slot.variantIndex]
            }
        }
        return PolyominoCatalog.instantiate(blueprint)
    }

    companion object {
        // Variant counts matching PolyominoCatalog without initializing android.graphics.Color during JVM unit tests
        internal val MICRO_VARIANT_COUNTS = intArrayOf(1, 2, 2, 4)          // DOT, DOMINO, TRIO_LINE, TRIO_CORNER
        internal val TETRO_VARIANT_COUNTS = intArrayOf(2, 1, 4, 4, 4, 2, 2) // I, O, T, L, J, S, Z
        internal val TETRO_WEIGHTS = intArrayOf(3, 3, 2, 3, 3, 1, 1)        // I/O/L/J bias over overhangs
        internal val OVERHANG_TETRO_INDICES = setOf(2, 5, 6)                // T, S, Z
        internal val HEAVY_VARIANT_COUNTS = intArrayOf(2, 2)                // PENTO_LINE, HEAVY_RECT

        private fun pickWeightedTetroIndex(
            prng: Random,
            excludedIndices: Set<Int>,
            allowOverhang: Boolean
        ): Int {
            val validIndices = TETRO_VARIANT_COUNTS.indices.filter { idx ->
                idx !in excludedIndices && (allowOverhang || idx !in OVERHANG_TETRO_INDICES)
            }.ifEmpty { TETRO_VARIANT_COUNTS.indices.toList() }

            var totalWeight = 0
            for (idx in validIndices) totalWeight += TETRO_WEIGHTS[idx]
            var pick = prng.nextInt(totalWeight)
            for (idx in validIndices) {
                pick -= TETRO_WEIGHTS[idx]
                if (pick < 0) return idx
            }
            return validIndices.first()
        }

        fun generateSeededTrayIndex(matchSeed: Long, traySequenceIndex: Int): List<PolyShape> {
            val trayPrng = Random(matchSeed + (traySequenceIndex * 31L))
            val mFam = trayPrng.nextInt(MICRO_VARIANT_COUNTS.size)
            val mVar = trayPrng.nextInt(MICRO_VARIANT_COUNTS[mFam])

            val usedTetros = mutableSetOf<Int>()
            val t1Fam = pickWeightedTetroIndex(trayPrng, usedTetros, allowOverhang = true)
            usedTetros.add(t1Fam)
            val t1Var = trayPrng.nextInt(TETRO_VARIANT_COUNTS[t1Fam])

            val t2Fam = pickWeightedTetroIndex(
                trayPrng,
                usedTetros,
                allowOverhang = t1Fam !in OVERHANG_TETRO_INDICES
            )
            val t2Var = trayPrng.nextInt(TETRO_VARIANT_COUNTS[t2Fam])

            val shapes = listOf(
                PolyominoCatalog.instantiate(PolyominoCatalog.MICRO_FAMILIES[mFam][mVar]),
                PolyominoCatalog.instantiate(PolyominoCatalog.TETRO_FAMILIES[t1Fam][t1Var]),
                PolyominoCatalog.instantiate(PolyominoCatalog.TETRO_FAMILIES[t2Fam][t2Var])
            )
            return shapes.shuffled(trayPrng)
        }
    }
}
