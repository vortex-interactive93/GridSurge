package com.example.gridsurge.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.annotation.RawRes
import com.example.gridsurge.R
import kotlinx.coroutines.*

enum class AudioPriority(val level: Int) {
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    CRITICAL(4)
}

enum class VoicePackId(val prefix: String, val displayName: String) {
    DEFAULT("", "Standard Comm-Link"),
    CYBER_AI("cyber", "Cyber Nexus AI"),
    SOLAR_PILOT("solar", "Solar Strike Comms"),
    VOID_ORACLE("void", "Voidborn Entity")
}

enum class SfxType(@RawRes val rawResId: Int) {
    // Touch & Spawner
    TILE_PICKUP(R.raw.sfx_tile_pickup),
    SPECIAL_PICKUP(R.raw.sfx_special_pickup),
    SNAP_TICK(R.raw.sfx_snap_tick),
    BLOCK_PLACE_2(R.raw.sfx_block_place_2),
    BLOCK_PLACE_3(R.raw.sfx_block_place_3),
    SPECIAL_BLOCK_PLACE(R.raw.sfx_special_block_place),
    TILE_DROP(R.raw.sfx_tile_drop),
    INVALID_MOVE(R.raw.sfx_invalid_move),
    TRAY_REFILL(R.raw.sfx_tray_refill),

    // Theme-Aware Line Clears
    CLEAR_DIGITAL(R.raw.sfx_clear_digital),
    CLEAR_FIRE(R.raw.sfx_clear_fire),
    CLEAR_GLASS(R.raw.sfx_clear_glass),
    CLEAR_VOID(R.raw.sfx_clear_void),

    // Combos & Power Surges
    LASER_SWEEP(R.raw.sfx_laser_sweep),
    LIGHTNING_STRIKE(R.raw.sfx_lightning_strike),
    OVERDRIVE_ACTIVATE(R.raw.sfx_overdrive_activate),
    MEGA_BLITZ(R.raw.sfx_mega_blitz),
    EMP_SHOCKWAVE(R.raw.sfx_emp_shockwave),
    EMP_DENIAL_THUMP(R.raw.sfx_invalid_move), // Reusing invalid_move as fallback for denial thump

    // Objectives, Hazards & Lifecycles
    CORE_CRACK(R.raw.sfx_core_crack),
    CORE_SHATTER(R.raw.sfx_core_shatter),
    SYSTEM_OFFLINE(R.raw.sfx_system_offline),
    LEVEL_COMPLETE(R.raw.sfx_level_complete),
    OBJECTIVE_COMPLETE(R.raw.sfx_objective_complete),
    BONUS_UNLOCKED(R.raw.sfx_objective_complete),
    STAR_REWARD(R.raw.sfx_star_reward),

    // UI & Navigation (Supports both BUTTON_CLICK and UI_CONFIRM)
    BUTTON_CLICK(R.raw.sfx_ui_confirm),
    UI_CONFIRM(R.raw.sfx_ui_confirm),
    UI_BACK(R.raw.sfx_ui_cancel),
    CAROUSEL_SNAP(R.raw.sfx_snap_tick),
    MODE_DRAWER_OPEN(R.raw.sfx_modal_whoosh),
    MODE_LOCK_IN(R.raw.sfx_ui_confirm),
    MODAL_WHOOSH(R.raw.sfx_modal_whoosh),

    // Sci-Fi Kinetic & Staging
    CARD_SLAM(R.raw.sfx_card_slam),
    THRUSTER_BURST(R.raw.sfx_thruster_burst),
    AIRLOCK_OPEN(R.raw.sfx_airlock_open),
    AIRLOCK_CLOSE(R.raw.sfx_airlock_close),
    STASIS_FIELD(R.raw.sfx_stasis_field),
    CORE_EXPLOSION(R.raw.sfx_core_explosion),
    TOXIC_CLEAR(R.raw.sfx_toxic_clear),
    LASER_LARGE(R.raw.sfx_laser_large),
    REACTOR_HUM(R.raw.sfx_reactor_hum),

    // Theme-Aware Block Skin Placement
    SKIN_GLASS_PLACE(R.raw.sfx_skin_glass_place),
    SKIN_METAL_PLACE(R.raw.sfx_skin_metal_place),
    SKIN_SOLAR_PLACE(R.raw.sfx_skin_solar_place),
    CORE_IMPACT(R.raw.sfx_core_impact),
    RANK_CHIME(R.raw.sfx_rank_chime),

    // Tactile UI Sounds
    STAR_TOGGLE(R.raw.sfx_star_toggle),
    SETTING_TOGGLE(R.raw.sfx_setting_toggle),
    EMOTE_HOVER(R.raw.sfx_emote_hover),
    UI_CLICK(R.raw.sfx_ui_click),
    GESTURE_RELEASE(R.raw.sfx_gesture_release),

    // Digital Synth Power-Ups & Relics
    AUGMENT_DRAFTED(R.raw.sfx_augment_drafted),
    RELIC_READY(R.raw.sfx_relic_ready),
    WARP_VORTEX(R.raw.sfx_warp_vortex),
    FEVER_SURGE(R.raw.sfx_fever_surge),
    WAVE_CLEARED(R.raw.sfx_wave_cleared),

    // Interface & Anomaly Sounds
    GLITCH_PULSE(R.raw.sfx_glitch_pulse),
    INVALID_DROP(R.raw.sfx_invalid_drop),
    PROFILE_CONFIRM(R.raw.sfx_profile_confirm),
    CAROUSEL_SWIPE(R.raw.sfx_carousel_swipe),
    UI_CANCEL(R.raw.sfx_ui_cancel)
}

enum class VoxAction(val actionKey: String, val priority: AudioPriority, val cooldownMs: Long) {
    DEPLOY("deploy", AudioPriority.HIGH, 1000L),
    DOUBLE_BLITZ("double_blitz", AudioPriority.MEDIUM, 2000L),
    TRIPLE_BLITZ("triple_blitz", AudioPriority.MEDIUM, 2500L),
    MEGA_BLITZ("mega_blitz", AudioPriority.HIGH, 3000L),
    OVERDRIVE("overdrive", AudioPriority.HIGH, 3500L),
    UNSTOPPABLE("unstoppable", AudioPriority.HIGH, 4000L),
    CATALYST_DETONATED("catalyst", AudioPriority.HIGH, 2500L),
    GUARDIAN_NEUTRALIZED("catalyst", AudioPriority.HIGH, 2500L),
    CORE_CRACKED("core_breached", AudioPriority.MEDIUM, 2000L),
    ENERGY_HARMONIZED("perfect_clear", AudioPriority.MEDIUM, 3000L),
    EMP_DEPLOYED("emp_deployed", AudioPriority.HIGH, 3000L),
    GRID_CRITICAL("grid_critical", AudioPriority.CRITICAL, 8000L),
    PERFECT_CLEAR("perfect_clear", AudioPriority.CRITICAL, 1500L),
    OBJECTIVE_DONE("objective_done", AudioPriority.HIGH, 2000L),
    SECTOR_CLEARED("sector_cleared", AudioPriority.CRITICAL, 2000L),
    NEW_RECORD("new_record", AudioPriority.HIGH, 2000L),
    RIVAL_PASS("rival_pass", AudioPriority.HIGH, 4000L),
    TOP_100("top_100", AudioPriority.HIGH, 3000L),
    LEAD_SECURED("objective_done", AudioPriority.HIGH, 2000L),
    LEAD_LOST("rival_pass", AudioPriority.HIGH, 4000L),
    VICTORY("sector_cleared", AudioPriority.CRITICAL, 2000L),
    GAME_OVER("game_over", AudioPriority.CRITICAL, 0L)
}

// Backward-compatible typealias for legacy screens referencing VoxCue
typealias VoxCue = VoxAction

enum class HapticType {
    PICKUP,
    MAGNETIC_SNAP,
    MULTI_LINE_CLEAR,
    BOSS_PHASE_BREAK,
    LIGHT_TICK,
    CLICK,
    HEAVY_IMPACT,
    DOUBLE_CRACK,
    SURGE_EXPLOSION
}

object SfxManager {
    private const val TAG = "SfxManager"
    private const val MAX_STREAMS = 24

    private var soundPool: SoundPool? = null
    
    // Flat primitive lookup tables (Zero GC allocation in game loop)
    private val sfxSoundIds = IntArray(SfxType.entries.size)
    private val voxSoundMatrix = Array(VoicePackId.entries.size) { IntArray(VoxAction.entries.size) }
    private val rawResToSoundId = java.util.concurrent.ConcurrentHashMap<Int, Int>()
    private val loadedVoicePacks = java.util.concurrent.ConcurrentHashMap.newKeySet<VoicePackId>()
    private val loadedSoundIds = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private var appContext: Context? = null

    // Single-Channel VOX State Machine
    private var activeVoxStreamId: Int = 0
    private var activeVoxPriority: AudioPriority = AudioPriority.LOW
    private var lastVoxTimestamp: Long = 0L
    private var activeVoxEndTimestamp: Long = 0L
    private var lastCriticalWarningTimestamp: Long = 0L
    private var lastCarouselSwipeTimestamp: Long = 0L
    private const val MIN_VOX_GAP_MS = 450L

    // Runtime Configuration
    var activeVoicePack: VoicePackId = VoicePackId.DEFAULT
        set(value) {
            field = value
            val ctx = appContext
            if (ctx != null && soundPool != null && !loadedVoicePacks.contains(value)) {
                audioScope.launch(Dispatchers.IO) {
                    preloadVoicePack(ctx, value)
                }
            }
        }
    var activeVoxPackKey: String
        get() = activeVoicePack.prefix
        set(value) {
            activeVoicePack = VoicePackId.entries.firstOrNull { it.prefix == value } ?: VoicePackId.DEFAULT
        }
    var isSfxMuted: Boolean = false
    var isVoxMuted: Boolean = false
        set(value) {
            field = value
            if (value && activeVoxStreamId != 0) {
                soundPool?.stop(activeVoxStreamId)
                activeVoxStreamId = 0
                activeVoxEndTimestamp = 0L
            }
        }
    var isHapticsMuted: Boolean = false
    var sfxVolume: Float = 0.85f
    var voxVolume: Float = 1.0f
    var bgmVolume: Float = 0.5f

    var isPvpModeActive: Boolean = false

    var voxVolumeScale: Float = 1.0f
    var sfxVolumeScale: Float = 1.0f
    var bgmVolumeScale: Float = 1.0f

    private var placeAlternateFlag = false

    private var vibrator: Vibrator? = null
    private var supportsTick: Boolean = false
    private var supportsClick: Boolean = false
    private var supportsLowTick: Boolean = false
    private var supportsThud: Boolean = false
    private var supportsQuickRise: Boolean = false
    private var supportsQuickFall: Boolean = false

    // Grounded dark cyberpunk harmonic scale (capped well below shrill 2.0x)
    private val DARK_CYBER_PITCH_LADDER = floatArrayOf(
        0.92f,  // Combo 1
        0.98f,  // Combo 2
        1.05f,  // Combo 3
        1.12f,  // Combo 4
        1.19f,  // Combo 5
        1.26f,  // Combo 6
        1.33f,  // Combo 7
        1.41f   // Combo 8+
    )

    private val audioScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var sfxDuckJob: Job? = null
    @Volatile private var activeVoxDuckingFactor: Float = 1.0f

    fun initialize(context: Context) {
        if (soundPool != null) return
        val safeAppContext = context.applicationContext
        this.appContext = safeAppContext

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        soundPool = SoundPool.Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(audioAttributes)
            .build().also { pool ->
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        loadedSoundIds.add(sampleId)
                    }
                }
            }

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = safeAppContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            safeAppContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            vibrator?.let { vib ->
                try {
                    val rFlags = vib.arePrimitivesSupported(
                        VibrationEffect.Composition.PRIMITIVE_TICK,
                        VibrationEffect.Composition.PRIMITIVE_CLICK,
                        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                        VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
                    )
                    supportsTick = rFlags.getOrElse(0) { false }
                    supportsClick = rFlags.getOrElse(1) { false }
                    supportsQuickRise = rFlags.getOrElse(2) { false }
                    supportsQuickFall = rFlags.getOrElse(3) { false }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val sFlags = vib.arePrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
                            VibrationEffect.Composition.PRIMITIVE_THUD
                        )
                        supportsLowTick = sFlags.getOrElse(0) { false }
                        supportsThud = sFlags.getOrElse(1) { false }
                    }
                } catch (_: Throwable) {
                    supportsTick = false
                    supportsClick = false
                    supportsLowTick = false
                    supportsThud = false
                    supportsQuickRise = false
                    supportsQuickFall = false
                }
            }
        }

        audioScope.launch(Dispatchers.IO) {
            preloadAudioAssets(safeAppContext)
        }
    }

    private fun loadSoundDeduplicated(pool: SoundPool, context: Context, @RawRes resId: Int): Int {
        if (resId == 0) return 0
        rawResToSoundId[resId]?.let { return it }
        return try {
            val loaded = pool.load(context, resId, 1)
            if (loaded != 0) {
                rawResToSoundId.putIfAbsent(resId, loaded) ?: loaded
            } else {
                0
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed preloading sound resId=$resId", e)
            0
        }
    }

    private fun preloadVoicePack(context: Context, pack: VoicePackId) {
        val pool = soundPool ?: return
        if (!loadedVoicePacks.add(pack)) return
        val packIndex = pack.ordinal
        VoxAction.entries.forEachIndexed { actionIndex, action ->
            val resId = getVoxResourceId(pack, action)
            if (resId != 0) {
                voxSoundMatrix[packIndex][actionIndex] = loadSoundDeduplicated(pool, context, resId)
            }
        }
    }

    private fun preloadAudioAssets(context: Context) {
        val pool = soundPool ?: return

        // 1. Preload deduplicated SFX Assets off the main thread
        SfxType.entries.forEachIndexed { index, sfx ->
            val resId = getSfxResourceId(sfx)
            if (resId != 0) {
                sfxSoundIds[index] = loadSoundDeduplicated(pool, context, resId)
            }
        }

        // 2. Preload DEFAULT fallback + active VOX pack only (additional packs load lazily on equip)
        preloadVoicePack(context, VoicePackId.DEFAULT)
        if (activeVoicePack != VoicePackId.DEFAULT) {
            preloadVoicePack(context, activeVoicePack)
        }
    }

    private fun getSfxResourceId(type: SfxType): Int = type.rawResId

    private fun getVoxResourceId(pack: VoicePackId, action: VoxAction): Int {
        return when (pack) {
            VoicePackId.DEFAULT -> when (action) {
                VoxAction.DEPLOY -> R.raw.vox_deploy
                VoxAction.DOUBLE_BLITZ -> R.raw.vox_double_blitz
                VoxAction.TRIPLE_BLITZ -> R.raw.vox_triple_blitz
                VoxAction.MEGA_BLITZ -> R.raw.vox_mega_blitz
                VoxAction.OVERDRIVE -> R.raw.vox_overdrive
                VoxAction.UNSTOPPABLE -> R.raw.vox_unstoppable
                VoxAction.CATALYST_DETONATED, VoxAction.GUARDIAN_NEUTRALIZED -> R.raw.vox_catalyst_blast
                VoxAction.CORE_CRACKED -> R.raw.vox_core_breached
                VoxAction.ENERGY_HARMONIZED, VoxAction.PERFECT_CLEAR -> R.raw.vox_perfect_clear
                VoxAction.EMP_DEPLOYED -> R.raw.vox_emp_deployed
                VoxAction.GRID_CRITICAL -> R.raw.vox_grid_critical
                VoxAction.OBJECTIVE_DONE, VoxAction.LEAD_SECURED -> R.raw.vox_objective_done
                VoxAction.SECTOR_CLEARED, VoxAction.VICTORY -> R.raw.vox_sector_cleared
                VoxAction.NEW_RECORD -> R.raw.vox_new_record
                VoxAction.RIVAL_PASS, VoxAction.LEAD_LOST -> R.raw.vox_rival_pass
                VoxAction.TOP_100 -> R.raw.vox_top_100
                VoxAction.GAME_OVER -> R.raw.vox_game_over
            }
            VoicePackId.CYBER_AI -> when (action) {
                VoxAction.DEPLOY -> R.raw.vox_cyber_deploy
                VoxAction.DOUBLE_BLITZ -> R.raw.vox_cyber_double_blitz
                VoxAction.TRIPLE_BLITZ -> R.raw.vox_cyber_triple_blitz
                VoxAction.MEGA_BLITZ -> R.raw.vox_cyber_mega_blitz
                VoxAction.OVERDRIVE -> R.raw.vox_cyber_overdrive
                VoxAction.UNSTOPPABLE -> R.raw.vox_cyber_unstoppable
                VoxAction.CATALYST_DETONATED, VoxAction.GUARDIAN_NEUTRALIZED -> R.raw.vox_cyber_catalyst
                VoxAction.ENERGY_HARMONIZED, VoxAction.PERFECT_CLEAR -> R.raw.vox_cyber_perfect_clear
                VoxAction.EMP_DEPLOYED -> R.raw.vox_cyber_emp_deployed
                VoxAction.GRID_CRITICAL -> R.raw.vox_cyber_grid_critical
                VoxAction.OBJECTIVE_DONE, VoxAction.LEAD_SECURED -> R.raw.vox_cyber_objective_done
                VoxAction.SECTOR_CLEARED, VoxAction.VICTORY -> R.raw.vox_cyber_sector_cleared
                VoxAction.NEW_RECORD -> R.raw.vox_cyber_new_record
                VoxAction.RIVAL_PASS, VoxAction.LEAD_LOST -> R.raw.vox_cyber_rival_pass
                VoxAction.TOP_100 -> R.raw.vox_cyber_top_100
                VoxAction.GAME_OVER -> R.raw.vox_cyber_game_over
                else -> getVoxResourceId(VoicePackId.DEFAULT, action)
            }
            VoicePackId.SOLAR_PILOT -> when (action) {
                VoxAction.DEPLOY -> R.raw.vox_solar_deploy
                VoxAction.DOUBLE_BLITZ -> R.raw.vox_solar_double_blitz
                VoxAction.TRIPLE_BLITZ -> R.raw.vox_solar_triple_blitz
                VoxAction.MEGA_BLITZ -> R.raw.vox_solar_mega_blitz
                VoxAction.OVERDRIVE -> R.raw.vox_solar_overdrive
                VoxAction.UNSTOPPABLE -> R.raw.vox_solar_unstoppable
                VoxAction.CATALYST_DETONATED, VoxAction.GUARDIAN_NEUTRALIZED -> R.raw.vox_solar_catalyst
                VoxAction.ENERGY_HARMONIZED, VoxAction.PERFECT_CLEAR -> R.raw.vox_solar_perfect_clear
                VoxAction.EMP_DEPLOYED -> R.raw.vox_solar_emp_deployed
                VoxAction.GRID_CRITICAL -> R.raw.vox_solar_grid_critical
                VoxAction.OBJECTIVE_DONE, VoxAction.LEAD_SECURED -> R.raw.vox_solar_objective_done
                VoxAction.SECTOR_CLEARED, VoxAction.VICTORY -> R.raw.vox_solar_sector_cleared
                VoxAction.NEW_RECORD -> R.raw.vox_solar_new_record
                VoxAction.RIVAL_PASS, VoxAction.LEAD_LOST -> R.raw.vox_solar_rival_pass
                VoxAction.TOP_100 -> R.raw.vox_solar_top_100
                VoxAction.GAME_OVER -> R.raw.vox_solar_game_over
                else -> getVoxResourceId(VoicePackId.DEFAULT, action)
            }
            VoicePackId.VOID_ORACLE -> when (action) {
                VoxAction.DEPLOY -> R.raw.vox_void_deploy
                VoxAction.DOUBLE_BLITZ -> R.raw.vox_void_double_blitz
                VoxAction.TRIPLE_BLITZ -> R.raw.vox_void_triple_blitz
                VoxAction.MEGA_BLITZ -> R.raw.vox_void_mega_blitz
                VoxAction.OVERDRIVE -> R.raw.vox_void_overdrive
                VoxAction.UNSTOPPABLE -> R.raw.vox_void_unstoppable
                VoxAction.CATALYST_DETONATED, VoxAction.GUARDIAN_NEUTRALIZED -> R.raw.vox_void_catalyst
                VoxAction.ENERGY_HARMONIZED, VoxAction.PERFECT_CLEAR -> R.raw.vox_void_perfect_clear
                VoxAction.EMP_DEPLOYED -> R.raw.vox_void_emp_deployed
                VoxAction.GRID_CRITICAL -> R.raw.vox_void_grid_critical
                VoxAction.OBJECTIVE_DONE, VoxAction.LEAD_SECURED -> R.raw.vox_void_objective_done
                VoxAction.SECTOR_CLEARED, VoxAction.VICTORY -> R.raw.vox_void_sector_cleared
                VoxAction.NEW_RECORD -> R.raw.vox_void_new_record
                VoxAction.RIVAL_PASS, VoxAction.LEAD_LOST -> R.raw.vox_void_rival_pass
                VoxAction.TOP_100 -> R.raw.vox_void_top_100
                VoxAction.GAME_OVER -> R.raw.vox_void_game_over
                else -> getVoxResourceId(VoicePackId.DEFAULT, action)
            }
        }
    }

    // --- Dynamic Single-Channel VOX Engine ---

    fun playVox(action: VoxAction) {
        if (isVoxMuted || soundPool == null) return

        val now = SystemClock.elapsedRealtime()
        
        // Global minimum gap between ANY vox lines to prevent overlap/clipping
        if (now - lastVoxTimestamp < MIN_VOX_GAP_MS) return

        val isPreviousStillPlaying = activeVoxStreamId != 0 && now < activeVoxEndTimestamp
        if (isPreviousStillPlaying) {
            if (action.priority.level < activeVoxPriority.level) {
                return
            }
            soundPool?.stop(activeVoxStreamId)
            activeVoxStreamId = 0
        } else if ((now - lastVoxTimestamp) < action.cooldownMs) {
            return
        }

        val packIndex = activeVoicePack.ordinal
        val actionIndex = action.ordinal
        
        // Boundary Guard
        if (packIndex >= voxSoundMatrix.size || actionIndex >= voxSoundMatrix[packIndex].size) {
            Log.w(TAG, "VoxAction $action (index $actionIndex) out of bounds for voice matrix. Skipping audio playback.")
            return
        }

        var soundId = voxSoundMatrix[packIndex][actionIndex]

        if (soundId == 0) {
            val defaultOrdinal = VoicePackId.DEFAULT.ordinal
            if (defaultOrdinal < voxSoundMatrix.size && actionIndex < voxSoundMatrix[defaultOrdinal].size) {
                soundId = voxSoundMatrix[defaultOrdinal][actionIndex]
            }
        }
        if (soundId == 0) return

        // 1. Duck BGM
        val speechDurationMs = when (action) {
            VoxAction.OVERDRIVE, VoxAction.UNSTOPPABLE, VoxAction.CATALYST_DETONATED -> 2000L
            VoxAction.VICTORY, VoxAction.SECTOR_CLEARED -> 2400L
            else -> 1400L
        }
        BgmManager.duckVolume(durationMs = speechDurationMs, duckRatio = 0.25f, fadeBackMs = 300L)

        // 2. Duck Concurrent & Subsequent SFX
        sfxDuckJob?.cancel()
        sfxDuckJob = audioScope.launch {
            activeVoxDuckingFactor = 0.45f // Attenuate SFX by ~7dB
            delay(speechDurationMs)
            
            // Smooth ramp back to 1.0f
            val steps = 6
            val stepDelay = 200L / steps
            for (i in 1..steps) {
                activeVoxDuckingFactor = 0.45f + (0.55f * (i / steps.toFloat()))
                delay(stepDelay)
            }
            activeVoxDuckingFactor = 1.0f
        }

        // 3. Play Priority VOX
        val effectiveVoxVol = (voxVolume * voxVolumeScale).coerceIn(0f, 1f)
        val streamId = soundPool?.play(
            soundId,
            effectiveVoxVol,
            effectiveVoxVol,
            action.priority.level + 10, // Increased priority
            0,
            1.0f
        ) ?: 0

        if (streamId != 0) {
            activeVoxStreamId = streamId
            activeVoxPriority = action.priority
            lastVoxTimestamp = now
            activeVoxEndTimestamp = now + speechDurationMs
        }
    }

    // Legacy method overload for callers using triggerVoxCue()
    fun triggerVoxCue(cue: VoxAction) {
        playVox(cue)
    }

    fun evaluateComboProgression(comboStreak: Int, isBoardWiped: Boolean, isClashMode: Boolean = false) {
        if (isBoardWiped) {
            playVox(VoxAction.PERFECT_CLEAR)
            return
        }
        if (isClashMode) return // Suppress combo announcer in PVP to focus on lead changes
        
        when (comboStreak) {
            2 -> playVox(VoxAction.DOUBLE_BLITZ)
            3 -> playVox(VoxAction.TRIPLE_BLITZ)
            4, 5 -> playVox(VoxAction.MEGA_BLITZ)
            6 -> playVox(VoxAction.OVERDRIVE)
            7, 8, 10 -> playVox(VoxAction.UNSTOPPABLE)
        }
    }

    fun evaluateComboVox(comboStreak: Int, isBoardWiped: Boolean) {
        evaluateComboProgression(comboStreak, isBoardWiped)
    }

    fun checkGridCriticalWarning(occupiedRatio: Float, movesRemaining: Int) {
        val now = SystemClock.elapsedRealtime()
        if (occupiedRatio >= 0.85f || (movesRemaining in 1..2)) {
            if (now - lastCriticalWarningTimestamp > 12000L) {
                lastCriticalWarningTimestamp = now
                playVox(VoxAction.GRID_CRITICAL)
            }
        }
    }

    // --- SFX Playback Engine ---

    fun playSfx(
        type: SfxType,
        volume: Float = 1.0f,
        pitchRate: Float = 1.0f,
        overridePitch: Float = pitchRate,
        pitchJitter: Float = 0.0f,
        priority: Int = 1,
        volumeMultiplier: Float = 1.0f,
        bypassVoxDucking: Boolean = false
    ) {
        val pool = soundPool
        if (isSfxMuted || pool == null) return
        val index = type.ordinal
        if (index >= sfxSoundIds.size) {
            Log.w(TAG, "SfxType $type (index $index) out of bounds. Skipping playback.")
            return
        }
        val soundId = sfxSoundIds[index]
        if (soundId == 0) return

        if (type == SfxType.CAROUSEL_SWIPE || type == SfxType.CAROUSEL_SNAP) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastCarouselSwipeTimestamp < 220L) return
            lastCarouselSwipeTimestamp = now
        }

        val tunedDefaultPitch = when (type) {
            SfxType.UI_BACK, SfxType.UI_CANCEL -> 0.88f
            SfxType.STAR_REWARD -> 0.84f
            SfxType.RANK_CHIME -> 0.86f
            SfxType.STAR_TOGGLE -> 0.88f
            else -> 1.0f
        }
        val requestedPitch = if (overridePitch != 1.0f) overridePitch else pitchRate
        val effectivePitch = if (requestedPitch == 1.0f) tunedDefaultPitch else requestedPitch
        val finalPitch = if (pitchJitter > 0f) {
            effectivePitch + (Math.random().toFloat() * pitchJitter * 2 - pitchJitter)
        } else {
            effectivePitch
        }.coerceIn(0.5f, 2.0f)

        val duckFactor = if (bypassVoxDucking) maxOf(activeVoxDuckingFactor, 0.88f) else activeVoxDuckingFactor
        val finalVolume = (sfxVolume * volume * volumeMultiplier * sfxVolumeScale * duckFactor).coerceIn(0f, 0.95f)
        val streamId = pool.play(soundId, finalVolume, finalVolume, priority, 0, finalPitch)
        if (streamId == 0 && priority >= 5 && loadedSoundIds.contains(soundId)) {
            pool.play(soundId, finalVolume, finalVolume, priority + 2, 0, finalPitch)
        }
    }

    fun playTilePickup() {
        playSfx(SfxType.TILE_PICKUP, overridePitch = 0.94f, volumeMultiplier = 1.0f, priority = 3)
        triggerHaptic(HapticType.PICKUP)
    }

    fun playPlacementSound(isSpecial: Boolean = false, skinId: String? = null) {
        if (isSpecial) {
            playSfx(SfxType.SPECIAL_BLOCK_PLACE, overridePitch = 0.95f, volumeMultiplier = 1.0f, priority = 4)
            triggerHaptic(HapticType.CLICK)
            return
        }

        val skinSfx = when (skinId?.lowercase()) {
            "skin_titan", "metal", "chrome", "forge" -> SfxType.SKIN_METAL_PLACE
            "skin_solar", "solar", "gold" -> SfxType.SKIN_SOLAR_PLACE
            else -> null
        }

        val placeType = skinSfx ?: if (placeAlternateFlag) SfxType.BLOCK_PLACE_2 else SfxType.BLOCK_PLACE_3
        placeAlternateFlag = !placeAlternateFlag

        playSfx(placeType, overridePitch = 0.94f, pitchJitter = 0.03f, volumeMultiplier = 1.0f, priority = 3)
        playSfx(SfxType.TILE_DROP, overridePitch = 0.92f, volumeMultiplier = 0.85f, priority = 3)
        triggerHaptic(HapticType.LIGHT_TICK)
    }

    fun playPhaseReserveSwap(isDeployingFromReserve: Boolean) {
        if (isDeployingFromReserve) {
            playSfx(
                SfxType.AIRLOCK_OPEN,
                volume = 0.74f,
                overridePitch = 0.94f,
                priority = 6,
                bypassVoxDucking = true
            )
            playSfx(
                SfxType.SKIN_METAL_PLACE,
                volume = 0.88f,
                overridePitch = 0.92f,
                priority = 6,
                bypassVoxDucking = true
            )
            triggerHaptic(HapticType.CLICK)
        } else {
            playSfx(
                SfxType.AIRLOCK_CLOSE,
                volume = 0.72f,
                overridePitch = 0.90f,
                priority = 6,
                bypassVoxDucking = true
            )
            playSfx(
                SfxType.SKIN_METAL_PLACE,
                volume = 0.85f,
                overridePitch = 0.84f,
                priority = 6,
                bypassVoxDucking = true
            )
            playSfx(
                SfxType.CARD_SLAM,
                volume = 0.50f,
                overridePitch = 0.74f,
                priority = 5,
                bypassVoxDucking = true
            )
            triggerHaptic(HapticType.MAGNETIC_SNAP)
        }
    }

    fun playPulseNodeArmed() {
        playSfx(
            SfxType.STASIS_FIELD,
            volume = 0.42f,
            overridePitch = 0.82f,
            priority = 5,
            bypassVoxDucking = true
        )
        playSfx(
            SfxType.SKIN_METAL_PLACE,
            volume = 0.78f,
            overridePitch = 0.88f,
            priority = 5,
            bypassVoxDucking = true
        )
    }

    fun playBackAction() {
        playSfx(
            SfxType.UI_CANCEL,
            volume = 0.78f,
            overridePitch = 0.88f,
            priority = 5,
            bypassVoxDucking = true
        )
        playSfx(
            SfxType.UI_CLICK,
            volume = 0.42f,
            overridePitch = 0.76f,
            priority = 4,
            bypassVoxDucking = true
        )
        triggerHaptic(HapticType.LIGHT_TICK)
    }

    fun playSnapTick() {
        // Left intentionally empty to keep dragging silent
    }

    fun calculateHarmonicPitch(comboStreak: Int): Float {
        if (comboStreak <= 1) return DARK_CYBER_PITCH_LADDER[0]
        val idx = (comboStreak - 1).coerceIn(0, DARK_CYBER_PITCH_LADDER.lastIndex)
        return DARK_CYBER_PITCH_LADDER[idx]
    }

    fun playLineClear(themeKey: String?, totalLines: Int, comboStreak: Int) {
        val clearSfx = when (themeKey?.lowercase()) {
            "solar", "solar_flare", "fire" -> SfxType.CLEAR_FIRE
            "midnight", "glass", "midnight_glass" -> SfxType.CLEAR_GLASS
            "void", "voidborn", "singularity", "matter" -> SfxType.CLEAR_VOID
            else -> SfxType.CLEAR_DIGITAL
        }

        val pitch = calculateHarmonicPitch(comboStreak)

        // Guarantee crisp punchy clear audio even when VOX ducks SFX or default sfx_clear_glass is soft
        when (clearSfx) {
            SfxType.CLEAR_GLASS -> {
                playSfx(
                    SfxType.CLEAR_GLASS,
                    volume = 1.0f,
                    overridePitch = pitch,
                    priority = 8,
                    volumeMultiplier = 1.25f,
                    bypassVoxDucking = true
                )
                playSfx(
                    SfxType.CLEAR_DIGITAL,
                    volume = 0.64f,
                    overridePitch = pitch,
                    priority = 8,
                    bypassVoxDucking = true
                )
                playSfx(
                    SfxType.CORE_IMPACT,
                    volume = 0.48f,
                    overridePitch = 0.78f,
                    priority = 7,
                    bypassVoxDucking = true
                )
            }
            SfxType.CLEAR_FIRE, SfxType.CLEAR_VOID -> {
                playSfx(
                    clearSfx,
                    volume = 1.0f,
                    overridePitch = pitch,
                    priority = 8,
                    volumeMultiplier = 1.15f,
                    bypassVoxDucking = true
                )
                playSfx(
                    SfxType.CORE_IMPACT,
                    volume = 0.42f,
                    overridePitch = 0.78f,
                    priority = 7,
                    bypassVoxDucking = true
                )
            }
            else -> {
                playSfx(
                    clearSfx,
                    volume = 0.92f,
                    overridePitch = pitch,
                    priority = 8,
                    bypassVoxDucking = true
                )
                playSfx(
                    SfxType.CORE_IMPACT,
                    volume = 0.36f,
                    overridePitch = 0.80f,
                    priority = 7,
                    bypassVoxDucking = true
                )
            }
        }

        when {
            totalLines >= 3 -> {
                playSfx(
                    SfxType.LIGHTNING_STRIKE,
                    volume = 0.82f,
                    overridePitch = (pitch * 0.92f).coerceIn(0.85f, 1.28f),
                    priority = 8,
                    bypassVoxDucking = true
                )
                triggerHaptic(HapticType.SURGE_EXPLOSION)
            }
            totalLines == 2 -> {
                playSfx(
                    SfxType.LASER_SWEEP,
                    volume = 0.68f,
                    overridePitch = (pitch * 0.90f).coerceIn(0.82f, 1.25f),
                    priority = 7,
                    bypassVoxDucking = true
                )
                triggerHaptic(HapticType.MULTI_LINE_CLEAR)
            }
            else -> {
                playSfx(
                    SfxType.SKIN_METAL_PLACE,
                    volume = 0.55f,
                    overridePitch = (0.85f + comboStreak * 0.03f).coerceAtMost(1.12f),
                    priority = 7,
                    bypassVoxDucking = true
                )
                triggerHaptic(HapticType.HEAVY_IMPACT)
            }
        }

        if (comboStreak == 5) {
            playSfx(
                SfxType.OVERDRIVE_ACTIVATE,
                volume = 0.78f,
                overridePitch = 0.94f,
                priority = 8,
                bypassVoxDucking = true
            )
        } else if (comboStreak >= 8) {
            playSfx(
                SfxType.MEGA_BLITZ,
                volume = 0.78f,
                overridePitch = 0.96f,
                priority = 8,
                bypassVoxDucking = true
            )
        } else if (comboStreak > 1) {
            playSfx(
                SfxType.LASER_SWEEP,
                volume = 0.52f,
                overridePitch = (pitch * 0.86f).coerceIn(0.80f, 1.22f),
                priority = 6,
                bypassVoxDucking = true
            )
        }
    }

    fun playBossPhaseBreak() {
        playSfx(SfxType.CORE_SHATTER, priority = 8, bypassVoxDucking = true)
        playSfx(SfxType.EMP_SHOCKWAVE, volume = 0.85f, priority = 7, bypassVoxDucking = true)
        triggerHaptic(HapticType.BOSS_PHASE_BREAK)
    }

    fun playPulseChainShockwave(chainDepth: Int, comboStreak: Int) {
        val harmonicPitch = calculateHarmonicPitch(comboStreak + chainDepth)
        playSfx(
            SfxType.EMP_SHOCKWAVE,
            volume = 0.82f,
            overridePitch = (0.85f + chainDepth * 0.10f).coerceAtMost(1.25f),
            priority = 8,
            bypassVoxDucking = true
        )
        playSfx(
            SfxType.CORE_IMPACT,
            volume = 0.72f,
            overridePitch = (0.86f + chainDepth * 0.11f).coerceAtMost(1.28f),
            priority = 7,
            bypassVoxDucking = true
        )
        if (chainDepth >= 1) {
            playSfx(
                SfxType.LIGHTNING_STRIKE,
                volume = 0.82f,
                overridePitch = harmonicPitch,
                priority = 8,
                bypassVoxDucking = true
            )
        }
        triggerHaptic(HapticType.SURGE_EXPLOSION)
    }

    // --- Sensory Haptics ---

    fun triggerHaptic(type: HapticType) {
        if (isHapticsMuted) return
        val vib = vibrator?.takeIf { it.hasVibrator() } ?: return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val composedEffect = when (type) {
                    HapticType.PICKUP -> when {
                        supportsQuickRise -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.45f)
                            .compose()
                        supportsTick -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                            .compose()
                        else -> null
                    }
                    HapticType.MAGNETIC_SNAP -> when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsLowTick -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.72f)
                            .compose()
                        supportsClick -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.55f)
                            .compose()
                        else -> null
                    }
                    HapticType.MULTI_LINE_CLEAR -> when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsThud && supportsClick -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.85f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 30)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 25)
                            .compose()
                        supportsClick && supportsQuickRise -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.95f, 28)
                            .compose()
                        else -> null
                    }
                    HapticType.SURGE_EXPLOSION -> when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsThud && supportsQuickRise -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.9f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 20)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 35)
                            .compose()
                        supportsClick -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 35)
                            .compose()
                        else -> null
                    }
                    HapticType.BOSS_PHASE_BREAK -> when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsThud && supportsQuickFall -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.95f, 25)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 35)
                            .compose()
                        supportsClick && supportsQuickFall -> VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 1.0f, 30)
                            .compose()
                        else -> null
                    }
                    else -> null
                }
                if (composedEffect != null) {
                    vib.vibrate(composedEffect)
                    return
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = when (type) {
                    HapticType.PICKUP -> {
                        if (vib.hasAmplitudeControl()) {
                            VibrationEffect.createOneShot(10L, 125)
                        } else {
                            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                        }
                    }
                    HapticType.MAGNETIC_SNAP -> {
                        if (vib.hasAmplitudeControl()) {
                            VibrationEffect.createOneShot(14L, 175)
                        } else {
                            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                        }
                    }
                    HapticType.LIGHT_TICK -> {
                        if (vib.hasAmplitudeControl()) {
                            VibrationEffect.createOneShot(12L, 160)
                        } else {
                            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                        }
                    }
                    HapticType.CLICK -> {
                        if (vib.hasAmplitudeControl()) {
                            VibrationEffect.createOneShot(18L, 210)
                        } else {
                            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                        }
                    }
                    HapticType.HEAVY_IMPACT -> {
                        if (vib.hasAmplitudeControl()) {
                            VibrationEffect.createOneShot(32L, 255)
                        } else {
                            VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                        }
                    }
                    HapticType.DOUBLE_CRACK -> VibrationEffect.createWaveform(longArrayOf(0, 20, 35, 30), intArrayOf(0, 180, 0, 255), -1)
                    HapticType.MULTI_LINE_CLEAR -> VibrationEffect.createWaveform(longArrayOf(0, 22, 28, 34, 22, 46), intArrayOf(0, 190, 0, 235, 0, 255), -1)
                    HapticType.SURGE_EXPLOSION -> VibrationEffect.createWaveform(longArrayOf(0, 30, 25, 60), intArrayOf(0, 200, 0, 255), -1)
                    HapticType.BOSS_PHASE_BREAK -> VibrationEffect.createWaveform(longArrayOf(0, 40, 28, 55, 25, 72), intArrayOf(0, 255, 0, 215, 0, 255), -1)
                }
                vib.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                when (type) {
                    HapticType.PICKUP -> vib.vibrate(10)
                    HapticType.MAGNETIC_SNAP, HapticType.LIGHT_TICK -> vib.vibrate(14)
                    HapticType.CLICK -> vib.vibrate(25)
                    HapticType.HEAVY_IMPACT -> vib.vibrate(50)
                    HapticType.DOUBLE_CRACK -> vib.vibrate(longArrayOf(0, 20, 35, 30), -1)
                    HapticType.MULTI_LINE_CLEAR -> vib.vibrate(longArrayOf(0, 22, 28, 34, 22, 46), -1)
                    HapticType.SURGE_EXPLOSION -> vib.vibrate(longArrayOf(0, 30, 25, 60), -1)
                    HapticType.BOSS_PHASE_BREAK -> vib.vibrate(longArrayOf(0, 40, 28, 55, 25, 72), -1)
                }
            }
        } catch (_: Throwable) {}
    }

    // --- Preview Methods ---

    fun stopVoxAudition() {
        val pool = soundPool ?: return
        if (activeVoxStreamId != 0) {
            pool.stop(activeVoxStreamId)
            activeVoxStreamId = 0
        }
    }

    fun auditionVoxPack(voxId: String, action: VoxAction = VoxAction.OVERDRIVE) {
        val pool = soundPool ?: return
        if (isVoxMuted) return

        val pack = when (voxId.lowercase()) {
            "vox_nexus", "cyber", "nexus" -> VoicePackId.CYBER_AI
            "vox_solar", "solar" -> VoicePackId.SOLAR_PILOT
            "vox_void", "void" -> VoicePackId.VOID_ORACLE
            else -> VoicePackId.DEFAULT
        }

        val packIndex = pack.ordinal
        val actionIndex = action.ordinal

        var soundId = 0
        if (packIndex < voxSoundMatrix.size && actionIndex < voxSoundMatrix[packIndex].size) {
            soundId = voxSoundMatrix[packIndex][actionIndex]
        }

        if (soundId == 0) {
            val defaultOrdinal = VoicePackId.DEFAULT.ordinal
            if (defaultOrdinal < voxSoundMatrix.size && actionIndex < voxSoundMatrix[defaultOrdinal].size) {
                soundId = voxSoundMatrix[defaultOrdinal][actionIndex]
            }
        }

        if (soundId == 0) return

        if (activeVoxStreamId != 0) {
            pool.stop(activeVoxStreamId)
        }

        val finalVol = (voxVolume * voxVolumeScale * 1.0f).coerceIn(0f, 1f)
        activeVoxStreamId = pool.play(soundId, finalVol, finalVol, 1, 0, 1.0f)
    }

    fun playVoxPreview(volume: Float) {
        val pool = soundPool ?: return
        voxVolume = volume
        voxVolumeScale = 1.0f
        isVoxMuted = volume <= 0.01f

        if (volume <= 0.01f) {
            if (activeVoxStreamId != 0) {
                pool.stop(activeVoxStreamId)
                activeVoxStreamId = 0
            }
            return
        }

        val packIndex = activeVoicePack.ordinal
        val actionIndex = VoxAction.DEPLOY.ordinal
        
        var soundId = 0
        if (packIndex < voxSoundMatrix.size && actionIndex < voxSoundMatrix[packIndex].size) {
            soundId = voxSoundMatrix[packIndex][actionIndex]
        }
        
        // Fallback 1: Check Default Pack DEPLOY
        if (soundId == 0) {
            val defaultOrdinal = VoicePackId.DEFAULT.ordinal
            if (defaultOrdinal < voxSoundMatrix.size && actionIndex < voxSoundMatrix[defaultOrdinal].size) {
                soundId = voxSoundMatrix[defaultOrdinal][actionIndex]
            }
        }

        // Fallback 2: Check OVERDRIVE
        if (soundId == 0) {
            val overdriveIndex = VoxAction.OVERDRIVE.ordinal
            if (packIndex < voxSoundMatrix.size && overdriveIndex < voxSoundMatrix[packIndex].size) {
                soundId = voxSoundMatrix[packIndex][overdriveIndex]
            }
        }

        if (soundId == 0) return

        // Stop active stream to prevent overlapping vocal chatter
        if (activeVoxStreamId != 0) {
            pool.stop(activeVoxStreamId)
            activeVoxStreamId = 0
        }

        // Dynamic BGM Ducking
        try {
            BgmManager.duckVolume(durationMs = 1800L, duckRatio = 0.25f, fadeBackMs = 350L)
        } catch (_: Exception) {}

        val streamId = pool.play(
            soundId,
            volume.coerceIn(0f, 1f),
            volume.coerceIn(0f, 1f),
            15, // High priority stream
            0,
            1.0f
        )

        if (streamId != 0) {
            activeVoxStreamId = streamId
            activeVoxPriority = AudioPriority.HIGH
            lastVoxTimestamp = SystemClock.elapsedRealtime()
        }
    }

    fun playSfxPreview(volume: Float) {
        sfxVolumeScale = volume
        isSfxMuted = volume <= 0f
        if (volume > 0f) {
            val soundId = sfxSoundIds[SfxType.SNAP_TICK.ordinal]
            if (soundId != 0) {
                soundPool?.play(soundId, volume, volume, 2, 0, 1.0f)
            }
        }
    }

    fun updateBgmVolume(volume: Float) {
        bgmVolumeScale = volume
        BgmManager.setMuted(volume <= 0f)
        BgmManager.setMasterVolume(volume)
    }

    fun release() {
        sfxDuckJob?.cancel()
        sfxDuckJob = null
        activeVoxDuckingFactor = 1.0f
        supportsTick = false
        supportsClick = false
        supportsLowTick = false
        supportsThud = false
        supportsQuickRise = false
        supportsQuickFall = false
        soundPool?.release()
        soundPool = null
        sfxSoundIds.fill(0)
        voxSoundMatrix.forEach { it.fill(0) }
        rawResToSoundId.clear()
        loadedVoicePacks.clear()
        activeVoxStreamId = 0
        activeVoxEndTimestamp = 0L
        appContext = null
    }
}
