package com.example.gridsurge.game.glitch

import com.example.gridsurge.game.glitch.model.DailyGlitchMutator
import kotlin.random.Random

enum class InfectionPhase {
    INCUBATING, // Turns = 3 (Dormant Toxic Green)
    WARNING,    // Turns = 2 (Amber Caution)
    CRITICAL,   // Turns = 1 (Flashing Crimson Glitch)
    STUNNED     // Stalled this turn by adjacent placement (Cyan Energy Shield)
}

data class GlitchSpreadEvent(
    val fromIndex: Int,
    val toIndex: Int
)

data class GlitchTurnResult(
    val purgedCount: Int,
    val spreadEvents: List<GlitchSpreadEvent>,
    val bonusPoints: Long = 0L
)

class InfectedCell(val index: Int) {
    var turnsRemaining: Int = 3
    val maxTurns: Int = 3
    var phase: InfectionPhase = InfectionPhase.INCUBATING
    var isStunnedThisTurn: Boolean = false
    var hasRuptured: Boolean = false
    var justStunnedThisTurn: Boolean = false

    fun applyStun(extraTurns: Int = 1) {
        isStunnedThisTurn = true
        justStunnedThisTurn = true
        val cap = if (extraTurns > 1) maxTurns + 1 else maxTurns
        turnsRemaining = (turnsRemaining + extraTurns).coerceAtMost(cap)
        phase = InfectionPhase.STUNNED
    }

    fun tickTurn(): Boolean {
        if (isStunnedThisTurn) {
            isStunnedThisTurn = false
            justStunnedThisTurn = false
            phase = if (turnsRemaining <= 1) InfectionPhase.CRITICAL else InfectionPhase.INCUBATING
            return false // Stalled: does not spread this turn
        }

        turnsRemaining--
        phase = when (turnsRemaining) {
            1 -> InfectionPhase.CRITICAL
            2 -> InfectionPhase.WARNING
            else -> InfectionPhase.INCUBATING
        }
        return turnsRemaining <= 0
    }

    fun resetCounter() {
        turnsRemaining = maxTurns
        phase = InfectionPhase.INCUBATING
        isStunnedThisTurn = false
        hasRuptured = false
        justStunnedThisTurn = false
    }
}

class GlitchEngine(val gridSize: Int = 8) {
    val activeInfections = HashMap<Int, InfectedCell>()

    private var prng: Random = Random.Default

    companion object {
        const val TARGET_PURGE_COUNT = 25
        const val MELTDOWN_PURITY_THRESHOLD = 0.20f
        const val CRITICAL_PURITY_THRESHOLD = 0.25f
        const val RUPTURE_PURITY_PENALTY = 0.12f
        const val PURGE_PURITY_RESTORE = 0.06f
        const val SLAG_CLEAR_PURITY_RESTORE = 0.03f
        const val RUPTURE_PURITY_PENALTY_PCT = 12
        const val PURGE_PURITY_RESTORE_PCT = 6
        const val SLAG_CLEAR_PURITY_RESTORE_PCT = 3
        const val OVERCLOCKED_PURITY_RESTORE_PCT = 12
    }

    var currentWave: Int = 1
        private set
    var totalPurgedCount: Int = 0
        private set
    var waveInfectionsSpawned: Int = 0
    private var _purityPercent: Int = 100
    val purityPercent: Int
        get() = _purityPercent
    val purity: Float
        get() = _purityPercent / 100f
    var activeMutator: DailyGlitchMutator = DailyGlitchMutator.EMP_CASCADE
        private set
    private val maxSimultaneousInfections: Int
        get() = (4 + currentWave).coerceAtMost(7)

    fun initializeGlitchMatch(
        random: Random = Random.Default,
        mutator: DailyGlitchMutator = DailyGlitchMutator.EMP_CASCADE
    ) {
        this.prng = random
        this.activeMutator = mutator
        activeInfections.clear()
        currentWave = 1
        totalPurgedCount = 0
        waveInfectionsSpawned = 0
        _purityPercent = 100
        startNewOutbreakWave()
    }

    fun startNewOutbreakWave() {
        activeInfections.clear()
        waveInfectionsSpawned = 0

        // Spawn 2 initial Patient Zero nodes in central area
        val centralPositions = intArrayOf(19, 20, 27, 28, 35, 36, 43, 44)
        val p1 = centralPositions[prng.nextInt(centralPositions.size)]
        var p2 = centralPositions[prng.nextInt(centralPositions.size)]
        while (p2 == p1) {
            p2 = centralPositions[prng.nextInt(centralPositions.size)]
        }

        spawnInfectionAt(p1)
        spawnInfectionAt(p2)
    }

    fun spawnInfectionAt(index: Int): Boolean {
        if (activeInfections.size >= maxSimultaneousInfections) return false
        if (index !in 0 until (gridSize * gridSize)) return false
        if (activeInfections.containsKey(index)) return false

        val initialTurns = if (activeMutator == DailyGlitchMutator.HIGH_VOLTAGE) 2 else 3
        activeInfections[index] = InfectedCell(index).apply {
            turnsRemaining = initialTurns
            phase = if (initialTurns <= 2) InfectionPhase.WARNING else InfectionPhase.INCUBATING
        }
        waveInfectionsSpawned++
        return true
    }

    fun purgeInfectedIndices(indices: List<Int>): Int {
        var purged = 0
        for (i in indices.indices) {
            if (activeInfections.remove(indices[i]) != null) {
                totalPurgedCount++
                purged++
            }
        }
        return purged
    }

    fun onTurnResolved(
        clearedRows: List<Int>,
        clearedCols: List<Int>,
        currentGrid: IntArray
    ): GlitchTurnResult {
        val clearedIndices = mutableSetOf<Int>()
        for (r in clearedRows) {
            for (c in 0 until gridSize) clearedIndices.add(r * gridSize + c)
        }
        for (c in clearedCols) {
            for (r in 0 until gridSize) clearedIndices.add(r * gridSize + c)
        }

        var purgedThisTurn = 0
        var purgedActiveCount = 0
        val purgedIndices = mutableListOf<Int>()
        val spreadEvents = mutableListOf<GlitchSpreadEvent>()
        val iterator = activeInfections.entries.iterator()

        while (iterator.hasNext()) {
            val entry = iterator.next()
            val index = entry.key
            val infection = entry.value

            if (clearedIndices.contains(index)) {
                // Permanently remove destroyed infection or dissolved slag
                iterator.remove()
                totalPurgedCount++
                purgedThisTurn++
                if (!infection.hasRuptured) {
                    purgedActiveCount++
                }
                purgedIndices.add(index)
                val restorePct = if (infection.hasRuptured) SLAG_CLEAR_PURITY_RESTORE_PCT else PURGE_PURITY_RESTORE_PCT
                _purityPercent = (_purityPercent + restorePct).coerceAtMost(100)
            } else if (infection.hasRuptured) {
                // Inert Obsidian Slag: never re-spreads or deducts purity a second time
                continue
            } else if (infection.justStunnedThisTurn) {
                // Consumed stun shield protects countdown for this turn
                infection.justStunnedThisTurn = false
            } else {
                infection.isStunnedThisTurn = false
                if (infection.turnsRemaining > 0) {
                    infection.turnsRemaining--
                }

                if (infection.turnsRemaining <= 0) {
                    // SPREAD INFECTION ONCE: Infect an adjacent cardinal neighbor and transmute this cell to inert slag
                    infection.turnsRemaining = 0
                    infection.hasRuptured = true
                    currentGrid[index] = 9
                    _purityPercent = (_purityPercent - RUPTURE_PURITY_PENALTY_PCT).coerceAtLeast(0)

                    val activeLivingCount = activeInfections.values.count { !it.hasRuptured } + spreadEvents.size
                    if (activeLivingCount < maxSimultaneousInfections) {
                        val spreadTarget = findAdjacentSpreadTarget(index, currentGrid)
                        if (spreadTarget != -1) {
                            spreadEvents.add(GlitchSpreadEvent(fromIndex = index, toIndex = spreadTarget))
                        }
                    }
                } else {
                    infection.phase = when {
                        infection.turnsRemaining <= 1 -> InfectionPhase.CRITICAL
                        infection.turnsRemaining <= 2 -> InfectionPhase.WARNING
                        else -> InfectionPhase.INCUBATING
                    }
                }
            }
        }

        // Daily Mutator post-resolution hooks
        var bonusPoints = 0L
        if (activeMutator == DailyGlitchMutator.HIGH_VOLTAGE && purgedActiveCount > 0) {
            bonusPoints += purgedActiveCount * 500L
        }
        if (activeMutator == DailyGlitchMutator.OVERCLOCKED_CORE) {
            if ((clearedRows.size + clearedCols.size) >= 2) {
                _purityPercent = (_purityPercent + OVERCLOCKED_PURITY_RESTORE_PCT).coerceAtMost(100)
            }
            if (purgedThisTurn > 0) {
                bonusPoints += purgedThisTurn * 250L
            }
        }
        if (activeMutator == DailyGlitchMutator.EMP_CASCADE && purgedIndices.isNotEmpty()) {
            for (pIdx in purgedIndices) {
                for (nIdx in cardinalNeighborIndices(pIdx)) {
                    val neighbor = activeInfections[nIdx]
                    if (neighbor != null && !neighbor.hasRuptured && !neighbor.isStunnedThisTurn) {
                        neighbor.applyStun(1)
                    }
                }
            }
        }

        // Add newly spread infections
        val spreadInitialTurns = if (activeMutator == DailyGlitchMutator.HIGH_VOLTAGE) 3 else 4
        spreadEvents.forEach { event ->
            if (!activeInfections.containsKey(event.toIndex)) {
                activeInfections[event.toIndex] = InfectedCell(event.toIndex).apply {
                    turnsRemaining = spreadInitialTurns
                    phase = InfectionPhase.INCUBATING
                    hasRuptured = false
                }
                // Mark in grid array so spawnNewCatalyst doesn't pick it
                currentGrid[event.toIndex] = 9
            }
        }

        // Advance outbreak wave toward TARGET_PURGE_COUNT
        currentWave = ((totalPurgedCount / 5) + 1).coerceAtMost(5)

        // Ensure at least 2 active non-ruptured catalysts exist on board until target purge count is reached
        while (
            activeInfections.values.count { !it.hasRuptured } < 2 &&
            (totalPurgedCount + activeInfections.values.count { !it.hasRuptured }) < TARGET_PURGE_COUNT
        ) {
            if (!spawnNewCatalyst(currentGrid)) break
        }

        return GlitchTurnResult(purgedThisTurn, spreadEvents, bonusPoints)
    }

    private fun cardinalNeighborIndices(index: Int): List<Int> {
        val r = index / gridSize
        val c = index % gridSize
        val result = ArrayList<Int>(4)
        if (r > 0) result.add((r - 1) * gridSize + c)
        if (r + 1 < gridSize) result.add((r + 1) * gridSize + c)
        if (c > 0) result.add(r * gridSize + (c - 1))
        if (c + 1 < gridSize) result.add(r * gridSize + (c + 1))
        return result
    }

    private fun findAdjacentSpreadTarget(index: Int, grid: IntArray): Int {
        val candidates = mutableListOf<Int>()
        for (nIdx in cardinalNeighborIndices(index)) {
            if (grid[nIdx] == 0 && !activeInfections.containsKey(nIdx)) {
                candidates.add(nIdx)
            }
        }

        return if (candidates.isNotEmpty()) {
            candidates[prng.nextInt(candidates.size)]
        } else -1
    }

    private fun spawnNewCatalyst(currentGrid: IntArray): Boolean {
        val emptyIndices = mutableListOf<Int>()
        for (i in 0 until (gridSize * gridSize)) {
            if (currentGrid[i] == 0 && !activeInfections.containsKey(i)) {
                emptyIndices.add(i)
            }
        }
        if (emptyIndices.isEmpty()) return false
        val nextIdx = emptyIndices[prng.nextInt(emptyIndices.size)]
        val spawned = spawnInfectionAt(nextIdx)
        if (spawned) {
            currentGrid[nextIdx] = 9
        }
        return spawned
    }

    /**
     * Stuns any non-ruptured infected block that physically touches newly placed blocks.
     * Returns the grid indices of newly stunned cells.
     */
    fun checkAdjacentContainmentStunIndices(placedIndices: List<Int>): List<Int> {
        val extraTurns = if (activeMutator == DailyGlitchMutator.CRYO_LOCK) 2 else 1
        val stunnedIndices = mutableListOf<Int>()
        for (idx in placedIndices) {
            for (neighborIdx in cardinalNeighborIndices(idx)) {
                val infected = activeInfections[neighborIdx]
                if (infected != null && !infected.hasRuptured && !infected.isStunnedThisTurn) {
                    infected.applyStun(extraTurns)
                    stunnedIndices.add(neighborIdx)
                }
            }
        }
        return stunnedIndices
    }

    fun checkAdjacentContainmentStun(placedIndices: List<Int>): Int =
        checkAdjacentContainmentStunIndices(placedIndices).size

    /**
     * Executes spread tick and enforces the global contagion cap.
     */
    fun onPlayerMoveCommitted(gridMatrix: IntArray): List<Int> {
        val newlyInfected = mutableListOf<Int>()
        val spreadingCells = mutableListOf<InfectedCell>()

        for (cell in activeInfections.values) {
            if (cell.tickTurn()) {
                spreadingCells.add(cell)
            }
        }

        for (source in spreadingCells) {
            if (activeInfections.size >= maxSimultaneousInfections) {
                source.resetCounter()
                continue // Reached cap: resets timer without flooding board
            }

            val uninfectedNeighbors = cardinalNeighborIndices(source.index)
                .filter { !activeInfections.containsKey(it) }

            if (uninfectedNeighbors.isNotEmpty()) {
                val targetIdx = uninfectedNeighbors[prng.nextInt(uninfectedNeighbors.size)]

                spawnInfectionAt(targetIdx)
                gridMatrix[targetIdx] = 9 // SPECIAL_CORE / Virus ID
                newlyInfected.add(targetIdx)
            }
            source.resetCounter()
        }

        return newlyInfected
    }

    /**
     * EMP Cleanse: Line clears destroy infected blocks + cleanse 1 adjacent tile radius.
     */
    fun checkAndPurgeLines(rowsMask: Int, colsMask: Int, gridMatrix: IntArray): Pair<Int, Boolean> {
        var purgedCount = 0
        val directHits = mutableListOf<Int>()

        // 1. Identify directly hit infected tiles in cleared rows/columns
        for (entry in activeInfections.entries) {
            val r = entry.key / gridSize
            val c = entry.key % gridSize
            if ((rowsMask and (1 shl r)) != 0 || (colsMask and (1 shl c)) != 0) {
                directHits.add(entry.key)
            }
        }

        // 2. Cleanse direct hits + orthogonal neighbors (EMP Shockwave)
        val allPurgedIndices = HashSet<Int>(directHits)
        for (idx in directHits) {
            for (nIdx in cardinalNeighborIndices(idx)) {
                if (activeInfections.containsKey(nIdx)) {
                    allPurgedIndices.add(nIdx)
                }
            }
        }

        for (idx in allPurgedIndices) {
            activeInfections.remove(idx)
            gridMatrix[idx] = 0 // Clear cell
            purgedCount++
        }

        totalPurgedCount += purgedCount

        // 3. Check for Total Wave Purge (Outbreak Cleared!)
        val isWaveCleared = activeInfections.isEmpty()
        if (isWaveCleared) {
            currentWave++
        }

        return Pair(purgedCount, isWaveCleared)
    }
}
