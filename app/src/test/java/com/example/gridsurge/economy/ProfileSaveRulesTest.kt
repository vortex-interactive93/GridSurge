package com.example.gridsurge.economy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSaveRulesTest {

    @Test
    fun `cloud restore never erases stars bought on this device`() {
        // Player bought 3500 as a guest, cloud copy is older.
        assertEquals(3500L, ProfileSaveRules.mergeOnLink(3500L, 100L))
    }

    @Test
    fun `cloud restore brings progress to a fresh device`() {
        // Fresh install starts at 25 stars, cloud holds real progress.
        assertEquals(8600L, ProfileSaveRules.mergeOnLink(25L, 8600L))
    }

    @Test
    fun `equal balances stay equal`() {
        assertEquals(700L, ProfileSaveRules.mergeOnLink(700L, 700L))
    }

    @Test
    fun `a failed cloud download of zero does not wipe the local balance`() {
        assertEquals(25L, ProfileSaveRules.mergeOnLink(25L, 0L))
    }

    @Test
    fun `corrupt negative balances are sanitized before merge`() {
        assertEquals(0L, ProfileSaveRules.mergeOnLink(-500L, -20L))
        assertEquals(40L, ProfileSaveRules.mergeOnLink(-500L, 40L))
    }

    @Test
    fun `partial save without a token is rejected`() {
        assertFalse(ProfileSaveRules.isUsableSave(hasTerminalToken = false, balance = 900L))
    }

    @Test
    fun `save with a negative balance is rejected`() {
        assertFalse(ProfileSaveRules.isUsableSave(hasTerminalToken = true, balance = -1L))
    }

    @Test
    fun `save with a token and a valid balance is usable`() {
        assertTrue(ProfileSaveRules.isUsableSave(hasTerminalToken = true, balance = 0L))
    }
}
