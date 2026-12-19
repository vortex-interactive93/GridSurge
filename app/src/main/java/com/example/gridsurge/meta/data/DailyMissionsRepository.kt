package com.example.gridsurge.meta.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneOffset

val Context.missionDataStore: DataStore<Preferences> by preferencesDataStore(name = "daily_mission_prefs")

class DailyMissionsRepository(private val context: Context) {

    private val resetDateKey = stringPreferencesKey("missions_utc_date_key")
    private fun progressKey(missionId: String) = intPreferencesKey("mission_progress_$missionId")
    private fun claimedKey(missionId: String) = booleanPreferencesKey("mission_claimed_$missionId")

    private fun todayUtcDateKey(): String = LocalDate.now(ZoneOffset.UTC).toString()

    suspend fun ensureDailyResetIfNeeded() {
        val today = todayUtcDateKey()
        context.missionDataStore.edit { prefs ->
            if (prefs[resetDateKey] != today) {
                prefs.clear()
                prefs[resetDateKey] = today
            }
        }
    }

    fun getClaimableMissionsCount(): Flow<Int> = context.missionDataStore.data.map { prefs ->
        if (prefs[resetDateKey] != todayUtcDateKey()) {
            return@map 0
        }
        var count = 0

        // 1. Directives (Operations Bounties)
        val directiveTargets = mapOf(
            "dir_place_blocks" to 50,
            "dir_fever_surge" to 3,
            "dir_clear_lines" to 12,
            "dir_anomaly_seed" to 5
        )

        val directivePoints = mapOf(
            "dir_place_blocks" to 20,
            "dir_fever_surge" to 30,
            "dir_clear_lines" to 20,
            "dir_anomaly_seed" to 40
        )

        var totalClaimedOpsPoints = 0

        directiveTargets.forEach { (id, target) ->
            val progress = prefs[progressKey(id)] ?: 0
            val claimed = prefs[claimedKey(id)] ?: false
            if (claimed) {
                totalClaimedOpsPoints += directivePoints[id] ?: 0
            } else if (progress >= target) {
                count++ // Ready to claim directive reward
            }
        }

        // 2. Operation Milestone Conduits (25, 50, 75, 100 PTS)
        val milestoneTargets = mapOf(
            "milestone_alpha" to 25,
            "milestone_beta" to 50,
            "milestone_gamma" to 75,
            "milestone_apex" to 100
        )

        milestoneTargets.forEach { (id, targetPoints) ->
            val claimed = prefs[claimedKey(id)] ?: false
            if (totalClaimedOpsPoints >= targetPoints && !claimed) {
                count++ // Ready to claim milestone conduit
            }
        }

        count
    }

    fun getMissionProgress(missionId: String): Flow<Int> = context.missionDataStore.data.map { prefs ->
        if (prefs[resetDateKey] != todayUtcDateKey()) 0 else (prefs[progressKey(missionId)] ?: 0)
    }

    fun isMissionClaimed(missionId: String): Flow<Boolean> = context.missionDataStore.data.map { prefs ->
        if (prefs[resetDateKey] != todayUtcDateKey()) false else (prefs[claimedKey(missionId)] ?: false)
    }

    suspend fun updateProgress(missionId: String, progress: Int) {
        val today = todayUtcDateKey()
        context.missionDataStore.edit { prefs ->
            if (prefs[resetDateKey] != today) {
                prefs.clear()
                prefs[resetDateKey] = today
            }
            prefs[progressKey(missionId)] = progress
        }
    }

    suspend fun incrementProgress(missionId: String, delta: Int) {
        val today = todayUtcDateKey()
        context.missionDataStore.edit { prefs ->
            if (prefs[resetDateKey] != today) {
                prefs.clear()
                prefs[resetDateKey] = today
            }
            val current = prefs[progressKey(missionId)] ?: 0
            prefs[progressKey(missionId)] = current + delta
        }
    }

    suspend fun setMissionClaimed(missionId: String, claimed: Boolean) {
        val today = todayUtcDateKey()
        context.missionDataStore.edit { prefs ->
            if (prefs[resetDateKey] != today) {
                prefs.clear()
                prefs[resetDateKey] = today
            }
            prefs[claimedKey(missionId)] = claimed
        }
    }

    suspend fun tryClaimOnce(missionId: String): Boolean {
        val today = todayUtcDateKey()
        var didClaim = false
        context.missionDataStore.edit { prefs ->
            if (prefs[resetDateKey] != today) {
                prefs.clear()
                prefs[resetDateKey] = today
            }
            val alreadyClaimed = prefs[claimedKey(missionId)] ?: false
            if (!alreadyClaimed) {
                prefs[claimedKey(missionId)] = true
                didClaim = true
            }
        }
        return didClaim
    }

    suspend fun clearAllProgress() {
        val today = todayUtcDateKey()
        context.missionDataStore.edit { prefs ->
            prefs.clear()
            prefs[resetDateKey] = today
        }
    }
}
