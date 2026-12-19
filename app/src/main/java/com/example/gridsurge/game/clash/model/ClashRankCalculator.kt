package com.example.gridsurge.game.clash.model

import com.example.gridsurge.R
import kotlin.math.roundToInt

data class ClashRankInfo(
    val tierTitle: String,
    val minMmr: Int,
    val maxMmr: Int,
    val badgeCrestResId: Int
)

object ClashRankCalculator {

    fun formatWinLossRecord(wins: Int, losses: Int): String {
        val safeWins = wins.coerceAtLeast(0)
        val safeLosses = losses.coerceAtLeast(0)
        val total = safeWins + safeLosses
        val pct = if (total > 0) ((safeWins.toFloat() / total) * 100).toInt() else 0
        return if (total == 0) "0W-0L (0%)" else "${safeWins}W-${safeLosses}L ($pct%)"
    }

    fun getRankInfo(mmr: Int): ClashRankInfo {
        val cleanMmr = mmr.coerceAtLeast(500)
        return when {
            cleanMmr >= 2300 -> ClashRankInfo("APEX SOVEREIGN", 2300, 3000, R.drawable.ic_rank_crest_apex_sovereign)
            cleanMmr >= 2000 -> ClashRankInfo("DIAMOND", 2000, 2299, R.drawable.ic_rank_crest_diamond)
            cleanMmr >= 1700 -> ClashRankInfo("PLATINUM", 1700, 1999, R.drawable.ic_rank_crest_platinum)
            cleanMmr >= 1400 -> ClashRankInfo("GOLD", 1400, 1699, R.drawable.ic_rank_crest_gold)
            cleanMmr >= 1100 -> ClashRankInfo("SILVER", 1100, 1399, R.drawable.ic_rank_crest_silver)
            else -> ClashRankInfo("BRONZE", 500, 1099, R.drawable.ic_rank_crest_bronze)
        }
    }

    /** The tier directly above [mmr], or null when the player is already at the top tier. */
    fun nextTierAfter(mmr: Int): ClashRankInfo? {
        val cleanMmr = mmr.coerceAtLeast(500)
        return when {
            cleanMmr >= 2300 -> null
            cleanMmr >= 2000 -> getRankInfo(2300)
            cleanMmr >= 1700 -> getRankInfo(2000)
            cleanMmr >= 1400 -> getRankInfo(1700)
            cleanMmr >= 1100 -> getRankInfo(1400)
            else -> getRankInfo(1100)
        }
    }

    fun calculateWinDelta(playerMmr: Int, rivalMmr: Int, currentStreak: Int = 0): Int {
        val mmrDiff = rivalMmr - playerMmr
        val baseWin = 28.0 + (mmrDiff / 40.0)
        val streakBonus = if (currentStreak >= 3) 5.0 else 0.0
        return (baseWin + streakBonus).roundToInt().coerceIn(18, 45)
    }

    fun calculateLossDelta(playerMmr: Int, rivalMmr: Int): Int {
        val mmrDiff = rivalMmr - playerMmr
        val baseLoss = -18.0 + (mmrDiff / 50.0)
        return baseLoss.roundToInt().coerceIn(-30, -12)
    }

    fun calculateSettlement(
        isVictory: Boolean,
        playerStartMmr: Int,
        rivalMmr: Int,
        playerScore: Long,
        rivalScore: Long,
        currentStreak: Int = 0
    ): ClashMmrSettlement {
        val startMmr = playerStartMmr.coerceAtLeast(500)
        val delta = if (isVictory) {
            calculateWinDelta(startMmr, rivalMmr, currentStreak)
        } else {
            calculateLossDelta(startMmr, rivalMmr)
        }

        val finalMmr = (startMmr + delta).coerceAtLeast(500)
        val finalRank = getRankInfo(finalMmr)
        val nextRank = nextTierAfter(finalMmr)

        return ClashMmrSettlement(
            isVictory = isVictory,
            startMmr = startMmr,
            mmrDelta = delta,
            finalMmr = finalMmr,
            prevTierMmr = finalRank.minMmr,
            nextTierMmr = nextRank?.minMmr ?: finalRank.maxMmr,
            currentTierName = finalRank.tierTitle,
            nextTierName = nextRank?.tierTitle ?: finalRank.tierTitle,
            finalPlayerScore = playerScore,
            finalRivalScore = rivalScore,
            starsBounty = if (isVictory) 50 else 15,
            rival = RivalCombatant(
                callsign = "RIVAL",
                tierTitle = getRankInfo(rivalMmr).tierTitle,
                currentMmr = rivalMmr
            )
        )
    }
}
