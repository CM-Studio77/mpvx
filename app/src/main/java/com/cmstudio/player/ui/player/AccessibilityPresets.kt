package com.cmstudio.player.ui.player

/**
 * FCC / US-style Closed Caption (CC) accessibility presets for subtitle readability
 * and hearing-friendly dialogue clarity.
 */
data class ClosedCaptionPreset(
    val id: String,
    val label: String,
    val description: String,
    val fontScale: Float,
    val opaqueBackgroundAlpha: Float,
    val boldText: Boolean,
    val preferDialogueBoost: Boolean,
    val preferMonoAudio: Boolean
)

object AccessibilityPresets {
    val ALL: List<ClosedCaptionPreset> = listOf(
        ClosedCaptionPreset(
            id = "STANDARD",
            label = "Standard",
            description = "Balanced clean subtitles with subtle shadow",
            fontScale = 1.0f,
            opaqueBackgroundAlpha = 0.0f,
            boldText = false,
            preferDialogueBoost = false,
            preferMonoAudio = false
        ),
        ClosedCaptionPreset(
            id = "US_CC_BOX",
            label = "US Closed Caption (Box)",
            description = "High-contrast white text inside an opaque black box",
            fontScale = 1.15f,
            opaqueBackgroundAlpha = 0.85f,
            boldText = true,
            preferDialogueBoost = false,
            preferMonoAudio = false
        ),
        ClosedCaptionPreset(
            id = "LARGE_ACCESSIBLE",
            label = "Large Accessible",
            description = "Extra-large bold captions for low-vision comfort",
            fontScale = 1.4f,
            opaqueBackgroundAlpha = 0.9f,
            boldText = true,
            preferDialogueBoost = false,
            preferMonoAudio = false
        ),
        ClosedCaptionPreset(
            id = "DIALOGUE_CLARITY",
            label = "Dialogue Clarity + Mono",
            description = "Boosts vocals, compresses loud blasts, and downmixes to mono",
            fontScale = 1.15f,
            opaqueBackgroundAlpha = 0.8f,
            boldText = true,
            preferDialogueBoost = true,
            preferMonoAudio = true
        )
    )

    fun byId(id: String): ClosedCaptionPreset =
        ALL.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ALL.first()
}
