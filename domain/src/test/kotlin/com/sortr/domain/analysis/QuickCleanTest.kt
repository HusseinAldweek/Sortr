package com.sortr.domain.analysis

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuickCleanTest {

    @Test
    fun `bigger savings and surer reasons come first`() {
        val ranked = QuickClean.rank(
            listOf(
                CleanCandidate(1, CleanReason.OLD_WHATSAPP, 1_000_000),
                CleanCandidate(2, CleanReason.EXACT_COPY, 1_000_000),
                CleanCandidate(3, CleanReason.BIG_VIDEO, 500_000_000),
            ),
        )
        assertEquals(listOf(3L, 2L, 1L), ranked.map { it.photoId })
    }

    @Test
    fun `a photo found twice appears once, with its strongest reason`() {
        val ranked = QuickClean.rank(
            listOf(
                CleanCandidate(1, CleanReason.SIMILAR, 2_000_000),
                CleanCandidate(1, CleanReason.EXACT_COPY, 2_000_000),
            ),
        )
        assertEquals(1, ranked.size)
        assertEquals(CleanReason.EXACT_COPY, ranked.single().reason)
    }

    @Test
    fun `blurrier photos score higher`() {
        val sharpish = CleanCandidate(1, CleanReason.BLURRY, 1_000_000, blurScore = BlurMeter.BLURRY_THRESHOLD * 0.9)
        val veryBlurry = CleanCandidate(2, CleanReason.BLURRY, 1_000_000, blurScore = 0.0)
        assertTrue(veryBlurry.score > sharpish.score)
        assertEquals(1_000_000.0, veryBlurry.score, 0.001)
    }

    @Test
    fun `the session is capped`() {
        val many = (1L..500L).map { CleanCandidate(it, CleanReason.OLD_SCREENSHOT, it) }
        assertEquals(QuickClean.LIMIT, QuickClean.rank(many).size)
    }
}
