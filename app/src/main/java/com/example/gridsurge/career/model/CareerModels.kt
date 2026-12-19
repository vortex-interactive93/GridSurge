package com.example.gridsurge.career.model

import androidx.compose.ui.graphics.Color

enum class OperativeClearance(
    val level: Int,
    val title: String,
    val badgeLabel: String,
    val primaryColor: Color
) {
    RECRUIT(1, "RECRUIT INITIATE", "CLEARANCE T1", Color(0xFF8FA3BF)),
    OPERATIVE(2, "TACTICAL OPERATIVE", "CLEARANCE T2", Color(0xFF00E5FF)),
    SPECIALIST(3, "SURGE SPECIALIST", "CLEARANCE T3", Color(0xFF00FF66)),
    VANGUARD(4, "GRID VANGUARD", "CLEARANCE T4", Color(0xFFFFB300)),
    OVERLORD(5, "NEURAL OVERLORD", "APEX CLEARANCE", Color(0xFFFF1744))
}

data class OperativeDossierState(
    val callsign: String = "OPERATIVE",
    val uidTag: String = "GS-001-ALPHA",
    val clearance: OperativeClearance = OperativeClearance.RECRUIT,
    val currentLevel: Int = 1,
    val currentXp: Long = 0L,
    val xpForNextLevel: Long = 500L,
    val lifetimeSorties: Int = 0,
    val apexHighScore: Long = 0L,
    val totalGridClears: Int = 0,
    val maxComboMultiplier: Int = 0,
    val combatEfficiencyGrade: String = "UNRANKED"
)

enum class DirectiveCategory(val title: String) {
    ALL("ALL"),
    COMBAT("COMBAT"),
    TACTICAL("TACTICAL"),
    MILESTONES("MILESTONES")
}

data class CareerDirectiveTier(
    val tierLevel: Int,
    val targetProgress: Int,
    val rewardStars: Int
)

data class TieredCareerDirective(
    val id: String,
    val title: String,
    val description: String,
    val category: DirectiveCategory,
    val currentProgress: Int,
    val tiers: List<CareerDirectiveTier>
) {
    fun getActiveTier(claimedTierLevel: Int): CareerDirectiveTier {
        val nextLevel = (claimedTierLevel + 1).coerceAtMost(tiers.size)
        return tiers[nextLevel - 1]
    }

    fun isAllTiersClaimed(claimedTierLevel: Int): Boolean = claimedTierLevel >= tiers.size
}
