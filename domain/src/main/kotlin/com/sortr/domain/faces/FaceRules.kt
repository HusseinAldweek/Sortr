package com.sortr.domain.faces

import kotlin.math.abs

/** A face box in pixels. */
data class PixelBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val area: Long get() = (right - left).coerceAtLeast(0).toLong() * (bottom - top).coerceAtLeast(0)

    fun intersectionArea(other: PixelBox): Long {
        val w = (minOf(right, other.right) - maxOf(left, other.left)).coerceAtLeast(0)
        val h = (minOf(bottom, other.bottom) - maxOf(top, other.top)).coerceAtLeast(0)
        return w.toLong() * h
    }
}

enum class FaceQuality {
    /** Small or turned away: may join an existing person, but never starts a new one. */
    WEAK,
    GOOD,
}

/** Which detected faces are worth recognising. Sizes are in pixels of the image the face was found in. */
object FaceRules {
    const val MIN_FACE_PX = 80
    const val GOOD_FACE_PX = 112

    /** With "Include small faces", the smallest face looked for in the 1920 px second pass. */
    const val SMALL_FACE_PX = 48

    /** A face from the second pass that overlaps a known one this much (of the smaller box) is that face. */
    const val SAME_FACE_OVERLAP = 0.3f

    private const val MAX_YAW = 40f
    private const val MAX_PITCH = 30f
    private const val MAX_ROLL = 45f
    private const val GOOD_YAW = 20f
    private const val GOOD_PITCH = 20f

    /** Overlap, as a share of the smaller box, above which two boxes are taken to be one face. */
    const val DUPLICATE_OVERLAP = 0.5f

    /**
     * The detector sometimes reports one face several times with nested boxes. Returns the
     * indices of the boxes to keep: largest first, dropping any box that mostly overlaps one
     * already kept.
     */
    fun distinctFaces(boxes: List<PixelBox>, maxOverlap: Float = DUPLICATE_OVERLAP): List<Int> {
        val kept = mutableListOf<Int>()
        for (index in boxes.indices.sortedByDescending { boxes[it].area }) {
            val box = boxes[index]
            val duplicate = kept.any { keptIndex ->
                val other = boxes[keptIndex]
                val smaller = minOf(box.area, other.area)
                smaller > 0 && box.intersectionArea(other).toFloat() / smaller > maxOverlap
            }
            if (!duplicate && box.area > 0) kept += index
        }
        return kept.sorted()
    }

    /**
     * A video's frames often show the same person several times. Returns the indices of the
     * faces to keep, one per person: good faces first, then the larger, dropping any face that
     * looks like one already kept (cosine similarity at or above [samePerson]).
     */
    fun onePerPerson(
        embeddings: List<FloatArray>,
        qualities: List<FaceQuality>,
        sizes: List<Int>,
        samePerson: Float,
    ): List<Int> {
        val kept = mutableListOf<Int>()
        val order = embeddings.indices.sortedWith(compareByDescending<Int> { qualities[it].ordinal }.thenByDescending { sizes[it] })
        for (index in order) {
            if (kept.none { FaceMath.cosine(embeddings[it], embeddings[index]) >= samePerson }) kept += index
        }
        return kept.sorted()
    }

    /**
     * Below this sharpness a face is too blurry to shape a person: it can still join one, but
     * counts as weak. Sharpness here is the variance of the Laplacian on the 112 px face picture
     * the model sees, divided by the variance of its brightness, so a dark or low-contrast face
     * isn't mistaken for a blurry one. Sharp test faces score 0.2–0.4, a blurred one 0.02.
     */
    const val MIN_FACE_SHARPNESS = 0.08

    /** [laplacianVariance] relative to [brightnessVariance]: see [MIN_FACE_SHARPNESS]. */
    fun relativeSharpness(laplacianVariance: Double, brightnessVariance: Double): Double =
        laplacianVariance / (brightnessVariance + 1.0)

    /** Null means skip the face: too small, or the head is turned too far. */
    fun classify(widthPx: Int, heightPx: Int, yaw: Float, pitch: Float, roll: Float, minPx: Int = MIN_FACE_PX): FaceQuality? {
        if (minOf(widthPx, heightPx) < minPx) return null
        if (abs(yaw) > MAX_YAW || abs(pitch) > MAX_PITCH || abs(roll) > MAX_ROLL) return null
        val good = minOf(widthPx, heightPx) >= GOOD_FACE_PX && abs(yaw) <= GOOD_YAW && abs(pitch) <= GOOD_PITCH
        return if (good) FaceQuality.GOOD else FaceQuality.WEAK
    }

    /**
     * The faces from a second, closer look that are new: [found] boxes that don't overlap any of
     * the [known] ones. Boxes in any common unit (e.g. 1/10,000 of the photo).
     */
    fun newFaces(found: List<PixelBox>, known: List<PixelBox>): List<Int> = found.indices.filter { i ->
        known.none { other ->
            val smaller = minOf(found[i].area, other.area)
            smaller > 0 && found[i].intersectionArea(other).toFloat() / smaller > SAME_FACE_OVERLAP
        }
    }

    /** The quality gate's last check: a blurry face picture is weak whatever its size and angle. */
    fun withSharpness(quality: FaceQuality, sharpness: Double): FaceQuality =
        if (sharpness < MIN_FACE_SHARPNESS) FaceQuality.WEAK else quality
}
