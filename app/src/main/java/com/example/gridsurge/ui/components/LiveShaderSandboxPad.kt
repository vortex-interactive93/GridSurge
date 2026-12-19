package com.example.gridsurge.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.withSave
import com.example.gridsurge.R
import com.example.gridsurge.audio.HapticType
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

data class ShaderSandboxPreset(
    val skinId: String,
    val label: String,
    val tierTag: String,
    val skinRes: Int,
    val glowColor: Color,
)

object ShaderSandboxCatalog {
    val PRESETS = listOf(
        ShaderSandboxPreset(
            skinId = "voidborn",
            label = "VOIDBORN",
            tierTag = "GRAV LENS",
            skinRes = R.drawable.skin_voidborn_purple,
            glowColor = Color(0xFFD500F9)
        ),
        ShaderSandboxPreset(
            skinId = "hypercube_prism",
            label = "PRISM",
            tierTag = "DISPERSION",
            skinRes = R.drawable.skin_hypercube_prism_cyan,
            glowColor = Color(0xFF00E5FF)
        ),
        ShaderSandboxPreset(
            skinId = "singularity_horizon",
            label = "SINGULARITY",
            tierTag = "WARP HORIZON",
            skinRes = R.drawable.skin_singularity_horizon,
            glowColor = Color(0xFF00E5FF)
        ),
        ShaderSandboxPreset(
            skinId = "supernova_plasma",
            label = "SUPERNOVA",
            tierTag = "SOLAR CORE",
            skinRes = R.drawable.skin_supernova_plasma,
            glowColor = Color(0xFFFFB300)
        ),
        ShaderSandboxPreset(
            skinId = "quantum_tesseract",
            label = "TESSERACT",
            tierTag = "4D LATTICE",
            skinRes = R.drawable.skin_quantum_tesseract,
            glowColor = Color(0xFFE040FB)
        )
    )

    fun hasAgslShader(skinId: String): Boolean {
        return when (skinId) {
            "voidborn",
            "hypercube_prism",
            "singularity_horizon",
            "supernova_plasma",
            "quantum_tesseract" -> true
            else -> false
        }
    }
}

enum class SandboxBlockPattern(
    val label: String,
    val offsets: List<Pair<Int, Int>> // (dr, dc)
) {
    SINGLE("1x1", listOf(0 to 0)),
    L_CORNER("L", listOf(0 to 0, 1 to 0, 1 to 1)),
    SQUARE_2X2("2x2", listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1)),
    LINE_3("1x3", listOf(0 to 0, 0 to 1, 0 to 2))
}

// Pre-seeded 3 settled blocks in the top-left so every pattern can be placed immediately on load.
private val SEEDED_THREE_BLOCKS = intArrayOf(
    1, 1, 0, 0,
    1, 0, 0, 0,
    0, 0, 0, 0,
    0, 0, 0, 0
)

/**
 * Interactive 4x4 grid that renders live API 33+ AGSL RuntimeShaders per tile
 * using hardware BitmapShader mirroring `BlockTextureCache.drawCell`, with touch-and-drag
 * polyomino testing, automatic 4-cell row/column clear sweeps, and API 26-32 fallback.
 */
@Composable
fun LiveShaderSandboxPad(
    skinId: String,
    skinRes: Int,
    glowColor: Color,
    modifier: Modifier = Modifier,
    gridSize: Dp = 148.dp,
    pattern: SandboxBlockPattern = SandboxBlockPattern.L_CORNER,
    onClearFeedback: (Int) -> Unit = {}
) {
    val resources = LocalResources.current
    val currentPattern by rememberUpdatedState(pattern)

    val board = remember {
        mutableStateListOf<Int>().apply {
            SEEDED_THREE_BLOCKS.forEach { add(it) }
        }
    }

    var hoverAnchorRow by remember { mutableIntStateOf(-1) }
    var hoverAnchorCol by remember { mutableIntStateOf(-1) }
    var lastSnappedCell by remember { mutableStateOf(-1 to -1) }
    var flashCells by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var shaderTimeSec by remember { mutableFloatStateOf(0f) }

    val decodedBitmap: Bitmap? = remember(skinRes, resources) {
        BitmapFactory.decodeResource(resources, skinRes)?.also { it.setHasMipMap(true) }
    }
    DisposableEffect(decodedBitmap) {
        onDispose {
            if (decodedBitmap != null && !decodedBitmap.isRecycled) {
                decodedBitmap.recycle()
            }
        }
    }

    val tileBitmapShader = remember(decodedBitmap) {
        if (decodedBitmap != null && !decodedBitmap.isRecycled) {
            BitmapShader(decodedBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        } else {
            null
        }
    }
    val shaderMatrix = remember { Matrix() }
    val shaderPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val bitmapPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val localTileRect = remember { RectF() }
    val destTileRect = remember { RectF() }

    // Clear flash cleanup
    LaunchedEffect(flashCells) {
        if (flashCells.isNotEmpty()) {
            delay(220.milliseconds)
            flashCells = emptySet()
        }
    }

    // Re-seed 3 settled blocks and run monotonic clock whenever skin changes
    LaunchedEffect(skinId) {
        for (i in 0 until 16) {
            board[i] = SEEDED_THREE_BLOCKS[i]
        }
        hoverAnchorRow = -1
        hoverAnchorCol = -1
        lastSnappedCell = -1 to -1
        flashCells = emptySet()

        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                shaderTimeSec = (((frameNanos - startNanos) / 1_000_000_000.0) % 62831.853).toFloat()
            }
        }
    }

    fun clampAnchor(anchorRow: Int, anchorCol: Int, activePattern: SandboxBlockPattern): Pair<Int, Int> {
        val maxDr = activePattern.offsets.maxOf { it.first }
        val maxDc = activePattern.offsets.maxOf { it.second }
        return anchorRow.coerceIn(0, 3 - maxDr) to anchorCol.coerceIn(0, 3 - maxDc)
    }

    fun canPlacePatternAt(anchorRow: Int, anchorCol: Int, activePattern: SandboxBlockPattern): Boolean {
        if ((anchorRow !in 0 until 4) || (anchorCol !in 0 until 4)) return false
        return activePattern.offsets.all { (dr, dc) ->
            val r = anchorRow + dr
            val c = anchorCol + dc
            r in 0 until 4 && c in 0 until 4 && board[r * 4 + c] == 0
        }
    }

    fun ensurePlayableOrReset(activePattern: SandboxBlockPattern) {
        val anyValid = (0 until 4).any { r -> (0 until 4).any { c -> canPlacePatternAt(r, c, activePattern) } }
        val occupiedCount = board.count { it != 0 }
        if (!anyValid || occupiedCount >= 14) {
            for (i in 0 until 16) board[i] = SEEDED_THREE_BLOCKS[i]
        }
    }

    LaunchedEffect(pattern) {
        hoverAnchorRow = -1
        hoverAnchorCol = -1
        lastSnappedCell = -1 to -1
        ensurePlayableOrReset(pattern)
    }

    fun commitTestPlacement(anchorRow: Int, anchorCol: Int) {
        val activePattern = currentPattern
        val (clampedR, clampedC) = clampAnchor(anchorRow, anchorCol, activePattern)
        if (!canPlacePatternAt(clampedR, clampedC, activePattern)) {
            return
        }
        activePattern.offsets.forEach { (dr, dc) ->
            board[(clampedR + dr) * 4 + (clampedC + dc)] = 1
        }

        val fullRows = (0 until 4).filter { r -> (0 until 4).all { c -> board[r * 4 + c] != 0 } }
        val fullCols = (0 until 4).filter { c -> (0 until 4).all { r -> board[r * 4 + c] != 0 } }
        val totalLines = fullRows.size + fullCols.size

        if (totalLines > 0) {
            val clearedSet = mutableSetOf<Int>()
            fullRows.forEach { r -> for (c in 0 until 4) clearedSet.add(r * 4 + c) }
            fullCols.forEach { c -> for (r in 0 until 4) clearedSet.add(r * 4 + c) }
            flashCells = clearedSet
            clearedSet.forEach { idx -> board[idx] = 0 }
            SfxManager.playSfx(
                if (totalLines >= 2) SfxType.MEGA_BLITZ else SfxType.CLEAR_DIGITAL,
                overridePitch = 1.0f + (totalLines * 0.08f)
            )
            SfxManager.triggerHaptic(HapticType.MULTI_LINE_CLEAR)
            onClearFeedback(totalLines)
        } else {
            SfxManager.playSfx(SfxType.TILE_DROP, overridePitch = 1.1f)
            SfxManager.triggerHaptic(HapticType.CLICK)
        }
        ensurePlayableOrReset(activePattern)
    }

    val agslSource = remember(skinId) {
        when (skinId) {
            "voidborn" -> CyberSkinShaders.VOIDBORN_AGSL
            "hypercube_prism" -> CyberSkinShaders.HYPERCUBE_PRISM_AGSL
            "singularity_horizon" -> CyberSkinShaders.SINGULARITY_AGSL
            "supernova_plasma" -> CyberSkinShaders.SUPERNOVA_AGSL
            "quantum_tesseract" -> CyberSkinShaders.TESSERACT_AGSL
            else -> null
        }
    }
    val supportsTintUniform = skinId == "singularity_horizon" ||
        skinId == "supernova_plasma" ||
        skinId == "quantum_tesseract"

    val compiledShader = remember(agslSource) {
        if (agslSource != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(agslSource) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(gridSize)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF060B15))
            .border(1.dp, glowColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(6.dp)
            .pointerInput(skinId, pattern) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val c = ((offset.x / w) * 4f).toInt().coerceIn(0, 3)
                    val r = ((offset.y / h) * 4f).toInt().coerceIn(0, 3)
                    commitTestPlacement(r, c)
                }
            }
            .pointerInput(skinId, pattern) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val c = ((offset.x / w) * 4f).toInt().coerceIn(0, 3)
                        val r = ((offset.y / h) * 4f).toInt().coerceIn(0, 3)
                        val (clampedR, clampedC) = clampAnchor(r, c, currentPattern)
                        hoverAnchorRow = clampedR
                        hoverAnchorCol = clampedC
                        lastSnappedCell = clampedR to clampedC
                        if (canPlacePatternAt(clampedR, clampedC, currentPattern)) {
                            SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.15f)
                            SfxManager.triggerHaptic(HapticType.MAGNETIC_SNAP)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val c = ((change.position.x / w) * 4f).toInt().coerceIn(0, 3)
                        val r = ((change.position.y / h) * 4f).toInt().coerceIn(0, 3)
                        val (clampedR, clampedC) = clampAnchor(r, c, currentPattern)
                        if (hoverAnchorRow != clampedR || hoverAnchorCol != clampedC) {
                            hoverAnchorRow = clampedR
                            hoverAnchorCol = clampedC
                            if ((clampedR to clampedC) != lastSnappedCell && canPlacePatternAt(clampedR, clampedC, currentPattern)) {
                                lastSnappedCell = clampedR to clampedC
                                SfxManager.playSfx(SfxType.SNAP_TICK, overridePitch = 1.15f)
                                SfxManager.triggerHaptic(HapticType.MAGNETIC_SNAP)
                            }
                        }
                    },
                    onDragEnd = {
                        if (hoverAnchorRow in 0 until 4 && hoverAnchorCol in 0 until 4) {
                            commitTestPlacement(hoverAnchorRow, hoverAnchorCol)
                        }
                        hoverAnchorRow = -1
                        hoverAnchorCol = -1
                        lastSnappedCell = -1 to -1
                    },
                    onDragCancel = {
                        hoverAnchorRow = -1
                        hoverAnchorCol = -1
                        lastSnappedCell = -1 to -1
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / 4f
            val cellH = size.height / 4f
            val pad = 2.dp.toPx()
            val tileCornerPx = 4.dp.toPx()

            // 1. Dark board cell sockets matching 8x8 board recessed look
            for (r in 0 until 4) {
                for (c in 0 until 4) {
                    val left = c * cellW + pad
                    val top = r * cellH + pad
                    val w = (cellW - pad * 2f).coerceAtLeast(1f)
                    val h = (cellH - pad * 2f).coerceAtLeast(1f)

                    drawRoundRect(
                        color = Color(0xFF0C1524),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(tileCornerPx, tileCornerPx)
                    )
                    drawRoundRect(
                        color = glowColor.copy(alpha = 0.16f),
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(tileCornerPx, tileCornerPx),
                        style = Stroke(width = 0.9.dp.toPx())
                    )
                }
            }

            // 2. Per-tile AGSL hardware BitmapShader rendering (identical UVs & brightness to in-match blocks)
            val bmp = decodedBitmap
            val bmpShader = tileBitmapShader
            if (bmp != null && !bmp.isRecycled && bmpShader != null) {
                drawIntoCanvas { canvas ->
                    val nativeCanvas = canvas.nativeCanvas
                    val useHardwareShader = compiledShader != null &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        nativeCanvas.isHardwareAccelerated

                    for (r in 0 until 4) {
                        for (c in 0 until 4) {
                            if (board[r * 4 + c] == 0) continue
                            val left = c * cellW + pad
                            val top = r * cellH + pad
                            val tileW = (cellW - pad * 2f).coerceAtLeast(1f)
                            val tileH = (cellH - pad * 2f).coerceAtLeast(1f)

                            if (useHardwareShader) {
                                shaderMatrix.reset()
                                shaderMatrix.setScale(
                                    tileW / bmp.width.toFloat().coerceAtLeast(1f),
                                    tileH / bmp.height.toFloat().coerceAtLeast(1f)
                                )
                                bmpShader.setLocalMatrix(shaderMatrix)

                                compiledShader.setInputShader("uContent", bmpShader)
                                compiledShader.setFloatUniform("uResolution", tileW, tileH)
                                compiledShader.setFloatUniform("uTime", shaderTimeSec)
                                if (supportsTintUniform) {
                                    compiledShader.setFloatUniform("uHasTint", 1f)
                                    compiledShader.setFloatUniform(
                                        "uTintColor",
                                        glowColor.red,
                                        glowColor.green,
                                        glowColor.blue
                                    )
                                }
                                shaderPaint.shader = compiledShader
                                localTileRect.set(0f, 0f, tileW, tileH)
                                nativeCanvas.withSave {
                                    translate(left, top)
                                    drawRoundRect(localTileRect, tileCornerPx, tileCornerPx, shaderPaint)
                                }
                                shaderPaint.shader = null
                            } else {
                                destTileRect.set(left, top, left + tileW, top + tileH)
                                nativeCanvas.drawBitmap(bmp, null, destTileRect, bitmapPaint)
                            }
                        }
                    }
                }
            }

            // 3. Subtle API 26-32 ambient shimmer or row/col clear flash
            for (r in 0 until 4) {
                for (c in 0 until 4) {
                    val idx = r * 4 + c
                    val left = c * cellW + pad
                    val top = r * cellH + pad
                    val w = (cellW - pad * 2f).coerceAtLeast(1f)
                    val h = (cellH - pad * 2f).coerceAtLeast(1f)

                    if (idx in flashCells) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.55f),
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(tileCornerPx, tileCornerPx)
                        )
                    } else if (board[idx] != 0 && compiledShader == null) {
                        val pulse = 0.05f + 0.05f * ((sin(shaderTimeSec * 2.6 + (r + c) * 0.7) + 1.0) / 2.0).toFloat()
                        drawRoundRect(
                            color = glowColor.copy(alpha = pulse),
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(tileCornerPx, tileCornerPx)
                        )
                    }
                }
            }

            // 4. Projected polyomino hover ghost while dragging
            if (hoverAnchorRow in 0 until 4 && hoverAnchorCol in 0 until 4) {
                val (clampedR, clampedC) = clampAnchor(hoverAnchorRow, hoverAnchorCol, currentPattern)
                val isValid = canPlacePatternAt(clampedR, clampedC, currentPattern)
                val ghostColor = if (isValid) glowColor else Color(0xFFFF3366)
                currentPattern.offsets.forEach { (dr, dc) ->
                    val rr = clampedR + dr
                    val cc = clampedC + dc
                    if (rr in 0 until 4 && cc in 0 until 4) {
                        val left = cc * cellW + pad
                        val top = rr * cellH + pad
                        val w = (cellW - pad * 2f).coerceAtLeast(1f)
                        val h = (cellH - pad * 2f).coerceAtLeast(1f)
                        drawRoundRect(
                            color = ghostColor.copy(alpha = 0.28f),
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(tileCornerPx, tileCornerPx)
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = if (isValid) 0.75f else 0.4f),
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(tileCornerPx, tileCornerPx),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

/**
 * Store card housing the interactive 4x4 Live AGSL Shader Preview Pad so operatives can inspect
 * live shader skins (`VOIDBORN_AGSL`, `HYPERCUBE_PRISM_AGSL`, etc.) before unlocking in Armory.
 */
@Composable
fun CyberStoreShaderSandboxCard(
    modifier: Modifier = Modifier,
    onOpenArmory: (() -> Unit)? = null
) {
    var selectedPreset by remember { mutableStateOf(ShaderSandboxCatalog.PRESETS.first()) }
    var selectedPattern by remember { mutableStateOf(SandboxBlockPattern.L_CORNER) }
    var testClearsCount by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF070E1A),
                        selectedPreset.glowColor.copy(alpha = 0.07f),
                        Color(0xFF050A14)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(selectedPreset.glowColor.copy(alpha = 0.55f), Color(0xFF1E2D45))
                ),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LIVE SKIN PREVIEW // 4x4 MATRIX",
                    color = selectedPreset.glowColor,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${selectedPreset.label} — ${selectedPreset.tierTag} // LIVE FX",
                    color = Color(0xFFB6C6DC),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (testClearsCount > 0) {
                Text(
                    text = "CLEARS: $testClearsCount",
                    color = Color(0xFF00FF66),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Shader Preset Selector Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShaderSandboxCatalog.PRESETS.forEach { preset ->
                val isSelected = preset.skinId == selectedPreset.skinId
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isSelected) preset.glowColor.copy(alpha = 0.22f) else Color(0xFF0E1726)
                        )
                        .border(
                            width = if (isSelected) 1.2.dp else 0.8.dp,
                            color = if (isSelected) preset.glowColor else Color(0xFF233248),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            SfxManager.playSfx(SfxType.UI_CONFIRM, overridePitch = 1.1f)
                            selectedPreset = preset
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = preset.label,
                        color = if (isSelected) Color.White else Color(0xFF8AA0BC),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveShaderSandboxPad(
                skinId = selectedPreset.skinId,
                skinRes = selectedPreset.skinRes,
                glowColor = selectedPreset.glowColor,
                gridSize = 132.dp,
                pattern = selectedPattern
            ) { lines -> testClearsCount += lines }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "TAP OR DRAG TO PREVIEW",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Preview ${selectedPreset.label} visual effects and clear beams live across the 4x4 matrix before equipping.",
                    color = Color(0xFF8B9EB7),
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )

                // Selectable Block Pattern Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SandboxBlockPattern.entries.forEach { itemPattern ->
                        val isPatternSelected = itemPattern == selectedPattern
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (isPatternSelected) selectedPreset.glowColor.copy(alpha = 0.22f)
                                    else Color(0xFF0E1726)
                                )
                                .border(
                                    width = if (isPatternSelected) 1.2.dp else 0.8.dp,
                                    color = if (isPatternSelected) selectedPreset.glowColor else Color(0xFF233248),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    SfxManager.playSfx(SfxType.UI_CONFIRM, overridePitch = 1.2f)
                                    selectedPattern = itemPattern
                                }
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(16.dp)) {
                                val maxDr = itemPattern.offsets.maxOf { it.first }
                                val maxDc = itemPattern.offsets.maxOf { it.second }
                                val shapeRows = maxDr + 1
                                val shapeCols = maxDc + 1
                                val cellPx = size.minDimension / 3.4f
                                val totalW = shapeCols * cellPx
                                val totalH = shapeRows * cellPx
                                val originX = (size.width - totalW) / 2f
                                val originY = (size.height - totalH) / 2f
                                val gap = 1.dp.toPx()
                                val cellColor = if (isPatternSelected) selectedPreset.glowColor else Color(0xFF6F85A3)
                                itemPattern.offsets.forEach { (dr, dc) ->
                                    drawRoundRect(
                                        color = cellColor,
                                        topLeft = Offset(
                                            originX + dc * cellPx + gap * 0.5f,
                                            originY + dr * cellPx + gap * 0.5f
                                        ),
                                        size = Size(
                                            (cellPx - gap).coerceAtLeast(1f),
                                            (cellPx - gap).coerceAtLeast(1f)
                                        ),
                                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                if (onOpenArmory != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(selectedPreset.glowColor.copy(alpha = 0.2f))
                            .border(1.dp, selectedPreset.glowColor, RoundedCornerShape(6.dp))
                            .clickable {
                                SfxManager.playSfx(SfxType.UI_CONFIRM)
                                onOpenArmory()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "INSPECT IN ARMORY ->",
                            color = selectedPreset.glowColor,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
