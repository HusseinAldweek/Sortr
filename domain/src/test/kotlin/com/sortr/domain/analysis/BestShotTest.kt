package com.sortr.domain.analysis

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BestShotTest {

    private fun shot(id: Long, sharp: Double, faces: Double? = null, exposure: Double? = 0.9, size: Long = 1_000) =
        DuplicateCandidate(id, pixels = 12_000_000, sharpness = sharp, sizeBytes = size, dateTaken = id, faces = faces, exposure = exposure)

    @Test
    fun `in a burst without faces the sharpest shot wins`() {
        assertEquals(2L, DuplicateFinder.pickBest(listOf(shot(1, 300.0), shot(2, 2_400.0), shot(3, 40.0))))
    }

    @Test
    fun `open eyes beat a slightly sharper shot with someone blinking`() {
        val blinking = shot(1, 3_000.0, faces = BestShot.photoScore(listOf(BestShot.faceScore(0.05f, 0.1f, 0.7f))))
        val eyesOpen = shot(2, 1_800.0, faces = BestShot.photoScore(listOf(BestShot.faceScore(0.95f, 0.9f, 0.6f))))
        assertEquals(2L, DuplicateFinder.pickBest(listOf(blinking, eyesOpen)))
    }

    @Test
    fun `a blurry shot loses even with a big smile`() {
        val blurry = shot(1, 25.0, faces = BestShot.photoScore(listOf(BestShot.faceScore(0.95f, 0.95f, 0.99f))))
        val sharp = shot(2, 2_500.0, faces = BestShot.photoScore(listOf(BestShot.faceScore(0.9f, 0.9f, 0.3f))))
        assertEquals(2L, DuplicateFinder.pickBest(listOf(blurry, sharp)))
    }

    @Test
    fun `a shot where the face wasn't found counts as worse than one with open eyes`() {
        val turnedAway = shot(1, 2_000.0, faces = -1.0)
        val facing = shot(2, 1_500.0, faces = BestShot.photoScore(listOf(BestShot.faceScore(0.9f, 0.9f, 0.5f))))
        assertEquals(2L, DuplicateFinder.pickBest(listOf(turnedAway, facing)))
    }

    @Test
    fun `one person blinking spoils a group photo`() {
        val open = BestShot.faceScore(0.95f, 0.95f, 0.5f)
        val closed = BestShot.faceScore(0.05f, 0.05f, 0.5f)
        val oneBlinking = BestShot.photoScore(listOf(open, open, open, closed))
        val allOpen = BestShot.photoScore(listOf(open, open, open, BestShot.faceScore(0.8f, 0.8f, 0.4f)))
        assertTrue(allOpen > oneBlinking + 0.2)
        assertEquals(-1.0, BestShot.photoScore(emptyList()))
    }

    @Test
    fun `a dark or blown-out shot loses to a well exposed one`() {
        val dark = shot(1, 1_500.0, exposure = 0.1)
        val good = shot(2, 1_200.0, exposure = 0.95)
        assertEquals(2L, DuplicateFinder.pickBest(listOf(dark, good)))
    }

    @Test
    fun `a smaller copy never wins over a full-size one`() {
        val small = DuplicateCandidate(1, pixels = 3_000_000, sharpness = 5_000.0, sizeBytes = 1, dateTaken = 1, faces = 0.9, exposure = 1.0)
        val full = DuplicateCandidate(2, pixels = 12_000_000, sharpness = 200.0, sizeBytes = 1, dateTaken = 2, faces = 0.2, exposure = 0.3)
        assertEquals(2L, DuplicateFinder.pickBest(listOf(small, full)))
    }

    @Test
    fun `exposure is good for a normal photo and bad for black or white ones`() {
        val scene = GrayImage.scene(4)
        assertTrue(Exposure.score(scene.pixels, scene.width, scene.height) > 0.8)
        val black = GrayImage.flat(3)
        assertEquals(0.0, Exposure.score(black.pixels, black.width, black.height))
        val white = GrayImage.flat(252)
        assertEquals(0.0, Exposure.score(white.pixels, white.width, white.height))
        val dim = scene.map { it / 4 }
        assertTrue(Exposure.score(dim.pixels, dim.width, dim.height) < 0.5)
    }
}
