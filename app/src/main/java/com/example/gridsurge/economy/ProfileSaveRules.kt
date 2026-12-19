package com.example.gridsurge.economy

/**
 * Pure rules for profile saves and cloud restore.
 */
object ProfileSaveRules {

    /**
     * Picks the star balance when a local profile links to a cloud profile.
     *
     * The higher balance always wins. A player can buy stars as a guest and then sign in,
     * or sign in on a new device. Either way a purchase must never be erased by an older
     * cloud copy, and an older local copy must never erase cloud progress.
     */
    fun mergeOnLink(localStars: Long, cloudStars: Long): Long =
        maxOf(StarLedger.normalize(localStars), StarLedger.normalize(cloudStars))

    /**
     * A saved profile is usable only when it carries a terminal token and a valid balance.
     * A partial write that lost the token or wrote a negative balance must be rejected.
     */
    fun isUsableSave(hasTerminalToken: Boolean, balance: Long): Boolean =
        hasTerminalToken && balance >= 0L
}
