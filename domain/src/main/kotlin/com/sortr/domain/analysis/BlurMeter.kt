package com.sortr.domain.analysis

/**
 * What the blur check found: how sharp the sharpest part of the photo is, and how much there is
 * in it at all.
 */
data class Sharpness(
    /** Variance of the Laplacian in the sharpest tiles, lowered for shake. Lower is blurrier. */
    val score: Double,
    /** Share of the photo (0–1) with visible edges, at fine or coarse scale. Near 0 is plain. */
    val detail: Double,
)

/**
 * Sharpness check on a small greyscale copy (512 px on the long side).
 *
 * - The photo is cut into a 4×4 grid and each tile is scored with the variance of the Laplacian
 *   (a second-derivative edge filter). The score is the average of the two sharpest tiles, so a
 *   sharp subject on a soft background isn't called blurry.
 * - "Detail" is how much of the photo has edges at all, measured on the photo and on a much
 *   smaller copy of it. A blurry photo still has shapes on the small copy; a clear sky, a white
 *   wall or a dark night has almost nothing at either size. Those are "plain", not blurry.
 * - Shake smears a photo in one direction: fine detail disappears along that direction only.
 *   When the photo's edges are much more one-sided than its broad shapes are, the score is
 *   lowered accordingly.
 */
object BlurMeter {

    /** Photos scoring below this are blurry, unless they're plain. Calibrated for 512 px copies. */
    const val BLURRY_THRESHOLD = 100.0

    /** Photos with less detail than this are plain. */
    const val PLAIN_DETAIL = 0.01

    private const val GRID = 4
    private const val SHARPEST_TILES = 2

    /** Neighbouring pixels differing by more than this (0–255, |dx| + |dy|) count as an edge. */
    private const val FINE_EDGE = 24

    /** The same on the 1/8 size copy, where averaging has already evened out the noise. */
    private const val COARSE_EDGE = 12
    private const val COARSE_BLOCK = 8

    /** Block size for comparing the photo's own direction balance against its broad shapes. */
    private const val SHAPE_BLOCK = 4

    /** Edges this one-sided (see [directionBalance]) look like shake… */
    private const val SHAKE_RATIO = 0.45

    /** …as long as the broad shapes are clearly less one-sided than that. */
    private const val SHAKE_MARGIN = 0.8

    /** A sharp photo's direction balance; shake lowers the score by the square of the shortfall. */
    private const val BALANCED = 0.7

    /** [gray] holds one 0–255 value per pixel, row by row. */
    fun measure(gray: IntArray, width: Int, height: Int): Sharpness {
        require(gray.size >= width * height) { "Bad image size" }
        if (width < 3 || height < 3) return Sharpness(0.0, 0.0)
        val tiles = sharpestTiles(gray, width, height)
        val balance = directionBalance(gray, width, height)
        val shapes = blocks(gray, width, height, SHAPE_BLOCK)
        val shapeBalance = shapes?.let { directionBalance(it.pixels, it.width, it.height) } ?: 1.0
        val shaken = balance < SHAKE_RATIO && balance < SHAKE_MARGIN * shapeBalance
        val score = if (shaken) tiles * (balance / BALANCED).let { it * it } else tiles
        val coarse = blocks(gray, width, height, COARSE_BLOCK)
        val detail = maxOf(
            edgeShare(gray, width, height, FINE_EDGE),
            coarse?.let { edgeShare(it.pixels, it.width, it.height, COARSE_EDGE) } ?: 0.0,
        )
        return Sharpness(score, detail)
    }

    /** Variance of the Laplacian over a window of the image. */
    fun laplacianVariance(gray: IntArray, width: Int, height: Int, x0: Int = 0, y0: Int = 0, x1: Int = width, y1: Int = height): Double {
        require(gray.size >= width * height) { "Bad image size" }
        var sum = 0.0
        var sumOfSquares = 0.0
        var count = 0
        for (y in maxOf(y0, 1) until minOf(y1, height - 1)) {
            val row = y * width
            for (x in maxOf(x0, 1) until minOf(x1, width - 1)) {
                val i = row + x
                val laplacian = gray[i - 1] + gray[i + 1] + gray[i - width] + gray[i + width] - 4 * gray[i]
                sum += laplacian
                sumOfSquares += laplacian.toDouble() * laplacian
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return sumOfSquares / count - mean * mean
    }

    fun isBlurry(sharpness: Sharpness?): Boolean =
        sharpness != null && sharpness.score >= 0 && sharpness.score < BLURRY_THRESHOLD && !isPlain(sharpness)

    fun isPlain(sharpness: Sharpness?): Boolean = sharpness != null && sharpness.detail >= 0 && sharpness.detail < PLAIN_DETAIL

    private fun sharpestTiles(gray: IntArray, width: Int, height: Int): Double {
        val scores = DoubleArray(GRID * GRID)
        for (ty in 0 until GRID) for (tx in 0 until GRID) {
            scores[ty * GRID + tx] = laplacianVariance(
                gray, width, height,
                x0 = tx * width / GRID, y0 = ty * height / GRID,
                x1 = (tx + 1) * width / GRID, y1 = (ty + 1) * height / GRID,
            )
        }
        scores.sortDescending()
        return scores.take(SHARPEST_TILES).average()
    }

    /**
     * How even the edge energy is between opposite directions (left–right against up–down, and
     * the two diagonals): 1 is even, near 0 means one direction has almost none. Comparing in
     * pairs keeps patterns that are only diagonal, like a fine checkerboard, from looking shaken.
     */
    private fun directionBalance(gray: IntArray, width: Int, height: Int): Double {
        if (width < 2 || height < 2) return 1.0
        var horizontal = 0.0
        var vertical = 0.0
        var diagonal = 0.0
        var antiDiagonal = 0.0
        for (y in 0 until height - 1) {
            val row = y * width
            for (x in 0 until width - 1) {
                val i = row + x
                val p = gray[i]
                horizontal += square(gray[i + 1] - p)
                vertical += square(gray[i + width] - p)
                diagonal += square(gray[i + width + 1] - p)
                antiDiagonal += square(gray[i + width] - gray[i + 1])
            }
        }
        return minOf(evenness(horizontal, vertical), evenness(diagonal, antiDiagonal))
    }

    private fun evenness(a: Double, b: Double): Double = if (maxOf(a, b) <= 0.0) 1.0 else minOf(a, b) / maxOf(a, b)

    /** Share of pixels whose difference to the right and below neighbours exceeds [threshold]. */
    private fun edgeShare(gray: IntArray, width: Int, height: Int, threshold: Int): Double {
        if (width < 2 || height < 2) return 0.0
        var edges = 0
        for (y in 0 until height - 1) {
            val row = y * width
            for (x in 0 until width - 1) {
                val i = row + x
                if (kotlin.math.abs(gray[i + 1] - gray[i]) + kotlin.math.abs(gray[i + width] - gray[i]) > threshold) edges++
            }
        }
        return edges.toDouble() / ((width - 1) * (height - 1))
    }

    private class Small(val width: Int, val height: Int, val pixels: IntArray)

    /** Average of each [size]×[size] block: a smaller copy. Null when it would be under 2×2. */
    private fun blocks(gray: IntArray, width: Int, height: Int, size: Int): Small? {
        val w = width / size
        val h = height / size
        if (w < 2 || h < 2) return null
        val out = IntArray(w * h)
        for (by in 0 until h) for (bx in 0 until w) {
            var sum = 0
            for (y in by * size until (by + 1) * size) {
                val row = y * width
                for (x in bx * size until (bx + 1) * size) sum += gray[row + x]
            }
            out[by * w + bx] = sum / (size * size)
        }
        return Small(w, h, out)
    }

    private fun square(v: Int): Double = v.toDouble() * v
}
