package com.sortr.domain.analysis

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VideoSimilarityTest {

    private val frames = listOf(0x0F0F0F0F0F0F0F0FL, 0x123456789ABCDEFL, -0x1L)

    /** Same frames with [bits] low bits flipped in each. */
    private fun nudged(bits: Int) = frames.map { it xor ((1L shl bits) - 1) }

    @Test
    fun `the same clip saved twice matches`() {
        val a = HashedVideo(1, 60_000, frames)
        val b = HashedVideo(2, 61_000, nudged(4))
        assertTrue(VideoSimilarity.similar(a, b))
    }

    @Test
    fun `different lengths or different pictures don't match`() {
        val a = HashedVideo(1, 60_000, frames)
        assertFalse(VideoSimilarity.similar(a, HashedVideo(2, 70_000, frames)))
        assertFalse(VideoSimilarity.similar(a, HashedVideo(3, 60_000, nudged(20))))
        assertFalse(VideoSimilarity.similar(a, HashedVideo(4, 60_000, frames.take(2))))
    }

    @Test
    fun `groups join chains and leave loners out`() {
        val videos = listOf(
            HashedVideo(1, 60_000, frames),
            HashedVideo(2, 62_000, nudged(3)),
            HashedVideo(3, 64_000, nudged(6)),
            HashedVideo(4, 30_000, frames.map { it.inv() }),
            HashedVideo(5, 0, frames),
        )
        assertEquals(listOf(listOf(1L, 2L, 3L)), VideoSimilarity.groups(videos).map { it.sorted() })
    }

    @Test
    fun `hashes survive saving, including negative ones`() {
        assertEquals(frames, VideoSimilarity.decode(VideoSimilarity.encode(frames)))
        assertEquals(emptyList(), VideoSimilarity.decode(null))
    }
}
