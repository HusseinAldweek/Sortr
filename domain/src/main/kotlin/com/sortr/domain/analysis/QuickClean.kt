package com.sortr.domain.analysis

/** Why Quick clean suggests deleting a photo or video. */
enum class CleanReason(
    /** How sure Sortr is that it can go, from 0 to 1. */
    val confidence: Double,
) {
    /** A byte-for-byte copy of a photo that's being kept. */
    EXACT_COPY(1.0),

    /** Out of focus; [CleanCandidate.blurScore] says how badly. */
    BLURRY(0.6),

    /** A screenshot older than [QuickClean.OLD_SCREENSHOT_DAYS] days. */
    OLD_SCREENSHOT(0.8),

    /** One of the biggest videos. */
    BIG_VIDEO(0.5),

    /** A weaker shot in a group of similar photos. */
    SIMILAR(0.6),

    /** WhatsApp media older than [QuickClean.OLD_WHATSAPP_DAYS] days. */
    OLD_WHATSAPP(0.4),
}

data class CleanCandidate(
    val photoId: Long,
    val reason: CleanReason,
    val sizeBytes: Long,
    /** For [CleanReason.BLURRY]: the sharpness score (lower is blurrier). */
    val blurScore: Double? = null,
) {
    /** Bytes saved, weighted by how sure Sortr is. */
    val score: Double
        get() {
            val confidence = if (reason == CleanReason.BLURRY && blurScore != null) {
                // The blurrier, the surer: up to 1.0 for a photo with no sharp edges at all.
                reason.confidence + (1.0 - reason.confidence) * (1.0 - (blurScore / BlurMeter.BLURRY_THRESHOLD).coerceIn(0.0, 1.0))
            } else {
                reason.confidence
            }
            return sizeBytes.coerceAtLeast(1) * confidence
        }
}

/** Ranks what Quick clean shows: best first, each photo once, at most [LIMIT]. */
object QuickClean {
    const val LIMIT = 200
    const val OLD_SCREENSHOT_DAYS = 30
    const val OLD_WHATSAPP_DAYS = 30

    /** How many of the biggest videos are considered. */
    const val BIG_VIDEOS = 50

    /** How many of the blurriest photos are considered. */
    const val BLURRIEST = 300

    fun rank(candidates: Collection<CleanCandidate>, limit: Int = LIMIT): List<CleanCandidate> =
        candidates
            // A photo found for several reasons keeps its strongest one.
            .groupBy { it.photoId }
            .map { (_, same) -> same.maxBy { it.score } }
            .sortedWith(compareByDescending<CleanCandidate> { it.score }.thenByDescending { it.photoId })
            .take(limit)
}
