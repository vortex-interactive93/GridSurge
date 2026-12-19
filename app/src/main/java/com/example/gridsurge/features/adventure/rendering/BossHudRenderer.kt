package com.example.gridsurge.features.adventure.rendering

import android.graphics.*
import androidx.core.graphics.toColorInt
import com.example.gridsurge.features.adventure.model.BossBattleState
import com.example.gridsurge.features.adventure.model.BossPhase
import kotlin.math.sin

class BossHudRenderer(private val density: Float) {

    private val barBounds = RectF()
    private val fillBounds = RectF()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#CC080D1A".toColorInt()
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        textSize = 10f * density
        color = Color.WHITE
    }
    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.LEFT
        textSize = 9f * density
    }
    private val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pipPath = Path()

    fun renderBossHud(
        canvas: Canvas,
        anchorRect: RectF,
        bossState: BossBattleState,
        now: Long,
        sectorId: Int = 1
    ) {
        if (bossState.phase == BossPhase.DEFEATED) return

        val hudHeight = 22f * density
        // Moved into a dedicated row 12dp below the visor/combo area
        val hudTop = 12f * density 
        barBounds.set(anchorRect.left, hudTop, anchorRect.right, hudTop + hudHeight)

        // 1. Background Console Bar
        canvas.drawRoundRect(barBounds, 6f * density, 6f * density, bgPaint)

        // 2. Health / Shield Fill
        val hpRatio = (bossState.currentHp / bossState.maxHp.toFloat()).coerceIn(0f, 1f)
        val fillWidth = (barBounds.width() - (4f * density)) * hpRatio
        fillBounds.set(barBounds.left + (2f * density), barBounds.top + (2f * density), barBounds.left + (2f * density) + fillWidth, barBounds.bottom - (2f * density))

        if (bossState.phase == BossPhase.SHIELDED) {
            val pulse = (sin(now / 120.0) * 0.5 + 0.5).toFloat()
            val (accentHex, fillHex) = when (sectorId) {
                2 -> "#FFD600" to "#FF6D00"
                3 -> "#FF4081" to "#D500F9"
                4 -> "#00FF66" to "#00C853"
                5 -> "#EA80FC" to "#7C4DFF"
                else -> "#00E5FF" to "#00B0FF"
            }
            val accentColorInt = Color.parseColor(accentHex)
            val deadPipColorInt = (0x33 shl 24) or (accentColorInt and 0x00FFFFFF)
            borderPaint.color = accentColorInt
            fillPaint.color = Color.parseColor(fillHex)
            fillPaint.alpha = (160 + pulse * 95).toInt()
            statusPaint.color = accentColorInt

            canvas.drawRoundRect(fillBounds, 4f * density, 4f * density, fillPaint)
            canvas.drawRoundRect(barBounds, 6f * density, 6f * density, borderPaint)

            canvas.drawText("${bossState.bossName} // SHIELDED", barBounds.left + (8f * density), barBounds.centerY() + (3.5f * density), textPaint)
            
            val pylonIndices = bossState.initialPylonIndices.sorted().ifEmpty { listOf(9, 14, 49, 54) }
            val rightLabel = "PYLONS:"
            val pylonBlockWidth = statusPaint.measureText(rightLabel) + (4f * density) + ((pylonIndices.size - 1).coerceAtLeast(0) * 9f * density)
            val labelX = barBounds.right - pylonBlockWidth - (8f * density)
            statusPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(rightLabel, labelX, barBounds.centerY() + (3.5f * density), statusPaint)

            val pylonStartX = labelX + statusPaint.measureText(rightLabel) + (4f * density)

            pylonIndices.forEachIndexed { i, idx ->
                val isAlive = idx in bossState.shieldPylonIndices
                val pipX = pylonStartX + (i * 9f * density)
                val pipY = barBounds.centerY()

                pipPath.reset()
                pipPath.moveTo(pipX, pipY - 3.5f * density)
                pipPath.lineTo(pipX + 3.5f * density, pipY)
                pipPath.lineTo(pipX, pipY + 3.5f * density)
                pipPath.lineTo(pipX - 3.5f * density, pipY)
                pipPath.close()

                pipPaint.color = if (isAlive) accentColorInt else deadPipColorInt
                pipPaint.style = Paint.Style.FILL
                canvas.drawPath(pipPath, pipPaint)

                if (isAlive) {
                    pipPaint.color = Color.WHITE
                    pipPaint.style = Paint.Style.STROKE
                    pipPaint.strokeWidth = 1f * density
                    canvas.drawPath(pipPath, pipPaint)
                }
            }
        } else {
            // Overdrive Vulnerable (Molten Gold / Crimson)
            val pulse = (sin(now / 70.0) * 0.5 + 0.5).toFloat()
            borderPaint.color = Color.parseColor("#FFD600")
            fillPaint.color = Color.parseColor("#FF0055")
            fillPaint.alpha = (180 + pulse * 75).toInt()
            statusPaint.color = Color.parseColor("#FF0055") // Flashing Crimson

            canvas.drawRoundRect(fillBounds, 4f * density, 4f * density, fillPaint)
            canvas.drawRoundRect(barBounds, 6f * density, 6f * density, borderPaint)

            canvas.drawText("CORE VULNERABLE // STRIKE CENTER", barBounds.left + (8f * density), barBounds.centerY() + (3.5f * density), textPaint)
            val totalHits = bossState.phase2MaxHits.coerceAtLeast(1)
            val hitsRemaining = if (bossState.currentHp <= 0) 0 else ((bossState.currentHp * totalHits + 19) / 20).coerceIn(1, totalHits)
            val hitsLanded = (totalHits - hitsRemaining).coerceIn(0, totalHits)
            statusPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("BOSS INTEGRITY: [ $hitsLanded / $totalHits HITS ]", barBounds.right - (8f * density), barBounds.centerY() + (3.5f * density), statusPaint)
        }
    }
}
