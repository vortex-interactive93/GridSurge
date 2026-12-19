package com.example.gridsurge.leaderboard.data

import com.example.gridsurge.core.ShapeRegistry
import com.example.gridsurge.game.glitch.DailyGlitchTier
import com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry
import com.example.gridsurge.leaderboard.model.GameModeType
import com.example.gridsurge.leaderboard.model.MatchReplayEnvelope
import com.example.gridsurge.leaderboard.validation.DeterministicMoveValidator
import com.example.gridsurge.leaderboard.validation.ValidationResult
import com.example.gridsurge.network.SupabaseClientProvider
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class WeeklySettlementRecord(
    @SerialName("user_id") val userId: String,
    @SerialName("mode") val mode: String,
    @SerialName("week_id") val weekId: String,
    @SerialName("final_rank") val finalRank: Int,
    @SerialName("stars_awarded") val starsAwarded: Int,
    @SerialName("title_unlocked") val titleUnlocked: String
)

class LeaderboardRepository {

    private val validator = DeterministicMoveValidator(ShapeRegistry.ALL_STANDARD_SHAPES)

    suspend fun submitVerifiedMatch(envelope: MatchReplayEnvelope): Result<Long> = withContext(Dispatchers.Default) {
        val validationResult = if (envelope.moves.isNotEmpty()) {
            validator.validateReplay(envelope)
        } else {
            null
        }
        val isReplayVerified = validationResult is ValidationResult.Valid
        val verifiedScore = when (validationResult) {
            is ValidationResult.Valid -> validationResult.groundTruthScore
            is ValidationResult.Invalid -> return@withContext Result.failure(
                IllegalArgumentException("Replay validation failed: ${validationResult.reason}")
            )
            null -> envelope.claimedScore
        }

        // 3. Fallback if Supabase is unconfigured or user is unauthenticated
        if (!SupabaseClientProvider.isConfigured) {
            return@withContext Result.success(verifiedScore)
        }

        val activeAuthUserId = try {
            SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id
        } catch (_: Exception) { null }

        // STRICT RULE: Leaderboard entries belong exclusively to players with an active Supabase-linked account.
        if (activeAuthUserId.isNullOrBlank()) {
            android.util.Log.d("LeaderboardRepo", "Unauthenticated/unlinked player; skipping cloud leaderboard submission.")
            return@withContext Result.success(verifiedScore)
        }

        val effectiveUserId = activeAuthUserId
        val currentWeekKey = com.example.gridsurge.game.blitz.WeeklyCycleManager.getCurrentWeekKey()

        // 4. Commit to Supabase Table: leaderboards with score preservation
        try {
            val tableName = "leaderboards"
            
            val existingRows = try {
                SupabaseClientProvider.client.from(tableName)
                    .select(columns = Columns.ALL) {
                        filter {
                            eq("mode", envelope.mode)
                            if (currentWeekKey.isNotBlank()) {
                                eq("week_id", currentWeekKey)
                            }
                            eq("user_id", effectiveUserId)
                        }
                        order(column = "score", order = Order.DESCENDING)
                        limit(5)
                    }
                    .decodeList<CloudLeaderboardEntry>()
            } catch (_: Exception) { emptyList() }

            val existingMaxScore = existingRows.maxOfOrNull { it.score } ?: 0L
            val finalScore = maxOf(verifiedScore, existingMaxScore)

            val existingMaxLines = existingRows.maxOfOrNull { it.wavesOrLines } ?: 0
            val finalLines = if (finalScore == verifiedScore) maxOf(envelope.totalLinesCleared, existingMaxLines) else existingMaxLines

            val insertPayload = CloudLeaderboardEntry(
                userId = effectiveUserId,
                callsign = envelope.callsign.ifBlank { existingRows.firstOrNull()?.callsign ?: "OPERATIVE" },
                score = finalScore,
                wavesOrLines = finalLines,
                mode = envelope.mode,
                tier = DailyGlitchTier.DIAMOND.name,
                weekId = currentWeekKey,
                verified = isReplayVerified
            )
            
            SupabaseClientProvider.client.from(tableName).upsert(insertPayload)
            Result.success(finalScore)
        } catch (e: Exception) {
            android.util.Log.e("LeaderboardRepo", "Leaderboard submission failed: [${e.javaClass.simpleName}] ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun fetchLeaderboard(
        mode: GameModeType,
        currentUserId: String
    ): Result<Pair<List<CloudLeaderboardEntry>, CloudLeaderboardEntry?>> = fetchLeaderboardForWeek(
        mode = mode,
        currentUserId = currentUserId,
        weekKey = com.example.gridsurge.game.blitz.WeeklyCycleManager.getCurrentWeekKey()
    )

    suspend fun fetchLeaderboardForWeek(
        mode: GameModeType,
        currentUserId: String,
        weekKey: String
    ): Result<Pair<List<CloudLeaderboardEntry>, CloudLeaderboardEntry?>> = withContext(Dispatchers.IO) {
        // Fallback to local offline data if Supabase keys are not yet configured
        if (!SupabaseClientProvider.isConfigured) {
            val offlineData = getMockOfflineLeaderboard(mode, currentUserId)
            return@withContext Result.success(offlineData)
        }

        try {
            val response = SupabaseClientProvider.client.from("leaderboards")
                .select(columns = Columns.ALL) {
                    filter {
                        eq("mode", mode.storageKey)
                        if (weekKey.isNotBlank()) {
                            eq("week_id", weekKey)
                        }
                    }
                    order(column = "score", order = Order.DESCENDING)
                    limit(100)
                }
                .decodeList<CloudLeaderboardEntry>()

            val activeAuthUserId = try {
                SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id ?: ""
            } catch (_: Exception) { "" }

            // Deduplicate entries by unique user_id, keeping the highest score row
            val deduplicated = mutableListOf<CloudLeaderboardEntry>()
            val seenKeys = mutableSetOf<String>()

            for (item in response) {
                val identityKey = if (item.userId.isNotBlank()) item.userId.lowercase() else item.callsign.trim().lowercase()
                if (identityKey.isNotBlank() && seenKeys.add(identityKey)) {
                    deduplicated.add(item)
                }
            }

            var currentUserEntry: CloudLeaderboardEntry? = null
            val rankedEntries = deduplicated.mapIndexed { index, item ->
                val rank = index + 1
                // STRICT RULE: Only mark isCurrentUser = true if activeAuthUserId is non-blank AND matches item.userId
                val isCurrent = activeAuthUserId.isNotBlank() && item.userId == activeAuthUserId

                val tier = when {
                    rank <= 1 -> DailyGlitchTier.GRANDMASTER
                    rank <= 5 -> DailyGlitchTier.MASTER
                    rank <= 20 -> DailyGlitchTier.DIAMOND
                    rank <= 50 -> DailyGlitchTier.GOLD
                    else -> DailyGlitchTier.BRONZE
                }

                val entry = item.copy(
                    rank = rank,
                    tier = tier.name,
                    isCurrentUser = isCurrent
                )
                if (isCurrent && currentUserEntry == null) currentUserEntry = entry
                entry
            }

            // Ensure currentUserEntry matches the exact item in rankedEntries if present
            currentUserEntry = rankedEntries.firstOrNull { it.isCurrentUser } ?: currentUserEntry

            Result.success(Pair(rankedEntries, currentUserEntry))
        } catch (e: Exception) {
            android.util.Log.e("LeaderboardRepo", "Leaderboard fetch error: [${e.javaClass.simpleName}] ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun getMockOfflineLeaderboard(
        mode: GameModeType,
        currentUserId: String
    ): Pair<List<CloudLeaderboardEntry>, CloudLeaderboardEntry?> {
        return Pair(emptyList(), null)
    }

    suspend fun checkWeeklyRolloverSettlement(
        profileManager: com.example.gridsurge.meta.PlayerProfileManager,
        userId: String
    ): List<com.example.gridsurge.meta.WeeklySettlementPayout> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured) return@withContext emptyList()
        val activeAuthUid = try {
            SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id
        } catch (_: Exception) { null }
        if (activeAuthUid.isNullOrBlank()) return@withContext emptyList()
        if (userId.isNotBlank() && userId != activeAuthUid) return@withContext emptyList()

        val payouts = mutableListOf<com.example.gridsurge.meta.WeeklySettlementPayout>()
        val pastWeekKeys = com.example.gridsurge.game.blitz.WeeklyCycleManager.getPastWeekKeys(4)

        for (mode in GameModeType.entries) {
            for (weekKey in pastWeekKeys) {
                if (profileManager.isWeeklyCycleSettled(mode.storageKey, weekKey)) {
                    continue
                }

                val fetchResult = fetchLeaderboardForWeek(mode, activeAuthUid, weekKey)
                if (fetchResult.isFailure) {
                    // Never mark past weeks settled when offline or timed out; retry on next online session
                    continue
                }

                val (entries, userEntry) = fetchResult.getOrNull() ?: Pair(emptyList(), null)
                if (userEntry != null && userEntry.rank > 0 && userEntry.score > 0L) {
                    val payout = profileManager.settleWeeklyCycleReward(
                        modeKey = mode.storageKey,
                        modeDisplayName = mode.displayName,
                        weekKey = weekKey,
                        finalRank = userEntry.rank,
                        userScore = userEntry.score,
                        totalCompetitors = entries.size
                    )
                    if (payout != null) {
                        payouts.add(payout)
                        try {
                            SupabaseClientProvider.client.from("weekly_settlements").upsert(
                                WeeklySettlementRecord(activeAuthUid, mode.storageKey, weekKey, userEntry.rank, payout.starsAwarded, payout.titleUnlocked)
                            )
                        } catch (_: Exception) {}
                    }
                } else {
                    profileManager.markWeeklyCycleSettled(mode.storageKey, weekKey)
                }
            }
        }
        payouts
    }
}
