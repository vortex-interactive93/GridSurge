package com.example.gridsurge.features.adventure.engine

import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.features.adventure.model.AdventureLevelBlueprint
import com.example.gridsurge.features.adventure.model.BossBattleState
import com.example.gridsurge.features.adventure.model.BossPhase
import com.example.gridsurge.core.CellType
import com.example.gridsurge.core.GridEngine
import kotlin.random.Random

class BossBattleEngine {

    var state = BossBattleState()
        private set

    var onShieldShattered: (() -> Unit)? = null

    private val bossCoreIndices = setOf(27, 28, 35, 36) // Central 2x2 Boss Core

    fun initializeBoss(
        sectorId: Int,
        isBossStage: Boolean,
        blueprint: AdventureLevelBlueprint? = null
    ) {
        if (!isBossStage) {
            state = BossBattleState(currentHp = 0, phase = BossPhase.DEFEATED)
            return
        }

        val blueprintPylons = blueprint?.initialCores
            ?.filterNot { it.row == 3 && it.col == 3 }
            ?.map { it.row * 8 + it.col }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }

        val blueprintCoreHits = blueprint?.initialCores
            ?.firstOrNull { it.row == 3 && it.col == 3 }
            ?.maxHits
            ?.coerceAtLeast(1)

        state = when (sectorId) {
            1 -> {
                val pylons = blueprintPylons ?: setOf(17, 14, 49, 46)
                BossBattleState(
                    bossName = "NEON GUARDIAN",
                    maxHp = 100,
                    currentHp = 100,
                    phase = BossPhase.SHIELDED,
                    shieldPylonIndices = pylons,
                    initialPylonIndices = pylons,
                    phase2MaxHits = blueprintCoreHits ?: 3,
                    movesUntilJammerPulse = 4
                )
            }
            2 -> {
                val pylons = blueprintPylons ?: setOf(9, 14, 49, 54)
                BossBattleState(
                    bossName = "SOL TITAN",
                    maxHp = 100,
                    currentHp = 100,
                    phase = BossPhase.SHIELDED,
                    shieldPylonIndices = pylons,
                    initialPylonIndices = pylons,
                    phase2MaxHits = blueprintCoreHits ?: 3,
                    movesUntilJammerPulse = 999
                )
            }
            3 -> {
                val pylons = blueprintPylons ?: setOf(17, 14, 49, 46)
                BossBattleState(
                    bossName = "NULL SINGULARITY",
                    maxHp = 100,
                    currentHp = 100,
                    phase = BossPhase.SHIELDED,
                    shieldPylonIndices = pylons,
                    initialPylonIndices = pylons,
                    phase2MaxHits = blueprintCoreHits ?: 3,
                    movesUntilJammerPulse = 4
                )
            }
            4 -> {
                val pylons = blueprintPylons ?: setOf(17, 14, 49, 46)
                BossBattleState(
                    bossName = "APEX OVERLORD",
                    maxHp = 100,
                    currentHp = 100,
                    phase = BossPhase.SHIELDED,
                    shieldPylonIndices = pylons,
                    initialPylonIndices = pylons,
                    phase2MaxHits = blueprintCoreHits ?: 4,
                    movesUntilJammerPulse = 3
                )
            }
            5 -> {
                val pylons = blueprintPylons ?: setOf(9, 14, 49, 54)
                BossBattleState(
                    bossName = "SINGULARITY OVERLORD",
                    maxHp = 100,
                    currentHp = 100,
                    phase = BossPhase.SHIELDED,
                    shieldPylonIndices = pylons,
                    initialPylonIndices = pylons,
                    phase2MaxHits = blueprintCoreHits ?: 4,
                    movesUntilJammerPulse = 3
                )
            }
            else -> BossBattleState(currentHp = 0, phase = BossPhase.DEFEATED)
        }
    }

    /**
     * Evaluates line clears against boss shields and core health.
     * Note: AdventureModeController already applies AdventureBoardManager core damage
     * and syncs cell states back to GridEngine before invoking this.
     * @return Damage dealt to boss (0 to 100)
     */
    fun onLinesCleared(clearedRows: List<Int>, clearedCols: List<Int>, engine: GridEngine): Int {
        if (state.phase == BossPhase.DEFEATED) return 0

        var damageDealt = 0
        val remainingPylons = state.shieldPylonIndices.toMutableSet()
        val destroyedThisMove = mutableSetOf<Int>()

        if (state.phase == BossPhase.SHIELDED) {
            for (pylonIdx in remainingPylons) {
                val r = pylonIdx / 8
                val c = pylonIdx % 8
                val wasLineHit = clearedRows.contains(r) || clearedCols.contains(c)
                val isCoreNeutralized = engine.getGridValue(c, r) == CellType.EMPTY.id
                if (wasLineHit && isCoreNeutralized) {
                    destroyedThisMove.add(pylonIdx)
                    engine.setCellColor(c, r, 0)
                    SfxManager.playSfx(SfxType.CORE_CRACK)
                }
            }

            if (destroyedThisMove.isNotEmpty()) {
                val pylonDamage = 80 / state.initialPylonIndices.size.coerceAtLeast(1)
                damageDealt = destroyedThisMove.size * pylonDamage
                remainingPylons.removeAll(destroyedThisMove)
                val allPylonsDown = remainingPylons.isEmpty()
                val newHp = if (allPylonsDown) 20 else (state.currentHp - damageDealt).coerceAtLeast(20)
                val newPhase = if (allPylonsDown) BossPhase.OVERDRIVE_VULNERABLE else BossPhase.SHIELDED

                state = state.copy(
                    shieldPylonIndices = remainingPylons,
                    currentHp = newHp,
                    phase = newPhase
                )
                if (allPylonsDown) {
                    onShieldShattered?.invoke()
                }
                return damageDealt
            }
        }

        // Phase 2 - Vulnerable Apex Core at (3,3)
        if (state.phase == BossPhase.OVERDRIVE_VULNERABLE) {
            val hitsCore = clearedRows.contains(3) || clearedCols.contains(3)
            val isCoreDestroyed = engine.getGridValue(3, 3) == CellType.EMPTY.id
            if (isCoreDestroyed) {
                onBossCoreDamaged()
                damageDealt = state.currentHp
                state = state.copy(
                    currentHp = 0,
                    phase = BossPhase.DEFEATED
                )
                engine.setCellColor(3, 3, 0)
            } else if (hitsCore) {
                onBossCoreDamaged()
                val hitDamage = (20 / state.phase2MaxHits.coerceAtLeast(1)).coerceAtLeast(1)
                val newHp = (state.currentHp - hitDamage).coerceAtLeast(1)
                damageDealt = (state.currentHp - newHp).coerceAtLeast(0)

                state = state.copy(
                    currentHp = newHp,
                    phase = BossPhase.OVERDRIVE_VULNERABLE
                )
            }
        }

        return damageDealt
    }

    /**
     * Specifically handles pylon destruction from non-line sources (Relics / Warps).
     */
    fun onPylonsDestroyed(destroyedIndices: Set<Int>) {
        if (state.phase == BossPhase.DEFEATED) return

        // Handle direct Phase 2 core destruction (e.g. via Warp / Nova / Crosshair)
        if (state.phase == BossPhase.OVERDRIVE_VULNERABLE && 27 in destroyedIndices) {
            onBossCoreDamaged()
            state = state.copy(currentHp = 0, phase = BossPhase.DEFEATED)
            return
        }

        if (state.phase != BossPhase.SHIELDED) return

        val remainingPylons = state.shieldPylonIndices.toMutableSet()
        val hit = remainingPylons.intersect(destroyedIndices)

        if (hit.isNotEmpty()) {
            val pylonDamage = 80 / state.initialPylonIndices.size.coerceAtLeast(1)
            remainingPylons.removeAll(hit)
            if (remainingPylons.isEmpty()) {
                state = state.copy(
                    phase = BossPhase.OVERDRIVE_VULNERABLE,
                    shieldPylonIndices = emptySet(),
                    currentHp = 20
                )
                onShieldShattered?.invoke()
            } else {
                val newHp = (state.currentHp - hit.size * pylonDamage).coerceAtLeast(20)
                state = state.copy(
                    shieldPylonIndices = remainingPylons,
                    currentHp = newHp
                )
            }
        }
    }

    fun onApexCoreDirectHit() {
        if (state.phase == BossPhase.OVERDRIVE_VULNERABLE) {
            onBossCoreDamaged()
            state = state.copy(currentHp = 0, phase = BossPhase.DEFEATED)
        }
    }

    fun onBossCoreDamaged() {
        state = state.copy(movesWithoutBossDamage = 0)
    }

    /**
     * Advances the EMP Jammer pulse counter after each player move.
     * Also handles Sector 04 Phase 2 Glitch Flux corruption.
     */
    fun onMoveCommitted(engine: GridEngine, prng: Random = Random.Default, sectorId: Int = 1): Boolean {
        if (state.phase == BossPhase.DEFEATED) return false

        // Phase 2 Boss Escalation: Neon Guardian (Sector 1) Pylon Reconstitution
        if (state.bossName == "NEON GUARDIAN" && state.phase == BossPhase.OVERDRIVE_VULNERABLE) {
            val nextIdle = state.movesWithoutBossDamage + 1
            if (nextIdle >= 4) {
                val cornerPylons = listOf(9, 14, 49, 54)
                val vacantCorners = cornerPylons.filter { engine.getGridValue(it % 8, it / 8) == CellType.EMPTY.id }
                if (vacantCorners.isNotEmpty()) {
                    val revivedPylon = vacantCorners.random()
                    engine.setGridValue(revivedPylon % 8, revivedPylon / 8, CellType.CORE_INTACT.id)
                    engine.setCellColor(revivedPylon % 8, revivedPylon / 8, 0) // Cores handle their own coloring usually
                    state = state.copy(
                        phase = BossPhase.SHIELDED,
                        shieldPylonIndices = setOf(revivedPylon),
                        movesWithoutBossDamage = 0
                    )
                    return true 
                }
            }
            state = state.copy(movesWithoutBossDamage = nextIdle)
        }

        // Sector-based Jammer Lock
        if (sectorId < 3) return false

        // Deadlock Prevention: If only 1 slot is jammed and others are empty, clear it
        val dockCount = (0..2).count { engine.dock[it] != null }
        if (dockCount <= 1 && state.jammedSlotIndex != null) {
            clearJammer()
            return false
        }

        // Sector 4: Master Overlord Glitch Reconstruction
        if (state.bossName == "APEX OVERLORD" && state.phase == BossPhase.OVERDRIVE_VULNERABLE) {
            // Corrupt 1 random empty tile every 4 turns
            if (state.movesUntilJammerPulse % 4 == 0) {
                val emptyIndices = (0 until 64).filter { engine.getGridValue(it % 8, it / 8) == com.example.gridsurge.core.CellType.EMPTY.id }
                if (emptyIndices.isNotEmpty()) {
                    val target = emptyIndices[prng.nextInt(emptyIndices.size)]
                    engine.setGridValue(target % 8, target / 8, com.example.gridsurge.core.CellType.INFECTED.id)
                    engine.setCellColor(target % 8, target / 8, 0) // Infected handle their own color too
                }
            }
        }

        // EMP Jammer pulse logic for Sector 3 & Sector 4
        var jammedSlot = state.jammedSlotIndex
        var jammedTurns = state.jammedTurnsRemaining
        var movesUntilPulse = state.movesUntilJammerPulse - 1
        var pulseTriggered = false

        if (jammedTurns > 0) {
            jammedTurns--
            if (jammedTurns == 0) jammedSlot = null
        }

        if (movesUntilPulse <= 0 && jammedSlot == null) {
            jammedSlot = prng.nextInt(3)
            jammedTurns = 2 // Jammed for 2 full turns
            movesUntilPulse = if (state.bossName == "NULL SINGULARITY") 4 else 3
            pulseTriggered = true
        }

        state = state.copy(
            movesUntilJammerPulse = movesUntilPulse,
            jammedSlotIndex = jammedSlot,
            jammedTurnsRemaining = jammedTurns
        )

        return pulseTriggered
    }

    fun clearJammer() {
        state = state.copy(jammedSlotIndex = null, jammedTurnsRemaining = 0)
    }
}
