package com.example.gridsurge.game

/**
 * Coordinates one-shot interactive tutorial replay launches from Settings into Classic Surge.
 */
object TutorialReplaySessionHolder {
    @Volatile
    private var replayRequested: Boolean = false

    fun requestReplay() {
        replayRequested = true
    }

    fun consumeReplay(): Boolean {
        val pending = replayRequested
        replayRequested = false
        return pending
    }
}
