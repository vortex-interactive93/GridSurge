package com.example.gridsurge.game.render

import android.graphics.*
import android.os.SystemClock
import com.example.gridsurge.game.model.FloatingScoreEntity
import com.example.gridsurge.game.model.ScorePopupTier
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class FloatingScoreManager(
    private val density: Float,
    private val maxPopups: Int = 16
) {
    private val pool = Array(maxPopups) { FloatingScoreEntity() }

    // --- Pre-Allocated Hardware Paints (Zero GC Churn) ---
    private val textStrokeHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#060A14")
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    private val textFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    private val pillBackplatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E6050A16") // Deep translucent cyber scrim
    }

    private val pillBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }

    private val tempPillRect = RectF()
    private val reusableFontMetrics = Paint.FontMetrics()
    private val floatDistancePx = 54f * density
    private val candidateSlotSteps = intArrayOf(0, -1, 1, -2, 2)

    private var safeMinY: Float = 96f * density
    private var safeMaxY: Float = Float.MAX_VALUE

    val hasActivePopups: Boolean
        get() = pool.any { it.isAlive }

    fun updateSafeVerticalBounds(minY: Float, maxY: Float) {
        safeMinY = minY.coerceAtLeast(32f * density)
        safeMaxY = max(safeMinY + 64f * density, maxY)
    }

    /**
     * Spawns a score popup with automatic tier categorization, stale banner eviction, and non-overlapping vertical slot search.
     */
    fun spawnScore(
        originX: Float,
        originY: Float,
        points: Long,
        isCombo: Boolean = false,
        streakCount: Int = 1,
        linesCleared: Int = 0,
        now: Long = SystemClock.uptimeMillis()
    ) {
        val tier = when {
            points >= 1200L || streakCount >= 4 || linesCleared >= 3 -> ScorePopupTier.OVERDRIVE
            linesCleared == 2 -> ScorePopupTier.MULTI_LINE
            else -> ScorePopupTier.STANDARD
        }

        val formatted = when {
            linesCleared >= 4 -> "[ +$points // QUAD CLEAR ]"
            linesCleared == 3 -> "[ +$points // TRIPLE CLEAR ]"
            linesCleared == 2 -> "[ +$points // DUAL CLEAR ]"
            tier == ScorePopupTier.OVERDRIVE -> "[ +$points // OVERDRIVE ]"
            isCombo && streakCount > 1 -> "[ +$points // ${streakCount}x COMBO ]"
            else -> "[ +$points ]"
        }

        spawnPopup(originX, originY, formatted, tier, now)
    }

    /**
     * Raw spawn API compatible with existing engine callers.
     */
    fun spawnPopup(
        originX: Float,
        originY: Float,
        text: String,
        color: Int,
        now: Long = SystemClock.uptimeMillis()
    ) {
        val tier = when (color) {
            Color.RED, 0xFFFF1744.toInt() -> ScorePopupTier.OVERDRIVE
            Color.YELLOW, 0xFFFFD600.toInt() -> ScorePopupTier.MULTI_LINE
            else -> ScorePopupTier.STANDARD
        }
        spawnPopup(originX, originY, text, tier, now)
    }

    fun spawnPopup(
        originX: Float,
        originY: Float,
        text: String,
        tier: ScorePopupTier,
        now: Long = SystemClock.uptimeMillis()
    ) {
        val isHighTier = tier == ScorePopupTier.OVERDRIVE || tier == ScorePopupTier.MULTI_LINE
        val minSpawnY = safeMinY + 24f * density
        val maxSpawnY = if (safeMaxY < Float.MAX_VALUE) max(minSpawnY, safeMaxY) else originY + 80f * density
        val baseAdjustedY = (if (!isHighTier) originY + (32f * density) else originY).coerceIn(minSpawnY, maxSpawnY)

        if (isHighTier) {
            // Evict nearby STANDARD popups and cap simultaneous high-tier banners to 2
            var activeHighCount = 0
            var oldestHighIdx = -1
            var oldestHighTime = Long.MAX_VALUE
            for (i in 0 until maxPopups) {
                val p = pool[i]
                if (!p.isAlive) continue
                if (p.tier == ScorePopupTier.STANDARD && abs(p.startY - baseAdjustedY) < 48f * density) {
                    p.isAlive = false
                } else if (p.tier == ScorePopupTier.OVERDRIVE || p.tier == ScorePopupTier.MULTI_LINE) {
                    activeHighCount++
                    if (p.startTimeMs < oldestHighTime) {
                        oldestHighTime = p.startTimeMs
                        oldestHighIdx = i
                    }
                }
            }
            if (activeHighCount >= 2 && oldestHighIdx in 0 until maxPopups) {
                pool[oldestHighIdx].isAlive = false
            }
        }

        // Find first available slot in pool
        val entity = pool.firstOrNull { !it.isAlive }
            ?: pool.minByOrNull { it.startTimeMs }
            ?: return

        // Evaluate current rendered Y positions to avoid overlapping existing alive banners
        val slotHeightPx = 38f * density
        var selectedOffset = 0f
        var foundClearSlot = false
        for (stepIdx in candidateSlotSteps.indices) {
            val candidateOffset = candidateSlotSteps[stepIdx] * slotHeightPx
            val candidateY = baseAdjustedY + candidateOffset
            if (candidateY < minSpawnY || candidateY > maxSpawnY) continue

            var collides = false
            for (i in 0 until maxPopups) {
                val other = pool[i]
                if (!other.isAlive) continue
                val otherElapsed = (now - other.startTimeMs).coerceAtLeast(0L)
                val otherProgress = (otherElapsed.toFloat() / other.tier.durationMs).coerceIn(0f, 1f)
                val otherEase = 1f - (1f - otherProgress) * (1f - otherProgress)
                val otherCurrentY = other.startY + other.verticalSlotOffset - (other.floatDistancePx * otherEase)
                if (abs(otherCurrentY - candidateY) < 36f * density && abs(other.x - originX) < 185f * density) {
                    collides = true
                    break
                }
            }
            if (!collides) {
                selectedOffset = candidateOffset
                foundClearSlot = true
                break
            }
        }
        if (!foundClearSlot) {
            selectedOffset = (-(slotHeightPx)).takeIf { baseAdjustedY - slotHeightPx >= minSpawnY } ?: 0f
        }

        entity.apply {
            this.x = originX
            this.y = baseAdjustedY
            this.startY = baseAdjustedY
            this.text = text
            this.tier = tier
            this.startTimeMs = now
            this.floatDistancePx = this@FloatingScoreManager.floatDistancePx
            this.verticalSlotOffset = selectedOffset
            this.isAlive = true
        }
    }

    fun render(canvas: Canvas, now: Long) {
        val canvasWidth = canvas.width.toFloat()
        val canvasHeight = canvas.height.toFloat()
        val baseFontSp = if (canvasWidth <= 380f * density) 11f else 12f

        for (i in 0 until maxPopups) {
            val p = pool[i]
            if (!p.isAlive) continue

            val elapsed = now - p.startTimeMs
            if (elapsed >= p.tier.durationMs) {
                p.isAlive = false
                continue
            }

            val progress = (elapsed.toFloat() / p.tier.durationMs).coerceIn(0f, 1f)

            // 1. Kinetic Scale Calculation
            val punchScale = when {
                progress <= 0.15f -> {
                    val t = progress / 0.15f
                    0.6f + 0.60f * sin(t * (Math.PI / 2.0).toFloat())
                }
                progress <= 0.35f -> {
                    val t = (progress - 0.15f) / 0.20f
                    1.20f - 0.20f * sin(t * (Math.PI / 2.0).toFloat())
                }
                else -> 1.0f
            } * p.tier.scaleMultiplier

            // 2. Trajectory & Alpha Calculations
            val easeOutY = 1.0f - (1.0f - progress) * (1.0f - progress)
            val rawY = p.startY + p.verticalSlotOffset - (p.floatDistancePx * easeOutY)

            val alpha = when {
                progress > 0.70f -> {
                    val fadeT = (1.0f - progress) / 0.30f
                    (fadeT * fadeT * 255f).toInt().coerceIn(0, 255)
                }
                else -> 255
            }

            val safeMargin = 10f * density
            val padX = 12f * density
            val padY = 6f * density
            val maxAllowedWidth = (canvasWidth - safeMargin * 2f).coerceAtLeast(1f)

            var baseTextSize = baseFontSp * density * punchScale
            textStrokeHaloPaint.textSize = baseTextSize
            textFillPaint.textSize = baseTextSize
            textFillPaint.color = p.tier.textColor

            var textWidth = textFillPaint.measureText(p.text)
            val pillWidth = textWidth + padX * 2f
            if (pillWidth > maxAllowedWidth && textWidth > 0f) {
                val targetTextWidth = (maxAllowedWidth - padX * 2f).coerceAtLeast(1f)
                val fitScale = (targetTextWidth / textWidth).coerceIn(0.45f, 1f)
                baseTextSize *= fitScale
                textStrokeHaloPaint.textSize = baseTextSize
                textFillPaint.textSize = baseTextSize
                textWidth = textFillPaint.measureText(p.text)
            }

            textFillPaint.getFontMetrics(reusableFontMetrics)
            val fontHeight = reusableFontMetrics.bottom - reusableFontMetrics.top
            val textBaselineOffset = -(reusableFontMetrics.ascent + reusableFontMetrics.descent) / 2f

            val halfPillWidth = textWidth / 2f + padX
            val halfPillHeight = fontHeight / 2f + padY

            // Horizontal & Vertical Safe Bounds Clamping (protects visor above and dock below)
            val minX = halfPillWidth + safeMargin
            val maxX = canvasWidth - halfPillWidth - safeMargin
            val renderX = if (minX <= maxX) p.x.coerceIn(minX, maxX) else canvasWidth / 2f

            val minY = safeMinY + halfPillHeight
            val maxY = min(canvasHeight - halfPillHeight - 8f * density, safeMaxY - halfPillHeight)
            val renderY = if (minY <= maxY) rawY.coerceIn(minY, maxY) else minY

            val saveCount = canvas.save()
            canvas.translate(renderX, renderY)

            // 3. Render Tactical Cyber Scrim Pill for Multi-Line and Overdrive
            if (p.tier.hasBackingPill) {
                tempPillRect.set(
                    -textWidth / 2f - padX,
                    -fontHeight / 2f - padY,
                    textWidth / 2f + padX,
                    fontHeight / 2f + padY
                )

                pillBackplatePaint.alpha = (alpha * 0.92f).toInt()
                pillBorderPaint.color = p.tier.textColor
                pillBorderPaint.alpha = (alpha * 0.85f).toInt()

                canvas.drawRoundRect(tempPillRect, 6f * density, 6f * density, pillBackplatePaint)
                canvas.drawRoundRect(tempPillRect, 6f * density, 6f * density, pillBorderPaint)
            }

            // 4. Dual-Pass Text Halo Pass
            textStrokeHaloPaint.alpha = (alpha * 0.95f).toInt()
            canvas.drawText(p.text, 0f, textBaselineOffset, textStrokeHaloPaint)

            // 5. High-Luminance Foreground Core Pass
            textFillPaint.alpha = alpha
            canvas.drawText(p.text, 0f, textBaselineOffset, textFillPaint)

            canvas.restoreToCount(saveCount)
        }
    }

    fun clearAll() {
        for (i in 0 until maxPopups) {
            pool[i].isAlive = false
        }
    }
}
