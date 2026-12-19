package com.example.gridsurge.game.spawner

import com.example.gridsurge.game.engine.TraySolvabilityEngine
import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.game.model.PolyominoCatalog
import com.example.gridsurge.game.model.ShapeBlueprint
import kotlin.random.Random

/**
 * Smart Classic Mode Piece Spawner.
 * Enforces Trio Balance Architecture (Anchor + Slicer + Lifeline),
 * canonical family deduplication, overhang & heavy-shape caps,
 * sequential 3-piece bitboard solvability guarantees, and slot-shuffling.
 */
class ClassicPieceSpawner : PieceSpawner {

    companion object {
        private const val HEAVY_CONGESTION_LIMIT = 0.55f
        private const val LIFELINE_BIAS_THRESHOLD = 0.60f
        private const val PENTO_MIN_OCCUPANCY = 0.25f
        private const val MAX_SOLVABLE_ROLLS = 16
        private const val MAX_RESCUE_ROLLS = 8
    }

    private val prng = Random.Default
    private var heavyCooldownTrays: Int = 0

    // Core Anchor Pool (Space occupiers: 2x2 Square, T, L, J)
    private val coreAnchorFamilies = listOf(
        PolyominoCatalog.FAMILY_TETRO_O,
        PolyominoCatalog.FAMILY_TETRO_T,
        PolyominoCatalog.FAMILY_TETRO_L,
        PolyominoCatalog.FAMILY_TETRO_J
    )

    // Light overhang variety unlocked only on uncrowded boards
    private val overhangStepFamilies = listOf(
        PolyominoCatalog.FAMILY_TETRO_S,
        PolyominoCatalog.FAMILY_TETRO_Z
    )

    // Slicer Pool (Straight line clearers: 2-bar, 3-bar, 4-bar, 5-bar)
    private val slicerFamilies = listOf(
        PolyominoCatalog.FAMILY_DOMINO,
        PolyominoCatalog.FAMILY_TRIO_LINE,
        PolyominoCatalog.FAMILY_TETRO_I,
        PolyominoCatalog.FAMILY_PENTO_LINE
    )

    // Lifeline / Balancer Pool (Small rescue pieces: 1x1 Dot, Domino, Trio Corner)
    private val lifelineFamilies = listOf(
        PolyominoCatalog.FAMILY_DOT,
        PolyominoCatalog.FAMILY_DOMINO,
        PolyominoCatalog.FAMILY_TRIO_CORNER
    )

    private val rescuePriorityPool: List<List<ShapeBlueprint>> = listOf(
        PolyominoCatalog.FAMILY_DOT,
        PolyominoCatalog.FAMILY_DOMINO,
        PolyominoCatalog.FAMILY_TRIO_CORNER,
        PolyominoCatalog.FAMILY_TRIO_LINE,
        PolyominoCatalog.FAMILY_TETRO_O,
        PolyominoCatalog.FAMILY_TETRO_I,
        PolyominoCatalog.FAMILY_TETRO_L,
        PolyominoCatalog.FAMILY_TETRO_J
    )

    var isWalkthroughTray: Boolean = false

    override fun nextTray(boardOccupancy: Float, comboStreak: Int, boardMask: ULong): Array<PolyShape?> {
        if (isWalkthroughTray) {
            isWalkthroughTray = false
            return arrayOf(
                PolyominoCatalog.instantiate(PolyominoCatalog.MONOMINO_1X1),
                PolyominoCatalog.instantiate(PolyominoCatalog.FAMILY_DOMINO.first()),
                PolyominoCatalog.instantiate(PolyominoCatalog.FAMILY_TRIO_LINE.first())
            )
        }

        var selectedBlueprints: List<ShapeBlueprint>? = null

        // 1. Roll balanced trio candidates until sequentially solvable on current bitboard
        for (attempt in 0 until MAX_SOLVABLE_ROLLS) {
            val candidate = rollBalancedCandidate(boardOccupancy)
            if (TraySolvabilityEngine.isTraySequentiallySolvable(boardMask, candidate.map { it.offsets })) {
                selectedBlueprints = candidate
                break
            }
        }

        // 2. Tight-board rescue rolls (heavier micro bias + smaller fitments)
        if (selectedBlueprints == null) {
            for (attempt in 0 until MAX_RESCUE_ROLLS) {
                val candidate = rollRescueCandidate()
                if (TraySolvabilityEngine.isTraySequentiallySolvable(boardMask, candidate.map { it.offsets })) {
                    selectedBlueprints = candidate
                    break
                }
            }
        }

        // 3. Last-resort rescue: build from individual pieces that actually fit right now
        val resolvedBlueprints = selectedBlueprints ?: buildFittingFallback(boardMask)

        // Update heavy-shape cooldown (3x2/2x3 Rect or 5-bar)
        val spawnedHeavy = resolvedBlueprints.any { bp ->
            val key = getFamilyKey(bp.id)
            key == "rect" || key == "pento"
        }
        heavyCooldownTrays = if (spawnedHeavy) 2 else (heavyCooldownTrays - 1).coerceAtLeast(0)

        // 4. Slot-Shuffling across the 3 tray slots
        val shuffledIndices = listOf(0, 1, 2).shuffled(prng)
        val finalTray = arrayOfNulls<PolyShape>(3)
        for (i in 0..2) {
            finalTray[i] = PolyominoCatalog.instantiate(resolvedBlueprints[shuffledIndices[i]])
        }
        return finalTray
    }

    private fun rollBalancedCandidate(boardOccupancy: Float): List<ShapeBlueprint> {
        val chosenKeys = mutableSetOf<String>()
        var overhangCount = 0

        val allowHeavy = heavyCooldownTrays == 0 && boardOccupancy < HEAVY_CONGESTION_LIMIT
        val canSpawnPento = allowHeavy && boardOccupancy >= PENTO_MIN_OCCUPANCY

        // Tool A — The Anchor
        val anchorPool = buildList {
            addAll(coreAnchorFamilies)
            if (allowHeavy) add(PolyominoCatalog.FAMILY_HEAVY_RECT)
            if (boardOccupancy < HEAVY_CONGESTION_LIMIT && prng.nextFloat() < 0.14f) {
                add(overhangStepFamilies.random(prng))
            }
        }
        val anchorFamily = anchorPool.random(prng)
        val anchorBp = anchorFamily.random(prng)
        val anchorKey = getFamilyKey(anchorBp.id)
        chosenKeys.add(anchorKey)
        if (isOverhangKey(anchorKey)) overhangCount++

        // Tool B — The Slicer (Straight Line Cleaner)
        val availableSlicers = slicerFamilies
            .filterNot { getFamilyKey(it.first().id) in chosenKeys }
            .filter { family ->
                val key = getFamilyKey(family.first().id)
                (canSpawnPento || key != "pento") && (overhangCount == 0 || !isOverhangKey(key))
            }
        val slicerFamily = (availableSlicers.ifEmpty { slicerFamilies }).random(prng)
        val slicerBp = slicerFamily.random(prng)
        val slicerKey = getFamilyKey(slicerBp.id)
        chosenKeys.add(slicerKey)
        if (isOverhangKey(slicerKey)) overhangCount++

        // Tool C — The Lifeline (Small Rescue Piece)
        val lifelinePool = if (boardOccupancy >= LIFELINE_BIAS_THRESHOLD) {
            listOf(PolyominoCatalog.FAMILY_DOT, PolyominoCatalog.FAMILY_DOMINO, PolyominoCatalog.FAMILY_DOMINO, PolyominoCatalog.FAMILY_TRIO_CORNER)
        } else {
            lifelineFamilies
        }
        val availableLifelines = lifelinePool
            .filterNot { getFamilyKey(it.first().id) in chosenKeys }
            .filter { family -> overhangCount == 0 || !isOverhangKey(getFamilyKey(family.first().id)) }
        val lifelineFamily = (availableLifelines.ifEmpty { lifelinePool }).random(prng)
        val lifelineBp = lifelineFamily.random(prng)

        return listOf(anchorBp, slicerBp, lifelineBp)
    }

    private fun rollRescueCandidate(): List<ShapeBlueprint> {
        val chosenKeys = mutableSetOf<String>()
        val result = ArrayList<ShapeBlueprint>(3)
        val tightMicros = listOf(PolyominoCatalog.FAMILY_DOT, PolyominoCatalog.FAMILY_DOMINO, PolyominoCatalog.FAMILY_TRIO_CORNER)
        repeat(2) {
            val pool = tightMicros.filterNot { getFamilyKey(it.first().id) in chosenKeys }.ifEmpty { tightMicros }
            val bp = pool.random(prng).random(prng)
            chosenKeys.add(getFamilyKey(bp.id))
            result.add(bp)
        }
        val finisherPool = listOf(
            PolyominoCatalog.FAMILY_TRIO_LINE,
            PolyominoCatalog.FAMILY_TETRO_O,
            PolyominoCatalog.FAMILY_TETRO_L,
            PolyominoCatalog.FAMILY_TETRO_J,
            PolyominoCatalog.FAMILY_DOMINO,
            PolyominoCatalog.FAMILY_DOT
        ).filterNot { getFamilyKey(it.first().id) in chosenKeys }
        result.add((finisherPool.ifEmpty { listOf(PolyominoCatalog.FAMILY_DOT) }).random(prng).random(prng))
        return result
    }

    private fun buildFittingFallback(boardMask: ULong): List<ShapeBlueprint> {
        val fittingChosen = ArrayList<ShapeBlueprint>(3)
        val chosenKeys = mutableSetOf<String>()

        for (family in rescuePriorityPool) {
            val key = getFamilyKey(family.first().id)
            if (key in chosenKeys) continue
            val fittingVariant = family.shuffled(prng).firstOrNull { variant ->
                TraySolvabilityEngine.canPlaceAnywhere(boardMask, variant.offsets)
            }
            if (fittingVariant != null) {
                fittingChosen.add(fittingVariant)
                chosenKeys.add(key)
                if (fittingChosen.size == 3) break
            }
        }

        while (fittingChosen.size < 3) {
            fittingChosen.add(PolyominoCatalog.MONOMINO_1X1)
        }
        return fittingChosen
    }

    private fun getFamilyKey(shapeId: String): String {
        return when {
            shapeId.startsWith("dot") -> "dot"
            shapeId.startsWith("domino") -> "domino"
            shapeId.startsWith("trio") -> "trio_line"
            shapeId.startsWith("corner") -> "corner"
            shapeId.startsWith("rect") -> "rect"
            shapeId.startsWith("pento") -> "pento"
            shapeId.startsWith("tetro_") -> shapeId.split("_").take(2).joinToString("_")
            else -> shapeId
        }
    }

    private fun isOverhangKey(familyKey: String): Boolean {
        return familyKey == "tetro_t" || familyKey == "tetro_s" || familyKey == "tetro_z"
    }

    override fun onMoveCommitted() {}

    override fun reset() {
        heavyCooldownTrays = 0
        isWalkthroughTray = false
    }
}
