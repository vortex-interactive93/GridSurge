package com.example.gridsurge.economy

/** Purchase state, copied from Google Play so this package stays free of Android types. */
enum class PurchaseGrantState { PURCHASED, PENDING, OTHER }

data class PurchaseGrantInput(
    val productId: String,
    val state: PurchaseGrantState,
    val isAcknowledged: Boolean,
    val quantity: Int,
    /** True when this purchase token was already granted on this install. */
    val tokenAlreadyGranted: Boolean,
    val includesNoAds: Boolean,
    /** Catalog star amount for one unit, bonus already included. */
    val starAmountPerUnit: Long
)

/**
 * What to do with one purchase. [starsToGrant] of 0 means "no star credit".
 */
data class PurchaseGrantPlan(
    val starsToGrant: Long,
    val grantNoAds: Boolean,
    val acknowledge: Boolean,
    val consume: Boolean,
    val markTokenGranted: Boolean
)

/**
 * Pure purchase decision rules for Google Play Billing.
 *
 * The rules protect three things:
 * 1. One purchase token grants stars at most once.
 * 2. The no-ads bundle credits stars only once, because the bundle is acknowledged and
 *    never consumed. A repeated restore must not mint new stars.
 * 3. A star pack is consumed so Play removes it from the owned list, and the token marker
 *    stops a replay from the restore path from granting twice.
 */
object PurchaseGrantRules {

    fun plan(input: PurchaseGrantInput): PurchaseGrantPlan {
        if (input.state != PurchaseGrantState.PURCHASED) {
            return PurchaseGrantPlan(0L, false, false, false, false)
        }

        if (input.includesNoAds) {
            // Acknowledged bundles are permanent. They re-appear on every restore, so the
            // star credit is tied to the first acknowledgement only.
            val firstGrant = !input.tokenAlreadyGranted && !input.isAcknowledged
            val stars = if (firstGrant) {
                StarLedger.grantForQuantity(input.starAmountPerUnit, input.quantity)
            } else {
                0L
            }
            return PurchaseGrantPlan(
                starsToGrant = stars,
                grantNoAds = true,
                acknowledge = !input.isAcknowledged,
                consume = false,
                markTokenGranted = true
            )
        }

        val stars = if (input.tokenAlreadyGranted) {
            0L
        } else {
            StarLedger.grantForQuantity(input.starAmountPerUnit, input.quantity)
        }
        return PurchaseGrantPlan(
            starsToGrant = stars,
            grantNoAds = false,
            acknowledge = false,
            consume = true,
            markTokenGranted = true
        )
    }
}
