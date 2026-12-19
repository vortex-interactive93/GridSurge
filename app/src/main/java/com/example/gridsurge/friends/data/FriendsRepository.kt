package com.example.gridsurge.friends.data

import android.os.SystemClock
import android.util.Log
import com.example.gridsurge.friends.model.CasualDuelRuleset
import com.example.gridsurge.friends.model.DailySparkDto
import com.example.gridsurge.friends.model.FriendDuelHistoryDto
import com.example.gridsurge.friends.model.FriendDuelInviteDto
import com.example.gridsurge.friends.model.FriendEntry
import com.example.gridsurge.friends.model.FriendPingDto
import com.example.gridsurge.friends.model.FriendRequestItem
import com.example.gridsurge.friends.model.FriendsOverviewState
import com.example.gridsurge.friends.model.FriendshipDto
import com.example.gridsurge.friends.model.HeadToHeadSummary
import com.example.gridsurge.friends.model.PendingFriendDuelConfig
import com.example.gridsurge.friends.model.PresenceActivityStatus
import com.example.gridsurge.friends.model.TacticalPingType
import com.example.gridsurge.game.clash.network.ClashProfileDto
import com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry
import com.example.gridsurge.network.SupabaseClientProvider
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject

class FriendsRepository {

    companion object {
        private const val TAG = "FriendsRepo"

        /**
         * Normalizes callsign / terminal ID search text safely for Postgrest ilike queries.
         */
        fun normalizeSearchQuery(raw: String): String {
            return raw.trim().replace("%", "").replace(",", "")
        }

        /**
         * Creates a deterministic unordered pair key so (A, B) and (B, A) map identically.
         */
        fun canonicalPairKey(userA: String, userB: String): Pair<String, String> {
            return if (userA <= userB) userA to userB else userB to userA
        }

        /**
         * Filters a leaderboard list to accepted friends + current user and re-ranks #1..#N cleanly.
         */
        fun filterAndRankForFriends(
            entries: List<CloudLeaderboardEntry>,
            friendUserIds: Set<String>,
            currentUserId: String
        ): List<CloudLeaderboardEntry> {
            val allowedIds = buildSet {
                addAll(friendUserIds)
                if (currentUserId.isNotBlank()) add(currentUserId)
            }
            return entries
                .filter { entry -> entry.isCurrentUser || (entry.userId.isNotBlank() && entry.userId in allowedIds) }
                .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        }

        /**
         * Converts verbose supabase-kt HTTP/Rest exceptions (which can contain request URLs & headers)
         * into short, safe user-facing messages.
         */
        fun sanitizeErrorMessage(error: Throwable, fallback: String): String {
            val raw = (error.message ?: "").trim()
            val lower = raw.lowercase()
            return when {
                "duplicate key" in lower || "23505" in lower ->
                    "Request or link already exists — check Requests."
                "row-level security" in lower || "42501" in lower ->
                    "Session check failed — please sign in again."
                "unauthorized" in lower || "sign in required" in lower ->
                    "Please link/sign in to an account first."
                "unable to resolve host" in lower || "timeout" in lower || "connect" in lower ->
                    "Network uplink unavailable — check your connection."
                raw.isBlank() || "headers:" in lower || "https://" in lower ->
                    raw.lineSequence().firstOrNull()?.take(90)?.takeIf { "https://" !in it.lowercase() } ?: fallback
                else -> raw.lineSequence().firstOrNull()?.take(90) ?: fallback
            }
        }

        /**
         * Returns true when a friend profile sent a presence heartbeat within the last 90 seconds.
         */
        fun isProfileOnline(lastSeenMs: Long, nowUtcMs: Long = System.currentTimeMillis()): Boolean {
            if (lastSeenMs <= 0L) return false
            val delta = nowUtcMs - lastSeenMs
            return delta in 0L..90_000L
        }

        /**
         * Compact score formatting so narrow-screen friend cards never clip stats.
         */
        fun formatCompactScore(score: Long): String {
            return when {
                score >= 1_000_000L -> {
                    val mVal = String.format(Locale.US, "%.1f", score / 1_000_000.0).removeSuffix(".0")
                    "${mVal}M"
                }
                score >= 1_000L -> {
                    val kVal = String.format(Locale.US, "%.1f", score / 1_000.0).removeSuffix(".0")
                    "${kVal}K"
                }
                else -> score.toString()
            }
        }

        /**
         * Computes remaining milliseconds until duel start using server epoch delta minus
         * elapsed monotonic navigation time since the RPC response was received.
         */
        fun computeSynchronizedRemainingMs(
            startEpochMs: Long,
            serverNowMs: Long,
            capturedAtMonoMs: Long,
            currentMonoMs: Long,
            isCasualFriendDuel: Boolean,
            fallbackNowWallMs: Long = System.currentTimeMillis()
        ): Long {
            return if (startEpochMs > 0L && serverNowMs > 0L) {
                val rawRemaining = startEpochMs - serverNowMs
                val elapsedSinceCapture = if (capturedAtMonoMs > 0L && currentMonoMs >= capturedAtMonoMs) {
                    currentMonoMs - capturedAtMonoMs
                } else {
                    0L
                }
                val adjusted = rawRemaining - elapsedSinceCapture
                if (isCasualFriendDuel) {
                    adjusted.coerceIn(1200L, 8000L)
                } else {
                    adjusted.coerceIn(3000L, 8000L)
                }
            } else if (startEpochMs > 0L) {
                val diff = startEpochMs - fallbackNowWallMs
                if (diff in 1500L..10_000L) diff else 5000L
            } else {
                5000L
            }
        }

        fun currentUtcDayKey(nowUtcMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date(nowUtcMs))
        }

        fun resolvePresenceStatus(
            lastSeenMs: Long,
            activityStatus: String,
            nowUtcMs: Long = System.currentTimeMillis()
        ): PresenceActivityStatus {
            if (!isProfileOnline(lastSeenMs, nowUtcMs)) return PresenceActivityStatus.OFFLINE
            return PresenceActivityStatus.fromWire(activityStatus)
        }

        fun computeHeadToHeadSummary(
            myUserId: String,
            rivalUserId: String,
            history: List<FriendDuelHistoryDto>
        ): HeadToHeadSummary {
            val matches = history.filter {
                (it.playerAId == myUserId && it.playerBId == rivalUserId) ||
                    (it.playerAId == rivalUserId && it.playerBId == myUserId)
            }
            if (matches.isEmpty()) return HeadToHeadSummary()

            var wins = 0
            var losses = 0
            var bestScore = 0L
            var streak = 0
            var streakBroken = false

            for (row in matches) {
                val myScore = if (row.playerAId == myUserId) row.playerAScore else row.playerBScore
                if (myScore > bestScore) bestScore = myScore
                val won = row.winnerId == myUserId
                if (won) {
                    wins++
                    if (!streakBroken) streak++
                } else {
                    losses++
                    streakBroken = true
                }
            }
            return HeadToHeadSummary(
                wins = wins,
                losses = losses,
                currentWinStreak = streak,
                bestScore = bestScore,
                recentMatches = matches.take(5)
            )
        }

        fun extractTerminalIdFromDeepLink(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return null
            val candidate = trimmed
                .substringAfter("gridsurge://add/", trimmed)
                .substringBefore("?")
                .substringBefore("/")
                .trim()
                .uppercase()
            val match = Regex("#?(GS-[A-Z0-9]{3,10})").find(candidate) ?: return null
            return "#${match.groupValues[1]}"
        }
    }

    private fun currentAuthenticatedUid(): String? {
        return try {
            SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchOperatives(
        rawQuery: String,
        myUserId: String
    ): Result<List<ClashProfileDto>> = withContext(Dispatchers.IO) {
        val clean = normalizeSearchQuery(rawQuery)
        if (clean.length < 2) return@withContext Result.success(emptyList())
        if (!SupabaseClientProvider.isConfigured) return@withContext Result.success(emptyList())

        try {
            val authUid = currentAuthenticatedUid() ?: myUserId
            val results = SupabaseClientProvider.client.from("clash_profiles")
                .select {
                    filter {
                        or {
                            ilike("callsign", "%$clean%")
                            ilike("terminal_id", "%$clean%")
                        }
                    }
                    order("rating_mmr", Order.DESCENDING)
                    limit(20)
                }
                .decodeList<ClashProfileDto>()
                .filter { it.userId.isNotBlank() && it.userId != authUid && it.callsign.isNotBlank() }

            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "searchOperatives failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchFriendsOverview(myUserId: String): Result<FriendsOverviewState> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured) {
            return@withContext Result.success(FriendsOverviewState())
        }
        val authUid = currentAuthenticatedUid()
        if (authUid.isNullOrBlank()) {
            return@withContext Result.success(FriendsOverviewState())
        }

        try {
            val rows = SupabaseClientProvider.client.from("friendships")
                .select {
                    filter {
                        or {
                            eq("requester_id", authUid)
                            eq("addressee_id", authUid)
                        }
                    }
                }
                .decodeList<FriendshipDto>()

            val otherUserIds = rows.mapNotNull { row ->
                when (authUid) {
                    row.requesterId -> row.addresseeId
                    row.addresseeId -> row.requesterId
                    else -> null
                }
            }.distinct()

            val profilesById = if (otherUserIds.isNotEmpty()) {
                SupabaseClientProvider.client.from("clash_profiles")
                    .select {
                        filter {
                            isIn("user_id", otherUserIds)
                        }
                    }
                    .decodeList<ClashProfileDto>()
                    .associateBy { it.userId }
            } else {
                emptyMap()
            }

            val friends = mutableListOf<FriendEntry>()
            val incoming = mutableListOf<FriendRequestItem>()
            val outgoing = mutableListOf<FriendRequestItem>()
            val friendIds = mutableSetOf<String>()

            for (row in rows) {
                val otherId = if (row.requesterId == authUid) row.addresseeId else row.requesterId
                val profile = profilesById[otherId] ?: ClashProfileDto(userId = otherId, callsign = "OPERATIVE")
                when (row.status) {
                    "accepted" -> {
                        friends.add(FriendEntry(friendshipId = row.id, profile = profile))
                        friendIds.add(otherId)
                    }
                    "pending" -> {
                        if (row.addresseeId == authUid) {
                            incoming.add(FriendRequestItem(row.id, isIncoming = true, profile = profile))
                        } else {
                            outgoing.add(FriendRequestItem(row.id, isIncoming = false, profile = profile))
                        }
                    }
                }
            }

            val invites = try {
                SupabaseClientProvider.client.from("clash_friend_invites")
                    .select {
                        filter {
                            eq("receiver_id", authUid)
                            eq("status", "pending")
                        }
                        order("created_at", Order.DESCENDING)
                        limit(10)
                    }
                    .decodeList<FriendDuelInviteDto>()
            } catch (_: Exception) {
                emptyList()
            }

            val duelHistory = runCatching {
                SupabaseClientProvider.client.from("friend_duel_history")
                    .select {
                        filter {
                            or {
                                eq("player_a_id", authUid)
                                eq("player_b_id", authUid)
                            }
                        }
                        order("created_at", Order.DESCENDING)
                        limit(100)
                    }
                    .decodeList<FriendDuelHistoryDto>()
            }.getOrDefault(emptyList())

            val h2hMap = friends.associate { friend ->
                friend.profile.userId to computeHeadToHeadSummary(authUid, friend.profile.userId, duelHistory)
            }

            val todayKey = currentUtcDayKey()
            val todaySparks = runCatching {
                SupabaseClientProvider.client.from("friend_daily_sparks")
                    .select {
                        filter {
                            eq("day_key", todayKey)
                            or {
                                eq("sender_id", authUid)
                                eq("receiver_id", authUid)
                            }
                        }
                    }
                    .decodeList<DailySparkDto>()
            }.getOrDefault(emptyList())

            val unclaimedBySender = todaySparks
                .filter { it.receiverId == authUid && !it.claimed }
                .associateBy { it.senderId }
            val sentReceiverIds = todaySparks
                .filter { it.senderId == authUid }
                .map { it.receiverId }
                .toSet()
            val claimedCount = todaySparks.count { it.receiverId == authUid && it.claimed }

            val pings = runCatching {
                SupabaseClientProvider.client.from("friend_pings")
                    .select {
                        filter {
                            eq("receiver_id", authUid)
                            eq("seen", false)
                        }
                        order("created_at", Order.DESCENDING)
                        limit(10)
                    }
                    .decodeList<FriendPingDto>()
            }.getOrDefault(emptyList())

            Result.success(
                FriendsOverviewState(
                    friends = friends.sortedByDescending { it.profile.ratingMmr },
                    incomingRequests = incoming,
                    outgoingRequests = outgoing,
                    incomingDuelInvites = invites,
                    friendUserIds = friendIds,
                    h2hByFriendId = h2hMap,
                    unclaimedSparksBySenderId = unclaimedBySender,
                    sentSparkReceiverIdsToday = sentReceiverIds,
                    claimedSparksTodayCount = claimedCount,
                    unseenPings = pings,
                    isLoading = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "fetchFriendsOverview failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun fetchFriendUserIds(myUserId: String): Set<String> {
        return fetchFriendsOverview(myUserId).getOrNull()?.friendUserIds ?: emptySet()
    }

    suspend fun sendFriendRequest(myUserId: String, targetUserId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured) return@withContext Result.failure(IllegalStateException("Cloud offline"))
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        if (authUid == targetUserId) return@withContext Result.failure(IllegalArgumentException("Cannot add yourself"))

        try {
            val payload = buildJsonObject {
                put("requester_id", authUid)
                put("addressee_id", targetUserId)
                put("status", "pending")
            }
            SupabaseClientProvider.client.from("friendships").insert(payload)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "sendFriendRequest failed: ${e.message}")
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Unable to send friend request.")))
        }
    }

    suspend fun acceptFriendRequest(friendshipId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured || friendshipId.isBlank()) return@withContext Result.failure(IllegalStateException("Invalid request"))
        try {
            SupabaseClientProvider.client.from("friendships").update(
                { set("status", "accepted") }
            ) {
                filter { eq("id", friendshipId) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "acceptFriendRequest failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun removeOrDeclineFriendship(friendshipId: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured || friendshipId.isBlank()) return@withContext Result.failure(IllegalStateException("Invalid ID"))
        try {
            SupabaseClientProvider.client.from("friendships").delete {
                filter { eq("id", friendshipId) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "removeOrDeclineFriendship failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun sendDuelInvite(
        senderCallsign: String,
        senderMmr: Int,
        senderAvatarKey: String,
        receiverId: String,
        ruleset: CasualDuelRuleset = CasualDuelRuleset.STANDARD
    ): Result<FriendDuelInviteDto> = withContext(Dispatchers.IO) {
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        try {
            val raw = SupabaseClientProvider.client.postgrest.rpc(
                function = "create_friend_clash_invite",
                parameters = buildJsonObject {
                    put("p_sender_id", authUid)
                    put("p_sender_callsign", senderCallsign.ifBlank { "OPERATIVE" })
                    put("p_sender_mmr", senderMmr.coerceAtLeast(500))
                    put("p_sender_avatar_key", senderAvatarKey.ifBlank { "avatar_caucasian_male" })
                    put("p_receiver_id", receiverId)
                    put("p_ruleset", ruleset.wireValue)
                }
            ).data
            val json = JSONObject(raw)
            val invite = FriendDuelInviteDto(
                id = json.optString("invite_id"),
                roomId = json.optString("room_id"),
                senderId = authUid,
                senderCallsign = senderCallsign,
                senderMmr = senderMmr,
                senderAvatarKey = senderAvatarKey,
                receiverId = receiverId,
                sharedSeed = json.optLong("shared_seed", 1337L),
                ruleset = json.optString("ruleset", ruleset.wireValue),
                status = json.optString("status", "pending")
            )
            Result.success(invite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "sendDuelInvite failed: ${e.message}")
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Unable to send casual duel invite.")))
        }
    }

    suspend fun pollDuelInviteStatus(
        inviteId: String,
        rivalProfile: ClashProfileDto
    ): Result<Pair<String, PendingFriendDuelConfig?>> = withContext(Dispatchers.IO) {
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        try {
            val raw = SupabaseClientProvider.client.postgrest.rpc(
                function = "get_friend_clash_invite_status",
                parameters = buildJsonObject {
                    put("p_invite_id", inviteId)
                    put("p_user_id", authUid)
                }
            ).data
            val json = JSONObject(raw)
            val status = json.optString("status", "pending")
            if (status == "accepted") {
                val h2h = fetchPairHeadToHead(authUid, rivalProfile.userId)
                val cfg = PendingFriendDuelConfig(
                    inviteId = json.optString("invite_id"),
                    roomId = json.optString("room_id"),
                    sharedSeed = json.optLong("shared_seed", 1337L),
                    startEpochMs = json.optLong("start_epoch_ms", 0L),
                    serverNowMs = json.optLong("server_now_ms", 0L),
                    rivalProfile = rivalProfile,
                    isCasualFriendDuel = true,
                    capturedAtMonoMs = SystemClock.elapsedRealtime(),
                    ruleset = CasualDuelRuleset.fromWire(json.optString("ruleset", "standard")),
                    h2hSummary = h2h
                )
                return@withContext Result.success("accepted" to cfg)
            }
            Result.success(status to null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "pollDuelInviteStatus failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun acceptDuelInvite(invite: FriendDuelInviteDto): Result<PendingFriendDuelConfig> = withContext(Dispatchers.IO) {
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        try {
            val raw = SupabaseClientProvider.client.postgrest.rpc(
                function = "accept_friend_clash_invite",
                parameters = buildJsonObject {
                    put("p_invite_id", invite.id)
                    put("p_receiver_id", authUid)
                }
            ).data
            val json = JSONObject(raw)
            val status = json.optString("status", "not_found")
            if (status != "accepted") {
                return@withContext Result.failure(IllegalStateException("Invite expired or $status"))
            }

            val senderProfile = try {
                SupabaseClientProvider.client.from("clash_profiles")
                    .select { filter { eq("user_id", invite.senderId) } }
                    .decodeSingleOrNull<ClashProfileDto>()
            } catch (_: Exception) {
                null
            } ?: ClashProfileDto(
                userId = invite.senderId,
                callsign = invite.senderCallsign,
                ratingMmr = invite.senderMmr,
                avatarId = invite.senderAvatarKey
            )

            val h2h = fetchPairHeadToHead(authUid, senderProfile.userId)

            Result.success(
                PendingFriendDuelConfig(
                    inviteId = json.optString("invite_id"),
                    roomId = json.optString("room_id"),
                    sharedSeed = json.optLong("shared_seed", invite.sharedSeed),
                    startEpochMs = json.optLong("start_epoch_ms", 0L),
                    serverNowMs = json.optLong("server_now_ms", 0L),
                    rivalProfile = senderProfile,
                    isCasualFriendDuel = true,
                    capturedAtMonoMs = SystemClock.elapsedRealtime(),
                    ruleset = CasualDuelRuleset.fromWire(json.optString("ruleset", invite.ruleset)),
                    h2hSummary = h2h
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "acceptDuelInvite failed: ${e.message}")
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Invite expired or unavailable.")))
        }
    }

    suspend fun updateDuelInviteStatus(inviteId: String, newStatus: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured || inviteId.isBlank()) return@withContext Result.success(Unit)
        try {
            SupabaseClientProvider.client.from("clash_friend_invites").update(
                { set("status", newStatus) }
            ) {
                filter { eq("id", inviteId) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "updateDuelInviteStatus failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updatePresenceHeartbeat(
        activityStatus: String = PresenceActivityStatus.IN_HUB.wireValue,
        equippedSkinId: String? = null
    ): Unit = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured) return@withContext
        val authUid = currentAuthenticatedUid() ?: return@withContext
        val richOk = runCatching {
            SupabaseClientProvider.client.from("clash_profiles").update(
                {
                    set("last_seen_ms", System.currentTimeMillis())
                    set("activity_status", activityStatus)
                    if (!equippedSkinId.isNullOrBlank()) {
                        set("equipped_skin_id", equippedSkinId)
                    }
                }
            ) {
                filter { eq("user_id", authUid) }
            }
        }.isSuccess
        if (!richOk) {
            runCatching {
                SupabaseClientProvider.client.from("clash_profiles").update(
                    { set("last_seen_ms", System.currentTimeMillis()) }
                ) {
                    filter { eq("user_id", authUid) }
                }
            }
        }
    }

    private suspend fun fetchPairHeadToHead(myUid: String, rivalUid: String): HeadToHeadSummary? {
        if (myUid.isBlank() || rivalUid.isBlank()) return null
        return runCatching {
            val history = SupabaseClientProvider.client.from("friend_duel_history")
                .select {
                    filter {
                        or {
                            eq("player_a_id", myUid)
                            eq("player_b_id", myUid)
                        }
                    }
                    order("created_at", Order.DESCENDING)
                    limit(40)
                }
                .decodeList<FriendDuelHistoryDto>()
            computeHeadToHeadSummary(myUid, rivalUid, history)
        }.getOrNull()
    }

    suspend fun recordFriendDuelResult(
        roomId: String,
        myUserId: String,
        rivalUserId: String,
        winnerId: String,
        myScore: Long,
        rivalScore: Long,
        ruleset: CasualDuelRuleset
    ): Unit = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured || roomId.isBlank() || rivalUserId.isBlank()) return@withContext
        val authUid = currentAuthenticatedUid() ?: myUserId
        val (aId, bId) = canonicalPairKey(authUid, rivalUserId)
        val (aScore, bScore) = if (aId == authUid) myScore to rivalScore else rivalScore to myScore
        runCatching {
            SupabaseClientProvider.client.postgrest.rpc(
                function = "record_friend_duel_result",
                parameters = buildJsonObject {
                    put("p_room_id", roomId)
                    put("p_player_a_id", aId)
                    put("p_player_b_id", bId)
                    put("p_winner_id", winnerId)
                    put("p_player_a_score", aScore.coerceAtLeast(0L))
                    put("p_player_b_score", bScore.coerceAtLeast(0L))
                    put("p_ruleset", ruleset.wireValue)
                }
            )
        }
    }

    suspend fun sendDailySpark(targetUserId: String): Result<String> = withContext(Dispatchers.IO) {
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        try {
            val raw = SupabaseClientProvider.client.postgrest.rpc(
                function = "send_daily_friend_spark",
                parameters = buildJsonObject {
                    put("p_sender_id", authUid)
                    put("p_receiver_id", targetUserId)
                    put("p_day_key", currentUtcDayKey())
                }
            ).data
            val status = JSONObject(raw).optString("status", "sent")
            Result.success(status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Unable to send daily spark.")))
        }
    }

    suspend fun claimDailySpark(sparkId: String): Result<Int> = withContext(Dispatchers.IO) {
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        try {
            val raw = SupabaseClientProvider.client.postgrest.rpc(
                function = "claim_daily_friend_spark",
                parameters = buildJsonObject {
                    put("p_spark_id", sparkId)
                    put("p_receiver_id", authUid)
                    put("p_day_key", currentUtcDayKey())
                }
            ).data
            val json = JSONObject(raw)
            val status = json.optString("status", "not_found")
            val stars = json.optInt("stars", 0)
            when (status) {
                "claimed" -> Result.success(stars.coerceAtLeast(10))
                "daily_cap_reached" -> Result.failure(IllegalStateException("Daily Spark cap (5/day) reached!"))
                else -> Result.failure(IllegalStateException("Spark already claimed."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Unable to claim spark.")))
        }
    }

    suspend fun sendTacticalPing(
        senderCallsign: String,
        receiverId: String,
        pingType: TacticalPingType
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val authUid = currentAuthenticatedUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
        try {
            val payload = buildJsonObject {
                put("sender_id", authUid)
                put("sender_callsign", senderCallsign.ifBlank { "OPERATIVE" })
                put("receiver_id", receiverId)
                put("ping_code", pingType.code)
                put("seen", false)
            }
            SupabaseClientProvider.client.from("friend_pings").insert(payload)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Unable to send ping.")))
        }
    }

    suspend fun markPingSeen(pingId: String): Unit = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured || pingId.isBlank()) return@withContext
        runCatching {
            SupabaseClientProvider.client.from("friend_pings").update(
                { set("seen", true) }
            ) {
                filter { eq("id", pingId) }
            }
        }
    }

    suspend fun fetchOperativeProfile(userId: String): Result<ClashProfileDto?> = withContext(Dispatchers.IO) {
        if (!SupabaseClientProvider.isConfigured || userId.isBlank()) return@withContext Result.success(null)
        try {
            val dto = SupabaseClientProvider.client.from("clash_profiles")
                .select { filter { eq("user_id", userId) } }
                .decodeSingleOrNull<ClashProfileDto>()
            Result.success(dto)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(sanitizeErrorMessage(e, "Unable to load dossier.")))
        }
    }
}
