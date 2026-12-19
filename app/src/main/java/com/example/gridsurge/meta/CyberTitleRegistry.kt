package com.example.gridsurge.meta

import androidx.compose.ui.graphics.Color

enum class TitleRarity(
    val color: Color,
    val displayName: String
) {
    COMMON(Color(0xFF00E5FF), "COMMON"),
    RARE(Color(0xFFFFD600), "RARE"),
    EPIC(Color(0xFFE040FB), "EPIC"),
    LEGENDARY(Color(0xFFFF9100), "LEGENDARY"),
    MYTHIC(Color(0xFF00FF66), "MYTHIC")
}

data class CyberTitleSpec(
    val id: String,
    val name: String,
    val rarity: TitleRarity,
    val description: String,
    val directive: String,
    val targetProgress: Int,
    val computeProgress: (PlayerProfileManager) -> Int,
    val isUnlocked: (PlayerProfileManager) -> Boolean
)

object CyberTitleRegistry {

    val GRID_INITIATE = CyberTitleSpec(
        id = "GRID_INITIATE",
        name = "GRID INITIATE",
        rarity = TitleRarity.COMMON,
        description = "Operative initialized on the Cyber Grid network.",
        directive = "Assigned upon network initialization.",
        targetProgress = 1,
        computeProgress = { 1 },
        isUnlocked = { true }
    )

    val ARENA_CHALLENGER = CyberTitleSpec(
        id = "ARENA_CHALLENGER",
        name = "ARENA CHALLENGER",
        rarity = TitleRarity.COMMON,
        description = "Entered the arena for live tactical PvP combat.",
        directive = "Complete 1 Clash match.",
        targetProgress = 1,
        computeProgress = { pm -> pm.clashWins.value + pm.clashLosses.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("ARENA CHALLENGER") ||
                    (pm.clashWins.value + pm.clashLosses.value) >= 1
        }
    )

    val FIRST_BLOOD = CyberTitleSpec(
        id = "FIRST_BLOOD",
        name = "FIRST BLOOD",
        rarity = TitleRarity.COMMON,
        description = "Claimed initial victory in Clash combat.",
        directive = "Win 1 Clash match.",
        targetProgress = 1,
        computeProgress = { pm -> pm.clashWins.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("FIRST BLOOD") || pm.clashWins.value >= 1
        }
    )

    val LINE_BREAKER = CyberTitleSpec(
        id = "LINE_BREAKER",
        name = "LINE BREAKER",
        rarity = TitleRarity.COMMON,
        description = "Demonstrated core structural grid clearance skills.",
        directive = "Clear 100 total lines across all modes.",
        targetProgress = 100,
        computeProgress = { pm -> pm.totalLinesCleared.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("LINE BREAKER") || pm.totalLinesCleared.value >= 100
        }
    )

    val COMBO_ARCHITECT = CyberTitleSpec(
        id = "COMBO_ARCHITECT",
        name = "COMBO ARCHITECT",
        rarity = TitleRarity.RARE,
        description = "Constructed sustained energy cascades under fire.",
        directive = "Reach a 5x Combo multiplier.",
        targetProgress = 5,
        computeProgress = { pm -> pm.maxCombo.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("COMBO ARCHITECT") || pm.maxCombo.value >= 5
        }
    )

    val DUELIST = CyberTitleSpec(
        id = "DUELIST",
        name = "DUELIST",
        rarity = TitleRarity.RARE,
        description = "Proven contender in 1v1 Clash engagements.",
        directive = "Achieve 5 Clash victories.",
        targetProgress = 5,
        computeProgress = { pm -> pm.clashWins.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("DUELIST") || pm.clashWins.value >= 5
        }
    )

    val STREAK_RUNNER = CyberTitleSpec(
        id = "STREAK_RUNNER",
        name = "STREAK RUNNER",
        rarity = TitleRarity.RARE,
        description = "Maintained operational momentum through multiple victories.",
        directive = "Achieve a 3-Win Streak in Clash.",
        targetProgress = 3,
        computeProgress = { pm -> maxOf(pm.clashWinStreak.value, pm.bestClashWinStreak.value) },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("STREAK RUNNER") ||
                    maxOf(pm.clashWinStreak.value, pm.bestClashWinStreak.value) >= 3
        }
    )

    val GLITCH_HUNTER = CyberTitleSpec(
        id = "GLITCH_HUNTER",
        name = "GLITCH HUNTER",
        rarity = TitleRarity.RARE,
        description = "Purged systemic anomalies from the neural grid.",
        directive = "Complete 3 Daily Glitch simulations.",
        targetProgress = 3,
        computeProgress = { pm -> pm.glitchSeedsCompleted.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("GLITCH HUNTER") || pm.glitchSeedsCompleted.value >= 3
        }
    )

    val DECA_SURGE = CyberTitleSpec(
        id = "DECA_SURGE",
        name = "DECA SURGE",
        rarity = TitleRarity.EPIC,
        description = "Mastered catastrophic 10x overdrive cascades.",
        directive = "Reach a 10x Overdrive combo streak.",
        targetProgress = 10,
        computeProgress = { pm -> pm.maxCombo.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("DECA SURGE") || pm.maxCombo.value >= 10
        }
    )

    val CLUTCH_EXECUTIONER = CyberTitleSpec(
        id = "CLUTCH_EXECUTIONER",
        name = "CLUTCH EXECUTIONER",
        rarity = TitleRarity.EPIC,
        description = "Executed high-stakes reversals under extreme pressure.",
        directive = "Trigger Fever activation or secure a Clutch victory.",
        targetProgress = 1,
        computeProgress = { pm -> maxOf(pm.feverActivations.value, if (pm.clashWins.value >= 1) 1 else 0) },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("CLUTCH EXECUTIONER") ||
                    pm.feverActivations.value >= 1 ||
                    pm.clashWins.value >= 1
        }
    )

    val BLITZ_VETERAN = CyberTitleSpec(
        id = "BLITZ_VETERAN",
        name = "BLITZ VETERAN",
        rarity = TitleRarity.EPIC,
        description = "Dominated 15 high-speed tactical Clash matches.",
        directive = "Achieve 15 Clash victories.",
        targetProgress = 15,
        computeProgress = { pm -> pm.clashWins.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("BLITZ VETERAN") || pm.clashWins.value >= 15
        }
    )

    val PLATINUM_VANGUARD = CyberTitleSpec(
        id = "PLATINUM_VANGUARD",
        name = "PLATINUM VANGUARD",
        rarity = TitleRarity.EPIC,
        description = "Ascended to the high-tier elite division ladder.",
        directive = "Reach 1,700+ Ranked Rating MMR.",
        targetProgress = 1700,
        computeProgress = { pm -> pm.ratingPoints.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("PLATINUM VANGUARD") || pm.ratingPoints.value >= 1700
        }
    )

    val ZERO_MERCY = CyberTitleSpec(
        id = "ZERO_MERCY",
        name = "ZERO MERCY",
        rarity = TitleRarity.LEGENDARY,
        description = "Executed an absolute zero-damage flawless domination.",
        directive = "Earn 5 Perfect Stars or achieve a 4+ Win Streak.",
        targetProgress = 5,
        computeProgress = { pm -> maxOf(pm.perfectStarsCount.value, pm.bestClashWinStreak.value) },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("ZERO MERCY") ||
                    pm.perfectStarsCount.value >= 5 ||
                    pm.bestClashWinStreak.value >= 4
        }
    )

    val UNSTOPPABLE_FORCE = CyberTitleSpec(
        id = "UNSTOPPABLE_FORCE",
        name = "UNSTOPPABLE FORCE",
        rarity = TitleRarity.LEGENDARY,
        description = "Steamrolled through 5 consecutive Clash rivals.",
        directive = "Achieve a 5-Win Streak in Clash.",
        targetProgress = 5,
        computeProgress = { pm -> maxOf(pm.clashWinStreak.value, pm.bestClashWinStreak.value) },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("UNSTOPPABLE FORCE") ||
                    maxOf(pm.clashWinStreak.value, pm.bestClashWinStreak.value) >= 5
        }
    )

    val BLITZ_WARLORD = CyberTitleSpec(
        id = "BLITZ_WARLORD",
        name = "BLITZ WARLORD",
        rarity = TitleRarity.LEGENDARY,
        description = "Conquered 30 Clash arenas in high-velocity combat.",
        directive = "Achieve 30 Clash victories.",
        targetProgress = 30,
        computeProgress = { pm -> pm.clashWins.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("BLITZ WARLORD") || pm.clashWins.value >= 30
        }
    )

    val DIAMOND_SENTINEL = CyberTitleSpec(
        id = "DIAMOND_SENTINEL",
        name = "DIAMOND SENTINEL",
        rarity = TitleRarity.LEGENDARY,
        description = "Achieved pinnacle status in the Diamond competitive division.",
        directive = "Reach 2,000+ Ranked Rating MMR.",
        targetProgress = 2000,
        computeProgress = { pm -> pm.ratingPoints.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("DIAMOND SENTINEL") || pm.ratingPoints.value >= 2000
        }
    )

    val APEX_SOVEREIGN = CyberTitleSpec(
        id = "APEX_SOVEREIGN",
        name = "APEX SOVEREIGN",
        rarity = TitleRarity.MYTHIC,
        description = "Reigned supreme at the apex of the global Ranked Ladder.",
        directive = "Reach 2,300+ Ranked Rating MMR.",
        targetProgress = 2300,
        computeProgress = { pm -> pm.ratingPoints.value },
        isUnlocked = { pm ->
            pm.unlockedTitles.value.contains("APEX SOVEREIGN") || pm.ratingPoints.value >= 2300
        }
    )

    val THE_UNTOUCHABLE = CyberTitleSpec(
        id = "THE_UNTOUCHABLE",
        name = "THE UNTOUCHABLE",
        rarity = TitleRarity.MYTHIC,
        description = "Legendary operative with overwhelming Win Rate dominance.",
        directive = "Maintain 70%+ Win Rate across 15+ Clash matches.",
        targetProgress = 70,
        computeProgress = { pm ->
            val wins = pm.clashWins.value
            val total = wins + pm.clashLosses.value
            if (total == 0) 0 else ((wins.toFloat() / total) * 100).toInt()
        },
        isUnlocked = { pm ->
            val wins = pm.clashWins.value
            val total = wins + pm.clashLosses.value
            pm.unlockedTitles.value.contains("THE UNTOUCHABLE") ||
                    (total >= 15 && (wins.toFloat() / total) >= 0.70f)
        }
    )

    val CIRCUIT_RUNNER = CyberTitleSpec(
        id = "CIRCUIT_RUNNER",
        name = "CIRCUIT RUNNER",
        rarity = TitleRarity.COMMON,
        description = "Initial entry into competitive ranked ladder operations.",
        directive = "Reach 500+ Ranked Rating MMR.",
        targetProgress = 500,
        computeProgress = { pm -> pm.ratingPoints.value },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("CIRCUIT RUNNER") || pm.ratingPoints.value >= 500 }
    )

    val VANGUARD_STRIKER = CyberTitleSpec(
        id = "VANGUARD_STRIKER",
        name = "VANGUARD STRIKER",
        rarity = TitleRarity.RARE,
        description = "Demonstrated tactical dominance in Silver division arenas.",
        directive = "Reach 1,100+ Ranked Rating MMR.",
        targetProgress = 1100,
        computeProgress = { pm -> pm.ratingPoints.value },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("VANGUARD STRIKER") || pm.ratingPoints.value >= 1100 }
    )

    val GOLDEN_GUARDIAN = CyberTitleSpec(
        id = "GOLDEN_GUARDIAN",
        name = "GOLDEN GUARDIAN",
        rarity = TitleRarity.RARE,
        description = "Secured high standing in the Gold competitive division.",
        directive = "Reach 1,400+ Ranked Rating MMR.",
        targetProgress = 1400,
        computeProgress = { pm -> pm.ratingPoints.value },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("GOLDEN GUARDIAN") || pm.ratingPoints.value >= 1400 }
    )

    val CHRONO_BREAKER = CyberTitleSpec(
        id = "CHRONO_BREAKER",
        name = "CHRONO BREAKER",
        rarity = TitleRarity.RARE,
        description = "Smashed high-velocity scoring barriers in Time Blitz.",
        directive = "Achieve 10,000+ PTS in Time Blitz.",
        targetProgress = 10000,
        computeProgress = { pm -> pm.blitzHighScore.value.toInt() },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("CHRONO BREAKER") || pm.blitzHighScore.value >= 10000 }
    )

    val OVERDRIVE_CLOCK = CyberTitleSpec(
        id = "OVERDRIVE_CLOCK",
        name = "OVERDRIVE CLOCK",
        rarity = TitleRarity.EPIC,
        description = "Mastered sustained high-yield scoring cascades under clock pressure.",
        directive = "Achieve 25,000+ PTS in Time Blitz.",
        targetProgress = 25000,
        computeProgress = { pm -> pm.blitzHighScore.value.toInt() },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("OVERDRIVE CLOCK") || pm.blitzHighScore.value >= 25000 }
    )

    val SEED_PROPHET = CyberTitleSpec(
        id = "SEED_PROPHET",
        name = "SEED PROPHET",
        rarity = TitleRarity.RARE,
        description = "Decoded corrupted grid anomalies with high precision.",
        directive = "Achieve 10,000+ PTS in Daily Glitch.",
        targetProgress = 10000,
        computeProgress = { pm -> pm.glitchBestScore.value.toInt() },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("SEED PROPHET") || pm.glitchBestScore.value >= 10000 }
    )

    val DAILY_ANOMALY = CyberTitleSpec(
        id = "DAILY_ANOMALY",
        name = "DAILY ANOMALY",
        rarity = TitleRarity.EPIC,
        description = "Sustained daily anomaly purge operations across multiple cycles.",
        directive = "Complete 5 Daily Glitch runs.",
        targetProgress = 5,
        computeProgress = { pm -> pm.glitchSeedsCompleted.value },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("DAILY ANOMALY") || pm.glitchSeedsCompleted.value >= 5 }
    )

    val ENDLESS_ARCHITECT = CyberTitleSpec(
        id = "ENDLESS_ARCHITECT",
        name = "ENDLESS ARCHITECT",
        rarity = TitleRarity.RARE,
        description = "Constructed high-yielding matrix structures in Classic Surge.",
        directive = "Achieve 15,000+ PTS in Classic Surge.",
        targetProgress = 15000,
        computeProgress = { pm -> pm.highScore.value },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("ENDLESS ARCHITECT") || pm.highScore.value >= 15000 }
    )

    val RIVAL_BREAKER = CyberTitleSpec(
        id = "RIVAL_BREAKER",
        name = "RIVAL BREAKER",
        rarity = TitleRarity.RARE,
        description = "Conquered 10 rival gladiators in live Clash duels.",
        directive = "Achieve 10 Clash victories.",
        targetProgress = 10,
        computeProgress = { pm -> pm.clashWins.value },
        isUnlocked = { pm -> pm.unlockedTitles.value.contains("RIVAL BREAKER") || pm.clashWins.value >= 10 }
    )

    val titles: List<CyberTitleSpec> = listOf(
        GRID_INITIATE,
        CIRCUIT_RUNNER,
        ARENA_CHALLENGER,
        FIRST_BLOOD,
        LINE_BREAKER,
        COMBO_ARCHITECT,
        VANGUARD_STRIKER,
        DUELIST,
        STREAK_RUNNER,
        GOLDEN_GUARDIAN,
        GLITCH_HUNTER,
        CHRONO_BREAKER,
        SEED_PROPHET,
        ENDLESS_ARCHITECT,
        RIVAL_BREAKER,
        DECA_SURGE,
        OVERDRIVE_CLOCK,
        DAILY_ANOMALY,
        CLUTCH_EXECUTIONER,
        BLITZ_VETERAN,
        PLATINUM_VANGUARD,
        ZERO_MERCY,
        UNSTOPPABLE_FORCE,
        BLITZ_WARLORD,
        DIAMOND_SENTINEL,
        APEX_SOVEREIGN,
        THE_UNTOUCHABLE
    )

    fun getTitleById(id: String): CyberTitleSpec? {
        return titles.find { it.id.equals(id, ignoreCase = true) }
    }

    fun getTitleByName(name: String): CyberTitleSpec? {
        return titles.find { it.name.equals(name, ignoreCase = true) }
    }

    fun getUnlockedCount(profileManager: PlayerProfileManager): Int {
        return titles.count { it.isUnlocked(profileManager) }
    }

    fun syncUnlockedTitles(profileManager: PlayerProfileManager) {
        titles.forEach { spec ->
            if (spec.isUnlocked(profileManager)) {
                profileManager.unlockTitle(spec.name)
            }
        }
    }
}
