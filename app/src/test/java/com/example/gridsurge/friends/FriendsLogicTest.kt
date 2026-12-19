package com.example.gridsurge.friends

import com.example.gridsurge.friends.data.FriendsRepository
import com.example.gridsurge.friends.model.CasualDuelRuleset
import com.example.gridsurge.friends.model.FriendDuelHistoryDto
import com.example.gridsurge.friends.model.PresenceActivityStatus
import com.example.gridsurge.friends.util.QrMatrixEncoder
import com.example.gridsurge.leaderboard.model.CloudLeaderboardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendsLogicTest {

    @Test
    fun `normalizeSearchQuery trims whitespace and strips wildcards and commas`() {
        assertEquals("GS-A1B2", FriendsRepository.normalizeSearchQuery("  %GS-A1B2,  "))
        assertEquals("Valkyrie", FriendsRepository.normalizeSearchQuery(" Valkyrie "))
    }

    @Test
    fun `canonicalPairKey orders user IDs symmetrically`() {
        assertEquals("aaa" to "bbb", FriendsRepository.canonicalPairKey("aaa", "bbb"))
        assertEquals("aaa" to "bbb", FriendsRepository.canonicalPairKey("bbb", "aaa"))
    }

    @Test
    fun `filterAndRankForFriends keeps only friends and current user and re-ranks from 1`() {
        val entries = listOf(
            CloudLeaderboardEntry(rank = 1, userId = "stranger_1", callsign = "STRANGER1", score = 9000L),
            CloudLeaderboardEntry(rank = 2, userId = "friend_a", callsign = "ALLY_A", score = 8000L),
            CloudLeaderboardEntry(rank = 3, userId = "stranger_2", callsign = "STRANGER2", score = 7000L),
            CloudLeaderboardEntry(rank = 4, userId = "me_uid", callsign = "ME", score = 6500L, isCurrentUser = true),
            CloudLeaderboardEntry(rank = 5, userId = "friend_b", callsign = "ALLY_B", score = 5000L)
        )

        val filtered = FriendsRepository.filterAndRankForFriends(
            entries = entries,
            friendUserIds = setOf("friend_a", "friend_b"),
            currentUserId = "me_uid"
        )

        assertEquals(3, filtered.size)
        assertEquals(1, filtered[0].rank)
        assertEquals("ALLY_A", filtered[0].callsign)
        assertEquals(2, filtered[1].rank)
        assertEquals("ME", filtered[1].callsign)
        assertEquals(true, filtered[1].isCurrentUser)
        assertEquals(3, filtered[2].rank)
        assertEquals("ALLY_B", filtered[2].callsign)
    }

    @Test
    fun `sanitizeErrorMessage strips HTTP headers and translates RLS or duplicate errors`() {
        val rlsDump = IllegalStateException(
            "new row violates row-level security policy for table \"friendships\"\nURL: https://example.supabase.co/rest/v1/friendships\nHeaders: [Authorization=[Bearer secret]]"
        )
        assertEquals(
            "Session check failed — please sign in again.",
            FriendsRepository.sanitizeErrorMessage(rlsDump, "Fallback")
        )

        val dupDump = IllegalStateException("duplicate key value violates unique constraint \"idx_friendships_unordered_pair\" (23505)")
        assertEquals(
            "Request or link already exists — check Requests.",
            FriendsRepository.sanitizeErrorMessage(dupDump, "Fallback")
        )
    }

    @Test
    fun `computeSynchronizedRemainingMs subtracts navigation drift and does not clamp casual up to 3s`() {
        val remainingCasual = FriendsRepository.computeSynchronizedRemainingMs(
            startEpochMs = 100_000L,
            serverNowMs = 95_000L, // 5000ms raw server delta
            capturedAtMonoMs = 1_000L,
            currentMonoMs = 3_600L, // 2600ms elapsed navigating to GameScreen
            isCasualFriendDuel = true
        )
        assertEquals(2400L, remainingCasual)

        val remainingRanked = FriendsRepository.computeSynchronizedRemainingMs(
            startEpochMs = 100_000L,
            serverNowMs = 95_000L,
            capturedAtMonoMs = 1_000L,
            currentMonoMs = 3_600L,
            isCasualFriendDuel = false
        )
        assertEquals(3000L, remainingRanked)
    }

    @Test
    fun `formatCompactScore formats thousands and millions concisely`() {
        assertEquals("950", FriendsRepository.formatCompactScore(950L))
        assertEquals("6.8K", FriendsRepository.formatCompactScore(6825L))
        assertEquals("130.9K", FriendsRepository.formatCompactScore(130933L))
        assertEquals("1M", FriendsRepository.formatCompactScore(1_000_000L))
        assertEquals("1.5M", FriendsRepository.formatCompactScore(1_500_000L))
    }

    @Test
    fun `isProfileOnline matches 90 second heartbeat window`() {
        val now = 500_000L
        assertFalse(FriendsRepository.isProfileOnline(0L, now))
        assertTrue(FriendsRepository.isProfileOnline(now - 30_000L, now))
        assertTrue(FriendsRepository.isProfileOnline(now - 90_000L, now))
        assertFalse(FriendsRepository.isProfileOnline(now - 95_000L, now))
    }

    @Test
    fun `computeHeadToHeadSummary counts wins losses streak and best score accurately`() {
        val history = listOf(
            FriendDuelHistoryDto(id = "4", roomId = "r4", playerAId = "me", playerBId = "rival", winnerId = "me", playerAScore = 14_000L, playerBScore = 9_000L),
            FriendDuelHistoryDto(id = "3", roomId = "r3", playerAId = "rival", playerBId = "me", winnerId = "me", playerAScore = 11_000L, playerBScore = 18_500L),
            FriendDuelHistoryDto(id = "2", roomId = "r2", playerAId = "me", playerBId = "rival", winnerId = "rival", playerAScore = 8_000L, playerBScore = 12_000L),
            FriendDuelHistoryDto(id = "1", roomId = "r1", playerAId = "me", playerBId = "other", winnerId = "me", playerAScore = 99_000L, playerBScore = 1_000L)
        )

        val summary = FriendsRepository.computeHeadToHeadSummary("me", "rival", history)
        assertEquals(2, summary.wins)
        assertEquals(1, summary.losses)
        assertEquals(2, summary.currentWinStreak)
        assertEquals(18_500L, summary.bestScore)
        assertEquals(3, summary.recentMatches.size)
    }

    @Test
    fun `resolvePresenceStatus and extractTerminalIdFromDeepLink handle all cases`() {
        val now = 1_000_000L
        assertEquals(PresenceActivityStatus.OFFLINE, FriendsRepository.resolvePresenceStatus(0L, "IN_CLASH", now))
        assertEquals(PresenceActivityStatus.IN_CLASH, FriendsRepository.resolvePresenceStatus(now - 10_000L, "IN_CLASH", now))
        assertEquals(PresenceActivityStatus.IN_HUB, FriendsRepository.resolvePresenceStatus(now - 10_000L, "unknown", now))

        assertEquals("#GS-5171", FriendsRepository.extractTerminalIdFromDeepLink("gridsurge://add/GS-5171"))
        assertEquals("#GS-8635", FriendsRepository.extractTerminalIdFromDeepLink("Add me! #GS-8635"))
        assertEquals("#GS-1000", FriendsRepository.extractTerminalIdFromDeepLink("gs-1000"))
        assertEquals(null, FriendsRepository.extractTerminalIdFromDeepLink("no code here"))
    }

    @Test
    fun `CasualDuelRuleset resolves duration and sabotage multipliers`() {
        assertEquals(CasualDuelRuleset.STANDARD, CasualDuelRuleset.fromWire("standard"))
        assertEquals(CasualDuelRuleset.PURE_SKILL, CasualDuelRuleset.fromWire("PURE_SKILL"))
        assertEquals(0, CasualDuelRuleset.PURE_SKILL.sabotageMultiplier)
        assertEquals(CasualDuelRuleset.HYPER_60S, CasualDuelRuleset.fromWire("hyper_60s"))
        assertEquals(60, CasualDuelRuleset.HYPER_60S.durationSec)
        assertEquals(2, CasualDuelRuleset.HYPER_60S.sabotageMultiplier)
    }

    @Test
    fun `QrMatrixEncoder produces valid square deterministic finder patterns`() {
        val m1 = QrMatrixEncoder.encode("gridsurge://add/GS-5171")
        val m2 = QrMatrixEncoder.encode("gridsurge://add/GS-5171")
        assertEquals(25, m1.size)
        assertEquals(25, m1[0].size)

        // Top-left 7x7 finder outer border and inner 3x3 dark center
        assertTrue(m1[0][0])
        assertTrue(m1[0][6])
        assertTrue(m1[6][0])
        assertFalse(m1[1][1])
        assertTrue(m1[3][3])
        // Top-right & bottom-left finder centers
        assertTrue(m1[3][21])
        assertTrue(m1[21][3])
        // Mandatory dark module for version 2 at (4*2+9, 8) = (17, 8)
        assertTrue(m1[17][8])
        // Deterministic encoding
        assertTrue(m1.indices.all { r -> m1[r].contentEquals(m2[r]) })
    }
}
