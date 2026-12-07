package com.sortr.domain.analysis

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimilarPhotosTest {

    private val random = Random(7)

    /** A model output: a random direction, so two of these are unrelated. */
    private fun features(): FloatArray = FloatArray(1024) { random.nextFloat() * 2 - 1 }

    /** [base] nudged by [amount] (0 = the same, 1 = as much noise as signal). */
    private fun near(base: FloatArray, amount: Float): FloatArray = FloatArray(base.size) { base[it] + amount * (random.nextFloat() * 2 - 1) }

    private fun vector(features: FloatArray) = ContentVectors.compact(features)

    private val minute = 60_000L

    @Test
    fun `compact vectors keep closeness`() {
        val a = features()
        val same = ContentVectors.similarity(vector(a), vector(a))
        val close = ContentVectors.similarity(vector(a), vector(near(a, 0.2f)))
        val unrelated = ContentVectors.similarity(vector(a), vector(features()))
        assertTrue(same > 0.999, "same: $same")
        assertTrue(close > 0.9, "close: $close")
        assertTrue(unrelated < 0.3, "unrelated: $unrelated")
        assertEquals(ContentVectors.SIZE, vector(a).size)
    }

    @Test
    fun `an all-zero output is unusable`() {
        val empty = ContentVectors.compact(FloatArray(1024))
        assertEquals(0, empty.size)
        assertEquals(false, ContentVectors.isUsable(empty))
    }

    @Test
    fun `a burst groups by content even when the hashes differ`() {
        val scene = features()
        val photos = listOf(
            SimilarCandidate(1, 0x0L, vector(scene), 0),
            SimilarCandidate(2, -1L, vector(near(scene, 0.15f)), 2_000),
            SimilarCandidate(3, 0x0F0F0F0F0F0F0F0FL, vector(near(scene, 0.15f)), 4_000),
        )
        assertEquals(listOf(listOf(1L, 2L, 3L)), SimilarPhotos.groups(photos))
    }

    @Test
    fun `the same scene hours apart is not a burst`() {
        val scene = features()
        val photos = listOf(
            SimilarCandidate(1, 0x0L, vector(scene), 0),
            SimilarCandidate(2, -1L, vector(near(scene, 0.15f)), 3 * 60 * minute),
        )
        assertEquals(emptyList(), SimilarPhotos.groups(photos))
    }

    @Test
    fun `same layout but different content is kept apart`() {
        // Same hash (same shapes), but the model sees different things.
        val photos = listOf(
            SimilarCandidate(1, 0x1234L, vector(features()), 0),
            SimilarCandidate(2, 0x1234L, vector(features()), 10 * 24 * 60 * minute),
        )
        assertEquals(emptyList(), SimilarPhotos.groups(photos))
    }

    @Test
    fun `copies group by hash, also before the model has read them`() {
        val scene = features()
        val photos = listOf(
            SimilarCandidate(1, 0x1234L, vector(scene), 0),
            SimilarCandidate(2, 0x1235L, vector(near(scene, 0.05f)), 30 * 24 * 60 * minute),
            SimilarCandidate(3, -1L, null, 0),
            SimilarCandidate(4, -1L, null, 99 * minute),
            SimilarCandidate(5, -1L, ByteArray(0), 0),
        )
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L, 5L)), SimilarPhotos.groups(photos))
    }

    @Test
    fun `more like this finds the closest first`() {
        val cat = features()
        val photos = listOf(
            10L to vector(near(cat, 0.6f)),
            11L to vector(features()),
            12L to vector(near(cat, 0.1f)),
        )
        assertEquals(listOf(12L, 10L), ContentVectors.nearest(vector(cat), photos, limit = 5, minSimilarity = 0.5))
    }
}
