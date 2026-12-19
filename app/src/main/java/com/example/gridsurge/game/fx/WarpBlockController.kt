package com.example.gridsurge.game.fx

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.os.Build
import android.view.animation.LinearInterpolator
import androidx.core.graphics.withSave
import com.example.gridsurge.core.CellType
import com.example.gridsurge.core.GridEngine
import com.example.gridsurge.game.model.DetonationEffect
import com.example.gridsurge.game.model.SpecialBlockType
import com.example.gridsurge.game.render.BlockTextureCache
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class WarpBlockController(
    private val density: Float,
    private val textureCache: BlockTextureCache
) {
    private val matrix = Matrix()
    private val shockwaveEmitter = WarpShockwaveEmitter(density)

    private var isAnimating = false
    private var progress = 0f
    private var centerX = 0f
    private var centerY = 0f
    private var cellSize = 0f
    private var cellSpacing = 0f

    private class CapturedTile {
        var active = false
        var color = 0
        var startX = 0f
        var startY = 0f
        var initialRadius = 0f
        var initialAngle = 0f
        var isCore = false
        var gridX = 0
        var gridY = 0
    }

    private class OrbitSpark {
        var active = false
        var angle = 0f
        var radius = 0f
        var speed = 0f
        var size = 0f
        var color = 0
    }

    private val maxCapturedTiles = 32
    private val maxSparks = 32
    private val suckedTiles = Array(maxCapturedTiles) { CapturedTile() }
    private val strainedCores = Array(maxCapturedTiles) { CapturedTile() }
    private val orbitingSparks = Array(maxSparks) { OrbitSpark() }
    private var suckedTilesCount = 0
    private var strainedCoresCount = 0
    private var centerWarpColor = Color.parseColor("#00E5FF")

    private var shockwaveTriggered = false
    private var activeThemeKey = ""

    // Pre-allocated Paints (Zero allocations during draw)
    private val eventHorizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#060A14")
    }
    private val lensingHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#00E5FF")
    }
    private val accretionRing1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#EA80FC")
    }
    private val accretionRing2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#00E5FF")
    }
    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tetherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#00E5FF")
    }
    private val shockwaveOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = Color.parseColor("#00E5FF")
    }
    private val shockwaveInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#EA80FC")
    }

    private val tempRibbonPath = Path()
    private val tempTetherPath = Path()
    private var chronoWarpShader: Any? = null
    private val chronoShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chronoDialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#00E5FF")
    }
    private val chronoHandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    private val chronoFlashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#00E5FF")
    }

    var onAnimationComplete: ((Int, Int) -> Unit)? = null
    var onPlaySound: ((String) -> Unit)? = null
    var onTriggerHaptic: (() -> Unit)? = null

    fun isVortexAnimating(): Boolean = isAnimating

    fun startImplosion(
        gridX: Int,
        gridY: Int,
        cx: Float,
        cy: Float,
        size: Float,
        spacing: Float,
        engine: GridEngine,
        warpColor: Int,
        themeKey: String
    ) {
        centerX = cx
        centerY = cy
        cellSize = size
        cellSpacing = spacing
        centerWarpColor = if (warpColor != 0) warpColor else Color.parseColor("#00E5FF")
        activeThemeKey = themeKey
        suckedTilesCount = 0
        strainedCoresCount = 0
        shockwaveTriggered = false

        val targets = engine.resolveWarpDetonation(gridX, gridY)

        for (target in targets) {
            val tx = target.col
            val ty = target.row
            val value = engine.getGridValue(tx, ty)
            val color = engine.getCellColor(tx, ty)

            val sx = boardX(tx, size, spacing, cx, gridX)
            val sy = boardY(ty, size, spacing, cy, gridY)
            val safeColor = if (color != 0) color else centerWarpColor

            val dx = sx - cx
            val dy = sy - cy
            val initRadius = sqrt(dx * dx + dy * dy)
            val initAngle = atan2(dy, dx)

            if (target.effect == DetonationEffect.SUCTION) {
                if (suckedTilesCount < maxCapturedTiles) {
                    val tile = suckedTiles[suckedTilesCount++]
                    tile.active = true
                    tile.color = safeColor
                    tile.startX = sx
                    tile.startY = sy
                    tile.initialRadius = initRadius
                    tile.initialAngle = initAngle
                    tile.isCore = CellType.isCore(value)
                    tile.gridX = tx
                    tile.gridY = ty
                }
            } else {
                if (strainedCoresCount < maxCapturedTiles) {
                    val tile = strainedCores[strainedCoresCount++]
                    tile.active = true
                    tile.color = safeColor
                    tile.startX = sx
                    tile.startY = sy
                    tile.initialRadius = initRadius
                    tile.initialAngle = initAngle
                    tile.isCore = true
                    tile.gridX = tx
                    tile.gridY = ty
                }
            }
        }

        // Initialize Orbit Sparks
        for (i in 0 until maxSparks) {
            val spark = orbitingSparks[i]
            spark.active = true
            spark.angle = (i.toFloat() / maxSparks) * 2f * PI.toFloat()
            spark.radius = (0.6f + (i % 5) * 0.2f) * cellSize
            spark.speed = 3f + (i % 3) * 1.5f
            spark.size = (2f + (i % 3)) * density
            spark.color = if (i % 2 == 0) Color.parseColor("#00E5FF") else Color.parseColor("#EA80FC")
        }

        isAnimating = true
        onPlaySound?.invoke("vacuum_whoosh")
        onTriggerHaptic?.invoke()

        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1180L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                progress = anim.animatedValue as Float
                val elapsedMs = progress * 1180L

                // Trigger Shockwave & Audio at Phase 4 Start (820ms)
                if (elapsedMs >= 820L && !shockwaveTriggered) {
                    shockwaveTriggered = true
                    shockwaveEmitter.trigger(centerX, centerY, cellSize * 1.8f)
                    onPlaySound?.invoke("mega_blitz")
                    onTriggerHaptic?.invoke()
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    isAnimating = false
                    suckedTilesCount = 0
                    strainedCoresCount = 0
                    onAnimationComplete?.invoke(gridX, gridY)
                }
            })
            start()
        }
    }

    private fun boardX(tx: Int, size: Float, spacing: Float, cx: Float, gx: Int): Float =
        cx + (tx - gx) * (size + spacing)

    private fun boardY(ty: Int, size: Float, spacing: Float, cy: Float, gy: Int): Float =
        cy + (ty - gy) * (size + spacing)

    fun draw(canvas: Canvas, now: Long) {
        val shockwaveActive = shockwaveEmitter.draw(canvas, now)
        if (!isAnimating && !shockwaveActive) return

        if (isAnimating) {
            val elapsedMs = progress * 1180L

            if (elapsedMs < 820L) {
                val vortexProg = (elapsedMs / 820f).coerceIn(0f, 1f)
                val vortexRadius = cellSize * 1.9f
                val vortexDiameter = vortexRadius * 2f

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated && vortexDiameter > 2f) {
                    if (chronoWarpShader == null) {
                        chronoWarpShader = runCatching { RuntimeShader(CyberSkinShaders.CHRONO_WARP_AGSL) }.getOrNull()
                    }
                    val shader = chronoWarpShader as? RuntimeShader
                    if (shader != null) {
                        shader.setFloatUniform("uResolution", vortexDiameter, vortexDiameter)
                        shader.setFloatUniform("uTime", (now % 62831L) / 1000f)
                        shader.setFloatUniform("uProgress", vortexProg)
                        chronoShaderPaint.shader = shader
                        canvas.withSave {
                            translate(centerX - vortexRadius, centerY - vortexRadius)
                            drawRect(0f, 0f, vortexDiameter, vortexDiameter, chronoShaderPaint)
                        }
                        chronoShaderPaint.shader = null
                    }
                }

                // Counter-rotating 12-tick vector chronometer dial + spinning hands
                val dialR = cellSize * (1.28f - 0.35f * vortexProg)
                val rotOffset = -((now % 2400L) / 2400f) * (2f * Math.PI.toFloat())
                chronoDialPaint.alpha = (185 * (1f - vortexProg * 0.4f)).toInt().coerceIn(0, 255)
                for (t in 0 until 12) {
                    val a = rotOffset + t * (Math.PI.toFloat() / 6f)
                    val innerR = dialR * (if (t % 3 == 0) 0.78f else 0.88f)
                    canvas.drawLine(
                        centerX + cos(a) * innerR,
                        centerY + sin(a) * innerR,
                        centerX + cos(a) * dialR,
                        centerY + sin(a) * dialR,
                        chronoDialPaint
                    )
                }

                val minuteAngle = -vortexProg * 6.5f * Math.PI.toFloat() - Math.PI.toFloat() * 0.5f
                val hourAngle = vortexProg * 2.2f * Math.PI.toFloat() - Math.PI.toFloat() * 0.5f
                chronoHandPaint.alpha = (210 * (1f - vortexProg * 0.25f)).toInt().coerceIn(0, 255)
                canvas.drawLine(centerX, centerY, centerX + cos(minuteAngle) * dialR * 0.68f, centerY + sin(minuteAngle) * dialR * 0.68f, chronoHandPaint)
                canvas.drawLine(centerX, centerY, centerX + cos(hourAngle) * dialR * 0.44f, centerY + sin(hourAngle) * dialR * 0.44f, chronoHandPaint)
            }

            when {
                // Phase 1: Gravity Lock (0..160ms)
                elapsedMs < 160L -> {
                    val p1 = (elapsedMs / 160f).coerceIn(0f, 1f)
                    drawGravityLockPhase(canvas, p1, now)
                }
                // Phase 2: Spiral Spaghettification (160..680ms)
                elapsedMs < 680L -> {
                    val p2 = ((elapsedMs - 160f) / 520f).coerceIn(0f, 1f)
                    drawSingularityCore(canvas, 1f)
                    drawStrainingCores(canvas, p2, now)
                    drawSpiralSpaghettificationPhase(canvas, p2, now)
                }
                // Phase 3: Singularity Pinch (680..820ms)
                elapsedMs < 820L -> {
                    val p3 = ((elapsedMs - 680f) / 140f).coerceIn(0f, 1f)
                    drawSingularityPinchPhase(canvas, p3)
                }
                // Phase 4: Chrono Detonation (820..1180ms)
                else -> {
                    val p4 = ((elapsedMs - 820f) / 360f).coerceIn(0f, 1f)
                    drawChronoDetonationPhase(canvas, p4, now)
                }
            }
        }
    }

    private fun drawGravityLockPhase(canvas: Canvas, p1: Float, now: Long) {
        val maxHorizon = cellSize * 0.85f
        val horizonRadius = maxHorizon * p1

        // Halo
        lensingHaloPaint.strokeWidth = 3f * density * p1
        lensingHaloPaint.alpha = (200 * p1).toInt()
        canvas.drawCircle(centerX, centerY, horizonRadius + 12f * density * p1, lensingHaloPaint)

        // Event Horizon Core
        eventHorizonPaint.color = Color.parseColor("#060A14")
        eventHorizonPaint.alpha = (245 * p1).toInt()
        canvas.drawCircle(centerX, centerY, horizonRadius, eventHorizonPaint)

        // Accretion Rings
        val r1 = horizonRadius * 1.3f
        val r2 = horizonRadius * 1.6f

        accretionRing1Paint.strokeWidth = 2f * density
        accretionRing1Paint.alpha = (220 * p1).toInt()
        canvas.drawCircle(centerX, centerY, r1, accretionRing1Paint)

        accretionRing2Paint.strokeWidth = 1.5f * density
        accretionRing2Paint.alpha = (180 * p1).toInt()
        canvas.drawCircle(centerX, centerY, r2, accretionRing2Paint)

        // Render ALL captured tiles IMMEDIATELY from t = 0ms at original coordinates with micro-tremble & filaments
        for (i in 0 until suckedTilesCount) {
            val tile = suckedTiles[i]
            if (!tile.active) continue

            val vibration = sin((now + i * 40L) / 15.0).toFloat() * 2.5f * density * p1
            val tileX = tile.startX + vibration
            val tileY = tile.startY + vibration

            // Gravity filaments latching from center to tile
            tempTetherPath.reset()
            tempTetherPath.moveTo(centerX, centerY)
            tempTetherPath.quadTo(
                (centerX + tileX) / 2f + vibration * 2f,
                (centerY + tileY) / 2f - vibration * 2f,
                tileX, tileY
            )
            tetherPaint.alpha = (160 * p1).toInt().coerceIn(0, 255)
            canvas.drawPath(tempTetherPath, tetherPaint)

            // Draw tile at socket
            matrix.reset()
            matrix.postTranslate(-cellSize / 2f, -cellSize / 2f)
            matrix.postTranslate(tileX, tileY)

            textureCache.drawCellWithMatrix(
                canvas = canvas,
                matrix = matrix,
                themeKey = activeThemeKey,
                tintColor = tile.color,
                alpha = 255,
                specialType = SpecialBlockType.NONE,
                now = now
            )
        }
    }

    private fun drawSingularityCore(canvas: Canvas, alphaScale: Float) {
        val horizonRadius = cellSize * 0.85f
        eventHorizonPaint.color = Color.parseColor("#060A14")
        eventHorizonPaint.alpha = (245 * alphaScale).toInt()
        canvas.drawCircle(centerX, centerY, horizonRadius, eventHorizonPaint)

        accretionRing1Paint.strokeWidth = 2.5f * density
        accretionRing1Paint.alpha = (255 * alphaScale).toInt()
        canvas.drawCircle(centerX, centerY, horizonRadius * 1.35f, accretionRing1Paint)

        accretionRing2Paint.strokeWidth = 2f * density
        accretionRing2Paint.alpha = (200 * alphaScale).toInt()
        canvas.drawCircle(centerX, centerY, horizonRadius * 1.65f, accretionRing2Paint)
    }

    private fun drawSpiralSpaghettificationPhase(canvas: Canvas, p2: Float, now: Long) {
        val radiusFactor = (1f - Math.pow(p2.toDouble(), 2.2)).toFloat()
        val extraTheta = 4.8f * p2 * p2

        // 1. Draw Curved Plasma Ribbons & Mini-Blocks
        for (i in 0 until suckedTilesCount) {
            val tile = suckedTiles[i]
            if (!tile.active) continue

            val curRadius = tile.initialRadius * radiusFactor
            val curAngle = tile.initialAngle + extraTheta

            val curX = centerX + curRadius * cos(curAngle)
            val curY = centerY + curRadius * sin(curAngle)

            // Ribbon Trail behind tile
            val prevRadius = tile.initialRadius * (1f - Math.pow((p2 * 0.82f).toDouble(), 2.2)).toFloat()
            val prevAngle = tile.initialAngle + 4.8f * (p2 * 0.82f) * (p2 * 0.82f)
            val prevX = centerX + prevRadius * cos(prevAngle)
            val prevY = centerY + prevRadius * sin(prevAngle)

            tempRibbonPath.reset()
            tempRibbonPath.moveTo(prevX, prevY)
            tempRibbonPath.quadTo(
                (prevX + curX) / 2f + 8f * density * cos(curAngle + PI.toFloat() / 2f),
                (prevY + curY) / 2f + 8f * density * sin(curAngle + PI.toFloat() / 2f),
                curX, curY
            )
            ribbonPaint.color = tile.color
            ribbonPaint.strokeWidth = (4f * (1f - p2) + 1f) * density
            ribbonPaint.alpha = ((1f - p2 * 0.8f) * 220).toInt().coerceIn(0, 255)
            canvas.drawPath(tempRibbonPath, ribbonPaint)

            // Mini-Block Tile (Spaghettification stretch along vector)
            val scaleAlongRadius = 1f + 0.45f * sin(p2 * PI.toFloat())
            val scalePerp = (1f - p2 * 0.55f).coerceAtLeast(0.15f)
            val alpha = ((1f - p2 * 0.9f) * 255).toInt().coerceIn(0, 255)

            val moveAngleDeg = (atan2((curY - centerY).toDouble(), (curX - centerX).toDouble()) * 180.0 / PI).toFloat()

            matrix.reset()
            matrix.postTranslate(-cellSize / 2f, -cellSize / 2f)
            val currentScale = 1f - p2 * 0.85f
            matrix.postScale(scaleAlongRadius * currentScale, scalePerp * currentScale)
            matrix.postRotate(moveAngleDeg + p2 * 180f)
            matrix.postTranslate(curX, curY)

            textureCache.drawCellWithMatrix(
                canvas = canvas,
                matrix = matrix,
                themeKey = activeThemeKey,
                tintColor = tile.color,
                alpha = alpha,
                specialType = SpecialBlockType.NONE,
                now = now
            )
        }

        // 2. Render Orbiting Micro-Sparks
        for (i in 0 until maxSparks) {
            val spark = orbitingSparks[i]
            if (!spark.active) continue

            val sparkAngle = spark.angle + spark.speed * p2 * 2f * PI.toFloat()
            val sparkRadius = spark.radius * (1f - p2 * 0.9f)
            val sx = centerX + sparkRadius * cos(sparkAngle)
            val sy = centerY + sparkRadius * sin(sparkAngle)

            sparkPaint.color = spark.color
            sparkPaint.alpha = ((1f - p2) * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(sx, sy, spark.size * (1f - p2 * 0.5f), sparkPaint)
        }
    }

    private fun drawStrainingCores(canvas: Canvas, p2: Float, now: Long) {
        for (i in 0 until strainedCoresCount) {
            val core = strainedCores[i]
            if (!core.active) continue

            // Crackling Cyan Gravity Tether
            val vibration = sin((now + i * 40L) / 20.0).toFloat() * 4f * density * p2
            val tetherX = core.startX + vibration
            val tetherY = core.startY + vibration

            tempTetherPath.reset()
            tempTetherPath.moveTo(tetherX, tetherY)
            tempTetherPath.quadTo(
                (tetherX + centerX) / 2f + vibration * 2f,
                (tetherY + centerY) / 2f - vibration * 2f,
                centerX, centerY
            )

            tetherPaint.alpha = (180 + vibration * 15).toInt().coerceIn(0, 255)
            canvas.drawPath(tempTetherPath, tetherPaint)
        }
    }

    private fun drawSingularityPinchPhase(canvas: Canvas, p3: Float) {
        val baseHorizon = cellSize * 0.85f
        val horizonRadius = (baseHorizon * (1f - p3)).coerceAtLeast(1.5f * density)

        val pinchColor = if (p3 > 0.4f) Color.WHITE else Color.parseColor("#00E5FF")
        eventHorizonPaint.color = pinchColor
        eventHorizonPaint.alpha = (255 * (1f - p3 * 0.2f)).toInt()
        canvas.drawCircle(centerX, centerY, horizonRadius, eventHorizonPaint)

        lensingHaloPaint.strokeWidth = (4f * (1f - p3) + 1f) * density
        lensingHaloPaint.color = Color.parseColor("#EA80FC")
        canvas.drawCircle(centerX, centerY, horizonRadius + 4f * density, lensingHaloPaint)
    }

    private fun drawChronoDetonationPhase(canvas: Canvas, p4: Float, now: Long) {
        val vortexRadius = cellSize * (2.0f + 0.9f * p4)
        val vortexDiameter = vortexRadius * 2f

        // Fading AGSL chrono-warp shockwave bloom
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated && vortexDiameter > 2f) {
            if (chronoWarpShader == null) {
                chronoWarpShader = runCatching { RuntimeShader(CyberSkinShaders.CHRONO_WARP_AGSL) }.getOrNull()
            }
            val shader = chronoWarpShader as? RuntimeShader
            if (shader != null) {
                shader.setFloatUniform("uResolution", vortexDiameter, vortexDiameter)
                shader.setFloatUniform("uTime", (now % 62831L) / 1000f)
                shader.setFloatUniform("uProgress", (1f - p4 * 0.85f).coerceIn(0f, 1f))
                chronoShaderPaint.shader = shader
                chronoShaderPaint.alpha = ((1f - p4) * 210).toInt().coerceIn(0, 255)
                canvas.withSave {
                    translate(centerX - vortexRadius, centerY - vortexRadius)
                    drawRect(0f, 0f, vortexDiameter, vortexDiameter, chronoShaderPaint)
                }
                chronoShaderPaint.shader = null
                chronoShaderPaint.alpha = 255
            }
        }

        // Brief cyan-white temporal flash at detonation onset
        if (p4 < 0.25f) {
            val flashP = (p4 / 0.25f).coerceIn(0f, 1f)
            chronoFlashPaint.color = if (flashP < 0.4f) Color.WHITE else Color.parseColor("#00E5FF")
            chronoFlashPaint.alpha = ((1f - flashP) * 195).toInt().coerceIn(0, 255)
            canvas.drawCircle(centerX, centerY, cellSize * (0.9f + 1.2f * flashP), chronoFlashPaint)
        }

        // Expanding & fading 12-tick chronometer dial
        val dialR = cellSize * (0.95f + 1.55f * p4)
        val rotOffset = p4 * 1.4f
        chronoDialPaint.alpha = ((1f - p4) * 220).toInt().coerceIn(0, 255)
        for (t in 0 until 12) {
            val a = rotOffset + t * (Math.PI.toFloat() / 6f)
            val innerR = dialR * (if (t % 3 == 0) 0.78f else 0.88f)
            canvas.drawLine(
                centerX + cos(a) * innerR,
                centerY + sin(a) * innerR,
                centerX + cos(a) * dialR,
                centerY + sin(a) * dialR,
                chronoDialPaint
            )
        }

        val maxRadius = cellSize * 2.8f
        val rOuter = maxRadius * p4
        val rInner = rOuter * 0.75f

        // Soft halo outer ring
        shockwaveOuterPaint.color = Color.parseColor("#00E5FF")
        shockwaveOuterPaint.alpha = ((1f - p4) * 120).toInt().coerceIn(0, 255)
        shockwaveOuterPaint.strokeWidth = (8f * (1f - p4 * 0.8f)) * density
        canvas.drawCircle(centerX, centerY, rOuter, shockwaveOuterPaint)

        // Crisp stroke outer ring
        shockwaveOuterPaint.alpha = ((1f - p4) * 255).toInt().coerceIn(0, 255)
        shockwaveOuterPaint.strokeWidth = (3.5f * (1f - p4 * 0.8f)) * density
        canvas.drawCircle(centerX, centerY, rOuter, shockwaveOuterPaint)

        // Soft halo inner ring
        shockwaveInnerPaint.color = Color.parseColor("#EA80FC")
        shockwaveInnerPaint.alpha = ((1f - p4) * 100).toInt().coerceIn(0, 255)
        shockwaveInnerPaint.strokeWidth = (6f * (1f - p4 * 0.8f)) * density
        canvas.drawCircle(centerX, centerY, rInner, shockwaveInnerPaint)

        // Crisp stroke inner ring
        shockwaveInnerPaint.alpha = ((1f - p4) * 220).toInt().coerceIn(0, 255)
        shockwaveInnerPaint.strokeWidth = (2.5f * (1f - p4 * 0.8f)) * density
        canvas.drawCircle(centerX, centerY, rInner, shockwaveInnerPaint)
    }
}

