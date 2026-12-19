package com.example.gridsurge.game.render

import android.graphics.*
import android.os.Build
import com.example.gridsurge.game.blitz.TimeBlitzEngine
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import kotlin.math.sin
import kotlin.random.Random

class TimeBlitzHudRenderer(private val density: Float) {

    private val feverBarBounds = RectF()
    private val feverProgressBounds = RectF()
    private val feverBadgeRect = RectF()
    private val arcRect = RectF()
    private val auraPath = Path()

    // Pre-allocated Paints (Zero allocations in onDraw)
    private val gaugeTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#99040711")
    }
    private val gaugeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Color.parseColor("#263859")
    }
    private val tickNotchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = Color.parseColor("#447AA2C4")
    }
    private val feverFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val textHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
    }
    private val feverBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val feverBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E6FF0055")
    }

    private val auraGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val auraCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    private val cornerArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3f * density
    }

    private val feverShader: RuntimeShader? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { RuntimeShader(CyberSkinShaders.BLITZ_FEVER_BAR_AGSL) }.getOrNull()
    } else null
    private val shaderMatrix = Matrix()

    private val tempHsv = FloatArray(3)
    private val colorChargeCyan = Color.parseColor("#00E5FF")
    private val colorHeaderSubtle = Color.parseColor("#8FA3BF")

    private var lastAuraTime = 0L

    fun renderBlitzHud(
        canvas: Canvas,
        gridBounds: RectF,
        blitzEngine: TimeBlitzEngine,
        now: Long
    ) {
        val barH = 10f * density
        val hudTop = gridBounds.top - (40f * density)
        feverBarBounds.set(gridBounds.left, hudTop, gridBounds.right, hudTop + barH)

        val isFever = blitzEngine.isFeverActive
        val feverRatio = blitzEngine.feverMeter.coerceIn(0f, 1f)

        // 1. Draw AGSL Quantum Fever Reactor Bar (replaces duplicate timer bar)
        canvas.drawRoundRect(feverBarBounds, 3.5f * density, 3.5f * density, gaugeTrackPaint)

        if (feverRatio > 0.005f) {
            feverProgressBounds.set(
                feverBarBounds.left,
                feverBarBounds.top,
                feverBarBounds.left + (feverBarBounds.width() * feverRatio),
                feverBarBounds.bottom
            )

            val runtimeShader = feverShader
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
                runtimeShader.setFloatUniform("uResolution", feverBarBounds.width().coerceAtLeast(1f), barH.coerceAtLeast(1f))
                runtimeShader.setFloatUniform("uTime", (now % 100_000L) / 1000f)
                runtimeShader.setFloatUniform("uFeverActive", if (isFever) 1.0f else 0.0f)
                shaderMatrix.setTranslate(feverBarBounds.left, feverBarBounds.top)
                runtimeShader.setLocalMatrix(shaderMatrix)
                feverFillPaint.shader = runtimeShader
                feverFillPaint.color = Color.WHITE
            } else {
                feverFillPaint.shader = null
                feverFillPaint.color = if (isFever) {
                    tempHsv[0] = (now % 1200L) / 1200f * 360f
                    tempHsv[1] = 0.9f
                    tempHsv[2] = 1.0f
                    Color.HSVToColor(tempHsv)
                } else {
                    colorChargeCyan
                }
            }
            canvas.drawRoundRect(feverProgressBounds, 3.5f * density, 3.5f * density, feverFillPaint)
            feverFillPaint.shader = null
        }

        // Crisp border & 25% / 50% / 75% reactor notches
        canvas.drawRoundRect(feverBarBounds, 3.5f * density, 3.5f * density, gaugeBorderPaint)
        for (quarter in 1..3) {
            val tickX = feverBarBounds.left + feverBarBounds.width() * (quarter * 0.25f)
            canvas.drawLine(tickX, feverBarBounds.top + 1.5f * density, tickX, feverBarBounds.bottom - 1.5f * density, tickNotchPaint)
        }

        // 2. Header & Active Overdrive Pill
        if (isFever) {
            val bannerW = 228f * density
            val bannerH = 17f * density
            val bannerCx = gridBounds.centerX()
            val bannerCy = hudTop - (14f * density)

            feverBadgeRect.set(bannerCx - bannerW / 2f, bannerCy - bannerH / 2f, bannerCx + bannerW / 2f, bannerCy + bannerH / 2f)

            val pulse = (sin(now / 100.0) * 0.5 + 0.5).toFloat()
            tempHsv[0] = (now % 1000L) / 1000f * 360f
            tempHsv[1] = 0.9f
            tempHsv[2] = 0.9f
            feverBadgeBgPaint.color = Color.HSVToColor((185 + pulse * 70).toInt(), tempHsv)
            canvas.drawRoundRect(feverBadgeRect, 4f * density, 4f * density, feverBadgeBgPaint)

            feverBadgePaint.textSize = 9.5f * density
            feverBadgePaint.color = Color.WHITE
            canvas.drawText("★ 3X FEVER OVERDRIVE ACTIVE ★", bannerCx, bannerCy + (3.2f * density), feverBadgePaint)

            renderQuantumEventHorizonAura(canvas, gridBounds, now)
            renderFeverCornerArcs(canvas, gridBounds, now)
        } else {
            textHeaderPaint.textSize = 9.5f * density
            textHeaderPaint.color = colorHeaderSubtle
            canvas.drawText("QUANTUM FEVER CHARGE", feverBarBounds.left, hudTop - (6f * density), textHeaderPaint)
        }
    }

    private fun renderQuantumEventHorizonAura(canvas: Canvas, bounds: RectF, now: Long) {
        tempHsv[0] = ((now + 300) % 1400L) / 1400f * 360f
        tempHsv[1] = 0.85f
        tempHsv[2] = 1.0f
        val auraColor = Color.HSVToColor(tempHsv)

        auraGlowPaint.color = auraColor
        auraGlowPaint.strokeWidth = 6f * density
        auraGlowPaint.alpha = (180 + sin(now / 55.0) * 75).toInt()

        auraCorePaint.strokeWidth = 2.5f * density
        auraCorePaint.alpha = 255

        if (now - lastAuraTime > 35L) {
            lastAuraTime = now
            buildAuraPath(bounds)
        }

        canvas.drawPath(auraPath, auraGlowPaint)
        canvas.drawPath(auraPath, auraCorePaint)
    }

    private fun renderFeverCornerArcs(canvas: Canvas, bounds: RectF, now: Long) {
        val pulseAlpha = (140 + sin(now / 90.0) * 90).toInt().coerceIn(50, 230)
        cornerArcPaint.color = Color.argb(pulseAlpha, 255, 214, 0)
        val r = 16f * density
        val pad = 5f * density

        // Top-left & top-right subtle corner arcs
        arcRect.set(bounds.left - pad, bounds.top - pad, bounds.left - pad + r * 2f, bounds.top - pad + r * 2f)
        canvas.drawArc(arcRect, 180f, 90f, false, cornerArcPaint)

        arcRect.set(bounds.right + pad - r * 2f, bounds.top - pad, bounds.right + pad, bounds.top - pad + r * 2f)
        canvas.drawArc(arcRect, 270f, 90f, false, cornerArcPaint)

        // Bottom-left & bottom-right subtle corner arcs
        arcRect.set(bounds.left - pad, bounds.bottom + pad - r * 2f, bounds.left - pad + r * 2f, bounds.bottom + pad)
        canvas.drawArc(arcRect, 90f, 90f, false, cornerArcPaint)

        arcRect.set(bounds.right + pad - r * 2f, bounds.bottom + pad - r * 2f, bounds.right + pad, bounds.bottom + pad)
        canvas.drawArc(arcRect, 0f, 90f, false, cornerArcPaint)
    }

    private fun buildAuraPath(bounds: RectF) {
        auraPath.reset()
        val jitter = 4.5f * density
        traceEdge(bounds.left, bounds.top, bounds.right, bounds.top, jitter, isHoriz = true)
        traceEdge(bounds.right, bounds.top, bounds.right, bounds.bottom, jitter, isHoriz = false)
        traceEdge(bounds.right, bounds.bottom, bounds.left, bounds.bottom, jitter, isHoriz = true)
        traceEdge(bounds.left, bounds.bottom, bounds.left, bounds.top, jitter, isHoriz = false)
    }

    private fun traceEdge(x1: Float, y1: Float, x2: Float, y2: Float, jitter: Float, isHoriz: Boolean) {
        val steps = 8
        if (auraPath.isEmpty) auraPath.moveTo(x1, y1)
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            var nx = x1 + (x2 - x1) * t
            var ny = y1 + (y2 - y1) * t
            if (i < steps) {
                if (isHoriz) ny += (Random.nextFloat() * 2f - 1f) * jitter
                else nx += (Random.nextFloat() * 2f - 1f) * jitter
            }
            auraPath.lineTo(nx, ny)
        }
    }
}
