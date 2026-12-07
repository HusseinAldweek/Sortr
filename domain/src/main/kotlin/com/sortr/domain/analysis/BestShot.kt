package com.sortr.domain.analysis

import kotlin.math.abs
import kotlin.math.ln

/**
 * Which photo in a burst is the best shot: sharp, eyes open, smiling, well exposed. Used to
 * star one photo in each group of similar photos.
 */
object BestShot {

    private const val SHARP_ONLY = 0.75
    private const val EXPOSURE_ONLY = 0.25
    private const val SHARP_WITH_FACES = 0.45
    private const val FACES = 0.35
    private const val EXPOSURE_WITH_FACES = 0.2
    private const val UNKNOWN = 0.5

    /** Open eyes matter more than a smile. */
    private const val EYES = 0.65
    private const val SMILE = 0.35

    /**
     * 0–1. Sharpness counts relative to the [sharpest] photo in the group, on a log scale, so a
     * photo half as sharp as the sharpest loses a little, a blurry one a lot. Faces only count
     * when the group has some ([withFaces]); then a photo where no face was found counts as
     * having bad ones (someone turned away), and one not checked yet as average.
     */
    fun quality(candidate: DuplicateCandidate, sharpest: Double, withFaces: Boolean): Double {
        val sharpness = (candidate.sharpness ?: 0.0).coerceAtLeast(0.0)
        val sharp = if (sharpest <= 0.0) 0.0 else ln(1 + sharpness) / ln(1 + sharpest)
        val exposure = candidate.exposure?.takeIf { it >= 0 } ?: UNKNOWN
        if (!withFaces) return SHARP_ONLY * sharp + EXPOSURE_ONLY * exposure
        val faces = when {
            candidate.faces == null -> UNKNOWN
            candidate.faces < 0 -> 0.0
            else -> candidate.faces
        }
        return SHARP_WITH_FACES * sharp + FACES * faces + EXPOSURE_WITH_FACES * exposure
    }

    /** One face, from the detector's 0–1 probabilities; a missing one counts as average. */
    fun faceScore(leftEyeOpen: Float?, rightEyeOpen: Float?, smiling: Float?): Double {
        val eyes = listOfNotNull(leftEyeOpen, rightEyeOpen).map { it.toDouble() }.ifEmpty { listOf(UNKNOWN) }.average()
        return EYES * eyes + SMILE * (smiling?.toDouble() ?: UNKNOWN)
    }

    /**
     * A photo's faces together: the average, pulled down by the worst one, since one person
     * blinking spoils a group photo. −1 when there are no faces.
     */
    fun photoScore(faces: List<Double>): Double = if (faces.isEmpty()) -1.0 else (faces.average() + faces.min()) / 2
}

/** How well exposed a photo is, from its greyscale copy: 1 is good, 0 is black or blown out. */
object Exposure {
    private const val BLACK = 8
    private const val WHITE = 247
    private const val MIDDLE = 120.0

    /** How far the average brightness can be from the middle before it starts to cost. */
    private const val LATITUDE = 50.0
    private const val FALLOFF = 70.0
    private const val CLIPPING_COST = 1.5

    fun score(gray: IntArray, width: Int, height: Int): Double {
        val count = width * height
        require(gray.size >= count) { "Bad image size" }
        if (count == 0) return 0.0
        var clipped = 0
        var sum = 0L
        for (i in 0 until count) {
            val v = gray[i]
            if (v <= BLACK || v >= WHITE) clipped++
            sum += v
        }
        val mean = sum.toDouble() / count
        val offCentre = ((abs(mean - MIDDLE) - LATITUDE) / FALLOFF).coerceAtLeast(0.0)
        return (1.0 - CLIPPING_COST * clipped / count - offCentre).coerceIn(0.0, 1.0)
    }
}
