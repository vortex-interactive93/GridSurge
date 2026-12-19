package com.example.gridsurge.economy

/**
 * Pure star balance rules. No Android types, so unit tests can call it directly.
 *
 * Star balances are stored as Int in SharedPreferences. Every grant and spend in the
 * game must go through these functions so that the balance can never go below zero
 * and can never wrap around.
 */
object StarLedger {

    /** Largest balance the Int-backed preference can hold. */
    const val MAX_BALANCE: Long = Int.MAX_VALUE.toLong()

    /** Result of a spend attempt. A failed spend never changes the balance. */
    data class SpendOutcome(
        val success: Boolean,
        val newBalance: Long,
        val spent: Long
    )

    fun normalize(balance: Long): Long = balance.coerceIn(0L, MAX_BALANCE)

    /**
     * Adds [amount] stars. Negative and zero amounts are ignored.
     * The result saturates at [MAX_BALANCE] instead of overflowing.
     */
    fun grant(balance: Long, amount: Long): Long {
        val base = normalize(balance)
        if (amount <= 0L) return base
        if (amount >= MAX_BALANCE - base) return MAX_BALANCE
        return base + amount
    }

    /**
     * Removes [amount] stars. Fails when the balance is too low. A failed spend
     * leaves the balance untouched, so an item is never bought for free.
     */
    fun spend(balance: Long, amount: Long): SpendOutcome {
        val base = normalize(balance)
        if (amount < 0L) return SpendOutcome(false, base, 0L)
        if (amount == 0L) return SpendOutcome(true, base, 0L)
        if (amount > base) return SpendOutcome(false, base, 0L)
        return SpendOutcome(true, base - amount, amount)
    }

    /** Multiplies a per-unit grant by a Play purchase quantity and saturates. */
    fun grantForQuantity(perUnit: Long, quantity: Int): Long {
        val qty = quantity.coerceAtLeast(1).toLong()
        if (perUnit <= 0L) return 0L
        if (perUnit > Long.MAX_VALUE / qty) return MAX_BALANCE
        return (perUnit * qty).coerceIn(0L, MAX_BALANCE)
    }
}
