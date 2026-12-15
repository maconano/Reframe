package com.reframe.player.data

/** Bundled demo clips that show the adaptive reframing engine at work. */
object SampleCatalog {
    data class Spec(
        val assetPath: String,
        val fileName: String,
        val title: String,
        val blurb: String,
    )

    val specs: List<Spec> = listOf(
        Spec(
            assetPath = "demo/alpine_lake_43_in_916.mp4",
            fileName = "demo_alpine_lake_43_in_916.mp4",
            title = "Alpine Lake",
            blurb = "4:3 picture inside a 9:16 frame",
        ),
        Spec(
            assetPath = "demo/midnight_drive_43_in_169.mp4",
            fileName = "demo_midnight_drive_43_in_169.mp4",
            title = "Midnight Drive",
            blurb = "4:3 picture pillarboxed in 16:9",
        ),
        Spec(
            assetPath = "demo/neon_rain_916.mp4",
            fileName = "demo_neon_rain_916.mp4",
            title = "Neon Rain",
            blurb = "True 9:16, full frame",
        ),
    )

    fun byFileName(fileName: String): Spec? = specs.firstOrNull { it.fileName == fileName }
}
