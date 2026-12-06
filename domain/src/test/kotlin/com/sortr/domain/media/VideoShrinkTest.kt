package com.sortr.domain.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoShrinkTest {

    @Test
    fun `a minute of 1080p is about 61 MB`() {
        assertEquals(60_960_000, VideoShrink.estimatedBytes(60_000, ShrinkQuality.HD_1080))
        assertEquals(30_960_000, VideoShrink.estimatedBytes(60_000, ShrinkQuality.HD_720))
    }

    @Test
    fun `a big 4K minute is worth shrinking, a small clip isn't`() {
        val fourK = 350_000_000L
        assertEquals(fourK - 60_960_000, VideoShrink.saving(fourK, 60_000, ShrinkQuality.HD_1080))
        assertTrue(VideoShrink.worthIt(fourK, 60_000, ShrinkQuality.HD_720))
        // Already about the target size: saving less than 15% doesn't count.
        assertFalse(VideoShrink.worthIt(65_000_000, 60_000, ShrinkQuality.HD_1080))
        assertEquals(0, VideoShrink.saving(fourK, null, ShrinkQuality.HD_1080))
    }

    @Test
    fun `the short side shrinks, portrait or landscape, never up`() {
        assertEquals(1920 to 1080, VideoShrink.targetSize(3840, 2160, ShrinkQuality.HD_1080))
        assertEquals(720 to 1280, VideoShrink.targetSize(2160, 3840, ShrinkQuality.HD_720))
        assertEquals(640 to 480, VideoShrink.targetSize(640, 480, ShrinkQuality.HD_720))
        // Odd sizes become even.
        assertEquals(1080 to 1350, VideoShrink.targetSize(1081, 1351, ShrinkQuality.HD_1080))
    }

    @Test
    fun `copies get a small suffix and an mp4 ending`() {
        assertEquals("Trip_small.mp4", VideoShrink.copyName("Trip.mov"))
        assertEquals("VID_2024.01_small.mp4", VideoShrink.copyName("VID_2024.01.mp4"))
        assertEquals("clip_small.mp4", VideoShrink.copyName("clip"))
    }
}
