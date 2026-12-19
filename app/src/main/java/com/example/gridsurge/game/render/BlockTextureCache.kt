package com.example.gridsurge.game.render

import android.content.Context
import android.graphics.*
import android.os.Build
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.withSave
import com.example.gridsurge.R
import com.example.gridsurge.game.model.SpecialBlockType
import com.example.gridsurge.game.model.CoreKind
import com.example.gridsurge.game.model.CoreIntegrity
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import com.example.gridsurge.theme.ThemeNormalizer
import kotlin.math.cos
import kotlin.math.sin

class BlockTextureCache(private val context: Context) {

    private val density = context.resources.displayMetrics.density
    private var currentBoardCellPx = 0
    private var currentDockCellPx = 0

    // Raw Decoded Source Bitmaps
    private val rawSkinMap = mutableMapOf<String, Bitmap>()
    
    // Scaled Render Cache
    private val scaledBoardCache = mutableMapOf<String, Bitmap>()
    private val scaledDockCache = mutableMapOf<String, Bitmap>()

    // Relic & Special Bitmaps
    private var scaledCatalystBoard: Bitmap? = null
    private var scaledCatalystDock: Bitmap? = null
    private var scaledWarpBoard: Bitmap? = null
    private var scaledWarpDock: Bitmap? = null
    private var scaledNovaCoreBoard: Bitmap? = null
    private var scaledNovaCoreDock: Bitmap? = null
    private var scaledCircuitBoard: Bitmap? = null
    private var scaledCircuitDock: Bitmap? = null
    private var scaledRelic1: Bitmap? = null
    private var scaledRelic2: Bitmap? = null
    private var scaledRelic3Locked: Bitmap? = null
    private var scaledRelic3Unlocked: Bitmap? = null
    private var scaledRelic4: Bitmap? = null
    private var scaledRelic5: Bitmap? = null
    private var scaledCoreIntactBoard: Bitmap? = null
    private var scaledCoreCrackedBoard: Bitmap? = null
    private var scaledInfectedBoard: Bitmap? = null
    private var scaledInfectedDock: Bitmap? = null
    var scaledStasisJammerBoard: Bitmap? = null
    var scaledStasisJammerDock: Bitmap? = null
    private var scaledPulseNodeBoard: Bitmap? = null

    // Augment Icon Cache
    private val augmentIconCache = mutableMapOf<Int, Bitmap>()

    // AGSL Runtime Shaders for API 33+
    private var singularityRuntimeShader: Any? = null
    private var supernovaRuntimeShader: Any? = null
    private var tesseractRuntimeShader: Any? = null
    private var pulseNodeRuntimeShader: Any? = null
    private var relicWarpRuntimeShader: Any? = null
    private var relicSolarRuntimeShader: Any? = null
    private var relicNovaRuntimeShader: Any? = null
    private val bitmapShaderCache = java.util.IdentityHashMap<Bitmap, BitmapShader>()
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tempMatrix = Matrix()
    private val tempLocalRect = RectF()
    private val tempMatrixCellRect = RectF()
    private val relicFallbackRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    // Booster Icons & Emitter Pods
    var icEmpStrike: Bitmap? = null
        private set
    var icReroll: Bitmap? = null
        private set
    var icOverdrive: Bitmap? = null
        private set
    var podLeft: Bitmap? = null
        private set
    var podCenter: Bitmap? = null
        private set
    var podRight: Bitmap? = null
        private set

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val filterPaint: Paint get() = bitmapPaint

    // Luminance ColorFilter Dictionary for High-Fidelity Tinting
    private val luminanceFilterMap = mutableMapOf<Int, ColorMatrixColorFilter>()

    private val rainbowRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val rainbowGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        maskFilter = BlurMaskFilter(3.5f * density, BlurMaskFilter.Blur.NORMAL)
    }

    init {
        loadRawBitmaps()
        loadBoosterIcons()
    }

    private fun loadRawBitmaps() {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        fun safeDecode(key: String, @DrawableRes resId: Int) {
            try {
                BitmapFactory.decodeResource(context.resources, resId, options)?.let {
                    rawSkinMap[key] = it
                }
            } catch (e: Exception) {
                android.util.Log.e("BlockTextureCache", "Failed to decode skin: $key", e)
            }
        }

        fun safeDecodeVariant(key: String, drawableName: String, fallbackResId: Int) {
            val resId = context.resources.getIdentifier(drawableName, "drawable", context.packageName)
            val targetResId = if (resId != 0) resId else fallbackResId
            safeDecode(key, targetResId)
        }

        safeDecode(ThemeNormalizer.GLASS, R.drawable.skin_midnight_glass_cyan)
        safeDecode(ThemeNormalizer.CYBER, R.drawable.skin_cyber_void_cyan)
        safeDecode(ThemeNormalizer.SOLAR, R.drawable.skin_solar_flare_cyan)
        safeDecode(ThemeNormalizer.VOID, R.drawable.skin_voidborn_purple)
        safeDecode(ThemeNormalizer.HYPERCUBE, R.drawable.skin_hypercube_prism_cyan)
        safeDecode(ThemeNormalizer.QUANTUM, R.drawable.skin_quantum_matrix_cyan)
        safeDecode(ThemeNormalizer.SINGULARITY, R.drawable.skin_singularity_horizon)
        safeDecode(ThemeNormalizer.SUPERNOVA, R.drawable.skin_supernova_plasma)
        safeDecode(ThemeNormalizer.TESSERACT, R.drawable.skin_quantum_tesseract)

        // Custom 3D Hypercube Color Variants
        safeDecode("hypercube_yellow", R.drawable.skin_hypercube_prism_yellow)
        safeDecode("hypercube_orange", R.drawable.skin_hypercube_prism_orange)
        safeDecodeVariant("hypercube_green", "skin_hypercube_prism_green", R.drawable.skin_hypercube_prism_cyan)
        safeDecode("hypercube_purple", R.drawable.skin_hypercube_prism_purple)
        safeDecode("hypercube_red", R.drawable.skin_hypercube_prism_red)
        safeDecode("hypercube_blue", R.drawable.skin_hypercube_prism_blue)
        safeDecode("hypercube_cyan", R.drawable.skin_hypercube_prism_cyan)

        // Custom 3D Quantum Matrix Color Variants
        safeDecode("quantum_yellow", R.drawable.skin_quantum_matrix_yellow)
        safeDecode("quantum_orange", R.drawable.skin_quantum_matrix_orange)
        safeDecodeVariant("quantum_green", "skin_quantum_matrix_green", R.drawable.skin_quantum_matrix_cyan)
        safeDecode("quantum_purple", R.drawable.skin_quantum_matrix_purple)
        safeDecode("quantum_red", R.drawable.skin_quantum_matrix_red)
        safeDecode("quantum_blue", R.drawable.skin_quantum_matrix_blue)
        safeDecode("quantum_cyan", R.drawable.skin_quantum_matrix_cyan)

        // Custom 3D Voidborn Color Variants
        safeDecode("void_yellow", R.drawable.skin_voidborn_yellow)
        safeDecode("void_orange", R.drawable.skin_voidborn_orange)
        safeDecode("void_green", R.drawable.skin_voidborn_green)
        safeDecode("void_purple", R.drawable.skin_voidborn_purple)
        safeDecode("void_pink", R.drawable.skin_voidborn_purple)
        safeDecode("void_red", R.drawable.skin_voidborn_red)
        safeDecode("void_blue", R.drawable.skin_voidborn_blue)
        safeDecode("void_cyan", R.drawable.skin_voidborn_cyan)

        // Custom 3D Midnight Glass Color Variants
        safeDecode("glass_yellow", R.drawable.skin_midnight_glass_yellow)
        safeDecode("glass_orange", R.drawable.skin_midnight_glass_orange)
        safeDecode("glass_green", R.drawable.skin_midnight_glass_green)
        safeDecode("glass_purple", R.drawable.skin_midnight_glass_purple)
        safeDecode("glass_pink", R.drawable.skin_midnight_glass_cyan)
        safeDecode("glass_red", R.drawable.skin_midnight_glass_red)
        safeDecode("glass_blue", R.drawable.skin_midnight_glass_blue)
        safeDecode("glass_cyan", R.drawable.skin_midnight_glass_cyan)

        // Custom 3D Cyber Void Color Variants
        safeDecode("cyber_yellow", R.drawable.skin_cyber_void_yellow)
        safeDecode("cyber_orange", R.drawable.skin_cyber_void_orange)
        safeDecode("cyber_green", R.drawable.skin_cyber_void_green)
        safeDecode("cyber_purple", R.drawable.skin_cyber_void_purple)
        safeDecode("cyber_pink", R.drawable.skin_cyber_void_cyan)
        safeDecode("cyber_red", R.drawable.skin_cyber_void_red)
        safeDecode("cyber_blue", R.drawable.skin_cyber_void_blue)
        safeDecode("cyber_cyan", R.drawable.skin_cyber_void_cyan)

        // Custom 3D Solar Flare Color Variants
        safeDecode("solar_yellow", R.drawable.skin_solar_flare_yellow)
        safeDecode("solar_orange", R.drawable.skin_solar_flare_orange)
        safeDecode("solar_green", R.drawable.skin_solar_flare_green)
        safeDecode("solar_purple", R.drawable.skin_solar_flare_purple)
        safeDecode("solar_pink", R.drawable.skin_solar_flare_cyan)
        safeDecode("solar_red", R.drawable.skin_solar_flare_red)
        safeDecode("solar_blue", R.drawable.skin_solar_flare_blue)
        safeDecode("solar_cyan", R.drawable.skin_solar_flare_cyan)
    }

    private fun loadBoosterIcons() {
        val options = BitmapFactory.Options().apply { inScaled = false }
        icEmpStrike = BitmapFactory.decodeResource(context.resources, R.drawable.ic_skill_emp_strike, options)
        icReroll = BitmapFactory.decodeResource(context.resources, R.drawable.ic_skill_reroll, options)
        icOverdrive = BitmapFactory.decodeResource(context.resources, R.drawable.ic_skill_overdrive, options)

        try {
            podLeft = BitmapFactory.decodeResource(context.resources, R.drawable.emitter_pod_left, options)
            podCenter = BitmapFactory.decodeResource(context.resources, R.drawable.emitter_pod_center, options)
            podRight = BitmapFactory.decodeResource(context.resources, R.drawable.emitter_pod_right, options)
        } catch (e: Exception) {
            Log.e("BlockTextureCache", "Failed to decode emitter pods", e)
        }
    }

    private fun getLuminanceFilter(colorInt: Int): ColorMatrixColorFilter {
        return luminanceFilterMap.getOrPut(colorInt) {
            val r = Color.red(colorInt) / 255f
            val g = Color.green(colorInt) / 255f
            val b = Color.blue(colorInt) / 255f

            // Rec. 709 Luminance Matrix:
            // Converts texture color to luminance, then tints it with target neon color.
            val matrix = ColorMatrix(
                floatArrayOf(
                    0.2126f * r, 0.7152f * r, 0.0722f * r, 0f, 0f,
                    0.2126f * g, 0.7152f * g, 0.0722f * g, 0f, 0f,
                    0.2126f * b, 0.7152f * b, 0.0722f * b, 0f, 0f,
                    0f,          0f,          0f,          1f, 0f
                )
            )
            ColorMatrixColorFilter(matrix)
        }
    }

    private fun progressiveDownscale(raw: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
        val w = targetWidth.coerceAtLeast(1)
        val h = targetHeight.coerceAtLeast(1)
        if (raw.width <= w * 2 && raw.height <= h * 2) {
            return Bitmap.createScaledBitmap(raw, w, h, true).also {
                it.setHasMipMap(true)
            }
        }
        var current = raw
        var curW = raw.width
        var curH = raw.height
        while (curW / 2 > w && curH / 2 > h) {
            val nextW = (curW / 2).coerceAtLeast(w)
            val nextH = (curH / 2).coerceAtLeast(h)
            val next = Bitmap.createScaledBitmap(current, nextW, nextH, true)
            if (current !== raw && !current.isRecycled) {
                current.recycle()
            }
            current = next
            curW = nextW
            curH = nextH
        }
        val finalBmp = if (curW == w && curH == h) {
            current
        } else {
            Bitmap.createScaledBitmap(current, w, h, true).also {
                if (current !== raw && !current.isRecycled) {
                    current.recycle()
                }
            }
        }
        finalBmp.setHasMipMap(true)
        return finalBmp
    }

    fun refreshCache(cellSizePx: Int, themeKey: String) {
        if (cellSizePx <= 0) return
        if (rawSkinMap.isEmpty()) {
            loadRawBitmaps()
            loadBoosterIcons()
        }
        if (currentBoardCellPx == cellSizePx && scaledBoardCache.isNotEmpty()) return

        currentBoardCellPx = cellSizePx
        currentDockCellPx = (cellSizePx * 0.58f).toInt().coerceAtLeast(1)

        bitmapShaderCache.clear()
        scaledBoardCache.values.forEach { if (!it.isRecycled) it.recycle() }
        scaledDockCache.values.forEach { if (!it.isRecycled) it.recycle() }
        scaledBoardCache.clear()
        scaledDockCache.clear()

        rawSkinMap.forEach { (key, raw) ->
            if (!raw.isRecycled) {
                scaledBoardCache[key] = progressiveDownscale(raw, currentBoardCellPx, currentBoardCellPx)
                scaledDockCache[key] = progressiveDownscale(raw, currentDockCellPx, currentDockCellPx)
            }
        }

        // Pre-scale special/relic assets
        val options = BitmapFactory.Options().apply { inScaled = false }
        fun loadAndScale(resId: Int, size: Int): Bitmap? {
            return try {
                BitmapFactory.decodeResource(context.resources, resId, options)?.let {
                    val scaled = progressiveDownscale(it, size, size)
                    if (scaled !== it && !it.isRecycled) it.recycle()
                    scaled
                }
            } catch (_: Exception) { null }
        }

        scaledCatalystBoard?.recycle()
        scaledWarpBoard?.recycle()
        scaledNovaCoreBoard?.recycle()
        scaledCircuitBoard?.recycle()
        scaledRelic1?.recycle()
        scaledRelic2?.recycle()
        scaledRelic3Locked?.recycle()
        scaledRelic3Unlocked?.recycle()
        scaledRelic4?.recycle()
        scaledRelic5?.recycle()
        scaledCoreIntactBoard?.recycle()
        scaledCoreCrackedBoard?.recycle()
        scaledInfectedBoard?.recycle()
        scaledStasisJammerBoard?.recycle()
        scaledPulseNodeBoard?.recycle()

        scaledCatalystBoard = loadAndScale(R.drawable.skin_catalyst_cross_block, currentBoardCellPx)
        scaledWarpBoard = loadAndScale(R.drawable.skin_warp_block, currentBoardCellPx)
        scaledNovaCoreBoard = loadAndScale(R.drawable.skin_catalyst_supernova_block, currentBoardCellPx)
        scaledCircuitBoard = loadAndScale(R.drawable.overlay_circuit_rim, currentBoardCellPx)
        scaledRelic1 = loadAndScale(R.drawable.relic_sec01_frag_0, currentBoardCellPx)
        scaledRelic2 = loadAndScale(R.drawable.relic_sec02_frag_0, currentBoardCellPx)
        scaledRelic3Locked = loadAndScale(R.drawable.relic_sec03_frag_0, currentBoardCellPx)
        scaledRelic3Unlocked = loadAndScale(R.drawable.relic_sec03_frag_0, currentBoardCellPx)
        scaledRelic4 = loadAndScale(R.drawable.relic_sec04_frag_0, currentBoardCellPx)
        scaledRelic5 = loadAndScale(R.drawable.relic_sec05_frag_0, currentBoardCellPx)
        scaledCoreIntactBoard = loadAndScale(R.drawable.skin_core_block, currentBoardCellPx)
        scaledCoreCrackedBoard = loadAndScale(R.drawable.skin_core_cracked, currentBoardCellPx)
        scaledInfectedBoard = loadAndScale(R.drawable.skin_infected_block, currentBoardCellPx)
        scaledStasisJammerBoard = loadAndScale(R.drawable.stasis_jammer, currentBoardCellPx)
        scaledPulseNodeBoard = loadAndScale(R.drawable.skin_pulse_node, currentBoardCellPx)

        scaledCatalystDock?.recycle()
        scaledWarpDock?.recycle()
        scaledNovaCoreDock?.recycle()
        scaledCircuitDock?.recycle()
        scaledInfectedDock?.recycle()
        scaledStasisJammerDock?.recycle()

        scaledCatalystDock = scaledCatalystBoard?.let { Bitmap.createScaledBitmap(it, currentDockCellPx, currentDockCellPx, true) }
        scaledWarpDock = scaledWarpBoard?.let { Bitmap.createScaledBitmap(it, currentDockCellPx, currentDockCellPx, true) }
        scaledNovaCoreDock = scaledNovaCoreBoard?.let { Bitmap.createScaledBitmap(it, currentDockCellPx, currentDockCellPx, true) }
        scaledCircuitDock = scaledCircuitBoard?.let { Bitmap.createScaledBitmap(it, currentDockCellPx, currentDockCellPx, true) }
        scaledInfectedDock = scaledInfectedBoard?.let { Bitmap.createScaledBitmap(it, currentDockCellPx, currentDockCellPx, true) }
        scaledStasisJammerDock = scaledStasisJammerBoard?.let { Bitmap.createScaledBitmap(it, currentDockCellPx, currentDockCellPx, true) }
    }

    private fun getHypercubeColorKey(tintColor: Int): String {
        if (tintColor == 0) return "hypercube_cyan"

        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)

        return when {
            // Orange (#FF9100 / #FF6D00)
            r > 200 && g in 90..155 && b < 100 -> "hypercube_orange"
            // Yellow (#FFD600)
            r > 200 && g > 160 && b < 120 -> "hypercube_yellow"
            // Green (#00FF66)
            r < 100 && g > 200 && b < 180 -> "hypercube_green"
            // Red / Crimson (#FF1744 / #FF0055)
            r > 200 && g < 80 && b < 100 -> "hypercube_red"
            // Pink / Rose (#FF4081)
            r > 200 && g < 100 && b in 100..180 -> "hypercube_pink"
            // Purple / Magenta (#EA80FC / #E040FB)
            r > 150 && g < 180 && b > 200 -> "hypercube_purple"
            // Blue (#2979FF)
            r < 100 && g < 180 && b > 200 -> "hypercube_blue"
            // Cyan / Default (#00E5FF)
            else -> "hypercube_cyan"
        }
    }

    fun drawCell(
        canvas: Canvas,
        rect: RectF,
        themeKey: String,
        cellValue: Int,
        tintColor: Int = 0,
        specialType: SpecialBlockType = SpecialBlockType.NONE,
        isDock: Boolean = false,
        alpha: Int = 255,
        now: Long = 0L
    ) {
        bitmapPaint.alpha = alpha
        
        // 1. Special Block Overrides
        when (specialType) {
            SpecialBlockType.CATALYST_CROSSHAIR -> {
                val bitmap = if (isDock) scaledCatalystDock else scaledCatalystBoard
                bitmap?.let {
                    drawAnimatedRelicBlock(canvas, rect, specialType, it, alpha, now)
                }
                return
            }
            SpecialBlockType.QUANTUM_WARP_VORTEX -> {
                val bitmap = if (isDock) scaledWarpDock else scaledWarpBoard
                bitmap?.let {
                    drawAnimatedRelicBlock(canvas, rect, specialType, it, alpha, now)
                }
                return
            }
            SpecialBlockType.NOVA_CORE_EXPLOSION -> {
                val bitmap = if (isDock) scaledNovaCoreDock else scaledNovaCoreBoard
                bitmap?.let {
                    drawAnimatedRelicBlock(canvas, rect, specialType, it, alpha, now)
                }
                return
            }
            SpecialBlockType.CIRCUIT_CONDUIT -> {
                val bitmap = if (isDock) scaledCircuitDock else scaledCircuitBoard
                bitmap?.let { 
                    bitmapPaint.colorFilter = null
                    canvas.drawBitmap(it, null, rect, bitmapPaint)
                    drawRainbowFrame(canvas, rect, now)
                }
                return
            }
            else -> {}
        }

        // 2. Infected Hazard
        if (cellValue == 9) {
            val bitmap = if (isDock) scaledInfectedDock else scaledInfectedBoard
            bitmap?.let { 
                bitmapPaint.colorFilter = null
                canvas.drawBitmap(it, null, rect, bitmapPaint) 
            }
            return
        }

        // 3. Themed Textured Block with Custom Variant or Luminance Tinting
        val cache = if (isDock) scaledDockCache else scaledBoardCache
        val canonical = ThemeNormalizer.normalize(themeKey)
        val effectiveKey = when (canonical) {
            ThemeNormalizer.SINGULARITY -> "singularity"
            ThemeNormalizer.SUPERNOVA -> "supernova"
            ThemeNormalizer.TESSERACT -> "tesseract"
            ThemeNormalizer.HYPERCUBE -> if (tintColor != 0) getHypercubeColorKey(tintColor) else canonical
            ThemeNormalizer.QUANTUM -> if (tintColor != 0) getQuantumColorKey(tintColor) else canonical
            ThemeNormalizer.VOID -> if (tintColor != 0) getVoidbornColorKey(tintColor) else canonical
            ThemeNormalizer.GLASS -> if (tintColor != 0) getGlassColorKey(tintColor) else canonical
            ThemeNormalizer.CYBER -> if (tintColor != 0) getCyberColorKey(tintColor) else canonical
            ThemeNormalizer.SOLAR -> if (tintColor != 0) getSolarColorKey(tintColor) else canonical
            else -> canonical
        }

        // On-demand lazy scaling safety net:
        if (!cache.containsKey(effectiveKey) && !cache.containsKey(canonical)) {
            val raw = rawSkinMap[effectiveKey] ?: rawSkinMap[canonical] ?: rawSkinMap[ThemeNormalizer.GLASS] ?: rawSkinMap.values.firstOrNull()
            if (raw != null && !raw.isRecycled) {
                val targetBoardPx = (if (currentBoardCellPx > 0) currentBoardCellPx else rect.width().toInt()).coerceAtLeast(1)
                val targetDockPx = (if (currentDockCellPx > 0) currentDockCellPx else (rect.width() * 0.58f).toInt()).coerceAtLeast(1)
                scaledBoardCache[effectiveKey] = progressiveDownscale(raw, targetBoardPx, targetBoardPx)
                scaledDockCache[effectiveKey] = progressiveDownscale(raw, targetDockPx, targetDockPx)
            }
        }

        val bitmap = cache[effectiveKey] ?: cache[canonical] ?: cache["glass_cyan"] ?: cache[ThemeNormalizer.GLASS] ?: cache.values.firstOrNull() ?: return

        var drawnWithShader = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            val runtimeShader = when (canonical) {
                ThemeNormalizer.SINGULARITY -> {
                    if (singularityRuntimeShader == null) {
                        try {
                            singularityRuntimeShader = RuntimeShader(CyberSkinShaders.SINGULARITY_AGSL)
                        } catch (e: Exception) {
                            Log.e("BlockTextureCache", "Failed compiling SINGULARITY shader", e)
                        }
                    }
                    singularityRuntimeShader as? RuntimeShader
                }
                ThemeNormalizer.SUPERNOVA -> {
                    if (supernovaRuntimeShader == null) {
                        try {
                            supernovaRuntimeShader = RuntimeShader(CyberSkinShaders.SUPERNOVA_AGSL)
                        } catch (e: Exception) {
                            Log.e("BlockTextureCache", "Failed compiling SUPERNOVA shader", e)
                        }
                    }
                    supernovaRuntimeShader as? RuntimeShader
                }
                ThemeNormalizer.TESSERACT -> {
                    if (tesseractRuntimeShader == null) {
                        try {
                            tesseractRuntimeShader = RuntimeShader(CyberSkinShaders.TESSERACT_AGSL)
                        } catch (e: Exception) {
                            Log.e("BlockTextureCache", "Failed compiling TESSERACT shader", e)
                        }
                    }
                    tesseractRuntimeShader as? RuntimeShader
                }
                else -> null
            }

            if (runtimeShader != null) {
                val bitmapShader = bitmapShaderCache.getOrPut(bitmap) {
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                tempMatrix.reset()
                tempMatrix.setScale(rect.width() / bitmap.width.toFloat(), rect.height() / bitmap.height.toFloat())
                bitmapShader.setLocalMatrix(tempMatrix)

                runtimeShader.setInputShader("uContent", bitmapShader)
                runtimeShader.setFloatUniform("uResolution", rect.width(), rect.height())
                val timeWrapMs = (2.0 * Math.PI * 10000.0).toLong() // 62831853 ms (~17.45h), exact 2000*PI multiple for zero-discontinuity phase loop
                runtimeShader.setFloatUniform("uTime", (now % timeWrapMs) / 1000f)

                shaderPaint.shader = runtimeShader
                if (canonical == ThemeNormalizer.SUPERNOVA || canonical == ThemeNormalizer.SINGULARITY || canonical == ThemeNormalizer.TESSERACT) {
                    runtimeShader.setFloatUniform("uHasTint", if (tintColor != 0) 1f else 0f)
                    val red = Color.red(tintColor) / 255f
                    val green = Color.green(tintColor) / 255f
                    val blue = Color.blue(tintColor) / 255f
                    runtimeShader.setFloatUniform("uTintColor", red, green, blue)
                    shaderPaint.colorFilter = null
                } else if (tintColor != 0) {
                    shaderPaint.colorFilter = getLuminanceFilter(tintColor)
                } else {
                    shaderPaint.colorFilter = null
                }

                shaderPaint.alpha = alpha
                tempLocalRect.set(0f, 0f, rect.width(), rect.height())
                canvas.withSave {
                    translate(rect.left, rect.top)
                    drawRoundRect(tempLocalRect, 4f * density, 4f * density, shaderPaint)
                }
                shaderPaint.shader = null
                shaderPaint.colorFilter = null
                drawnWithShader = true
            }
        }

        if (!drawnWithShader) {
            if (canonical == ThemeNormalizer.SINGULARITY || canonical == ThemeNormalizer.SUPERNOVA || canonical == ThemeNormalizer.TESSERACT) {
                if (tintColor != 0) {
                    bitmapPaint.colorFilter = getLuminanceFilter(tintColor)
                } else {
                    bitmapPaint.colorFilter = null
                }
            } else if (canonical == ThemeNormalizer.HYPERCUBE || canonical == ThemeNormalizer.QUANTUM || canonical == ThemeNormalizer.VOID || canonical == ThemeNormalizer.GLASS || canonical == ThemeNormalizer.CYBER || canonical == ThemeNormalizer.SOLAR) {
                bitmapPaint.colorFilter = null
            } else if (tintColor != 0) {
                bitmapPaint.colorFilter = getLuminanceFilter(tintColor)
            } else {
                bitmapPaint.colorFilter = null
            }

            canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
        }

        bitmapPaint.colorFilter = null
        bitmapPaint.alpha = 255
    }

    /**
     * Renders an armed Pulse Node using `drawable-nodpi/skin_pulse_node.webp` and `PULSE_NODE_AGSL`
     * on API 33+ hardware-accelerated canvases, with clean scaled bitmap fallback on older APIs.
     */
    fun drawPulseNode(
        canvas: Canvas,
        rect: RectF,
        now: Long,
        chargeLevel: Float = 0.5f,
        alpha: Int = 255
    ) {
        if (scaledPulseNodeBoard == null || scaledPulseNodeBoard?.isRecycled == true) {
            val targetPx = (if (currentBoardCellPx > 0) currentBoardCellPx else rect.width().toInt()).coerceAtLeast(1)
            try {
                val opts = BitmapFactory.Options().apply { inScaled = false }
                BitmapFactory.decodeResource(context.resources, R.drawable.skin_pulse_node, opts)?.let { raw ->
                    val scaled = Bitmap.createScaledBitmap(raw, targetPx, targetPx, true)
                    if (scaled != raw) raw.recycle()
                    scaledPulseNodeBoard = scaled
                }
            } catch (e: Exception) {
                Log.e("BlockTextureCache", "Failed loading skin_pulse_node", e)
            }
        }

        val bitmap = scaledPulseNodeBoard?.takeIf { !it.isRecycled } ?: return
        var drawnWithShader = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            if (pulseNodeRuntimeShader == null) {
                try {
                    pulseNodeRuntimeShader = RuntimeShader(CyberSkinShaders.PULSE_NODE_AGSL)
                } catch (e: Exception) {
                    Log.e("BlockTextureCache", "Failed compiling PULSE_NODE_AGSL shader", e)
                }
            }
            val runtimeShader = pulseNodeRuntimeShader as? RuntimeShader
            if (runtimeShader != null && rect.width() > 1f && rect.height() > 1f) {
                val bitmapShader = bitmapShaderCache.getOrPut(bitmap) {
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                tempMatrix.reset()
                tempMatrix.setScale(
                    rect.width() / bitmap.width.toFloat().coerceAtLeast(1f),
                    rect.height() / bitmap.height.toFloat().coerceAtLeast(1f)
                )
                bitmapShader.setLocalMatrix(tempMatrix)

                val timeWrapMs = (2.0 * Math.PI * 10000.0).toLong()
                runtimeShader.setInputShader("uContent", bitmapShader)
                runtimeShader.setFloatUniform("uResolution", rect.width(), rect.height())
                runtimeShader.setFloatUniform("uTime", (now % timeWrapMs) / 1000f)
                runtimeShader.setFloatUniform("uCharge", chargeLevel.coerceIn(0f, 1f))

                shaderPaint.shader = runtimeShader
                shaderPaint.colorFilter = null
                shaderPaint.alpha = alpha
                tempLocalRect.set(0f, 0f, rect.width(), rect.height())
                canvas.withSave {
                    translate(rect.left, rect.top)
                    drawRoundRect(tempLocalRect, 4f * density, 4f * density, shaderPaint)
                }
                shaderPaint.shader = null
                shaderPaint.alpha = 255
                drawnWithShader = true
            }
        }

        if (!drawnWithShader) {
            bitmapPaint.colorFilter = null
            bitmapPaint.alpha = alpha
            canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
            bitmapPaint.alpha = 255
        }
    }

    /**
     * Renders Relic skill block skins with live API 33+ AGSL animations in the dock, while dragging,
     * and during lock-on, with a smooth pulsing vector rim fallback on older Android versions.
     */
    private fun drawAnimatedRelicBlock(
        canvas: Canvas,
        rect: RectF,
        specialType: SpecialBlockType,
        bitmap: Bitmap,
        alpha: Int,
        now: Long
    ) {
        if (bitmap.isRecycled) return
        var drawnWithShader = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            canvas.isHardwareAccelerated &&
            rect.width() > 1f &&
            rect.height() > 1f
        ) {
            val runtimeShader: RuntimeShader? = when (specialType) {
                SpecialBlockType.QUANTUM_WARP_VORTEX -> {
                    if (relicWarpRuntimeShader == null) {
                        relicWarpRuntimeShader = runCatching { RuntimeShader(CyberSkinShaders.RELIC_WARP_BLOCK_AGSL) }.getOrNull()
                    }
                    relicWarpRuntimeShader as? RuntimeShader
                }
                SpecialBlockType.CATALYST_CROSSHAIR -> {
                    if (relicSolarRuntimeShader == null) {
                        relicSolarRuntimeShader = runCatching { RuntimeShader(CyberSkinShaders.RELIC_SOLAR_BLOCK_AGSL) }.getOrNull()
                    }
                    relicSolarRuntimeShader as? RuntimeShader
                }
                SpecialBlockType.NOVA_CORE_EXPLOSION -> {
                    if (relicNovaRuntimeShader == null) {
                        relicNovaRuntimeShader = runCatching { RuntimeShader(CyberSkinShaders.RELIC_NOVA_BLOCK_AGSL) }.getOrNull()
                    }
                    relicNovaRuntimeShader as? RuntimeShader
                }
                else -> null
            }

            if (runtimeShader != null) {
                val bitmapShader = bitmapShaderCache.getOrPut(bitmap) {
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                }
                tempMatrix.reset()
                tempMatrix.setScale(
                    rect.width() / bitmap.width.toFloat().coerceAtLeast(1f),
                    rect.height() / bitmap.height.toFloat().coerceAtLeast(1f)
                )
                bitmapShader.setLocalMatrix(tempMatrix)

                val timeWrapMs = (2.0 * Math.PI * 10000.0).toLong()
                runtimeShader.setInputShader("uContent", bitmapShader)
                runtimeShader.setFloatUniform("uResolution", rect.width(), rect.height())
                runtimeShader.setFloatUniform("uTime", (now % timeWrapMs) / 1000f)

                shaderPaint.shader = runtimeShader
                shaderPaint.colorFilter = null
                shaderPaint.alpha = alpha
                tempLocalRect.set(0f, 0f, rect.width(), rect.height())
                canvas.withSave {
                    translate(rect.left, rect.top)
                    drawRoundRect(tempLocalRect, 4f * density, 4f * density, shaderPaint)
                }
                shaderPaint.shader = null
                shaderPaint.alpha = 255
                drawnWithShader = true
            }
        }

        if (!drawnWithShader) {
            bitmapPaint.colorFilter = null
            bitmapPaint.alpha = alpha
            canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
            bitmapPaint.alpha = 255

            val pulse = (0.5 + 0.5 * sin(now / 180.0)).toFloat()
            val rimColor = when (specialType) {
                SpecialBlockType.QUANTUM_WARP_VORTEX -> Color.parseColor("#00E5FF")
                SpecialBlockType.CATALYST_CROSSHAIR -> Color.parseColor("#FFD600")
                SpecialBlockType.NOVA_CORE_EXPLOSION -> Color.parseColor("#FF0055")
                else -> Color.WHITE
            }
            relicFallbackRimPaint.color = rimColor
            relicFallbackRimPaint.alpha = ((95 + 115 * pulse) * (alpha / 255f)).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, 4f * density, 4f * density, relicFallbackRimPaint)
        }
    }

    private fun getCyberColorKey(tintColor: Int): String {
        if (tintColor == 0) return "cyber_green"

        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)

        return when {
            r > 200 && g in 90..155 && b < 100 -> "cyber_orange"
            r > 200 && g > 160 && b < 120 -> "cyber_yellow"
            r < 100 && g > 200 && b < 180 -> "cyber_green"
            r > 200 && g < 80 && b < 100 -> "cyber_red"
            r > 200 && g < 100 && b in 100..180 -> "cyber_pink"
            r > 150 && g < 180 && b > 200 -> "cyber_purple"
            r < 100 && g < 180 && b > 200 -> "cyber_blue"
            else -> "cyber_cyan"
        }
    }

    private fun getSolarColorKey(tintColor: Int): String {
        if (tintColor == 0) return "solar_orange"

        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)

        return when {
            r > 200 && g in 90..155 && b < 100 -> "solar_orange"
            r > 200 && g > 160 && b < 120 -> "solar_yellow"
            r < 100 && g > 200 && b < 180 -> "solar_green"
            r > 200 && g < 80 && b < 100 -> "solar_red"
            r > 200 && g < 100 && b in 100..180 -> "solar_pink"
            r > 150 && g < 180 && b > 200 -> "solar_purple"
            r < 100 && g < 180 && b > 200 -> "solar_blue"
            else -> "solar_cyan"
        }
    }

    private fun getGlassColorKey(tintColor: Int): String {
        if (tintColor == 0) return "glass_cyan"

        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)

        return when {
            r > 200 && g in 90..155 && b < 100 -> "glass_orange"
            r > 200 && g > 160 && b < 120 -> "glass_yellow"
            r < 100 && g > 200 && b < 180 -> "glass_green"
            r > 200 && g < 80 && b < 100 -> "glass_red"
            r > 200 && g < 100 && b in 100..180 -> "glass_pink"
            r > 150 && g < 180 && b > 200 -> "glass_purple"
            r < 100 && g < 180 && b > 200 -> "glass_blue"
            else -> "glass_cyan"
        }
    }

    private fun getVoidbornColorKey(tintColor: Int): String {
        if (tintColor == 0) return "void_purple"

        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)

        return when {
            r > 200 && g in 90..155 && b < 100 -> "void_orange"
            r > 200 && g > 160 && b < 120 -> "void_yellow"
            r < 100 && g > 200 && b < 180 -> "void_green"
            r > 200 && g < 80 && b < 100 -> "void_red"
            r > 200 && g < 100 && b in 100..180 -> "void_pink"
            r > 150 && g < 180 && b > 200 -> "void_purple"
            r < 100 && g < 160 && b > 200 -> "void_blue"
            else -> "void_cyan"
        }
    }

    private fun getQuantumColorKey(tintColor: Int): String {
        if (tintColor == 0) return "quantum_cyan"

        val r = Color.red(tintColor)
        val g = Color.green(tintColor)
        val b = Color.blue(tintColor)

        return when {
            r > 200 && g in 90..155 && b < 100 -> "quantum_orange"
            r > 200 && g > 160 && b < 120 -> "quantum_yellow"
            r < 100 && g > 200 && b < 180 -> "quantum_green"
            r > 200 && g < 80 && b < 100 -> "quantum_red"
            r > 200 && g < 100 && b in 100..180 -> "quantum_pink"
            r > 150 && g < 180 && b > 200 -> "quantum_purple"
            r < 100 && g < 180 && b > 200 -> "quantum_blue"
            else -> "quantum_cyan"
        }
    }

    fun drawCellWithMatrix(
        canvas: Canvas,
        matrix: Matrix,
        themeKey: String,
        tintColor: Int,
        alpha: Int,
        specialType: SpecialBlockType = SpecialBlockType.NONE,
        now: Long = 0L
    ) {
        val canonical = ThemeNormalizer.normalize(themeKey)
        val effectiveKey = when (canonical) {
            ThemeNormalizer.HYPERCUBE -> getHypercubeColorKey(tintColor)
            ThemeNormalizer.QUANTUM -> getQuantumColorKey(tintColor)
            ThemeNormalizer.VOID -> getVoidbornColorKey(tintColor)
            ThemeNormalizer.GLASS -> getGlassColorKey(tintColor)
            ThemeNormalizer.CYBER -> getCyberColorKey(tintColor)
            ThemeNormalizer.SOLAR -> getSolarColorKey(tintColor)
            else -> canonical
        }

        val bitmap = when (specialType) {
            SpecialBlockType.CATALYST_CROSSHAIR -> scaledCatalystBoard
            SpecialBlockType.QUANTUM_WARP_VORTEX -> scaledWarpBoard
            SpecialBlockType.NOVA_CORE_EXPLOSION -> scaledNovaCoreBoard
            SpecialBlockType.CIRCUIT_CONDUIT -> scaledCircuitBoard
            else -> scaledBoardCache[effectiveKey] ?: scaledBoardCache[canonical] ?: scaledBoardCache[ThemeNormalizer.GLASS]
        } ?: return

        if (specialType == SpecialBlockType.CATALYST_CROSSHAIR ||
            specialType == SpecialBlockType.QUANTUM_WARP_VORTEX ||
            specialType == SpecialBlockType.NOVA_CORE_EXPLOSION
        ) {
            tempMatrixCellRect.set(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
            canvas.withSave {
                concat(matrix)
                drawAnimatedRelicBlock(this, tempMatrixCellRect, specialType, bitmap, alpha, now)
            }
            bitmapPaint.colorFilter = null
            bitmapPaint.alpha = 255
            return
        }

        bitmapPaint.alpha = alpha
        if (canonical == ThemeNormalizer.HYPERCUBE || canonical == ThemeNormalizer.QUANTUM || canonical == ThemeNormalizer.VOID || canonical == ThemeNormalizer.GLASS || canonical == ThemeNormalizer.CYBER || canonical == ThemeNormalizer.SOLAR) {
            bitmapPaint.colorFilter = null
        } else if (specialType == SpecialBlockType.NONE && tintColor != 0) {
            bitmapPaint.colorFilter = getLuminanceFilter(tintColor)
        } else {
            bitmapPaint.colorFilter = null
        }

        canvas.drawBitmap(bitmap, matrix, bitmapPaint)
        
        if (specialType == SpecialBlockType.CIRCUIT_CONDUIT) {
            val rect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
            val saveCount = canvas.save()
            canvas.concat(matrix)
            drawRainbowFrame(canvas, rect, now)
            canvas.restoreToCount(saveCount)
        }

        bitmapPaint.colorFilter = null
        bitmapPaint.alpha = 255
    }

    fun drawAdventureCore(
        canvas: Canvas,
        rect: RectF,
        coreKind: CoreKind,
        coreIntegrity: CoreIntegrity?,
        isInvulnerable: Boolean
    ) {
        val bitmap = when (coreKind) {
            CoreKind.CYAN_REACTOR -> scaledRelic1
            CoreKind.AMBER_FURNACE, CoreKind.THERMAL_CATALYST -> scaledRelic2
            CoreKind.CRIMSON_CIPHER_LOCKED -> scaledRelic3Locked
            CoreKind.CRIMSON_CIPHER_EXPOSED -> scaledRelic3Unlocked
            CoreKind.EMERALD_CONDUIT -> scaledRelic4
            CoreKind.PURPLE_SINGULARITY -> scaledRelic5
            else -> if (coreIntegrity == CoreIntegrity.CRACKED) scaledCoreCrackedBoard else scaledCoreIntactBoard
        } ?: return

        bitmapPaint.colorFilter = null
        canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
    }

    fun getAugmentIcon(@DrawableRes resId: Int, targetSizePx: Int): Bitmap? {
        return augmentIconCache.getOrPut(resId) {
            val options = BitmapFactory.Options().apply { inScaled = false }
            val src = BitmapFactory.decodeResource(context.resources, resId, options) ?: return null
            val scaled = Bitmap.createScaledBitmap(src, targetSizePx, targetSizePx, true)
            if (scaled != src) src.recycle()
            scaled
        }
    }

    private val blockRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }

    private fun drawBlockRimAndBorder(canvas: Canvas, rect: RectF, canonical: String, tintColor: Int, alpha: Int) {
        val rimColor = if (tintColor != 0) {
            tintColor
        } else {
            when (canonical) {
                ThemeNormalizer.SINGULARITY -> Color.parseColor("#00E5FF")
                ThemeNormalizer.SUPERNOVA -> Color.parseColor("#FFD600")
                ThemeNormalizer.TESSERACT -> Color.parseColor("#D500F9")
                ThemeNormalizer.VOID -> Color.parseColor("#AB47BC")
                ThemeNormalizer.HYPERCUBE -> Color.parseColor("#00E5FF")
                ThemeNormalizer.QUANTUM -> Color.parseColor("#00E5FF")
                else -> Color.parseColor("#1B2A40")
            }
        }

        blockRimPaint.color = rimColor
        blockRimPaint.alpha = (alpha * 0.85f).toInt()
        canvas.drawRoundRect(rect, 4f * density, 4f * density, blockRimPaint)
    }

    private fun drawRainbowFrame(canvas: Canvas, rect: RectF, now: Long) {
        val hue = (now % 2000L) / 2000f * 360f
        val color = Color.HSVToColor(floatArrayOf(hue, 0.9f, 1.0f))
        rainbowGlowPaint.color = color
        rainbowGlowPaint.alpha = 140
        canvas.drawRoundRect(rect, 4f * density, 4f * density, rainbowGlowPaint)
        rainbowRimPaint.color = color
        rainbowRimPaint.alpha = 255
        canvas.drawRoundRect(rect, 4f * density, 4f * density, rainbowRimPaint)
    }

    fun prepareDimensions(cellSize: Int, dockCellSize: Int) {
        refreshCache(cellSize, "glass")
    }

    fun recycle() {
        bitmapShaderCache.clear()
        scaledBoardCache.values.forEach { if (!it.isRecycled) it.recycle() }
        scaledDockCache.values.forEach { if (!it.isRecycled) it.recycle() }
        rawSkinMap.values.forEach { if (!it.isRecycled) it.recycle() }
        augmentIconCache.values.forEach { if (!it.isRecycled) it.recycle() }
        scaledBoardCache.clear()
        scaledDockCache.clear()
        rawSkinMap.clear()
        augmentIconCache.clear()

        listOf(
            scaledCatalystBoard, scaledCatalystDock,
            scaledWarpBoard, scaledWarpDock,
            scaledNovaCoreBoard, scaledNovaCoreDock,
            scaledCircuitBoard, scaledCircuitDock,
            scaledRelic1, scaledRelic2, scaledRelic3Locked, scaledRelic3Unlocked, scaledRelic4, scaledRelic5,
            scaledCoreIntactBoard, scaledCoreCrackedBoard,
            scaledInfectedBoard, scaledInfectedDock,
            scaledStasisJammerBoard, scaledStasisJammerDock,
            scaledPulseNodeBoard,
            icEmpStrike, icReroll, icOverdrive,
            podLeft, podCenter, podRight
        ).forEach { bmp ->
            if (bmp != null && !bmp.isRecycled) bmp.recycle()
        }

        scaledCatalystBoard = null; scaledCatalystDock = null
        scaledWarpBoard = null; scaledWarpDock = null
        scaledNovaCoreBoard = null; scaledNovaCoreDock = null
        scaledCircuitBoard = null; scaledCircuitDock = null
        scaledRelic1 = null; scaledRelic2 = null
        scaledRelic3Locked = null; scaledRelic3Unlocked = null
        scaledRelic4 = null; scaledRelic5 = null
        scaledCoreIntactBoard = null; scaledCoreCrackedBoard = null
        scaledInfectedBoard = null; scaledInfectedDock = null
        scaledStasisJammerBoard = null; scaledStasisJammerDock = null
        scaledPulseNodeBoard = null
        pulseNodeRuntimeShader = null
        icEmpStrike = null; icReroll = null; icOverdrive = null
        podLeft = null; podCenter = null; podRight = null
        currentBoardCellPx = 0
        currentDockCellPx = 0
    }
}
