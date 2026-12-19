package com.example.gridsurge.leaderboard.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.gridsurge.audio.SfxManager
import com.example.gridsurge.audio.SfxType
import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.leaderboard.data.LeaderboardRepository
import com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry
import com.example.gridsurge.leaderboard.model.GameModeType
import com.example.gridsurge.leaderboard.model.LeaderboardScopeFilter
import com.example.gridsurge.leaderboard.model.LeaderboardSyncState
import com.example.gridsurge.meta.PlayerProfileManager
import io.github.jan.supabase.gotrue.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LeaderboardViewModel(
    private val repository: LeaderboardRepository,
    private val profileManager: PlayerProfileManager,
    private val currentUserId: String,
    initialMode: GameModeType = GameModeType.DAILY_GLITCH
) : ViewModel() {

    private val _selectedMode = MutableStateFlow(initialMode)
    val selectedMode: StateFlow<GameModeType> = _selectedMode.asStateFlow()

    private val _scopeFilter = MutableStateFlow(LeaderboardScopeFilter.GLOBAL)
    val scopeFilter: StateFlow<LeaderboardScopeFilter> = _scopeFilter.asStateFlow()

    private val _syncState = MutableStateFlow<LeaderboardSyncState>(LeaderboardSyncState.Idle)
    val syncState: StateFlow<LeaderboardSyncState> = _syncState.asStateFlow()

    private val friendsRepository = FriendsRepository()
    private var cachedGlobalEntries: List<CloudLeaderboardEntry> = emptyList()
    private var cachedFriendUserIds: Set<String> = emptySet()
    private var cachedActiveAuthUserId: String = ""

    init {
        loadLeaderboard(initialMode)
    }

    fun selectMode(mode: GameModeType) {
        if (_selectedMode.value == mode) return
        SfxManager.playSfx(SfxType.SNAP_TICK)
        _selectedMode.value = mode
        loadLeaderboard(mode)
    }

    fun selectScope(scope: LeaderboardScopeFilter) {
        if (_scopeFilter.value == scope) return
        SfxManager.playSfx(SfxType.SNAP_TICK)
        _scopeFilter.value = scope
        if (scope == LeaderboardScopeFilter.FRIENDS && cachedFriendUserIds.isEmpty()) {
            viewModelScope.launch {
                cachedFriendUserIds = friendsRepository.fetchFriendUserIds(currentUserId)
                publishFilteredState()
            }
        } else {
            publishFilteredState()
        }
    }

    private fun publishFilteredState() {
        if (_syncState.value !is LeaderboardSyncState.Success && cachedGlobalEntries.isEmpty()) return
        val effectiveEntries = if (_scopeFilter.value == LeaderboardScopeFilter.FRIENDS) {
            FriendsRepository.filterAndRankForFriends(
                entries = cachedGlobalEntries,
                friendUserIds = cachedFriendUserIds,
                currentUserId = cachedActiveAuthUserId
            )
        } else {
            cachedGlobalEntries
        }
        val activeUserEntry = if (cachedActiveAuthUserId.isNotBlank()) {
            effectiveEntries.firstOrNull { it.isCurrentUser }
        } else null

        _syncState.value = LeaderboardSyncState.Success(
            topEntries = effectiveEntries,
            currentUserEntry = activeUserEntry,
            totalCompetitors = effectiveEntries.size
        )
    }

    fun loadLeaderboard(mode: GameModeType) {
        _syncState.value = LeaderboardSyncState.Loading
        viewModelScope.launch {
            val result = repository.fetchLeaderboard(mode, currentUserId)
            result.onSuccess { (entries, _) ->
                val activeAuthUserId = try {
                    com.example.gridsurge.network.SupabaseClientProvider.client.auth.currentSessionOrNull()?.user?.id ?: ""
                } catch (_: Exception) { "" }

                cachedActiveAuthUserId = activeAuthUserId
                val isAuthenticated = activeAuthUserId.isNotBlank()
                if (isAuthenticated) {
                    cachedFriendUserIds = friendsRepository.fetchFriendUserIds(currentUserId)
                } else {
                    cachedFriendUserIds = emptySet()
                }

                val currentCallsign = profileManager.callsign.value
                val currentTitle = profileManager.activeTitle.value
                val currentBadge = profileManager.activeBadgeRes.value

                cachedGlobalEntries = entries.map { entry ->
                    if (isAuthenticated && entry.userId == activeAuthUserId) {
                        entry.copy(
                            callsign = currentCallsign,
                            title = currentTitle,
                            badgeResId = currentBadge,
                            isCurrentUser = true
                        )
                    } else {
                        entry.copy(isCurrentUser = false)
                    }
                }

                publishFilteredState()
            }.onFailure { error ->
                _syncState.value = LeaderboardSyncState.Error(error.localizedMessage ?: "UPLINK TIMEOUT")
            }
        }
    }
}
