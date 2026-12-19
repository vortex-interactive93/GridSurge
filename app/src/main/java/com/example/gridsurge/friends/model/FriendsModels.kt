package com.example.gridsurge.friends.model

import com.example.gridsurge.game.clash.network.ClashProfileDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class FriendshipStatus(val wireValue: String) {
    PENDING("pending"),
    ACCEPTED("accepted")
}

enum class CasualDuelRuleset(
    val wireValue: String,
    val label: String,
    val shortBadge: String,
    val durationSec: Int,
    val sabotageMultiplier: Int,
    val description: String
) {
    STANDARD(
        wireValue = "standard",
        label = "STANDARD 90S",
        shortBadge = "STD 90S",
        durationSec = 90,
        sabotageMultiplier = 1,
        description = "90s shared seed • Classic Stasis Jammers & 4x4 Flushes"
    ),
    PURE_SKILL(
        wireValue = "pure_skill",
        label = "PURE SKILL 90S",
        shortBadge = "PURE 90S",
        durationSec = 90,
        sabotageMultiplier = 0,
        description = "90s shared seed • Zero sabotage Jammers — pure scoring race"
    ),
    HYPER_60S(
        wireValue = "hyper_60s",
        label = "HYPER 60S",
        shortBadge = "HYPER 60S",
        durationSec = 60,
        sabotageMultiplier = 2,
        description = "60s rapid sprint • 2x faster Stasis Jammers on 2+ line clears"
    );

    companion object {
        fun fromWire(value: String?): CasualDuelRuleset {
            val clean = value?.trim()?.lowercase()
            return entries.firstOrNull { it.wireValue == clean } ?: STANDARD
        }
    }
}

enum class TacticalPingType(
    val code: String,
    val label: String,
    val icon: String
) {
    UP_FOR_DUEL("up_for_duel", "UP FOR A DUEL?", "⚔"),
    BEAT_MY_GLITCH("beat_my_glitch", "BEAT MY DAILY GLITCH!", "🔥"),
    GG("gg", "GG! WELL PLAYED!", "👏"),
    ONE_MORE("one_more", "ONE MORE MATCH!", "⚡");

    companion object {
        fun fromCode(code: String?): TacticalPingType {
            val clean = code?.trim()?.lowercase()
            return entries.firstOrNull { it.code == clean } ?: UP_FOR_DUEL
        }
    }
}

enum class PresenceActivityStatus(
    val wireValue: String,
    val label: String,
    val isInMatch: Boolean
) {
    IN_HUB("IN_HUB", "IN HUB", false),
    IN_CLASH("IN_CLASH", "IN CLASH", true),
    IN_DAILY_GLITCH("IN_DAILY_GLITCH", "DAILY GLITCH", true),
    IN_MATCH("IN_MATCH", "IN MATCH", true),
    OFFLINE("OFFLINE", "OFFLINE", false);

    companion object {
        fun fromWire(value: String?): PresenceActivityStatus {
            val clean = value?.trim()?.uppercase()
            return entries.firstOrNull { it.wireValue == clean } ?: IN_HUB
        }
    }
}

@Serializable
data class FriendshipDto(
    @SerialName("id") val id: String = "",
    @SerialName("requester_id") val requesterId: String = "",
    @SerialName("addressee_id") val addresseeId: String = "",
    @SerialName("status") val status: String = "pending",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class FriendDuelInviteDto(
    @SerialName("id") val id: String = "",
    @SerialName("room_id") val roomId: String = "",
    @SerialName("sender_id") val senderId: String = "",
    @SerialName("sender_callsign") val senderCallsign: String = "",
    @SerialName("sender_mmr") val senderMmr: Int = 500,
    @SerialName("sender_avatar_key") val senderAvatarKey: String = "avatar_caucasian_male",
    @SerialName("receiver_id") val receiverId: String = "",
    @SerialName("shared_seed") val sharedSeed: Long = 1337L,
    @SerialName("ruleset") val ruleset: String = "standard",
    @SerialName("status") val status: String = "pending",
    @SerialName("start_epoch_ms") val startEpochMs: Long = 0L,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class FriendDuelHistoryDto(
    @SerialName("id") val id: String = "",
    @SerialName("room_id") val roomId: String = "",
    @SerialName("player_a_id") val playerAId: String = "",
    @SerialName("player_b_id") val playerBId: String = "",
    @SerialName("winner_id") val winnerId: String = "",
    @SerialName("player_a_score") val playerAScore: Long = 0L,
    @SerialName("player_b_score") val playerBScore: Long = 0L,
    @SerialName("ruleset") val ruleset: String = "standard",
    @SerialName("created_at") val createdAt: String = ""
)

data class HeadToHeadSummary(
    val wins: Int = 0,
    val losses: Int = 0,
    val currentWinStreak: Int = 0,
    val bestScore: Long = 0L,
    val recentMatches: List<FriendDuelHistoryDto> = emptyList()
)

@Serializable
data class DailySparkDto(
    @SerialName("id") val id: String = "",
    @SerialName("sender_id") val senderId: String = "",
    @SerialName("receiver_id") val receiverId: String = "",
    @SerialName("day_key") val dayKey: String = "",
    @SerialName("claimed") val claimed: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class FriendPingDto(
    @SerialName("id") val id: String = "",
    @SerialName("sender_id") val senderId: String = "",
    @SerialName("sender_callsign") val senderCallsign: String = "",
    @SerialName("receiver_id") val receiverId: String = "",
    @SerialName("ping_code") val pingCode: String = "up_for_duel",
    @SerialName("seen") val seen: Boolean = false,
    @SerialName("created_at") val createdAt: String = ""
)

data class FriendEntry(
    val friendshipId: String,
    val profile: ClashProfileDto
)

data class FriendRequestItem(
    val friendshipId: String,
    val isIncoming: Boolean,
    val profile: ClashProfileDto
)

data class FriendsOverviewState(
    val friends: List<FriendEntry> = emptyList(),
    val incomingRequests: List<FriendRequestItem> = emptyList(),
    val outgoingRequests: List<FriendRequestItem> = emptyList(),
    val incomingDuelInvites: List<FriendDuelInviteDto> = emptyList(),
    val friendUserIds: Set<String> = emptySet(),
    val h2hByFriendId: Map<String, HeadToHeadSummary> = emptyMap(),
    val unclaimedSparksBySenderId: Map<String, DailySparkDto> = emptyMap(),
    val sentSparkReceiverIdsToday: Set<String> = emptySet(),
    val claimedSparksTodayCount: Int = 0,
    val unseenPings: List<FriendPingDto> = emptyList(),
    val isLoading: Boolean = false
)

data class PendingFriendDuelConfig(
    val inviteId: String,
    val roomId: String,
    val sharedSeed: Long,
    val startEpochMs: Long,
    val serverNowMs: Long,
    val rivalProfile: ClashProfileDto,
    val isCasualFriendDuel: Boolean = true,
    val capturedAtMonoMs: Long = 0L,
    val ruleset: CasualDuelRuleset = CasualDuelRuleset.STANDARD,
    val h2hSummary: HeadToHeadSummary? = null
)

/**
 * Process-scoped handoff between Squad / Hub invites and GameScreen Blitz Clash launch.
 */
object FriendDuelSessionHolder {
    @Volatile
    private var pendingConfig: PendingFriendDuelConfig? = null

    fun hasPending(): Boolean = pendingConfig != null

    fun stage(config: PendingFriendDuelConfig) {
        pendingConfig = config
    }

    fun consume(): PendingFriendDuelConfig? {
        val current = pendingConfig
        pendingConfig = null
        return current
    }

    fun clear() {
        pendingConfig = null
    }
}

/**
 * Holds scanned QR / deep-link Terminal IDs (gridsurge://add/GS-XXXX) until MainMenuScreen opens Squad.
 */
object FriendDeepLinkHolder {
    @Volatile
    private var pendingAddCode: String? = null

    fun stage(code: String) {
        if (code.isNotBlank()) {
            pendingAddCode = code.trim()
        }
    }

    fun peek(): String? = pendingAddCode

    fun consume(): String? {
        val code = pendingAddCode
        pendingAddCode = null
        return code
    }
}
