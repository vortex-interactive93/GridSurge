package com.example.gridsurge.game.fx

import android.graphics.Color
import android.graphics.RectF
import com.example.gridsurge.core.ClearResult
import com.example.gridsurge.game.render.FloatingScoreManager
import com.example.gridsurge.game.particle.CyberParticleSystem

class JuiceCoordinator(
    private val density: Float,
    private val vfxPool: VfxPoolManager,
    private val juiceFx: JuiceFxEngine,
    private val spriteVfxEngine: OneShotSpriteVfxEngine,
    private val particleSystem: CyberParticleSystem,
    private val scorePopupManager: FloatingScoreManager,
    private val warpVortexFx: WarpVortexFxEngine,
    private val agslVfxEngine: AgslVectorVfxEngine
) {
    var boardRect = RectF()
    var cellSize = 0f
    var cellSpacing = 0f
    private var clearVariationCounter = 0
    private var blastVariationCounter = 0

    // Callback to trigger shake in the View
    var onTriggerShake: ((Float) -> Unit)? = null

    private fun getCellCenterX(col: Int): Float {
        return boardRect.left + cellSpacing + col * (cellSize + cellSpacing) + cellSize / 2f
    }

    private fun getCellCenterY(row: Int): Float {
        return boardRect.top + cellSpacing + row * (cellSize + cellSpacing) + cellSize / 2f
    }

    private val tempSnapRect = RectF()

    fun onPiecePlaced(placedCoords: List<Pair<Int, Int>>, color: Int) {
        if (placedCoords.isEmpty()) return
        var sumX = 0f
        var sumY = 0f
        placedCoords.forEach { (col, row) ->
            val cx = getCellCenterX(col)
            val cy = getCellCenterY(row)
            sumX += cx
            sumY += cy
            juiceFx.spawnLandingShockwave(cx, cy, color)
            if (cellSize > 0f) {
                val half = cellSize * 0.5f
                tempSnapRect.set(cx - half, cy - half, cx + half, cy + half)
                agslVfxEngine.spawnCornerLockSnap(tempSnapRect, color)
            }
        }
        agslVfxEngine.spawnBoardRipple(
            cx = sumX / placedCoords.size,
            cy = sumY / placedCoords.size,
            boardRect = boardRect,
            color = color,
            intensity = 0.85f,
            durationSec = 0.42f
        )
    }

    fun onLinesCleared(
        result: ClearResult,
        comboStreak: Int,
        now: Long,
        placedCoords: List<Pair<Int, Int>> = emptyList(),
        postClearGrid: IntArray? = null,
        activeThemeKey: String = "glass"
    ) {
        val profile = agslVfxEngine.resolveProfile(
            themeKey = activeThemeKey,
            totalLines = result.totalLines,
            comboStreak = comboStreak,
            variationSeed = clearVariationCounter++
        )
        val beamIntensity = (0.95f + result.totalLines * 0.22f + comboStreak * 0.04f).coerceAtMost(2.2f)

        if (result.totalLines >= 3) {
            agslVfxEngine.spawnRadialBlast(
                cx = boardRect.centerX(),
                cy = boardRect.centerY(),
                maxRadius = boardRect.width() * 0.58f,
                colorA = profile.colorA,
                colorB = profile.colorB,
                style = profile.blastStyle,
                intensity = beamIntensity,
                isCrossIntersection = false,
                durationSec = 0.48f
            )
        }

        val rowsMask = result.clearedRows.fold(0) { mask, r -> mask or (1 shl r) }
        val colsMask = result.clearedCols.fold(0) { mask, c -> mask or (1 shl c) }

        if (result.clearedCells.isNotEmpty()) {
            var originCol = 3.5f
            var originRow = 3.5f
            if (placedCoords.isNotEmpty()) {
                var sumCol = 0f
                var sumRow = 0f
                for (i in placedCoords.indices) {
                    val coord = placedCoords[i]
                    sumCol += coord.first
                    sumRow += coord.second
                }
                originCol = sumCol / placedCoords.size
                originRow = sumRow / placedCoords.size
            }
            juiceFx.triggerDominoRippleClear(
                clearedCells = result.clearedCells,
                originCol = originCol,
                originRow = originRow,
                boardRect = boardRect,
                cellSize = cellSize,
                cellSpacing = cellSpacing
            )
        } else {
            juiceFx.triggerLineImpactFlash(rowsMask, colsMask)
            result.clearedRows.forEach { r ->
                val cy = getCellCenterY(r)
                for (c in 0 until 8) {
                    val cx = getCellCenterX(c)
                    spawnBurstParticles(cx, cy, Color.parseColor("#00E5FF"), count = 3)
                }
            }
            result.clearedCols.forEach { c ->
                val cx = getCellCenterX(c)
                for (r in 0 until 8) {
                    val cy = getCellCenterY(r)
                    spawnBurstParticles(cx, cy, Color.parseColor("#EA80FC"), count = 3)
                }
            }
        }

        if (postClearGrid != null) {
            juiceFx.triggerElasticNeighborRecoil(rowsMask, colsMask, postClearGrid)
        }

        val beamBandScale = 1.45f + (result.totalLines - 1).coerceIn(0, 3) * 0.18f
        val colStyle = if (result.clearedRows.isNotEmpty() && result.clearedCols.isNotEmpty()) {
            // Pair orthogonal axis with a complementary shader style on cross clears
            val allStyles = LineClearVfxStyle.entries
            allStyles[(profile.lineStyle.ordinal + 1) % allStyles.size]
        } else {
            profile.lineStyle
        }

        result.clearedRows.forEach { r ->
            val yCenter = getCellCenterY(r)
            val h = cellSize * beamBandScale
            val rect = RectF(boardRect.left - 8f * density, yCenter - h / 2f, boardRect.right + 8f * density, yCenter + h / 2f)
            agslVfxEngine.spawnLineBeam(
                isHorizontal = true,
                bounds = rect,
                colorA = profile.colorA,
                colorB = profile.colorB,
                style = profile.lineStyle,
                intensity = beamIntensity,
                durationSec = 0.36f + result.totalLines * 0.03f
            )
            for (c in 0 until 8) {
                val shardColor = if ((c + r) % 2 == 0) profile.colorA else profile.colorB
                agslVfxEngine.spawnCellShards(
                    cx = getCellCenterX(c),
                    cy = yCenter,
                    cellSize = cellSize,
                    color = shardColor,
                    dirX = if (c < 4) -1f else 1f,
                    dirY = 0f,
                    count = 2
                )
            }
        }

        result.clearedCols.forEach { c ->
            val xCenter = getCellCenterX(c)
            val w = cellSize * beamBandScale
            val topBound = maxOf(boardRect.top - 8f * density, 85f * density)
            val rect = RectF(xCenter - w / 2f, topBound, xCenter + w / 2f, boardRect.bottom + 8f * density)
            agslVfxEngine.spawnLineBeam(
                isHorizontal = false,
                bounds = rect,
                colorA = profile.colorB,
                colorB = profile.colorA,
                style = colStyle,
                intensity = beamIntensity,
                durationSec = 0.36f + result.totalLines * 0.03f
            )
            for (r in 0 until 8) {
                val shardColor = if ((c + r) % 2 == 0) profile.colorB else profile.colorA
                agslVfxEngine.spawnCellShards(
                    cx = xCenter,
                    cy = getCellCenterY(r),
                    cellSize = cellSize,
                    color = shardColor,
                    dirX = 0f,
                    dirY = if (r < 4) -1f else 1f,
                    count = 2
                )
            }
        }

        if (result.clearedRows.isNotEmpty() && result.clearedCols.isNotEmpty()) {
            val blastRadius = cellSize * (2.05f + (result.totalLines - 2).coerceIn(0, 3) * 0.25f)
            result.clearedRows.forEach { r ->
                result.clearedCols.forEach { c ->
                    val cx = getCellCenterX(c)
                    val cy = getCellCenterY(r)
                    agslVfxEngine.spawnRadialBlast(
                        cx = cx,
                        cy = cy,
                        maxRadius = blastRadius,
                        colorA = profile.colorA,
                        colorB = profile.colorB,
                        style = profile.blastStyle,
                        intensity = beamIntensity,
                        isCrossIntersection = true,
                        durationSec = 0.44f
                    )
                    agslVfxEngine.spawnCellShards(cx, cy, cellSize, profile.colorA, count = 8)
                }
            }
        }

        // Compute dynamic centroid from cleared lines to avoid static middle stacking
        val targetX: Float
        val targetY: Float

        if (result.clearedCols.isNotEmpty() && result.clearedRows.isNotEmpty()) {
            targetX = getCellCenterX(result.clearedCols.first())
            targetY = getCellCenterY(result.clearedRows.first())
        } else if (result.clearedRows.isNotEmpty()) {
            targetX = boardRect.centerX()
            targetY = getCellCenterY(result.clearedRows.first())
        } else if (result.clearedCols.isNotEmpty()) {
            targetX = getCellCenterX(result.clearedCols.first())
            targetY = boardRect.centerY()
        } else {
            targetX = boardRect.centerX()
            targetY = boardRect.centerY()
        }

        // Spawn high-readability tiered points popup + floor shockwave ripple
        agslVfxEngine.spawnBoardRipple(
            cx = targetX,
            cy = targetY,
            boardRect = boardRect,
            color = profile.colorA,
            intensity = (1.0f + result.totalLines * 0.25f).coerceAtMost(2.0f),
            durationSec = 0.58f
        )
        scorePopupManager.spawnScore(
            originX = targetX,
            originY = targetY,
            points = result.pointsEarned.toLong(),
            isCombo = comboStreak > 1,
            streakCount = comboStreak,
            linesCleared = result.totalLines,
            now = now
        )
    }

    fun spawnLaserVfx(rowsMask: Int, colsMask: Int, color: Int) {
        val laserGlow = color
        val laserCore = Color.WHITE
        val accent = Color.parseColor("#FF0055")

        for (r in 0 until 8) {
            if ((rowsMask and (1 shl r)) != 0) {
                val y = getCellCenterY(r)
                vfxPool.spawnHorizontalLaser(r, boardRect.left, y, boardRect.right, laserCore, laserGlow)
                val h = cellSize * 1.45f
                val rect = RectF(boardRect.left - 6f * density, y - h / 2f, boardRect.right + 6f * density, y + h / 2f)
                agslVfxEngine.spawnLineBeam(
                    isHorizontal = true,
                    bounds = rect,
                    colorA = laserGlow,
                    colorB = accent,
                    style = LineClearVfxStyle.TESLA_ARC,
                    intensity = 1.45f,
                    durationSec = 0.40f
                )
                for (c in 0 until 8) {
                    agslVfxEngine.spawnCellShards(getCellCenterX(c), y, cellSize, laserGlow, count = 2)
                }
            }
        }
        for (c in 0 until 8) {
            if ((colsMask and (1 shl c)) != 0) {
                val x = getCellCenterX(c)
                vfxPool.spawnVerticalLaser(c, x, boardRect.top, boardRect.bottom, laserCore, laserGlow)
                val w = cellSize * 1.45f
                val rect = RectF(x - w / 2f, boardRect.top - 6f * density, x + w / 2f, boardRect.bottom + 6f * density)
                agslVfxEngine.spawnLineBeam(
                    isHorizontal = false,
                    bounds = rect,
                    colorA = accent,
                    colorB = laserGlow,
                    style = LineClearVfxStyle.TESLA_ARC,
                    intensity = 1.45f,
                    durationSec = 0.40f
                )
                for (r in 0 until 8) {
                    agslVfxEngine.spawnCellShards(x, getCellCenterY(r), cellSize, accent, count = 2)
                }
            }
        }
        // Intersection flares & AGSL Quantum Shatter bursts
        for (r in 0 until 8) {
            if ((rowsMask and (1 shl r)) != 0) {
                for (c in 0 until 8) {
                    if ((colsMask and (1 shl c)) != 0) {
                        val cx = getCellCenterX(c)
                        val cy = getCellCenterY(r)
                        vfxPool.spawnIntersection(r, c, cx, cy, accent)
                        agslVfxEngine.spawnRadialBlast(
                            cx = cx,
                            cy = cy,
                            maxRadius = cellSize * 2.15f,
                            colorA = laserGlow,
                            colorB = accent,
                            style = BlastVfxStyle.QUANTUM_SHATTER,
                            intensity = 1.55f,
                            isCrossIntersection = true,
                            durationSec = 0.45f
                        )
                    }
                }
            }
        }
        if (rowsMask != 0 || colsMask != 0) {
            agslVfxEngine.spawnBoardRipple(
                cx = boardRect.centerX(),
                cy = boardRect.centerY(),
                boardRect = boardRect,
                color = laserGlow,
                intensity = 1.4f,
                durationSec = 0.52f
            )
        }
    }

    fun triggerMoltenHarvestVfx() {
        val gold = Color.parseColor("#FFD600")
        val molten = Color.parseColor("#FF5722")
        val cx = boardRect.centerX()
        val cy = boardRect.centerY()
        agslVfxEngine.spawnRadialBlast(
            cx = cx,
            cy = cy,
            maxRadius = boardRect.width() * 0.45f,
            colorA = gold,
            colorB = molten,
            style = BlastVfxStyle.SUPERNOVA_FLARE,
            intensity = 1.5f,
            isCrossIntersection = false,
            durationSec = 0.48f
        )
        agslVfxEngine.spawnBoardRipple(cx, cy, boardRect, gold, intensity = 1.35f, durationSec = 0.55f)
        agslVfxEngine.spawnCellShards(cx, cy, cellSize, gold, count = 18)
    }

    fun triggerChronoSiphonVfx() {
        val cyan = Color.parseColor("#00E5FF")
        val violet = Color.parseColor("#7C4DFF")
        val cx = boardRect.centerX()
        val cy = boardRect.centerY()
        agslVfxEngine.spawnRadialBlast(
            cx = cx,
            cy = cy,
            maxRadius = boardRect.width() * 0.42f,
            colorA = cyan,
            colorB = violet,
            style = BlastVfxStyle.VOID_IMPLOSION,
            intensity = 1.45f,
            isCrossIntersection = false,
            durationSec = 0.48f
        )
        agslVfxEngine.spawnBoardRipple(cx, cy, boardRect, cyan, intensity = 1.35f, durationSec = 0.55f)
        agslVfxEngine.spawnCellShards(cx, cy, cellSize, cyan, count = 16)
    }

    fun triggerSlagTransmutationVfx(
        originRow: Int,
        originCol: Int,
        clearedCoords: List<Pair<Int, Int>>
    ) {
        val emerald = Color.parseColor("#00FF88")
        val gold = Color.parseColor("#FFD600")
        val ox = getCellCenterX(originCol)
        val oy = getCellCenterY(originRow)
        agslVfxEngine.spawnRadialBlast(
            cx = ox,
            cy = oy,
            maxRadius = cellSize * 2.2f,
            colorA = emerald,
            colorB = gold,
            style = BlastVfxStyle.QUANTUM_SHATTER,
            intensity = 1.5f,
            isCrossIntersection = true,
            durationSec = 0.45f
        )
        clearedCoords.forEach { (c, r) ->
            val tx = getCellCenterX(c)
            val ty = getCellCenterY(r)
            agslVfxEngine.spawnChainArc(ox, oy, tx, ty, emerald, gold, durationSec = 0.34f)
            agslVfxEngine.spawnCellShards(tx, ty, cellSize, gold, count = 5)
        }
        agslVfxEngine.spawnBoardRipple(ox, oy, boardRect, emerald, intensity = 1.3f, durationSec = 0.52f)
    }

    fun triggerSupernovaCollapseVfx(originRow: Int, originCol: Int) {
        val molten = Color.parseColor("#FF5722")
        val gold = Color.parseColor("#FFD600")
        val ox = getCellCenterX(originCol)
        val oy = getCellCenterY(originRow)
        agslVfxEngine.spawnRadialBlast(
            cx = ox,
            cy = oy,
            maxRadius = cellSize * 2.8f,
            colorA = molten,
            colorB = gold,
            style = BlastVfxStyle.SUPERNOVA_FLARE,
            intensity = 1.85f,
            isCrossIntersection = true,
            durationSec = 0.54f
        )
        agslVfxEngine.spawnBoardRipple(ox, oy, boardRect, molten, intensity = 1.75f, durationSec = 0.62f)
        agslVfxEngine.spawnCellShards(ox, oy, cellSize, gold, count = 24)
        triggerShake(0.6f)
    }

    fun triggerRelicDetonationFloorRipple(
        row: Int,
        col: Int,
        color: Int,
        intensity: Float = 1.8f
    ) {
        val cx = getCellCenterX(col)
        val cy = getCellCenterY(row)
        agslVfxEngine.spawnBoardRipple(cx, cy, boardRect, color, intensity = intensity, durationSec = 0.62f)
        agslVfxEngine.spawnCellShards(cx, cy, cellSize, color, count = 18)
    }

    fun spawnPopup(x: Float, y: Float, text: String, color: Int, now: Long) {
        scorePopupManager.spawnPopup(x, y, text, color, now)
    }

    fun triggerShake(intensity: Float) {
        onTriggerShake?.invoke(intensity)
    }

    fun spawnBurstParticles(x: Float, y: Float, color: Int, count: Int = 15) {
        juiceFx.spawnBurstParticles(x, y, color, count)
    }

    fun spawnExplosion(x: Float, y: Float, color: Int, count: Int = 40) {
        particleSystem.spawnLineExplosion(x - cellSize, y - cellSize, cellSize * 2, cellSize * 2, color, count)
    }

    fun triggerGlitchFlash(intensity: Float = 1.0f) {
        juiceFx.triggerCatalystGlitchFlash(intensity)
    }

    fun spawnCorruptionSpread(fromIdx: Int, toIdx: Int) {
        val fx = getCellCenterX(fromIdx % 8)
        val fy = getCellCenterY(fromIdx / 8)
        val tx = getCellCenterX(toIdx % 8)
        val ty = getCellCenterY(toIdx / 8)
        juiceFx.spawnCorruptionSpread(fx, fy, tx, ty)
    }

    fun triggerPulseChainWaveVfx(
        nodeIndex: Int,
        waveDepth: Int,
        bonusPoints: Int,
        now: Long,
        activeThemeKey: String = "glass",
        sourceNodeIndex: Int = -1
    ) {
        val row = nodeIndex / 8
        val col = nodeIndex % 8
        val cx = getCellCenterX(col)
        val cy = getCellCenterY(row)
        val waveRadius = cellSize * (2.15f + waveDepth * 0.35f)
        val profile = agslVfxEngine.resolveProfile(
            themeKey = activeThemeKey,
            totalLines = 3 + waveDepth,
            comboStreak = 4 + waveDepth * 2,
            variationSeed = blastVariationCounter++
        )
        val waveColor = when {
            waveDepth >= 2 -> Color.parseColor("#FF4081")
            waveDepth == 1 -> Color.parseColor("#00E5FF")
            else -> Color.parseColor("#FFD600")
        }
        val secondaryColor = if (waveDepth == 0) profile.colorA else profile.colorB
        val blastStyle = when (waveDepth) {
            0 -> BlastVfxStyle.ION_SHOCKWAVE
            1 -> BlastVfxStyle.SUPERNOVA_FLARE
            else -> profile.blastStyle
        }

        if (sourceNodeIndex >= 0 && sourceNodeIndex != nodeIndex) {
            val sx = getCellCenterX(sourceNodeIndex % 8)
            val sy = getCellCenterY(sourceNodeIndex / 8)
            agslVfxEngine.spawnChainArc(
                x1 = sx,
                y1 = sy,
                x2 = cx,
                y2 = cy,
                colorA = waveColor,
                colorB = secondaryColor,
                durationSec = 0.34f
            )
        }

        agslVfxEngine.spawnRadialBlast(
            cx = cx,
            cy = cy,
            maxRadius = waveRadius,
            colorA = waveColor,
            colorB = secondaryColor,
            style = blastStyle,
            intensity = (1.35f + waveDepth * 0.25f).coerceAtMost(2.1f),
            isCrossIntersection = waveDepth > 0,
            durationSec = 0.46f
        )
        agslVfxEngine.spawnCellShards(cx, cy, cellSize, waveColor, count = 14 + waveDepth * 4)
        agslVfxEngine.spawnBoardRipple(
            cx = cx,
            cy = cy,
            boardRect = boardRect,
            color = waveColor,
            intensity = (1.6f + waveDepth * 0.2f).coerceAtMost(2.0f),
            durationSec = 0.62f
        )
        juiceFx.spawnLandingShockwave(cx, cy, waveColor)
        juiceFx.spawnBurstParticles(cx, cy, waveColor, count = 18 + waveDepth * 6)
        triggerShake((0.42f + waveDepth * 0.14f).coerceAtMost(0.95f))

        val label = if (waveDepth >= 1) {
            "CHAIN SHOCKWAVE x${waveDepth + 1} // +$bonusPoints"
        } else {
            "+$bonusPoints // PULSE DETONATION"
        }
        scorePopupManager.spawnPopup(cx, cy, label, waveColor, now)
    }

    fun spawnBurstParticlesForCell(index: Int, color: Int, count: Int = 15) {
        val x = getCellCenterX(index % 8)
        val y = getCellCenterY(index / 8)
        juiceFx.spawnBurstParticles(x, y, color, count)
    }

    fun getCellCenter(index: Int, out: RectF) {
        val x = getCellCenterX(index % 8)
        val y = getCellCenterY(index / 8)
        out.set(x, y, x, y)
    }
}
