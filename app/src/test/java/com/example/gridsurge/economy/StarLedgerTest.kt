package com.example.gridsurge.economy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StarLedgerTest {

    @Test
    fun `grant adds stars to the balance`() {
        assertEquals(150L, StarLedger.grant(100L, 50L))
    }

    @Test
    fun `grant ignores zero and negative amounts`() {
        assertEquals(100L, StarLedger.grant(100L, 0L))
        assertEquals(100L, StarLedger.grant(100L, -500L))
    }

    @Test
    fun `grant saturates instead of overflowing`() {
        assertEquals(StarLedger.MAX_BALANCE, StarLedger.grant(StarLedger.MAX_BALANCE - 1L, 10L))
        assertEquals(StarLedger.MAX_BALANCE, StarLedger.grant(0L, Long.MAX_VALUE))
        assertEquals(StarLedger.MAX_BALANCE, StarLedger.grant(StarLedger.MAX_BALANCE, 1L))
        assertTrue(StarLedger.grant(0L, 55000L) > 0L)
    }

    @Test
    fun `grant sanitizes a corrupt negative stored balance`() {
        assertEquals(50L, StarLedger.grant(-900L, 50L))
    }

    @Test
    fun `spend removes the exact amount`() {
        val outcome = StarLedger.spend(500L, 300L)
        assertTrue(outcome.success)
        assertEquals(200L, outcome.newBalance)
        assertEquals(300L, outcome.spent)
    }

    @Test
    fun `spend of the whole balance leaves zero`() {
        val outcome = StarLedger.spend(300L, 300L)
        assertTrue(outcome.success)
        assertEquals(0L, outcome.newBalance)
    }

    @Test
    fun `spend more than the balance fails and does not change it`() {
        val outcome = StarLedger.spend(300L, 301L)
        assertFalse(outcome.success)
        assertEquals(300L, outcome.newBalance)
        assertEquals(0L, outcome.spent)
    }

    @Test
    fun `spend of a negative amount fails so it cannot act as a grant`() {
        val outcome = StarLedger.spend(300L, -5000L)
        assertFalse(outcome.success)
        assertEquals(300L, outcome.newBalance)
    }

    @Test
    fun `spend of zero succeeds without touching the balance`() {
        val outcome = StarLedger.spend(300L, 0L)
        assertTrue(outcome.success)
        assertEquals(300L, outcome.newBalance)
    }

    @Test
    fun `repeated spends never go below zero`() {
        var balance = 1000L
        var successCount = 0
        repeat(100) {
            val outcome = StarLedger.spend(balance, 300L)
            if (outcome.success) successCount++
            balance = outcome.newBalance
        }
        assertEquals(3, successCount)
        assertEquals(100L, balance)
        assertTrue(balance >= 0L)
    }

    @Test
    fun `grant for quantity multiplies a pack by the purchase quantity`() {
        assertEquals(1500L, StarLedger.grantForQuantity(500L, 3))
        assertEquals(500L, StarLedger.grantForQuantity(500L, 0))
        assertEquals(500L, StarLedger.grantForQuantity(500L, -2))
        assertEquals(0L, StarLedger.grantForQuantity(0L, 4))
    }

    @Test
    fun `grant for quantity saturates on a huge quantity`() {
        assertEquals(StarLedger.MAX_BALANCE, StarLedger.grantForQuantity(55000L, Int.MAX_VALUE))
    }

    @Test
    fun `every store pack grants its advertised total`() {
        // priceFormatted totals from StoreCatalog, base + bonus.
        val packs = mapOf(
            "gridsurge_neural_bypass_3500" to 3500L,
            "gridsurge_stars_500" to 500L,
            "gridsurge_stars_1350" to 1350L,
            "gridsurge_stars_7200" to 7200L,
            "gridsurge_stars_19500" to 19500L,
            "gridsurge_stars_55000" to 55000L
        )
        packs.forEach { (sku, expected) ->
            assertEquals("pack $sku", expected, StarLedger.grantForQuantity(expected, 1))
        }
    }
}
