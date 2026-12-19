package com.example.gridsurge.game.clash.engine

import androidx.compose.ui.graphics.Color
import com.example.gridsurge.game.clash.model.ClashRankCalculator
import com.example.gridsurge.game.clash.model.RivalCombatant
import kotlin.random.Random

object RivalMatchmakingRegistry {
    private val callsigns = listOf(
        "NEXUS_99", "VIPER_CORE", "VOID_WALKER", "CYBER_GHOST",
        "TITAN_PULSE", "ZERO_DAY", "SPECTRE_404", "SYNTH_BLADE",
        "PHANTOM_X", "SURGE_APEX", "NEURAL_RAVEN", "KINETIC_FOX"
    )

    fun generateOpponent(playerMmr: Int = 500): RivalCombatant {
        val callsign = callsigns.random()
        val mmrVariance = Random.nextInt(-40, 50)
        val rivalMmr = (playerMmr + mmrVariance).coerceAtLeast(500)
        val rankInfo = ClashRankCalculator.getRankInfo(rivalMmr)

        val targetScore = (15000L + (rivalMmr * 5.5f) + Random.nextInt(-2500, 3500)).toLong()
        val basePpm = Random.nextInt(28, 38)

        return RivalCombatant(
            callsign = callsign,
            tierTitle = rankInfo.tierTitle,
            currentMmr = rivalMmr,
            nextTierMmr = rankInfo.maxMmr,
            prevTierMmr = rankInfo.minMmr,
            targetScore = targetScore,
            avgPpm = basePpm
        )
    }
}
