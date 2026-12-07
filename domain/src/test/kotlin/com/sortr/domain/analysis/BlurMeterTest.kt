package com.sortr.domain.analysis

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlurMeterTest {

    private fun measure(image: GrayImage) = BlurMeter.measure(image.pixels, image.width, image.height)
    private fun score(image: GrayImage) = measure(image).score

    @Test
    fun `a flat image has no edges at all and is plain`() {
        val flat = measure(GrayImage.flat(120))
        assertEquals(0.0, flat.score, 1e-9)
        assertTrue(BlurMeter.isPlain(flat))
        assertFalse(BlurMeter.isBlurry(flat))
    }

    @Test
    fun `blurring lowers the score, more blur lowers it more`() {
        val sharp = GrayImage.scene(7)
        assertTrue(score(sharp) > score(sharp.blurred(1)))
        assertTrue(score(sharp.blurred(1)) > score(sharp.blurred(3)))
    }

    @Test
    fun `a sharp scene is not flagged, a heavily blurred one is, and it isn't plain`() {
        val sharp = GrayImage.scene(8)
        assertFalse(BlurMeter.isBlurry(measure(sharp)))
        val blurred = measure(sharp.blurred(4))
        assertTrue(BlurMeter.isBlurry(blurred))
        assertFalse(BlurMeter.isPlain(blurred))
    }

    @Test
    fun `a sharp subject on a soft background is not blurry`() {
        val sharp = GrayImage.scene(9)
        // A sharp patch a quarter as wide and high as the photo, the rest out of focus.
        val portrait = sharp.blurred(4).withPatchFrom(sharp, 60, 45, 100, 75)
        val wholePhoto = BlurMeter.laplacianVariance(portrait.pixels, portrait.width, portrait.height)
        assertTrue(score(portrait) > 2 * wholePhoto, "the sharp tiles count, not the average")
        assertFalse(BlurMeter.isBlurry(measure(portrait)))
    }

    @Test
    fun `clear skies and dark nights are plain, not blurry`() {
        for (seed in 1..3) {
            for (photo in listOf(GrayImage.sky(seed), GrayImage.night(seed), GrayImage.sky(seed).blurred(2))) {
                val result = measure(photo)
                assertTrue(BlurMeter.isPlain(result), "detail ${result.detail}")
                assertFalse(BlurMeter.isBlurry(result))
            }
        }
    }

    @Test
    fun `a shaken photo is blurry even though edges across the shake stay sharp`() {
        val still = GrayImage.tiles(3)
        assertFalse(BlurMeter.isBlurry(measure(still)))
        val shaken = still.smeared(9)
        // Without the shake check, the sharp horizontal edges would keep it well above the line.
        val tiles = BlurMeter.laplacianVariance(shaken.pixels, shaken.width, shaken.height)
        assertTrue(tiles > BlurMeter.BLURRY_THRESHOLD, "tiles $tiles")
        assertTrue(BlurMeter.isBlurry(measure(shaken)), "score ${score(shaken)}")
    }

    @Test
    fun `stripes are one-sided by nature and not mistaken for shake`() {
        val blinds = measure(GrayImage.stripes())
        assertFalse(BlurMeter.isBlurry(blinds), "score ${blinds.score}")
        assertFalse(BlurMeter.isPlain(blinds))
    }

    @Test
    fun `a fine checkerboard is extremely sharp`() {
        val board = GrayImage(32, 32, IntArray(32 * 32) { if ((it % 32 + it / 32) % 2 == 0) 0 else 255 })
        assertTrue(score(board) > 10_000)
    }

    @Test
    fun `unscored and failed photos are never flagged`() {
        assertFalse(BlurMeter.isBlurry(null))
        assertFalse(BlurMeter.isBlurry(Sharpness(-1.0, -1.0)))
        assertFalse(BlurMeter.isPlain(Sharpness(-1.0, -1.0)))
    }

    @Test
    fun `tiny images score zero instead of failing`() {
        assertEquals(Sharpness(0.0, 0.0), BlurMeter.measure(intArrayOf(1, 2, 3, 4), 2, 2))
    }
}
