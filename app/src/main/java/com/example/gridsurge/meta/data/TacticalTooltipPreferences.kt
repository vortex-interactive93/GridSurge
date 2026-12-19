package com.example.gridsurge.meta.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.tacticalTooltipDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gridsurge_tactical_tooltips"
)

data class TacticalTooltipState(
    val hasSeenPulseNode: Boolean = false,
    val hasSeenPhaseReserve: Boolean = false,
    val isLoaded: Boolean = false,
)

class TacticalTooltipPreferences(private val context: Context) {

    private object Keys {
        val SEEN_PULSE_NODE = booleanPreferencesKey("seen_pulse_node_tooltip")
        val SEEN_PHASE_RESERVE = booleanPreferencesKey("seen_phase_reserve_tooltip")
    }

    val stateFlow: Flow<TacticalTooltipState> = context.tacticalTooltipDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            TacticalTooltipState(
                hasSeenPulseNode = prefs[Keys.SEEN_PULSE_NODE] ?: false,
                hasSeenPhaseReserve = prefs[Keys.SEEN_PHASE_RESERVE] ?: false,
                isLoaded = true
            )
        }

    suspend fun markPulseNodeSeen() {
        context.tacticalTooltipDataStore.edit { prefs ->
            prefs[Keys.SEEN_PULSE_NODE] = true
        }
    }

    suspend fun markPhaseReserveSeen() {
        context.tacticalTooltipDataStore.edit { prefs ->
            prefs[Keys.SEEN_PHASE_RESERVE] = true
        }
    }
}
