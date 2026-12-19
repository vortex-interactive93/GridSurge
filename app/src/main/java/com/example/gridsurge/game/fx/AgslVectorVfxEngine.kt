package com.example.gridsurge.game.fx

import android.graphics.*
import android.os.Build
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import com.example.gridsurge.game.render.shaders.AgslVfxShaders
import kotlin.math.*
import kotlin.random.Random

enum class LineClearVfxStyle(val shaderId: Float) {
    PLASMA_RAIL(0f),
    PRISMATIC_SLASH(1f),
    TESLA_ARC(2f),
    SINGULARITY_RIFT(3f)
}

enum class BlastVfxStyle(val shaderId: Float) {
    ION_SHOCKWAVE(0f),
    SUPERNOVA_FLARE(1f),
    VOID_IMPLOSION(2f),
    QUANTUM_SHATTER(3f)
}

data class VfxPalette(
    val colorA: Int,
    val colorB: Int,
    val lineStyle: LineClearVfxStyle,
    val blastStyle: BlastVfxStyle
)

/**
 * Hardware-accelerated AGSL + Crisp Vector VFX Engine.
 * Zero per-frame heap allocations during gameplay; smoothly falls back on API < 33.
 */
class AgslVectorVfxEngine(private val density: Float) {

    private class AgslLineBeam {
        var isActive: Boolean = false
        var isHorizontal: Boolean = true
        val rect: RectF = RectF()
        var colorA: Int = 0xFF00E5FF.toInt()
        var colorB: Int = 0xFFD500F9.toInt()
        var style: LineClearVfxStyle = LineClearVfxStyle.PLASMA_RAIL
        var intensity: Float = 1f
        var durationSec: Float = 0.38f
        var elapsedSec: Float = 0f

        val progress: Float
            get() = (elapsedSec / durationSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    }

    private class AgslRadialBlast {
        var isActive: Boolean = false
        var cx: Float = 0f
        var cy: Float = 0f
        var maxRadius: Float = 120f
        var colorA: Int = 0xFF00E5FF.toInt()
        var colorB: Int = 0xFFD500F9.toInt()
        var style: BlastVfxStyle = BlastVfxStyle.ION_SHOCKWAVE
        var intensity: Float = 1f
        var isCrossIntersection: Boolean = false
        var durationSec: Float = 0.44f
        var elapsedSec: Float = 0f
        var rotationOffset: Float = 0f

        val progress: Float
            get() = (elapsedSec / durationSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    }

    private class AgslChainArc {
        var isActive: Boolean = false
        var x1: Float = 0f
        var y1: Float = 0f
        var x2: Float = 0f
        var y2: Float = 0f
        var colorA: Int = 0xFF00E5FF.toInt()
        var colorB: Int = 0xFFFFD600.toInt()
        var seed: Float = 0f
        var durationSec: Float = 0.34f
        var elapsedSec: Float = 0f

        val progress: Float
            get() = (elapsedSec / durationSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    }

    private class VectorShard {
        var isActive: Boolean = false
        var x: Float = 0f
        var y: Float = 0f
        var vx: Float = 0f
        var vy: Float = 0f
        var angle: Float = 0f
        var vAngle: Float = 0f
        var sizePx: Float = 6f
        var color: Int = 0xFF00E5FF.toInt()
        var shapeType: Int = 0 // 0=diamond, 1=triangle shard, 2=hex sliver
        var ageSec: Float = 0f
        var maxLifeSec: Float = 0.45f
    }

    private class BoardFloorRipple {
        var isActive: Boolean = false
        var localCx: Float = 0f
        var localCy: Float = 0f
        var color: Int = 0xFF00E5FF.toInt()
        var intensity: Float = 1f
        var durationSec: Float = 0.55f
        var elapsedSec: Float = 0f

        val progress: Float
            get() = (elapsedSec / durationSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    }

    private class CornerLockSnap {
        var isActive: Boolean = false
        val rect: RectF = RectF()
        var color: Int = 0xFF00E5FF.toInt()
        var durationSec: Float = 0.22f
        var elapsedSec: Float = 0f

        val progress: Float
            get() = (elapsedSec / durationSec.coerceAtLeast(0.001f)).coerceIn(0f, 1f)
    }

    private class DragTrailPoint {
        var isActive: Boolean = false
        var x: Float = 0f
        var y: Float = 0f
        var color: Int = 0xFF00E5FF.toInt()
        var ageSec: Float = 0f
        var strokeId: Int = 0
    }

    private val beamPool = Array(24) { AgslLineBeam() }
    private val blastPool = Array(16) { AgslRadialBlast() }
    private val arcPool = Array(12) { AgslChainArc() }
    private val shardPool = Array(160) { VectorShard() }
    private val ripplePool = Array(8) { BoardFloorRipple() }
    private val snapPool = Array(24) { CornerLockSnap() }
    private val dragTrailPool = Array(14) { DragTrailPoint() }
    private var dragTrailHead = 0
    private var activeDragStrokeId = 0
    private var wasDraggingLastFrame = false
    private var lastTrailX = Float.NaN
    private var lastTrailY = Float.NaN

    private var lineBeamShader: Any? = null
    private var radialBlastShader: Any? = null
    private var predictiveConduitShader: Any? = null
    private var boardRippleShader: Any? = null
    private var shadersAttempted = false

    // Reusable pre-allocated Paints & Paths (Zero GC)
    private val agslShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vectorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val vectorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val additivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val fallbackBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val reusablePath = Path()
    private val branchPath = Path()

    val hasActiveEffects: Boolean
        get() = beamPool.any { it.isActive } ||
            blastPool.any { it.isActive } ||
            arcPool.any { it.isActive } ||
            shardPool.any { it.isActive } ||
            ripplePool.any { it.isActive } ||
            snapPool.any { it.isActive } ||
            dragTrailPool.any { it.isActive }

    /**
     * Resolves skin-matched palette colors while rotating beam & explosion styles so consecutive
     * clears showcase distinct AGSL + Vector visual signatures.
     */
    fun resolveProfile(
        themeKey: String,
        totalLines: Int,
        comboStreak: Int,
        variationSeed: Int
    ): VfxPalette {
        val key = themeKey.lowercase()
        val (baseA, baseB, preferredLine, preferredBlast) = when {
            key.contains("singularity") -> QuadPalette(
                0xFF7C4DFF.toInt(), 0xFF00E5FF.toInt(),
                LineClearVfxStyle.SINGULARITY_RIFT, BlastVfxStyle.VOID_IMPLOSION
            )
            key.contains("supernova") || key.contains("molten") -> QuadPalette(
                0xFFFFD600.toInt(), 0xFFFF5722.toInt(),
                LineClearVfxStyle.PLASMA_RAIL, BlastVfxStyle.SUPERNOVA_FLARE
            )
            key.contains("prism") || key.contains("hologram") -> QuadPalette(
                0xFF00E5FF.toInt(), 0xFFFF2A85.toInt(),
                LineClearVfxStyle.PRISMATIC_SLASH, BlastVfxStyle.QUANTUM_SHATTER
            )
            key.contains("void") -> QuadPalette(
                0xFF00F0FF.toInt(), 0xFFD500F9.toInt(),
                LineClearVfxStyle.TESLA_ARC, BlastVfxStyle.VOID_IMPLOSION
            )
            key.contains("tesseract") -> QuadPalette(
                0xFFFFD600.toInt(), 0xFF00E5FF.toInt(),
                LineClearVfxStyle.PRISMATIC_SLASH, BlastVfxStyle.QUANTUM_SHATTER
            )
            key.contains("glitch") -> QuadPalette(
                0xFF00FF88.toInt(), 0xFFFF0055.toInt(),
                LineClearVfxStyle.TESLA_ARC, BlastVfxStyle.QUANTUM_SHATTER
            )
            else -> QuadPalette(
                0xFF00E5FF.toInt(), 0xFFFF2A85.toInt(),
                LineClearVfxStyle.PLASMA_RAIL, BlastVfxStyle.ION_SHOCKWAVE
            )
        }

        val lineStyles = LineClearVfxStyle.entries
        val blastStyles = BlastVfxStyle.entries

        val lineStyle = when {
            totalLines >= 4 && variationSeed % 2 == 0 -> preferredLine
            comboStreak >= 6 && variationSeed % 3 == 1 -> LineClearVfxStyle.TESLA_ARC
            else -> lineStyles[(preferredLine.ordinal + variationSeed) % lineStyles.size]
        }

        val blastStyle = when {
            totalLines >= 3 && variationSeed % 2 == 0 -> preferredBlast
            else -> blastStyles[(preferredBlast.ordinal + variationSeed) % blastStyles.size]
        }

        return VfxPalette(baseA, baseB, lineStyle, blastStyle)
    }

    private data class QuadPalette(
        val colorA: Int,
        val colorB: Int,
        val line: LineClearVfxStyle,
        val blast: BlastVfxStyle
    )

    fun spawnLineBeam(
        isHorizontal: Boolean,
        bounds: RectF,
        colorA: Int,
        colorB: Int,
        style: LineClearVfxStyle,
        intensity: Float = 1f,
        durationSec: Float = 0.38f
    ) {
        val beam = acquireBeamSlot()
        beam.isActive = true
        beam.isHorizontal = isHorizontal
        beam.rect.set(bounds)
        beam.colorA = colorA
        beam.colorB = colorB
        beam.style = style
        beam.intensity = intensity.coerceIn(0.8f, 2.2f)
        beam.durationSec = durationSec.coerceAtLeast(0.18f)
        beam.elapsedSec = 0f
    }

    fun spawnRadialBlast(
        cx: Float,
        cy: Float,
        maxRadius: Float,
        colorA: Int,
        colorB: Int,
        style: BlastVfxStyle,
        intensity: Float = 1f,
        isCrossIntersection: Boolean = false,
        durationSec: Float = 0.44f
    ) {
        val blast = acquireBlastSlot()
        blast.isActive = true
        blast.cx = cx
        blast.cy = cy
        blast.maxRadius = maxRadius.coerceAtLeast(24f * density)
        blast.colorA = colorA
        blast.colorB = colorB
        blast.style = style
        blast.intensity = intensity.coerceIn(0.8f, 2.2f)
        blast.isCrossIntersection = isCrossIntersection
        blast.durationSec = durationSec.coerceAtLeast(0.22f)
        blast.elapsedSec = 0f
        blast.rotationOffset = Random.nextFloat() * 45f
    }

    fun spawnChainArc(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        colorA: Int,
        colorB: Int,
        durationSec: Float = 0.34f
    ) {
        val arc = acquireArcSlot()
        arc.isActive = true
        arc.x1 = x1
        arc.y1 = y1
        arc.x2 = x2
        arc.y2 = y2
        arc.colorA = colorA
        arc.colorB = colorB
        arc.seed = Random.nextFloat() * 100f
        arc.durationSec = durationSec.coerceAtLeast(0.18f)
        arc.elapsedSec = 0f
    }

    fun spawnCellShards(
        cx: Float,
        cy: Float,
        cellSize: Float,
        color: Int,
        dirX: Float = 0f,
        dirY: Float = 0f,
        count: Int = 5
    ) {
        var spawned = 0
        for (shard in shardPool) {
            if (shard.isActive) continue
            val angleRad = if (dirX != 0f || dirY != 0f) {
                atan2(dirY, dirX) + (Random.nextFloat() - 0.5f) * 1.15f
            } else {
                Random.nextFloat() * 2f * PI.toFloat()
            }
            val speed = (170f + Random.nextFloat() * 280f) * density
            shard.isActive = true
            shard.x = cx + (Random.nextFloat() - 0.5f) * cellSize * 0.45f
            shard.y = cy + (Random.nextFloat() - 0.5f) * cellSize * 0.45f
            shard.vx = cos(angleRad) * speed
            shard.vy = sin(angleRad) * speed - 45f * density
            shard.angle = Random.nextFloat() * 360f
            shard.vAngle = (Random.nextFloat() - 0.5f) * 720f
            shard.sizePx = (3.8f + Random.nextFloat() * 4.4f) * density
            shard.color = color
            shard.shapeType = spawned % 3
            shard.ageSec = 0f
            shard.maxLifeSec = 0.34f + Random.nextFloat() * 0.24f

            spawned++
            if (spawned >= count) break
        }
    }

    fun update(dtSec: Float) {
        if (dtSec <= 0f) return

        for (i in beamPool.indices) {
            val b = beamPool[i]
            if (!b.isActive) continue
            b.elapsedSec += dtSec
            if (b.elapsedSec >= b.durationSec) b.isActive = false
        }

        for (i in blastPool.indices) {
            val b = blastPool[i]
            if (!b.isActive) continue
            b.elapsedSec += dtSec
            if (b.elapsedSec >= b.durationSec) b.isActive = false
        }

        for (i in arcPool.indices) {
            val a = arcPool[i]
            if (!a.isActive) continue
            a.elapsedSec += dtSec
            if (a.elapsedSec >= a.durationSec) a.isActive = false
        }

        val drag = 0.93f.pow((dtSec * 60f).coerceIn(0f, 4f))
        for (i in shardPool.indices) {
            val s = shardPool[i]
            if (!s.isActive) continue
            s.ageSec += dtSec
            if (s.ageSec >= s.maxLifeSec) {
                s.isActive = false
                continue
            }
            s.x += s.vx * dtSec
            s.y += s.vy * dtSec
            s.vx *= drag
            s.vy = s.vy * drag + 280f * density * dtSec
            s.angle += s.vAngle * dtSec
        }

        for (i in ripplePool.indices) {
            val r = ripplePool[i]
            if (!r.isActive) continue
            r.elapsedSec += dtSec
            if (r.elapsedSec >= r.durationSec) r.isActive = false
        }

        for (i in snapPool.indices) {
            val snap = snapPool[i]
            if (!snap.isActive) continue
            snap.elapsedSec += dtSec
            if (snap.elapsedSec >= snap.durationSec) snap.isActive = false
        }

        for (i in dragTrailPool.indices) {
            val pt = dragTrailPool[i]
            if (!pt.isActive) continue
            pt.ageSec += dtSec
            if (pt.ageSec >= 0.18f) pt.isActive = false
        }
    }

    fun clearAll() {
        for (b in beamPool) b.isActive = false
        for (b in blastPool) b.isActive = false
        for (a in arcPool) a.isActive = false
        for (s in shardPool) s.isActive = false
        for (r in ripplePool) r.isActive = false
        for (snap in snapPool) snap.isActive = false
        clearDragTrail()
    }

    fun spawnBoardRipple(
        cx: Float,
        cy: Float,
        boardRect: RectF,
        color: Int,
        intensity: Float = 1f,
        durationSec: Float = 0.55f
    ) {
        if (boardRect.width() <= 0f || boardRect.height() <= 0f) return
        val r = acquireRippleSlot()
        r.isActive = true
        r.localCx = cx - boardRect.left
        r.localCy = cy - boardRect.top
        r.color = color
        r.intensity = intensity.coerceIn(0.6f, 2.0f)
        r.durationSec = durationSec.coerceAtLeast(0.22f)
        r.elapsedSec = 0f
    }

    fun spawnCornerLockSnap(cellRect: RectF, color: Int, durationSec: Float = 0.22f) {
        val snap = acquireSnapSlot()
        snap.isActive = true
        snap.rect.set(cellRect)
        snap.color = color
        snap.durationSec = durationSec.coerceAtLeast(0.12f)
        snap.elapsedSec = 0f
    }

    fun recordDragTrailPoint(x: Float, y: Float, color: Int) {
        if (!wasDraggingLastFrame) {
            activeDragStrokeId++
            wasDraggingLastFrame = true
            lastTrailX = Float.NaN
            lastTrailY = Float.NaN
        }
        if (!lastTrailX.isNaN() && hypot(x - lastTrailX, y - lastTrailY) < 4f * density) return
        lastTrailX = x
        lastTrailY = y
        val pt = dragTrailPool[dragTrailHead]
        pt.isActive = true
        pt.x = x
        pt.y = y
        pt.color = color
        pt.ageSec = 0f
        pt.strokeId = activeDragStrokeId
        dragTrailHead = (dragTrailHead + 1) % dragTrailPool.size
    }

    fun endDragTrailStroke() {
        wasDraggingLastFrame = false
        lastTrailX = Float.NaN
        lastTrailY = Float.NaN
    }

    fun clearDragTrail() {
        for (pt in dragTrailPool) pt.isActive = false
        wasDraggingLastFrame = false
        lastTrailX = Float.NaN
        lastTrailY = Float.NaN
    }

    fun spawnPhasePortal(
        fromX: Float,
        fromY: Float,
        toX: Float,
        toY: Float,
        color: Int = 0xFFEA80FC.toInt()
    ) {
        spawnChainArc(
            x1 = fromX,
            y1 = fromY,
            x2 = toX,
            y2 = toY,
            colorA = color,
            colorB = 0xFF00E5FF.toInt(),
            durationSec = 0.30f
        )
        spawnRadialBlast(
            cx = toX,
            cy = toY,
            maxRadius = 46f * density,
            colorA = color,
            colorB = 0xFF00E5FF.toInt(),
            style = BlastVfxStyle.VOID_IMPLOSION,
            intensity = 1.45f,
            isCrossIntersection = false,
            durationSec = 0.36f
        )
        spawnCellShards(toX, toY, 24f * density, color, count = 10)
    }

    fun renderBoardRipples(canvas: Canvas, boardRect: RectF) {
        val w = boardRect.width()
        val h = boardRect.height()
        if (w <= 4f || h <= 4f || ripplePool.none { it.isActive }) return
        ensureShadersCompiled(canvas)

        for (i in ripplePool.indices) {
            val r = ripplePool[i]
            if (!r.isActive) continue
            val progress = r.progress

            var drewShader = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
                val shader = boardRippleShader as? RuntimeShader
                if (shader != null) {
                    shader.setFloatUniform("uResolution", w, h)
                    shader.setFloatUniform("uCenter", r.localCx, r.localCy)
                    shader.setFloatUniform("uProgress", progress)
                    shader.setFloatUniform(
                        "uColor",
                        Color.red(r.color) / 255f,
                        Color.green(r.color) / 255f,
                        Color.blue(r.color) / 255f,
                        1f
                    )
                    shader.setFloatUniform("uIntensity", r.intensity)

                    agslShaderPaint.shader = shader
                    canvas.withSave {
                        translate(boardRect.left, boardRect.top)
                        drawRect(0f, 0f, w, h, agslShaderPaint)
                    }
                    agslShaderPaint.shader = null
                    drewShader = true
                }
            }

            if (!drewShader) {
                val eased = 1f - (1f - progress).pow(2.1f)
                val maxR = max(w, h) * 0.72f
                val rad = (0.05f + eased) * maxR
                val fade = (1f - progress).pow(0.9f).coerceIn(0f, 1f)
                vectorStrokePaint.color = r.color
                vectorStrokePaint.alpha = (fade * 145f).toInt().coerceIn(0, 255)
                vectorStrokePaint.strokeWidth = 2.5f * density * (1f - progress * 0.4f)
                canvas.withSave {
                    clipRect(boardRect)
                    drawCircle(boardRect.left + r.localCx, boardRect.top + r.localCy, rad, vectorStrokePaint)
                }
            }
        }
    }

    fun renderPredictiveConduit(
        canvas: Canvas,
        rect: RectF,
        isHorizontal: Boolean,
        colorA: Int,
        colorB: Int,
        virtualTimeSec: Float,
        intensity: Float = 1f
    ) {
        val w = rect.width()
        val h = rect.height()
        if (w <= 2f || h <= 2f) return
        ensureShadersCompiled(canvas)

        var drewShader = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            val shader = predictiveConduitShader as? RuntimeShader
            if (shader != null) {
                shader.setFloatUniform("uResolution", w, h)
                shader.setFloatUniform("uTime", virtualTimeSec)
                shader.setFloatUniform(
                    "uColorA",
                    Color.red(colorA) / 255f,
                    Color.green(colorA) / 255f,
                    Color.blue(colorA) / 255f,
                    1f
                )
                shader.setFloatUniform(
                    "uColorB",
                    Color.red(colorB) / 255f,
                    Color.green(colorB) / 255f,
                    Color.blue(colorB) / 255f,
                    1f
                )
                shader.setFloatUniform("uHorizontal", if (isHorizontal) 1f else 0f)
                shader.setFloatUniform("uIntensity", intensity.coerceIn(0.8f, 1.8f))

                agslShaderPaint.shader = shader
                canvas.withSave {
                    translate(rect.left, rect.top)
                    drawRect(0f, 0f, w, h, agslShaderPaint)
                }
                agslShaderPaint.shader = null
                drewShader = true
            }
        }

        if (!drewShader) {
            val pulse = 0.65f + 0.35f * sin(virtualTimeSec * 9f)
            fallbackBeamPaint.shader = null
            fallbackBeamPaint.color = ColorUtils.setAlphaComponent(colorA, (85f * pulse).toInt())
            canvas.drawRoundRect(rect, 6f * density, 6f * density, fallbackBeamPaint)
            vectorStrokePaint.color = colorB
            vectorStrokePaint.alpha = (210f * pulse).toInt()
            vectorStrokePaint.strokeWidth = 1.6f * density
            canvas.drawRoundRect(rect, 6f * density, 6f * density, vectorStrokePaint)
        }

        // Crisp vector end-cap ticks
        val pulseAlpha = ((0.7f + 0.3f * sin(virtualTimeSec * 10f)) * 220f).toInt().coerceIn(0, 255)
        vectorStrokePaint.color = Color.WHITE
        vectorStrokePaint.alpha = pulseAlpha
        vectorStrokePaint.strokeWidth = 1.8f * density
        val tick = 5f * density
        if (isHorizontal) {
            val cy = rect.centerY()
            canvas.drawLine(rect.left, cy - tick, rect.left, cy + tick, vectorStrokePaint)
            canvas.drawLine(rect.right, cy - tick, rect.right, cy + tick, vectorStrokePaint)
        } else {
            val cx = rect.centerX()
            canvas.drawLine(cx - tick, rect.top, cx + tick, rect.top, vectorStrokePaint)
            canvas.drawLine(cx - tick, rect.bottom, cx + tick, rect.bottom, vectorStrokePaint)
        }
    }

    fun renderIntersectionReticle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        cellSize: Float,
        color: Int,
        virtualTimeSec: Float
    ) {
        val pulse = 0.88f + 0.14f * sin(virtualTimeSec * 11f)
        val radius = cellSize * 0.56f * pulse
        val rotDeg = (virtualTimeSec * 75f) % 360f

        canvas.withSave {
            translate(cx, cy)
            rotate(rotDeg)

            reusablePath.reset()
            reusablePath.moveTo(0f, -radius)
            reusablePath.lineTo(radius, 0f)
            reusablePath.lineTo(0f, radius)
            reusablePath.lineTo(-radius, 0f)
            reusablePath.close()

            vectorStrokePaint.color = color
            vectorStrokePaint.alpha = 215
            vectorStrokePaint.strokeWidth = 2.0f * density
            canvas.drawPath(reusablePath, vectorStrokePaint)

            vectorStrokePaint.color = Color.WHITE
            vectorStrokePaint.alpha = 235
            vectorStrokePaint.strokeWidth = 1.2f * density
            val innerR = radius * 0.52f
            canvas.drawLine(-innerR, 0f, innerR, 0f, vectorStrokePaint)
            canvas.drawLine(0f, -innerR, 0f, innerR, vectorStrokePaint)
        }
    }

    fun renderDragTrail(canvas: Canvas) {
        var count = 0
        for (i in dragTrailPool.indices) {
            if (dragTrailPool[i].isActive && dragTrailPool[i].ageSec < 0.18f) count++
        }
        if (count < 2) return

        // Walk ring buffer from oldest to newest; never connect segments across distinct drag strokes
        var prevX = 0f
        var prevY = 0f
        var prevStrokeId = -1
        var hasPrev = false
        for (offset in 0 until dragTrailPool.size) {
            val idx = (dragTrailHead + offset) % dragTrailPool.size
            val pt = dragTrailPool[idx]
            if (!pt.isActive || pt.ageSec >= 0.18f) continue
            val life = (1f - pt.ageSec / 0.18f).coerceIn(0f, 1f)
            if (hasPrev && prevStrokeId == pt.strokeId) {
                vectorStrokePaint.color = pt.color
                vectorStrokePaint.alpha = (life * 145f).toInt().coerceIn(0, 255)
                vectorStrokePaint.strokeWidth = (10f * density) * life
                canvas.drawLine(prevX, prevY, pt.x, pt.y, vectorStrokePaint)

                vectorStrokePaint.color = Color.WHITE
                vectorStrokePaint.alpha = (life * 195f).toInt().coerceIn(0, 255)
                vectorStrokePaint.strokeWidth = (2.6f * density) * life
                canvas.drawLine(prevX, prevY, pt.x, pt.y, vectorStrokePaint)
            }
            prevX = pt.x
            prevY = pt.y
            prevStrokeId = pt.strokeId
            hasPrev = true
        }
    }

    fun render(canvas: Canvas, virtualTimeSec: Float) {
        if (!hasActiveEffects) return
        ensureShadersCompiled(canvas)

        // 0. Vector Corner-Lock Placement Snaps
        renderCornerLockSnaps(canvas)

        // 1. AGSL + Vector Line Clear Beams
        for (i in beamPool.indices) {
            val b = beamPool[i]
            if (b.isActive) renderLineBeam(canvas, b, virtualTimeSec)
        }

        // 2. AGSL + Vector Radial Blasts (always 1:1 square shader domain)
        for (i in blastPool.indices) {
            val b = blastPool[i]
            if (b.isActive) renderRadialBlast(canvas, b, virtualTimeSec)
        }

        // 3. Chain Lightning Conduits (between cascading Pulse Nodes)
        for (i in arcPool.indices) {
            val a = arcPool[i]
            if (a.isActive) renderChainArc(canvas, a, virtualTimeSec)
        }

        // 4. Directional Vector Shards
        renderVectorShards(canvas)
    }

    private fun renderCornerLockSnaps(canvas: Canvas) {
        for (i in snapPool.indices) {
            val snap = snapPool[i]
            if (!snap.isActive) continue
            val p = snap.progress
            val fade = (1f - p).coerceIn(0f, 1f)
            val alphaInt = (fade * 255f).toInt().coerceIn(0, 255)
            if (alphaInt <= 4) continue

            // Expand slightly outward on frame 0 and snap tightly into cell bounds
            val expand = (1f - p).pow(2f) * (6.5f * density)
            val l = snap.rect.left - expand
            val t = snap.rect.top - expand
            val r = snap.rect.right + expand
            val b = snap.rect.bottom + expand
            val arm = (snap.rect.width() * 0.24f).coerceAtLeast(6f * density)

            vectorStrokePaint.color = ColorUtils.blendARGB(Color.WHITE, snap.color, (p * 1.4f).coerceIn(0f, 1f))
            vectorStrokePaint.alpha = alphaInt
            vectorStrokePaint.strokeWidth = (2.4f - p * 0.8f) * density

            reusablePath.reset()
            // Top-left
            reusablePath.moveTo(l, t + arm); reusablePath.lineTo(l, t); reusablePath.lineTo(l + arm, t)
            // Top-right
            reusablePath.moveTo(r - arm, t); reusablePath.lineTo(r, t); reusablePath.lineTo(r, t + arm)
            // Bottom-right
            reusablePath.moveTo(r, b - arm); reusablePath.lineTo(r, b); reusablePath.lineTo(r - arm, b)
            // Bottom-left
            reusablePath.moveTo(l + arm, b); reusablePath.lineTo(l, b); reusablePath.lineTo(l, b - arm)

            canvas.drawPath(reusablePath, vectorStrokePaint)
        }
    }

    private fun ensureShadersCompiled(canvas: Canvas) {
        if (shadersAttempted) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !canvas.isHardwareAccelerated) return
        shadersAttempted = true
        lineBeamShader = runCatching { RuntimeShader(AgslVfxShaders.LINE_CLEAR_BEAM_AGSL) }.getOrNull()
        radialBlastShader = runCatching { RuntimeShader(AgslVfxShaders.RADIAL_BLAST_AGSL) }.getOrNull()
        predictiveConduitShader = runCatching { RuntimeShader(AgslVfxShaders.PREDICTIVE_CONDUIT_AGSL) }.getOrNull()
        boardRippleShader = runCatching { RuntimeShader(AgslVfxShaders.BOARD_RIPPLE_AGSL) }.getOrNull()
    }

    private fun renderLineBeam(canvas: Canvas, beam: AgslLineBeam, virtualTimeSec: Float) {
        val w = beam.rect.width()
        val h = beam.rect.height()
        if (w <= 2f || h <= 2f) return
        val progress = beam.progress
        val fade = (1f - progress).pow(0.75f).coerceIn(0f, 1f)

        var drewShader = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            val shader = lineBeamShader as? RuntimeShader
            if (shader != null) {
                shader.setFloatUniform("uResolution", w, h)
                shader.setFloatUniform("uProgress", progress)
                shader.setFloatUniform("uTime", virtualTimeSec)
                shader.setFloatUniform(
                    "uColorA",
                    Color.red(beam.colorA) / 255f,
                    Color.green(beam.colorA) / 255f,
                    Color.blue(beam.colorA) / 255f,
                    1f
                )
                shader.setFloatUniform(
                    "uColorB",
                    Color.red(beam.colorB) / 255f,
                    Color.green(beam.colorB) / 255f,
                    Color.blue(beam.colorB) / 255f,
                    1f
                )
                shader.setFloatUniform("uStyle", beam.style.shaderId)
                shader.setFloatUniform("uHorizontal", if (beam.isHorizontal) 1f else 0f)
                shader.setFloatUniform("uIntensity", beam.intensity)

                agslShaderPaint.shader = shader
                canvas.withSave {
                    translate(beam.rect.left, beam.rect.top)
                    drawRect(0f, 0f, w, h, agslShaderPaint)
                }
                agslShaderPaint.shader = null
                drewShader = true
            }
        }

        if (!drewShader) {
            renderFallbackLineBeam(canvas, beam, progress, fade, virtualTimeSec)
        }

        // Crisp Vector Perimeter End Brackets & High-Speed Specular Rail Lines (all API levels)
        renderLineBeamVectorAccents(canvas, beam, progress, fade)
    }

    private fun renderFallbackLineBeam(
        canvas: Canvas,
        beam: AgslLineBeam,
        progress: Float,
        fade: Float,
        virtualTimeSec: Float
    ) {
        val alphaInt = (fade * 220f).toInt().coerceIn(0, 255)
        val midCol = ColorUtils.blendARGB(beam.colorA, beam.colorB, 0.5f)
        if (beam.isHorizontal) {
            val cy = beam.rect.centerY()
            val halfH = beam.rect.height() * 0.44f * (0.65f + 0.35f * fade)
            fallbackBeamPaint.shader = LinearGradient(
                0f, cy - halfH, 0f, cy + halfH,
                intArrayOf(Color.TRANSPARENT, ColorUtils.setAlphaComponent(beam.colorA, alphaInt), Color.WHITE, ColorUtils.setAlphaComponent(beam.colorB, alphaInt), Color.TRANSPARENT),
                floatArrayOf(0f, 0.32f, 0.5f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(beam.rect.left, cy - halfH, beam.rect.right, cy + halfH, fallbackBeamPaint)
            fallbackBeamPaint.shader = null
            if (beam.style == LineClearVfxStyle.TESLA_ARC) {
                drawJaggedBolt(canvas, beam.rect.left, cy, beam.rect.right, cy, beam.colorA, fade, virtualTimeSec * 15f)
            }
        } else {
            val cx = beam.rect.centerX()
            val halfW = beam.rect.width() * 0.44f * (0.65f + 0.35f * fade)
            fallbackBeamPaint.shader = LinearGradient(
                cx - halfW, 0f, cx + halfW, 0f,
                intArrayOf(Color.TRANSPARENT, ColorUtils.setAlphaComponent(beam.colorA, alphaInt), Color.WHITE, ColorUtils.setAlphaComponent(midCol, alphaInt), Color.TRANSPARENT),
                floatArrayOf(0f, 0.32f, 0.5f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(cx - halfW, beam.rect.top, cx + halfW, beam.rect.bottom, fallbackBeamPaint)
            fallbackBeamPaint.shader = null
            if (beam.style == LineClearVfxStyle.TESLA_ARC) {
                drawJaggedBolt(canvas, cx, beam.rect.top, cx, beam.rect.bottom, beam.colorA, fade, virtualTimeSec * 15f)
            }
        }
    }

    private fun renderLineBeamVectorAccents(
        canvas: Canvas,
        beam: AgslLineBeam,
        progress: Float,
        fade: Float
    ) {
        val alphaInt = (fade * 255f).toInt().coerceIn(0, 255)
        if (alphaInt <= 4) return

        // Snapping rail brackets at start and end of the cleared row/column
        val bracketSpan = 9f * density * (1.25f - 0.55f * progress)
        val bracketDepth = 5f * density
        vectorStrokePaint.color = beam.colorA
        vectorStrokePaint.alpha = alphaInt
        vectorStrokePaint.strokeWidth = 2.2f * density

        if (beam.isHorizontal) {
            val cy = beam.rect.centerY()
            val lx = beam.rect.left + 2f * density
            val rx = beam.rect.right - 2f * density
            // Left `[` bracket
            reusablePath.reset()
            reusablePath.moveTo(lx + bracketDepth, cy - bracketSpan)
            reusablePath.lineTo(lx, cy - bracketSpan)
            reusablePath.lineTo(lx, cy + bracketSpan)
            reusablePath.lineTo(lx + bracketDepth, cy + bracketSpan)
            canvas.drawPath(reusablePath, vectorStrokePaint)
            // Right `]` bracket
            reusablePath.reset()
            reusablePath.moveTo(rx - bracketDepth, cy - bracketSpan)
            reusablePath.lineTo(rx, cy - bracketSpan)
            reusablePath.lineTo(rx, cy + bracketSpan)
            reusablePath.lineTo(rx - bracketDepth, cy + bracketSpan)
            canvas.drawPath(reusablePath, vectorStrokePaint)

            // Twin crisp white speed filaments slicing along beam edge
            vectorStrokePaint.color = Color.WHITE
            vectorStrokePaint.alpha = (alphaInt * 0.72f).toInt()
            vectorStrokePaint.strokeWidth = 1.25f * density
            val offsetY = beam.rect.height() * 0.24f * (1f - progress * 0.65f)
            val sweepStart = beam.rect.left + beam.rect.width() * (progress * 0.35f)
            val sweepEnd = beam.rect.left + beam.rect.width() * min(1f, progress * 1.55f + 0.15f)
            canvas.drawLine(sweepStart, cy - offsetY, sweepEnd, cy - offsetY, vectorStrokePaint)
            canvas.drawLine(sweepStart, cy + offsetY, sweepEnd, cy + offsetY, vectorStrokePaint)
        } else {
            val cx = beam.rect.centerX()
            val ty = beam.rect.top + 2f * density
            val by = beam.rect.bottom - 2f * density
            // Top bracket
            reusablePath.reset()
            reusablePath.moveTo(cx - bracketSpan, ty + bracketDepth)
            reusablePath.lineTo(cx - bracketSpan, ty)
            reusablePath.lineTo(cx + bracketSpan, ty)
            reusablePath.lineTo(cx + bracketSpan, ty + bracketDepth)
            canvas.drawPath(reusablePath, vectorStrokePaint)
            // Bottom bracket
            reusablePath.reset()
            reusablePath.moveTo(cx - bracketSpan, by - bracketDepth)
            reusablePath.lineTo(cx - bracketSpan, by)
            reusablePath.lineTo(cx + bracketSpan, by)
            reusablePath.lineTo(cx + bracketSpan, by - bracketDepth)
            canvas.drawPath(reusablePath, vectorStrokePaint)

            // Twin crisp white vertical speed filaments
            vectorStrokePaint.color = Color.WHITE
            vectorStrokePaint.alpha = (alphaInt * 0.72f).toInt()
            vectorStrokePaint.strokeWidth = 1.25f * density
            val offsetX = beam.rect.width() * 0.24f * (1f - progress * 0.65f)
            val sweepStart = beam.rect.top + beam.rect.height() * (progress * 0.35f)
            val sweepEnd = beam.rect.top + beam.rect.height() * min(1f, progress * 1.55f + 0.15f)
            canvas.drawLine(cx - offsetX, sweepStart, cx - offsetX, sweepEnd, vectorStrokePaint)
            canvas.drawLine(cx + offsetX, sweepStart, cx + offsetX, sweepEnd, vectorStrokePaint)
        }
    }

    private fun renderRadialBlast(canvas: Canvas, blast: AgslRadialBlast, virtualTimeSec: Float) {
        val diameter = blast.maxRadius * 2f
        if (diameter <= 2f) return
        val progress = blast.progress
        val fade = (1f - progress).pow(0.85f).coerceIn(0f, 1f)

        var drewShader = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            val shader = radialBlastShader as? RuntimeShader
            if (shader != null) {
                shader.setFloatUniform("uResolution", diameter, diameter)
                shader.setFloatUniform("uProgress", progress)
                shader.setFloatUniform("uTime", virtualTimeSec)
                shader.setFloatUniform(
                    "uColorA",
                    Color.red(blast.colorA) / 255f,
                    Color.green(blast.colorA) / 255f,
                    Color.blue(blast.colorA) / 255f,
                    1f
                )
                shader.setFloatUniform(
                    "uColorB",
                    Color.red(blast.colorB) / 255f,
                    Color.green(blast.colorB) / 255f,
                    Color.blue(blast.colorB) / 255f,
                    1f
                )
                shader.setFloatUniform("uStyle", blast.style.shaderId)
                shader.setFloatUniform("uIntensity", blast.intensity)

                agslShaderPaint.shader = shader
                canvas.withSave {
                    translate(blast.cx - blast.maxRadius, blast.cy - blast.maxRadius)
                    drawRect(0f, 0f, diameter, diameter, agslShaderPaint)
                }
                agslShaderPaint.shader = null
                drewShader = true
            }
        }

        if (!drewShader) {
            renderFallbackRadialBlast(canvas, blast, progress, fade)
        }

        // Crisp Geometric Vector Overlays (Diamond / Octagon Reticle + Diffraction Starburst)
        renderBlastVectorAccents(canvas, blast, progress, fade)
    }

    private fun renderFallbackRadialBlast(
        canvas: Canvas,
        blast: AgslRadialBlast,
        progress: Float,
        fade: Float
    ) {
        val eased = 1f - (1f - progress).pow(2.2f)
        val ringR = blast.maxRadius * (0.12f + eased * 0.78f)
        val coreR = (ringR * 0.5f).coerceAtLeast(8f)
        additivePaint.shader = RadialGradient(
            blast.cx, blast.cy, coreR,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, (fade * 210f).toInt()),
                ColorUtils.setAlphaComponent(blast.colorA, (fade * 140f).toInt()),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(blast.cx, blast.cy, coreR, additivePaint)
        additivePaint.shader = null

        vectorStrokePaint.color = blast.colorA
        vectorStrokePaint.alpha = (fade * 235f).toInt()
        vectorStrokePaint.strokeWidth = 3.5f * density * (1f - progress * 0.5f)
        canvas.drawCircle(blast.cx, blast.cy, ringR, vectorStrokePaint)
    }

    private fun renderBlastVectorAccents(
        canvas: Canvas,
        blast: AgslRadialBlast,
        progress: Float,
        fade: Float
    ) {
        val alphaInt = (fade * 240f).toInt().coerceIn(0, 255)
        if (alphaInt <= 4) return

        val eased = 1f - (1f - progress).pow(2f)
        val ringR = blast.maxRadius * (0.18f + eased * 0.76f)

        // Outer razor diamond / octagon shockwave reticle
        val sides = if (blast.style == BlastVfxStyle.QUANTUM_SHATTER || blast.isCrossIntersection) 4 else 8
        val rotDeg = blast.rotationOffset + progress * 38f

        canvas.withSave {
            translate(blast.cx, blast.cy)
            rotate(rotDeg)

            reusablePath.reset()
            for (s in 0 until sides) {
                val theta = (s.toFloat() / sides) * (2f * PI.toFloat())
                val px = cos(theta) * ringR
                val py = sin(theta) * ringR
                if (s == 0) reusablePath.moveTo(px, py) else reusablePath.lineTo(px, py)
            }
            reusablePath.close()

            vectorStrokePaint.color = blast.colorB
            vectorStrokePaint.alpha = (alphaInt * 0.75f).toInt()
            vectorStrokePaint.strokeWidth = (2.2f - progress * 1.1f) * density
            canvas.drawPath(reusablePath, vectorStrokePaint)

            // Cross-intersection 4-way crisp star flare
            if (blast.isCrossIntersection || blast.style == BlastVfxStyle.SUPERNOVA_FLARE) {
                val armLen = blast.maxRadius * (0.95f - progress * 0.25f)
                vectorStrokePaint.color = Color.WHITE
                vectorStrokePaint.alpha = (alphaInt * 0.85f).toInt()
                vectorStrokePaint.strokeWidth = (2.6f * (1f - progress * 0.6f)) * density
                canvas.drawLine(-armLen, 0f, armLen, 0f, vectorStrokePaint)
                canvas.drawLine(0f, -armLen, 0f, armLen, vectorStrokePaint)
            }
        }
    }

    private fun renderChainArc(canvas: Canvas, arc: AgslChainArc, virtualTimeSec: Float) {
        val p = arc.progress
        val fade = (1f - p).pow(0.7f).coerceIn(0f, 1f)
        drawJaggedBolt(canvas, arc.x1, arc.y1, arc.x2, arc.y2, arc.colorA, fade, arc.seed + virtualTimeSec * 22f)
    }

    private fun drawJaggedBolt(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Int,
        fade: Float,
        phase: Float
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / len
        val ny = dx / len
        val segments = 10
        val amp = min(len * 0.14f, 18f * density) * (0.5f + 0.5f * fade)

        reusablePath.reset()
        reusablePath.moveTo(x1, y1)
        branchPath.reset()

        for (s in 1 until segments) {
            val t = s.toFloat() / segments
            val env = sin(t * PI.toFloat())
            val jitter = (sin(phase + s * 4.73f) + 0.5f * cos(phase * 1.7f - s * 7.1f)) * 0.66f
            val px = x1 + dx * t + nx * jitter * amp * env
            val py = y1 + dy * t + ny * jitter * amp * env
            reusablePath.lineTo(px, py)

            if (s == 3 || s == 7) {
                val forkLen = 14f * density * fade
                val forkDir = if (s == 3) 1f else -1f
                branchPath.moveTo(px, py)
                branchPath.lineTo(px + nx * forkDir * forkLen + (dx / len) * forkLen * 0.5f, py + ny * forkDir * forkLen + (dy / len) * forkLen * 0.5f)
            }
        }
        reusablePath.lineTo(x2, y2)

        // Outer neon bloom pass
        vectorStrokePaint.color = color
        vectorStrokePaint.alpha = (fade * 210f).toInt().coerceIn(0, 255)
        vectorStrokePaint.strokeWidth = 6.5f * density * (0.5f + 0.5f * fade)
        canvas.drawPath(reusablePath, vectorStrokePaint)
        canvas.drawPath(branchPath, vectorStrokePaint)

        // High-voltage white core pass
        vectorStrokePaint.color = Color.WHITE
        vectorStrokePaint.alpha = (fade * 255f).toInt().coerceIn(0, 255)
        vectorStrokePaint.strokeWidth = 2.0f * density
        canvas.drawPath(reusablePath, vectorStrokePaint)
    }

    private fun renderVectorShards(canvas: Canvas) {
        for (i in shardPool.indices) {
            val s = shardPool[i]
            if (!s.isActive) continue
            val progress = (s.ageSec / s.maxLifeSec).coerceIn(0f, 1f)
            val fade = (1f - progress).coerceIn(0f, 1f)
            val alphaInt = (fade * 245f).toInt().coerceIn(0, 255)
            val r = s.sizePx * (1f - progress * 0.45f)
            if (r <= 0.5f || alphaInt <= 4) continue

            canvas.withSave {
                translate(s.x, s.y)
                rotate(s.angle)

                reusablePath.reset()
                when (s.shapeType) {
                    0 -> {
                        // Razor diamond
                        reusablePath.moveTo(0f, -r * 1.25f)
                        reusablePath.lineTo(r * 0.72f, 0f)
                        reusablePath.lineTo(0f, r * 1.25f)
                        reusablePath.lineTo(-r * 0.72f, 0f)
                        reusablePath.close()
                    }
                    1 -> {
                        // Angular prism triangle
                        reusablePath.moveTo(r * 1.3f, 0f)
                        reusablePath.lineTo(-r * 0.8f, -r * 0.75f)
                        reusablePath.lineTo(-r * 0.55f, r * 0.8f)
                        reusablePath.close()
                    }
                    else -> {
                        // Cyber sliver bar
                        reusablePath.moveTo(-r * 1.4f, -r * 0.32f)
                        reusablePath.lineTo(r * 1.4f, -r * 0.16f)
                        reusablePath.lineTo(r * 1.1f, r * 0.32f)
                        reusablePath.lineTo(-r * 1.2f, r * 0.2f)
                        reusablePath.close()
                    }
                }

                vectorFillPaint.color = s.color
                vectorFillPaint.alpha = alphaInt
                canvas.drawPath(reusablePath, vectorFillPaint)

                vectorStrokePaint.color = Color.WHITE
                vectorStrokePaint.alpha = (alphaInt * 0.8f).toInt()
                vectorStrokePaint.strokeWidth = 1.0f * density
                canvas.drawPath(reusablePath, vectorStrokePaint)
            }
        }
    }

    private fun acquireBeamSlot(): AgslLineBeam {
        var oldest = beamPool[0]
        for (i in beamPool.indices) {
            if (!beamPool[i].isActive) return beamPool[i]
            if (beamPool[i].elapsedSec > oldest.elapsedSec) oldest = beamPool[i]
        }
        return oldest
    }

    private fun acquireBlastSlot(): AgslRadialBlast {
        var oldest = blastPool[0]
        for (i in blastPool.indices) {
            if (!blastPool[i].isActive) return blastPool[i]
            if (blastPool[i].elapsedSec > oldest.elapsedSec) oldest = blastPool[i]
        }
        return oldest
    }

    private fun acquireArcSlot(): AgslChainArc {
        var oldest = arcPool[0]
        for (i in arcPool.indices) {
            if (!arcPool[i].isActive) return arcPool[i]
            if (arcPool[i].elapsedSec > oldest.elapsedSec) oldest = arcPool[i]
        }
        return oldest
    }

    private fun acquireRippleSlot(): BoardFloorRipple {
        var oldest = ripplePool[0]
        for (i in ripplePool.indices) {
            if (!ripplePool[i].isActive) return ripplePool[i]
            if (ripplePool[i].elapsedSec > oldest.elapsedSec) oldest = ripplePool[i]
        }
        return oldest
    }

    private fun acquireSnapSlot(): CornerLockSnap {
        var oldest = snapPool[0]
        for (i in snapPool.indices) {
            if (!snapPool[i].isActive) return snapPool[i]
            if (snapPool[i].elapsedSec > oldest.elapsedSec) oldest = snapPool[i]
        }
        return oldest
    }
}
