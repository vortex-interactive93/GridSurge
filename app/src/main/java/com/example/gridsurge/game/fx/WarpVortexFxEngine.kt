package com.example.gridsurge.game.fx

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

class WarpVortexFxEngine(private val density: Float) {

    private class InwardParticle {
        var active = false
        var currentX = 0f
        var currentY = 0f
        var startX = 0f
        var startY = 0f
        var targetX = 0f
        var targetY = 0f
        var color = 0
        var durationMs = 680L
        var startTimeMs = 0L
    }

    private val maxParticles = 128
    private val particlePool = Array(maxParticles) { InwardParticle() }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun triggerWarpImplosion(
        targetX: Float,
        targetY: Float,
        sourceTiles: List<Triple<Float, Float, Int>>,
        now: Long = android.os.SystemClock.uptimeMillis()
    ) {
        if (sourceTiles.isEmpty()) return

        var poolIdx = 0
        sourceTiles.forEach { (sx, sy, color) ->
            while (poolIdx < maxParticles && particlePool[poolIdx].active) {
                poolIdx++
            }
            if (poolIdx < maxParticles) {
                val p = particlePool[poolIdx]
                p.active = true
                p.currentX = sx
                p.currentY = sy
                p.startX = sx
                p.startY = sy
                p.targetX = targetX
                p.targetY = targetY
                p.color = if (color != 0 && color != -1) color else Color.parseColor("#00E5FF")
                p.durationMs = 450L
                p.startTimeMs = now
            }
        }
    }

    fun hasActiveVortices(): Boolean {
        for (i in 0 until maxParticles) {
            if (particlePool[i].active) return true
        }
        return false
    }

    fun clearAll() {
        for (i in 0 until maxParticles) {
            particlePool[i].active = false
        }
    }

    fun render(canvas: Canvas, now: Long, cellSize: Float) {
        for (i in 0 until maxParticles) {
            val p = particlePool[i]
            if (!p.active) continue

            val elapsed = now - p.startTimeMs
            val progress = (elapsed.toFloat() / p.durationMs.toFloat()).coerceIn(0f, 1f)

            if (progress >= 1.0f) {
                p.active = false
                continue
            }

            val easeProgress = progress * progress
            p.currentX = p.startX + (p.targetX - p.startX) * easeProgress
            p.currentY = p.startY + (p.targetY - p.startY) * easeProgress

            particlePaint.color = p.color
            particlePaint.alpha = ((1f - progress) * 255).toInt().coerceIn(0, 255)
            val size = (cellSize * 0.45f) * (1f - progress * 0.5f)
            canvas.drawCircle(p.currentX, p.currentY, size / 2f, particlePaint)
        }
    }
}

