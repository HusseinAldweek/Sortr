package com.sortr.domain.analysis

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CategoryCorrectionsTest {

    private val random = Random(11)

    private fun features(): FloatArray = FloatArray(1024) { random.nextFloat() * 2 - 1 }

    private fun near(base: FloatArray, amount: Float): FloatArray = FloatArray(base.size) { base[it] + amount * (random.nextFloat() * 2 - 1) }

    private fun vector(features: FloatArray) = ContentVectors.compact(features)

    @Test
    fun `a photo very like a corrected one follows it`() {
        val meme = features()
        assertTrue(CategoryCorrections.followsCorrection(vector(near(meme, 0.1f)), listOf(vector(meme))))
    }

    @Test
    fun `unrelated, unread and unreadable photos stay`() {
        val corrected = listOf(vector(features()))
        assertFalse(CategoryCorrections.followsCorrection(vector(features()), corrected))
        assertFalse(CategoryCorrections.followsCorrection(null, corrected))
        assertFalse(CategoryCorrections.followsCorrection(ByteArray(0), corrected))
        assertFalse(CategoryCorrections.followsCorrection(vector(features()), emptyList()))
    }

    @Test
    fun `only the corrected category is taken away`() {
        val receipt = features()
        val mask = SmartCategory.RECEIPTS.bit or SmartCategory.DOCUMENTS.bit
        val result = CategoryCorrections.apply(
            mask,
            vector(near(receipt, 0.1f)),
            mapOf(SmartCategory.RECEIPTS to listOf(vector(receipt)), SmartCategory.PETS to listOf(vector(receipt))),
        )
        assertEquals(SmartCategory.DOCUMENTS.bit, result)
    }

    @Test
    fun `a photo unlike every correction keeps its categories`() {
        val mask = SmartCategory.MEMES.bit
        assertEquals(mask, CategoryCorrections.apply(mask, vector(features()), mapOf(SmartCategory.MEMES to listOf(vector(features())))))
    }
}
