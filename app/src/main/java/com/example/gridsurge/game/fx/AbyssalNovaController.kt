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
import kotlin.math.sqrt

class AbyssalNovaController(
    private val density: Float
) {
    var isAnimating: Boolean = false
        private set

    var onAnimationEnd: (() -> Unit)? = null
    var onDetonation: (() -> Unit)? = null
    var onTriggerShake: ((Float) -> Unit)? = null
    var onTriggerHaptic: ((HapticType) -> Unit)? = null

    private var targetRow: Int = 0
    private var targetCol: Int = 0

    private var elapsedMs: Float = 0f
    private val totalDurationMs: Float = 920f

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
    private var hasTriggeredDetonation = false

    // Pre-allocated RectFs, Matrices, and Path (Zero per-frame allocations)
    private val blockMatrix = Matrix()
    private val blockBoundsRect = RectF()
    private val starburstPath = Path()

    // Pre-allocated Paints
    private val flareCrimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF0055")
        maskFilter = BlurMaskFilter(16f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val flareGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#B388FF")
        maskFilter = BlurMaskFilter(10f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#EA80FC")
    }

    private val starburstBloomCrimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF0055")
        maskFilter = BlurMaskFilter(16f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val starburstBloomGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#B388FF")
        maskFilter = BlurMaskFilter(10f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val starburstCoreWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val superFlashWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
        maskFilter = BlurMaskFilter(12f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val shockwaveCrimsonGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        color = Color.parseColor("#FF0055")
        maskFilter = BlurMaskFilter(14f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val shockwaveCrimsonCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        color = Color.parseColor("#FF0055")
    }

    private val shockwaveGoldGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f * density
        color = Color.parseColor("#B388FF")
        maskFilter = BlurMaskFilter(9f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val shockwaveGoldCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = Color.parseColor("#B388FF")
    }
    private var abyssalNovaShader: Any? = null
    private val abyssalShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val runeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FF4081")
    }
    private val novaOctPath = Path()
    private val voidCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#0A0214")
    }
    private val scorchedCellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF0055")
    }

    private val whiteHotFlashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val streakGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.5f * density
        color = Color.parseColor("#EA80FC")
    }

    private val streakCrimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3f * density
        color = Color.parseColor("#FF0055")
    }

    private val streakCrimsonGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 6f * density
        color = Color.parseColor("#FF0055")
        maskFilter = BlurMaskFilter(5f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFE5F4")
    }

    // Fixed pool of Inward Sparks for Phase 1 (12 items)
    private class InwardSpark {
        var angle: Float = 0f
        var startDistFactor: Float = 1.0f
    }
    private val sparkPool = Array(12) { i ->
        InwardSpark().apply {
            angle = (i * (2f * Math.PI.toFloat() / 12f)) + 0.1f
            startDistFactor = 1.2f + (i % 3) * 0.3f
        }
    }

    // Fixed pool of Captured Block Cells for Phase 2 (13 items max: 3x3 + 4 cardinal spikes)
    private class CapturedCell {
        var isFilled: Boolean = false
        var gridCol: Int = 0
        var gridRow: Int = 0
        var color: Int = 0
        var specialType: SpecialBlockType = SpecialBlockType.NONE
        var cellCenterX: Float = 0f
        var cellCenterY: Float = 0f
        var radialX: Float = 0f
        var radialY: Float = 0f
    }
    private val capturedCells = Array(13) { CapturedCell() }
    private var capturedCellCount: Int = 0

    // Fixed pool of Molten Embers / Radial Streak-Sparks for Phase 2 & 3 (40 items)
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
        return isAnimating && elapsedMs < 150f && col == targetCol && row == targetRow
    }

    fun startNova(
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

        val stride = cellSize + cellSpacing
        this.centerX = boardLeft + cellSpacing + (targetCol + 0.5f) * stride
        this.centerY = boardTop + cellSpacing + (targetRow + 0.5f) * stride

        this.elapsedMs = 0f
        this.hasPlayedLockOnSfx = false
        this.hasPlayedDischargeSfx = false
        this.hasTriggeredDetonation = false
        this.isAnimating = true

        snapshotCapturedCells(engine, adventureGrid)
        resetEmbers()
    }

    private fun snapshotCapturedCells(engine: GridEngine, adventureGrid: Array<Array<GridCell>>?) {
        capturedCellCount = 0

        val starburstIndices = ArrayList<Pair<Int, Int>>(13)

        // 3x3 surrounding
        for (dy in -1..1) {
            for (dx in -1..1) {
                val sc = targetCol + dx
                val sr = targetRow + dy
                if (sc in 0..7 && sr in 0..7) {
                    starburstIndices.add(Pair(sc, sr))
                }
            }
        }
        // 4 cardinal spikes 2 cells out
        val spikes = arrayOf(
            Pair(targetCol, targetRow - 2),
            Pair(targetCol, targetRow + 2),
            Pair(targetCol - 2, targetRow),
            Pair(targetCol + 2, targetRow)
        )
        for ((sc, sr) in spikes) {
            if (sc in 0..7 && sr in 0..7) {
                if (!starburstIndices.contains(Pair(sc, sr))) {
                    starburstIndices.add(Pair(sc, sr))
                }
            }
        }

        val stride = cellSize + cellSpacing

        for ((c, r) in starburstIndices) {
            val advCell = adventureGrid?.getOrNull(r)?.getOrNull(c)

            if (advCell != null && advCell.isCore && advCell.coreIntegrity != CoreIntegrity.DESTROYED) {
                val maxHitsThreshold = if (c == targetCol && r == targetRow) 2 else 1
                if (advCell.hitsRemaining > maxHitsThreshold) {
                    continue
                }
            }

            val isFilledEngine = engine.getGridValue(c, r) != 0
            val isFilledAdv = adventureGrid != null && adventureGrid[r][c].isFilled
            if (isFilledEngine || isFilledAdv || (c == targetCol && r == targetRow)) {
                if (capturedCellCount < capturedCells.size) {
                    val cell = capturedCells[capturedCellCount++]
                    cell.isFilled = true
                    cell.gridCol = c
                    cell.gridRow = r
                    cell.color = if (c == targetCol && r == targetRow) Color.parseColor("#FF0055") else engine.getCellColor(c, r)
                    cell.specialType = if (c == targetCol && r == targetRow) SpecialBlockType.NOVA_CORE_EXPLOSION else engine.getSpecialValue(r * 8 + c)
                    val cellCX = boardLeft + cellSpacing + (c + 0.5f) * stride
                    val cellCY = boardTop + cellSpacing + (r + 0.5f) * stride
                    cell.cellCenterX = cellCX
                    cell.cellCenterY = cellCY

                    val dx = cellCX - centerX
                    val dy = cellCY - centerY
                    val len = sqrt(dx * dx + dy * dy)
                    if (len > 0f) {
                        cell.radialX = dx / len
                        cell.radialY = dy / len
                    } else {
                        cell.radialX = 0f
                        cell.radialY = -1f
                    }
                }
            }
        }
    }

    private fun resetEmbers() {
        var idx = 0
        for (i in 0 until capturedCellCount) {
            val cell = capturedCells[i]
            if (!cell.isFilled) continue
            for (k in 0 until 3) {
                if (idx >= emberPool.size) break
                val ember = emberPool[idx++]
                ember.active = true
                ember.x = cell.cellCenterX + ((i * 13 + k * 7) % 9 - 4) * density
                ember.y = cell.cellCenterY + ((i * 17 + k * 11) % 9 - 4) * density
                val angle = (idx * 0.471f) + (i * 0.2f)
                val speed = (2.2f + (idx % 5) * 1.1f) * density * 60f
                ember.vx = cos(angle) * speed
                ember.vy = sin(angle) * speed
                ember.size = (2.5f + (idx % 4) * 1.2f) * density
                ember.life = 0f
                ember.maxLife = 320f + (idx % 6) * 60f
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

        if (elapsedMs >= 150f && !hasTriggeredDetonation) {
            hasTriggeredDetonation = true
            onDetonation?.invoke()
        }

        // Update embers/streaks during Phase 2 & 3
        if (elapsedMs >= 150f) {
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

        if (elapsedMs < 150f) {
            // PHASE 1: 0 - 150ms (Crisp Core Overload)
            if (!hasPlayedLockOnSfx) {
                hasPlayedLockOnSfx = true
                SfxManager.playSfx(SfxType.SNAP_TICK)
                onTriggerHaptic?.invoke(HapticType.LIGHT_TICK)
            }

            val p1 = (elapsedMs / 150f).coerceIn(0f, 1f)

            val vibX = sin(elapsedMs * 0.5f) * 2.5f * density * p1
            val vibY = cos(elapsedMs * 0.6f) * 2.5f * density * p1
            val blockScale = 1.0f + 0.18f * p1

            // 1. Blurred #FF0055 / #B388FF charge aura BEHIND vibrating icon
            val flareR = cellSize * (0.35f + 0.35f * p1)
            flareCrimsonPaint.alpha = (140 * p1).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX + vibX, centerY + vibY, flareR * 1.3f, flareCrimsonPaint)

            flareGoldPaint.alpha = (180 * p1).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX + vibX, centerY + vibY, flareR * 0.8f, flareGoldPaint)

            // Contracting dark void singularity behind vibrating core block
            val voidRadius = cellSize * (1.05f - 0.50f * p1)
            voidCorePaint.alpha = (210 * p1).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX + vibX, centerY + vibY, voidRadius, voidCorePaint)
            shockwaveGoldCorePaint.strokeWidth = (2.0f + 1.5f * p1) * density
            shockwaveGoldCorePaint.alpha = (200 * p1).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX + vibX, centerY + vibY, voidRadius, shockwaveGoldCorePaint)
            shockwaveGoldCorePaint.strokeWidth = 3f * density

            // 2. Swelling NOVA_CORE_EXPLOSION texture rendered OVER charge aura
            blockMatrix.reset()
            blockMatrix.postTranslate(-cellSize * 0.5f, -cellSize * 0.5f)
            blockMatrix.postScale(blockScale, blockScale)
            blockMatrix.postTranslate(centerX + vibX, centerY + vibY)

            textureCache.drawCellWithMatrix(
                canvas = canvas,
                matrix = blockMatrix,
                themeKey = themeKey,
                tintColor = Color.parseColor("#FF0055"),
                alpha = 255,
                specialType = SpecialBlockType.NOVA_CORE_EXPLOSION,
                now = now
            )

            // 3. Crisp tiny white-gold center glint
            val glintR = 3.5f * density * (1f + 0.5f * p1)
            canvas.drawCircle(centerX + vibX, centerY + vibY, glintR, glintPaint)

            // 4. 12 sparks pulling inward to core
            for (spark in sparkPool) {
                val startDist = cellSize * spark.startDistFactor
                val curDist = startDist * (1f - p1)
                val sx = centerX + cos(spark.angle) * curDist
                val sy = centerY + sin(spark.angle) * curDist
                val sRadius = (2.4f * density) * (1f - 0.3f * p1)
                sparkPaint.alpha = (230 * p1).toInt().coerceIn(0, 255)
                canvas.drawCircle(sx, sy, sRadius, sparkPaint)
            }
        } else if (elapsedMs < 560f) {
            // PHASE 2: 150 - 560ms (Tapered Supernova & Outward Shatter)
            if (!hasPlayedDischargeSfx) {
                hasPlayedDischargeSfx = true
                SfxManager.playSfx(SfxType.MEGA_BLITZ)
                SfxManager.playVox(VoxAction.OVERDRIVE)
                onTriggerShake?.invoke(0.75f)
            }

            val phaseMs = elapsedMs - 150f
            val p2 = (phaseMs / 410f).coerceIn(0f, 1f)
            val stride = cellSize + cellSpacing

            // 1. Tapered 8-point starburst Path polygon (4 long cardinal plasma spikes + 4 shorter diagonal spikes)
            val bloomEnvelope = sin(p2 * Math.PI.toFloat())
            val rotAngle = p2 * 0.35f
            val rCardinal = (cellSize * 2.8f) * (0.4f + 0.6f * bloomEnvelope)
            val rDiagonal = rCardinal * 0.62f
            val rValley = (cellSize * 0.6f) * (0.3f + 0.7f * bloomEnvelope)

            starburstPath.reset()
            for (i in 0 until 16) {
                val angle = rotAngle + i * (Math.PI.toFloat() / 8f)
                val r = when {
                    i % 4 == 0 -> rCardinal
                    i % 2 == 0 -> rDiagonal
                    else -> rValley
                }
                val px = centerX + cos(angle) * r
                val py = centerY + sin(angle) * r
                if (i == 0) starburstPath.moveTo(px, py) else starburstPath.lineTo(px, py)
            }
            starburstPath.close()

            val starAlpha = ((1f - p2) * 255).toInt().coerceIn(0, 255)
            starburstBloomCrimsonPaint.alpha = (starAlpha * 0.8f).toInt().coerceIn(0, 255)
            canvas.drawPath(starburstPath, starburstBloomCrimsonPaint)

            starburstBloomGoldPaint.alpha = (starAlpha * 0.9f).toInt().coerceIn(0, 255)
            canvas.drawPath(starburstPath, starburstBloomGoldPaint)

            starburstCoreWhitePaint.alpha = starAlpha
            canvas.drawPath(starburstPath, starburstCoreWhitePaint)

            // 2. Punchy radial core supernova flash (150-250ms)
            if (phaseMs < 100f) {
                val pFlash = (phaseMs / 100f).coerceIn(0f, 1f)
                val flashR = (cellSize * 1.8f) * (1f + pFlash * 0.8f)
                val flashAlpha = ((1f - pFlash) * 240).toInt().coerceIn(0, 255)
                superFlashWhitePaint.alpha = flashAlpha
                canvas.drawCircle(centerX, centerY, flashR, superFlashWhitePaint)
            }

            // 3. Thickened twin expanding shockwaves (wide soft #FF0055 plasma wave + bright #FFD600 inner rim)
            val outerRadius = stride * (0.2f + 2.6f * p2)
            val innerRadius = stride * (0.1f + 1.9f * p2)
            val shockwaveAlpha = ((1.0f - p2) * 255).toInt().coerceIn(0, 255)

            shockwaveCrimsonGlowPaint.alpha = (shockwaveAlpha * 0.8f).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX, centerY, outerRadius, shockwaveCrimsonGlowPaint)
            shockwaveCrimsonCorePaint.alpha = shockwaveAlpha
            canvas.drawCircle(centerX, centerY, outerRadius, shockwaveCrimsonCorePaint)

            shockwaveGoldGlowPaint.alpha = (shockwaveAlpha * 0.8f).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX, centerY, innerRadius, shockwaveGoldGlowPaint)
            shockwaveGoldCorePaint.alpha = shockwaveAlpha
            canvas.drawCircle(centerX, centerY, innerRadius, shockwaveGoldCorePaint)

            // API 33+ AGSL Relativistic Nova Shockwave Lens + Spinning 8-Point Fracture Octagon
            val lensRadius = stride * 2.8f
            val lensDiameter = lensRadius * 2f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated && lensDiameter > 2f) {
                if (abyssalNovaShader == null) {
                    abyssalNovaShader = runCatching { RuntimeShader(CyberSkinShaders.ABYSSAL_NOVA_AGSL) }.getOrNull()
                }
                val shader = abyssalNovaShader as? RuntimeShader
                if (shader != null) {
                    shader.setFloatUniform("uResolution", lensDiameter, lensDiameter)
                    shader.setFloatUniform("uTime", (now % 62831L) / 1000f)
                    shader.setFloatUniform("uProgress", p2)
                    abyssalShaderPaint.shader = shader
                    canvas.withSave {
                        translate(centerX - lensRadius, centerY - lensRadius)
                        drawRect(0f, 0f, lensDiameter, lensDiameter, abyssalShaderPaint)
                    }
                    abyssalShaderPaint.shader = null
                }
            }

            val octR = stride * (0.4f + 2.1f * p2)
            val octRot = p2 * 1.4f
            novaOctPath.reset()
            for (i in 0 until 8) {
                val a = octRot + i * (Math.PI.toFloat() / 4f)
                val px = centerX + cos(a) * octR
                val py = centerY + sin(a) * octR
                if (i == 0) novaOctPath.moveTo(px, py) else novaOctPath.lineTo(px, py)
            }
            novaOctPath.close()
            runeRingPaint.alpha = shockwaveAlpha
            canvas.drawPath(novaOctPath, runeRingPaint)

            // 4. Crimson-violet scorched footprint over the 13-cell nova blast zone + outward-blasting blocks
            drawScorchedBlastZone(canvas, phaseMs)
            drawCapturedBlocks(canvas, now, textureCache, themeKey, phaseMs)

            // 5. Elongated radial streak-sparks (40 items) trailing outward
            drawEmberStreaks(canvas)
        } else {
            // PHASE 3: 560 - 920ms (Aftershock Cooling)
            val phaseMs = elapsedMs - 560f
            val p3 = (phaseMs / 360f).coerceIn(0f, 1f)

            val stride = cellSize + cellSpacing
            val outerRadius = stride * (2.8f + 0.4f * p3)
            val innerRadius = stride * (2.0f + 0.3f * p3)
            val decayAlpha = ((1.0f - p3) * 180).toInt().coerceIn(0, 255)

            if (decayAlpha > 0) {
                shockwaveCrimsonGlowPaint.alpha = (decayAlpha * 0.5f).toInt().coerceIn(0, 255)
                canvas.drawCircle(centerX, centerY, outerRadius, shockwaveCrimsonGlowPaint)
                shockwaveCrimsonCorePaint.alpha = decayAlpha
                canvas.drawCircle(centerX, centerY, outerRadius, shockwaveCrimsonCorePaint)

                shockwaveGoldGlowPaint.alpha = (decayAlpha * 0.5f).toInt().coerceIn(0, 255)
                canvas.drawCircle(centerX, centerY, innerRadius, shockwaveGoldGlowPaint)
                shockwaveGoldCorePaint.alpha = decayAlpha
                canvas.drawCircle(centerX, centerY, innerRadius, shockwaveGoldCorePaint)
            }

            if (elapsedMs < 680f) {
                drawScorchedBlastZone(canvas, elapsedMs - 150f)
            }
            if (elapsedMs < 640f) {
                drawCapturedBlocks(canvas, now, textureCache, themeKey, elapsedMs - 150f)
            }

            // Draw cooling ember streaks drifting outward and decaying
            drawEmberStreaks(canvas)
        }
    }

    private fun drawScorchedBlastZone(canvas: Canvas, phaseMsFromDetonation: Float) {
        val scorchDurationMs = 530f
        val pScorch = (phaseMsFromDetonation / scorchDurationMs).coerceIn(0f, 1f)
        if (pScorch >= 1f) return
        val half = cellSize * 0.48f
        val alpha = ((1f - pScorch) * 95).toInt().coerceIn(0, 255)
        scorchedCellPaint.color = if (pScorch < 0.35f) Color.parseColor("#FF0055") else Color.parseColor("#7C4DFF")
        scorchedCellPaint.alpha = alpha
        for (i in 0 until capturedCellCount) {
            val cell = capturedCells[i]
            if (!cell.isFilled) continue
            blockBoundsRect.set(
                cell.cellCenterX - half,
                cell.cellCenterY - half,
                cell.cellCenterX + half,
                cell.cellCenterY + half
            )
            canvas.drawRoundRect(blockBoundsRect, 4f * density, 4f * density, scorchedCellPaint)
        }
    }

    private fun drawCapturedBlocks(
        canvas: Canvas,
        now: Long,
        textureCache: BlockTextureCache,
        themeKey: String,
        phaseMsFromDetonation: Float
    ) {
        val blockFlightDurationMs = 490f
        val pBlock = (phaseMsFromDetonation / blockFlightDurationMs).coerceIn(0f, 1f)
        val pBlockEase = 1f - (1f - pBlock) * (1f - pBlock)
        val stride = cellSize + cellSpacing
        val radialDist = stride * 1.65f * pBlockEase

        val cellAlpha = if (pBlock < 0.45f) {
            255
        } else {
            val pFade = (pBlock - 0.45f) / 0.55f
            ((1f - pFade) * 255).toInt().coerceIn(0, 255)
        }

        val scale = if (pBlock < 0.45f) {
            1.0f + 0.08f * sin((pBlock / 0.45f) * Math.PI.toFloat())
        } else {
            val pScaleFade = (pBlock - 0.45f) / 0.55f
            1.0f - 0.78f * pScaleFade
        }

        for (i in 0 until capturedCellCount) {
            val cell = capturedCells[i]
            if (!cell.isFilled) continue

            val drawCX = cell.cellCenterX + cell.radialX * radialDist
            val drawCY = cell.cellCenterY + cell.radialY * radialDist

            val wakeAlpha = (cellAlpha * 0.55f).toInt().coerceIn(0, 255)
            if (wakeAlpha > 0) {
                val wakePaint = if (i % 2 == 0) streakGoldPaint else streakCrimsonGlowPaint
                wakePaint.alpha = wakeAlpha
                val startX = cell.cellCenterX + cell.radialX * radialDist * 0.68f
                val startY = cell.cellCenterY + cell.radialY * radialDist * 0.68f
                canvas.drawLine(startX, startY, drawCX, drawCY, wakePaint)
            }

            val spinSign = if (i % 2 == 0) 1f else -1f
            val blockRot = spinSign * (240f + (i % 3) * 90f) * pBlockEase

            blockMatrix.reset()
            blockMatrix.postTranslate(-cellSize * 0.5f, -cellSize * 0.5f)
            blockMatrix.postRotate(blockRot)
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

            if (phaseMsFromDetonation < 80f) {
                val pFlash = (phaseMsFromDetonation / 80f).coerceIn(0f, 1f)
                val halfS = cellSize * scale * 0.5f
                blockBoundsRect.set(drawCX - halfS, drawCY - halfS, drawCX + halfS, drawCY + halfS)
                whiteHotFlashPaint.alpha = ((1f - pFlash) * 240).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(blockBoundsRect, 4f * density, 4f * density, whiteHotFlashPaint)
            }
        }
    }

    private fun drawEmberStreaks(canvas: Canvas) {
        for (ember in emberPool) {
            if (!ember.active) continue
            val eProgress = (ember.life / ember.maxLife).coerceIn(0f, 1f)
            val alpha = ((1f - eProgress) * 240).toInt().coerceIn(0, 255)
            if (alpha <= 0) continue

            val tailX = ember.x - ember.vx * 0.08f
            val tailY = ember.y - ember.vy * 0.08f

            if (ember.isGold) {
                streakGoldPaint.alpha = alpha
                canvas.drawLine(tailX, tailY, ember.x, ember.y, streakGoldPaint)
            } else {
                streakCrimsonGlowPaint.alpha = (alpha * 0.5f).toInt()
                canvas.drawLine(tailX, tailY, ember.x, ember.y, streakCrimsonGlowPaint)
                streakCrimsonPaint.alpha = alpha
                canvas.drawLine(tailX, tailY, ember.x, ember.y, streakCrimsonPaint)
            }
        }
    }
}
