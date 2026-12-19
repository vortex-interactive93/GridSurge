package com.example.gridsurge.game.input

import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import com.example.gridsurge.audio.HapticType
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.model.DragState
import com.example.gridsurge.game.model.LinePreviewState
import com.example.gridsurge.game.model.PolyShape
import com.example.gridsurge.game.model.SpecialBlockType
import com.example.gridsurge.features.adventure.model.HazardCellState
import com.example.gridsurge.game.core.HologramLineSolver
import com.example.gridsurge.game.engine.PlacementProjectionEngine
import com.example.gridsurge.game.engine.SpringPhysicsEngine
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

interface InteractionListener {
    fun onCommitDrop(shape: PolyShape, slotIndex: Int, col: Int, row: Int)
    fun onInvalidMove()
    fun requestInvalidate()
    fun triggerHaptic(constant: Int)
    fun isJammed(slotIndex: Int): Boolean
    fun getFlatGrid(): IntArray
    fun getHazardGrid(): Array<Array<HazardCellState>>?
    fun isInteractionLocked(): Boolean
    fun getCurrentTimeMs(): Long
    fun getComboStreak(): Int
    fun getComboMultiplier(): Int
    fun isTimeBlitzMode(): Boolean
    fun isTimeBlitzFeverActive(): Boolean
    fun canSwapPhaseReserve(): Boolean
    fun onSwapPhaseReserve(sourceDockSlotIndex: Int): Boolean
}

class InteractionHandler(
    private val density: Float,
    private val listener: InteractionListener
) {
    companion object {
        const val RESERVE_SLOT_INDEX = 3
    }

    val dragState = DragState()
    private val previewState = LinePreviewState()
    private val projectionEngine = PlacementProjectionEngine(gridSize = 8)
    private val springEngine = SpringPhysicsEngine(naturalFrequency = 28f, dampingRatio = 0.72f)
    private var lastHapticCellIndex = -1

    // Velocity tracker
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastTouchEventTimeMs = 0L
    private var velocityX = 0f
    private var velocityY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    // Phase Reserve tracking
    private var reserveTouchDownX = 0f
    private var reserveTouchDownY = 0f

    var cellSize = 0f
    var cellSpacing = 0f
    val boardRect = RectF()
    val dockSlotBounds = Array(3) { RectF() }
    var dockShapes = arrayOfNulls<PolyShape>(3)

    val reserveSlotBounds = RectF()
    var isReserveEnabled: Boolean = false
    var reservedShape: PolyShape? = null
    var isHoveringReserveSlot: Boolean = false

    fun handleTouchEvent(event: MotionEvent): Boolean {
        if (listener.isInteractionLocked()) {
            if (dragState.isDragging) {
                resetDrag()
                listener.requestInvalidate()
            }
            return false
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y

                // Cancel active spring if we touch the dock again
                if (dragState.isSpringing) {
                    dragState.isSpringing = false
                }
                
                val slotIndex = getTouchedTraySlot(x, y)
                if (slotIndex != null) {
                    val shape = dockShapes[slotIndex]!!

                    if (listener.isJammed(slotIndex)) {
                        SfxManager.playSfx(SfxType.INVALID_MOVE)
                        return true
                    }

                    activePointerId = event.getPointerId(0)
                    dragState.isDragging = true
                    dragState.isSpringing = false // Cancel any active spring
                    dragState.shape = shape
                    dragState.dockSlotIndex = slotIndex
                    dragState.scale = 1.0f // Normal size to match grid
                    
                    lastTouchX = x
                    lastTouchY = y
                    lastTouchEventTimeMs = event.eventTime
                    velocityX = 0f
                    velocityY = 0f

                    updateDragPosition(x, y, event.eventTime)
                    SfxManager.playTilePickup()
                    listener.requestInvalidate()
                    return true
                } else if (isReserveEnabled && reservedShape != null && isInsideReserveSlot(x, y)) {
                    val shape = reservedShape!!
                    activePointerId = event.getPointerId(0)
                    dragState.isDragging = true
                    dragState.isSpringing = false
                    dragState.shape = shape
                    dragState.dockSlotIndex = RESERVE_SLOT_INDEX
                    dragState.scale = 1.0f

                    reserveTouchDownX = x
                    reserveTouchDownY = y
                    lastTouchX = x
                    lastTouchY = y
                    lastTouchEventTimeMs = event.eventTime
                    velocityX = 0f
                    velocityY = 0f

                    updateDragPosition(x, y, event.eventTime)
                    SfxManager.playTilePickup()
                    listener.requestInvalidate()
                    return true
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (dragState.isDragging) {
                    val pointerIndex = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        event.findPointerIndex(activePointerId)
                    } else 0
                    if (pointerIndex >= 0) {
                        val px = event.getX(pointerIndex)
                        val py = event.getY(pointerIndex)
                        isHoveringReserveSlot = isReserveEnabled &&
                            dragState.dockSlotIndex in 0..2 &&
                            listener.canSwapPhaseReserve() &&
                            isInsideReserveSlot(px, py)
                        updateDragPosition(px, py, event.eventTime)
                        listener.requestInvalidate()
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val actionIndex = event.actionIndex
                if (dragState.isDragging && event.getPointerId(actionIndex) == activePointerId) {
                    val x = event.getX(actionIndex)
                    val y = event.getY(actionIndex)
                    updateDragPosition(x, y, event.eventTime)
                    if (dragState.dockSlotIndex in 0..2 && isHoveringReserveSlot && listener.onSwapPhaseReserve(dragState.dockSlotIndex)) {
                        resetDrag()
                    } else if (dragState.isValidPlacement && dragState.shape != null) {
                        listener.onCommitDrop(dragState.shape!!, dragState.dockSlotIndex, dragState.targetCol, dragState.targetRow)
                        resetDrag()
                    } else if (dragState.dockSlotIndex == RESERVE_SLOT_INDEX &&
                        hypot(x - reserveTouchDownX, y - reserveTouchDownY) < 18f * density &&
                        listener.onSwapPhaseReserve(RESERVE_SLOT_INDEX)
                    ) {
                        resetDrag()
                    } else if (dragState.shape != null) {
                        startSpringBack()
                        SfxManager.playSfx(SfxType.INVALID_MOVE)
                        SfxManager.playSfx(SfxType.TILE_DROP)
                        listener.onInvalidMove()
                    } else {
                        resetDrag()
                    }
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    listener.requestInvalidate()
                }
            }

            MotionEvent.ACTION_UP -> {
                if (dragState.isDragging) {
                    val pointerIndex = if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        event.findPointerIndex(activePointerId)
                    } else 0
                    var upX = lastTouchX
                    var upY = lastTouchY
                    if (pointerIndex >= 0) {
                        upX = event.getX(pointerIndex)
                        upY = event.getY(pointerIndex)
                        updateDragPosition(upX, upY, event.eventTime)
                    }
                    if (dragState.dockSlotIndex in 0..2 && isHoveringReserveSlot && listener.onSwapPhaseReserve(dragState.dockSlotIndex)) {
                        resetDrag()
                    } else if (dragState.isValidPlacement && dragState.shape != null) {
                        listener.onCommitDrop(dragState.shape!!, dragState.dockSlotIndex, dragState.targetCol, dragState.targetRow)
                        resetDrag()
                    } else if (dragState.dockSlotIndex == RESERVE_SLOT_INDEX &&
                        hypot(upX - reserveTouchDownX, upY - reserveTouchDownY) < 18f * density &&
                        listener.onSwapPhaseReserve(RESERVE_SLOT_INDEX)
                    ) {
                        resetDrag()
                    } else if (dragState.shape != null) {
                        // Initiate Spring-Back Return
                        startSpringBack()
                        SfxManager.playSfx(SfxType.INVALID_MOVE)
                        SfxManager.playSfx(SfxType.TILE_DROP)
                        listener.onInvalidMove()
                    } else {
                        resetDrag()
                    }
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                listener.requestInvalidate()
            }

            MotionEvent.ACTION_CANCEL -> {
                if (dragState.isDragging) {
                    if (dragState.shape != null) {
                        startSpringBack()
                    } else {
                        resetDrag()
                    }
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                listener.requestInvalidate()
            }
        }
        return true
    }

    private fun resetDrag() {
        dragState.reset()
        dragState.isSpringing = false
        isHoveringReserveSlot = false
        lastHapticCellIndex = -1
        activePointerId = MotionEvent.INVALID_POINTER_ID
    }

    private fun startSpringBack() {
        val slot = if (dragState.dockSlotIndex == RESERVE_SLOT_INDEX) {
            reserveSlotBounds.takeIf { !it.isEmpty } ?: return
        } else {
            dockSlotBounds.getOrNull(dragState.dockSlotIndex) ?: return
        }
        isHoveringReserveSlot = false
        
        dragState.isDragging = false
        dragState.isSpringing = true
        
        // Target: Center of the original dock slot
        val shape = dragState.shape ?: return
        val pieceCols = shape.offsets.maxOf { it.x } + 1
        val pieceRows = shape.offsets.maxOf { it.y } + 1
        
        val pieceW = pieceCols * cellSize + (pieceCols - 1) * cellSpacing
        val pieceH = pieceRows * cellSize + (pieceRows - 1) * cellSpacing
        
        val destX = slot.centerX() - pieceW / 2f
        val destY = slot.centerY() - pieceH / 2f
        
        springEngine.start(
            startX = dragState.visualPieceBounds.left,
            startY = dragState.visualPieceBounds.top,
            destX = destX,
            destY = destY,
            velX = velocityX.coerceIn(-2500f, 2500f),
            velY = velocityY.coerceIn(-2500f, 2500f)
        )
    }

    fun updatePhysics(dt: Float) {
        if (!dragState.isSpringing) return
        
        val pos = springEngine.update(dt)
        val pieceW = max(1f, dragState.visualPieceBounds.width())
        val pieceH = max(1f, dragState.visualPieceBounds.height())
        
        dragState.visualPieceBounds.set(pos.first, pos.second, pos.first + pieceW, pos.second + pieceH)
        
        // Scale blending: 1.15 lifted -> 1.0 settled (frame-rate independent)
        dragState.scale = 1.0f + (dragState.scale - 1.0f) * exp(-15.0f * dt)

        if (springEngine.isSettled) {
            resetDrag()
        }
    }

    fun getVelocity(): Pair<Float, Float> = Pair(velocityX, velocityY)

    private fun getTouchedTraySlot(touchX: Float, touchY: Float): Int? {
        val touchSlop = 12f * density
        for (i in 0 until 3) {
            val slotRect = dockSlotBounds[i]
            if (touchX >= slotRect.left - touchSlop && touchX <= slotRect.right + touchSlop &&
                touchY >= slotRect.top - touchSlop && touchY <= slotRect.bottom + touchSlop) {
                if (dockShapes[i] != null) return i
            }
        }
        return null
    }

    private fun isInsideReserveSlot(touchX: Float, touchY: Float): Boolean {
        if (reserveSlotBounds.isEmpty) return false
        val touchSlop = 12f * density
        return touchX >= reserveSlotBounds.left - touchSlop &&
            touchX <= reserveSlotBounds.right + touchSlop &&
            touchY >= reserveSlotBounds.top - touchSlop &&
            touchY <= reserveSlotBounds.bottom + touchSlop
    }

    private fun updateDragPosition(x: Float, y: Float, eventTimeMs: Long) {
        val shape = dragState.shape ?: return

        val elapsedMs = eventTimeMs - lastTouchEventTimeMs
        if (elapsedMs > 0L) {
            val dtSec = (elapsedMs / 1000f).coerceIn(0.004f, 0.05f)
            val instVx = (x - lastTouchX) / dtSec
            val instVy = (y - lastTouchY) / dtSec
            val smooth = 1f - exp(-25f * dtSec)
            velocityX += (instVx - velocityX) * smooth
            velocityY += (instVy - velocityY) * smooth
            lastTouchEventTimeMs = eventTimeMs
        }
        lastTouchX = x
        lastTouchY = y

        dragState.touchX = x
        dragState.touchY = y

        val pieceCols = shape.offsets.maxOf { it.x } + 1
        val pieceRows = shape.offsets.maxOf { it.y } + 1

        val calculatedW = pieceCols * cellSize + (pieceCols - 1) * cellSpacing
        val calculatedH = pieceRows * cellSize + (pieceRows - 1) * cellSpacing
        val pieceW = if (calculatedW > 0f) calculatedW else max(1f, cellSize)
        val pieceH = if (calculatedH > 0f) calculatedH else max(1f, cellSize)

        val liftOffset = 52f * density
        var visualLeft = x - pieceW / 2f
        var visualTop = y - liftOffset - pieceH

        val step = cellSize + cellSpacing
        var col = if (step > 0f) ((visualLeft - (boardRect.left + cellSpacing)) / step).roundToInt() else 0
        var row = if (step > 0f) ((visualTop - (boardRect.top + cellSpacing)) / step).roundToInt() else 0

        // P2 Fix: Center-clamping logic for 3x3 special abilities to fix perimeter desync
        val is3x3Special = shape.specialType == SpecialBlockType.QUANTUM_WARP_VORTEX
        val isSpecialBlock = shape.specialType == SpecialBlockType.QUANTUM_WARP_VORTEX ||
                shape.specialType == SpecialBlockType.CATALYST_CROSSHAIR ||
                shape.specialType == SpecialBlockType.NOVA_CORE_EXPLOSION

        val visualCenterX = visualLeft + pieceW / 2f
        val visualCenterY = visualTop + pieceH / 2f
        val isTouchInsideBoard = visualCenterX >= boardRect.left - 24f * density &&
                visualCenterX <= boardRect.right + 24f * density &&
                visualCenterY >= boardRect.top - 24f * density &&
                visualCenterY <= boardRect.bottom + 40f * density

        if (is3x3Special) {
            col = col.coerceIn(1, 6)
            row = row.coerceIn(1, 6)
        } else {
            col = col.coerceIn(0, 7)
            row = row.coerceIn(0, 7)
        }

        dragState.targetCol = col
        dragState.targetRow = row

        evaluatePlacement(shape, col, row)

        if (!isTouchInsideBoard && isSpecialBlock) {
            dragState.isValidPlacement = false
        }

        val is1x1SpecialRelic = isSpecialBlock && shape.offsets.size == 1

        if (is1x1SpecialRelic && dragState.isValidPlacement && col in 0..7 && row in 0..7 && step > 0f) {
            visualLeft = boardRect.left + cellSpacing + col * step
            visualTop = boardRect.top + cellSpacing + row * step
        }

        dragState.visualPieceBounds.set(visualLeft, visualTop, visualLeft + pieceW, visualTop + pieceH)

        val cellIdx = row * 8 + col
        if (dragState.isValidPlacement && cellIdx != lastHapticCellIndex) {
            SfxManager.triggerHaptic(if (dragState.totalLines > 0) HapticType.CLICK else HapticType.MAGNETIC_SNAP)
            lastHapticCellIndex = cellIdx
        } else if (!dragState.isValidPlacement) {
            lastHapticCellIndex = -1
        }
    }

    fun startExternalDrag(touchX: Float, touchY: Float, shape: PolyShape) {
        if (listener.isInteractionLocked()) return
        resetDrag()
        dragState.isDragging = true
        dragState.shape = shape
        dragState.dockSlotIndex = -1
        dragState.scale = 1.0f
        val nowMs = android.os.SystemClock.uptimeMillis()
        lastTouchX = touchX
        lastTouchY = touchY
        lastTouchEventTimeMs = nowMs
        velocityX = 0f
        velocityY = 0f
        updateDragPosition(touchX, touchY, nowMs)
        SfxManager.playTilePickup()
        listener.requestInvalidate()
    }

    fun updateExternalDrag(touchX: Float, touchY: Float) {
        if (!dragState.isDragging) return
        updateDragPosition(touchX, touchY, android.os.SystemClock.uptimeMillis())
        listener.requestInvalidate()
    }

    fun endExternalDrag() {
        if (!dragState.isDragging) return
        if (dragState.isValidPlacement && dragState.shape != null) {
            listener.onCommitDrop(dragState.shape!!, -1, dragState.targetCol, dragState.targetRow)
            resetDrag()
        } else {
            SfxManager.playSfx(SfxType.INVALID_MOVE)
            resetDrag()
        }
        listener.requestInvalidate()
    }

    fun cancelExternalDrag() {
        resetDrag()
        listener.requestInvalidate()
    }

    private fun evaluatePlacement(shape: PolyShape, anchorCol: Int, anchorRow: Int) {
        dragState.isValidPlacement = false
        dragState.rowsToClearMask = 0
        dragState.colsToClearMask = 0
        dragState.totalLines = 0

        val isBombPlacement = shape.specialType == SpecialBlockType.QUANTUM_WARP_VORTEX ||
                shape.specialType == SpecialBlockType.CATALYST_CROSSHAIR ||
                shape.specialType == SpecialBlockType.NOVA_CORE_EXPLOSION

        val currentGrid = listener.getFlatGrid()
        val hazardGrid = listener.getHazardGrid()

        HologramLineSolver.evaluateCandidatePlacement(
            gridMatrix = currentGrid,
            shapeOffsets = shape.offsets,
            anchorCol = anchorCol,
            anchorRow = anchorRow,
            outState = previewState,
            isSpecial = isBombPlacement,
            hazardMatrix = hazardGrid
        )

        dragState.isValidPlacement = previewState.isValidPlacement
        dragState.rowsToClearMask = previewState.rowMask
        dragState.colsToClearMask = previewState.colMask
        dragState.totalLines = previewState.totalLines

        projectionEngine.calculateProjection(
            dragState = dragState,
            gridMatrix = currentGrid,
            isSpecial = isBombPlacement,
            hazardMatrix = hazardGrid
        )

        if (dragState.isValidPlacement && dragState.totalLines > 0) {
            val lines = dragState.totalLines
            val currentStreak = listener.getComboStreak()
            val nextStreak = currentStreak + lines
            val bonus = when (lines) {
                1 -> 1
                2 -> 2
                3 -> 3
                else -> 4
            }
            val nextMult = listener.getComboMultiplier() + bonus

            if (listener.isTimeBlitzMode()) {
                val basePoints = when (lines) {
                    1 -> 100L
                    2 -> 300L
                    3 -> 700L
                    4 -> 1500L
                    else -> lines * 400L
                }
                val isFever = listener.isTimeBlitzFeverActive()
                val feverMult = if (isFever) 3.0f else 1.0f
                val comboMult = 1.0f + (nextStreak * 0.25f)
                dragState.projectedPoints = (basePoints * feverMult * comboMult).toInt()
                dragState.projectedIsFeverMultiplier = isFever
            } else {
                val placePoints = (shape.offsets.size * 15 * (1f + 0.1f * currentStreak)).toInt()
                val streakMult = minOf(1.0 + (nextStreak * 0.2), 5.0).toFloat()
                val lineScore = (lines * 250 * streakMult * nextMult).toInt()
                dragState.projectedPoints = placePoints + lineScore
                dragState.projectedIsFeverMultiplier = false
            }
            dragState.projectedComboStreak = nextStreak
            dragState.projectedComboMultiplier = nextMult
        }
    }
}
