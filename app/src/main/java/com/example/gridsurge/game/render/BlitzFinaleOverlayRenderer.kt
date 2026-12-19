package com.example.gridsurge.game.render

import android.graphics.*
import com.example.gridsurge.game.blitz.model.BlitzTerminalPhase
import com.example.gridsurge.game.blitz.model.BlitzTerminalSequenceState

class BlitzFinaleOverlayRenderer(private val density: Float) {

    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#9902050A")
    }

    private val sweptDarkenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#D602050A")
    }

    private val bannerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#F5080E18")
    }

    private val bannerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.dpToPx()
        color = Color.parseColor("#FFFF1744")
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = Color.WHITE
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6.dpToPx()
        color = Color.parseColor("#FFFF1744")
        maskFilter = BlurMaskFilter(5.dpToPx(), BlurMaskFilter.Blur.NORMAL)
    }

    private val sweepLaserGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10.dpToPx()
        color = Color.parseColor("#FFFF1744")
        maskFilter = BlurMaskFilter(6.dpToPx(), BlurMaskFilter.Blur.NORMAL)
    }

    private val sweepLaserGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.dpToPx()
        color = Color.parseColor("#FFFFD600")
    }

    private val sweepLaserCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = Color.WHITE
    }

    private val bannerRect = RectF()
    private val sweptRect = RectF()
    private val fontMetrics = Paint.FontMetrics()

    fun renderFinaleSequence(
        canvas: Canvas,
        boardRect: RectF,
        sequenceState: BlitzTerminalSequenceState
    ) {
        if (sequenceState.phase == BlitzTerminalPhase.RUNNING || sequenceState.phase == BlitzTerminalPhase.DEBRIEF_MOUNTED) return

        val isSweep = sequenceState.phase == BlitzTerminalPhase.BOARD_SWEEP
        val sweepProgress = if (isSweep) {
            (sequenceState.sequenceElapsedSec / sequenceState.sweepDurationSec.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        } else 0f

        // 1. Stasis Screen Scrim & Laser Sweep Darkening
        canvas.drawRect(boardRect, scrimPaint)
        if (isSweep) {
            val sweepY = boardRect.top + boardRect.height() * sweepProgress
            sweptRect.set(boardRect.left, boardRect.top, boardRect.right, sweepY)
            canvas.drawRect(sweptRect, sweptDarkenPaint)
        }

        // 2. Kinetic "TIME'S UP!" Banner (fades smoothly during laser sweep)
        val bannerAlpha = if (isSweep) ((1f - sweepProgress) * 255f).toInt().coerceIn(0, 255) else 255
        if (bannerAlpha > 4) {
            val t = (sequenceState.sequenceElapsedSec / sequenceState.freezeDurationSec.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
            val scale = if (isSweep) {
                1.0f + sweepProgress * 0.04f
            } else {
                when {
                    t < 0.25f -> (t / 0.25f) * 1.08f
                    t < 0.40f -> 1.08f - ((t - 0.25f) / 0.15f) * 0.08f
                    else -> 1.0f
                }
            }

            val cx = boardRect.centerX()
            val cy = boardRect.centerY()
            val bannerW = boardRect.width() * 0.88f
            val bannerH = 54.dpToPx()
            bannerRect.set(cx - bannerW / 2f, cy - bannerH / 2f, cx + bannerW / 2f, cy + bannerH / 2f)

            val saveCount = canvas.save()
            canvas.scale(scale, scale, cx, cy)

            glowPaint.alpha = bannerAlpha
            bannerBgPaint.alpha = (245 * (bannerAlpha / 255f)).toInt()
            bannerBorderPaint.alpha = bannerAlpha
            textPaint.alpha = bannerAlpha

            canvas.drawRoundRect(bannerRect, 10.dpToPx(), 10.dpToPx(), glowPaint)
            canvas.drawRoundRect(bannerRect, 10.dpToPx(), 10.dpToPx(), bannerBgPaint)
            canvas.drawRoundRect(bannerRect, 10.dpToPx(), 10.dpToPx(), bannerBorderPaint)

            textPaint.textSize = 22.dpToPx()
            textPaint.color = Color.argb(bannerAlpha, 255, 214, 0)
            textPaint.getFontMetrics(fontMetrics)
            val baseline = bannerRect.centerY() + (fontMetrics.descent - fontMetrics.ascent) / 2f - fontMetrics.descent
            canvas.drawText("TIME'S UP!", cx, baseline, textPaint)

            canvas.restoreToCount(saveCount)
        }

        // 3. Horizontal Board Deactivation Laser Sweep
        if (isSweep) {
            val sweepY = boardRect.top + boardRect.height() * sweepProgress
            canvas.drawLine(boardRect.left - 8.dpToPx(), sweepY, boardRect.right + 8.dpToPx(), sweepY, sweepLaserGlowPaint)
            canvas.drawLine(boardRect.left - 4.dpToPx(), sweepY, boardRect.right + 4.dpToPx(), sweepY, sweepLaserGoldPaint)
            canvas.drawLine(boardRect.left, sweepY, boardRect.right, sweepY, sweepLaserCorePaint)
        }
    }

    private fun Int.dpToPx(): Float = this * density
}
