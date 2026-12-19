package com.example.gridsurge.debug

/**
 * Temporary DEBUG-only state holder for staging scripted Ad Capture shots from Android Studio.
 */
object AdDirectorSessionHolder {
    enum class ShotType {
        CLASSIC_CASCADE,
        CLASH_DEFICIT_FLIP
    }

    @Volatile
    private var active: Boolean = false

    @Volatile
    var selectedSkinKey: String = "singularity"

    @Volatile
    var selectedShot: ShotType = ShotType.CLASSIC_CASCADE

    fun stageCascadeShot(skinKey: String = "singularity") {
        selectedShot = ShotType.CLASSIC_CASCADE
        selectedSkinKey = skinKey
        active = true
    }

    fun stageClashDeficitFlipShot(skinKey: String = "void") {
        selectedShot = ShotType.CLASH_DEFICIT_FLIP
        selectedSkinKey = skinKey
        active = true
    }

    fun peekIsActive(): Boolean = active

    fun consumeIsActive(): Boolean {
        val current = active
        active = false
        return current
    }

    fun clear() {
        active = false
    }
}
