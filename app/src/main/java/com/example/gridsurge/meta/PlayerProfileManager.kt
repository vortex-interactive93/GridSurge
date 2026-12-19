package com.example.gridsurge.meta

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.economy.ProfileSaveRules
import com.example.gridsurge.economy.StarLedger
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.clash.network.SupabaseProfileRepository
import com.example.gridsurge.meta.data.DailyMissionsRepository
import com.example.gridsurge.network.SupabaseClientProvider
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.SignOutScope
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.RealtimeChannel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class PlayerProfileManager(context: Context) {
    private val appContext = context.applicationContext
    private val managerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val prefs: SharedPreferences = appContext.getSharedPreferences("grid_surge_profile", Context.MODE_PRIVATE)

    private val _terminalId = MutableStateFlow(initializeTerminalId())
    val terminalId = _terminalId.asStateFlow()

    private val _guestUid = MutableStateFlow(initializeGuestUid())
    val guestUid = _guestUid.asStateFlow()

    private val _localSessionToken = MutableStateFlow(prefs.getString("local_session_token", "") ?: "")
    val localSessionToken = _localSessionToken.asStateFlow()

    private val _isSessionClaimInProgress = MutableStateFlow(false)
    val isSessionClaimInProgress = _isSessionClaimInProgress.asStateFlow()

    private val _sessionDisplacedState = MutableStateFlow(false)
    val sessionDisplacedState = _sessionDisplacedState.asStateFlow()

    fun dismissSessionDisplacedModal() {
        _sessionDisplacedState.value = false
    }

    private fun generateAndSaveNewSessionToken(): String {
        val newToken = UUID.randomUUID().toString()
        prefs.edit().putString("local_session_token", newToken).apply()
        _localSessionToken.value = newToken
        return newToken
    }

    private var activeSessionGuardChannel: RealtimeChannel? = null
    private var activeSessionGuardUid: String? = null
    private var sessionGuardJob: Job? = null
    private val sessionGuardMutex = Mutex()

    fun stopSessionGuardListener() {
        val jobToCancel = sessionGuardJob
        sessionGuardJob = null
        val channel = activeSessionGuardChannel
        activeSessionGuardChannel = null
        activeSessionGuardUid = null

        managerScope.launch(Dispatchers.IO) {
            jobToCancel?.cancelAndJoin()
            sessionGuardMutex.withLock {
                if (channel != null) {
                    try {
                        if (SupabaseClientProvider.isConfigured) {
                            SupabaseClientProvider.client.realtime.removeChannel(channel)
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun startSessionGuardListener(authUid: String, broadcastNewToken: String? = null) {
        if (!SupabaseClientProvider.isConfigured || authUid.isBlank()) return
        if (broadcastNewToken.isNullOrBlank() && activeSessionGuardUid == authUid && sessionGuardJob?.isActive == true) {
            return
        }

        val previousJob = sessionGuardJob
        val previousChannel = activeSessionGuardChannel
        activeSessionGuardChannel = null
        activeSessionGuardUid = authUid

        sessionGuardJob = managerScope.launch(Dispatchers.IO) {
            try {
                previousJob?.cancelAndJoin()
                sessionGuardMutex.withLock {
                    if (previousChannel != null) {
                        try {
                            SupabaseClientProvider.client.realtime.removeChannel(previousChannel)
                        } catch (_: Exception) {}
                    }

                    val realtime = SupabaseClientProvider.client.realtime
                    realtime.connect()

                    val channelName = "session_guard:$authUid"
                    val channel = realtime.channel(channelName) {
                        broadcast { receiveOwnBroadcasts = false }
                    }
                    activeSessionGuardChannel = channel

                    // Register broadcastFlow BEFORE subscribing!
                    val takeoverFlow = channel.broadcastFlow<JsonObject>("SESSION_TAKEOVER")
                    launch {
                        takeoverFlow.collect { rawJson ->
                            if (_isSessionClaimInProgress.value) return@collect
                            val newToken = rawJson["new_token"]?.jsonPrimitive?.contentOrNull
                            if (newToken != null && newToken != _localSessionToken.value && _localSessionToken.value.isNotBlank()) {
                                if (BuildConfig.DEBUG) {
                                    Log.w("PlayerProfileManager", ">>> [REALTIME DISPLACEMENT] Received SESSION_TAKEOVER with token $newToken vs local ${_localSessionToken.value}")
                                }
                                withContext(Dispatchers.Main) {
                                    handleSessionDisplaced()
                                }
                            }
                        }
                    }

                    channel.subscribe(blockUntilSubscribed = false)

                    val isSubscribed = withTimeoutOrNull(4000L) {
                        channel.status.first { it == RealtimeChannel.Status.SUBSCRIBED }
                    } != null

                    if (isSubscribed) {
                        if (BuildConfig.DEBUG) {
                            Log.d("PlayerProfileManager", ">>> Realtime Session Guard Channel SUBSCRIBED for $authUid")
                        }

                        if (!broadcastNewToken.isNullOrBlank()) {
                            val payload = buildJsonObject {
                                put("new_token", broadcastNewToken)
                            }
                            channel.broadcast("SESSION_TAKEOVER", payload)
                            if (BuildConfig.DEBUG) {
                                Log.d("PlayerProfileManager", ">>> Broadcast SESSION_TAKEOVER with token $broadcastNewToken")
                            }
                        }
                    } else if (BuildConfig.DEBUG) {
                        Log.w("PlayerProfileManager", "Session guard channel subscription timed out.")
                    }
                }
            } catch (_: CancellationException) {
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.w("PlayerProfileManager", "Error in session guard listener: ${e.message}")
                }
            }
        }
    }

    private val _isFreshPostSignOutGuest = MutableStateFlow(prefs.getBoolean("is_fresh_post_sign_out_guest", false))
    val isFreshPostSignOutGuest = _isFreshPostSignOutGuest.asStateFlow()

    val accountUid: String
        get() {
            if (SupabaseClientProvider.isConfigured) {
                try {
                    val authId = SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id
                    if (!authId.isNullOrBlank()) {
                        prefs.edit().putString("last_auth_user_id", authId).apply()
                        return authId
                    }
                } catch (_: Exception) {}
            }
            val cachedAuthId = prefs.getString("last_auth_user_id", null)
            if (!cachedAuthId.isNullOrEmpty() && !_linkedEmail.value.isNullOrEmpty()) {
                return cachedAuthId
            }
            return _guestUid.value
        }

    private fun initializeTerminalId(): String {
        val existing = prefs.getString("terminal_id", null)
        if (!existing.isNullOrEmpty()) {
            return existing
        }
        val newId = "#GS-${Random.nextInt(1000, 9999)}"
        prefs.edit().putString("terminal_id", newId).apply()
        return newId
    }

    private fun initializeGuestUid(): String {
        val existing = prefs.getString("guest_uid", null)
        if (!existing.isNullOrEmpty()) {
            return existing
        }
        val newUid = "GUEST_" + UUID.randomUUID().toString()
        prefs.edit().putString("guest_uid", newUid).apply()
        return newUid
    }

    fun markGuestProgressMade() {
        if (_isFreshPostSignOutGuest.value) {
            prefs.edit().putBoolean("is_fresh_post_sign_out_guest", false).apply()
            _isFreshPostSignOutGuest.value = false
        }
    }

    private val _highScore = MutableStateFlow(prefs.getInt("high_score", 0))
    val highScore = _highScore.asStateFlow()

    private val _glitchBestScore = MutableStateFlow(prefs.getLong("glitch_best_score", 0L))
    val glitchBestScore = _glitchBestScore.asStateFlow()

    private val _glitchBestWaves = MutableStateFlow(prefs.getInt("glitch_best_waves", 0).coerceAtMost(5))
    val glitchBestWaves = _glitchBestWaves.asStateFlow()

    private val _feverActivations = MutableStateFlow(prefs.getInt("fever_activations", 0))
    val feverActivations = _feverActivations.asStateFlow()

    private val _blitzHighScore = MutableStateFlow(prefs.getLong("blitz_high_score", 0L))
    val blitzHighScore = _blitzHighScore.asStateFlow()

    private val _blitzBestPpm = MutableStateFlow(prefs.getInt("blitz_best_ppm", 0))
    val blitzBestPpm = _blitzBestPpm.asStateFlow()

    private val _blitzBestCombo = MutableStateFlow(prefs.getInt("blitz_best_combo", 0))
    val blitzBestCombo = _blitzBestCombo.asStateFlow()

    private val _blitzRunsCount = MutableStateFlow(prefs.getInt("blitz_runs_count", 0))
    val blitzRunsCount = _blitzRunsCount.asStateFlow()

    private val _clashWins = MutableStateFlow(prefs.getInt("clash_wins", 0))
    val clashWins = _clashWins.asStateFlow()

    private val _clashLosses = MutableStateFlow(prefs.getInt("clash_losses", 0))
    val clashLosses = _clashLosses.asStateFlow()

    private val _clashWinStreak = MutableStateFlow(prefs.getInt("clash_win_streak", 0))
    val clashWinStreak = _clashWinStreak.asStateFlow()

    private val _bestClashWinStreak = MutableStateFlow(prefs.getInt("best_clash_win_streak", 0))
    val bestClashWinStreak = _bestClashWinStreak.asStateFlow()

    private val _bestClashHighScore = MutableStateFlow(prefs.getLong("best_clash_high_score", 0L))
    val bestClashHighScore = _bestClashHighScore.asStateFlow()

    private val _glitchSeedsCompleted = MutableStateFlow(prefs.getInt("glitch_seeds_completed", 0))
    val glitchSeedsCompleted = _glitchSeedsCompleted.asStateFlow()

    private val _perfectStarsCount = MutableStateFlow(prefs.getInt("perfect_stars_count", 0))
    val perfectStarsCount = _perfectStarsCount.asStateFlow()

    private val _relicWinsCount = MutableStateFlow(prefs.getInt("relic_wins_count", 0))
    val relicWinsCount = _relicWinsCount.asStateFlow()

    private val _favoriteMode = MutableStateFlow(prefs.getString("favorite_game_mode", "") ?: "")
    val favoriteMode = _favoriteMode.asStateFlow()

    private val _lastPlayedMode = MutableStateFlow(prefs.getString("last_played_game_mode", "CLASSIC") ?: "CLASSIC")
    val lastPlayedMode = _lastPlayedMode.asStateFlow()

    fun setFavoriteMode(modeKey: String) {
        val newFav = if (_favoriteMode.value == modeKey) "" else modeKey
        prefs.edit().putString("favorite_game_mode", newFav).apply()
        _favoriteMode.value = newFav
    }

    fun recordLastPlayedMode(modeKey: String) {
        prefs.edit().putString("last_played_game_mode", modeKey).apply()
        _lastPlayedMode.value = modeKey
    }

    fun recordFeverActivation() {
        markGuestProgressMade()
        val newTotal = _feverActivations.value + 1
        prefs.edit().putInt("fever_activations", newTotal).apply()
        _feverActivations.value = newTotal
    }

    fun recordBlitzScore(score: Long) {
        markGuestProgressMade()
        val newRuns = _blitzRunsCount.value + 1
        _blitzRunsCount.value = newRuns
        if (score > _blitzHighScore.value) {
            _blitzHighScore.value = score
            prefs.edit().apply {
                putLong("blitz_high_score", score)
                putInt("blitz_runs_count", newRuns)
            }.apply()
        } else {
            prefs.edit().putInt("blitz_runs_count", newRuns).apply()
        }
    }

    fun recordBlitzRunMetrics(score: Long, ppm: Int, maxCombo: Int): Triple<Boolean, Boolean, Boolean> {
        markGuestProgressMade()
        val isNewScorePb = score > 0L && score > _blitzHighScore.value
        val isNewPpmPb = ppm > 0 && ppm > _blitzBestPpm.value
        val isNewComboPb = maxCombo > 1 && maxCombo > _blitzBestCombo.value

        if (isNewScorePb || isNewPpmPb || isNewComboPb) {
            prefs.edit().apply {
                if (isNewScorePb) {
                    _blitzHighScore.value = score
                    putLong("blitz_high_score", score)
                }
                if (isNewPpmPb) {
                    _blitzBestPpm.value = ppm
                    putInt("blitz_best_ppm", ppm)
                }
                if (isNewComboPb) {
                    _blitzBestCombo.value = maxCombo
                    putInt("blitz_best_combo", maxCombo)
                }
            }.apply()
        }
        return Triple(isNewScorePb, isNewPpmPb, isNewComboPb)
    }

    fun recordClashWin() {
        markGuestProgressMade()
        val newTotal = _clashWins.value + 1
        val newStreak = _clashWinStreak.value + 1
        val newBestStreak = maxOf(_bestClashWinStreak.value, newStreak)
        prefs.edit().apply {
            putInt("clash_wins", newTotal)
            putInt("clash_win_streak", newStreak)
            putInt("best_clash_win_streak", newBestStreak)
        }.apply()
        _clashWins.value = newTotal
        _clashWinStreak.value = newStreak
        _bestClashWinStreak.value = newBestStreak
    }

    fun recordGlitchSeedCompleted() {
        markGuestProgressMade()
        val newTotal = _glitchSeedsCompleted.value + 1
        prefs.edit().putInt("glitch_seeds_completed", newTotal).apply()
        _glitchSeedsCompleted.value = newTotal
    }

    fun recordPerfectStar() {
        markGuestProgressMade()
        val newTotal = _perfectStarsCount.value + 1
        prefs.edit().putInt("perfect_stars_count", newTotal).apply()
        _perfectStarsCount.value = newTotal
    }

    fun recordRelicWin() {
        markGuestProgressMade()
        val newTotal = _relicWinsCount.value + 1
        prefs.edit().putInt("relic_wins_count", newTotal).apply()
        _relicWinsCount.value = newTotal
    }

    fun recordGlitchResult(score: Long, catalystsPurged: Int) {
        markGuestProgressMade()
        val waves = ((catalystsPurged / 5) + 1).coerceAtMost(5)
        if (score > _glitchBestScore.value) {
            prefs.edit().putLong("glitch_best_score", score).apply()
            _glitchBestScore.value = score
        }
        if (waves > _glitchBestWaves.value) {
            prefs.edit().putInt("glitch_best_waves", waves).apply()
            _glitchBestWaves.value = waves
        }
    }

    private val _starCurrency = MutableStateFlow(prefs.getInt("star_currency", 25))
    val starCurrency = _starCurrency.asStateFlow()

    private val _equippedBlockSkinId = MutableStateFlow(prefs.getString("equipped_block_skin", "skin_midnight_glass") ?: "skin_midnight_glass")
    val equippedBlockSkinId = _equippedBlockSkinId.asStateFlow()

    private val _equippedVoxPackId = MutableStateFlow(prefs.getString("equipped_vox_pack", "vox_default") ?: "vox_default")
    val equippedVoxPackId = _equippedVoxPackId.asStateFlow()

    private val _unlockedItemIds = MutableStateFlow(prefs.getStringSet("unlocked_items", setOf("skin_midnight_glass", "vox_default")) ?: setOf("skin_midnight_glass", "vox_default"))
    val unlockedItemIds = _unlockedItemIds.asStateFlow()

    private val _isFtueCompleted = MutableStateFlow(prefs.getBoolean("ftue_completed", false))
    val isFtueCompleted = _isFtueCompleted.asStateFlow()

    private val _activeTitle = MutableStateFlow(prefs.getString("active_title", "GRID INITIATE") ?: "GRID INITIATE")
    val activeTitle = _activeTitle.asStateFlow()

    private val _unlockedTitles = MutableStateFlow(prefs.getStringSet("unlocked_titles", setOf("GRID INITIATE")) ?: setOf("GRID INITIATE"))
    val unlockedTitles = _unlockedTitles.asStateFlow()

    private val _activeBadgeRes = MutableStateFlow(prefs.getInt("active_badge_res", 0))
    val activeBadgeRes = _activeBadgeRes.asStateFlow()

    private val _unlockedBadgeIds = MutableStateFlow(prefs.getStringSet("unlocked_badges", emptySet()) ?: emptySet())
    val unlockedBadgeIds = _unlockedBadgeIds.asStateFlow()

    private val _equippedBadgeIds = MutableStateFlow<List<String>>(
        prefs.getString("equipped_badges_csv", "")
            ?.split(",")
            ?.map { it.trim().uppercase() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    )
    val equippedBadgeIds = _equippedBadgeIds.asStateFlow()

    private val _equippedHonorBadgeId = MutableStateFlow(
        prefs.getString("equipped_honor_badge_id", "badge_blocks_50k") ?: "badge_blocks_50k"
    )
    val equippedHonorBadgeId = _equippedHonorBadgeId.asStateFlow()

    private val _equippedHonorBannerId = MutableStateFlow(
        prefs.getString("equipped_honor_banner_id", "banner_top_100") ?: "banner_top_100"
    )
    val equippedHonorBannerId = _equippedHonorBannerId.asStateFlow()

    fun equipHonorBadge(badgeId: String) {
        if (badgeId.isBlank()) return
        prefs.edit().putString("equipped_honor_badge_id", badgeId).apply()
        _equippedHonorBadgeId.value = badgeId
    }

    fun equipHonorBanner(bannerId: String) {
        if (bannerId.isBlank()) return
        prefs.edit().putString("equipped_honor_banner_id", bannerId).apply()
        _equippedHonorBannerId.value = bannerId
    }

    private val _ratingPoints = MutableStateFlow(
        run {
            val raw = prefs.getInt("rating_points", 500)
            if (raw < 500) {
                prefs.edit().putInt("rating_points", 500).apply()
                500
            } else {
                raw
            }
        }
    )
    val ratingPoints = _ratingPoints.asStateFlow()

    fun recordClashLoss() {
        markGuestProgressMade()
        val newLosses = _clashLosses.value + 1
        prefs.edit().apply {
            putInt("clash_losses", newLosses)
            putInt("clash_win_streak", 0)
        }.apply()
        _clashLosses.value = newLosses
        _clashWinStreak.value = 0
    }

    fun recordClashScore(score: Long) {
        markGuestProgressMade()
        if (score > _bestClashHighScore.value) {
            prefs.edit().putLong("best_clash_high_score", score).apply()
            _bestClashHighScore.value = score
        }
    }

    fun updateRatingPoints(delta: Int) {
        val newMmr = (_ratingPoints.value + delta).coerceAtLeast(500)
        prefs.edit().putInt("rating_points", newMmr).apply()
        _ratingPoints.value = newMmr
    }

    private val _highestSectorCleared = MutableStateFlow(prefs.getInt("highest_sector_cleared", 0))
    val highestSectorCleared = _highestSectorCleared.asStateFlow()

    private val _hasConfiguredProfile = MutableStateFlow(prefs.getBoolean("has_configured_profile", false))
    val hasConfiguredProfile = _hasConfiguredProfile.asStateFlow()

    private val _callsign = MutableStateFlow(initializeDefaultCallsign())
    val callsign = _callsign.asStateFlow()

    private fun initializeDefaultCallsign(): String {
        val existing = prefs.getString("callsign", null)
        if (!existing.isNullOrEmpty() && existing != "OPERATIVE_X") {
            return existing
        }
        val installIndex = prefs.getInt("player_install_number", 1)
        val defaultName = String.format(Locale.US, "AGENT_%03d", installIndex)
        prefs.edit().apply {
            putString("callsign", defaultName)
            putInt("player_install_number", installIndex + 1)
        }.apply()
        return defaultName
    }

    private val _avatarKey = MutableStateFlow(prefs.getString("avatar_key", "avatar_cyber_ninja") ?: "avatar_cyber_ninja")
    val avatarKey = _avatarKey.asStateFlow()

    private val _lastCallsignChangeMs = MutableStateFlow(prefs.getLong("last_callsign_change_ms", 0L))
    val lastCallsignChangeMs = _lastCallsignChangeMs.asStateFlow()

    private val _callsignRenameCount = MutableStateFlow(prefs.getInt("callsign_rename_count", 0))
    val callsignRenameCount = _callsignRenameCount.asStateFlow()

    private val _isNoAdsPurchased = MutableStateFlow(prefs.getBoolean("no_ads_purchased", false))
    val isNoAdsPurchased = _isNoAdsPurchased.asStateFlow()

    private val _linkedEmail = MutableStateFlow(prefs.getString("linked_email", null))
    val linkedEmail = _linkedEmail.asStateFlow()

    val isAccountLinked: Boolean
        get() = !_linkedEmail.value.isNullOrBlank()

    fun bindGoogleEmail(email: String) {
        prefs.edit().putString("linked_email", email).apply()
        _linkedEmail.value = email
        com.example.gridsurge.billing.BillingManager.restorePurchases()
    }

    fun syncGoogleAccount(email: String, displayName: String? = null) {
        bindGoogleEmail(email)
    }

    suspend fun checkForCloudProfile(expectedEmail: String? = null): com.example.gridsurge.game.clash.network.ClashProfileDto? {
        if (!SupabaseClientProvider.isConfigured) return null
        val sessionUser = try {
            SupabaseClientProvider.client.auth.currentSessionOrNull()?.user
        } catch (_: Exception) { null }

        if (sessionUser == null || sessionUser.id.isBlank()) return null

        if (!expectedEmail.isNullOrBlank()) {
            val userEmail = sessionUser.email ?: ""
            if (!userEmail.equals(expectedEmail.trim(), ignoreCase = true)) {
                if (BuildConfig.DEBUG) {
                    Log.w("PlayerProfileManager", "Session user email mismatch: expected $expectedEmail, got $userEmail")
                }
                return null
            }
        }

        return SupabaseProfileRepository.fetchProfileFromSupabase(sessionUser.id).getOrNull()
    }

    fun restoreFromCloudProfile(cloudDto: com.example.gridsurge.game.clash.network.ClashProfileDto) {
        _isSessionClaimInProgress.value = true
        try {
            // Never let an older cloud copy erase a purchase made on this device.
            val mergedStars = ProfileSaveRules
                .mergeOnLink(_starCurrency.value.toLong(), cloudDto.starCurrency.toLong())
                .toInt()
            _starCurrency.value = mergedStars
            _highScore.value = cloudDto.highScore
            _blitzHighScore.value = cloudDto.blitzHighScore
            _glitchBestScore.value = cloudDto.glitchBestScore
            _bestClashHighScore.value = cloudDto.bestClashHighScore
            _ratingPoints.value = cloudDto.ratingMmr.coerceAtLeast(500)
            _clashWins.value = cloudDto.victories
            _clashLosses.value = cloudDto.defeats
            _totalRuns.value = maxOf(_totalRuns.value, cloudDto.matchesPlayed, cloudDto.victories + cloudDto.defeats)
            _hasConfiguredProfile.value = true

            if (cloudDto.callsign.isNotBlank()) {
                _callsign.value = cloudDto.callsign
            }
            if (cloudDto.terminalId.isNotBlank()) {
                _terminalId.value = cloudDto.terminalId
            }
            if (cloudDto.avatarId.isNotBlank()) {
                _avatarKey.value = cloudDto.avatarId
            }
            if (cloudDto.activeTitle.isNotBlank()) {
                _activeTitle.value = cloudDto.activeTitle
            }
            if (cloudDto.unlockedTitles.isNotEmpty()) {
                _unlockedTitles.value = (cloudDto.unlockedTitles + "GRID INITIATE").toSet()
            }
            if (cloudDto.unlockedItems.isNotEmpty()) {
                _unlockedItemIds.value = (cloudDto.unlockedItems + listOf("skin_midnight_glass", "vox_default")).toSet()
            }
            if (!_unlockedItemIds.value.contains(_equippedBlockSkinId.value)) {
                _equippedBlockSkinId.value = "skin_midnight_glass"
            }
            if (!_unlockedItemIds.value.contains(_equippedVoxPackId.value)) {
                _equippedVoxPackId.value = "vox_default"
            }

            val restoredEquipped = cloudDto.equippedBadges.take(3)
            _equippedBadgeIds.value = restoredEquipped
            if (restoredEquipped.isNotEmpty()) {
                _unlockedBadgeIds.value = _unlockedBadgeIds.value + restoredEquipped
            }

            _lastCallsignChangeMs.value = cloudDto.lastCallsignChangeMs
            _callsignRenameCount.value = cloudDto.callsignRenameCount
            _isFreshPostSignOutGuest.value = false

            prefs.edit().apply {
                putInt("star_currency", mergedStars)
                putInt("high_score", cloudDto.highScore)
                putLong("blitz_high_score", cloudDto.blitzHighScore)
                putLong("glitch_best_score", cloudDto.glitchBestScore)
                putLong("best_clash_high_score", cloudDto.bestClashHighScore)
                putInt("rating_points", cloudDto.ratingMmr.coerceAtLeast(500))
                putInt("clash_wins", cloudDto.victories)
                putInt("clash_losses", cloudDto.defeats)
                putInt("total_runs", _totalRuns.value)
                putBoolean("has_configured_profile", true)
                putString("callsign", _callsign.value)
                putString("terminal_id", _terminalId.value)
                putString("avatar_key", _avatarKey.value)
                putString("active_title", _activeTitle.value)
                putStringSet("unlocked_titles", _unlockedTitles.value)
                putStringSet("unlocked_items", _unlockedItemIds.value)
                putString("equipped_block_skin", _equippedBlockSkinId.value)
                putString("equipped_vox_pack", _equippedVoxPackId.value)
                putString("equipped_badges_csv", restoredEquipped.joinToString(","))
                putStringSet("unlocked_badges", _unlockedBadgeIds.value)
                putLong("last_callsign_change_ms", cloudDto.lastCallsignChangeMs)
                putInt("callsign_rename_count", cloudDto.callsignRenameCount)
                putBoolean("is_fresh_post_sign_out_guest", false)
            }.apply()

            refreshGlitchDailyStateForCurrentAccount()
            com.example.gridsurge.billing.BillingManager.restorePurchases()
        } finally {
            _isSessionClaimInProgress.value = false
        }
    }

    fun handleSessionDisplaced() {
        Log.w("PlayerProfileManager", ">>> [SESSION DISPLACED] Disconnect triggered. Clearing auth and reverting to guest locally.")

        stopSessionGuardListener()

        clearLinkedEmail()
        prefs.edit()
            .remove("terminal_id")
            .remove("guest_uid")
            .remove("last_auth_user_id")
            .remove("local_session_token")
            .apply()

        _localSessionToken.value = ""

        managerScope.launch(Dispatchers.IO) {
            DailyMissionsRepository(appContext).clearAllProgress()
        }

        val newGuestTerminalId = initializeTerminalId()
        val newGuestUid = initializeGuestUid()

        _starCurrency.value = 0
        _highScore.value = 0
        _blitzHighScore.value = 0L
        _blitzBestPpm.value = 0
        _blitzBestCombo.value = 0
        _glitchBestScore.value = 0L
        _bestClashHighScore.value = 0L
        _ratingPoints.value = 500
        _clashWins.value = 0
        _clashLosses.value = 0
        _clashWinStreak.value = 0
        _bestClashWinStreak.value = 0
        _equippedBlockSkinId.value = "skin_midnight_glass"
        _equippedVoxPackId.value = "vox_default"
        _unlockedItemIds.value = setOf("skin_midnight_glass", "vox_default")
        _activeTitle.value = "GRID INITIATE"
        _unlockedTitles.value = setOf("GRID INITIATE")
        _activeBadgeRes.value = 0
        _unlockedBadgeIds.value = emptySet()
        _equippedBadgeIds.value = emptyList()
        _callsign.value = "OPERATIVE_X"
        _avatarKey.value = "avatar_cyber_ninja"
        _lastCallsignChangeMs.value = 0L
        _callsignRenameCount.value = 0
        _terminalId.value = newGuestTerminalId
        _guestUid.value = newGuestUid

        val ftue = prefs.getBoolean("ftue_completed", true)

        prefs.edit().apply {
            putInt("star_currency", 0)
            putInt("high_score", 0)
            putLong("blitz_high_score", 0L)
            putInt("blitz_best_ppm", 0)
            putInt("blitz_best_combo", 0)
            putLong("glitch_best_score", 0L)
            putLong("best_clash_high_score", 0L)
            putInt("rating_points", 500)
            putInt("clash_wins", 0)
            putInt("clash_losses", 0)
            putInt("clash_win_streak", 0)
            putInt("best_clash_win_streak", 0)
            putString("equipped_block_skin", "skin_midnight_glass")
            putString("equipped_vox_pack", "vox_default")
            putStringSet("unlocked_items", setOf("skin_midnight_glass", "vox_default"))
            putString("active_title", "GRID INITIATE")
            putStringSet("unlocked_titles", setOf("GRID INITIATE"))
            putInt("active_badge_res", 0)
            putStringSet("unlocked_badges", emptySet())
            putString("equipped_badges_csv", "")
            putString("callsign", "OPERATIVE_X")
            putString("avatar_key", "avatar_cyber_ninja")
            putLong("last_callsign_change_ms", 0L)
            putInt("callsign_rename_count", 0)
            putString("terminal_id", newGuestTerminalId)
            putString("guest_uid", newGuestUid)
            putBoolean("has_configured_profile", false)
            putBoolean("ftue_completed", ftue)
            putBoolean("is_fresh_post_sign_out_guest", true)
            remove("last_glitch_seed_date")
            remove("last_glitch_extra_retry_date")
        }.apply()

        _isFreshPostSignOutGuest.value = true
        refreshGlitchDailyStateForCurrentAccount(newGuestUid)

        managerScope.launch(Dispatchers.IO) {
            runCatching {
                if (SupabaseClientProvider.isConfigured) {
                    SupabaseClientProvider.client.auth.signOut(SignOutScope.LOCAL)
                }
            }
        }

        _sessionDisplacedState.value = true
        setNoAdsPurchased(false)
        com.example.gridsurge.billing.BillingManager.restorePurchases()
    }

    suspend fun verifyActiveSessionValidity(): Boolean = withContext(Dispatchers.IO) {
        if (_isSessionClaimInProgress.value) {
            if (BuildConfig.DEBUG) {
                Log.d("PlayerProfileManager", ">>> [SESSION DISPLACED CHECK] Session claim in progress. Suppressing check.")
            }
            return@withContext true
        }

        val authUserId = try {
            SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id
        } catch (_: Exception) { null }

        if (authUserId.isNullOrBlank() || _linkedEmail.value.isNullOrBlank()) {
            return@withContext true
        }

        val currentLocalToken = _localSessionToken.value
        if (currentLocalToken.isBlank()) return@withContext true

        val cloudProfile = SupabaseProfileRepository.fetchProfileFromSupabase(authUserId).getOrNull()
        if (cloudProfile != null && cloudProfile.activeSessionToken.isNotBlank()) {
            if (cloudProfile.activeSessionToken != currentLocalToken) {
                if (_isSessionClaimInProgress.value) return@withContext true

                if (BuildConfig.DEBUG) {
                    Log.w("PlayerProfileManager", ">>> [SESSION DISPLACED CHECK] Token mismatch! Cloud: ${cloudProfile.activeSessionToken}, Local: $currentLocalToken")
                }
                withContext(Dispatchers.Main) {
                    handleSessionDisplaced()
                }
                return@withContext false
            }
        }
        return@withContext true
    }

    suspend fun takeOverSessionAndSync(
        callsignToSave: String = "",
        avatarKeyToSave: String = "",
        titleToSave: String = "",
        allowIdentityReset: Boolean = false
    ) = withContext(Dispatchers.IO + NonCancellable) {
        _isSessionClaimInProgress.value = true
        try {
            val newToken = generateAndSaveNewSessionToken()
            val now = System.currentTimeMillis()

            _isFreshPostSignOutGuest.value = false
            prefs.edit().putBoolean("is_fresh_post_sign_out_guest", false).apply()

            val finalCallsign = (if (callsignToSave.isNotEmpty()) callsignToSave else "").trim().ifEmpty { _callsign.value }
            val finalAvatarKey = if (avatarKeyToSave.isNotEmpty()) avatarKeyToSave else _avatarKey.value
            val finalTitle = if (titleToSave.isNotEmpty()) titleToSave else _activeTitle.value

            val isCallsignChanged = finalCallsign.isNotBlank() && finalCallsign != _callsign.value

            prefs.edit().apply {
                putBoolean("has_configured_profile", true)
                putString("callsign", finalCallsign)
                putString("avatar_key", finalAvatarKey)
                putString("active_title", finalTitle)
                if (isCallsignChanged) {
                    putLong("last_callsign_change_ms", now)
                    putInt("callsign_rename_count", _callsignRenameCount.value + 1)
                }
            }.apply()

            if (isCallsignChanged) {
                _lastCallsignChangeMs.value = now
                _callsignRenameCount.value += 1
            }

            _hasConfiguredProfile.value = true
            _callsign.value = finalCallsign
            _avatarKey.value = finalAvatarKey
            _activeTitle.value = finalTitle

            val authUserId = accountUid
            val badgesList = getEquippedFeatBadges()
            val currentMmr = _ratingPoints.value.coerceAtLeast(500)
            val currentTier = ClashRankCalculator.getRankInfo(currentMmr).tierTitle

            // Revoke refresh tokens on other devices
            runCatching {
                if (SupabaseClientProvider.isConfigured) {
                    SupabaseClientProvider.client.auth.signOut(SignOutScope.OTHERS)
                }
            }

            SupabaseProfileRepository.syncProfileToSupabase(
                userId = authUserId,
                callsign = finalCallsign,
                ratingMmr = currentMmr,
                tierTitle = currentTier,
                avatarId = finalAvatarKey,
                equippedBadges = badgesList,
                matchesPlayed = _totalRuns.value,
                victories = _clashWins.value,
                defeats = _clashLosses.value,
                terminalId = _terminalId.value,
                starCurrency = _starCurrency.value,
                highScore = _highScore.value,
                blitzHighScore = _blitzHighScore.value,
                glitchBestScore = _glitchBestScore.value,
                bestClashHighScore = _bestClashHighScore.value,
                unlockedTitles = _unlockedTitles.value.toList(),
                unlockedItems = _unlockedItemIds.value.toList(),
                activeTitle = finalTitle,
                lastCallsignChangeMs = _lastCallsignChangeMs.value,
                callsignRenameCount = _callsignRenameCount.value,
                activeSessionToken = newToken,
                activeSessionUpdatedAt = now,
                allowSessionTakeover = true,
                allowIdentityReset = allowIdentityReset
            )

            startSessionGuardListener(authUserId, broadcastNewToken = newToken)
            refreshGlitchDailyStateForCurrentAccount(authUserId)
        } finally {
            _isSessionClaimInProgress.value = false
        }
    }

    suspend fun resetAndOverwriteCloudProfile() {
        prefs.edit().remove("terminal_id").apply()
        val newTerminalId = initializeTerminalId()
        val isVip = _isNoAdsPurchased.value

        _starCurrency.value = 0
        _highScore.value = 0
        _blitzHighScore.value = 0L
        _blitzBestPpm.value = 0
        _blitzBestCombo.value = 0
        _glitchBestScore.value = 0L
        _bestClashHighScore.value = 0L

        _ratingPoints.value = 500
        _clashWins.value = 0
        _clashLosses.value = 0
        _clashWinStreak.value = 0
        _bestClashWinStreak.value = 0

        _equippedBlockSkinId.value = "skin_midnight_glass"
        _equippedVoxPackId.value = "vox_default"
        _unlockedItemIds.value = setOf("skin_midnight_glass", "vox_default")

        _activeTitle.value = "GRID INITIATE"
        _unlockedTitles.value = setOf("GRID INITIATE")

        _activeBadgeRes.value = 0
        _unlockedBadgeIds.value = emptySet()
        _equippedBadgeIds.value = emptyList()

        _callsign.value = ""
        _avatarKey.value = "avatar_cyber_ninja"
        _lastCallsignChangeMs.value = 0L
        _callsignRenameCount.value = 0
        _terminalId.value = newTerminalId

        _isFreshPostSignOutGuest.value = false
        _isNoAdsPurchased.value = isVip

        com.example.gridsurge.billing.BillingManager.restorePurchases()

        prefs.edit().apply {
            putInt("star_currency", 0)
            putInt("high_score", 0)
            putLong("blitz_high_score", 0L)
            putInt("blitz_best_ppm", 0)
            putInt("blitz_best_combo", 0)
            putLong("glitch_best_score", 0L)
            putLong("best_clash_high_score", 0L)
            putInt("rating_points", 500)
            putInt("clash_wins", 0)
            putInt("clash_losses", 0)
            putInt("clash_win_streak", 0)
            putInt("best_clash_win_streak", 0)
            putString("equipped_block_skin", "skin_midnight_glass")
            putString("equipped_vox_pack", "vox_default")
            putStringSet("unlocked_items", setOf("skin_midnight_glass", "vox_default"))
            putString("active_title", "GRID INITIATE")
            putStringSet("unlocked_titles", setOf("GRID INITIATE"))
            putInt("active_badge_res", 0)
            putStringSet("unlocked_badges", emptySet())
            putString("equipped_badges_csv", "")
            putString("callsign", "")
            putString("avatar_key", "avatar_cyber_ninja")
            putLong("last_callsign_change_ms", 0L)
            putInt("callsign_rename_count", 0)
            putString("terminal_id", newTerminalId)
            putBoolean("is_fresh_post_sign_out_guest", false)
            putBoolean("no_ads_purchased", isVip)
        }.apply()

        val authUserId = accountUid
        if (authUserId.isNotBlank()) {
            takeOverSessionAndSync(allowIdentityReset = true)
        }
    }

    suspend fun unlinkAndResetToGuest(onSignOutAuth: (suspend () -> Unit)? = null) {
        val currentAuthUserId = accountUid
        val badgesList = getEquippedFeatBadges()
        val currentMmr = _ratingPoints.value.coerceAtLeast(500)
        val currentTier = ClashRankCalculator.getRankInfo(currentMmr).tierTitle
        try {
            SupabaseProfileRepository.syncProfileToSupabase(
                userId = currentAuthUserId,
                callsign = _callsign.value,
                ratingMmr = currentMmr,
                tierTitle = currentTier,
                avatarId = _avatarKey.value,
                equippedBadges = badgesList,
                matchesPlayed = _totalRuns.value,
                victories = _clashWins.value,
                defeats = _clashLosses.value,
                terminalId = _terminalId.value,
                starCurrency = _starCurrency.value,
                highScore = _highScore.value,
                blitzHighScore = _blitzHighScore.value,
                glitchBestScore = _glitchBestScore.value,
                bestClashHighScore = _bestClashHighScore.value,
                unlockedTitles = _unlockedTitles.value.toList(),
                unlockedItems = _unlockedItemIds.value.toList(),
                activeTitle = _activeTitle.value,
                lastCallsignChangeMs = _lastCallsignChangeMs.value,
                callsignRenameCount = _callsignRenameCount.value,
                activeSessionToken = _localSessionToken.value,
                activeSessionUpdatedAt = System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Log.w("PlayerProfileManager", "Failed final sync during unlink: ${e.message}")
        }

        stopSessionGuardListener()

        clearLinkedEmail()

        prefs.edit()
            .remove("terminal_id")
            .remove("guest_uid")
            .remove("last_auth_user_id")
            .remove("local_session_token")
            .apply()

        _localSessionToken.value = ""

        // Sign out Supabase auth BEFORE resetting guest state & calling BillingManager.restorePurchases()
        onSignOutAuth?.invoke()

        managerScope.launch(Dispatchers.IO) {
            DailyMissionsRepository(appContext).clearAllProgress()
        }

        val newGuestTerminalId = initializeTerminalId()
        val newGuestUid = initializeGuestUid()

        _starCurrency.value = 0
        _highScore.value = 0
        _blitzHighScore.value = 0L
        _blitzBestPpm.value = 0
        _blitzBestCombo.value = 0
        _glitchBestScore.value = 0L
        _bestClashHighScore.value = 0L

        _ratingPoints.value = 500
        _clashWins.value = 0
        _clashLosses.value = 0
        _clashWinStreak.value = 0
        _bestClashWinStreak.value = 0

        _equippedBlockSkinId.value = "skin_midnight_glass"
        _equippedVoxPackId.value = "vox_default"
        _unlockedItemIds.value = setOf("skin_midnight_glass", "vox_default")

        _activeTitle.value = "GRID INITIATE"
        _unlockedTitles.value = setOf("GRID INITIATE")

        _activeBadgeRes.value = 0
        _unlockedBadgeIds.value = emptySet()
        _equippedBadgeIds.value = emptyList()

        _callsign.value = "OPERATIVE_X"
        _avatarKey.value = "avatar_cyber_ninja"
        _lastCallsignChangeMs.value = 0L
        _callsignRenameCount.value = 0

        _terminalId.value = newGuestTerminalId
        _guestUid.value = newGuestUid

        _glitchBestWaves.value = 0
        _feverActivations.value = 0
        _blitzRunsCount.value = 0
        _blitzBestPpm.value = 0
        _blitzBestCombo.value = 0
        _glitchSeedsCompleted.value = 0
        _perfectStarsCount.value = 0
        _relicWinsCount.value = 0
        _totalRuns.value = 0
        _maxCombo.value = 0
        _totalLinesCleared.value = 0
        _highestSectorCleared.value = 0
        _claimedAchievementIds.value = emptySet()
        _claimedChainTiers.value = emptyMap()
        _hasConfiguredProfile.value = false

        val ftue = prefs.getBoolean("ftue_completed", true)

        prefs.edit().apply {
            putInt("star_currency", 0)
            putInt("high_score", 0)
            putLong("blitz_high_score", 0L)
            putInt("blitz_best_ppm", 0)
            putInt("blitz_best_combo", 0)
            putInt("blitz_runs_count", 0)
            putLong("glitch_best_score", 0L)
            putLong("best_clash_high_score", 0L)
            putInt("rating_points", 500)
            putInt("clash_wins", 0)
            putInt("clash_losses", 0)
            putInt("clash_win_streak", 0)
            putInt("best_clash_win_streak", 0)
            putString("equipped_block_skin", "skin_midnight_glass")
            putString("equipped_vox_pack", "vox_default")
            putStringSet("unlocked_items", setOf("skin_midnight_glass", "vox_default"))
            putString("active_title", "GRID INITIATE")
            putStringSet("unlocked_titles", setOf("GRID INITIATE"))
            putInt("active_badge_res", 0)
            putStringSet("unlocked_badges", emptySet())
            putString("equipped_badges_csv", "")
            putString("callsign", "OPERATIVE_X")
            putString("avatar_key", "avatar_cyber_ninja")
            putLong("last_callsign_change_ms", 0L)
            putInt("callsign_rename_count", 0)
            putString("terminal_id", newGuestTerminalId)
            putString("guest_uid", newGuestUid)
            putInt("glitch_best_waves", 0)
            putInt("fever_activations", 0)
            putInt("glitch_seeds_completed", 0)
            putInt("perfect_stars_count", 0)
            putInt("relic_wins_count", 0)
            putInt("total_runs", 0)
            putInt("max_combo", 0)
            putInt("total_lines_cleared", 0)
            putInt("highest_sector_cleared", 0)
            putStringSet("claimed_achievements", emptySet())
            putString("claimed_chain_tiers_json", "{}")
            putBoolean("has_configured_profile", false)
            putBoolean("ftue_completed", ftue)
            putBoolean("is_fresh_post_sign_out_guest", true)
            remove("last_glitch_seed_date")
            remove("last_glitch_extra_retry_date")
        }.apply()

        _isFreshPostSignOutGuest.value = true
        refreshGlitchDailyStateForCurrentAccount(newGuestUid)
        com.example.gridsurge.billing.BillingManager.restorePurchases()
    }

    fun clearLinkedEmail() {
        prefs.edit().remove("linked_email").apply()
        _linkedEmail.value = null
    }

    /**
     * Legacy entry point for the $4.99 bundle. The store grants 2,500 + 1,000 bonus stars,
     * so this path must credit the same 3,500 total as BillingManager.
     */
    @Synchronized
    fun purchaseNoAdsBundle() {
        markGuestProgressMade()
        val newStars = StarLedger.grant(starCurrency.value.toLong(), 3500L).toInt()
        prefs.edit().apply {
            putBoolean("no_ads_purchased", true)
            putInt("star_currency", newStars)
        }.apply()

        _isNoAdsPurchased.value = true
        _starCurrency.value = newStars
    }

    fun setNoAdsPurchased(purchased: Boolean) {
        prefs.edit().putBoolean("no_ads_purchased", purchased).apply()
        _isNoAdsPurchased.value = purchased
    }

    suspend fun syncCurrentProfileToCloud(): Result<Unit> = withContext(Dispatchers.IO) {
        val userId = accountUid
        val badgesList = getEquippedFeatBadges()
        val currentMmr = _ratingPoints.value.coerceAtLeast(500)
        val currentTier = ClashRankCalculator.getRankInfo(currentMmr).tierTitle

        val result = SupabaseProfileRepository.syncProfileToSupabase(
            userId = userId,
            callsign = _callsign.value,
            ratingMmr = currentMmr,
            tierTitle = currentTier,
            avatarId = _avatarKey.value,
            equippedBadges = badgesList,
            matchesPlayed = _totalRuns.value,
            victories = _clashWins.value,
            defeats = _clashLosses.value,
            terminalId = _terminalId.value,
            starCurrency = _starCurrency.value,
            highScore = _highScore.value,
            blitzHighScore = _blitzHighScore.value,
            glitchBestScore = _glitchBestScore.value,
            bestClashHighScore = _bestClashHighScore.value,
            unlockedTitles = _unlockedTitles.value.toList(),
            unlockedItems = _unlockedItemIds.value.toList(),
            activeTitle = _activeTitle.value,
            lastCallsignChangeMs = _lastCallsignChangeMs.value,
            callsignRenameCount = _callsignRenameCount.value,
            activeSessionToken = _localSessionToken.value,
            activeSessionUpdatedAt = System.currentTimeMillis()
        )

        if (result.exceptionOrNull() is com.example.gridsurge.game.clash.network.SessionDisplacedException) {
            if (!_isSessionClaimInProgress.value) {
                withContext(Dispatchers.Main) {
                    handleSessionDisplaced()
                }
            }
        }

        result
    }

    fun saveCyberProfile(
        callsign: String = "",
        avatarKey: String = "",
        title: String = "",
        callsignToSave: String = callsign,
        avatarKeyToSave: String = avatarKey,
        titleToSave: String = title
    ): Job {
        _isFreshPostSignOutGuest.value = false
        prefs.edit().putBoolean("is_fresh_post_sign_out_guest", false).apply()

        val finalCallsign = (if (callsignToSave.isNotEmpty()) callsignToSave else callsign).trim().ifEmpty { _callsign.value }
        val finalAvatarKey = if (avatarKeyToSave.isNotEmpty()) avatarKeyToSave else avatarKey.ifEmpty { _avatarKey.value }
        val finalTitle = if (titleToSave.isNotEmpty()) titleToSave else title.ifEmpty { _activeTitle.value }

        val isCallsignChanged = finalCallsign.isNotBlank() && finalCallsign != _callsign.value
        val now = System.currentTimeMillis()

        prefs.edit().apply {
            putBoolean("has_configured_profile", true)
            putString("callsign", finalCallsign)
            putString("avatar_key", finalAvatarKey)
            putString("active_title", finalTitle)
            if (isCallsignChanged) {
                putLong("last_callsign_change_ms", now)
                putInt("callsign_rename_count", _callsignRenameCount.value + 1)
            }
        }.apply()

        if (isCallsignChanged) {
            _lastCallsignChangeMs.value = now
            _callsignRenameCount.value += 1
        }

        _hasConfiguredProfile.value = true
        _callsign.value = finalCallsign
        _avatarKey.value = finalAvatarKey
        _activeTitle.value = finalTitle

        return managerScope.launch(Dispatchers.IO) {
            syncCurrentProfileToCloud()
        }
    }

    private val _activeSectorAugmentIds = MutableStateFlow(
        prefs.getStringSet("active_sector_augments", emptySet()) ?: emptySet<String>()
    )
    val activeSectorAugmentIds = _activeSectorAugmentIds.asStateFlow()

    private val initialSavedAugmentList: List<String> =
        (prefs.getStringSet("active_sector_augments", emptySet()) ?: emptySet()).toList()

    private val _sectorAugmentSlot1 = MutableStateFlow<String?>(
        prefs.getString("sector_augment_slot_1", null) ?: initialSavedAugmentList.getOrNull(0)
    )
    val sectorAugmentSlot1 = _sectorAugmentSlot1.asStateFlow()

    private val _sectorAugmentSlot2 = MutableStateFlow<String?>(
        prefs.getString("sector_augment_slot_2", null) ?: initialSavedAugmentList.getOrNull(1)
    )
    val sectorAugmentSlot2 = _sectorAugmentSlot2.asStateFlow()

    private val _equippedRelicAbilityName = MutableStateFlow(
        prefs.getString("equipped_relic_ability", "NONE") ?: "NONE"
    )
    val equippedRelicAbilityName = _equippedRelicAbilityName.asStateFlow()

    private val _totalRuns = MutableStateFlow(prefs.getInt("total_runs", 0))
    val totalRuns = _totalRuns.asStateFlow()

    fun getOperativeLevel(): Int = (_totalRuns.value / 5) + 1

    private val _maxCombo = MutableStateFlow(prefs.getInt("max_combo", 0))
    val maxCombo = _maxCombo.asStateFlow()

    private val _totalLinesCleared = MutableStateFlow(prefs.getInt("total_lines_cleared", 0))
    val totalLinesCleared = _totalLinesCleared.asStateFlow()

    private val _claimedAchievementIds = MutableStateFlow(
        prefs.getStringSet("claimed_achievements", emptySet()) ?: emptySet<String>()
    )
    val claimedAchievementIds = _claimedAchievementIds.asStateFlow()

    private val _claimedLeaderboardRewards = MutableStateFlow(
        prefs.getStringSet("claimed_lb_rewards_set", emptySet()) ?: emptySet<String>()
    )
    val claimedLeaderboardRewards = _claimedLeaderboardRewards.asStateFlow()

    private val _claimedChainTiers = MutableStateFlow<Map<String, Int>>(loadClaimedChainTiers())
    val claimedChainTiers = _claimedChainTiers.asStateFlow()

    private fun loadClaimedChainTiers(): Map<String, Int> {
        val jsonStr = prefs.getString("claimed_chain_tiers_json", "{}") ?: "{}"
        return try {
            val json = JSONObject(jsonStr)
            val map = mutableMapOf<String, Int>()
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = json.getInt(key)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    @Synchronized
    fun claimChainTier(chainId: String, tierLevel: Int, starReward: Int): Boolean {
        markGuestProgressMade()
        val currentTiers = _claimedChainTiers.value.toMutableMap()
        val currentLevel = currentTiers[chainId] ?: 0
        if (tierLevel == currentLevel + 1) {
            currentTiers[chainId] = tierLevel
            val newStars = StarLedger.grant(starCurrency.value.toLong(), starReward.toLong()).toInt()
            
            val json = JSONObject()
            currentTiers.forEach { (k, v) -> json.put(k, v) }

            prefs.edit().apply {
                putString("claimed_chain_tiers_json", json.toString())
                putInt("star_currency", newStars)
            }.apply()

            _claimedChainTiers.value = currentTiers
            _starCurrency.value = newStars
            return true
        }
        return false
    }

    private fun glitchSeedKey(uid: String = accountUid): String = "last_glitch_seed_date_$uid"
    private fun glitchExtraRetryKey(uid: String = accountUid): String = "last_glitch_extra_retry_date_$uid"

    private val _lastGlitchSeedDate = MutableStateFlow(
        prefs.getString(glitchSeedKey(), "") ?: ""
    )
    val lastGlitchSeedDate = _lastGlitchSeedDate.asStateFlow()

    private val _lastGlitchExtraRetryDate = MutableStateFlow(
        prefs.getString(glitchExtraRetryKey(), "") ?: ""
    )
    val lastGlitchExtraRetryDate = _lastGlitchExtraRetryDate.asStateFlow()

    fun refreshGlitchDailyStateForCurrentAccount(uid: String = accountUid) {
        _lastGlitchSeedDate.value = prefs.getString(glitchSeedKey(uid), "") ?: ""
        _lastGlitchExtraRetryDate.value = prefs.getString(glitchExtraRetryKey(uid), "") ?: ""
    }

    fun consumeGlitchTicket(todaySeedDate: String) {
        prefs.edit().putString(glitchSeedKey(), todaySeedDate).apply()
        _lastGlitchSeedDate.value = todaySeedDate
    }

    fun consumeGlitchExtraRetry(todaySeedDate: String) {
        prefs.edit().putString(glitchExtraRetryKey(), todaySeedDate).apply()
        _lastGlitchExtraRetryDate.value = todaySeedDate
    }

    fun isDailyRationClaimedToday(): Boolean {
        val lastClaim = prefs.getLong("last_daily_ration_claim_time", 0L)
        val now = System.currentTimeMillis()
        return (now - lastClaim) < 24 * 60 * 60 * 1000L
    }

    @Synchronized
    fun claimDailyRation(amount: Int = 50): Boolean {
        val now = System.currentTimeMillis()
        val lastClaim = prefs.getLong("last_daily_ration_claim_time", 0L)
        if (now - lastClaim < 24 * 60 * 60 * 1000L) {
            return false // Strictly reject duplicate claim within 24 hours!
        }

        markGuestProgressMade()
        val newStars = StarLedger.grant(_starCurrency.value.toLong(), amount.toLong()).toInt()
        _starCurrency.value = newStars

        prefs.edit().apply {
            putLong("last_daily_ration_claim_time", now)
            putInt("star_currency", newStars)
        }.apply()

        return true
    }

    fun markFtueCompleted() {
        prefs.edit().putBoolean("ftue_completed", true).apply()
        _isFtueCompleted.value = true
    }

    @Synchronized
    fun recordGameResult(score: Int, combo: Int, starsEarned: Int, gameModeName: String = "GAME_CLASSIC"): Boolean {
        markGuestProgressMade()
        val isClassic = gameModeName.contains("CLASSIC", ignoreCase = true) || gameModeName.equals("Screen.GAME_CLASSIC", ignoreCase = true)
        val persistedBest = prefs.getInt("high_score", 0)
        val trueHighest = if (isClassic) maxOf(persistedBest, _highScore.value, score) else _highScore.value
        val isNewHighScore = isClassic && trueHighest > persistedBest

        when {
            gameModeName.contains("TIME_BLITZ", ignoreCase = true) -> recordBlitzScore(score.toLong())
            gameModeName.contains("GLITCH", ignoreCase = true) -> recordGlitchResult(score.toLong(), 0)
            gameModeName.contains("CLASH", ignoreCase = true) -> recordClashScore(score.toLong())
        }

        val newRuns = maxOf(prefs.getInt("total_runs", 0), _totalRuns.value) + 1
        val newMaxCombo = maxOf(prefs.getInt("max_combo", 0), _maxCombo.value, combo)
        val newStars = StarLedger.grant(starCurrency.value.toLong(), starsEarned.toLong()).toInt()

        if (isClassic) {
            _highScore.value = trueHighest
        }
        _totalRuns.value = newRuns
        _maxCombo.value = newMaxCombo
        _starCurrency.value = newStars

        prefs.edit().apply {
            if (isClassic) {
                putInt("high_score", trueHighest)
            }
            putInt("total_runs", newRuns)
            putInt("max_combo", newMaxCombo)
            putInt("star_currency", newStars)
        }.apply()

        return isNewHighScore
    }

    fun recordLinesCleared(lines: Int) {
        if (lines <= 0) return
        markGuestProgressMade()
        val newTotal = _totalLinesCleared.value + lines
        prefs.edit().putInt("total_lines_cleared", newTotal).apply()
        _totalLinesCleared.value = newTotal
    }

    fun getDirectiveClaimedTierLevel(
        directiveId: String,
        claimedSet: Set<String> = _claimedAchievementIds.value
    ): Int {
        var level = 0
        for (i in 1..4) {
            if (claimedSet.contains("${directiveId}_t$i") || claimedSet.contains("${directiveId}_$i")) {
                level = i
            } else {
                break
            }
        }
        if (level == 0) {
            if (claimedSet.contains("${directiveId}_100") || claimedSet.contains("${directiveId}_50k") || claimedSet.contains("${directiveId}_10x")) {
                level = 4
            }
        }
        return level
    }

    @Synchronized
    fun claimAchievement(id: String, starReward: Int): Boolean {
        val current = _claimedAchievementIds.value.toMutableSet()
        if (!current.contains(id)) {
            markGuestProgressMade()
            current.add(id)
            val newStars = StarLedger.grant(starCurrency.value.toLong(), starReward.toLong()).toInt()
            prefs.edit().apply {
                putStringSet("claimed_achievements", current)
                putInt("star_currency", newStars)
            }.apply()
            _claimedAchievementIds.value = current
            _starCurrency.value = newStars
            return true
        }
        return false
    }

    @Synchronized
    fun addStarCurrency(amount: Int) {
        markGuestProgressMade()
        val newValue = StarLedger.grant(starCurrency.value.toLong(), amount.toLong()).toInt()
        prefs.edit().putInt("star_currency", newValue).apply()
        _starCurrency.value = newValue
    }

    /**
     * Adds stars through the shared ledger. Kept for callers that work in Long so a large
     * credit cannot be truncated by an Int cast.
     */
    fun addStars(amount: Long) {
        markGuestProgressMade()
        grantStarAmount(amount)
    }

    /** Adds stars under the profile lock and returns the new balance. */
    @Synchronized
    fun grantStarAmount(amount: Long): Int {
        val newValue = StarLedger.grant(starCurrency.value.toLong(), amount).toInt()
        prefs.edit().putInt("star_currency", newValue).apply()
        _starCurrency.value = newValue
        return newValue
    }

    /** True when this Google Play purchase token was already credited on this install. */
    fun isPurchaseTokenGranted(purchaseToken: String): Boolean =
        purchaseToken.isNotBlank() && prefs.getBoolean("purchase_granted_$purchaseToken", false)

    /**
     * Credits a purchase exactly once per Google Play purchase token.
     *
     * The balance and the token marker are written in one synchronous commit. A crash
     * between the two is impossible, so stars are never lost and never granted twice.
     * Returns true only when stars were actually credited.
     */
    @Synchronized
    fun grantPurchaseStarsOnce(purchaseToken: String, amount: Long): Boolean {
        if (purchaseToken.isBlank()) return false
        val tokenKey = "purchase_granted_$purchaseToken"
        if (prefs.getBoolean(tokenKey, false)) return false

        if (amount <= 0L) {
            prefs.edit().putBoolean(tokenKey, true).commit()
            return false
        }

        markGuestProgressMade()
        val newValue = StarLedger.grant(starCurrency.value.toLong(), amount).toInt()
        val committed = prefs.edit()
            .putInt("star_currency", newValue)
            .putBoolean(tokenKey, true)
            .commit()
        if (!committed) return false

        _starCurrency.value = newValue
        return true
    }

    @Synchronized
    fun unlockItem(itemId: String, cost: Int): Boolean {
        if (starCurrency.value >= cost) {
            markGuestProgressMade()
            val newStars = starCurrency.value - cost
            val newUnlocked = _unlockedItemIds.value.toMutableSet().apply { add(itemId) }
            
            prefs.edit().apply {
                putInt("star_currency", newStars)
                putStringSet("unlocked_items", newUnlocked)
            }.apply()

            _starCurrency.value = newStars
            _unlockedItemIds.value = newUnlocked
            return true
        }
        return false
    }

    fun equipItem(itemId: String, category: String = "BLOCK_SKINS") {
        if (_unlockedItemIds.value.contains(itemId)) {
            if (category == "BLOCK_SKINS") {
                equipSkin(itemId)
            } else if (category == "VOX_PACKS") {
                equipVox(itemId)
            }
        }
    }

    fun equipSkin(skinId: String) {
        prefs.edit().putString("equipped_block_skin", skinId).apply()
        _equippedBlockSkinId.value = skinId
    }

    fun equipVox(voxId: String) {
        prefs.edit().putString("equipped_vox_pack", voxId).apply()
        _equippedVoxPackId.value = voxId
    }

    /**
     * Removes stars. Returns false when the balance is too low, so a caller can refuse
     * the purchase instead of silently clamping to zero.
     */
    @Synchronized
    fun consumeStars(amount: Int): Boolean {
        val outcome = StarLedger.spend(starCurrency.value.toLong(), amount.toLong())
        if (!outcome.success) return false
        prefs.edit().putInt("star_currency", outcome.newBalance.toInt()).apply()
        _starCurrency.value = outcome.newBalance.toInt()
        return true
    }

    fun unlockTitle(title: String) {
        val current = _unlockedTitles.value.toMutableSet()
        if (current.add(title)) {
            prefs.edit().putStringSet("unlocked_titles", current).apply()
            _unlockedTitles.value = current
        }
    }

    fun setActiveTitle(title: String) {
        if (_unlockedTitles.value.contains(title)) {
            prefs.edit().putString("active_title", title).apply()
            _activeTitle.value = title
        }
    }

    fun unlockBadge(badgeId: String, badgeRes: Int = 0) {
        val upper = badgeId.trim().uppercase()
        val current = _unlockedBadgeIds.value.toMutableSet()
        if (current.add(upper)) {
            prefs.edit().putStringSet("unlocked_badges", current).apply()
            _unlockedBadgeIds.value = current
            if (badgeRes != 0 && _activeBadgeRes.value == 0) {
                setActiveBadge(badgeRes)
            }
            val currentEquipped = _equippedBadgeIds.value.toMutableList()
            if (currentEquipped.size < 3 && !currentEquipped.contains(upper)) {
                currentEquipped.add(upper)
                setEquippedBadges(currentEquipped)
            }
        }
    }

    fun getEquippedFeatBadges(): List<String> {
        val unlocked = _unlockedBadgeIds.value.map { it.uppercase() }.toSet()
        val equipped = _equippedBadgeIds.value.map { it.uppercase() }
        val valid = equipped.filter { unlocked.contains(it) }.distinct().take(3)
        if (valid.isNotEmpty()) return valid
        return unlocked.take(3)
    }

    fun setEquippedBadges(badgeIds: List<String>) {
        val unlocked = _unlockedBadgeIds.value.map { it.uppercase() }.toSet()
        val clean = badgeIds.map { it.trim().uppercase() }.filter { unlocked.contains(it) }.distinct().take(3)
        _equippedBadgeIds.value = clean
        prefs.edit().putString("equipped_badges_csv", clean.joinToString(",")).apply()
        managerScope.launch(Dispatchers.IO) {
            syncCurrentProfileToCloud()
        }
    }

    fun toggleEquipBadge(badgeId: String) {
        val upper = badgeId.trim().uppercase()
        val unlocked = _unlockedBadgeIds.value.map { it.uppercase() }.toSet()
        if (!unlocked.contains(upper)) return
        val current = getEquippedFeatBadges().toMutableList()
        if (current.contains(upper)) {
            current.remove(upper)
        } else {
            if (current.size >= 3) {
                current.removeAt(0)
            }
            current.add(upper)
        }
        setEquippedBadges(current)
    }

    fun setActiveBadge(badgeRes: Int) {
        prefs.edit().putInt("active_badge_res", badgeRes).apply()
        _activeBadgeRes.value = badgeRes
    }

    fun recordSectorCleared(sectorId: Int) {
        markGuestProgressMade()
        val current = _highestSectorCleared.value
        if (sectorId > current) {
            prefs.edit().putInt("highest_sector_cleared", sectorId).apply()
            _highestSectorCleared.value = sectorId
        }
    }

    fun setSectorAugmentSlot(slot: Int, augmentId: String) {
        if (slot == 1) {
            _sectorAugmentSlot1.value = augmentId
        } else if (slot == 2) {
            _sectorAugmentSlot2.value = augmentId
        }
        val combined = setOfNotNull(_sectorAugmentSlot1.value, _sectorAugmentSlot2.value)
        prefs.edit().apply {
            val s1 = _sectorAugmentSlot1.value
            val s2 = _sectorAugmentSlot2.value
            if (s1 != null) putString("sector_augment_slot_1", s1) else remove("sector_augment_slot_1")
            if (s2 != null) putString("sector_augment_slot_2", s2) else remove("sector_augment_slot_2")
            putStringSet("active_sector_augments", combined)
        }.apply()
        _activeSectorAugmentIds.value = combined
    }

    fun addActiveSectorAugment(augmentId: String) {
        if (_sectorAugmentSlot1.value == augmentId || _sectorAugmentSlot2.value == augmentId) return
        if (_sectorAugmentSlot1.value == null) {
            setSectorAugmentSlot(1, augmentId)
            return
        }
        if (_sectorAugmentSlot2.value == null) {
            setSectorAugmentSlot(2, augmentId)
            return
        }
        val current = _activeSectorAugmentIds.value.toMutableSet()
        if (current.add(augmentId)) {
            prefs.edit().putStringSet("active_sector_augments", current).apply()
            _activeSectorAugmentIds.value = current
        }
    }

    fun clearActiveSectorAugments() {
        val current = _activeSectorAugmentIds.value
        prefs.edit().apply {
            if (current.isNotEmpty()) {
                putStringSet("last_sector_augments", current.toSet())
            }
            remove("active_sector_augments")
            remove("sector_augment_slot_1")
            remove("sector_augment_slot_2")
        }.apply()
        _sectorAugmentSlot1.value = null
        _sectorAugmentSlot2.value = null
        _activeSectorAugmentIds.value = emptySet()
    }

    fun restoreLastSectorAugments() {
        val saved = prefs.getStringSet("last_sector_augments", null)?.takeIf { it.isNotEmpty() }
            ?: setOf("aug_cardinal", "aug_kinetic")
        val restored = saved.toSet()
        prefs.edit().putStringSet("active_sector_augments", restored).apply()
        _activeSectorAugmentIds.value = restored
    }

    fun unlockAndEquipRelicAbility(abilityName: String) {
        val currentUnlocked = prefs.getStringSet("unlocked_relic_abilities", emptySet()) ?: emptySet()
        val newUnlocked = currentUnlocked.toMutableSet().apply { add(abilityName) }
        prefs.edit().apply {
            putStringSet("unlocked_relic_abilities", newUnlocked)
            putString("equipped_relic_ability", abilityName)
        }.apply()
        _equippedRelicAbilityName.value = abilityName
    }

    fun equipRelicAbility(abilityName: String) {
        prefs.edit().putString("equipped_relic_ability", abilityName).apply()
        _equippedRelicAbilityName.value = abilityName
    }

    /**
     * Checks whether a specific game mode and week key (e.g. 2026-W18) has already been settled.
     */
    fun isWeeklyCycleSettled(modeKey: String, weekKey: String): Boolean {
        val claimKey = "weekly_settled_${modeKey}_${weekKey}"
        return _claimedLeaderboardRewards.value.contains(claimKey) || prefs.getBoolean(claimKey, false)
    }

    fun markWeeklyCycleSettled(modeKey: String, weekKey: String) {
        val claimKey = "weekly_settled_${modeKey}_${weekKey}"
        val currentSet = _claimedLeaderboardRewards.value
        val updatedSet = currentSet.toMutableSet().apply { add(claimKey) }

        prefs.edit().apply {
            putStringSet("claimed_lb_rewards_set", updatedSet)
            putBoolean(claimKey, true)
        }.apply()
        _claimedLeaderboardRewards.value = updatedSet
    }

    /**
     * Settles weekly cycle rewards automatically for an ended week.
     * Grants stars and unlocks titles strictly ONCE per mode and week key.
     */
    fun settleWeeklyCycleReward(
        modeKey: String,
        modeDisplayName: String,
        weekKey: String,
        finalRank: Int,
        userScore: Long,
        totalCompetitors: Int = 100
    ): WeeklySettlementPayout? {
        if (userScore <= 0L || finalRank <= 0) {
            markWeeklyCycleSettled(modeKey, weekKey)
            return null
        }

        if (isWeeklyCycleSettled(modeKey, weekKey)) {
            return null
        }

        val percentile = finalRank.toFloat() / totalCompetitors.coerceAtLeast(1)

        val (titleToGrant, starGrant) = when {
            finalRank == 1 || percentile <= 0.01f -> Pair("APEX SOVEREIGN", 500)
            finalRank <= 5 || percentile <= 0.05f -> Pair("PLATINUM VANGUARD", 300)
            finalRank <= 20 || percentile <= 0.20f -> Pair("DIAMOND SENTINEL", 150)
            else -> {
                markWeeklyCycleSettled(modeKey, weekKey)
                return null
            }
        }

        markWeeklyCycleSettled(modeKey, weekKey)
        addStarCurrency(starGrant)
        unlockTitle(titleToGrant)

        return WeeklySettlementPayout(
            modeKey = modeKey,
            modeDisplayName = modeDisplayName,
            weekKey = weekKey,
            finalRank = finalRank,
            starsAwarded = starGrant,
            titleUnlocked = titleToGrant
        )
    }
}

data class WeeklySettlementPayout(
    val modeKey: String,
    val modeDisplayName: String,
    val weekKey: String,
    val finalRank: Int,
    val starsAwarded: Int,
    val titleUnlocked: String
)
