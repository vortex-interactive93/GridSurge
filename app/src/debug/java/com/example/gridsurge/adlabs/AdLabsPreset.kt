package com.example.gridsurge.adlabs

/** DEBUG-ONLY: identifies which scripted ad-capture fixture a preset loads. */
enum class AdLabsFixture {
    CASCADE_HOOK,
    SCORE_57K,
    CLASH_COMEBACK,
    SKIN_SHOWCASE,
    OVERDRIVE_PULSE
}

/** DEBUG-ONLY: one Ad Labs hub card. */
data class AdLabsPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val tag: String,
    val isClash: Boolean,
    val fixture: AdLabsFixture,
    val defaultSkinKey: String
)

/** DEBUG-ONLY catalog of scripted ad-recording stages shown on the Ad Labs hub. */
object AdLabsPresets {
    val all: List<AdLabsPreset> = listOf(
        AdLabsPreset(
            id = "cascade_hook",
            title = "CASCADE HOOK",
            subtitle = "2-drop Quad Cross-Clear + Double 3x3 Pulse Surge",
            tag = "CLASSIC",
            isClash = false,
            fixture = AdLabsFixture.CASCADE_HOOK,
            defaultSkinKey = "singularity"
        ),
        AdLabsPreset(
            id = "score_57k",
            title = "57K SCORE CHALLENGE",
            subtitle = "High-score board at 56,450 with a hot streak - one clean clear tips it over 57K",
            tag = "CLASSIC",
            isClash = false,
            fixture = AdLabsFixture.SCORE_57K,
            defaultSkinKey = "supernova"
        ),
        AdLabsPreset(
            id = "comeback_flip",
            title = "LEAD LOST / LEAD SECURED COMEBACK",
            subtitle = "Clash Deficit Flip - rival leads 21,900 to 18,400 with 11s left, then flip the lead",
            tag = "CLASH",
            isClash = true,
            fixture = AdLabsFixture.CLASH_COMEBACK,
            defaultSkinKey = "void"
        ),
        AdLabsPreset(
            id = "skin_showcase",
            title = "SKIN SHOWCASE",
            subtitle = "Clean-start board for cycling block skins with the SKIN button",
            tag = "CLASSIC",
            isClash = false,
            fixture = AdLabsFixture.SKIN_SHOWCASE,
            defaultSkinKey = "singularity"
        ),
        AdLabsPreset(
            id = "overdrive_pulse",
            title = "OVERDRIVE / PULSE NODE",
            subtitle = "Multi-node Pulse chain board with an active Overdrive streak",
            tag = "CLASSIC",
            isClash = false,
            fixture = AdLabsFixture.OVERDRIVE_PULSE,
            defaultSkinKey = "tesseract"
        )
    )

    fun byId(id: String): AdLabsPreset? = all.firstOrNull { it.id == id }
}
