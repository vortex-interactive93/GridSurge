package com.example.gridsurge.game.glitch

import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.game.model.PolyominoCatalog
import com.example.gridsurge.game.model.SpecialBlockFeatureConfig
import com.example.gridsurge.game.model.SpecialBlockType
import com.example.gridsurge.game.spawner.PieceSpawner
import kotlin.random.Random

/**
 * Equal-seed deterministic spawner for Daily Glitch.
 * Never inspects board occupancy or boardMask so every operative on the daily seed
 * faces the exact same piece sequence, while enforcing no duplicate tetro families,
 * max 1 overhang piece (T/S/Z) per tray, and deterministic slot shuffling.
 */
class GlitchPieceSpawner : PieceSpawner {

    private var prng: Random = Random.Default
    private var activeSeed: Long? = null

    fun seed(seedValue: Long) {
        activeSeed = seedValue
        prng = Random(seedValue)
    }

    internal data class TrayPlan(
        val slot0Family: Int,
        val slot0Variant: Int,
        val slot1Family: Int,
        val slot1Variant: Int,
        val isSlot2Special: Boolean,
        val slot2Family: Int,
        val slot2Variant: Int,
        val slotOrder: List<Int> = listOf(0, 1, 2)
    )

    internal fun rollNextTrayPlan(
        microFamilySizes: List<Int>,
        tetroFamilySizes: List<Int>,
        catalystEnabled: Boolean,
        overhangTetroIndices: Set<Int> = setOf(2, 5, 6)
    ): TrayPlan {
        val mFam = prng.nextInt(microFamilySizes.size)
        val mVar = prng.nextInt(microFamilySizes[mFam])

        val t1Fam = prng.nextInt(tetroFamilySizes.size)
        val t1Var = prng.nextInt(tetroFamilySizes[t1Fam])

        val isSpecial = catalystEnabled && prng.nextFloat() < 0.25f
        val t2Fam: Int
        val t2Var: Int
        if (isSpecial) {
            t2Fam = 0
            t2Var = 0
        } else {
            val slot1WasOverhang = t1Fam in overhangTetroIndices
            val candidateFamilies = tetroFamilySizes.indices.filter { idx ->
                idx != t1Fam && (!slot1WasOverhang || idx !in overhangTetroIndices)
            }.ifEmpty {
                tetroFamilySizes.indices.filter { it != t1Fam }.ifEmpty { tetroFamilySizes.indices.toList() }
            }
            t2Fam = candidateFamilies[prng.nextInt(candidateFamilies.size)]
            t2Var = prng.nextInt(tetroFamilySizes[t2Fam])
        }

        val slotOrder = listOf(0, 1, 2).shuffled(prng)
        return TrayPlan(mFam, mVar, t1Fam, t1Var, isSpecial, t2Fam, t2Var, slotOrder)
    }

    override fun nextTray(boardOccupancy: Float, comboStreak: Int, boardMask: ULong): Array<PolyShape?> {
        val tray = arrayOfNulls<PolyShape>(3)
        val plan = rollNextTrayPlan(
            microFamilySizes = PolyominoCatalog.MICRO_FAMILIES.map { it.size },
            tetroFamilySizes = PolyominoCatalog.TETRO_FAMILIES.map { it.size },
            catalystEnabled = SpecialBlockFeatureConfig.isCatalystCrosshairEnabled
        )

        val basePieces = arrayOf(
            PolyominoCatalog.instantiate(PolyominoCatalog.MICRO_FAMILIES[plan.slot0Family][plan.slot0Variant]),
            PolyominoCatalog.instantiate(PolyominoCatalog.TETRO_FAMILIES[plan.slot1Family][plan.slot1Variant]),
            if (plan.isSlot2Special) {
                PolyominoCatalog.instantiateSpecial(SpecialBlockType.CATALYST_CROSSHAIR)
            } else {
                PolyominoCatalog.instantiate(PolyominoCatalog.TETRO_FAMILIES[plan.slot2Family][plan.slot2Variant])
            }
        )

        for (i in 0..2) {
            tray[i] = basePieces[plan.slotOrder[i]]
        }
        return tray
    }

    override fun onMoveCommitted() {}

    override fun reset() {
        prng = activeSeed?.let { Random(it) } ?: Random.Default
    }
}
