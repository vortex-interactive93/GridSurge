package com.example.gridsurge.game.fx

import android.graphics.*
import com.example.gridsurge.core.ClearedCell
import com.example.gridsurge.game.juice.DangerLevel
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float, // 1.0 down to 0.0
    val color: Int,
    val size: Float
)


data class LandingPulseEntity(
    var x: Float = 0f,
    var y: Float = 0f,
    var radius: Float = 0f,
    var maxRadius: Float = 0f,
    var life: Float = 0f,
    var color: Int = Color.CYAN,
    var isActive: Boolean = false
)

data class CorruptionPulseEntity(
    var startX: Float = 0f,
    var startY: Float = 0f,
    var targetX: Float = 0f,
    var targetY: Float = 0f,
    var progress: Float = 0f,
    var isActive: Boolean = false
)

class JuiceFxEngine(private val density: Float) {

    private val particles = mutableListOf<Particle>()

    // 1-Frame Laser Impact Flash Matrix (Index 0..63 -> Alpha 0..255)
    private val cellFlashAlphas = IntArray(64) { 0 }

    private val landingPulses = Array(12) { LandingPulseEntity() }
    private val shockwavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val pulsePool = Array(6) { CorruptionPulseEntity() }
    private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#00FF66") // Neon Glitch Emerald
    }

    // Pre-allocated Paints
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val criticalVignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        color = Color.parseColor("#FF0055")
    }
    private val warningVignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = Color.parseColor("#FFD600")
    }
    private val cornerBracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.SQUARE
    }
    private val cornerBracketPath = Path()

    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var glitchIntensity: Float = 0f
    private var glitchDuration: Float = 0.22f // ~220ms quick burst
    private var glitchTimeRemaining: Float = 0f

    // Reusable paints for zero-allocation rendering per frame
    private val redSlicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#80FF0055") // Neon Crimson with 50% alpha
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }

    private val cyanSlicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8000E5FF") // Neon Cyan with 50% alpha
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }

    private val sliceRect = RectF()

    // --- Wall-Clock Neon Fracture Flash (active during hit-stop micro-freeze) ---
    private var fractureStartTimeMs: Long = 0L
    private var fractureEndTimeMs: Long = 0L
    private var fractureColor: Int = 0xFF00E5FF.toInt()
    private val fractureRays = FloatArray(8 * 3 * 4)
    private val fractureGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 5.5f * density
        maskFilter = BlurMaskFilter(4.5f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val fractureCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 2.0f * density
        color = Color.WHITE
    }
    private val fractureFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.0f * density
    }

    // --- Domino Ripple Dissolve Pool (Zero GC Allocation) ---
    private class RippleDissolveCell {
        var isActive: Boolean = false
        var row: Int = 0
        var col: Int = 0
        var color: Int = Color.CYAN
        var delaySec: Float = 0f
        var elapsedSec: Float = 0f
        var durationSec: Float = 0.16f
        var dirX: Float = 0f
        var dirY: Float = -1f
        var hasSpawnedBurst: Boolean = false
    }

    private val rippleCells = Array(64) { RippleDissolveCell() }
    private val rippleBoardRect = RectF()
    private var rippleCellSize: Float = 0f
    private var rippleCellSpacing: Float = 0f
    private val rippleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rippleRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        color = Color.WHITE
    }
    private val rippleRect = RectF()

    // --- Elastic Neighbor Recoil Springs (Index 0..63, dt-normalized) ---
    private val recoilOffsetX = FloatArray(64)
    private val recoilOffsetY = FloatArray(64)
    private val recoilVelX = FloatArray(64)
    private val recoilVelY = FloatArray(64)

    /**
     * Call this when a Catalyst node is detonated.
     */
    fun triggerCatalystGlitchFlash(intensity: Float = 1.0f) {
        this.glitchIntensity = intensity
        this.glitchTimeRemaining = glitchDuration
    }

    fun clearAll() {
        synchronized(particles) {
            particles.clear()
        }
        cellFlashAlphas.fill(0)
        glitchTimeRemaining = 0f
        fractureStartTimeMs = 0L
        fractureEndTimeMs = 0L
        for (i in pulsePool.indices) pulsePool[i].isActive = false
        for (i in landingPulses.indices) landingPulses[i].isActive = false
        for (i in rippleCells.indices) rippleCells[i].isActive = false
        recoilOffsetX.fill(0f)
        recoilOffsetY.fill(0f)
        recoilVelX.fill(0f)
        recoilVelY.fill(0f)
    }

    fun triggerNeonFractureFlash(
        originX: Float,
        originY: Float,
        boardRect: RectF,
        color: Int,
        nowMs: Long,
        durationMs: Long = 160L
    ) {
        fractureColor = color
        fractureStartTimeMs = nowMs
        fractureEndTimeMs = nowMs + durationMs.coerceAtLeast(1L)

        val ox = if (boardRect.width() > 0f) originX.coerceIn(boardRect.left, boardRect.right) else originX
        val oy = if (boardRect.height() > 0f) originY.coerceIn(boardRect.top, boardRect.bottom) else originY
        val baseLen = max(boardRect.width(), boardRect.height()).coerceAtLeast(120f * density)

        for (rayIdx in 0 until 8) {
            val angle = (rayIdx * (Math.PI / 4.0)).toFloat() + (Random.nextFloat() - 0.5f) * 0.28f
            val dirX = cos(angle)
            val dirY = sin(angle)
            val perpX = -dirY
            val perpY = dirX
            val totalLen = baseLen * (0.45f + Random.nextFloat() * 0.28f)

            var curX = ox
            var curY = oy
            for (seg in 0 until 3) {
                val frac = (seg + 1) / 3f
                val jitter = if (seg < 2) (Random.nextFloat() - 0.5f) * 24f * density else (Random.nextFloat() - 0.5f) * 10f * density
                val nextX = ox + dirX * (totalLen * frac) + perpX * jitter
                val nextY = oy + dirY * (totalLen * frac) + perpY * jitter
                val base = (rayIdx * 3 + seg) * 4
                fractureRays[base] = curX
                fractureRays[base + 1] = curY
                fractureRays[base + 2] = nextX
                fractureRays[base + 3] = nextY
                curX = nextX
                curY = nextY
            }
        }
    }

    fun triggerDominoRippleClear(
        clearedCells: List<ClearedCell>,
        originCol: Float,
        originRow: Float,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float
    ) {
        rippleBoardRect.set(boardRect)
        rippleCellSize = cellSize
        rippleCellSpacing = cellSpacing

        for (i in clearedCells.indices) {
            val cell = clearedCells[i]
            if (cell.y !in 0..7 || cell.x !in 0..7) continue
            val idx = cell.y * 8 + cell.x
            val dx = cell.x - originCol
            val dy = cell.y - originRow
            val dist = hypot(dx, dy)
            val entity = rippleCells[idx]
            entity.isActive = true
            entity.row = cell.y
            entity.col = cell.x
            entity.color = if (cell.color != 0) cell.color else 0xFF00E5FF.toInt()
            entity.delaySec = dist * 0.017f
            entity.elapsedSec = 0f
            entity.durationSec = 0.16f
            if (dist > 0.01f) {
                entity.dirX = dx / dist
                entity.dirY = dy / dist
            } else {
                entity.dirX = 0f
                entity.dirY = -1f
            }
            entity.hasSpawnedBurst = false
        }
    }

    fun triggerElasticNeighborRecoil(rowsMask: Int, colsMask: Int, grid: IntArray) {
        if (rowsMask == 0 && colsMask == 0) return
        val impulse = 76f * density
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val idx = r * 8 + c
                if (grid[idx] == 0) continue

                var pushX = 0f
                var pushY = 0f
                if (r > 0 && ((rowsMask and (1 shl (r - 1))) != 0)) pushY += 1f
                if (r < 7 && ((rowsMask and (1 shl (r + 1))) != 0)) pushY -= 1f
                if (c > 0 && ((colsMask and (1 shl (c - 1))) != 0)) pushX += 1f
                if (c < 7 && ((colsMask and (1 shl (c + 1))) != 0)) pushX -= 1f

                val mag = hypot(pushX, pushY)
                if (mag > 0f) {
                    recoilVelX[idx] += (pushX / mag) * impulse
                    recoilVelY[idx] += (pushY / mag) * impulse
                }
            }
        }
    }

    fun getRecoilOffsetX(index: Int): Float = if (index in 0..63) recoilOffsetX[index] else 0f
    fun getRecoilOffsetY(index: Int): Float = if (index in 0..63) recoilOffsetY[index] else 0f

    fun isGlitchActive(): Boolean = glitchTimeRemaining > 0f

    /**
     * Spawns an expanding neon shockwave pulse when a piece lands.
     */
    fun spawnLandingShockwave(x: Float, y: Float, color: Int) {
        val pulse = landingPulses.firstOrNull { !it.isActive } ?: landingPulses[0]
        pulse.apply {
            this.x = x
            this.y = y
            this.radius = 4f * density
            this.maxRadius = 26f * density
            this.life = 1f
            this.color = color
            this.isActive = true
        }
        spawnBurstParticles(x, y, color, count = 3)
    }

    fun triggerLineImpactFlash(rowsMask: Int, colsMask: Int) {
        for (r in 0 until 8) {
            if ((rowsMask and (1 shl r)) != 0) {
                for (c in 0 until 8) cellFlashAlphas[r * 8 + c] = 255
            }
        }
        for (c in 0 until 8) {
            if ((colsMask and (1 shl c)) != 0) {
                for (r in 0 until 8) cellFlashAlphas[r * 8 + c] = 255
            }
        }
    }

    fun spawnBurstParticles(x: Float, y: Float, color: Int, count: Int = 12) {
        synchronized(particles) {
            if (particles.size >= 220) return
            repeat(count) {
                val angle = Random.nextFloat() * Math.PI * 2
                val speed = (1.5f + Random.nextFloat() * 3.5f) * density
                particles.add(
                    Particle(
                        x = x,
                        y = y,
                        vx = cos(angle).toFloat() * speed,
                        vy = sin(angle).toFloat() * speed,
                        life = 1f,
                        color = color,
                        size = (1.5f + Random.nextFloat() * 2.5f) * density
                    )
                )
            }
        }
    }

    fun spawnDirectionalSparkBurst(
        x: Float,
        y: Float,
        dirX: Float,
        dirY: Float,
        color: Int,
        count: Int = 5
    ) {
        val baseAngle = atan2(dirY, dirX)
        synchronized(particles) {
            if (particles.size >= 220) return
            repeat(count) {
                val angle = baseAngle + (Random.nextFloat() - 0.5f) * 0.96f
                val speed = (2.2f + Random.nextFloat() * 3.0f) * density
                particles.add(
                    Particle(
                        x = x,
                        y = y,
                        vx = cos(angle) * speed,
                        vy = sin(angle) * speed,
                        life = 1f,
                        color = color,
                        size = (1.6f + Random.nextFloat() * 2.2f) * density
                    )
                )
            }
        }
    }


    fun spawnCorruptionSpread(startX: Float, startY: Float, targetX: Float, targetY: Float) {
        val entity = pulsePool.firstOrNull { !it.isActive } ?: pulsePool[0]
        entity.apply {
            this.startX = startX
            this.startY = startY
            this.targetX = targetX
            this.targetY = targetY
            this.progress = 0f
            this.isActive = true
        }
    }

    fun updateFrame(dtSec: Float): Boolean {
        var active = false
        val frameScale = (dtSec * 60f).coerceIn(0f, 3f)

        // Update particles using backward indexed loop (zero Iterator/ArrayList allocations)
        synchronized(particles) {
            for (i in particles.lastIndex downTo 0) {
                val p = particles[i]
                p.x += p.vx * frameScale
                p.y += p.vy * frameScale
                p.life -= dtSec * 1.8f
                if (p.life <= 0f) {
                    particles.removeAt(i)
                } else {
                    active = true
                }
            }
        }

        val decayAmount = (dtSec * 3000f).toInt().coerceAtLeast(1)
        for (i in 0..63) {
            if (cellFlashAlphas[i] > 0) {
                cellFlashAlphas[i] = (cellFlashAlphas[i] - decayAmount).coerceAtLeast(0)
                if (cellFlashAlphas[i] > 0) active = true
            }
        }

        // Update landing pulses without overshoot or .filter allocations
        val pulseLerp = (1f - exp(-14f * dtSec)).coerceIn(0f, 1f)
        for (i in landingPulses.indices) {
            val pulse = landingPulses[i]
            if (!pulse.isActive) continue
            pulse.radius += (pulse.maxRadius - pulse.radius) * pulseLerp
            pulse.life -= dtSec * 3.8f
            if (pulse.life <= 0f) {
                pulse.isActive = false
            } else {
                active = true
            }
        }

        // Update corruption pulses without .filter allocations
        for (i in pulsePool.indices) {
            val pulse = pulsePool[i]
            if (!pulse.isActive) continue
            pulse.progress += dtSec * 3.5f
            if (pulse.progress >= 1f) {
                pulse.isActive = false
            } else {
                active = true
            }
        }

        if (glitchTimeRemaining > 0f) {
            glitchTimeRemaining -= dtSec
            if (glitchTimeRemaining > 0f) active = true
        }

        // Update Domino Ripple Dissolve Cells (zero allocation)
        val stride = rippleCellSize + rippleCellSpacing
        for (i in 0 until 64) {
            val cell = rippleCells[i]
            if (!cell.isActive) continue

            if (cell.delaySec > 0f) {
                cell.delaySec -= dtSec
                if (cell.delaySec <= 0f) {
                    cell.elapsedSec = (-cell.delaySec).coerceAtLeast(0f)
                    cell.delaySec = 0f
                }
                active = true
            } else {
                cell.elapsedSec += dtSec
                active = true
            }

            if (cell.delaySec <= 0f && !cell.hasSpawnedBurst) {
                cell.hasSpawnedBurst = true
                cellFlashAlphas[i] = 255
                if (rippleCellSize > 0f && rippleBoardRect.width() > 0f) {
                    val cx = rippleBoardRect.left + rippleCellSpacing + cell.col * stride + rippleCellSize * 0.5f
                    val cy = rippleBoardRect.top + rippleCellSpacing + cell.row * stride + rippleCellSize * 0.5f
                    spawnDirectionalSparkBurst(cx, cy, cell.dirX, cell.dirY, cell.color, count = 5)
                }
            }

            if (cell.delaySec <= 0f && cell.elapsedSec >= cell.durationSec) {
                cell.isActive = false
            }
        }

        // Update Elastic Neighbor Block Recoil Springs (sub-stepped for 60Hz/120Hz parity)
        val stiffness = 320f
        val damping = 18f
        val maxRecoil = 3.2f * density
        val steps = if (dtSec > 0.02f) 2 else 1
        val subDt = dtSec / steps
        repeat(steps) {
            for (i in 0 until 64) {
                val ox = recoilOffsetX[i]
                val oy = recoilOffsetY[i]
                val vx = recoilVelX[i]
                val vy = recoilVelY[i]
                if (ox == 0f && oy == 0f && vx == 0f && vy == 0f) continue

                val ax = -stiffness * ox - damping * vx
                val ay = -stiffness * oy - damping * vy
                val nextVx = vx + ax * subDt
                val nextVy = vy + ay * subDt
                val nextOx = (ox + nextVx * subDt).coerceIn(-maxRecoil, maxRecoil)
                val nextOy = (oy + nextVy * subDt).coerceIn(-maxRecoil, maxRecoil)

                if (kotlin.math.abs(nextOx) < 0.05f &&
                    kotlin.math.abs(nextOy) < 0.05f &&
                    kotlin.math.abs(nextVx) < 0.5f &&
                    kotlin.math.abs(nextVy) < 0.5f
                ) {
                    recoilOffsetX[i] = 0f
                    recoilOffsetY[i] = 0f
                    recoilVelX[i] = 0f
                    recoilVelY[i] = 0f
                } else {
                    recoilOffsetX[i] = nextOx
                    recoilOffsetY[i] = nextOy
                    recoilVelX[i] = nextVx
                    recoilVelY[i] = nextVy
                    active = true
                }
            }
        }

        return active
    }

    fun renderDominoDissolveCells(canvas: Canvas, boardRect: RectF, cellSize: Float, cellSpacing: Float) {
        val stride = cellSize + cellSpacing
        val halfCell = cellSize * 0.5f
        val radius = 6f * density
        val maxPush = 2.5f * density

        for (i in 0 until 64) {
            val cell = rippleCells[i]
            if (!cell.isActive) continue

            val cx = boardRect.left + cellSpacing + cell.col * stride + halfCell
            val cy = boardRect.top + cellSpacing + cell.row * stride + halfCell

            if (cell.delaySec > 0f) {
                rippleRect.set(cx - halfCell, cy - halfCell, cx + halfCell, cy + halfCell)
                rippleFillPaint.color = cell.color
                rippleFillPaint.alpha = 225
                canvas.drawRoundRect(rippleRect, radius, radius, rippleFillPaint)

                rippleRimPaint.alpha = 200
                canvas.drawRoundRect(rippleRect, radius, radius, rippleRimPaint)
            } else {
                val t = (cell.elapsedSec / cell.durationSec.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val scale = (1.12f * (1f - t)).coerceAtLeast(0f)
                if (scale <= 0.02f) continue

                val drawHalf = halfCell * scale
                val drawX = cx + cell.dirX * maxPush * t
                val drawY = cy + cell.dirY * maxPush * t
                rippleRect.set(drawX - drawHalf, drawY - drawHalf, drawX + drawHalf, drawY + drawHalf)

                val alpha = ((1f - t) * 240).toInt().coerceIn(0, 255)
                rippleFillPaint.color = if (t < 0.35f) Color.WHITE else cell.color
                rippleFillPaint.alpha = alpha
                canvas.drawRoundRect(rippleRect, radius * scale, radius * scale, rippleFillPaint)

                rippleRimPaint.alpha = (alpha * 0.85f).toInt()
                canvas.drawRoundRect(rippleRect, radius * scale, radius * scale, rippleRimPaint)
            }
        }
    }

    fun renderNeonFractureFlash(
        canvas: Canvas,
        boardRect: RectF,
        wallClockNowMs: Long,
        isReducedFlash: Boolean
    ) {
        if (fractureEndTimeMs <= fractureStartTimeMs || wallClockNowMs >= fractureEndTimeMs) return
        val duration = (fractureEndTimeMs - fractureStartTimeMs).coerceAtLeast(1L)
        val progress = ((wallClockNowMs - fractureStartTimeMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val intensity = (1f - progress) * (if (isReducedFlash) 0.45f else 1.0f)
        if (intensity <= 0.01f) return

        canvas.save()
        canvas.clipRect(boardRect)

        fractureGlowPaint.color = fractureColor
        fractureGlowPaint.alpha = (210f * intensity).toInt().coerceIn(0, 255)
        canvas.drawLines(fractureRays, fractureGlowPaint)

        fractureCorePaint.alpha = (255f * intensity).toInt().coerceIn(0, 255)
        canvas.drawLines(fractureRays, fractureCorePaint)

        fractureFramePaint.color = fractureColor
        fractureFramePaint.alpha = (180f * intensity).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(boardRect, 12f * density, 12f * density, fractureFramePaint)

        canvas.restore()
    }

    fun renderParticles(canvas: Canvas) {
        // Render Landing Shockwaves
        for (i in landingPulses.indices) {
            val pulse = landingPulses[i]
            if (!pulse.isActive) continue
            shockwavePaint.color = pulse.color
            shockwavePaint.alpha = (pulse.life.coerceIn(0f, 1f) * 220).toInt()
            shockwavePaint.strokeWidth = (3.5f * pulse.life).coerceAtLeast(1f) * density
            canvas.drawCircle(pulse.x, pulse.y, pulse.radius, shockwavePaint)
        }

        synchronized(particles) {
            for (i in particles.indices) {
                val p = particles[i]
                particlePaint.color = p.color
                particlePaint.alpha = (p.life.coerceIn(0f, 1f) * 255).toInt()
                canvas.drawCircle(p.x, p.y, p.size * p.life, particlePaint)
            }
        }
    }

    fun renderCorruptionPulses(canvas: Canvas) {
        for (i in pulsePool.indices) {
            val pulse = pulsePool[i]
            if (!pulse.isActive) continue
            val curX = pulse.startX + (pulse.targetX - pulse.startX) * pulse.progress
            val curY = pulse.startY + (pulse.targetY - pulse.startY) * pulse.progress

            pulsePaint.alpha = ((1f - pulse.progress) * 255).toInt()
            pulsePaint.strokeWidth = (6f - pulse.progress * 4f) * density

            // Draw tendril connecting the cells
            canvas.drawLine(pulse.startX, pulse.startY, curX, curY, pulsePaint)
            // Expanding impact ring at target cell
            canvas.drawCircle(curX, curY, pulse.progress * 24f * density, pulsePaint)
        }
    }

    /**
     * Updates and renders chromatic horizontal slice tears and digital glitch bars.
     */
    fun renderGlitchOverlay(canvas: Canvas, width: Float, height: Float) {
        if (glitchTimeRemaining <= 0f) return

        val progress = (glitchTimeRemaining / glitchDuration).coerceIn(0f, 1f)
        val currentAlpha = (progress * 255 * glitchIntensity).toInt()

        // Full-screen flash removed for photosensitivity & seizure safety.
        // Digital slices and chromatic tear bars remain active.

        // 2. Horizontal Digital Slices / Chromatic Tear Bars
        redSlicePaint.alpha = currentAlpha
        cyanSlicePaint.alpha = currentAlpha

        val sliceCount = 5
        val maxOffset = 18f * density * progress

        repeat(sliceCount) {
            val sliceH = Random.nextFloat() * (22f * density) + (8f * density)
            val sliceY = Random.nextFloat() * (height - sliceH)
            val shiftX = (Random.nextFloat() * 2f - 1f) * maxOffset

            // Red channel shift (Left)
            sliceRect.set(0f + shiftX, sliceY, width + shiftX, sliceY + sliceH)
            canvas.drawRect(sliceRect, redSlicePaint)

            // Cyan channel shift (Right)
            sliceRect.set(0f - shiftX, sliceY + (2f * density), width - shiftX, sliceY + sliceH + (2f * density))
            canvas.drawRect(sliceRect, cyanSlicePaint)
        }

        // 3. High-frequency digital scanline flicker
        if (Random.nextBoolean()) {
            val lineY = Random.nextFloat() * height
            sliceRect.set(0f, lineY, width, lineY + (1.5f * density))
            canvas.drawRect(sliceRect, redSlicePaint)
        }
    }

    fun renderCellFlash(canvas: Canvas, rect: RectF, index: Int) {
        val alpha = cellFlashAlphas[index]
        if (alpha > 0) {
            flashPaint.alpha = alpha
            canvas.drawRoundRect(rect, 6f * density, 6f * density, flashPaint)
        }
    }

    fun renderDangerTension(canvas: Canvas, gridBounds: RectF, dangerLevel: DangerLevel, now: Long) {
        when (dangerLevel) {
            DangerLevel.CRITICAL -> {
                val pulse = (sin(now / 55.0) * 0.5 + 0.5).toFloat()
                criticalVignettePaint.alpha = (120 + (pulse * 135)).toInt()
                canvas.drawRoundRect(gridBounds, 16f * density, 16f * density, criticalVignettePaint)
                renderCornerReticles(canvas, gridBounds, Color.parseColor("#FF0055"), pulse)
            }
            DangerLevel.WARNING -> {
                val pulse = (sin(now / 140.0) * 0.5 + 0.5).toFloat()
                warningVignettePaint.alpha = (75 + (pulse * 95)).toInt()
                canvas.drawRoundRect(gridBounds, 16f * density, 16f * density, warningVignettePaint)
                renderCornerReticles(canvas, gridBounds, Color.parseColor("#FFD600"), pulse)
            }
            DangerLevel.SAFE -> {}
        }
    }

    private fun renderCornerReticles(canvas: Canvas, bounds: RectF, color: Int, pulse: Float) {
        cornerBracketPaint.color = color
        cornerBracketPaint.alpha = (160 + (pulse * 95)).toInt()
        val len = 14f * density
        val pad = 4f * density

        cornerBracketPath.reset()
        cornerBracketPath.moveTo(bounds.left - pad, bounds.top - pad + len)
        cornerBracketPath.lineTo(bounds.left - pad, bounds.top - pad)
        cornerBracketPath.lineTo(bounds.left - pad + len, bounds.top - pad)
        canvas.drawPath(cornerBracketPath, cornerBracketPaint)

        cornerBracketPath.reset()
        cornerBracketPath.moveTo(bounds.right + pad - len, bounds.top - pad)
        cornerBracketPath.lineTo(bounds.right + pad, bounds.top - pad)
        cornerBracketPath.lineTo(bounds.right + pad, bounds.top - pad + len)
        canvas.drawPath(cornerBracketPath, cornerBracketPaint)

        cornerBracketPath.reset()
        cornerBracketPath.moveTo(bounds.right + pad, bounds.bottom + pad - len)
        cornerBracketPath.lineTo(bounds.right + pad, bounds.bottom + pad)
        cornerBracketPath.lineTo(bounds.right + pad - len, bounds.bottom + pad)
        canvas.drawPath(cornerBracketPath, cornerBracketPaint)

        cornerBracketPath.reset()
        cornerBracketPath.moveTo(bounds.left - pad + len, bounds.bottom + pad)
        cornerBracketPath.lineTo(bounds.left - pad, bounds.bottom + pad)
        cornerBracketPath.lineTo(bounds.left - pad, bounds.bottom + pad - len)
        canvas.drawPath(cornerBracketPath, cornerBracketPaint)
    }
}
