package com.reframe.player

import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.player.SuperResolutionEffect
import org.junit.Assert.assertEquals
import org.junit.Test

class SuperResolutionEffectTest {

    @Test
    fun matchesOutputToDisplayResolution() {
        // 1080p-class phone (1080x2400): both landscape and portrait sources are reconstructed to
        // the screen's long side instead of an always-4K frame that the view would minify again.
        val landscape = SuperResolutionEffect.targetSize(1920, 1080, 2400)
        assertEquals(2400, landscape.width)
        assertEquals(1350, landscape.height)
        val portrait = SuperResolutionEffect.targetSize(1080, 1920, 2400)
        assertEquals(1350, portrait.width)
        assertEquals(2400, portrait.height)

        // 720p source on the same screen is upscaled to the same display-matched size.
        val hd720 = SuperResolutionEffect.targetSize(1280, 720, 2400)
        assertEquals(2400, hd720.width)
        assertEquals(1350, hd720.height)

        // 4K and 8K sources are downscaled in the shader (anti-aliased) to the display size.
        val uhdOnPhone = SuperResolutionEffect.targetSize(3840, 2160, 2400)
        assertEquals(2400, uhdOnPhone.width)
        assertEquals(1350, uhdOnPhone.height)
        val eightKOnPhone = SuperResolutionEffect.targetSize(7680, 4320, 2400)
        assertEquals(2400, eightKOnPhone.width)
        assertEquals(1350, eightKOnPhone.height)
    }

    @Test
    fun keepsUpTo4KOn4KDisplaysAndClampsTinyScreens() {
        val uhd = SuperResolutionEffect.targetSize(1920, 1080, 3840)
        assertEquals(3840, uhd.width)
        assertEquals(2160, uhd.height)

        // Screens larger than 4K are capped at 4K UHD.
        val huge = SuperResolutionEffect.targetSize(1920, 1080, 5120)
        assertEquals(3840, huge.width)
        assertEquals(2160, huge.height)

        // Very small windows/screens still get at least a 1280 px long side.
        val small = SuperResolutionEffect.targetSize(640, 360, 720)
        assertEquals(1280, small.width)
        assertEquals(720, small.height)
    }

    @Test
    fun preservesAspectRatioForNon16By9Sources() {
        val size = SuperResolutionEffect.targetSize(854, 480, 2400)
        assertEquals(2400, size.width)
        assertEquals(1349, size.height)
        val portrait = SuperResolutionEffect.targetSize(1080, 1920, 2400)
        assertEquals(1350, portrait.width)
        assertEquals(2400, portrait.height)
    }

    @Test
    fun fallsBackTo4KWhenDisplaySizeIsUnknown() {
        assertEquals(3840, SuperResolutionEffect.targetSize(640, 360).width)
        assertEquals(2160, SuperResolutionEffect.targetSize(640, 360).height)
        assertEquals(3840, SuperResolutionEffect.targetSize(1920, 1080, 0).width)
        assertEquals(2160, SuperResolutionEffect.targetSize(1920, 1080, 0).height)
    }

    @Test
    fun bothLevelsBuildOneCombinedEffect() {
        assertEquals(1, SuperResolutionEffect.build(EnhanceLevel.STANDARD).size)
        assertEquals(1, SuperResolutionEffect.build(EnhanceLevel.GENERATIVE).size)
        assertEquals(1, SuperResolutionEffect.build().size)
    }
}
