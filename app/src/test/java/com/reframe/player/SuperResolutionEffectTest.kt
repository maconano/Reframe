package com.reframe.player

import com.reframe.player.domain.EnhanceLevel
import com.reframe.player.player.SuperResolutionEffect
import org.junit.Assert.assertEquals
import org.junit.Test

class SuperResolutionEffectTest {

    @Test
    fun upscalesEverySourceTo4K() {
        // 360p, 480p, 720p and 1080p all become 3840 px wide (4K UHD, 16:9).
        assertEquals(3840, SuperResolutionEffect.targetSize(640, 360).width)
        assertEquals(2160, SuperResolutionEffect.targetSize(640, 360).height)
        assertEquals(3840, SuperResolutionEffect.targetSize(1280, 720).width)
        assertEquals(2160, SuperResolutionEffect.targetSize(1280, 720).height)
        assertEquals(3840, SuperResolutionEffect.targetSize(1920, 1080).width)
        assertEquals(2160, SuperResolutionEffect.targetSize(1920, 1080).height)
    }

    @Test
    fun preservesAspectRatioForNon16By9Sources() {
        val size = SuperResolutionEffect.targetSize(854, 480)
        assertEquals(3840, size.width)
        assertEquals(2158, size.height)
        val portrait = SuperResolutionEffect.targetSize(1080, 1920)
        assertEquals(2160, portrait.width)
        assertEquals(3840, portrait.height)
    }

    @Test
    fun keepsSourcesAlreadyAtOrAbove4K() {
        val uhd = SuperResolutionEffect.targetSize(3840, 2160)
        assertEquals(3840, uhd.width)
        assertEquals(2160, uhd.height)
        val eightK = SuperResolutionEffect.targetSize(7680, 4320)
        assertEquals(7680, eightK.width)
        assertEquals(4320, eightK.height)
    }

    @Test
    fun bothLevelsRunReconstructionThenDetailPass() {
        assertEquals(2, SuperResolutionEffect.build(EnhanceLevel.STANDARD).size)
        assertEquals(2, SuperResolutionEffect.build(EnhanceLevel.GENERATIVE).size)
        assertEquals(2, SuperResolutionEffect.build().size)
    }
}
