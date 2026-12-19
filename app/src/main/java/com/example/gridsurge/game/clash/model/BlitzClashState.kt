package com.example.gridsurge.game.clash.model

enum class ClashDuelStatus {
    COUNTDOWN,
    ACTIVE_COMBAT,
    SUDDEN_DEATH,       // Score delta within 1,000 pts with < 15s remaining
    MATCH_OVER
}

enum class LeadShiftEvent {
    NONE,
    LEAD_GAINED,        // Transitioned from negative to positive delta
    LEAD_LOST           // Transitioned from positive to negative delta
}

enum class SabotageType(val durationMs: Long, val warningWindowMs: Long) {
    TRAY_EMP_LOCK(durationMs = 1500L, warningWindowMs = 1500L),
    CORRUPTED_SLAG_INJECTION(durationMs = 0L, warningWindowMs = 1200L),
    GRAVITY_WELL_PULL(durationMs = 2000L, warningWindowMs = 1500L)
}

enum class SabotageStatus {
    IDLE,
    TELEGRAPHING,  // Active warning window; can be neutralized by player line clears
    IMPACTED,      // Active lockdown/debuff
    DEFUSED        // Successfully counter-cleared
}

data class IncomingSabotageThreat(
    val type: SabotageType = SabotageType.TRAY_EMP_LOCK,
    var timeRemainingMs: Long = 0L,
    var targetSlot: Int = -1,
    var status: SabotageStatus = SabotageStatus.IDLE
) {
    val isCounterable: Boolean get() = status == SabotageStatus.TELEGRAPHING
}

data class RivalCombatant(
    val rivalId: String = "",
    val callsign: String = "PHANTOM_X",
    val tierTitle: String = "BRONZE",
    val currentMmr: Int = 500,
    val nextTierMmr: Int = 1100,
    val prevTierMmr: Int = 500,
    val targetScore: Long = 18500L,
    val avgPpm: Int = 30,
    val avatarKey: String = "avatar_asian_female",
    val equippedBadgeIds: List<String> = emptyList(),
    val victories: Int = 0,
    val defeats: Int = 0,
    val level: Int = 1
)

data class ClashArenaSnapshot(
    val playerScore: Long = 0L,
    val rivalScore: Long = 0L,
    val scoreDelta: Long = 0L,              // Positive = Player leads, Negative = Behind
    val secondsRemaining: Float = 90.0f,
    val playerFeverActive: Boolean = false,
    val rivalFeverActive: Boolean = false,
    val playerPpm: Int = 0,
    val rivalPpm: Int = 0,
    val tugOfWarRatio: Float = 0.5f,        // 0.0 (Rival dominating) to 1.0 (Player dominating)
    val duelStatus: ClashDuelStatus = ClashDuelStatus.ACTIVE_COMBAT,
    val lastLeadEvent: LeadShiftEvent = LeadShiftEvent.NONE
)

data class ClashMmrSettlement(
    val isVictory: Boolean,
    val startMmr: Int,
    val mmrDelta: Int,
    val finalMmr: Int,
    val prevTierMmr: Int,
    val nextTierMmr: Int,
    val currentTierName: String,
    val nextTierName: String,
    val finalPlayerScore: Long,
    val finalRivalScore: Long,
    val starsBounty: Int,
    val rival: RivalCombatant
)
