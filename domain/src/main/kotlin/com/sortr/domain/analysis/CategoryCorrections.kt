package com.sortr.domain.analysis

/**
 * Taking photos out of a category ("not a receipt") teaches Sortr: other photos that look very
 * much like a corrected one leave that category too, now and when new photos are read. Nothing
 * is trained; it's a nearest-neighbour check against the corrected photos.
 */
object CategoryCorrections {

    /**
     * How alike a photo must be to a corrected one to follow it out of the category. High on
     * purpose: it catches most copies and bursts of the corrected photo (78% in tests) but only
     * the very closest photos of the same kind, so correct members aren't taken out.
     */
    const val MATCH_SIMILARITY = 0.90

    /** True when [vector] is close enough to one of [corrected] (photos taken out of the category). */
    fun followsCorrection(vector: ByteArray?, corrected: List<ByteArray>): Boolean {
        if (!ContentVectors.isUsable(vector)) return false
        return corrected.any { ContentVectors.isUsable(it) && ContentVectors.similarity(vector!!, it) >= MATCH_SIMILARITY }
    }

    /** [mask] without the categories whose corrected photos [vector] looks like. */
    fun apply(mask: Int, vector: ByteArray?, correctedByCategory: Map<SmartCategory, List<ByteArray>>): Int {
        var result = mask
        for ((category, corrected) in correctedByCategory) {
            if (result and category.bit != 0 && followsCorrection(vector, corrected)) result = result and category.bit.inv()
        }
        return result
    }
}
