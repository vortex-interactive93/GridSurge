package com.example.gridsurge.game.engine

import com.example.gridsurge.game.model.PolyOffset

/**
 * Pure-Kotlin 64-bit bitboard sequential tray solvability analyzer.
 * Evaluates whether a 3-piece (or N-piece) tray has at least one valid placement sequence
 * on the 8x8 board, including intermediate row and column line clears between placements.
 */
object TraySolvabilityEngine {

    private val ROW_MASKS = Array(8) { r -> 0xFFuL shl (r * 8) }
    private val COL_MASKS = Array(8) { c -> 0x0101010101010101uL shl c }

    /**
     * Clears any full 8-cell rows and columns simultaneously, matching GridEngine line resolution.
     */
    fun applyLineClears(boardMask: ULong): ULong {
        var clearMask = 0uL
        for (r in 0 until 8) {
            val rowMask = ROW_MASKS[r]
            if ((boardMask and rowMask) == rowMask) {
                clearMask = clearMask or rowMask
            }
        }
        for (c in 0 until 8) {
            val colMask = COL_MASKS[c]
            if ((boardMask and colMask) == colMask) {
                clearMask = clearMask or colMask
            }
        }
        return boardMask and clearMask.inv()
    }

    /**
     * Normalizes shape offsets to (0, 0) top-left and precomputes all 64-bit placement masks on an 8x8 board.
     */
    fun placementMasks(offsets: List<PolyOffset>): LongArray {
        if (offsets.isEmpty()) return LongArray(0)
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = Int.MIN_VALUE
        var maxY = Int.MIN_VALUE
        for (o in offsets) {
            if (o.x < minX) minX = o.x
            if (o.y < minY) minY = o.y
            if (o.x > maxX) maxX = o.x
            if (o.y > maxY) maxY = o.y
        }
        val width = maxX - minX + 1
        val height = maxY - minY + 1
        if (width > 8 || height > 8) return LongArray(0)

        var baseMask = 0uL
        for (o in offsets) {
            val nx = o.x - minX
            val ny = o.y - minY
            baseMask = baseMask or (1uL shl (ny * 8 + nx))
        }

        val maxRow = 8 - height
        val maxCol = 8 - width
        val result = LongArray((maxRow + 1) * (maxCol + 1))
        var idx = 0
        for (r in 0..maxRow) {
            val rowShift = r * 8
            for (c in 0..maxCol) {
                result[idx++] = (baseMask shl (rowShift + c)).toLong()
            }
        }
        return result
    }

    fun canPlaceAnywhere(boardMask: ULong, offsets: List<PolyOffset>): Boolean {
        val masks = placementMasks(offsets)
        for (rawMask in masks) {
            val m = rawMask.toULong()
            if ((boardMask and m) == 0uL) return true
        }
        return false
    }

    /**
     * Returns true if at least one ordering and valid placement sequence exists for all shapes in [shapeOffsets],
     * simulating intermediate row/column clears after each drop.
     */
    fun isTraySequentiallySolvable(
        boardMask: ULong,
        shapeOffsets: List<List<PolyOffset>>,
        maxSearchNodes: Int = 1500
    ): Boolean {
        if (shapeOffsets.isEmpty()) return true
        val pieceMasks = Array(shapeOffsets.size) { i -> placementMasks(shapeOffsets[i]) }
        if (pieceMasks.any { it.isEmpty() }) return false

        val nodeCounter = intArrayOf(0)
        val visitedByRemaining = Array(1 shl shapeOffsets.size) { HashSet<Long>(32) }
        return dfsAnyOrder(
            boardMask = boardMask,
            pieceMasks = pieceMasks,
            remainingMask = (1 shl shapeOffsets.size) - 1,
            pieceCount = shapeOffsets.size,
            nodeCounter = nodeCounter,
            maxSearchNodes = maxSearchNodes,
            visitedByRemaining = visitedByRemaining
        )
    }

    private fun dfsAnyOrder(
        boardMask: ULong,
        pieceMasks: Array<LongArray>,
        remainingMask: Int,
        pieceCount: Int,
        nodeCounter: IntArray,
        maxSearchNodes: Int,
        visitedByRemaining: Array<HashSet<Long>>
    ): Boolean {
        if (remainingMask == 0) return true
        if (nodeCounter[0] >= maxSearchNodes) return false

        if (!visitedByRemaining[remainingMask].add(boardMask.toLong())) return false

        nodeCounter[0]++
        for (i in 0 until pieceCount) {
            val bit = 1 shl i
            if ((remainingMask and bit) == 0) continue
            val candidateMasks = pieceMasks[i]
            for (rawPlacement in candidateMasks) {
                val placement = rawPlacement.toULong()
                if ((boardMask and placement) == 0uL) {
                    val nextBoard = applyLineClears(boardMask or placement)
                    if (dfsAnyOrder(nextBoard, pieceMasks, remainingMask xor bit, pieceCount, nodeCounter, maxSearchNodes, visitedByRemaining)) {
                        return true
                    }
                    if (nodeCounter[0] >= maxSearchNodes) return false
                }
            }
        }
        return false
    }
}
