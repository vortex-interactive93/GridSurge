package com.example.gridsurge.game.render

import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.SystemClock
import com.example.gridsurge.game.render.shaders.CyberSkinShaders
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withSave
import com.example.gridsurge.features.adventure.model.*
import com.example.gridsurge.features.adventure.rendering.*
import com.example.gridsurge.game.blitz.TimeBlitzEngine
import com.example.gridsurge.game.fx.*
import com.example.gridsurge.game.glitch.GlitchEngine
import com.example.gridsurge.game.glitch.InfectionPhase
import com.example.gridsurge.game.juice.DangerLevel
import com.example.gridsurge.game.model.*
import com.example.gridsurge.game.particle.CyberParticleSystem
import com.example.gridsurge.core.CellType
import com.example.gridsurge.core.ComboState
import com.example.gridsurge.core.GridEngine
import com.example.gridsurge.game.blitz.model.BlitzTerminalSequenceState
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

import com.example.gridsurge.game.engine.SpecialBlockSolver
import com.example.gridsurge.game.glitch.model.ActiveAnomalyNode
import com.example.gridsurge.game.glitch.model.AnomalyCellPhase
import com.example.gridsurge.game.glitch.model.AnomalyStage
import com.example.gridsurge.game.glitch.model.CatalystStatus
import com.example.gridsurge.game.glitch.model.GlitchCatalyst
import com.example.gridsurge.game.glitch.model.StagedGlitchBlock
import com.example.gridsurge.game.glitch.render.StagedAnomalyBitmapRenderer
import java.util.Locale

data class MilestoneBannerState(
    var text: String,
    var color: Int,
    var startTimeMs: Long,
    val durationMs: Long,
    var isActive: Boolean
)

class MasterRenderer(
    private val context: Context,
    private val density: Float
) {
    // --- Paints ---
    private val scrimBackplatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#F2040711".toColorInt()
        style = Paint.Style.FILL
    }
    private val scrimBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#1C2C4A".toColorInt()
        strokeWidth = 2.5f * density
        style = Paint.Style.STROKE
    }
    private val socketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#0A0F1D".toColorInt()
        style = Paint.Style.FILL
    }
    private val socketBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#152238".toColorInt()
        strokeWidth = 1.5f * density
        style = Paint.Style.STROKE
    }
    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = "#3300E5FF".toColorInt()
        strokeWidth = 1f * density
        style = Paint.Style.STROKE
    }
    private val gradientBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2.5f * density
        style = Paint.Style.STROKE
    }
    private val gradientBorderGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 6f * density
        style = Paint.Style.STROKE
        maskFilter = BlurMaskFilter(4f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val cellCornerTickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1f * density
        style = Paint.Style.STROKE
    }
    private val radarReticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.2f * density
        style = Paint.Style.STROKE
    }
    private val sheenPath = Path()
    private val holoBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val holoTracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private val holoNodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dockPadFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xD9080D1A.toInt() // Dark translucent cyber glass fill
        style = Paint.Style.FILL
    }
    private val dockPadBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x4400E5FF.toInt() // Thin subtle cyan rim
        strokeWidth = 1.2f * density
        style = Paint.Style.STROKE
    }
    private val dockPadCornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x8800E5FF.toInt() // Corner accent brackets
        strokeWidth = 2.0f * density
        style = Paint.Style.STROKE
    }
    private val ghostBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val ghostGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        maskFilter = BlurMaskFilter(3f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val ghostScanlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val ghostPath = Path()
    private val tempGhostPath = Path()

    private val holoTrackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val holoTrackBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val clearBeamCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
    }
    private val clearHeatFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val clearHeatBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val clearIntersectionCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val previewBadgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE6070D19.toInt()
        style = Paint.Style.FILL
    }
    private val previewBadgeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f * density
        maskFilter = BlurMaskFilter(3.5f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val previewBadgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
    }
    private val previewBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 12.5f * density
        textAlign = Paint.Align.CENTER
    }
    private val previewBadgePointerPath = Path()
    private val previewBadgeRect = RectF()
    private val previewBadgeSb = StringBuilder(32)
    private val previewBadgeChars = CharArray(32)
    private val comboTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val bufferPipFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bufferPipBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val countdownTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * density
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
        setShadowLayer(4f * density, 0f, 0f, "#00FF66".toColorInt())
    }
    private val countdownRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.5f * density
    }
    private val catalystBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#4DFFD600")
    }
    private val catalystBeamCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = Color.parseColor("#FFFFD600")
    }

    private val vortexOuterDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#00E5FF")
        pathEffect = DashPathEffect(floatArrayOf(12f * density, 8f * density), 0f)
    }
    private val vortexInnerDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = Color.parseColor("#EA80FC")
        pathEffect = DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
    }
    private val lockOnBracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#00E5FF")
    }
    private val amberLockOnBracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#FFD600")
    }
    private val chronoAimCellFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#00E5FF")
    }
    private val solarAimPulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FFF59D")
    }
    private val solarAimCellHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
    }

    private val solarGlowAmberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF6D00")
        maskFilter = BlurMaskFilter(16f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val solarGlowGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
        maskFilter = BlurMaskFilter(12f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val glitchEdgeCyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#00E5FF")
    }
    private val glitchEdgeCrimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#FF0055")
    }
    private val solarSparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
    }
    private val solarSegmentedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = Color.parseColor("#FFD600")
        pathEffect = DashPathEffect(floatArrayOf(12f * density, 8f * density), 0f)
    }

    private val novaGlowCrimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FF0055")
        maskFilter = BlurMaskFilter(16f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val novaGlowGoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD600")
        maskFilter = BlurMaskFilter(12f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val novaDashedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = Color.parseColor("#FF0055")
        pathEffect = DashPathEffect(floatArrayOf(12f * density, 8f * density), 0f)
    }
    private val novaPerimeterPath = Path()
    private val novaEdgeX1 = FloatArray(32)
    private val novaEdgeY1 = FloatArray(32)
    private val novaEdgeX2 = FloatArray(32)
    private val novaEdgeY2 = FloatArray(32)
    private val novaEdgeUsed = BooleanArray(32)

    private val novaPerimeterFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#20FF0055")
    }
    private val novaPerimeterGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        color = Color.parseColor("#FF0055")
        maskFilter = BlurMaskFilter(6f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val novaPerimeterRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#FF0055")
    }
    private val novaPerimeterInnerPulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = Color.parseColor("#FFD600")
    }
    private val crimsonLockOnBracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        color = Color.parseColor("#FF0055")
    }
    private val bullseyeReticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = Color.parseColor("#FFFFD600")
    }

    private val liveSwirlCyanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = Color.parseColor("#00E5FF")
        maskFilter = BlurMaskFilter(12f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val liveSwirlMagentaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#EA80FC")
        maskFilter = BlurMaskFilter(12f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val liveSparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val bossShieldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = Color.parseColor("#00E5FF")
    }
    private val bossShieldFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#4D00E5FF")
    }
    private val hazardLockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#99FF0055")
    }
    private val dangerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
    }
    private val milestoneBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E6040A17")
    }
    private val milestoneBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val milestoneGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        maskFilter = BlurMaskFilter(4f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val milestoneTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 13f * density
    }
    private val milestoneCornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }

    private val predictiveBeamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#4DFFD600")
    }
    private val predictiveBeamCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = Color.parseColor("#FFFFD600")
    }

    private val emblemPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val tetherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#00E5FF")
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    }
    private val tetherGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f * density
        strokeCap = Paint.Cap.ROUND
        color = 0xFF00B0FF.toInt()
        maskFilter = BlurMaskFilter(5f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val tetherCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
    }
    private var bossShieldRuntimeShader: Any? = null
    private val bossShieldShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempBossShieldRect = RectF()
    private val bossCoreEmblemPath = Path()

    private fun sectorBossColors(sectorId: Int): Pair<Int, Int> = when (sectorId) {
        2 -> 0xFFFF6D00.toInt() to 0xFFFFD600.toInt()
        3 -> 0xFFD500F9.toInt() to 0xFFFF4081.toInt()
        4 -> 0xFF00C853.toInt() to 0xFF00FF66.toInt()
        5 -> 0xFF7C4DFF.toInt() to 0xFFEA80FC.toInt()
        else -> 0xFF00B0FF.toInt() to 0xFF00E5FF.toInt()
    }
    private val tetherPath = Path()
    private val tempMilestoneRect = RectF()
    private val tempCellRect = RectF()
    private val tempLineRect = RectF()
    private val tempRectF = RectF()
    private val reusableBgRect = RectF()
    private val reusableRebootRect = RectF()
    private val reusableDangerRect = RectF()
    private val reusableFontMetrics = Paint.FontMetrics()
    private val tetherPathMeasure = PathMeasure()
    private val tetherPos = FloatArray(2)
    private val tetherDashIntervals = floatArrayOf(12f * density, 24f * density)

    private val socketBorderBossColor = Color.parseColor("#4DFF0000")
    private val socketBorderStdColor = "#152238".toColorInt()
    private val crosshairBossColor = Color.parseColor("#66FF0000")
    private val crosshairStdColor = "#3300E5FF".toColorInt()
    private val tickBossColor = Color.parseColor("#4DFF0000")
    private val tickStdColor = Color.parseColor("#3800E5FF")
    private val rebootAccentColor = Color.parseColor("#FF3D00")
    private val rebootScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC060A14")
        style = Paint.Style.FILL
    }
    private val rebootBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = rebootAccentColor
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        alpha = 220
    }

    private val sheenStops = floatArrayOf(0f, 0.35f, 0.45f, 0.55f, 0.65f, 1f)
    private val sheenColors = intArrayOf(
        0x00FFFFFF,
        0x00FFFFFF,
        0x1200E5FF.toInt(),
        0x2BFFFFFF.toInt(),
        0x00FFFFFF,
        0x00FFFFFF
    )
    private var cachedSheenLeft = Float.NaN
    private var cachedSheenTop = Float.NaN
    private var cachedSheenRight = Float.NaN
    private var cachedSheenBottom = Float.NaN
    private var cachedSheenShader: LinearGradient? = null

    private val borderStops = floatArrayOf(0f, 0.55f, 1f)
    private val borderColors = IntArray(3)
    private var cachedBorderLeft = Float.NaN
    private var cachedBorderTop = Float.NaN
    private var cachedBorderRight = Float.NaN
    private var cachedBorderC1 = 0
    private var cachedBorderC2 = 0
    private var cachedBorderC3 = 0
    private var cachedBorderShader: LinearGradient? = null

    private var cachedThemeKeyRaw: String? = null
    private var cachedThemeKeyLower: String = ""
    private var cachedGhostPieceColor: Int = 0
    private var cachedGhostColorFilter: PorterDuffColorFilter? = null

    val bossHudRenderer = BossHudRenderer(density)
    val blitzHudRenderer = TimeBlitzHudRenderer(density)
    val criticalVignetteRenderer = CriticalVignetteRenderer(density)
    val finaleRenderer = BlitzFinaleOverlayRenderer(density)
    val exhaustRenderer = OverdriveExhaustRenderer(density)
    val clashAttackEmitter = ClashAttackEmitterRenderer(density)
    val syncPreloaderRenderer = GridSyncPreloaderRenderer(density)
    val glitchFxRenderer = GlitchFxRenderer(density)
    val anomalyDiodeRenderer = AnomalyDiodeRenderer(density)
    val stagedAnomalyBitmapRenderer = StagedAnomalyBitmapRenderer(context, density)

    private val disabledSlotBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val pulseNodeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x5500E5FF
        maskFilter = BlurMaskFilter(5f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val pulseNodeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = 0xFFFFD600.toInt()
    }
    private val pulseNodeCrossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
        color = 0xFF00E5FF.toInt()
    }
    private val pulseNodeSocketFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        strokeCap = Paint.Cap.ROUND
        color = 0xFF00E5FF.toInt()
    }
    private val pulseNodeArmedBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = 0xFF00E5FF.toInt()
    }
    private val tempPulseBorderRect = RectF()
    private val reservePadBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
    }
    private val reserveBadgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = 8.5f * density
        textAlign = Paint.Align.CENTER
    }

    init {
        val size = (8 * density).toInt().coerceAtLeast(4)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 1.2f * density
            style = Paint.Style.STROKE
        }
        canvas.drawLine(0f, size.toFloat(), size.toFloat(), 0f, linePaint)
        canvas.drawLine(-1f, 1f, 1f, -1f, linePaint)
        canvas.drawLine(size - 1f, size + 1f, size + 1f, size - 1f, linePaint)

        ghostScanlinePaint.shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    fun render(
        canvas: Canvas,
        engine: GridEngine,
        adventureGrid: Array<Array<GridCell>>,
        hazardGrid: Array<Array<HazardCellState>>?,
        bossThreatState: BossThreatState,
        bossBattleState: BossBattleState,
        bossEngineState: BossBattleState,
        blitzEngine: TimeBlitzEngine,
        glitchEngine: GlitchEngine,
        dragState: DragState,
        boardRect: RectF,
        dockSlotBounds: Array<RectF>,
        dockShapes: Array<PolyShape?>,
        cellSize: Float,
        cellSpacing: Float,
        dockCellSizePx: Int,
        activeThemeKey: String,
        textureCache: BlockTextureCache,
        vfxPool: VfxPoolManager,
        vfxRenderer: VfxCanvasRenderer,
        spriteVfxEngine: OneShotSpriteVfxEngine,
        agslVfxEngine: AgslVectorVfxEngine,
        warpVortexFx: WarpVortexFxEngine,
        juiceFx: JuiceFxEngine,
        scorePopupManager: FloatingScoreManager,
        particleSystem: CyberParticleSystem,
        overdriveFx: OverdriveChassisFx,
        glitchSpriteVfx: GlitchSpriteVfx,
        sectorCoreRenderer: SectorCoreTextureRenderer,
        comboStreak: Int,
        comboState: ComboState,
        graceMovesRemaining: Int,
        maxGraceMoves: Int,
        activeAugments: List<NeuralAugment>,
        isAdventureModeActive: Boolean,
        isGlitchModeActive: Boolean,
        isTimeBlitzModeActive: Boolean,
        isClashModeActive: Boolean,
        isCurrentStageBoss: Boolean,
        trauma: Float,
        boardFillRatio: Float,
        activeMilestoneBanner: MilestoneBannerState,
        landingStartTimes: LongArray,
        canPieceFit: (List<PolyOffset>) -> Boolean,
        warpController: WarpBlockController,
        solarCrossLaserController: SolarCrossLaserController? = null,
        abyssalNovaController: AbyssalNovaController? = null,
        sectorId: Int = 1,
        now: Long,
        dt: Float,
        blitzTerminalSequenceState: BlitzTerminalSequenceState = BlitzTerminalSequenceState(),
        activePreloaderElapsedMs: Long = 0L,
        isRebootLockoutActive: Boolean = false,
        rebootTimerSec: Float = 0f,
        isReducedFlash: Boolean = false,
        wallClockNowMs: Long = SystemClock.uptimeMillis(),
        reserveSlotBounds: RectF? = null,
        reservedShape: PolyShape? = null,
        isReserveEnabled: Boolean = false,
        reserveCooldownRefills: Int = 0,
        isHoveringReserve: Boolean = false,
        reserveSwapAnimStartMs: Long = 0L,
        walkthroughStep: Int = 0
    ) {
        if (boardRect.width() <= 0 || boardRect.height() <= 0 || cellSize <= 0) return

        val isBossVulnerable = isAdventureModeActive && isCurrentStageBoss && bossBattleState.phase == BossPhase.OVERDRIVE_VULNERABLE
        val isFeverActive = isTimeBlitzModeActive && blitzEngine.isFeverActive
        val accentColor = resolveActiveAccentColor(
            isBossVulnerable = isBossVulnerable,
            isTimeBlitzModeActive = isTimeBlitzModeActive,
            isFeverActive = isFeverActive,
            isGlitchModeActive = isGlitchModeActive,
            isAdventureModeActive = isAdventureModeActive,
            sectorId = sectorId,
            activeThemeKey = activeThemeKey
        )

        if (trauma > 0f) {
            val shake = trauma * trauma
            val offsetX = 18f * shake * (Random.nextFloat() * 2f - 1f)
            val offsetY = 18f * shake * (Random.nextFloat() * 2f - 1f)
            val angle = 1.4f * shake * (Random.nextFloat() * 2f - 1f)
            canvas.save()
            canvas.translate(offsetX, offsetY)
            canvas.rotate(angle, canvas.width / 2f, canvas.height / 2f)
        }

        // --- LAYER 1: BACKGROUND ---
        drawBackgroundSockets(canvas, engine, boardRect, cellSize, cellSpacing, dockSlotBounds, isBossVulnerable, sectorId, activeThemeKey, isAdventureModeActive, isGlitchModeActive, isTimeBlitzModeActive, blitzEngine)
        agslVfxEngine.renderBoardRipples(canvas, boardRect)
        if (walkthroughStep in 1..2) {
            renderWalkthroughTargetBeacon(
                canvas = canvas,
                boardRect = boardRect,
                dockSlotBounds = dockSlotBounds,
                cellSize = cellSize,
                cellSpacing = cellSpacing,
                walkthroughStep = walkthroughStep,
                isDragging = dragState.isDragging,
                agslVfxEngine = agslVfxEngine,
                now = now
            )
        }

        // --- LAYER 2: GRID PROJECTIONS (Ghost, Holograms) ---
        if (dragState.isDragging && dragState.isValidPlacement) {
            drawGhostPreview(canvas, dragState, boardRect, cellSize, cellSpacing, now)
            drawHolographicTargetLines(canvas, dragState, boardRect, cellSize, cellSpacing, accentColor, agslVfxEngine, now)
            renderSpecialHoverIndicator(canvas, dragState, boardRect, cellSize, cellSpacing, engine, adventureGrid, isAdventureModeActive, now)
            
            if (isAdventureModeActive) {
                renderPredictiveBeams(canvas, dragState, adventureGrid, boardRect, cellSize, cellSpacing, now)
            }
        }

        // --- LAYER 3: SETTLED BLOCKS & CORES ---
        drawGridContent(canvas, engine, adventureGrid, boardRect, cellSize, cellSpacing, isGlitchModeActive, glitchEngine, activeThemeKey, textureCache, glitchSpriteVfx, isAdventureModeActive, sectorCoreRenderer, landingStartTimes, juiceFx, warpController, solarCrossLaserController, abyssalNovaController, now)

        // --- LAYER 4: IN-WORLD WORLD FX ---
        overdriveFx.renderOverdriveChassis(canvas, boardRect, comboStreak, now, dt)
        drawQuantumTethers(canvas, boardRect, cellSize, cellSpacing, isAdventureModeActive, isCurrentStageBoss, bossBattleState, adventureGrid, now, sectorId)
        
        vfxPool.render(canvas, vfxRenderer, now / 1000f)
        agslVfxEngine.render(canvas, now / 1000f)
        particleSystem.updateAndDraw(canvas, dt)
        warpVortexFx.render(canvas, now, cellSize)
        spriteVfxEngine.render(canvas, now)
        juiceFx.renderParticles(canvas)
        juiceFx.renderCorruptionPulses(canvas)
        juiceFx.renderNeonFractureFlash(canvas, boardRect, wallClockNowMs, isReducedFlash)
        if (isGlitchModeActive && glitchEngine.purity < 0.50f) {
            drawGlitchInstabilityBorder(canvas, boardRect, glitchEngine.purity, now)
        }

        // --- LAYER 5: BLOCK OVERLAYS ---
        drawHazards(canvas, boardRect, cellSize, cellSpacing, hazardGrid, textureCache, now)
        renderBossCoreShield(canvas, boardRect, cellSize, cellSpacing, isCurrentStageBoss, bossBattleState, now, sectorId)
        drawPulseNodes(canvas, engine, dragState, textureCache, boardRect, cellSize, cellSpacing, now)
        if (dragState.isDragging && dragState.isValidPlacement && dragState.totalLines > 0) {
            drawClearHeatMapOverlay(canvas, dragState, boardRect, cellSize, cellSpacing, accentColor, now)
        }

        // --- LAYER 6: FLOATING UI & HAND ---
        scorePopupManager.render(canvas, now)
        val hideComboForOverlay = activeMilestoneBanner.isActive ||
            (dragState.isDragging && dragState.isValidPlacement && dragState.totalLines > 0)
        drawComboIndicator(canvas, boardRect, comboStreak, comboState, graceMovesRemaining, maxGraceMoves, isClashModeActive, isTimeBlitzModeActive, now, hideComboForOverlay)
        drawDock(
            canvas = canvas,
            dockSlotBounds = dockSlotBounds,
            dockShapes = dockShapes,
            canPieceFit = canPieceFit,
            dockCellSizePx = dockCellSizePx,
            activeThemeKey = activeThemeKey,
            textureCache = textureCache,
            now = now,
            dragState = dragState,
            isRebootLockoutActive = isRebootLockoutActive,
            rebootTimerSec = rebootTimerSec,
            reserveSlotBounds = reserveSlotBounds,
            reservedShape = reservedShape,
            isReserveEnabled = isReserveEnabled,
            reserveCooldownRefills = reserveCooldownRefills,
            isHoveringReserve = isHoveringReserve,
            reserveSwapAnimStartMs = reserveSwapAnimStartMs,
            walkthroughStep = walkthroughStep
        )
        if (isRebootLockoutActive) {
            drawRebootOverlay(canvas, boardRect, rebootTimerSec)
        }
        recordAndDrawDragTrail(canvas, dragState, cellSize, cellSpacing, accentColor, agslVfxEngine)
        drawDragPiece(canvas, dragState, boardRect, cellSize, cellSpacing, activeThemeKey, textureCache, now)
        drawProjectedPreviewBadge(canvas, dragState, boardRect, cellSize, cellSpacing, accentColor)

        if (trauma > 0f) {
            canvas.restore()
        }

        // --- LAYER 7: HUD & SCREEN FX ---
        if (isCurrentStageBoss) {
            bossHudRenderer.renderBossHud(canvas, boardRect, bossEngineState, now, sectorId)
        }
        if (isTimeBlitzModeActive) {
            blitzHudRenderer.renderBlitzHud(canvas, boardRect, blitzEngine, now)
            criticalVignetteRenderer.updateDimensions(canvas.width.toFloat(), canvas.height.toFloat())
            criticalVignetteRenderer.renderVignette(canvas, blitzEngine.secondsRemaining, now)
            exhaustRenderer.updateAndRender(canvas, dt)
            finaleRenderer.renderFinaleSequence(canvas, boardRect, blitzTerminalSequenceState)
        }
        if (isClashModeActive) {
            clashAttackEmitter.updateAndRender(canvas, dt)
        }
        if (activePreloaderElapsedMs > 0L) {
            syncPreloaderRenderer.drawPreAdNotice(canvas, boardRect, activePreloaderElapsedMs)
        }
        if (isGlitchModeActive) {
            glitchFxRenderer.renderScreenGlitch(
                canvas = canvas,
                boardRect = boardRect,
                purity = glitchEngine.purity,
                trauma = trauma,
                now = now
            )
        }
        if (juiceFx.isGlitchActive()) {
            juiceFx.renderGlitchOverlay(canvas, canvas.width.toFloat(), canvas.height.toFloat())
        }

        renderMilestoneBanner(canvas, boardRect, activeMilestoneBanner, now)
        renderDangerVignette(canvas, boardRect, boardFillRatio, now, isReducedFlash)
    }

    private fun drawBackgroundSockets(
        canvas: Canvas,
        engine: GridEngine,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        dockSlotBounds: Array<RectF>,
        isBossVulnerable: Boolean,
        sectorId: Int = 1,
        activeThemeKey: String = "",
        isAdventureModeActive: Boolean = false,
        isGlitchModeActive: Boolean = false,
        isTimeBlitzModeActive: Boolean = false,
        blitzEngine: TimeBlitzEngine? = null
    ) {
        reusableBgRect.set(
            boardRect.left - 5f * density,
            boardRect.top - 5f * density,
            boardRect.right + 5f * density,
            boardRect.bottom + 5f * density
        )
        val frameRect = reusableBgRect

        // 1. Base Obsidian Backplate
        canvas.drawRoundRect(frameRect, 8f * density, 8f * density, scrimBackplatePaint)

        // 2. Glossy Glass Sheen Reflection Overlay (cached gradient)
        if (frameRect.width() > 0 && frameRect.height() > 0) {
            if (cachedSheenShader == null ||
                cachedSheenLeft != frameRect.left ||
                cachedSheenTop != frameRect.top ||
                cachedSheenRight != frameRect.right ||
                cachedSheenBottom != frameRect.bottom
            ) {
                cachedSheenLeft = frameRect.left
                cachedSheenTop = frameRect.top
                cachedSheenRight = frameRect.right
                cachedSheenBottom = frameRect.bottom
                cachedSheenShader = LinearGradient(
                    frameRect.right, frameRect.top,
                    frameRect.left, frameRect.bottom,
                    sheenColors,
                    sheenStops,
                    Shader.TileMode.CLAMP
                )
            }
            sheenPaint.shader = cachedSheenShader
            sheenPath.reset()
            sheenPath.addRoundRect(frameRect, 8f * density, 8f * density, Path.Direction.CW)
            canvas.withSave {
                clipPath(sheenPath)
                drawRect(frameRect, sheenPaint)
            }
        }

        // 3. Dynamic Sector-Themed Complementary Neon Gradient Grid Frame (zero Triple / String allocs)
        if (frameRect.width() > 0 && frameRect.height() > 0) {
            val c1: Int
            val c2: Int
            val c3: Int
            when {
                isBossVulnerable -> {
                    c1 = Color.RED; c2 = Color.YELLOW; c3 = Color.RED
                }
                isTimeBlitzModeActive && blitzEngine?.isFeverActive == true -> {
                    c1 = 0xFFFF1744.toInt(); c2 = 0xFFFFD600.toInt(); c3 = 0xFFFF9100.toInt()
                }
                isGlitchModeActive -> {
                    c1 = 0xFF00FF66.toInt(); c2 = 0xFFFFD600.toInt(); c3 = 0xFFFF0055.toInt()
                }
                isAdventureModeActive && sectorId == 2 -> {
                    c1 = 0xFFFFD600.toInt(); c2 = 0xFFFF6D00.toInt(); c3 = 0xFFFF1744.toInt()
                }
                isAdventureModeActive && sectorId == 3 -> {
                    c1 = 0xFFFF1744.toInt(); c2 = 0xFFD500F9.toInt(); c3 = 0xFFEA80FC.toInt()
                }
                isAdventureModeActive && sectorId == 4 -> {
                    c1 = 0xFF00E676.toInt(); c2 = 0xFF00E5FF.toInt(); c3 = 0xFF00B0FF.toInt()
                }
                isAdventureModeActive && sectorId == 5 -> {
                    c1 = 0xFFE040FB.toInt(); c2 = 0xFF651FFF.toInt(); c3 = 0xFF00E5FF.toInt()
                }
                isAdventureModeActive && sectorId == 1 -> {
                    c1 = 0xFF00E5FF.toInt(); c2 = 0xFF0088FF.toInt(); c3 = 0xFFEA80FC.toInt()
                }
                else -> {
                    if (cachedThemeKeyRaw != activeThemeKey) {
                        cachedThemeKeyRaw = activeThemeKey
                        cachedThemeKeyLower = activeThemeKey.lowercase(Locale.US)
                    }
                    val key = cachedThemeKeyLower
                    when {
                        key.contains("tesseract") || key.contains("apex") -> {
                            c1 = 0xFF00E5FF.toInt(); c2 = 0xFFE040FB.toInt(); c3 = 0xFF651FFF.toInt()
                        }
                        key.contains("supernova") -> {
                            c1 = 0xFFFFE57F.toInt(); c2 = 0xFFFF6D00.toInt(); c3 = 0xFFFF1744.toInt()
                        }
                        key.contains("singularity") -> {
                            c1 = 0xFF7C4DFF.toInt(); c2 = 0xFF00E5FF.toInt(); c3 = 0xFF304FFE.toInt()
                        }
                        key.contains("hypercube") || key.contains("prism") -> {
                            c1 = 0xFF00E5FF.toInt(); c2 = 0xFF00FFAA.toInt(); c3 = 0xFFEA80FC.toInt()
                        }
                        key.contains("quantum") -> {
                            c1 = 0xFF00E5FF.toInt(); c2 = 0xFF00BFA5.toInt(); c3 = 0xFF2979FF.toInt()
                        }
                        key.contains("solar") -> {
                            c1 = 0xFFFFD600.toInt(); c2 = 0xFFFF6D00.toInt(); c3 = 0xFFFF1744.toInt()
                        }
                        key.contains("void") -> {
                            c1 = 0xFFE040FB.toInt(); c2 = 0xFF651FFF.toInt(); c3 = 0xFF00E5FF.toInt()
                        }
                        key.contains("cyber") -> {
                            c1 = 0xFF00E676.toInt(); c2 = 0xFF00E5FF.toInt(); c3 = 0xFF00B0FF.toInt()
                        }
                        else -> {
                            c1 = 0xFF00E5FF.toInt(); c2 = 0xFF0088FF.toInt(); c3 = 0xFFEA80FC.toInt()
                        }
                    }
                }
            }

            if (cachedBorderShader == null ||
                cachedBorderLeft != frameRect.left ||
                cachedBorderRight != frameRect.right ||
                cachedBorderTop != frameRect.top ||
                cachedBorderC1 != c1 ||
                cachedBorderC2 != c2 ||
                cachedBorderC3 != c3
            ) {
                cachedBorderLeft = frameRect.left
                cachedBorderRight = frameRect.right
                cachedBorderTop = frameRect.top
                cachedBorderC1 = c1
                cachedBorderC2 = c2
                cachedBorderC3 = c3
                borderColors[0] = c1
                borderColors[1] = c2
                borderColors[2] = c3
                cachedBorderShader = LinearGradient(
                    frameRect.left, frameRect.top,
                    frameRect.right, frameRect.top,
                    borderColors,
                    borderStops,
                    Shader.TileMode.CLAMP
                )
            }
            gradientBorderPaint.shader = cachedBorderShader
            gradientBorderGlowPaint.shader = cachedBorderShader

            // Outer Neon Glow
            gradientBorderGlowPaint.alpha = when {
                isBossVulnerable -> 180
                isTimeBlitzModeActive && blitzEngine?.isFeverActive == true -> 210
                else -> 110
            }
            canvas.drawRoundRect(frameRect, 8f * density, 8f * density, gradientBorderGlowPaint)

            // Crisp Main Border
            gradientBorderPaint.alpha = 255
            canvas.drawRoundRect(frameRect, 8f * density, 8f * density, gradientBorderPaint)
        } else {
            val baseBorderColor = if (isBossVulnerable) Color.RED else 0xFF1C2C4A.toInt()
            scrimBorderPaint.color = baseBorderColor
            canvas.drawRoundRect(frameRect, 8f * density, 8f * density, scrimBorderPaint)
        }

        // 4. Empty Grid Cells with pre-parsed colors (zero Color.parseColor inside 8x8 loop)
        val tickLen = 3.5f * density
        val cornerOffset = 2.5f * density
        val resolvedSocketBorder = if (isBossVulnerable) socketBorderBossColor else socketBorderStdColor
        val resolvedCrosshairColor = if (isBossVulnerable) crosshairBossColor else crosshairStdColor
        val resolvedTickColor = if (isBossVulnerable) tickBossColor else tickStdColor

        socketBorderPaint.color = resolvedSocketBorder
        crosshairPaint.color = resolvedCrosshairColor
        cellCornerTickPaint.color = resolvedTickColor

        for (y in 0 until 8) {
            for (x in 0 until 8) {
                calculateCellRect(y, x, cellSize, cellSpacing, boardRect, tempCellRect)
                if (engine.getGridValue(x, y) == 0) {
                    canvas.drawRoundRect(tempCellRect, 6f * density, 6f * density, socketPaint)
                    canvas.drawRoundRect(tempCellRect, 6f * density, 6f * density, socketBorderPaint)

                    val cx = tempCellRect.centerX()
                    val cy = tempCellRect.centerY()
                    val len = 2.5f * density

                    // Center Plus Crosshair
                    canvas.drawLine(cx - len, cy, cx + len, cy, crosshairPaint)
                    canvas.drawLine(cx, cy - len, cx, cy + len, crosshairPaint)

                    // Micro Corner Ticks (`┌ ┐ └ ┘`)
                    val left = tempCellRect.left + cornerOffset
                    val right = tempCellRect.right - cornerOffset
                    val top = tempCellRect.top + cornerOffset
                    val bottom = tempCellRect.bottom - cornerOffset

                    canvas.drawLine(left, top, left + tickLen, top, cellCornerTickPaint)
                    canvas.drawLine(left, top, left, top + tickLen, cellCornerTickPaint)

                    canvas.drawLine(right, top, right - tickLen, top, cellCornerTickPaint)
                    canvas.drawLine(right, top, right, top + tickLen, cellCornerTickPaint)

                    canvas.drawLine(left, bottom, left + tickLen, bottom, cellCornerTickPaint)
                    canvas.drawLine(left, bottom, left, bottom - tickLen, cellCornerTickPaint)

                    canvas.drawLine(right, bottom, right - tickLen, bottom, cellCornerTickPaint)
                    canvas.drawLine(right, bottom, right, bottom - tickLen, cellCornerTickPaint)
                }
            }
        }
    }

    private fun drawGridContent(canvas: Canvas, engine: GridEngine, adventureGrid: Array<Array<GridCell>>, boardRect: RectF, cellSize: Float, cellSpacing: Float, isGlitchModeActive: Boolean, glitchEngine: GlitchEngine, activeThemeKey: String, textureCache: BlockTextureCache, glitchSpriteVfx: GlitchSpriteVfx, isAdventureModeActive: Boolean, sectorCoreRenderer: SectorCoreTextureRenderer, landingStartTimes: LongArray, juiceFx: JuiceFxEngine, warpController: WarpBlockController, solarCrossLaserController: SolarCrossLaserController?, abyssalNovaController: AbyssalNovaController?, now: Long) {
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val index = y * 8 + x
                calculateCellRect(y, x, cellSize, cellSpacing, boardRect, tempCellRect)

                val cellValue = engine.getGridValue(x, y)
                if (cellValue != 0) {
                    if (solarCrossLaserController?.isTargetCell(x, y) == true || abyssalNovaController?.isTargetCell(x, y) == true) {
                        continue
                    }
                    if (isGlitchModeActive && glitchEngine.activeInfections.containsKey(index)) {
                        drawInfectedCell(canvas, index, glitchEngine, activeThemeKey, textureCache, glitchSpriteVfx, juiceFx, now)
                    } else {
                        drawSettledBlock(canvas, index, engine, adventureGrid, cellSize, cellSpacing, boardRect, isAdventureModeActive, sectorCoreRenderer, activeThemeKey, textureCache, landingStartTimes, juiceFx, now)
                    }
                }
            }
        }
        juiceFx.renderDominoDissolveCells(canvas, boardRect, cellSize, cellSpacing)
        warpController.draw(canvas, now)
        solarCrossLaserController?.draw(canvas, now, textureCache, activeThemeKey)
        abyssalNovaController?.draw(canvas, now, textureCache, activeThemeKey)
    }

    private fun drawGlitchInstabilityBorder(canvas: Canvas, boardRect: RectF, purity: Float, now: Long) {
        val severity = ((0.50f - purity) / 0.50f).coerceIn(0f, 1f)
        val pulse = (0.5 + 0.5 * sin(now / 110.0)).toFloat()
        val jitterX = (sin(now / 37.0) * 3.5f * density * severity).toFloat()
        val corner = 12f * density
        val alpha = ((45 + 115 * severity) * (0.55f + 0.45f * pulse)).toInt().coerceIn(0, 255)

        glitchEdgeCyanPaint.alpha = alpha
        tempRectF.set(boardRect.left - jitterX, boardRect.top, boardRect.right - jitterX, boardRect.bottom)
        canvas.drawRoundRect(tempRectF, corner, corner, glitchEdgeCyanPaint)

        glitchEdgeCrimsonPaint.alpha = alpha
        tempRectF.set(boardRect.left + jitterX, boardRect.top, boardRect.right + jitterX, boardRect.bottom)
        canvas.drawRoundRect(tempRectF, corner, corner, glitchEdgeCrimsonPaint)
    }

    private fun drawInfectedCell(canvas: Canvas, index: Int, glitchEngine: GlitchEngine, activeThemeKey: String, textureCache: BlockTextureCache, glitchSpriteVfx: GlitchSpriteVfx, juiceFx: JuiceFxEngine, now: Long) {
        val cell = glitchEngine.activeInfections[index]!!
        val stage = if (cell.hasRuptured || cell.turnsRemaining <= 0) {
            AnomalyStage.STAGE_4_OBSIDIAN_SLAG
        } else {
            when (cell.turnsRemaining) {
                1 -> AnomalyStage.STAGE_3_CRITICAL
                2 -> AnomalyStage.STAGE_2_UNSTABLE
                else -> AnomalyStage.STAGE_1_CONTAINED
            }
        }
        val isStunned = !cell.hasRuptured && cell.phase == InfectionPhase.STUNNED
        val stagedBlock = StagedGlitchBlock(
            gridIndex = index,
            currentStage = stage
        )
        val recoilX = juiceFx.getRecoilOffsetX(index)
        val recoilY = juiceFx.getRecoilOffsetY(index)
        if (recoilX != 0f || recoilY != 0f) {
            canvas.withSave {
                translate(recoilX, recoilY)
                stagedAnomalyBitmapRenderer.renderAnomaly(canvas, tempCellRect, stagedBlock, now, isStunned, cell.turnsRemaining)
            }
        } else {
            stagedAnomalyBitmapRenderer.renderAnomaly(canvas, tempCellRect, stagedBlock, now, isStunned, cell.turnsRemaining)
        }
    }

    private fun drawSettledBlock(canvas: Canvas, cellIndex: Int, engine: GridEngine, adventureGrid: Array<Array<GridCell>>, cellSize: Float, cellSpacing: Float, boardRect: RectF, isAdventureModeActive: Boolean, sectorCoreRenderer: SectorCoreTextureRenderer, activeThemeKey: String, textureCache: BlockTextureCache, landingStartTimes: LongArray, juiceFx: JuiceFxEngine, now: Long) {
        val landingStart = landingStartTimes[cellIndex]
        var scale = 1.0f

        if (landingStart > 0L) {
            val elapsed = now - landingStart
            val progress = elapsed.toFloat() / 140f
            if (progress < 1.0f) {
                scale = 1.0f + 0.16f * sin(progress * Math.PI.toFloat()) * (1.0f - progress)
            }
        }

        val recoilX = juiceFx.getRecoilOffsetX(cellIndex)
        val recoilY = juiceFx.getRecoilOffsetY(cellIndex)

        canvas.withSave {
            if (recoilX != 0f || recoilY != 0f) {
                translate(recoilX, recoilY)
            }
            if (scale != 1.0f) {
                scale(scale, scale, tempCellRect.centerX(), tempCellRect.centerY())
            }

            val r = cellIndex / 8
            val c = cellIndex % 8
            val cellValue = engine.getGridValue(c, r)
            val tintColor = engine.getCellColor(c, r)

            if (isAdventureModeActive && (cellValue == -1 || cellValue == -2)) {
                val cell = adventureGrid[r][c]
                val coreType = when (cell.coreKind) {
                    CoreKind.AMBER_FURNACE, CoreKind.THERMAL_CATALYST -> SectorCoreType.SOLAR_CRUCIBLE_SEC2
                    CoreKind.CRIMSON_CIPHER_LOCKED, CoreKind.CRIMSON_CIPHER_EXPOSED -> SectorCoreType.CRIMSON_CIPHER_SEC3
                    CoreKind.EMERALD_CONDUIT -> SectorCoreType.BIO_CONDUIT_SEC4
                    CoreKind.PURPLE_SINGULARITY -> SectorCoreType.VOID_SINGULARITY_SEC5
                    else -> SectorCoreType.CHRONO_REACTOR_SEC1
                }

                val isCracked = cellValue == -2 || cell.coreIntegrity == CoreIntegrity.CRACKED || cell.hitsRemaining == 1

                sectorCoreRenderer.drawSectorCore(
                    canvas = canvas,
                    rect = tempCellRect,
                    coreType = coreType,
                    isCracked = isCracked,
                    isUnlocked = !cell.isInvulnerable,
                    isMeltdown = cell.isMeltdownActive,
                    now = now,
                    maxAllowedWidth = cellSize,
                    turnsRemaining = if (coreType == SectorCoreType.CHRONO_REACTOR_SEC1) cell.hitsRemaining else cell.turnsRemaining
                )
            } else {
                textureCache.drawCell(
                    canvas = canvas,
                    rect = tempCellRect,
                    themeKey = activeThemeKey,
                    cellValue = cellValue,
                    tintColor = tintColor,
                    specialType = engine.getSpecialValue(cellIndex),
                    isDock = false,
                    now = now
                )
                juiceFx.renderCellFlash(canvas, tempCellRect, cellIndex)
            }
        }
    }

    private fun drawPulseNodes(
        canvas: Canvas,
        engine: GridEngine,
        dragState: DragState,
        textureCache: BlockTextureCache,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        now: Long
    ) {
        val pulse = (sin(now / 150.0) * 0.5 + 0.5).toFloat()
        val rotDeg = ((now % 2400L) / 2400f) * 360f

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (!engine.isPulseNode(c, r)) continue
                calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                val cx = tempCellRect.centerX()
                val cy = tempCellRect.centerY()
                val isOccupied = engine.getGridValue(c, r) != CellType.EMPTY.id

                val isTargetedByHover = dragState.isDragging &&
                    dragState.isValidPlacement &&
                    (((dragState.rowsToClearMask and (1 shl r)) != 0) ||
                        ((dragState.colsToClearMask and (1 shl c)) != 0))

                if (!isOccupied) {
                    // Empty Floor Socket: recessed semi-transparent core + corner brackets
                    val chargeLevel = if (isTargetedByHover) 0.75f else (0.20f + 0.22f * pulse)
                    val nodeScale = if (isTargetedByHover) 0.80f else (0.72f + 0.03f * pulse)
                    val nodeAlpha = if (isTargetedByHover) 185 else (105 + pulse * 35).toInt()

                    pulseNodeGlowPaint.alpha = if (isTargetedByHover) {
                        (95 + pulse * 45).toInt()
                    } else {
                        (28 + pulse * 24).toInt()
                    }
                    canvas.drawCircle(cx, cy, cellSize * 0.42f, pulseNodeGlowPaint)

                    canvas.withSave {
                        scale(nodeScale, nodeScale, cx, cy)
                        textureCache.drawPulseNode(
                            canvas = canvas,
                            rect = tempCellRect,
                            now = now,
                            chargeLevel = chargeLevel,
                            alpha = nodeAlpha
                        )
                    }

                    val inset = 2.2f * density
                    val arm = cellSize * 0.22f
                    val l = tempCellRect.left + inset
                    val t = tempCellRect.top + inset
                    val rEdge = tempCellRect.right - inset
                    val bEdge = tempCellRect.bottom - inset

                    pulseNodeSocketFramePaint.color = if (isTargetedByHover) 0xFFFFD600.toInt() else 0xFF00E5FF.toInt()
                    pulseNodeSocketFramePaint.alpha = if (isTargetedByHover) 245 else (150 + pulse * 65).toInt()

                    canvas.drawLine(l, t, l + arm, t, pulseNodeSocketFramePaint)
                    canvas.drawLine(l, t, l, t + arm, pulseNodeSocketFramePaint)
                    canvas.drawLine(rEdge, t, rEdge - arm, t, pulseNodeSocketFramePaint)
                    canvas.drawLine(rEdge, t, rEdge, t + arm, pulseNodeSocketFramePaint)
                    canvas.drawLine(l, bEdge, l + arm, bEdge, pulseNodeSocketFramePaint)
                    canvas.drawLine(l, bEdge, l, bEdge - arm, pulseNodeSocketFramePaint)
                    canvas.drawLine(rEdge, bEdge, rEdge - arm, bEdge, pulseNodeSocketFramePaint)
                    canvas.drawLine(rEdge, bEdge, rEdge, bEdge - arm, pulseNodeSocketFramePaint)
                } else {
                    // Loaded/Armed Core: full-opacity core inset slightly so the block's color peeks around the rim
                    val chargeLevel = if (isTargetedByHover) 1.0f else (0.55f + 0.30f * pulse)
                    val nodeScale = if (isTargetedByHover) 0.90f else (0.83f + 0.02f * pulse)

                    pulseNodeGlowPaint.alpha = if (isTargetedByHover) {
                        (135 + pulse * 55).toInt()
                    } else {
                        (65 + pulse * 38).toInt()
                    }
                    canvas.drawCircle(cx, cy, cellSize * 0.46f, pulseNodeGlowPaint)

                    canvas.withSave {
                        scale(nodeScale, nodeScale, cx, cy)
                        textureCache.drawPulseNode(
                            canvas = canvas,
                            rect = tempCellRect,
                            now = now,
                            chargeLevel = chargeLevel,
                            alpha = 255
                        )
                    }

                    pulseNodeArmedBorderPaint.color = if (isTargetedByHover) 0xFFFFD600.toInt() else 0xFF00E5FF.toInt()
                    pulseNodeArmedBorderPaint.alpha = if (isTargetedByHover) 255 else (195 + pulse * 55).toInt()
                    tempPulseBorderRect.set(tempCellRect)
                    tempPulseBorderRect.inset(1.2f * density, 1.2f * density)
                    canvas.drawRoundRect(tempPulseBorderRect, 5f * density, 5f * density, pulseNodeArmedBorderPaint)
                }

                if (isTargetedByHover) {
                    pulseNodeRingPaint.alpha = (205 + pulse * 50).toInt()
                    canvas.drawCircle(cx, cy, cellSize * 0.46f, pulseNodeRingPaint)

                    val tickOffset = cellSize * 0.38f
                    val tickEnd = cellSize * 0.49f
                    canvas.withSave {
                        rotate(rotDeg, cx, cy)
                        pulseNodeCrossPaint.alpha = 230
                        canvas.drawLine(cx - tickEnd, cy, cx - tickOffset, cy, pulseNodeCrossPaint)
                        canvas.drawLine(cx + tickOffset, cy, cx + tickEnd, cy, pulseNodeCrossPaint)
                        canvas.drawLine(cx, cy - tickEnd, cx, cy - tickOffset, pulseNodeCrossPaint)
                        canvas.drawLine(cx, cy + tickOffset, cx, cy + tickEnd, pulseNodeCrossPaint)
                    }
                }
            }
        }
    }

    private fun drawDock(
        canvas: Canvas,
        dockSlotBounds: Array<RectF>,
        dockShapes: Array<PolyShape?>,
        canPieceFit: (List<PolyOffset>) -> Boolean,
        dockCellSizePx: Int,
        activeThemeKey: String,
        textureCache: BlockTextureCache,
        now: Long,
        dragState: DragState,
        isRebootLockoutActive: Boolean = false,
        rebootTimerSec: Float = 0f,
        reserveSlotBounds: RectF? = null,
        reservedShape: PolyShape? = null,
        isReserveEnabled: Boolean = false,
        reserveCooldownRefills: Int = 0,
        isHoveringReserve: Boolean = false,
        reserveSwapAnimStartMs: Long = 0L,
        walkthroughStep: Int = 0
    ) {
        val cornerRadius = 10f * density
        val padMarginX = 2f * density
        val padMarginY = -2f * density
        val notchLen = 8f * density
        val tutPulse = if (walkthroughStep in 1..2) (sin(now / 130.0) * 0.5 + 0.5).toFloat() else 0f

        for (i in 0 until 3) {
            val slot = dockSlotBounds[i]
            val isDraggingThisSlot = (dragState.isDragging || dragState.isSpringing) && dragState.dockSlotIndex == i
            val shape = dockShapes[i]

            // 1. Draw Sleek Translucent Docking Pad
            val padRect = tempRectF
            padRect.set(slot.left + padMarginX, slot.top + padMarginY, slot.right - padMarginX, slot.bottom - padMarginY)

            // Dark glass background fill
            dockPadFillPaint.alpha = if (isRebootLockoutActive) 64 else 230
            canvas.drawRoundRect(padRect, cornerRadius, cornerRadius, dockPadFillPaint)
            dockPadFillPaint.alpha = 230

            // Subtle glowing border (or highlighted walkthrough target slot border)
            val isHighlightedTutorialSlot = (walkthroughStep == 1 && i == 0 && shape != null) ||
                (walkthroughStep == 2 && i == 1 && shape != null)
            if (isHighlightedTutorialSlot) {
                holoTrackBorderPaint.color = if (walkthroughStep == 1) 0xFF00E5FF.toInt() else 0xFFFFD600.toInt()
                holoTrackBorderPaint.alpha = (165 + tutPulse * 90).toInt()
                canvas.drawRoundRect(padRect, cornerRadius, cornerRadius, holoTrackBorderPaint)
            } else {
                canvas.drawRoundRect(padRect, cornerRadius, cornerRadius, dockPadBorderPaint)
            }

            // Cyber corner accent brackets
            val padL = padRect.left
            val padT = padRect.top
            val padR = padRect.right
            val padB = padRect.bottom

            // Top-Left Corner
            canvas.drawLine(padL + cornerRadius, padT, padL + cornerRadius + notchLen, padT, dockPadCornerPaint)
            canvas.drawLine(padL, padT + cornerRadius, padL, padT + cornerRadius + notchLen, dockPadCornerPaint)

            // Bottom-Right Corner
            canvas.drawLine(padR - cornerRadius - notchLen, padB, padR - cornerRadius, padB, dockPadCornerPaint)
            canvas.drawLine(padR, padB - cornerRadius - notchLen, padR, padB - cornerRadius, dockPadCornerPaint)

            // 2. Draw Floating Piece inside Dock
            if (shape != null && !isDraggingThisSlot) {
                drawShapeInSlot(canvas, slot, shape, canPieceFit, dockCellSizePx, activeThemeKey, textureCache, now)
            }
        }

        // Neural Phase Reserve Slot ("HOLD")
        if (isReserveEnabled && reserveSlotBounds != null && !reserveSlotBounds.isEmpty) {
            val padRect = tempRectF
            padRect.set(
                reserveSlotBounds.left + padMarginX,
                reserveSlotBounds.top + padMarginY,
                reserveSlotBounds.right - padMarginX,
                reserveSlotBounds.bottom - padMarginY
            )

            val borderColor = when {
                isHoveringReserve -> 0xFF00E5FF.toInt()
                reserveCooldownRefills > 0 -> 0xFF334155.toInt()
                else -> 0xFFEA80FC.toInt()
            }
            dockPadFillPaint.alpha = if (reserveCooldownRefills > 0 && reservedShape == null) 140 else 230
            canvas.drawRoundRect(padRect, cornerRadius, cornerRadius, dockPadFillPaint)
            dockPadFillPaint.alpha = 230

            reservePadBorderPaint.color = borderColor
            reservePadBorderPaint.alpha = if (isHoveringReserve) 255 else 190
            canvas.drawRoundRect(padRect, cornerRadius, cornerRadius, reservePadBorderPaint)

            val labelText = when {
                isHoveringReserve -> "DROP"
                reserveCooldownRefills > 0 -> "CD $reserveCooldownRefills"
                else -> "HOLD"
            }
            reserveBadgeTextPaint.color = borderColor
            canvas.drawText(labelText, padRect.centerX(), padRect.top + 11f * density, reserveBadgeTextPaint)

            val isDraggingReserve = (dragState.isDragging || dragState.isSpringing) && dragState.dockSlotIndex == 3
            if (reservedShape != null && !isDraggingReserve) {
                val swapElapsed = (now - reserveSwapAnimStartMs).coerceAtLeast(0L)
                val springScale = if (reserveSwapAnimStartMs > 0L && swapElapsed < 200L) {
                    val t = swapElapsed / 200f
                    1.0f + 0.16f * sin(t * Math.PI.toFloat()) * (1f - t)
                } else {
                    1.0f
                }
                canvas.withSave {
                    if (springScale != 1.0f) {
                        scale(springScale, springScale, reserveSlotBounds.centerX(), reserveSlotBounds.centerY())
                    }
                    drawShapeInSlot(
                        canvas = canvas,
                        slot = reserveSlotBounds,
                        shape = reservedShape,
                        canPieceFit = canPieceFit,
                        dockCellSizePx = dockCellSizePx,
                        activeThemeKey = activeThemeKey,
                        textureCache = textureCache,
                        now = now,
                        verticalCenterBiasPx = 5f * density
                    )
                }
            } else if (reservedShape == null) {
                reserveBadgeTextPaint.color = 0x6694A3B8
                canvas.drawText(if (reserveCooldownRefills > 0) "WAIT" else "+", padRect.centerX(), padRect.centerY() + 7f * density, reserveBadgeTextPaint)
            }
        }
    }

    private fun drawRebootOverlay(canvas: Canvas, boardRect: RectF, rebootTimerSec: Float) {
        val cx = boardRect.centerX()
        val cy = boardRect.centerY()

        val tenths = (rebootTimerSec.coerceAtLeast(0f) * 10f).toInt()
        val rebootText = "REBOOT // ${tenths / 10}.${tenths % 10}s"
        val textPxSize = 13f * density
        comboTextPaint.textSize = textPxSize
        comboTextPaint.color = rebootAccentColor
        comboTextPaint.alpha = 255

        val textWidth = comboTextPaint.measureText(rebootText)
        val pillPaddingX = 18f * density
        val pillPaddingY = 8f * density
        reusableRebootRect.set(
            cx - textWidth / 2f - pillPaddingX,
            cy - textPxSize / 2f - pillPaddingY,
            cx + textWidth / 2f + pillPaddingX,
            cy + textPxSize / 2f + pillPaddingY
        )

        val cornerRadius = 10f * density
        canvas.drawRoundRect(reusableRebootRect, cornerRadius, cornerRadius, rebootScrimPaint)
        canvas.drawRoundRect(reusableRebootRect, cornerRadius, cornerRadius, rebootBorderPaint)

        comboTextPaint.getFontMetrics(reusableFontMetrics)
        val textY = cy - (reusableFontMetrics.ascent + reusableFontMetrics.descent) / 2f
        canvas.drawText(rebootText, cx, textY, comboTextPaint)
    }

    private fun drawShapeInSlot(
        canvas: Canvas,
        slot: RectF,
        shape: PolyShape,
        canPieceFit: (List<PolyOffset>) -> Boolean,
        dockCellSizePx: Int,
        activeThemeKey: String,
        textureCache: BlockTextureCache,
        now: Long,
        verticalCenterBiasPx: Float = 0f
    ) {
        val isBomb = shape.specialType == SpecialBlockType.QUANTUM_WARP_VORTEX ||
                shape.specialType == SpecialBlockType.CATALYST_CROSSHAIR ||
                shape.specialType == SpecialBlockType.NOVA_CORE_EXPLOSION

        val isPlaceable = if (isBomb) true else canPieceFit(shape.offsets)
        val alpha = if (isPlaceable) 255 else 90

        if (!isPlaceable) {
            disabledSlotBorderPaint.color = Color.parseColor("#4DFF0055")
            canvas.drawRoundRect(slot, 12f * density, 12f * density, disabledSlotBorderPaint)
        }

        val minX = shape.offsets.minOf { it.x }
        val maxX = shape.offsets.maxOf { it.x }
        val minY = shape.offsets.minOf { it.y }
        val maxY = shape.offsets.maxOf { it.y }

        val pieceCols = maxX - minX + 1
        val pieceRows = maxY - minY + 1
        val maxDimension = maxOf(pieceCols, pieceRows)

        val targetMaxCells = 2.3f
        val scaleFactor = if (maxDimension >= 3) targetMaxCells / maxDimension.toFloat() else 0.85f
        val maxCellBySlotW = (slot.width() * 0.78f) / pieceCols.toFloat()
        val maxCellBySlotH = (slot.height() * 0.74f) / pieceRows.toFloat()
        val effectiveCellSize = minOf(dockCellSizePx * scaleFactor, maxCellBySlotW, maxCellBySlotH).coerceAtLeast(1f)

        val pieceWidthPx = pieceCols * effectiveCellSize
        val pieceHeightPx = pieceRows * effectiveCellSize
        val originX = slot.centerX() - (pieceWidthPx / 2f) - (minX * effectiveCellSize)
        val originY = slot.centerY() + verticalCenterBiasPx - (pieceHeightPx / 2f) - (minY * effectiveCellSize)

        shape.offsets.forEach { offset ->
            val cx = originX + offset.x * effectiveCellSize
            val cy = originY + offset.y * effectiveCellSize
            tempCellRect.set(cx, cy, cx + effectiveCellSize, cy + effectiveCellSize)

            textureCache.drawCell(
                canvas = canvas,
                rect = tempCellRect,
                themeKey = activeThemeKey,
                cellValue = 1,
                tintColor = shape.color,
                specialType = shape.specialType,
                isDock = true,
                alpha = alpha,
                now = now
            )
        }
    }

    private fun drawDragPiece(canvas: Canvas, dragState: DragState, boardRect: RectF, cellSize: Float, cellSpacing: Float, activeThemeKey: String, textureCache: BlockTextureCache, now: Long) {
        if ((dragState.isDragging || dragState.isSpringing) && dragState.shape != null) {
            val shape = dragState.shape!!
            val visualLeft = dragState.visualPieceBounds.left
            val visualTop = dragState.visualPieceBounds.top
            var scale = dragState.scale

            val isWarpVortex = shape.specialType == SpecialBlockType.QUANTUM_WARP_VORTEX
            val isCatalystCrosshair = shape.specialType == SpecialBlockType.CATALYST_CROSSHAIR
            val isNovaCoreExplosion = shape.specialType == SpecialBlockType.NOVA_CORE_EXPLOSION
            val pulse = if (isWarpVortex || isCatalystCrosshair || isNovaCoreExplosion) (sin(now / 120.0) * 0.5 + 0.5).toFloat() else 0f
            if (isWarpVortex || isCatalystCrosshair || isNovaCoreExplosion) {
                scale *= (1.0f + 0.05f * pulse)
            }

            val is1x1Special = (isWarpVortex || isCatalystCrosshair || isNovaCoreExplosion) || shape.offsets.size == 1
            val pivotX: Float
            val pivotY: Float

            if (is1x1Special) {
                tempCellRect.set(visualLeft, visualTop, visualLeft + cellSize, visualTop + cellSize)
                pivotX = tempCellRect.centerX()
                pivotY = tempCellRect.centerY()
            } else {
                val minX = shape.offsets.minOfOrNull { it.x } ?: 0
                val maxX = shape.offsets.maxOfOrNull { it.x } ?: 0
                val minY = shape.offsets.minOfOrNull { it.y } ?: 0
                val maxY = shape.offsets.maxOfOrNull { it.y } ?: 0
                val step = cellSize + cellSpacing
                pivotX = visualLeft + minX * step + (maxX - minX + 1) * cellSize * 0.5f + (maxX - minX) * cellSpacing * 0.5f
                pivotY = visualTop + minY * step + (maxY - minY + 1) * cellSize * 0.5f + (maxY - minY) * cellSpacing * 0.5f
            }

            canvas.save()
            if (scale != 1.0f) {
                canvas.scale(scale, scale, pivotX, pivotY)
            }

            shape.offsets.forEach { offset ->
                val x = visualLeft + offset.x * (cellSize + cellSpacing)
                val y = visualTop + offset.y * (cellSize + cellSpacing)
                tempCellRect.set(x, y, x + cellSize, y + cellSize)

                if (isWarpVortex) {
                    drawWarpVortexHaloAndSparks(canvas, tempCellRect, now, pulse)
                } else if (isCatalystCrosshair) {
                    drawCatalystCrosshairHaloAndSparks(canvas, tempCellRect, now, pulse)
                } else if (isNovaCoreExplosion) {
                    drawAbyssalNovaHaloAndSparks(canvas, tempCellRect, now, pulse)
                }

                textureCache.drawCell(
                    canvas = canvas,
                    rect = tempCellRect,
                    themeKey = activeThemeKey,
                    cellValue = 1,
                    tintColor = shape.color,
                    specialType = shape.specialType,
                    isDock = false,
                    now = now
                )
            }
            canvas.restore()
        }
    }

    private fun recordAndDrawDragTrail(
        canvas: Canvas,
        dragState: DragState,
        cellSize: Float,
        cellSpacing: Float,
        accentColor: Int,
        agslVfxEngine: AgslVectorVfxEngine
    ) {
        val shape = dragState.shape
        if (dragState.isDragging && shape != null) {
            val visualLeft = dragState.visualPieceBounds.left
            val visualTop = dragState.visualPieceBounds.top
            val step = cellSize + cellSpacing
            val minX = shape.offsets.minOfOrNull { it.x } ?: 0
            val maxX = shape.offsets.maxOfOrNull { it.x } ?: 0
            val minY = shape.offsets.minOfOrNull { it.y } ?: 0
            val maxY = shape.offsets.maxOfOrNull { it.y } ?: 0
            val centerX = visualLeft + minX * step + (maxX - minX + 1) * cellSize * 0.5f + (maxX - minX) * cellSpacing * 0.5f
            val centerY = visualTop + minY * step + (maxY - minY + 1) * cellSize * 0.5f + (maxY - minY) * cellSpacing * 0.5f
            val trailColor = if (shape.color != 0) shape.color else accentColor
            agslVfxEngine.recordDragTrailPoint(centerX, centerY, trailColor)
        } else {
            agslVfxEngine.endDragTrailStroke()
        }
        agslVfxEngine.renderDragTrail(canvas)
    }

    private fun drawAbyssalNovaHaloAndSparks(canvas: Canvas, rect: RectF, now: Long, pulse: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val radius = rect.width() * 0.58f + 3f * density * pulse

        novaGlowCrimsonPaint.alpha = (65 + pulse * 30).toInt()
        canvas.drawCircle(cx, cy, radius, novaGlowCrimsonPaint)

        novaGlowGoldPaint.alpha = (45 + pulse * 25).toInt()
        canvas.drawCircle(cx, cy, radius * 0.82f, novaGlowGoldPaint)

        val ringRadius = rect.width() * 0.56f
        val rotAngle = (now % 3600L) / 3600f * 360f
        novaDashedRingPaint.alpha = (120 + pulse * 40).toInt().coerceIn(0, 255)
        canvas.withSave {
            rotate(rotAngle, cx, cy)
            drawCircle(cx, cy, ringRadius, novaDashedRingPaint)
        }
    }

    private fun drawCatalystCrosshairHaloAndSparks(canvas: Canvas, rect: RectF, now: Long, pulse: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val radius = rect.width() * 0.58f + 3f * density * pulse

        solarGlowAmberPaint.alpha = (65 + pulse * 30).toInt()
        canvas.drawCircle(cx, cy, radius, solarGlowAmberPaint)

        solarGlowGoldPaint.alpha = (45 + pulse * 25).toInt()
        canvas.drawCircle(cx, cy, radius * 0.82f, solarGlowGoldPaint)

        // Thin, low-alpha (alpha ~110) rotating segmented gold targeting ring just OUTSIDE the block's outer bezel
        val ringRadius = rect.width() * 0.56f
        val rotAngle = (now % 3600L) / 3600f * 360f
        solarSegmentedRingPaint.alpha = (110 + pulse * 30).toInt().coerceIn(0, 255)
        canvas.withSave {
            rotate(rotAngle, cx, cy)
            drawCircle(cx, cy, ringRadius, solarSegmentedRingPaint)
        }

        val dist = rect.width() * 0.68f + 2f * density * pulse
        val sparkAlpha = (180 + pulse * 75).toInt().coerceIn(0, 255)
        solarSparkPaint.alpha = sparkAlpha
        val sparkRadius = 2.5f * density

        canvas.drawCircle(cx, cy - dist, sparkRadius, solarSparkPaint)
        canvas.drawCircle(cx + dist, cy, sparkRadius, solarSparkPaint)
        canvas.drawCircle(cx, cy + dist, sparkRadius, solarSparkPaint)
        canvas.drawCircle(cx - dist, cy, sparkRadius, solarSparkPaint)
    }

    private fun drawWarpVortexHaloAndSparks(canvas: Canvas, rect: RectF, now: Long, pulse: Float) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val radius = rect.width() * 0.58f + 3f * density * pulse

        // Soft translucent outer cyan/violet halo drawn BEHIND block frame
        liveSwirlCyanPaint.style = Paint.Style.FILL
        liveSwirlCyanPaint.color = Color.parseColor("#00E5FF")
        liveSwirlCyanPaint.alpha = (65 + pulse * 30).toInt()
        canvas.drawCircle(cx, cy, radius, liveSwirlCyanPaint)

        liveSwirlMagentaPaint.style = Paint.Style.FILL
        liveSwirlMagentaPaint.color = Color.parseColor("#EA80FC")
        liveSwirlMagentaPaint.alpha = (45 + pulse * 25).toInt()
        canvas.drawCircle(cx, cy, radius * 0.82f, liveSwirlMagentaPaint)

        // 4-6 tiny faint micro-sparks drifting inward outside block perimeter
        val baseAngle = (now % 1800L) / 1800f * 2f * Math.PI.toFloat()
        for (i in 0 until 6) {
            val inwardPhase = ((now + i * 150L) % 800L) / 800f
            val r = rect.width() * (0.72f - 0.16f * inwardPhase)
            val angle = baseAngle + i * (Math.PI.toFloat() / 3f)
            val sx = cx + r * cos(angle)
            val sy = cy + r * sin(angle)
            liveSparkPaint.color = if (i % 2 == 0) Color.parseColor("#00E5FF") else Color.parseColor("#EA80FC")
            liveSparkPaint.alpha = ((1f - inwardPhase * 0.5f) * 180).toInt().coerceIn(140, 210)
            canvas.drawCircle(sx, sy, 1.5f * density, liveSparkPaint)
        }
    }

    private fun drawGhostPreview(canvas: Canvas, dragState: DragState, boardRect: RectF, cellSize: Float, cellSpacing: Float, now: Long) {
        val shape = dragState.shape ?: return
        val pieceColor = shape.color

        // Breathing neon pulse calculation
        val pulse = (sin(now / 90.0) * 0.5 + 0.5).toFloat()
        val fillAlpha = (60 + pulse * 40).toInt()
        val glowAlpha = (100 + pulse * 110).toInt()
        val borderAlpha = (200 + pulse * 55).toInt()

        ghostPath.reset()
        for (i in 0 until dragState.projectedCount) {
            val r = dragState.projectedCoords[i * 2]
            val c = dragState.projectedCoords[i * 2 + 1]
            calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)

            tempGhostPath.reset()
            tempGhostPath.addRoundRect(
                tempCellRect.left + 1f, tempCellRect.top + 1f, tempCellRect.right - 1f, tempCellRect.bottom - 1f,
                6f * density, 6f * density,
                Path.Direction.CW
            )
            ghostPath.addPath(tempGhostPath)
        }

        if (cachedGhostColorFilter == null || cachedGhostPieceColor != pieceColor) {
            cachedGhostPieceColor = pieceColor
            cachedGhostColorFilter = PorterDuffColorFilter(ColorUtils.setAlphaComponent(pieceColor, 255), PorterDuff.Mode.SRC_IN)
        }
        ghostScanlinePaint.colorFilter = cachedGhostColorFilter
        ghostScanlinePaint.alpha = fillAlpha
        canvas.drawPath(ghostPath, ghostScanlinePaint)

        ghostGlowPaint.color = pieceColor
        ghostGlowPaint.alpha = glowAlpha
        ghostGlowPaint.strokeWidth = (5f + pulse * 2f) * density
        canvas.drawPath(ghostPath, ghostGlowPaint)

        ghostBorderPaint.color = pieceColor
        ghostBorderPaint.alpha = borderAlpha
        ghostBorderPaint.strokeWidth = (2.5f + pulse * 1f) * density
        canvas.drawPath(ghostPath, ghostBorderPaint)

        // Render tactical corner reticles for ghost cells
        val reticleLen = 4f * density
        val cornerOffset = 2f * density
        cellCornerTickPaint.color = pieceColor
        cellCornerTickPaint.alpha = borderAlpha

        for (i in 0 until dragState.projectedCount) {
            val r = dragState.projectedCoords[i * 2]
            val c = dragState.projectedCoords[i * 2 + 1]
            calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)

            val left = tempCellRect.left + cornerOffset
            val right = tempCellRect.right - cornerOffset
            val top = tempCellRect.top + cornerOffset
            val bottom = tempCellRect.bottom - cornerOffset

            canvas.drawLine(left, top, left + reticleLen, top, cellCornerTickPaint)
            canvas.drawLine(left, top, left, top + reticleLen, cellCornerTickPaint)
            canvas.drawLine(right, top, right - reticleLen, top, cellCornerTickPaint)
            canvas.drawLine(right, top, right, top + reticleLen, cellCornerTickPaint)
            canvas.drawLine(left, bottom, left + reticleLen, bottom, cellCornerTickPaint)
            canvas.drawLine(left, bottom, left, bottom - reticleLen, cellCornerTickPaint)
            canvas.drawLine(right, bottom, right - reticleLen, bottom, cellCornerTickPaint)
            canvas.drawLine(right, bottom, right, bottom - reticleLen, cellCornerTickPaint)
        }
    }

    private fun renderWalkthroughTargetBeacon(
        canvas: Canvas,
        boardRect: RectF,
        dockSlotBounds: Array<RectF>,
        cellSize: Float,
        cellSpacing: Float,
        walkthroughStep: Int,
        isDragging: Boolean,
        agslVfxEngine: AgslVectorVfxEngine,
        now: Long
    ) {
        val pulse = (sin(now / 120.0) * 0.5 + 0.5).toFloat()
        drawWalkthroughBeaconGeometry(canvas, boardRect, dockSlotBounds, cellSize, cellSpacing, walkthroughStep, isDragging, agslVfxEngine, pulse, now)
    }

    private fun drawWalkthroughBeaconGeometry(
        canvas: Canvas,
        boardRect: RectF,
        dockSlotBounds: Array<RectF>,
        cellSize: Float,
        cellSpacing: Float,
        walkthroughStep: Int,
        isDragging: Boolean,
        agslVfxEngine: AgslVectorVfxEngine,
        pulse: Float,
        now: Long
    ) {
        val targetX: Float
        val targetY: Float
        val guideColor: Int
        val sourceSlotIdx: Int

        if (walkthroughStep == 1) {
            calculateCellRect(3, 3, cellSize, cellSpacing, boardRect, tempCellRect)
            targetX = tempCellRect.centerX()
            targetY = tempCellRect.centerY()
            guideColor = 0xFF00E5FF.toInt()
            sourceSlotIdx = 0

            holoTrackBorderPaint.color = guideColor
            holoTrackBorderPaint.alpha = (180 + pulse * 75).toInt()
            canvas.drawRoundRect(tempCellRect, 6f * density, 6f * density, holoTrackBorderPaint)
            agslVfxEngine.renderIntersectionReticle(
                canvas = canvas,
                cx = targetX,
                cy = targetY,
                cellSize = cellSize * 0.9f,
                color = guideColor,
                virtualTimeSec = now / 1000f
            )
        } else {
            calculateCellRect(5, 3, cellSize, cellSpacing, boardRect, tempCellRect)
            val left = tempCellRect.left
            val top = tempCellRect.top
            calculateCellRect(5, 4, cellSize, cellSpacing, boardRect, tempCellRect)
            tempLineRect.set(left, top, tempCellRect.right, tempCellRect.bottom)
            targetX = tempLineRect.centerX()
            targetY = tempLineRect.centerY()
            guideColor = 0xFFFFD600.toInt()
            sourceSlotIdx = 1

            holoTrackFillPaint.color = guideColor
            holoTrackFillPaint.alpha = (40 + pulse * 55).toInt()
            holoTrackBorderPaint.color = guideColor
            holoTrackBorderPaint.alpha = (190 + pulse * 65).toInt()
            canvas.drawRoundRect(tempLineRect, 6f * density, 6f * density, holoTrackFillPaint)
            canvas.drawRoundRect(tempLineRect, 6f * density, 6f * density, holoTrackBorderPaint)

            calculateCellRect(5, 1, cellSize, cellSpacing, boardRect, tempCellRect)
            agslVfxEngine.renderIntersectionReticle(
                canvas = canvas,
                cx = tempCellRect.centerX(),
                cy = tempCellRect.centerY(),
                cellSize = cellSize * 0.95f,
                color = guideColor,
                virtualTimeSec = now / 1000f
            )
        }

        // Animated drag cue tracing from highlighted dock slot to target cell while idle
        if (!isDragging && sourceSlotIdx in dockSlotBounds.indices && !dockSlotBounds[sourceSlotIdx].isEmpty) {
            val sx = dockSlotBounds[sourceSlotIdx].centerX()
            val sy = dockSlotBounds[sourceSlotIdx].centerY()
            val t = ((now % 1300L) / 1300f)
            val easedT = 1f - (1f - t) * (1f - t)
            val dotX = sx + (targetX - sx) * easedT
            val dotY = sy + (targetY - sy) * easedT
            val fadeAlpha = ((1f - t) * 185f).toInt().coerceIn(0, 255)

            clearBeamCorePaint.color = guideColor
            clearBeamCorePaint.alpha = (fadeAlpha * 0.45f).toInt()
            canvas.drawLine(sx, sy, targetX, targetY, clearBeamCorePaint)

            pulseNodeGlowPaint.color = guideColor
            pulseNodeGlowPaint.alpha = fadeAlpha
            canvas.drawCircle(dotX, dotY, 6f * density, pulseNodeGlowPaint)
        }
    }

    private fun drawHolographicTargetLines(
        canvas: Canvas,
        dragState: DragState,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        accentColor: Int,
        agslVfxEngine: AgslVectorVfxEngine,
        now: Long
    ) {
        if (dragState.totalLines <= 0) return
        val virtualTimeSec = (now % 100_000L) / 1000f
        val secondaryColor = ColorUtils.blendARGB(accentColor, 0xFFFFFFFF.toInt(), 0.35f)
        val conduitIntensity = (1.0f + (dragState.totalLines - 1).coerceIn(0, 3) * 0.22f)

        for (r in 0 until 8) {
            if ((dragState.rowsToClearMask and (1 shl r)) != 0) {
                val top = boardRect.top + cellSpacing + r * (cellSize + cellSpacing)
                tempLineRect.set(boardRect.left + cellSpacing, top, boardRect.right - cellSpacing, top + cellSize)
                agslVfxEngine.renderPredictiveConduit(
                    canvas = canvas,
                    rect = tempLineRect,
                    isHorizontal = true,
                    colorA = accentColor,
                    colorB = secondaryColor,
                    virtualTimeSec = virtualTimeSec,
                    intensity = conduitIntensity
                )
            }
        }
        for (c in 0 until 8) {
            if ((dragState.colsToClearMask and (1 shl c)) != 0) {
                val left = boardRect.left + cellSpacing + c * (cellSize + cellSpacing)
                tempLineRect.set(left, boardRect.top + cellSpacing, left + cellSize, boardRect.bottom - cellSpacing)
                agslVfxEngine.renderPredictiveConduit(
                    canvas = canvas,
                    rect = tempLineRect,
                    isHorizontal = false,
                    colorA = accentColor,
                    colorB = secondaryColor,
                    virtualTimeSec = virtualTimeSec,
                    intensity = conduitIntensity
                )
            }
        }
        if (dragState.rowsToClearMask != 0 && dragState.colsToClearMask != 0) {
            val reticleColor = ColorUtils.blendARGB(accentColor, 0xFFFFD600.toInt(), 0.55f)
            for (r in 0 until 8) {
                if ((dragState.rowsToClearMask and (1 shl r)) == 0) continue
                for (c in 0 until 8) {
                    if ((dragState.colsToClearMask and (1 shl c)) == 0) continue
                    calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                    agslVfxEngine.renderIntersectionReticle(
                        canvas = canvas,
                        cx = tempCellRect.centerX(),
                        cy = tempCellRect.centerY(),
                        cellSize = cellSize,
                        color = reticleColor,
                        virtualTimeSec = virtualTimeSec
                    )
                }
            }
        }
    }

    private fun drawClearHeatMapOverlay(
        canvas: Canvas,
        dragState: DragState,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        accentColor: Int,
        now: Long
    ) {
        val rowsMask = dragState.rowsToClearMask
        val colsMask = dragState.colsToClearMask
        if (rowsMask == 0 && colsMask == 0) return

        val pulse = (sin(now / 95.0) * 0.5 + 0.5).toFloat()
        val intersectionColor = ColorUtils.blendARGB(accentColor, 0xFFFFD600.toInt(), 0.45f)
        val cellRadius = 6f * density

        for (r in 0 until 8) {
            val inRow = (rowsMask and (1 shl r)) != 0
            for (c in 0 until 8) {
                val inCol = (colsMask and (1 shl c)) != 0
                if (!inRow && !inCol) continue

                calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                if (inRow && inCol) {
                    clearIntersectionCorePaint.color = intersectionColor
                    clearIntersectionCorePaint.alpha = (105 + pulse * 55).toInt()
                    canvas.drawRoundRect(tempCellRect, cellRadius, cellRadius, clearIntersectionCorePaint)

                    clearHeatBorderPaint.color = Color.WHITE
                    clearHeatBorderPaint.alpha = (185 + pulse * 70).toInt()
                    canvas.drawRoundRect(tempCellRect, cellRadius, cellRadius, clearHeatBorderPaint)
                } else {
                    clearHeatFillPaint.color = accentColor
                    clearHeatFillPaint.alpha = (45 + pulse * 40).toInt()
                    canvas.drawRoundRect(tempCellRect, cellRadius, cellRadius, clearHeatFillPaint)

                    clearHeatBorderPaint.color = accentColor
                    clearHeatBorderPaint.alpha = (155 + pulse * 90).toInt()
                    canvas.drawRoundRect(tempCellRect, cellRadius, cellRadius, clearHeatBorderPaint)
                }
            }
        }
    }

    private fun drawProjectedPreviewBadge(
        canvas: Canvas,
        dragState: DragState,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        accentColor: Int
    ) {
        if (!dragState.isDragging || !dragState.isValidPlacement || dragState.totalLines <= 0) return
        val pts = dragState.projectedPoints
        val count = dragState.projectedCount
        if (pts <= 0 || count <= 0) return

        var minRow = 7
        var maxRow = 0
        var minCol = 7
        var maxCol = 0
        for (i in 0 until count) {
            val r = dragState.projectedCoords[i * 2]
            val c = dragState.projectedCoords[i * 2 + 1]
            if (r < minRow) minRow = r
            if (r > maxRow) maxRow = r
            if (c < minCol) minCol = c
            if (c > maxCol) maxCol = c
        }

        val stride = cellSize + cellSpacing
        val ghostLeft = boardRect.left + cellSpacing + minCol * stride
        val ghostRight = boardRect.left + cellSpacing + maxCol * stride + cellSize
        val ghostTop = boardRect.top + cellSpacing + minRow * stride
        val ghostBottom = boardRect.top + cellSpacing + maxRow * stride + cellSize
        val ghostCenterX = (ghostLeft + ghostRight) * 0.5f

        previewBadgeSb.setLength(0)
        previewBadgeSb.append('+')
        appendCommaFormattedInt(previewBadgeSb, pts)
        previewBadgeSb.append(" // x")
        previewBadgeSb.append(dragState.projectedComboStreak.coerceAtLeast(1))

        val len = previewBadgeSb.length.coerceAtMost(previewBadgeChars.size)
        for (i in 0 until len) {
            previewBadgeChars[i] = previewBadgeSb[i]
        }

        val textWidth = previewBadgeTextPaint.measureText(previewBadgeChars, 0, len)
        previewBadgeTextPaint.getFontMetrics(reusableFontMetrics)
        val textHeight = reusableFontMetrics.descent - reusableFontMetrics.ascent
        val padX = 10f * density
        val padY = 5.5f * density
        val pillW = textWidth + padX * 2f
        val pillH = textHeight + padY * 2f
        val halfW = pillW * 0.5f

        val minX = max(8f * density, boardRect.left)
        val maxX = min(canvas.width - 8f * density, boardRect.right)
        val clampedCenterX = if (maxX - minX >= pillW) {
            ghostCenterX.coerceIn(minX + halfW, maxX - halfW)
        } else {
            (minX + maxX) * 0.5f
        }

        val minTop = 10f * density
        var badgeBottom = ghostTop - 10f * density
        var badgeTop = badgeBottom - pillH
        var flipBelowGhost = false
        if (badgeTop < boardRect.top - 4f * density && ghostBottom + pillH + 14f * density <= boardRect.bottom) {
            flipBelowGhost = true
            badgeTop = ghostBottom + 10f * density
            badgeBottom = badgeTop + pillH
        } else if (badgeTop < minTop) {
            badgeTop = minTop
            badgeBottom = badgeTop + pillH
        }
        val showDownPointer = !flipBelowGhost && ghostTop >= badgeBottom + 2f * density
        val showUpPointer = flipBelowGhost && badgeTop >= ghostBottom + 2f * density

        previewBadgeRect.set(clampedCenterX - halfW, badgeTop, clampedCenterX + halfW, badgeBottom)
        val badgeAccent = if (dragState.projectedIsFeverMultiplier) 0xFFFFD600.toInt() else accentColor
        val pillRadius = pillH * 0.5f

        previewBadgeGlowPaint.color = badgeAccent
        previewBadgeGlowPaint.alpha = 145
        canvas.drawRoundRect(previewBadgeRect, pillRadius, pillRadius, previewBadgeGlowPaint)

        canvas.drawRoundRect(previewBadgeRect, pillRadius, pillRadius, previewBadgeBgPaint)

        previewBadgeBorderPaint.color = badgeAccent
        previewBadgeBorderPaint.alpha = 245
        canvas.drawRoundRect(previewBadgeRect, pillRadius, pillRadius, previewBadgeBorderPaint)

        if (showDownPointer) {
            val pointerHalf = 4.5f * density
            val tipX = if (previewBadgeRect.width() > pointerHalf * 4f) {
                ghostCenterX.coerceIn(previewBadgeRect.left + pointerHalf * 2f, previewBadgeRect.right - pointerHalf * 2f)
            } else {
                previewBadgeRect.centerX()
            }
            val pointerBaseY = previewBadgeRect.bottom - 1f * density
            val tipY = previewBadgeRect.bottom + 5f * density
            previewBadgePointerPath.reset()
            previewBadgePointerPath.moveTo(tipX - pointerHalf, pointerBaseY)
            previewBadgePointerPath.lineTo(tipX + pointerHalf, pointerBaseY)
            previewBadgePointerPath.lineTo(tipX, tipY)
            previewBadgePointerPath.close()
            canvas.drawPath(previewBadgePointerPath, previewBadgeBgPaint)

            previewBadgePointerPath.reset()
            previewBadgePointerPath.moveTo(tipX - pointerHalf, previewBadgeRect.bottom)
            previewBadgePointerPath.lineTo(tipX, tipY)
            previewBadgePointerPath.lineTo(tipX + pointerHalf, previewBadgeRect.bottom)
            canvas.drawPath(previewBadgePointerPath, previewBadgeBorderPaint)
        } else if (showUpPointer) {
            val pointerHalf = 4.5f * density
            val tipX = if (previewBadgeRect.width() > pointerHalf * 4f) {
                ghostCenterX.coerceIn(previewBadgeRect.left + pointerHalf * 2f, previewBadgeRect.right - pointerHalf * 2f)
            } else {
                previewBadgeRect.centerX()
            }
            val pointerBaseY = previewBadgeRect.top + 1f * density
            val tipY = previewBadgeRect.top - 5f * density
            previewBadgePointerPath.reset()
            previewBadgePointerPath.moveTo(tipX - pointerHalf, pointerBaseY)
            previewBadgePointerPath.lineTo(tipX + pointerHalf, pointerBaseY)
            previewBadgePointerPath.lineTo(tipX, tipY)
            previewBadgePointerPath.close()
            canvas.drawPath(previewBadgePointerPath, previewBadgeBgPaint)

            previewBadgePointerPath.reset()
            previewBadgePointerPath.moveTo(tipX - pointerHalf, previewBadgeRect.top)
            previewBadgePointerPath.lineTo(tipX, tipY)
            previewBadgePointerPath.lineTo(tipX + pointerHalf, previewBadgeRect.top)
            canvas.drawPath(previewBadgePointerPath, previewBadgeBorderPaint)
        }

        val textBaseline = previewBadgeRect.centerY() - (reusableFontMetrics.ascent + reusableFontMetrics.descent) * 0.5f
        previewBadgeTextPaint.color = ColorUtils.blendARGB(Color.WHITE, badgeAccent, 0.25f)
        canvas.drawText(previewBadgeChars, 0, len, previewBadgeRect.centerX(), textBaseline, previewBadgeTextPaint)
    }

    private fun appendCommaFormattedInt(sb: StringBuilder, value: Int) {
        if (value <= 0) {
            sb.append('0')
            return
        }
        val startIdx = sb.length
        var remaining = value
        var digitCount = 0
        while (remaining > 0) {
            if (digitCount > 0 && digitCount % 3 == 0) {
                sb.append(',')
            }
            sb.append(('0'.code + (remaining % 10)).toChar())
            remaining /= 10
            digitCount++
        }
        var left = startIdx
        var right = sb.length - 1
        while (left < right) {
            val tmp = sb[left]
            sb.setCharAt(left, sb[right])
            sb.setCharAt(right, tmp)
            left++
            right--
        }
    }

    private fun resolveActiveAccentColor(
        isBossVulnerable: Boolean,
        isTimeBlitzModeActive: Boolean,
        isFeverActive: Boolean,
        isGlitchModeActive: Boolean,
        isAdventureModeActive: Boolean,
        sectorId: Int,
        activeThemeKey: String
    ): Int {
        return when {
            isBossVulnerable -> 0xFFFF1744.toInt()
            isTimeBlitzModeActive && isFeverActive -> 0xFFFFD600.toInt()
            isGlitchModeActive -> 0xFF00FF66.toInt()
            isAdventureModeActive && sectorId == 2 -> 0xFFFFD600.toInt()
            isAdventureModeActive && sectorId == 3 -> 0xFFFF1744.toInt()
            isAdventureModeActive && sectorId == 4 -> 0xFF00E676.toInt()
            isAdventureModeActive && sectorId == 5 -> 0xFFE040FB.toInt()
            isAdventureModeActive && sectorId == 1 -> 0xFF00E5FF.toInt()
            else -> {
                if (cachedThemeKeyRaw != activeThemeKey) {
                    cachedThemeKeyRaw = activeThemeKey
                    cachedThemeKeyLower = activeThemeKey.lowercase(Locale.US)
                }
                val key = cachedThemeKeyLower
                when {
                    key.contains("tesseract") || key.contains("apex") -> 0xFF00E5FF.toInt()
                    key.contains("supernova") -> 0xFFFF9100.toInt()
                    key.contains("singularity") -> 0xFF7C4DFF.toInt()
                    key.contains("hypercube") || key.contains("prism") -> 0xFF00FFAA.toInt()
                    key.contains("quantum") -> 0xFF00E5FF.toInt()
                    key.contains("solar") -> 0xFFFFD600.toInt()
                    key.contains("void") -> 0xFFE040FB.toInt()
                    key.contains("cyber") -> 0xFF00E676.toInt()
                    else -> 0xFF00E5FF.toInt()
                }
            }
        }
    }

    private fun renderSpecialHoverIndicator(
        canvas: Canvas,
        dragState: DragState,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        engine: GridEngine,
        adventureGrid: Array<Array<GridCell>>?,
        isAdventureModeActive: Boolean,
        now: Long
    ) {
        val shape = dragState.shape ?: return
        when (shape.specialType) {
            SpecialBlockType.CATALYST_CROSSHAIR -> {
                val special = SpecialBlockSolver.evaluateSpecialClear(shape, dragState.targetCol, dragState.targetRow)
                val targetRow = dragState.targetRow
                val targetCol = dragState.targetCol
                val targetCenterX = boardRect.left + cellSpacing + (targetCol + 0.5f) * (cellSize + cellSpacing)
                val targetCenterY = boardRect.top + cellSpacing + (targetRow + 0.5f) * (cellSize + cellSpacing)

                for (r in 0 until 8) {
                    if ((special.affectedRowsMask and (1 shl r)) != 0) {
                        val top = boardRect.top + cellSpacing + r * (cellSize + cellSpacing)
                        val bottom = top + cellSize
                        tempRectF.set(boardRect.left, top, boardRect.right, bottom)
                        canvas.drawRect(tempRectF, catalystBeamPaint)
                        canvas.drawLine(boardRect.left, (top + bottom) / 2f, boardRect.right, (top + bottom) / 2f, catalystBeamCorePaint)
                    }
                }
                for (c in 0 until 8) {
                    if ((special.affectedColsMask and (1 shl c)) != 0) {
                        val left = boardRect.left + cellSpacing + c * (cellSize + cellSpacing)
                        val right = left + cellSize
                        tempRectF.set(left, boardRect.top, right, boardRect.bottom)
                        canvas.drawRect(tempRectF, catalystBeamPaint)
                        canvas.drawLine((left + right) / 2f, boardRect.top, (left + right) / 2f, boardRect.bottom, catalystBeamCorePaint)
                    }
                }

                // Animate 2 inward-racing golden chevron pulses traveling from board edges toward crosshair
                val pulseBase = (now % 700L) / 700f
                val chevHalf = cellSize * 0.22f
                for (k in 0..1) {
                    val t = (pulseBase + k * 0.5f) % 1.0f
                    solarAimPulsePaint.alpha = (sin(t * Math.PI) * 235.0).toInt().coerceIn(0, 255)

                    // Left -> targetCenterX
                    val lx = boardRect.left + (targetCenterX - boardRect.left) * t
                    canvas.drawLine(lx - chevHalf, targetCenterY - chevHalf, lx, targetCenterY, solarAimPulsePaint)
                    canvas.drawLine(lx - chevHalf, targetCenterY + chevHalf, lx, targetCenterY, solarAimPulsePaint)
                    // Right -> targetCenterX
                    val rx = boardRect.right - (boardRect.right - targetCenterX) * t
                    canvas.drawLine(rx + chevHalf, targetCenterY - chevHalf, rx, targetCenterY, solarAimPulsePaint)
                    canvas.drawLine(rx + chevHalf, targetCenterY + chevHalf, rx, targetCenterY, solarAimPulsePaint)
                    // Top -> targetCenterY
                    val ty = boardRect.top + (targetCenterY - boardRect.top) * t
                    canvas.drawLine(targetCenterX - chevHalf, ty - chevHalf, targetCenterX, ty, solarAimPulsePaint)
                    canvas.drawLine(targetCenterX + chevHalf, ty - chevHalf, targetCenterX, ty, solarAimPulsePaint)
                    // Bottom -> targetCenterY
                    val by = boardRect.bottom - (boardRect.bottom - targetCenterY) * t
                    canvas.drawLine(targetCenterX - chevHalf, by + chevHalf, targetCenterX, by, solarAimPulsePaint)
                    canvas.drawLine(targetCenterX + chevHalf, by + chevHalf, targetCenterX, by, solarAimPulsePaint)
                }

                // Crisp pulsing amber highlight + corner lock-on brackets on every occupied block and Core in affected row & col
                val amberPulse = (0.5 + 0.5 * sin(now / 150.0)).toFloat()
                solarAimCellHighlightPaint.alpha = (30 + 35 * amberPulse).toInt().coerceIn(0, 255)
                val uniqueTargetCells = mutableSetOf<Pair<Int, Int>>()
                for (c in 0 until 8) uniqueTargetCells.add(Pair(c, targetRow))
                for (r in 0 until 8) uniqueTargetCells.add(Pair(targetCol, r))

                for ((c, r) in uniqueTargetCells) {
                    val isOccupied = engine.getGridValue(c, r) != 0
                    val isCore = isAdventureModeActive && adventureGrid != null &&
                            adventureGrid[r][c].isCore &&
                            adventureGrid[r][c].coreIntegrity != CoreIntegrity.DESTROYED

                    if (isOccupied || isCore) {
                        calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                        canvas.drawRoundRect(tempCellRect, 4f * density, 4f * density, solarAimCellHighlightPaint)
                        val bracketLen = 8f * density
                        val left = tempCellRect.left
                        val top = tempCellRect.top
                        val right = tempCellRect.right
                        val bottom = tempCellRect.bottom

                        canvas.drawLine(left, top, left + bracketLen, top, amberLockOnBracketPaint)
                        canvas.drawLine(left, top, left, top + bracketLen, amberLockOnBracketPaint)
                        canvas.drawLine(right, top, right - bracketLen, top, amberLockOnBracketPaint)
                        canvas.drawLine(right, top, right, top + bracketLen, amberLockOnBracketPaint)
                        canvas.drawLine(left, bottom, left + bracketLen, bottom, amberLockOnBracketPaint)
                        canvas.drawLine(left, bottom, left, bottom - bracketLen, amberLockOnBracketPaint)
                        canvas.drawLine(right, bottom, right - bracketLen, bottom, amberLockOnBracketPaint)
                        canvas.drawLine(right, bottom, right, bottom - bracketLen, amberLockOnBracketPaint)
                    }
                }
            }
            SpecialBlockType.QUANTUM_WARP_VORTEX -> {
                val special = SpecialBlockSolver.evaluateSpecialClear(shape, dragState.targetCol, dragState.targetRow)

                // Pulsing translucent cyan highlight across exact 3x3 affected cells
                val cyanPulse = (0.5 + 0.5 * sin(now / 150.0)).toFloat()
                chronoAimCellFillPaint.alpha = (28 + 28 * cyanPulse).toInt().coerceIn(0, 255)
                for (index in special.directClearedCellIndices) {
                    val r = index / 8
                    val c = index % 8
                    calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                    canvas.drawRoundRect(tempCellRect, 4f * density, 4f * density, chronoAimCellFillPaint)
                }

                val centerX = boardRect.left + cellSpacing + (dragState.targetCol + 0.5f) * (cellSize + cellSpacing)
                val centerY = boardRect.top + cellSpacing + (dragState.targetRow + 0.5f) * (cellSize + cellSpacing)

                val outerRadius = (cellSize + cellSpacing) * 1.48f
                val innerRadius = (cellSize + cellSpacing) * 1.05f

                val rotOuter = (now % 2400L) / 2400f * 360f
                val rotInner = -(now % 1600L) / 1600f * 360f

                // Sleek rotating dashed gravity field rings
                canvas.withSave {
                    rotate(rotOuter, centerX, centerY)
                    drawCircle(centerX, centerY, outerRadius, vortexOuterDashedPaint)
                }
                canvas.withSave {
                    rotate(rotInner, centerX, centerY)
                    drawCircle(centerX, centerY, innerRadius, vortexInnerDashedPaint)
                }

                // Lock-on corner brackets for cells / Cores inside 3x3
                for (index in special.directClearedCellIndices) {
                    val r = index / 8
                    val c = index % 8
                    calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                    val bracketLen = 8f * density
                    val left = tempCellRect.left
                    val top = tempCellRect.top
                    val right = tempCellRect.right
                    val bottom = tempCellRect.bottom

                    // Corner Lock Brackets
                    canvas.drawLine(left, top, left + bracketLen, top, lockOnBracketPaint)
                    canvas.drawLine(left, top, left, top + bracketLen, lockOnBracketPaint)
                    canvas.drawLine(right, top, right - bracketLen, top, lockOnBracketPaint)
                    canvas.drawLine(right, top, right, top + bracketLen, lockOnBracketPaint)
                    canvas.drawLine(left, bottom, left + bracketLen, bottom, lockOnBracketPaint)
                    canvas.drawLine(left, bottom, left, bottom - bracketLen, lockOnBracketPaint)
                    canvas.drawLine(right, bottom, right - bracketLen, bottom, lockOnBracketPaint)
                    canvas.drawLine(right, bottom, right, bottom - bracketLen, lockOnBracketPaint)
                }
            }
            SpecialBlockType.NOVA_CORE_EXPLOSION -> {
                val special = SpecialBlockSolver.evaluateSpecialClear(shape, dragState.targetCol, dragState.targetRow)

                // 1. Single continuous stepped diamond-starburst outer perimeter Path
                var setMask = 0L
                for (index in special.directClearedCellIndices) {
                    val r = index / 8
                    val c = index % 8
                    if (c in 0..7 && r in 0..7) {
                        setMask = setMask or (1L shl (r * 8 + c))
                    }
                }

                fun isSet(c: Int, r: Int): Boolean =
                    c in 0..7 && r in 0..7 && ((setMask and (1L shl (r * 8 + c))) != 0L)

                var edgeCount = 0
                for (r in 0 until 8) {
                    for (c in 0 until 8) {
                        if (isSet(c, r)) {
                            val l = boardRect.left + cellSpacing + c * (cellSize + cellSpacing)
                            val t = boardRect.top + cellSpacing + r * (cellSize + cellSpacing)
                            val rPx = l + cellSize
                            val bPx = t + cellSize

                            // Top edge
                            if (!isSet(c, r - 1) && edgeCount < 32) {
                                novaEdgeX1[edgeCount] = l
                                novaEdgeY1[edgeCount] = t
                                novaEdgeX2[edgeCount] = rPx
                                novaEdgeY2[edgeCount] = t
                                novaEdgeUsed[edgeCount] = false
                                edgeCount++
                            }
                            // Right edge
                            if (!isSet(c + 1, r) && edgeCount < 32) {
                                novaEdgeX1[edgeCount] = rPx
                                novaEdgeY1[edgeCount] = t
                                novaEdgeX2[edgeCount] = rPx
                                novaEdgeY2[edgeCount] = bPx
                                novaEdgeUsed[edgeCount] = false
                                edgeCount++
                            }
                            // Bottom edge
                            if (!isSet(c, r + 1) && edgeCount < 32) {
                                novaEdgeX1[edgeCount] = rPx
                                novaEdgeY1[edgeCount] = bPx
                                novaEdgeX2[edgeCount] = l
                                novaEdgeY2[edgeCount] = bPx
                                novaEdgeUsed[edgeCount] = false
                                edgeCount++
                            }
                            // Left edge
                            if (!isSet(c - 1, r) && edgeCount < 32) {
                                novaEdgeX1[edgeCount] = l
                                novaEdgeY1[edgeCount] = bPx
                                novaEdgeX2[edgeCount] = l
                                novaEdgeY2[edgeCount] = t
                                novaEdgeUsed[edgeCount] = false
                                edgeCount++
                            }
                        }
                    }
                }

                novaPerimeterPath.reset()
                if (edgeCount > 0) {
                    var currX = novaEdgeX1[0]
                    var currY = novaEdgeY1[0]
                    novaPerimeterPath.moveTo(currX, currY)
                    novaPerimeterPath.lineTo(novaEdgeX2[0], novaEdgeY2[0])
                    novaEdgeUsed[0] = true
                    currX = novaEdgeX2[0]
                    currY = novaEdgeY2[0]

                    var added = 1
                    val maxGap = cellSpacing * 1.5f
                    while (added < edgeCount) {
                        var bestIdx = -1
                        var minSqDist = Float.MAX_VALUE
                        for (i in 0 until edgeCount) {
                            if (!novaEdgeUsed[i]) {
                                val dx = novaEdgeX1[i] - currX
                                val dy = novaEdgeY1[i] - currY
                                val sqDist = dx * dx + dy * dy
                                if (sqDist < minSqDist) {
                                    minSqDist = sqDist
                                    bestIdx = i
                                }
                            }
                        }
                        if (bestIdx != -1 && minSqDist <= maxGap * maxGap + 1f) {
                            novaPerimeterPath.lineTo(novaEdgeX2[bestIdx], novaEdgeY2[bestIdx])
                            novaEdgeUsed[bestIdx] = true
                            currX = novaEdgeX2[bestIdx]
                            currY = novaEdgeY2[bestIdx]
                            added++
                        } else {
                            break
                        }
                    }
                    novaPerimeterPath.close()

                    canvas.drawPath(novaPerimeterPath, novaPerimeterFillPaint)
                    canvas.drawPath(novaPerimeterPath, novaPerimeterGlowPaint)
                    canvas.drawPath(novaPerimeterPath, novaPerimeterRimPaint)

                    val pulseAlpha = (100 + sin(now / 150.0) * 70).toInt().coerceIn(0, 255)
                    novaPerimeterInnerPulsePaint.alpha = pulseAlpha
                    canvas.drawPath(novaPerimeterPath, novaPerimeterInnerPulsePaint)
                }

                // 2. Crisp bullseye reticle on epicenter (targetCol, targetRow)
                val epicenterX = boardRect.left + cellSpacing + (dragState.targetCol + 0.5f) * (cellSize + cellSpacing)
                val epicenterY = boardRect.top + cellSpacing + (dragState.targetRow + 0.5f) * (cellSize + cellSpacing)
                val bullseyeR = cellSize * 0.45f
                val rotAngle = (now % 2000L) / 2000f * 360f

                canvas.withSave {
                    rotate(rotAngle, epicenterX, epicenterY)
                    drawCircle(epicenterX, epicenterY, bullseyeR, bullseyeReticlePaint)
                    drawCircle(epicenterX, epicenterY, bullseyeR * 0.5f, bullseyeReticlePaint)
                    repeat(4) {
                        rotate(90f, epicenterX, epicenterY)
                        drawLine(epicenterX + bullseyeR * 0.5f, epicenterY, epicenterX + bullseyeR * 1.1f, epicenterY, bullseyeReticlePaint)
                    }
                }

                // 3. Glowing corner lock-on brackets on every occupied block or Core inside the 13 starburst cells
                for (index in special.directClearedCellIndices) {
                    val r = index / 8
                    val c = index % 8
                    val isOccupied = engine.getGridValue(c, r) != 0
                    val isCore = isAdventureModeActive && adventureGrid != null &&
                            adventureGrid[r][c].isCore &&
                            adventureGrid[r][c].coreIntegrity != CoreIntegrity.DESTROYED

                    if (isOccupied || isCore) {
                        calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)
                        val bracketLen = 8f * density
                        val left = tempCellRect.left
                        val top = tempCellRect.top
                        val right = tempCellRect.right
                        val bottom = tempCellRect.bottom

                        canvas.drawLine(left, top, left + bracketLen, top, crimsonLockOnBracketPaint)
                        canvas.drawLine(left, top, left, top + bracketLen, crimsonLockOnBracketPaint)
                        canvas.drawLine(right, top, right - bracketLen, top, crimsonLockOnBracketPaint)
                        canvas.drawLine(right, top, right, top + bracketLen, crimsonLockOnBracketPaint)
                        canvas.drawLine(left, bottom, left + bracketLen, bottom, crimsonLockOnBracketPaint)
                        canvas.drawLine(left, bottom, left, bottom - bracketLen, crimsonLockOnBracketPaint)
                        canvas.drawLine(right, bottom, right - bracketLen, bottom, crimsonLockOnBracketPaint)
                        canvas.drawLine(right, bottom, right, bottom - bracketLen, crimsonLockOnBracketPaint)
                    }
                }
            }
            else -> {}
        }
    }

    private fun drawComboIndicator(
        canvas: Canvas,
        boardRect: RectF,
        comboStreak: Int,
        comboState: ComboState,
        graceMovesRemaining: Int,
        maxGraceMoves: Int,
        isClashModeActive: Boolean,
        isTimeBlitzModeActive: Boolean,
        now: Long,
        hideForPriorityOverlay: Boolean = false
    ) {
        if (comboStreak < 2 || hideForPriorityOverlay) return

        val hudCenterX = boardRect.centerX()
        val hudCenterY = boardRect.top - (15f * density)

        val primaryColor: Int
        val pipColor: Int
        when (comboState) {
            ComboState.CRITICAL_LAST_MOVE -> {
                val pulse = (sin(now / 70.0) * 0.5 + 0.5).toFloat()
                val alpha = (155 + pulse * 100).toInt()
                val baseColor = Color.parseColor("#FF0055")
                primaryColor = (alpha shl 24) or (baseColor and 0x00FFFFFF)
                pipColor = primaryColor
            }
            ComboState.GRACE_WARNING -> {
                primaryColor = Color.parseColor("#FFD600")
                pipColor = Color.parseColor("#FFD600")
            }
            else -> {
                primaryColor = Color.parseColor("#00E5FF")
                pipColor = Color.parseColor("#00FF66")
            }
        }

        comboTextPaint.color = primaryColor
        comboTextPaint.textSize = if (isClashModeActive) 11f * density else 13f * density
        canvas.drawText("COMBO x$comboStreak", hudCenterX - (24f * density), hudCenterY + (3f * density), comboTextPaint)

        val pipRadius = 3.5f * density
        val pipSpacing = 11f * density
        val pipStartX = hudCenterX + (22f * density)

        for (i in 0 until maxGraceMoves) {
            val cx = pipStartX + i * pipSpacing
            val cy = hudCenterY
            if (i < graceMovesRemaining) {
                bufferPipFillPaint.color = pipColor
                bufferPipFillPaint.alpha = 255
                canvas.drawCircle(cx, cy, pipRadius, bufferPipFillPaint)
                bufferPipBorderPaint.color = Color.WHITE
                bufferPipBorderPaint.alpha = 200
                canvas.drawCircle(cx, cy, pipRadius, bufferPipBorderPaint)
            } else {
                bufferPipFillPaint.color = Color.parseColor("#152238")
                bufferPipFillPaint.alpha = 180
                canvas.drawCircle(cx, cy, pipRadius, bufferPipFillPaint)
                bufferPipBorderPaint.color = Color.parseColor("#263859")
                bufferPipBorderPaint.alpha = 140
                canvas.drawCircle(cx, cy, pipRadius, bufferPipBorderPaint)
            }
        }
    }

    private fun drawQuantumTethers(
        canvas: Canvas,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        isAdventureModeActive: Boolean,
        isCurrentStageBoss: Boolean,
        bossBattleState: BossBattleState,
        adventureGrid: Array<Array<GridCell>>?,
        now: Long,
        sectorId: Int = 1
    ) {
        if (!isAdventureModeActive || !isCurrentStageBoss) return
        if (bossBattleState.phase != BossPhase.SHIELDED || bossBattleState.shieldPylonIndices.isEmpty()) return

        val (primaryCol, accentCol) = sectorBossColors(sectorId)
        tetherGlowPaint.color = primaryCol
        tetherPaint.color = accentCol

        val stride = cellSize + cellSpacing
        val left = boardRect.left + cellSpacing
        val top = boardRect.top + cellSpacing

        val bossCenterX = left + 3.5f * stride
        val bossCenterY = top + 3.5f * stride

        for (pylonIdx in bossBattleState.shieldPylonIndices) {
            val pr = pylonIdx / 8
            val pc = pylonIdx % 8

            // Verify core is actually still active on board
            if (adventureGrid != null) {
                val cell = adventureGrid[pr][pc]
                if (!cell.isCore || cell.coreIntegrity == CoreIntegrity.DESTROYED) continue
            }

            val pylonX = left + pc * stride + (cellSize / 2f)
            val pylonY = top + pr * stride + (cellSize / 2f)

            tetherPath.reset()
            tetherPath.moveTo(bossCenterX, bossCenterY)
            val waveOffset = sin((now / 1000f * 12f) + pr + pc) * 6f * density
            tetherPath.quadTo((bossCenterX + pylonX) / 2f + waveOffset, (bossCenterY + pylonY) / 2f - waveOffset, pylonX, pylonY)
            
            // Pass 1: Outer Plasma Bloom
            tetherGlowPaint.alpha = (95 + sin(now / 1000f * 8f) * 30).toInt().coerceIn(70, 130)
            canvas.drawPath(tetherPath, tetherGlowPaint)

            // Pass 2: Animated Pulse/UV on tethers using Dash effect
            val pulseOffset = (now / 15L) % 200
            tetherPaint.pathEffect = DashPathEffect(tetherDashIntervals, pulseOffset.toFloat() * density)

            tetherPaint.alpha = (180 + sin(now / 1000f * 8f) * 60).toInt().coerceIn(0, 255)
            canvas.drawPath(tetherPath, tetherPaint)
            tetherPaint.pathEffect = null // Reset for next pylon

            // Pass 3: White-hot inner energy filament
            tetherCorePaint.alpha = (155 + sin(now / 1000f * 10f) * 30).toInt().coerceIn(125, 185)
            canvas.drawPath(tetherPath, tetherCorePaint)

            // Particle Flow from Pylon -> Boss Shield (zero PathMeasure / FloatArray allocs)
            tetherPathMeasure.setPath(tetherPath, false)
            val len = tetherPathMeasure.length
            val particleCount = 3
            emblemPaint.style = Paint.Style.FILL
            for (p in 0 until particleCount) {
                val pProgress = 1f - (((now / 750f) + (p.toFloat() / particleCount)) % 1f)
                tetherPathMeasure.getPosTan(pProgress * len, tetherPos, null)

                val pAlpha = if (pProgress < 0.2f) pProgress / 0.2f else if (pProgress > 0.8f) (1f - pProgress) / 0.2f else 1f
                emblemPaint.color = accentCol
                emblemPaint.alpha = (pAlpha * 140).toInt()
                canvas.drawCircle(tetherPos[0], tetherPos[1], 3.2f * density, emblemPaint)

                emblemPaint.color = Color.WHITE
                emblemPaint.alpha = (pAlpha * 255).toInt()
                canvas.drawCircle(tetherPos[0], tetherPos[1], 1.6f * density, emblemPaint)
            }
        }
    }

    private fun drawHazards(canvas: Canvas, boardRect: RectF, cellSize: Float, cellSpacing: Float, hazardGrid: Array<Array<HazardCellState>>?, textureCache: BlockTextureCache, now: Long) {
        if (hazardGrid == null) return
        val pulse = (sin(now / 120.0) * 0.5 + 0.5).toFloat()
        val pulseAlpha = (160 + pulse * 95).toInt()

        for (r in 0 until 8) {
            for (c in 0 until 8) {
                val hazard = hazardGrid[r][c]
                if (hazard.hazardType == AdventureHazardType.EMP_LOCK) {
                    calculateCellRect(r, c, cellSize, cellSpacing, boardRect, tempCellRect)

                    val jammerBmp = textureCache.scaledStasisJammerBoard
                    if (jammerBmp != null) {
                        textureCache.filterPaint.alpha = pulseAlpha
                        textureCache.filterPaint.colorFilter = null
                        canvas.drawBitmap(jammerBmp, null, tempCellRect, textureCache.filterPaint)
                        textureCache.filterPaint.alpha = 255
                    } else {
                        // Fallback hazard background
                        hazardLockPaint.color = Color.parseColor("#993A0410")
                        canvas.drawRoundRect(tempCellRect, 6f * density, 6f * density, hazardLockPaint)
                    }

                    // Pulsing Hazard Red/Orange Outer Border + Row/Col Clear Axis Ticks
                    dangerBorderPaint.color = Color.parseColor("#FF3D00")
                    dangerBorderPaint.alpha = pulseAlpha
                    dangerBorderPaint.strokeWidth = 2.2f * density
                    canvas.drawRoundRect(tempCellRect, 6f * density, 6f * density, dangerBorderPaint)

                    val tickLen = 5f * density
                    dangerBorderPaint.color = Color.parseColor("#FFD600")
                    dangerBorderPaint.alpha = (140 + pulse * 115).toInt()
                    dangerBorderPaint.strokeWidth = 1.6f * density
                    val cx = tempCellRect.centerX()
                    val cy = tempCellRect.centerY()
                    canvas.drawLine(tempCellRect.left - tickLen, cy, tempCellRect.left, cy, dangerBorderPaint)
                    canvas.drawLine(tempCellRect.right, cy, tempCellRect.right + tickLen, cy, dangerBorderPaint)
                    canvas.drawLine(cx, tempCellRect.top - tickLen, cx, tempCellRect.top, dangerBorderPaint)
                    canvas.drawLine(cx, tempCellRect.bottom, cx, tempCellRect.bottom + tickLen, dangerBorderPaint)
                }
            }
        }
    }

    private fun renderBossCoreShield(canvas: Canvas, boardRect: RectF, cellSize: Float, cellSpacing: Float, isCurrentStageBoss: Boolean, bossBattleState: BossBattleState, now: Long, sectorId: Int = 1) {
        if (!isCurrentStageBoss) return
        if (bossBattleState.phase == BossPhase.DEFEATED) return

        val stride = cellSize + cellSpacing
        val centerX = boardRect.left + cellSpacing + 3.5f * stride
        val centerY = boardRect.top + cellSpacing + 3.5f * stride

        val (primaryCol, accentCol) = sectorBossColors(sectorId)
        val isShielded = bossBattleState.phase == BossPhase.SHIELDED
        val pulse = if (isShielded) (sin(now / 150.0) * 0.5 + 0.5).toFloat() else (sin(now / 80.0) * 0.5 + 0.5).toFloat()
        val radius = if (isShielded) cellSize * (1.1f + pulse * 0.1f) else cellSize * (1.15f + pulse * 0.15f)
        val diameter = radius * 2f
        val phaseFlag = if (isShielded) 0f else 1f

        var drewWithShader = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated && diameter > 2f) {
            if (bossShieldRuntimeShader == null) {
                bossShieldRuntimeShader = runCatching { RuntimeShader(CyberSkinShaders.BOSS_SHIELD_AGSL) }.getOrNull()
            }
            val shader = bossShieldRuntimeShader as? RuntimeShader
            if (shader != null) {
                shader.setFloatUniform("uResolution", diameter, diameter)
                shader.setFloatUniform("uTime", (now % 62831L) / 1000f)
                shader.setFloatUniform("uPhase", phaseFlag)
                shader.setFloatUniform(
                    "uPrimaryColor",
                    Color.red(primaryCol) / 255f,
                    Color.green(primaryCol) / 255f,
                    Color.blue(primaryCol) / 255f
                )
                shader.setFloatUniform(
                    "uAccentColor",
                    Color.red(accentCol) / 255f,
                    Color.green(accentCol) / 255f,
                    Color.blue(accentCol) / 255f
                )
                bossShieldShaderPaint.shader = shader
                canvas.withSave {
                    translate(centerX - radius, centerY - radius)
                    drawRect(0f, 0f, diameter, diameter, bossShieldShaderPaint)
                }
                bossShieldShaderPaint.shader = null
                drewWithShader = true
            }
        }

        if (!drewWithShader) {
            if (isShielded) {
                bossShieldFillPaint.color = primaryCol
                bossShieldFillPaint.alpha = (60 + pulse * 40).toInt()
                canvas.drawCircle(centerX, centerY, radius, bossShieldFillPaint)

                bossShieldPaint.color = accentCol
                bossShieldPaint.alpha = (180 + pulse * 75).toInt()
                canvas.drawCircle(centerX, centerY, radius, bossShieldPaint)
            } else {
                bossShieldFillPaint.color = Color.parseColor("#FF0055")
                bossShieldFillPaint.alpha = (25 + pulse * 20).toInt()
                canvas.drawCircle(centerX, centerY, radius, bossShieldFillPaint)

                bossShieldPaint.color = Color.parseColor("#FFD600")
                bossShieldPaint.alpha = (120 + pulse * 40).toInt()
                canvas.drawCircle(centerX, centerY, radius, bossShieldPaint)
            }
        }

        // Rotating vector perimeter brackets
        tempBossShieldRect.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        bossShieldPaint.color = if (isShielded) accentCol else 0xFFFFD600.toInt()
        bossShieldPaint.alpha = if (isShielded) (190 + pulse * 65).toInt() else (140 + pulse * 55).toInt()
        val rotBase = ((now % 3600L) / 3600f) * 360f * (if (isShielded) 1f else -1.4f)
        for (i in 0 until 3) {
            canvas.drawArc(tempBossShieldRect, rotBase + i * 120f, 42f, false, bossShieldPaint)
        }

        // Central Boss Core Diamond/Octagon Crown Ring to distinguish from surrounding pylons
        val crownR = cellSize * 0.56f
        bossCoreEmblemPath.reset()
        for (i in 0 until 4) {
            val angleRad = Math.toRadians((rotBase * -0.7f + i * 90f).toDouble())
            val px = centerX + (cos(angleRad) * crownR).toFloat()
            val py = centerY + (sin(angleRad) * crownR).toFloat()
            if (i == 0) bossCoreEmblemPath.moveTo(px, py) else bossCoreEmblemPath.lineTo(px, py)
        }
        bossCoreEmblemPath.close()
        bossShieldPaint.color = if (isShielded) accentCol else 0xFFFF0055.toInt()
        bossShieldPaint.alpha = (170 + pulse * 80).toInt()
        canvas.drawPath(bossCoreEmblemPath, bossShieldPaint)
    }

    private fun renderMilestoneBanner(canvas: Canvas, boardRect: RectF, banner: MilestoneBannerState, now: Long) {
        if (!banner.isActive) return
        val elapsed = now - banner.startTimeMs
        if (elapsed >= banner.durationMs) {
            banner.isActive = false
            return
        }
        val progress = elapsed.toFloat() / banner.durationMs.toFloat()
        val alpha = when {
            progress < 0.15f -> (progress / 0.15f)
            progress > 0.75f -> ((1.0f - progress) / 0.25f)
            else -> 1.0f
        }.coerceIn(0f, 1f)
        val scale = when {
            progress < 0.15f -> 0.85f + (progress / 0.15f) * 0.15f
            progress < 0.25f -> 1.0f + sin((progress - 0.15f) / 0.10f * Math.PI.toFloat()) * 0.08f
            else -> 1.0f
        }
        val cx = boardRect.centerX()
        val cy = max(boardRect.top + (28f * density), boardRect.top + (70f * density) - progress * (16f * density))

        milestoneTextPaint.textSize = 13f * density
        val textWidth = milestoneTextPaint.measureText(banner.text)
        val fontMetrics = milestoneTextPaint.fontMetrics
        val fontHeight = fontMetrics.bottom - fontMetrics.top
        val textBaselineOffset = -(fontMetrics.ascent + fontMetrics.descent) / 2f

        val bw = (textWidth + 36f * density).coerceAtLeast(240f * density)
        val bh = (fontHeight + 16f * density).coerceAtLeast(40f * density)
        tempMilestoneRect.set(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f)

        canvas.withSave {
            scale(scale, scale, cx, cy)
            milestoneBgPaint.alpha = (alpha * 230).toInt()
            canvas.drawRoundRect(tempMilestoneRect, 8f * density, 8f * density, milestoneBgPaint)
            milestoneGlowPaint.color = banner.color
            milestoneGlowPaint.alpha = (alpha * 90).toInt()
            canvas.drawRoundRect(tempMilestoneRect, 8f * density, 8f * density, milestoneGlowPaint)
            milestoneBorderPaint.color = banner.color
            milestoneBorderPaint.alpha = (alpha * 200).toInt()
            canvas.drawRoundRect(tempMilestoneRect, 8f * density, 8f * density, milestoneBorderPaint)

            milestoneTextPaint.color = banner.color
            milestoneTextPaint.alpha = (alpha * 255).toInt()
            canvas.drawText(banner.text, cx, cy + textBaselineOffset, milestoneTextPaint)
        }
    }

    private fun renderDangerVignette(canvas: Canvas, boardRect: RectF, boardFillRatio: Float, now: Long, isReducedFlash: Boolean = false) {
        if (boardFillRatio < 0.78f) return
        val intensity = ((boardFillRatio - 0.78f) / 0.22f).coerceIn(0f, 1f)
        val alpha = if (isReducedFlash) {
            (0.20f * intensity * 255).toInt() // Steady, gentle vignette with zero strobing
        } else {
            val pulse = (sin(now / 180.0) * 0.5 + 0.5).toFloat()
            ((0.35f + 0.65f * pulse) * intensity * 255).toInt()
        }
        dangerBorderPaint.color = Color.argb(alpha, 255, 0, 85)
        reusableDangerRect.set(
            boardRect.left - 5f * density,
            boardRect.top - 5f * density,
            boardRect.right + 5f * density,
            boardRect.bottom + 5f * density
        )
        canvas.drawRoundRect(reusableDangerRect, 8f * density, 8f * density, dangerBorderPaint)
    }

    private fun renderPredictiveBeams(
        canvas: Canvas,
        dragState: DragState,
        adventureGrid: Array<Array<GridCell>>,
        boardRect: RectF,
        cellSize: Float,
        cellSpacing: Float,
        now: Long
    ) {
        val rowsMask = dragState.rowsToClearMask
        val colsMask = dragState.colsToClearMask
        if (rowsMask == 0 && colsMask == 0) return

        val pulse = (sin(now / 100.0) * 0.4 + 0.6).toFloat()
        predictiveBeamPaint.alpha = (77 * pulse).toInt()
        predictiveBeamCorePaint.alpha = (255 * pulse).toInt()

        for (r in 0 until 8) {
            if ((rowsMask and (1 shl r)) != 0) {
                var hasTarget = false
                for (c in 0 until 8) {
                    val cell = adventureGrid[r][c]
                    if (cell.isCore && (cell.coreKind == CoreKind.AMBER_FURNACE || cell.coreKind == CoreKind.CRIMSON_CIPHER_LOCKED) && cell.coreIntegrity != CoreIntegrity.DESTROYED) {
                        hasTarget = true
                        break
                    }
                }
                if (hasTarget) {
                    val top = boardRect.top + cellSpacing + r * (cellSize + cellSpacing)
                    tempRectF.set(boardRect.left, top, boardRect.right, top + cellSize)
                    canvas.drawRect(tempRectF, predictiveBeamPaint)
                    canvas.drawLine(boardRect.left, top + cellSize / 2f, boardRect.right, top + cellSize / 2f, predictiveBeamCorePaint)
                }
            }
        }

        for (c in 0 until 8) {
            if ((colsMask and (1 shl c)) != 0) {
                var hasTarget = false
                for (r in 0 until 8) {
                    val cell = adventureGrid[r][c]
                    if (cell.isCore && (cell.coreKind == CoreKind.AMBER_FURNACE || cell.coreKind == CoreKind.CRIMSON_CIPHER_LOCKED) && cell.coreIntegrity != CoreIntegrity.DESTROYED) {
                        hasTarget = true
                        break
                    }
                }
                if (hasTarget) {
                    val left = boardRect.left + cellSpacing + c * (cellSize + cellSpacing)
                    tempRectF.set(left, boardRect.top, left + cellSize, boardRect.bottom)
                    canvas.drawRect(tempRectF, predictiveBeamPaint)
                    canvas.drawLine(left + cellSize / 2f, boardRect.top, left + cellSize / 2f, boardRect.bottom, predictiveBeamCorePaint)
                }
            }
        }
    }



    private fun calculateCellRect(r: Int, c: Int, size: Float, spacing: Float, board: RectF, out: RectF) {
        val left = board.left + spacing + c * (size + spacing)
        val top = board.top + spacing + r * (size + spacing)
        out.set(left, top, left + size, top + size)
    }
}
