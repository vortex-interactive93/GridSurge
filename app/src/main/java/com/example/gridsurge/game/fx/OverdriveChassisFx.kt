package com.example.gridsurge.game.fx

import android.graphics.*
import android.os.Build
import androidx.core.graphics.withSave
import com.example.gridsurge.game.render.shaders.AgslVfxShaders
import kotlin.random.Random

class OverdriveChassisFx(private val density: Float) {

    private val arcPath = Path()
    private val reusableFrameRect = RectF()
    private val shaderRect = RectF()
    private val agslPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var chassisShader: Any? = null
    private var shaderAttempted = false

    private val colorCrimson = Color.parseColor("#FF0055")
    private val colorMagenta = Color.parseColor("#EA80FC")
    private val colorGold = Color.parseColor("#FFD600")
    private val colorOrange = Color.parseColor("#FF5722")
    private val colorCyan = Color.parseColor("#00E5FF")
    private val colorViolet = Color.parseColor("#7C4DFF")

    // Pre-allocated Paints (Zero allocations in onDraw)
    private val plasmaGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = colorCyan
    }
    private val plasmaCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }

    private var lastArcGenTime = 0L
    private var decayAlpha = 0f

    fun renderOverdriveChassis(
        canvas: Canvas,
        gridBounds: RectF,
        comboStreak: Int,
        now: Long,
        dt: Float = 0.016f
    ) {
        if (comboStreak >= 3) {
            decayAlpha = 1.0f
        } else {
            decayAlpha = (decayAlpha - (3.0f * dt)).coerceAtLeast(0f)
        }

        if (decayAlpha <= 0f) return

        val effectiveStreak = if (comboStreak >= 3) comboStreak else 3
        val intensity = ((effectiveStreak - 2) / 5f).coerceIn(0.25f, 1.0f)
        val isMaxOverdrive = effectiveStreak >= 7

        // 1. Dual-color modulation based on overdrive tier
        val (glowColor, secondaryColor) = when {
            isMaxOverdrive -> colorCrimson to colorMagenta
            effectiveStreak >= 5 -> colorGold to colorOrange
            else -> colorCyan to colorViolet
        }

        reusableFrameRect.set(
            gridBounds.left - 4f * density,
            gridBounds.top - 4f * density,
            gridBounds.right + 4f * density,
            gridBounds.bottom + 4f * density
        )

        // 2. AGSL Liquid-Plasma Perimeter Chassis (API 33+ Hardware Canvas)
        var drewAgsl = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            if (!shaderAttempted) {
                shaderAttempted = true
                chassisShader = runCatching { RuntimeShader(AgslVfxShaders.OVERDRIVE_CHASSIS_AGSL) }.getOrNull()
            }
            val shader = chassisShader as? RuntimeShader
            if (shader != null) {
                val padPx = 12f * density
                shaderRect.set(
                    reusableFrameRect.left - padPx,
                    reusableFrameRect.top - padPx,
                    reusableFrameRect.right + padPx,
                    reusableFrameRect.bottom + padPx
                )
                shader.setFloatUniform("uResolution", shaderRect.width(), shaderRect.height())
                shader.setFloatUniform("uTime", (now % 62831L) / 1000f)
                shader.setFloatUniform(
                    "uColorA",
                    Color.red(glowColor) / 255f,
                    Color.green(glowColor) / 255f,
                    Color.blue(glowColor) / 255f,
                    1f
                )
                shader.setFloatUniform(
                    "uColorB",
                    Color.red(secondaryColor) / 255f,
                    Color.green(secondaryColor) / 255f,
                    Color.blue(secondaryColor) / 255f,
                    1f
                )
                shader.setFloatUniform("uIntensity", intensity * decayAlpha)
                shader.setFloatUniform("uCornerRadius", 12f * density)
                shader.setFloatUniform("uPadPx", padPx)

                agslPaint.shader = shader
                agslPaint.alpha = (255f * decayAlpha).toInt().coerceIn(0, 255)
                canvas.withSave {
                    translate(shaderRect.left, shaderRect.top)
                    drawRect(0f, 0f, shaderRect.width(), shaderRect.height(), agslPaint)
                }
                agslPaint.shader = null
                agslPaint.alpha = 255
                drewAgsl = true
            }
        }

        // 3. Procedural Perimeter Lightning (Primary on API < 33, electric crackling overlay at 7x+)
        if (!drewAgsl || isMaxOverdrive) {
            plasmaGlowPaint.color = glowColor
            plasmaGlowPaint.strokeWidth = (if (drewAgsl) 4.2f else 6f) * density * (0.8f + intensity * 0.6f)
            plasmaGlowPaint.alpha = (((if (drewAgsl) 125 else 160) + (intensity * 95)) * decayAlpha).toInt().coerceIn(0, 255)

            plasmaCorePaint.strokeWidth = (if (drewAgsl) 1.5f else 2f) * density
            plasmaCorePaint.alpha = ((if (drewAgsl) 195 else 255) * decayAlpha).toInt().coerceIn(0, 255)

            if (now - lastArcGenTime > 45L) {
                lastArcGenTime = now
                buildPerimeterLightningPath(reusableFrameRect, intensity)
            }

            canvas.drawPath(arcPath, plasmaGlowPaint)
            canvas.drawPath(arcPath, plasmaCorePaint)
        }
    }

    private fun buildPerimeterLightningPath(bounds: RectF, intensity: Float) {
        arcPath.reset()
        val jitterMax = (4.5f * density) * intensity

        // Top Edge
        generateSegment(bounds.left, bounds.top, bounds.right, bounds.top, jitterMax, isHorizontal = true)
        // Right Edge
        generateSegment(bounds.right, bounds.top, bounds.right, bounds.bottom, jitterMax, isHorizontal = false)
        // Bottom Edge
        generateSegment(bounds.right, bounds.bottom, bounds.left, bounds.bottom, jitterMax, isHorizontal = true)
        // Left Edge
        generateSegment(bounds.left, bounds.bottom, bounds.left, bounds.top, jitterMax, isHorizontal = false)
    }

    private fun generateSegment(
        x1: Float, y1: Float, x2: Float, y2: Float,
        jitter: Float, isHorizontal: Boolean
    ) {
        val steps = 6

        if (arcPath.isEmpty) {
            arcPath.moveTo(x1, y1)
        }

        for (i in 1..steps) {
            val t = i / steps.toFloat()
            var nextX = x1 + (x2 - x1) * t
            var nextY = y1 + (y2 - y1) * t

            if (i < steps) {
                if (isHorizontal) {
                    nextY += (Random.nextFloat() * 2f - 1f) * jitter
                } else {
                    nextX += (Random.nextFloat() * 2f - 1f) * jitter
                }
            }

            arcPath.lineTo(nextX, nextY)
        }
    }
}
