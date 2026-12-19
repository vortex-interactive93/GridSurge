package com.example.gridsurge.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import androidx.annotation.RawRes
import com.example.gridsurge.R
import kotlinx.coroutines.*

enum class BgmTrack(@RawRes val rawResId: Int) {
    MAIN_HUB(R.raw.bgm_main_hub),
    CLASSIC_ENDLESS(R.raw.bgm_mode_classic),
    SECTOR_01_NEON(R.raw.bgm_sector_01_neon),
    SECTOR_02_SOLAR(R.raw.bgm_sector_02_solar),
    SECTOR_03_CRIMSON(R.raw.bgm_sector_03_crimson),
    SECTOR_04_TOXIC(R.raw.bgm_sector_04_toxic),
    SECTOR_05_SINGULARITY(R.raw.bgm_sector_05_singularity),
    TIME_BLITZ(R.raw.bgm_mode_time_blitz),
    DAILY_GLITCH(R.raw.bgm_mode_daily_glitch),
    BLITZ_CLASH(R.raw.bgm_mode_blitz_clash),
    ARMORY_VAULT(R.raw.bgm_armory_vault),
    CORE_OVERDRIVE(R.raw.bgm_core_overdrive)
}

object BgmManager {
    private const val TAG = "BgmManager"

    private var activePlayer: MediaPlayer? = null
    private var fadingPlayer: MediaPlayer? = null
    var currentTrack: BgmTrack? = null
        private set

    private val audioScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var fadeJob: Job? = null
    private var duckJob: Job? = null

    private var masterVolume = 0.5f
    private var isMuted = false
    @Volatile private var focusDuckMultiplier = 1.0f
    @Volatile private var overdrivePresenceActive = false
    @Volatile private var overdriveVolumeMultiplier = 1.0f
    private var overdriveJob: Job? = null
    private var pausedByFocusLoss = false

    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (activePlayer?.safeIsPlaying() == true) {
                    pausedByFocusLoss = true
                    pause()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                focusDuckMultiplier = 0.3f
                applyEffectiveVolume()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                focusDuckMultiplier = 1.0f
                applyEffectiveVolume()
                if (pausedByFocusLoss) {
                    pausedByFocusLoss = false
                    resume()
                }
            }
        }
    }

    private fun ensureAudioFocus(context: Context): Boolean {
        val appCtx = context.applicationContext
        val am = audioManager ?: (appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager).also {
            audioManager = it
        } ?: return true

        val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(audioAttributes)
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
            .also { audioFocusRequest = it }

        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        val req = audioFocusRequest ?: return
        try {
            am.abandonAudioFocusRequest(req)
        } catch (_: Throwable) {}
    }

    private fun effectiveVolume(): Float {
        return if (isMuted) 0f else (masterVolume * focusDuckMultiplier * overdriveVolumeMultiplier).coerceIn(0f, 1f)
    }

    private fun MediaPlayer.safeApplyOverdrivePlaybackParams(active: Boolean) {
        try {
            if (this.safeIsPlaying()) {
                val params = this.playbackParams
                params.speed = if (active) 1.06f else 1.0f
                params.pitch = if (active) 1.03f else 1.0f
                this.playbackParams = params
            }
        } catch (_: Throwable) {}
    }

    fun setOverdrivePresence(active: Boolean) {
        if (overdrivePresenceActive == active) return
        overdrivePresenceActive = active
        overdriveJob?.cancel()
        val startMult = overdriveVolumeMultiplier
        val targetMult = if (active) 1.24f else 1.0f
        overdriveJob = audioScope.launch {
            activePlayer?.safeApplyOverdrivePlaybackParams(active)
            val steps = 8
            val stepDelay = 300L / steps
            for (i in 1..steps) {
                val frac = i / steps.toFloat()
                overdriveVolumeMultiplier = startMult + (targetMult - startMult) * frac
                applyEffectiveVolume()
                delay(stepDelay)
            }
            overdriveVolumeMultiplier = targetMult
            applyEffectiveVolume()
        }
    }

    private fun applyEffectiveVolume() {
        val vol = effectiveVolume()
        activePlayer?.safeSetVolume(vol, vol)
    }

    private fun MediaPlayer.safeIsPlaying(): Boolean {
        return try {
            this.isPlaying
        } catch (_: Throwable) {
            false
        }
    }

    private fun MediaPlayer.safeStart() {
        try {
            if (!this.safeIsPlaying()) {
                this.start()
            }
        } catch (e: Throwable) {
            Log.w(TAG, "safeStart failed: ${e.message}")
        }
    }

    private fun MediaPlayer.safePause() {
        try {
            if (this.safeIsPlaying()) {
                this.pause()
            }
        } catch (e: Throwable) {
            Log.w(TAG, "safePause failed: ${e.message}")
        }
    }

    private fun MediaPlayer.safeStop() {
        try {
            this.stop()
        } catch (e: Throwable) {
            Log.w(TAG, "safeStop failed: ${e.message}")
        }
    }

    private fun MediaPlayer.safeRelease() {
        try {
            this.release()
        } catch (e: Throwable) {
            Log.w(TAG, "safeRelease failed: ${e.message}")
        }
    }

    private fun MediaPlayer.safeSetVolume(left: Float, right: Float) {
        try {
            this.setVolume(left, right)
        } catch (e: Throwable) {
            Log.w(TAG, "safeSetVolume failed: ${e.message}")
        }
    }

    private suspend fun prepareMediaPlayerOffThread(appContext: Context, @RawRes resId: Int): MediaPlayer? =
        withContext(Dispatchers.IO) {
            var player: MediaPlayer? = null
            try {
                val afd = appContext.resources.openRawResourceFd(resId) ?: return@withContext null
                player = MediaPlayer().apply {
                    setAudioAttributes(audioAttributes)
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                    isLooping = true
                    prepare()
                }
                player
            } catch (e: Throwable) {
                Log.e(TAG, "Failed preparing MediaPlayer off-thread: ${e.message}", e)
                player?.safeRelease()
                null
            }
        }

    fun playTrack(context: Context, track: BgmTrack, crossFadeDurationMs: Long = 400) {
        val appContext = context.applicationContext
        val hasFocus = ensureAudioFocus(appContext)

        if (currentTrack == track && activePlayer != null) {
            if (hasFocus && activePlayer?.safeIsPlaying() == false && !isMuted) {
                activePlayer?.safeStart()
            }
            return
        }

        fadeJob?.cancel()
        overdriveJob?.cancel()
        overdriveJob = null
        overdrivePresenceActive = false
        overdriveVolumeMultiplier = 1.0f
        fadeJob = audioScope.launch {
            var nextPlayer: MediaPlayer? = null
            try {
                // Clean up any leftover fading player before starting a new transition
                fadingPlayer?.safeStop()
                fadingPlayer?.safeRelease()
                fadingPlayer = null

                nextPlayer = prepareMediaPlayerOffThread(appContext, track.rawResId)
                if (nextPlayer == null) {
                    Log.e(TAG, "Failed to instantiate MediaPlayer for track: ${track.name}")
                    return@launch
                }

                if (!isActive) {
                    nextPlayer.safeRelease()
                    return@launch
                }

                val targetVol = effectiveVolume()

                // First track or immediate switch
                if (activePlayer == null || crossFadeDurationMs <= 0) {
                    nextPlayer.safeSetVolume(targetVol, targetVol)
                    if (hasFocus) nextPlayer.safeStart()

                    activePlayer?.safeStop()
                    activePlayer?.safeRelease()
                    activePlayer = nextPlayer
                    currentTrack = track
                    Log.i(TAG, "Playing ${track.name} at volume $targetVol")
                    return@launch
                }

                // Cross-fade
                nextPlayer.safeSetVolume(0f, 0f)
                if (hasFocus) nextPlayer.safeStart()

                fadingPlayer = activePlayer
                activePlayer = nextPlayer
                currentTrack = track

                val steps = 10
                val stepDelay = (crossFadeDurationMs / steps).coerceAtLeast(10L)

                for (i in 1..steps) {
                    val progress = i / steps.toFloat()
                    val currentTargetVol = effectiveVolume()

                    nextPlayer.safeSetVolume(progress * currentTargetVol, progress * currentTargetVol)
                    fadingPlayer?.safeSetVolume((1f - progress) * currentTargetVol, (1f - progress) * currentTargetVol)
                    delay(stepDelay)
                }

                fadingPlayer?.safeStop()
                fadingPlayer?.safeRelease()
                fadingPlayer = null
            } catch (e: CancellationException) {
                fadingPlayer?.safeStop()
                fadingPlayer?.safeRelease()
                fadingPlayer = null
                val finalVol = effectiveVolume()
                nextPlayer?.safeSetVolume(finalVol, finalVol)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error playing track ${track.name}", e)
                nextPlayer?.safeRelease()
            }
        }
    }

    fun pause() {
        try {
            activePlayer?.safePause()
            fadingPlayer?.safePause()
        } catch (e: Exception) {
            Log.e(TAG, "Error pausing BGM", e)
        }
    }

    fun resume() {
        try {
            val am = audioManager
            val hasFocus = if (am != null && audioFocusRequest != null) {
                am.requestAudioFocus(audioFocusRequest!!) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                true
            }
            if (hasFocus && !isMuted && activePlayer != null && activePlayer?.safeIsPlaying() == false) {
                activePlayer?.safeStart()
                if (overdrivePresenceActive) {
                    activePlayer?.safeApplyOverdrivePlaybackParams(true)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resuming BGM", e)
        }
    }

    fun duckVolume(durationMs: Long = 1100L, duckRatio: Float = 0.3f, fadeBackMs: Long = 300L) {
        if (isMuted) return
        duckJob?.cancel()
        duckJob = audioScope.launch {
            val initialDucked = (effectiveVolume() * duckRatio).coerceIn(0f, 1f)
            activePlayer?.safeSetVolume(initialDucked, initialDucked)
            delay(durationMs)

            val steps = 10
            val stepDelay = (fadeBackMs / steps).coerceAtLeast(10L)
            for (i in 1..steps) {
                if (isMuted) {
                    activePlayer?.safeSetVolume(0f, 0f)
                    return@launch
                }
                val liveTarget = effectiveVolume()
                val currentDucked = (liveTarget * duckRatio).coerceIn(0f, 1f)
                val current = currentDucked + (liveTarget - currentDucked) * (i / steps.toFloat())
                activePlayer?.safeSetVolume(current, current)
                delay(stepDelay)
            }
            applyEffectiveVolume()
        }
    }

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
        applyEffectiveVolume()
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        applyEffectiveVolume()
    }

    fun release() {
        fadeJob?.cancel()
        duckJob?.cancel()
        overdriveJob?.cancel()
        fadeJob = null
        duckJob = null
        overdriveJob = null
        try {
            activePlayer?.safeStop()
            activePlayer?.safeRelease()
            fadingPlayer?.safeStop()
            fadingPlayer?.safeRelease()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing BGM", e)
        } finally {
            activePlayer = null
            fadingPlayer = null
            currentTrack = null
            pausedByFocusLoss = false
            focusDuckMultiplier = 1.0f
            overdrivePresenceActive = false
            overdriveVolumeMultiplier = 1.0f
            abandonAudioFocus()
        }
    }
}