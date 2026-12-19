package com.example.gridsurge.economy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchaseGrantRulesTest {

    private fun bundle(
        acknowledged: Boolean = false,
        alreadyGranted: Boolean = false,
        quantity: Int = 1
    ) = PurchaseGrantInput(
        productId = "gridsurge_neural_bypass_3500",
        state = PurchaseGrantState.PURCHASED,
        isAcknowledged = acknowledged,
        quantity = quantity,
        tokenAlreadyGranted = alreadyGranted,
        includesNoAds = true,
        starAmountPerUnit = 3500L
    )

    private fun starPack(
        alreadyGranted: Boolean = false,
        quantity: Int = 1,
        amount: Long = 500L
    ) = PurchaseGrantInput(
        productId = "gridsurge_stars_500",
        state = PurchaseGrantState.PURCHASED,
        isAcknowledged = false,
        quantity = quantity,
        tokenAlreadyGranted = alreadyGranted,
        includesNoAds = false,
        starAmountPerUnit = amount
    )

    @Test
    fun `pending purchase grants nothing`() {
        val plan = PurchaseGrantRules.plan(starPack().copy(state = PurchaseGrantState.PENDING))
        assertEquals(0L, plan.starsToGrant)
        assertFalse(plan.grantNoAds)
        assertFalse(plan.consume)
        assertFalse(plan.acknowledge)
    }

    @Test
    fun `first bundle purchase grants 3500 stars and no ads`() {
        val plan = PurchaseGrantRules.plan(bundle())
        assertEquals(3500L, plan.starsToGrant)
        assertTrue(plan.grantNoAds)
        assertTrue(plan.acknowledge)
        assertFalse("bundle is a non-consumable", plan.consume)
    }

    @Test
    fun `duplicate replay of the same bundle token grants no extra stars`() {
        val plan = PurchaseGrantRules.plan(bundle(acknowledged = true, alreadyGranted = true))
        assertEquals(0L, plan.starsToGrant)
        assertTrue("entitlement must stay", plan.grantNoAds)
        assertFalse(plan.acknowledge)
    }

    @Test
    fun `restore of an already acknowledged bundle grants no second credit`() {
        val plan = PurchaseGrantRules.plan(bundle(acknowledged = true))
        assertEquals(0L, plan.starsToGrant)
        assertTrue(plan.grantNoAds)
    }

    @Test
    fun `bundle token already recorded but not acknowledged grants no credit`() {
        val plan = PurchaseGrantRules.plan(bundle(acknowledged = false, alreadyGranted = true))
        assertEquals(0L, plan.starsToGrant)
        assertTrue("we still must acknowledge it", plan.acknowledge)
    }

    @Test
    fun `first star pack purchase grants its 500 stars and is consumed`() {
        val plan = PurchaseGrantRules.plan(starPack())
        assertEquals(500L, plan.starsToGrant)
        assertTrue(plan.consume)
        assertFalse(plan.acknowledge)
        assertFalse(plan.grantNoAds)
    }

    @Test
    fun `replayed star pack token grants no extra stars`() {
        val plan = PurchaseGrantRules.plan(starPack(alreadyGranted = true))
        assertEquals(0L, plan.starsToGrant)
        assertTrue("still consume so Play drops it from the owned list", plan.consume)
    }

    @Test
    fun `star pack quantity multiplies the credit`() {
        val plan = PurchaseGrantRules.plan(starPack(quantity = 3))
        assertEquals(1500L, plan.starsToGrant)
    }

    @Test
    fun `overlord pack grants its full 55000 stars`() {
        val plan = PurchaseGrantRules.plan(
            starPack(amount = 55000L)
        )
        assertEquals(55000L, plan.starsToGrant)
    }

    @Test
    fun `two purchases processed in a row grant once each and never twice`() {
        val tokens = mutableSetOf<String>()
        var balance = 0L

        fun process(token: String) {
            val plan = PurchaseGrantRules.plan(
                starPack(alreadyGranted = token in tokens)
            )
            balance = StarLedger.grant(balance, plan.starsToGrant)
            if (plan.markTokenGranted) tokens.add(token)
        }

        process("token-a")
        process("token-a")
        process("token-a")
        assertEquals(500L, balance)

        process("token-b")
        assertEquals(1000L, balance)
        assertEquals(2, tokens.size)
    }

    @Test
    fun `a crash between grant and marker never double credits on replay`() {
        // The atomic writer grants and marks in one commit. This test pins the rule it relies on:
        // once the token is marked, the same token grants nothing.
        var balance = 0L
        var marked = false

        val first = PurchaseGrantRules.plan(starPack(alreadyGranted = marked))
        balance = StarLedger.grant(balance, first.starsToGrant)
        marked = true

        repeat(5) {
            val replay = PurchaseGrantRules.plan(starPack(alreadyGranted = marked))
            balance = StarLedger.grant(balance, replay.starsToGrant)
        }
        assertEquals(500L, balance)
    }

    @Test
    fun `an interrupted purchase that was never marked is credited on the next try`() {
        // Simulated crash before the marker: nothing was granted, nothing marked.
        var balance = 100L
        var marked = false

        val plan = PurchaseGrantRules.plan(starPack(alreadyGranted = marked))
        // crash here, before grant and marker
        assertEquals(100L, balance)

        val retry = PurchaseGrantRules.plan(starPack(alreadyGranted = marked))
        balance = StarLedger.grant(balance, retry.starsToGrant)
        if (retry.markTokenGranted) marked = true

        assertEquals(600L, balance)
        assertTrue(marked)
    }
}
