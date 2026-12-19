package com.example.gridsurge.features.adventure.engine

import com.example.gridsurge.features.adventure.model.RelicAbilityType
import com.example.gridsurge.features.adventure.model.RelicCyberWareState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RelicCyberWareManager {

    private val _relicState = MutableStateFlow(
        RelicCyberWareState(
            abilityType = RelicAbilityType.NONE,
            currentEnergy = 0,
            maxEnergy = 100,
            isUnlocked = false,
            isReady = false
        )
    )
    val relicState: StateFlow<RelicCyberWareState> = _relicState.asStateFlow()

    fun configureRelic(equippedRelic: RelicAbilityType) {
        val unlocked = equippedRelic != RelicAbilityType.NONE

        _relicState.update {
            it.copy(
                abilityType = equippedRelic,
                currentEnergy = 0, // Always starts at 0% energy
                maxEnergy = equippedRelic.requiredEnergyPoints,
                isUnlocked = unlocked,
                isReady = false,
                activationCountThisRun = 0
            )
        }
    }

    fun configureSectorRelic(currentSectorId: Int, isRelicClaimed: Boolean) {
        val relic = if (isRelicClaimed) {
            RelicAbilityType.getRelicForSector(currentSectorId)
        } else {
            RelicAbilityType.NONE
        }
        configureRelic(relic)
    }

    fun updateOccupancy(boardOccupancy: Float) {
        val isDanger = boardOccupancy >= 0.75f
        if (_relicState.value.isOverclockDanger != isDanger) {
            _relicState.update { it.copy(isOverclockDanger = isDanger) }
        }
    }

    fun onPiecePlaced(boardOccupancy: Float, hasWarpInjector: Boolean = false) {
        if (!_relicState.value.isUnlocked || _relicState.value.isReady) return

        val isDanger = boardOccupancy >= 0.75f
        val rawGain = if (isDanger) 6 else 3 // +6% in danger, +3% normal
        val multiplier = if (hasWarpInjector) 1.5f else 1.0f
        val gain = (rawGain * multiplier).toInt()

        _relicState.update { current ->
            val updated = (current.currentEnergy + gain).coerceAtMost(current.maxEnergy)
            current.copy(
                currentEnergy = updated,
                isReady = updated >= current.maxEnergy,
                isOverclockDanger = isDanger
            )
        }
    }

    fun onLinesCleared(linesCleared: Int, comboStreak: Int, boardOccupancy: Float = 0f, hasWarpInjector: Boolean = false) {
        if (!_relicState.value.isUnlocked || _relicState.value.isReady) return

        val isDanger = boardOccupancy >= 0.75f
        val baseEnergy = if (isDanger) {
            when (linesCleared) {
                1 -> 25
                2 -> 50
                else -> 80
            }
        } else {
            when (linesCleared) {
                1 -> 18 // ~18% for 1-line clear
                2 -> 38 // ~38% for 2-line clear
                else -> 60 // ~60% for 3+ line clear
            }
        }

        val comboBonus = if (comboStreak >= 2) (comboStreak * 3) else 0
        val rawGain = baseEnergy + comboBonus
        val multiplier = if (hasWarpInjector) 1.5f else 1.0f
        val gain = (rawGain * multiplier).toInt()

        _relicState.update { current ->
            val updated = (current.currentEnergy + gain).coerceAtMost(current.maxEnergy)
            current.copy(
                currentEnergy = updated,
                isReady = updated >= current.maxEnergy,
                isOverclockDanger = isDanger
            )
        }
    }

    fun triggerActivation(): RelicAbilityType? {
        val current = _relicState.value
        if (!current.isUnlocked || !current.isReady) return null

        _relicState.update {
            it.copy(
                currentEnergy = 0,
                isReady = false,
                activationCountThisRun = it.activationCountThisRun + 1
            )
        }
        return current.abilityType
    }

    fun resetEnergy() {
        _relicState.update {
            it.copy(currentEnergy = 0, isReady = false)
        }
    }

    // Compatibility bridge for existing calls
    fun resetCooldownInstantly() {
        resetEnergy()
    }
}
