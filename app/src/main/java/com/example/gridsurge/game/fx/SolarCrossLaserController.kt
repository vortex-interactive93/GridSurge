package com.example.gridsurge.game.fx

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import androidx.core.graphics.withSave
import com.example.gridsurge.audio.HapticType
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.audio.VoxAction
import com.example.gridsurge.core.GridEngine
import com.example.gridsurge.game.model.CoreIntegrity
import com.example.gridsurge.game.model.GridCell
import com.example.gridsurge.game.model.SpecialBlockType
import com.example.gridsurge.game.render.BlockTextureCache
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import kotlin.math.cos
import kotlin.math.sin

class SolarCrossLaserController(
    private val density: Float
) {
    var isAnimating: Boolean = false
        private set

    var onAnimationEnd: (() -> Unit)? = null
    var onBeamDischarge: (() -> Unit)? = null
    var onTriggerShake: ((Float) -> Unit)? = null
    var onTriggerHaptic: ((HapticType) -> Unit)? = null

    private var targetRow: Int = 0
    private var targetCol: Int = 0

    private var elapsedMs: Float = 0f
    private val totalDurationMs: Float = 780f

    private var boardLeft: Float = 0f
    private var boardTop: Float = 0f
    private var boardRight: Float = 0f
    private var boardBottom: Float = 0f
    private var cellSize: Float = 0f
    private var cellSpacing: Float = 0f
    private var centerX: Float = 0f
    private var centerY: Float = 0f
    private var activeThemeKey: String = "glass"

    private var hasPlayedLockOnSfx = false
    private var hasPlayedDischargeSfx = false
    private var hasTriggeredBeamDischarge = false

    // Pre-allocated RectFs and Matrices (Zero per-frame allocations)
    private val horizBeamRect = RectF()
    private val vertBeamRect = RectF()
    private val blockMatrix = Matrix()
    private val blockBoundsRect = RectF()
    private val starburstPath = Path()
    private val afterglowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF6D00")
    }

    // Pre-allocated Paints
    private val flarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFF59D")
        maskFilter = BlurMaskFilter(14f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val guideLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#FFD600")
    }

    private val outerOrangeBloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF6D00")
        maskFilter = BlurMaskFilter(16f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val midGoldSheathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
        maskFilter = BlurMaskFilter(8f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val innerWhiteCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val burstRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        color = Color.parseColor("#FFD600")
    }

    private val plasmaRailGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF6D00")
        maskFilter = BlurMaskFilter(10f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val plasmaRailCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FFD600")
    }

    private val whiteHotFlashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val emberGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF6D00")
        maskFilter = BlurMaskFilter(3f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val emberCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
    }
    private var solarBeamShader: Any? = null
    private val solarBeamShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FFD600")
    }

    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
    }

    // Fixed pool of Inward Sparks for Phase 1 (12 items)
    private class InwardSpark {
        var angle: Float = 0f
        var startDistFactor: Float = 1.0f
    }
    private val sparkPool = Array(12) { i ->
        InwardSpark().apply {
            angle = (i * (2f * Math.PI.toFloat() / 12f)) + 0.15f
            startDistFactor = 1.2f + (i % 3) * 0.25f
        }
    }

    // Fixed pool of Captured Block Cells for Phase 2 (16 items max: 8 row + 8 col)
    private class CapturedCell {
        var isFilled: Boolean = false
        var gridCol: Int = 0
        var gridRow: Int = 0
        var color: Int = 0
        var specialType: SpecialBlockType = SpecialBlockType.NONE
        var cellCenterX: Float = 0f
        var cellCenterY: Float = 0f
        var shearDirX: Float = 0f
        var shearDirY: Float = 0f
    }
    private val capturedCells = Array(16) { CapturedCell() }
    private var capturedCellCount: Int = 0

    // Fixed pool of Molten Embers for Phase 2 & 3 (40 items)
    private class EmberParticle {
        var active: Boolean = false
        var x: Float = 0f
        var y: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var size: Float = 0f
        var life: Float = 0f
        var maxLife: Float = 1f
        var isGold: Boolean = true
    }
    private val emberPool = Array(40) { EmberParticle() }

    fun isTargetCell(col: Int, row: Int): Boolean {
        return isAnimating && elapsedMs < 140f && col == targetCol && row == targetRow
    }

    fun startLaser(
        targetCol: Int,
        targetRow: Int,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        engine: GridEngine,
        adventureGrid: Array<Array<GridCell>>? = null,
        themeKey: String = "glass"
    ) {
        this.targetCol = targetCol
        this.targetRow = targetRow
        this.boardLeft = boardRect.left
        this.boardTop = boardRect.top
        this.boardRight = boardRect.right
        this.boardBottom = boardRect.bottom
        this.cellSize = cellSize
        this.cellSpacing = cellSpacing
        this.activeThemeKey = themeKey

        this.centerX = boardLeft + cellSpacing + (targetCol + 0.5f) * (cellSize + cellSpacing)
        this.centerY = boardTop + cellSpacing + (targetRow + 0.5f) * (cellSize + cellSpacing)

        this.elapsedMs = 0f
        this.hasPlayedLockOnSfx = false
        this.hasPlayedDischargeSfx = false
        this.hasTriggeredBeamDischarge = false
        this.isAnimating = true

        snapshotCapturedCells(engine, adventureGrid)
        resetEmbers()
    }

    private fun snapshotCapturedCells(engine: GridEngine, adventureGrid: Array<Array<GridCell>>?) {
        capturedCellCount = 0
        // Snapshot row cells
        for (c in 0 until 8) {
            val advCell = adventureGrid?.getOrNull(targetRow)?.getOrNull(c)
            if (advCell != null && advCell.isCore && advCell.coreIntegrity != CoreIntegrity.DESTROYED && advCell.hitsRemaining > 1) {
                continue
            }

            val isFilledEngine = engine.getGridValue(c, targetRow) != 0
            val isFilledAdv = adventureGrid != null && adventureGrid[targetRow][c].isFilled
            if (isFilledEngine || isFilledAdv || c == targetCol) {
                if (capturedCellCount < capturedCells.size) {
                    val cell = capturedCells[capturedCellCount++]
                    cell.isFilled = true
                    cell.gridCol = c
                    cell.gridRow = targetRow
                    cell.color = if (c == targetCol) Color.parseColor("#FFD600") else engine.getCellColor(c, targetRow)
                    cell.specialType = if (c == targetCol) SpecialBlockType.CATALYST_CROSSHAIR else engine.getSpecialValue(targetRow * 8 + c)
                    cell.cellCenterX = boardLeft + cellSpacing + (c + 0.5f) * (cellSize + cellSpacing)
                    cell.cellCenterY = centerY
                    cell.shearDirX = 0f
                    cell.shearDirY = if (c % 2 == 0) -1f else 1f
                }
            }
        }
        // Snapshot col cells (skipping intersection cell targetRow)
        for (r in 0 until 8) {
            if (r == targetRow) continue
            val advCell = adventureGrid?.getOrNull(r)?.getOrNull(targetCol)
            if (advCell != null && advCell.isCore && advCell.coreIntegrity != CoreIntegrity.DESTROYED && advCell.hitsRemaining > 1) {
                continue
            }

            val isFilledEngine = engine.getGridValue(targetCol, r) != 0
            val isFilledAdv = adventureGrid != null && adventureGrid[r][targetCol].isFilled
            if (isFilledEngine || isFilledAdv) {
                if (capturedCellCount < capturedCells.size) {
                    val cell = capturedCells[capturedCellCount++]
                    cell.isFilled = true
                    cell.gridCol = targetCol
                    cell.gridRow = r
                    cell.color = engine.getCellColor(targetCol, r)
                    cell.specialType = engine.getSpecialValue(r * 8 + targetCol)
                    cell.cellCenterX = centerX
                    cell.cellCenterY = boardTop + cellSpacing + (r + 0.5f) * (cellSize + cellSpacing)
                    cell.shearDirX = if (r % 2 == 0) -1f else 1f
                    cell.shearDirY = 0f
                }
            }
        }
    }

    private fun resetEmbers() {
        var idx = 0
        for (i in 0 until capturedCellCount) {
            val cell = capturedCells[i]
            if (!cell.isFilled) continue
            for (k in 0 until 2) {
                if (idx >= emberPool.size) break
                val ember = emberPool[idx++]
                ember.active = true
                ember.x = cell.cellCenterX + ((i * 17) % 11 - 5) * density
                ember.y = cell.cellCenterY + ((i * 23) % 11 - 5) * density
                val angle = (idx * 0.785f) + 0.3f
                val speed = (1.5f + (idx % 4) * 0.8f) * density * 60f
                ember.vx = cos(angle) * speed
                ember.vy = sin(angle) * speed
                ember.size = (2f + (idx % 3) * 1.2f) * density
                ember.life = 0f
                ember.maxLife = 250f + (idx % 5) * 60f
                ember.isGold = idx % 2 == 0
            }
        }
        while (idx < emberPool.size) {
            emberPool[idx++].active = false
        }
    }

    fun update(dt: Float) {
        if (!isAnimating) return
        elapsedMs += dt * 1000f

        if (elapsedMs >= 140f && !hasTriggeredBeamDischarge) {
            hasTriggeredBeamDischarge = true
            onBeamDischarge?.invoke()
        }

        // Update embers during Phase 2 & 3
        if (elapsedMs >= 140f) {
            for (ember in emberPool) {
                if (!ember.active) continue
                ember.life += dt * 1000f
                ember.x += ember.vx * dt
                ember.y += ember.vy * dt
                ember.vx *= 0.94f
                ember.vy *= 0.94f
                if (ember.life >= ember.maxLife) {
                    ember.active = false
                }
            }
        }

        if (elapsedMs >= totalDurationMs) {
            isAnimating = false
            onAnimationEnd?.invoke()
        }
    }

    fun draw(canvas: Canvas, now: Long, textureCache: BlockTextureCache, themeKey: String = activeThemeKey) {
        if (!isAnimating) return

        if (elapsedMs < 140f) {
            // PHASE 1: 0 - 140ms (Block Overload Lock-On)
            if (!hasPlayedLockOnSfx) {
                hasPlayedLockOnSfx = true
                SfxManager.playSfx(SfxType.SNAP_TICK)
                onTriggerHaptic?.invoke(HapticType.LIGHT_TICK)
            }

            val p1 = (elapsedMs / 140f).coerceIn(0f, 1f)

            // Render CATALYST_CROSSHAIR block anchored at (centerX, centerY) vibrating & swelling (1.0f -> 1.15f)
            val vibX = sin(elapsedMs * 0.45f) * 2.2f * density * p1
            val vibY = cos(elapsedMs * 0.55f) * 2.2f * density * p1
            val blockScale = 1.0f + 0.15f * p1

            blockBoundsRect.set(
                centerX + vibX - cellSize * 0.5f,
                centerY + vibY - cellSize * 0.5f,
                centerX + vibX + cellSize * 0.5f,
                centerY + vibY + cellSize * 0.5f
            )

            blockMatrix.reset()
            blockMatrix.postTranslate(-cellSize * 0.5f, -cellSize * 0.5f)
            blockMatrix.postScale(blockScale, blockScale)
            blockMatrix.postTranslate(centerX + vibX, centerY + vibY)

            textureCache.drawCellWithMatrix(
                canvas = canvas,
                matrix = blockMatrix,
                themeKey = themeKey,
                tintColor = Color.parseColor("#FFD600"),
                alpha = 255,
                specialType = SpecialBlockType.CATALYST_CROSSHAIR,
                now = now
            )

            // Soft glowing flare at core center
            val flareRadius = cellSize * (0.25f + 0.30f * p1)
            flarePaint.alpha = (110 * p1).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX + vibX, centerY + vibY, flareRadius, flarePaint)

            // Crisp targeting guide-lasers snapping outward to 4 board edges
            val hDist = (boardRight - boardLeft) * 0.5f * p1
            val vDist = (boardBottom - boardTop) * 0.5f * p1

            guideLinePaint.alpha = (230 * p1).toInt().coerceIn(0, 255)
            canvas.drawLine(
                (centerX - hDist).coerceAtLeast(boardLeft), centerY,
                (centerX + hDist).coerceAtMost(boardRight), centerY,
                guideLinePaint
            )
            canvas.drawLine(
                centerX, (centerY - vDist).coerceAtLeast(boardTop),
                centerX, (centerY + vDist).coerceAtMost(boardBottom),
                guideLinePaint
            )

            // 4 inward-snapping vector targeting chevrons around lock-on core
            val chevDist = cellSize * (1.15f - 0.50f * p1)
            val chevArm = cellSize * 0.24f
            chevronPaint.alpha = (235 * p1).toInt().coerceIn(0, 255)
            for (sxSign in intArrayOf(-1, 1)) {
                for (sySign in intArrayOf(-1, 1)) {
                    val cornerX = centerX + sxSign * chevDist
                    val cornerY = centerY + sySign * chevDist
                    canvas.drawLine(cornerX, cornerY, cornerX - sxSign * chevArm, cornerY, chevronPaint)
                    canvas.drawLine(cornerX, cornerY, cornerX, cornerY - sySign * chevArm, chevronPaint)
                }
            }

            // 12 tiny golden sparks pulling inward into the core
            for (spark in sparkPool) {
                val startDist = cellSize * spark.startDistFactor
                val curDist = startDist * (1f - p1)
                val sx = centerX + cos(spark.angle) * curDist
                val sy = centerY + sin(spark.angle) * curDist
                val sRadius = (2.2f * density) * (1f - 0.4f * p1)
                sparkPaint.alpha = (220 * p1).toInt().coerceIn(0, 255)
                canvas.drawCircle(sx, sy, sRadius, sparkPaint)
            }
        } else if (elapsedMs < 440f) {
            // PHASE 2: 140 - 440ms (Thermal Discharge & Block Vaporization)
            if (!hasPlayedDischargeSfx) {
                hasPlayedDischargeSfx = true
                SfxManager.playSfx(SfxType.MEGA_BLITZ)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                onTriggerShake?.invoke(0.65f)
            }

            val phaseMs = elapsedMs - 140f
            val p2 = (phaseMs / 300f).coerceIn(0f, 1f)

            val baseWidth = if (p2 < 0.5f) {
                cellSize * (0.6f + 0.35f * (p2 / 0.5f))
            } else {
                cellSize * (0.95f - 0.45f * ((p2 - 0.5f) / 0.5f))
            }

            val rowTop = boardTop + cellSpacing + targetRow * (cellSize + cellSpacing)
            val rowCenterY = rowTop + cellSize * 0.5f

            val colLeft = boardLeft + cellSpacing + targetCol * (cellSize + cellSpacing)
            val colCenterX = colLeft + cellSize * 0.5f

            // Layer 1: Outer solar-orange bloom (#FF6D00)
            val bloomHalfW = baseWidth * 0.65f
            outerOrangeBloomPaint.alpha = 220
            horizBeamRect.set(boardLeft, rowCenterY - bloomHalfW, boardRight, rowCenterY + bloomHalfW)
            vertBeamRect.set(colCenterX - bloomHalfW, boardTop, colCenterX + bloomHalfW, boardBottom)
            canvas.drawRect(horizBeamRect, outerOrangeBloomPaint)
            canvas.drawRect(vertBeamRect, outerOrangeBloomPaint)

            // Layer 2: Mid molten-gold sheath (#FFD600)
            val sheathHalfW = baseWidth * 0.38f
            midGoldSheathPaint.alpha = 255
            horizBeamRect.set(boardLeft, rowCenterY - sheathHalfW, boardRight, rowCenterY + sheathHalfW)
            vertBeamRect.set(colCenterX - sheathHalfW, boardTop, colCenterX + sheathHalfW, boardBottom)
            canvas.drawRect(horizBeamRect, midGoldSheathPaint)
            canvas.drawRect(vertBeamRect, midGoldSheathPaint)

            // Layer 3: Blinding white-hot inner core (#FFFFFF)
            val coreHalfW = baseWidth * 0.18f
            innerWhiteCorePaint.alpha = 255
            horizBeamRect.set(boardLeft, rowCenterY - coreHalfW, boardRight, rowCenterY + coreHalfW)
            vertBeamRect.set(colCenterX - coreHalfW, boardTop, colCenterX + coreHalfW, boardBottom)
            canvas.drawRect(horizBeamRect, innerWhiteCorePaint)
            canvas.drawRect(vertBeamRect, innerWhiteCorePaint)

            // API 33+ AGSL Molten Solar-Plasma Beam Overlay
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
                if (solarBeamShader == null) {
                    solarBeamShader = runCatching { RuntimeShader(CyberSkinShaders.SOLAR_BEAM_AGSL) }.getOrNull()
                }
                val shader = solarBeamShader as? RuntimeShader
                if (shader != null) {
                    val shaderHalfW = baseWidth * 0.58f
                    val hLen = (boardRight - boardLeft).coerceAtLeast(1f)
                    val vLen = (boardBottom - boardTop).coerceAtLeast(1f)
                    val beamIntensity = (1f - p2 * 0.35f).coerceIn(0.25f, 1f)
                    val tSec = (now % 62831L) / 1000f

                    shader.setFloatUniform("uTime", tSec)
                    shader.setFloatUniform("uIntensity", beamIntensity)

                    shader.setFloatUniform("uResolution", hLen, shaderHalfW * 2f)
                    shader.setFloatUniform("uHorizontal", 1f)
                    solarBeamShaderPaint.shader = shader
                    canvas.withSave {
                        translate(boardLeft, rowCenterY - shaderHalfW)
                        drawRect(0f, 0f, hLen, shaderHalfW * 2f, solarBeamShaderPaint)
                    }

                    shader.setFloatUniform("uResolution", shaderHalfW * 2f, vLen)
                    shader.setFloatUniform("uHorizontal", 0f)
                    solarBeamShaderPaint.shader = shader
                    canvas.withSave {
                        translate(colCenterX - shaderHalfW, boardTop)
                        drawRect(0f, 0f, shaderHalfW * 2f, vLen, solarBeamShaderPaint)
                    }
                    solarBeamShaderPaint.shader = null
                }
            }

            // Expanding golden cross-burst ring at intersection
            val ringRadius = cellSize * (0.4f + 1.2f * p2)
            val ringAlpha = ((1f - p2) * 255).toInt().coerceIn(0, 255)
            burstRingPaint.alpha = ringAlpha
            canvas.drawCircle(centerX, centerY, ringRadius, burstRingPaint)

            // Core flare
            flarePaint.alpha = ((1f - p2 * 0.5f) * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX, centerY, baseWidth * 0.8f, flarePaint)

            // 8-point white-hot/gold starburst flash at beam intersection (140..300ms)
            if (phaseMs < 160f) {
                val pStar = (phaseMs / 160f).coerceIn(0f, 1f)
                val starEnv = sin(pStar * Math.PI.toFloat())
                val rLong = cellSize * (0.95f + 0.85f * pStar)
                val rDiag = rLong * 0.55f
                val rValley = cellSize * 0.22f
                starburstPath.reset()
                for (i in 0 until 16) {
                    val angle = i * (Math.PI.toFloat() / 8f)
                    val r = when {
                        i % 4 == 0 -> rLong
                        i % 2 == 0 -> rDiag
                        else -> rValley
                    }
                    val px = centerX + cos(angle) * r
                    val py = centerY + sin(angle) * r
                    if (i == 0) starburstPath.moveTo(px, py) else starburstPath.lineTo(px, py)
                }
                starburstPath.close()
                flarePaint.alpha = (230 * starEnv).toInt().coerceIn(0, 255)
                canvas.drawPath(starburstPath, flarePaint)
                whiteHotFlashPaint.alpha = (245 * starEnv).toInt().coerceIn(0, 255)
                canvas.drawPath(starburstPath, whiteHotFlashPaint)
            }

            // Render Vaporizing Captured Blocks
            val pFlash = (phaseMs / 80f).coerceIn(0f, 1f)
            val cellAlpha = ((1f - p2) * 255).toInt().coerceIn(0, 255)
            val scale = (1.0f - p2 * 0.85f).coerceAtLeast(0.05f)

            for (i in 0 until capturedCellCount) {
                val cell = capturedCells[i]
                if (!cell.isFilled) continue

                val shearX = cell.shearDirX * cellSize * 0.65f * p2
                val shearY = cell.shearDirY * cellSize * 0.65f * p2
                val drawCX = cell.cellCenterX + shearX
                val drawCY = cell.cellCenterY + shearY

                blockMatrix.reset()
                blockMatrix.postTranslate(-cellSize * 0.5f, -cellSize * 0.5f)
                blockMatrix.postScale(scale, scale)
                blockMatrix.postTranslate(drawCX, drawCY)

                textureCache.drawCellWithMatrix(
                    canvas = canvas,
                    matrix = blockMatrix,
                    themeKey = themeKey,
                    tintColor = cell.color,
                    alpha = cellAlpha,
                    specialType = cell.specialType,
                    now = now
                )

                if (phaseMs < 80f) {
                    val halfS = cellSize * scale * 0.5f
                    blockBoundsRect.set(drawCX - halfS, drawCY - halfS, drawCX + halfS, drawCY + halfS)
                    whiteHotFlashPaint.alpha = ((1f - pFlash) * 230).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(blockBoundsRect, 4f * density, 4f * density, whiteHotFlashPaint)
                }
            }

            // Draw Molten Embers
            drawEmbers(canvas)
        } else {
            // PHASE 3: 440 - 780ms (Molten Rail Cooling & Thermal Afterglow)
            val phaseMs = elapsedMs - 440f
            val p3 = (phaseMs / 340f).coerceIn(0f, 1f)

            val rowTop = boardTop + cellSpacing + targetRow * (cellSize + cellSpacing)
            val rowCenterY = rowTop + cellSize * 0.5f

            val colLeft = boardLeft + cellSpacing + targetCol * (cellSize + cellSpacing)
            val colCenterX = colLeft + cellSize * 0.5f

            // Heated thermal afterglow strip across cleared row & col beneath pinching rails
            val glowHalf = cellSize * 0.48f * (1f - p3 * 0.35f)
            afterglowPaint.alpha = ((1f - p3) * 90).toInt().coerceIn(0, 255)
            horizBeamRect.set(boardLeft, rowCenterY - glowHalf, boardRight, rowCenterY + glowHalf)
            vertBeamRect.set(colCenterX - glowHalf, boardTop, colCenterX + glowHalf, boardBottom)
            canvas.drawRect(horizBeamRect, afterglowPaint)
            canvas.drawRect(vertBeamRect, afterglowPaint)

            // Soft glowing orange/gold plasma rail that flickers slightly while pinching smoothly down to 0f
            val flicker = 1.0f + 0.12f * sin(elapsedMs * 0.12f)
            val strokeW = (cellSize * 0.35f) * (1f - p3) * flicker
            val decayAlpha = ((1f - p3) * 240).toInt().coerceIn(0, 255)

            if (strokeW > 0.5f) {
                plasmaRailGlowPaint.strokeWidth = strokeW * 1.6f
                plasmaRailGlowPaint.alpha = (decayAlpha * 0.7f).toInt().coerceIn(0, 255)
                canvas.drawLine(boardLeft, rowCenterY, boardRight, rowCenterY, plasmaRailGlowPaint)
                canvas.drawLine(colCenterX, boardTop, colCenterX, boardBottom, plasmaRailGlowPaint)

                plasmaRailCorePaint.strokeWidth = strokeW
                plasmaRailCorePaint.alpha = decayAlpha
                canvas.drawLine(boardLeft, rowCenterY, boardRight, rowCenterY, plasmaRailCorePaint)
                canvas.drawLine(colCenterX, boardTop, colCenterX, boardBottom, plasmaRailCorePaint)
            }

            // Draw cooling embers drifting away
            drawEmbers(canvas)
        }
    }

    private fun drawEmbers(canvas: Canvas) {
        for (ember in emberPool) {
            if (!ember.active) continue
            val eProgress = (ember.life / ember.maxLife).coerceIn(0f, 1f)
            val alpha = ((1f - eProgress) * 230).toInt().coerceIn(0, 255)
            val curSize = ember.size * (1f - eProgress * 0.5f)

            if (ember.isGold) {
                emberGlowPaint.alpha = (alpha * 0.6f).toInt()
                canvas.drawCircle(ember.x, ember.y, curSize * 1.5f, emberGlowPaint)
                emberCorePaint.alpha = alpha
                canvas.drawCircle(ember.x, ember.y, curSize, emberCorePaint)
            } else {
                emberGlowPaint.alpha = (alpha * 0.5f).toInt()
                canvas.drawCircle(ember.x, ember.y, curSize * 1.4f, emberGlowPaint)
                sparkPaint.alpha = alpha
                canvas.drawCircle(ember.x, ember.y, curSize, sparkPaint)
            }
        }
    }
}
