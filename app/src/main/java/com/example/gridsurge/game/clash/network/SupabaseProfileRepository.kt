package com.example.gridsurge.game.clash.network

import android.util.Log
import com.example.gridsurge.BuildConfig
import com.example.gridsurge.network.SupabaseClientProvider
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SessionDisplacedException(message: String) : Exception(message)

@Serializable
data class ClashProfileDto(
    @SerialName("user_id") val userId: String = "",
    @SerialName("callsign") val callsign: String = "",
    @SerialName("rating_mmr") val ratingMmr: Int = 500,
    @SerialName("tier_title") val tierTitle: String = "BRONZE",
    @SerialName("avatar_id") val avatarId: String = "avatar_cyber_ninja",
    @SerialName("equipped_badges") val equippedBadges: List<String> = emptyList(),
    @SerialName("matches_played") val matchesPlayed: Int = 0,
    @SerialName("victories") val victories: Int = 0,
    @SerialName("defeats") val defeats: Int = 0,
    @SerialName("terminal_id") val terminalId: String = "#GS-1000",
    @SerialName("star_currency") val starCurrency: Int = 0,
    @SerialName("high_score") val highScore: Int = 0,
    @SerialName("blitz_high_score") val blitzHighScore: Long = 0L,
    @SerialName("glitch_best_score") val glitchBestScore: Long = 0L,
    @SerialName("best_clash_high_score") val bestClashHighScore: Long = 0L,
    @SerialName("unlocked_titles") val unlockedTitles: List<String> = listOf("GRID INITIATE"),
    @SerialName("unlocked_items") val unlockedItems: List<String> = listOf("skin_midnight_glass", "vox_default"),
    @SerialName("active_title") val activeTitle: String = "GRID INITIATE",
    @SerialName("last_callsign_change_ms") val lastCallsignChangeMs: Long = 0L,
    @SerialName("callsign_rename_count") val callsignRenameCount: Int = 0,
    @SerialName("active_session_token") val activeSessionToken: String = "",
    @SerialName("active_session_updated_at") val activeSessionUpdatedAt: Long = 0L,
    @SerialName("last_seen_ms") val lastSeenMs: Long = 0L,
    @SerialName("activity_status") val activityStatus: String = "IN_HUB",
    @SerialName("equipped_skin_id") val equippedSkinId: String = "glass"
)

@Serializable
data class AvatarUpdatePayload(
    @SerialName("avatar_id") val avatarId: String
)

@Serializable
data class BadgeUpdatePayload(
    @SerialName("equipped_badges") val equippedBadges: List<String>
)

object SupabaseProfileRepository {
    private const val TAG = "CLOUD_SYNC"

    suspend fun syncProfileToSupabase(
        userId: String,
        callsign: String,
        ratingMmr: Int,
        tierTitle: String = "BRONZE",
        avatarId: String = "avatar_cyber_ninja",
        equippedBadges: List<String> = emptyList(),
        matchesPlayed: Int = 0,
        victories: Int = 0,
        defeats: Int = 0,
        terminalId: String = "#GS-1000",
        starCurrency: Int = 0,
        highScore: Int = 0,
        blitzHighScore: Long = 0L,
        glitchBestScore: Long = 0L,
        bestClashHighScore: Long = 0L,
        unlockedTitles: List<String> = listOf("GRID INITIATE"),
        unlockedItems: List<String> = listOf("skin_midnight_glass", "vox_default"),
        activeTitle: String = "GRID INITIATE",
        lastCallsignChangeMs: Long = 0L,
        callsignRenameCount: Int = 0,
        activeSessionToken: String = "",
        activeSessionUpdatedAt: Long = 0L,
        allowSessionTakeover: Boolean = false,
        allowIdentityReset: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (!SupabaseClientProvider.isConfigured || userId.isBlank()) return@withContext Result.success(Unit)

            val activeAuthUserId = try {
                SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }

            if (activeAuthUserId.isNullOrBlank() || activeAuthUserId != userId) {
                if (BuildConfig.DEBUG) {
                    Log.d(TAG, "Unlinked Guest or Auth session mismatch ($activeAuthUserId vs $userId); skipping clash_profiles cloud sync.")
                }
                return@withContext Result.success(Unit)
            }

            var finalCallsign = callsign
            var finalTerminalId = terminalId
            val finalRatingMmr = ratingMmr
            var finalVictories = victories
            var finalDefeats = defeats
            val finalStarCurrency = starCurrency
            var finalHighScore = highScore
            var finalBlitzHighScore = blitzHighScore
            var finalGlitchBestScore = glitchBestScore
            var finalBestClashHighScore = bestClashHighScore
            var finalUnlockedTitles = unlockedTitles
            var finalUnlockedItems = unlockedItems
            val finalActiveTitle = activeTitle
            var finalLastCallsignChangeMs = lastCallsignChangeMs
            var finalCallsignRenameCount = callsignRenameCount
            var finalActiveSessionToken = activeSessionToken
            var finalActiveSessionUpdatedAt = activeSessionUpdatedAt

            val fetchResult = fetchProfileFromSupabase(userId)
            if (fetchResult.isFailure) {
                val err = fetchResult.exceptionOrNull()
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, ">>> [CLOUD_SYNC ABORTED] Pre-sync read failed: ${err?.message}")
                }
                return@withContext Result.failure(err ?: IllegalStateException("Pre-sync cloud profile fetch failed."))
            }
            val existing = fetchResult.getOrNull()

            // WRITE GUARD FOR SESSION DISPLACEMENT:
            if (!allowSessionTakeover && existing != null && existing.activeSessionToken.isNotBlank() && activeSessionToken.isNotBlank()) {
                if (existing.activeSessionToken != activeSessionToken) {
                    if (BuildConfig.DEBUG) {
                        Log.w(TAG, ">>> [SESSION DISPLACED] Token mismatch! Remote: ${existing.activeSessionToken}, Local: $activeSessionToken. Aborting upsert.")
                    }
                    return@withContext Result.failure(SessionDisplacedException("Session active on another device."))
                }
            }

            // GUARDRAIL: Unless explicit allowIdentityReset = true (CONFIRM RESET), preserve custom cloud identity & progress!
            if (!allowIdentityReset) {
                if (existing != null) {
                    // Protect custom callsign against guest default blank or "OPERATIVE_X"
                    if ((finalCallsign.isBlank() || finalCallsign == "OPERATIVE_X") &&
                        existing.callsign.isNotBlank() && existing.callsign != "OPERATIVE_X"
                    ) {
                        finalCallsign = existing.callsign
                    }

                    // Protect saved terminal_id against fresh guest #GS-XXXX
                    if (existing.terminalId.isNotBlank() && existing.terminalId != "#GS-1000") {
                        if (finalTerminalId.isBlank() || finalTerminalId == "#GS-1000" || finalTerminalId != existing.terminalId) {
                            finalTerminalId = existing.terminalId
                        }
                    }

                    if (finalLastCallsignChangeMs == 0L && existing.lastCallsignChangeMs > 0L) {
                        finalLastCallsignChangeMs = existing.lastCallsignChangeMs
                    }
                    if (finalCallsignRenameCount == 0 && existing.callsignRenameCount > 0) {
                        finalCallsignRenameCount = existing.callsignRenameCount
                    }
                    if (finalActiveSessionToken.isBlank() && existing.activeSessionToken.isNotBlank()) {
                        finalActiveSessionToken = existing.activeSessionToken
                        finalActiveSessionUpdatedAt = existing.activeSessionUpdatedAt
                    }
                    finalVictories = victories
                    finalDefeats = defeats
                    finalHighScore = maxOf(finalHighScore, existing.highScore)
                    finalBlitzHighScore = maxOf(finalBlitzHighScore, existing.blitzHighScore)
                    finalGlitchBestScore = maxOf(finalGlitchBestScore, existing.glitchBestScore)
                    finalBestClashHighScore = maxOf(finalBestClashHighScore, existing.bestClashHighScore)

                    if (existing.unlockedTitles.isNotEmpty()) {
                        finalUnlockedTitles = (finalUnlockedTitles + existing.unlockedTitles).distinct()
                    }
                    if (existing.unlockedItems.isNotEmpty()) {
                        finalUnlockedItems = (finalUnlockedItems + existing.unlockedItems).distinct()
                    }
                }
            }

            val dto = ClashProfileDto(
                userId = userId,
                callsign = finalCallsign,
                ratingMmr = finalRatingMmr,
                tierTitle = tierTitle,
                avatarId = avatarId,
                equippedBadges = equippedBadges.take(3),
                matchesPlayed = maxOf(matchesPlayed, finalVictories + finalDefeats),
                victories = finalVictories,
                defeats = finalDefeats,
                terminalId = finalTerminalId,
                starCurrency = finalStarCurrency,
                highScore = finalHighScore,
                blitzHighScore = finalBlitzHighScore,
                glitchBestScore = finalGlitchBestScore,
                bestClashHighScore = finalBestClashHighScore,
                unlockedTitles = finalUnlockedTitles,
                unlockedItems = finalUnlockedItems,
                activeTitle = finalActiveTitle,
                lastCallsignChangeMs = finalLastCallsignChangeMs,
                callsignRenameCount = finalCallsignRenameCount,
                activeSessionToken = finalActiveSessionToken,
                activeSessionUpdatedAt = finalActiveSessionUpdatedAt
            )

            SupabaseClientProvider.client.from("clash_profiles").upsert(dto)
            if (BuildConfig.DEBUG) {
                Log.d(TAG, ">>> [CLOUD_SYNC SUCCESS] Profile synced to Supabase clash_profiles for $userId: callsign=$finalCallsign terminal=$finalTerminalId mmr=$finalRatingMmr token=$finalActiveSessionToken")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e("CLOUD_SYNC", "Operation failed: ${e.message}", e)
            }
            Result.failure(e)
        }
    }

    suspend fun fetchProfileFromSupabase(userId: String): Result<ClashProfileDto?> = withContext(Dispatchers.IO) {
        try {
            if (!SupabaseClientProvider.isConfigured || userId.isBlank()) {
                return@withContext Result.success(null)
            }

            val profiles = SupabaseClientProvider.client.from("clash_profiles")
                .select {
                    filter {
                        eq("user_id", userId)
                    }
                }
                .decodeList<ClashProfileDto>()
            if (BuildConfig.DEBUG) {
                Log.d(TAG, ">>> [CLOUD_SYNC SUCCESS] Fetched full profile for $userId")
            }
            Result.success(profiles.firstOrNull())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e("CLOUD_SYNC", "fetchProfileFromSupabase failed: ${e.message}", e)
            }
            Result.failure(e)
        }
    }

    suspend fun fetchOpponentProfile(rivalUserId: String): Result<ClashProfileDto> = withContext(Dispatchers.IO) {
        try {
            if (!SupabaseClientProvider.isConfigured || rivalUserId.isBlank()) {
                return@withContext Result.success(ClashProfileDto(userId = rivalUserId, callsign = rivalUserId))
            }

            val profile = SupabaseClientProvider.client.from("clash_profiles")
                .select {
                    filter {
                        eq("user_id", rivalUserId)
                    }
                }
                .decodeSingle<ClashProfileDto>()
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e("CLOUD_SYNC", "Operation failed: ${e.message}", e)
            }
            Result.success(ClashProfileDto(userId = rivalUserId, callsign = rivalUserId))
        }
    }
}
