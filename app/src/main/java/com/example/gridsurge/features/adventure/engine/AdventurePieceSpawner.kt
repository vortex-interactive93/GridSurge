package com.example.gridsurge.features.adventure.engine

import com.example.gridsurge.core.CellType
import com.example.gridsurge.features.adventure.model.AdventureRunState
import com.example.gridsurge.features.adventure.model.AugmentType
import com.example.gridsurge.game.engine.BitboardFeasibilityEngine
import com.example.gridsurge.game.model.PolyOffset
import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.game.model.PolyominoCatalog
import com.example.gridsurge.game.model.ShapeBlueprint
import com.example.gridsurge.game.spawner.PieceSpawner
import kotlin.random.Random

class AdventurePieceSpawner(
    private val runState: AdventureRunState
) : PieceSpawner {

    companion object {
        private const val WARP_COOLDOWN_MOVES = 5
    }

    var currentLevelNumber: Int = 1
    private var movesSinceLastWarp = WARP_COOLDOWN_MOVES
    private var traysSinceLastHeavyRect = 2
    private val prng = Random.Default

    override fun nextTray(boardOccupancy: Float, comboStreak: Int, boardMask: ULong): Array<PolyShape?> {
        return generateTacticalTray(
            grid = IntArray(64),
            activeCores = emptyList(),
            sectorId = 1,
            movesRemaining = 10,
            boardOccupancy = boardOccupancy,
            comboStreak = comboStreak,
            boardMask = boardMask
        )
    }

    fun generateTacticalTray(
        grid: IntArray,
        activeCores: List<Pair<Int, Int>>,
        sectorId: Int,
        movesRemaining: Int,
        boardOccupancy: Float,
        comboStreak: Int,
        boardMask: ULong
    ): Array<PolyShape?> {
        var bestTray: Array<PolyShape?> = arrayOfNulls(3)
        var maxFitting = 0

        // Attempt up to 16 candidate rolls to find a sequentially solvable tray
        for (attempt in 0 until 16) {
            val candidateTray = buildRawTacticalTray(grid, activeCores, sectorId, movesRemaining, boardOccupancy, attempt)

            val fittingCount = candidateTray.filterNotNull().count { shape ->
                BitboardFeasibilityEngine.canPlaceShape(boardMask, shape.offsets)
            }
            if (fittingCount > maxFitting) {
                maxFitting = fittingCount
                bestTray = candidateTray
            }

            // Verify sequential 3-piece solvability
            if (isTraySequentiallySolvable(grid, candidateTray)) {
                updateHeavyRectTracker(candidateTray)
                return candidateTray
            }
        }

        // Fallback: If board is severely choked, ensure at least slot 0/1 fit if possible
        if (maxFitting < 1) {
            bestTray[0] = PolyominoCatalog.instantiate(PolyominoCatalog.FAMILY_DOT.random(prng))
            bestTray[1] = PolyominoCatalog.instantiate(PolyominoCatalog.FAMILY_DOMINO.random(prng))
        }

        updateHeavyRectTracker(bestTray)
        return bestTray
    }

    private fun updateHeavyRectTracker(tray: Array<PolyShape?>) {
        val chosenShape2 = tray.getOrNull(2)
        val isHeavy = chosenShape2?.id?.lowercase()?.let { it.contains("rect_3x2") || it.contains("rect_2x3") } ?: false
        if (isHeavy) {
            traysSinceLastHeavyRect = 0
        } else {
            traysSinceLastHeavyRect++
        }
    }

    private fun buildRawTacticalTray(
        grid: IntArray,
        activeCores: List<Pair<Int, Int>>,
        sectorId: Int,
        movesRemaining: Int,
        boardOccupancy: Float,
        attempt: Int
    ): Array<PolyShape?> {
        val tray = arrayOfNulls<PolyShape>(3)

        // Slot 0 — Precision / Cavity Filler
        val slot0Blueprint = pickCavityFillerBlueprint(grid, activeCores, boardOccupancy)
        tray[0] = PolyominoCatalog.instantiate(slot0Blueprint)

        // Slot 1 — Core-Line Builder
        var slot1Blueprint = pickCoreLineBuilderBlueprint(grid, activeCores, sectorId, movesRemaining, boardOccupancy, attempt)

        // Prevent low-density double-dot trays on 0-core LINE_CLEANSE stages when board occupancy is low
        if (activeCores.isEmpty() && boardOccupancy < 0.45f && slot0Blueprint.offsets.size <= 2 && slot1Blueprint.offsets.size <= 2) {
            val largerCandidates = PolyominoCatalog.STANDARD_POOL.filter { candidate ->
                candidate.offsets.size >= 3 && canPlaceShapeAnywhere(grid, candidate.offsets)
            }
            if (largerCandidates.isNotEmpty()) {
                slot1Blueprint = largerCandidates.shuffled(prng).first()
            }
        }

        tray[1] = PolyominoCatalog.instantiate(slot1Blueprint)

        // Slot 2 — Tactical Challenge Piece
        val hasOverhang = isOverhangPiece(tray[0]) || isOverhangPiece(tray[1])
        val slot2Blueprint = pickTacticalChallengeBlueprint(grid, sectorId, boardOccupancy, hasOverhang)
        tray[2] = PolyominoCatalog.instantiate(slot2Blueprint)

        return tray
    }

    private fun pickCavityFillerBlueprint(
        grid: IntArray,
        activeCores: List<Pair<Int, Int>>,
        boardOccupancy: Float
    ): ShapeBlueprint {
        val isCavityCompressorActive = boardOccupancy >= 0.65f && runState.hasAugment(AugmentType.CAVITY_COMPRESSOR)
        val pool = if (isCavityCompressorActive) {
            PolyominoCatalog.FAMILY_DOT + PolyominoCatalog.FAMILY_DOMINO + PolyominoCatalog.FAMILY_TRIO_CORNER
        } else {
            PolyominoCatalog.MICRO_FAMILIES.flatten()
        }

        val coreRows = activeCores.map { it.first }.toSet()
        val coreCols = activeCores.map { it.second }.toSet()

        var bestBlueprint = pool.random(prng)
        var bestScore = -1000f

        for (candidate in pool.shuffled(prng)) {
            for (r in 0 until 8) {
                for (c in 0 until 8) {
                    if (canPlaceShapeOnGrid(grid, candidate.offsets, r, c)) {
                        val contactDensity = countAdjacentOccupied(grid, candidate.offsets, r, c).toFloat() / candidate.offsets.size.toFloat()
                        val isCoreRowCol = r in coreRows || candidate.offsets.any { (r + it.y) in coreRows } || c in coreCols || candidate.offsets.any { (c + it.x) in coreCols }
                        val coreBonus = if (isCoreRowCol) 5f else 0f
                        val jitter = prng.nextFloat() * 0.75f
                        val score = contactDensity + coreBonus + jitter

                        if (score > bestScore) {
                            bestScore = score
                            bestBlueprint = candidate
                        }
                    }
                }
            }
        }
        return bestBlueprint
    }

    private fun pickCoreLineBuilderBlueprint(
        grid: IntArray,
        activeCores: List<Pair<Int, Int>>,
        sectorId: Int,
        movesRemaining: Int,
        boardOccupancy: Float,
        attempt: Int
    ): ShapeBlueprint {
        val rowFilledCounts = IntArray(8)
        val colFilledCounts = IntArray(8)
        for (r in 0 until 8) {
            var rCount = 0
            for (c in 0 until 8) {
                if (grid[r * 8 + c] != 0) rCount++
            }
            rowFilledCounts[r] = rCount
        }
        for (c in 0 until 8) {
            var cCount = 0
            for (r in 0 until 8) {
                if (grid[r * 8 + c] != 0) cCount++
            }
            colFilledCounts[c] = cCount
        }

        val candidatePool = PolyominoCatalog.STANDARD_POOL.filter { bp ->
            val isSZ = bp.id.contains("tetro_s") || bp.id.contains("tetro_z")
            when {
                isSZ && sectorId == 1 -> false
                isSZ -> prng.nextFloat() < 0.20f
                else -> true
            }
        }
        val candidates = candidatePool.shuffled(prng)

        val baseProb = when (sectorId) {
            1 -> 0.65f
            2, 3 -> 0.45f
            else -> 0.30f
        }
        val targetProb = if (boardOccupancy > 0.70f || movesRemaining <= 5 || attempt >= 8) 0.80f else baseProb

        val coreRows = activeCores.map { it.first }.toSet()
        val coreCols = activeCores.map { it.second }.toSet()

        if (activeCores.isNotEmpty() && prng.nextFloat() < targetProb) {
            var bestBlueprint: ShapeBlueprint? = null
            var bestScore = -1000f

            for (candidate in candidates) {
                for (r in 0 until 8) {
                    for (c in 0 until 8) {
                        if (canPlaceShapeOnGrid(grid, candidate.offsets, r, c)) {
                            var score = prng.nextFloat() * 0.75f

                            val fillsCoreRow = r in coreRows || candidate.offsets.any { (r + it.y) in coreRows }
                            val fillsCoreCol = c in coreCols || candidate.offsets.any { (c + it.x) in coreCols }
                            if (fillsCoreRow || fillsCoreCol) score += 15f

                            for (cr in coreRows) {
                                val addedInRow = candidate.offsets.count { (r + it.y) == cr }
                                if (addedInRow > 0) {
                                    val totalInRow = rowFilledCounts[cr] + addedInRow
                                    when (totalInRow) {
                                        8 -> score += 50f
                                        7 -> score += 20f
                                        6 -> score += 10f
                                    }
                                }
                            }

                            for (cc in coreCols) {
                                val addedInCol = candidate.offsets.count { (c + it.x) == cc }
                                if (addedInCol > 0) {
                                    val totalInCol = colFilledCounts[cc] + addedInCol
                                    when (totalInCol) {
                                        8 -> score += 50f
                                        7 -> score += 20f
                                        6 -> score += 10f
                                    }
                                }
                            }

                            if (score > bestScore) {
                                bestScore = score
                                bestBlueprint = candidate
                            }
                        }
                    }
                }
            }
            if (bestBlueprint != null && bestScore > 0f) {
                return bestBlueprint
            }
        }

        // Fallback: Pick a clean fitting workhorse piece
        val fitting = candidates.filter { canPlaceShapeAnywhere(grid, it.offsets) }
        return fitting.firstOrNull() ?: PolyominoCatalog.FAMILY_DOMINO.random(prng)
    }

    private fun pickTacticalChallengeBlueprint(
        grid: IntArray,
        sectorId: Int,
        boardOccupancy: Float,
        hasOverhangInTray: Boolean
    ): ShapeBlueprint {
        val szWeight = when (sectorId) {
            1 -> 0.10f
            2, 3 -> 0.20f
            else -> 0.30f
        }
        val includeSZBranch = !hasOverhangInTray && (prng.nextFloat() < szWeight)

        val isCavityCompressorActive = boardOccupancy >= 0.65f && runState.hasAugment(AugmentType.CAVITY_COMPRESSOR)

        val basePool = when {
            isCavityCompressorActive -> {
                PolyominoCatalog.FAMILY_DOT + PolyominoCatalog.FAMILY_DOMINO + PolyominoCatalog.FAMILY_TRIO_CORNER
            }
            boardOccupancy < 0.45f -> {
                PolyominoCatalog.FAMILY_TETRO_O + PolyominoCatalog.FAMILY_TETRO_I + PolyominoCatalog.FAMILY_TETRO_L + PolyominoCatalog.FAMILY_TETRO_J + PolyominoCatalog.HEAVY_RECT
            }
            boardOccupancy < 0.70f -> {
                PolyominoCatalog.FAMILY_TETRO_O + PolyominoCatalog.FAMILY_TETRO_L + PolyominoCatalog.FAMILY_TETRO_J + PolyominoCatalog.FAMILY_TETRO_T + PolyominoCatalog.FAMILY_TRIO_LINE
            }
            else -> {
                PolyominoCatalog.MICRO_FAMILIES.flatten() + PolyominoCatalog.FAMILY_TETRO_I
            }
        }

        val fullPool = if (includeSZBranch && !isCavityCompressorActive) {
            basePool + PolyominoCatalog.FAMILY_TETRO_S + PolyominoCatalog.FAMILY_TETRO_Z
        } else {
            basePool
        }

        val filteredPool = fullPool.filter { bp ->
            val isOverhang = isOverhangBlueprint(bp)
            val isSZ = bp.id.contains("tetro_s") || bp.id.contains("tetro_z")
            val isHeavyRect = bp.id.contains("rect_3x2") || bp.id.contains("rect_2x3")

            if (isHeavyRect) {
                if (boardOccupancy >= 0.38f || traysSinceLastHeavyRect < 2 || runState.isBossActive || runState.isCriticalState) {
                    return@filter false
                }
            }

            if (hasOverhangInTray) {
                if (isOverhang) return@filter false
            } else {
                if (isSZ && !includeSZBranch) return@filter false
            }

            true
        }

        val candidates = filteredPool.ifEmpty { PolyominoCatalog.FAMILY_DOMINO }.shuffled(prng)
        val fitting = candidates.filter { canPlaceShapeAnywhere(grid, it.offsets) }
        return fitting.firstOrNull() ?: candidates.first()
    }

    private fun isOverhangBlueprint(bp: ShapeBlueprint): Boolean {
        val id = bp.id.lowercase()
        return id.contains("tetro_s") || id.contains("tetro_z") || id.contains("tetro_t")
    }

    private fun isOverhangPiece(shape: PolyShape?): Boolean {
        if (shape == null) return false
        val id = shape.id.lowercase()
        return id.contains("tetro_s") || id.contains("tetro_z") || id.contains("tetro_t")
    }

    private fun countAdjacentOccupied(grid: IntArray, offsets: List<PolyOffset>, row: Int, col: Int): Int {
        var count = 0
        for (off in offsets) {
            val r = row + off.y
            val c = col + off.x
            val neighbors = listOf(r - 1 to c, r + 1 to c, r to c - 1, r to c + 1)
            for ((nr, nc) in neighbors) {
                if (nr !in 0 until 8 || nc !in 0 until 8 || grid[nr * 8 + nc] != 0) {
                    count++
                }
            }
        }
        return count
    }

    private fun canPlaceShapeOnGrid(grid: IntArray, offsets: List<PolyOffset>, row: Int, col: Int): Boolean {
        for (off in offsets) {
            val r = row + off.y
            val c = col + off.x
            if (r !in 0 until 8 || c !in 0 until 8) return false
            if (grid[r * 8 + c] != 0) return false
        }
        return true
    }

    private fun canPlaceShapeAnywhere(grid: IntArray, offsets: List<PolyOffset>): Boolean {
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (canPlaceShapeOnGrid(grid, offsets, r, c)) return true
            }
        }
        return false
    }

    private fun simulatePlacementAndClears(
        src: IntArray,
        offsets: List<PolyOffset>,
        row: Int,
        col: Int,
        dst: IntArray
    ) {
        System.arraycopy(src, 0, dst, 0, 64)
        for (off in offsets) {
            val r = row + off.y
            val c = col + off.x
            if (r in 0 until 8 && c in 0 until 8) {
                dst[r * 8 + c] = CellType.STANDARD_BLOCK.id
            }
        }
        val fullRows = BooleanArray(8)
        val fullCols = BooleanArray(8)
        for (r in 0 until 8) {
            var rowFull = true
            for (c in 0 until 8) {
                if (dst[r * 8 + c] == CellType.EMPTY.id) {
                    rowFull = false
                    break
                }
            }
            fullRows[r] = rowFull
        }
        for (c in 0 until 8) {
            var colFull = true
            for (r in 0 until 8) {
                if (dst[r * 8 + c] == CellType.EMPTY.id) {
                    colFull = false
                    break
                }
            }
            fullCols[c] = colFull
        }
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (fullRows[r] || fullCols[c]) {
                    val cellVal = dst[r * 8 + c]
                    if (cellVal == CellType.CORE_INTACT.id) {
                        dst[r * 8 + c] = CellType.CORE_CRACKED.id
                    } else {
                        dst[r * 8 + c] = CellType.EMPTY.id
                    }
                }
            }
        }
    }

    private fun isTraySequentiallySolvable(grid: IntArray, tray: Array<PolyShape?>): Boolean {
        val shapes = tray.filterNotNull()
        if (shapes.size < 3) return true

        val scratchG1 = IntArray(64)
        val scratchG2 = IntArray(64)

        val perms = arrayOf(
            intArrayOf(0, 1, 2), intArrayOf(0, 2, 1),
            intArrayOf(1, 0, 2), intArrayOf(1, 2, 0),
            intArrayOf(2, 0, 1), intArrayOf(2, 1, 0)
        )

        for (perm in perms) {
            val s0 = shapes[perm[0]]
            val s1 = shapes[perm[1]]
            val s2 = shapes[perm[2]]

            val s0Placements = findValidPlacements(grid, s0.offsets, limit = 10)
            for (p0 in s0Placements) {
                val r0 = p0 / 8
                val c0 = p0 % 8
                simulatePlacementAndClears(grid, s0.offsets, r0, c0, scratchG1)

                val s1Placements = findValidPlacements(scratchG1, s1.offsets, limit = 10)
                for (p1 in s1Placements) {
                    val r1 = p1 / 8
                    val c1 = p1 % 8
                    simulatePlacementAndClears(scratchG1, s1.offsets, r1, c1, scratchG2)

                    if (canPlaceShapeAnywhere(scratchG2, s2.offsets)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun findValidPlacements(grid: IntArray, offsets: List<PolyOffset>, limit: Int = 10): List<Int> {
        val clearing = mutableListOf<Int>()
        val normal = mutableListOf<Int>()

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (canPlaceShapeOnGrid(grid, offsets, r, c)) {
                    val pos = r * 8 + c
                    if (causesLineClear(grid, offsets, r, c)) {
                        clearing.add(pos)
                    } else {
                        normal.add(pos)
                    }
                }
            }
        }

        val result = ArrayList<Int>(minOf(limit, clearing.size + normal.size))
        for (pos in clearing) {
            if (result.size >= limit) break
            result.add(pos)
        }
        for (pos in normal) {
            if (result.size >= limit) break
            result.add(pos)
        }
        return result
    }

    private fun causesLineClear(grid: IntArray, offsets: List<PolyOffset>, r: Int, c: Int): Boolean {
        for (off in offsets) {
            val tr = r + off.y
            var rowFilled = 0
            for (col in 0 until 8) {
                if (grid[tr * 8 + col] != 0) rowFilled++
            }
            var addedInRow = 0
            for (o in offsets) {
                if (r + o.y == tr) addedInRow++
            }
            if (rowFilled + addedInRow == 8) return true

            val tc = c + off.x
            var colFilled = 0
            for (row in 0 until 8) {
                if (grid[row * 8 + tc] != 0) colFilled++
            }
            var addedInCol = 0
            for (o in offsets) {
                if (c + o.x == tc) addedInCol++
            }
            if (colFilled + addedInCol == 8) return true
        }
        return false
    }

    override fun onMoveCommitted() {
        movesSinceLastWarp++
    }

    override fun reset() {
        movesSinceLastWarp = WARP_COOLDOWN_MOVES
        traysSinceLastHeavyRect = 2
    }
}
