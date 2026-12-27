package com.reframe.player.domain

/**
 * Quality-enhancement engine selected in Settings. Both levels upscale every video to 4K output
 * during playback; they differ in how much detail reconstruction is performed.
 */
enum class EnhanceLevel(val id: String) {
    /** Level 1: GPU reconstruction (Catmull-Rom bicubic + screen-scale fine/medium detail). */
    STANDARD("standard"),

    /** Level 2: AI generative super-resolution (moderate extra detail synthesis + edge-directed reconstruction). */
    GENERATIVE("generative");

    companion object {
        fun fromId(id: String?): EnhanceLevel = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}
