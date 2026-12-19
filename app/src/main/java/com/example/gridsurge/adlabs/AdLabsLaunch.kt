package com.example.gridsurge.adlabs

/**
 * Minimal, release-safe contract for a pending Ad Labs launch.
 *
 * Only the debug source set ever creates an instance. The release stub never
 * returns one, so this type carries no UI, routes or strings.
 */
data class AdLabsLaunch(
    val presetId: String,
    val isClash: Boolean,
    val skinKey: String
)
