package com.sortr.domain.analysis

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * "What's in this photo", as a short list of numbers from the on-device image model. Photos of
 * the same scene or the same kind of thing get vectors pointing the same way; [similarity]
 * measures how close two are.
 *
 * The model gives about a thousand numbers per photo. A fixed random ±1 projection brings them
 * down to [SIZE], which keeps the angles between vectors nearly the same, and each number is
 * stored in one signed byte: 256 bytes per photo.
 */
object ContentVectors {

    const val SIZE = 256

    /** Fixed, so vectors made on different days (and phones) can be compared. */
    private const val SEED = 0x536F727472L

    @Volatile
    private var projection: Projection? = null

    private class Projection(val inputSize: Int, val signs: Array<BooleanArray>)

    private fun projectionFor(inputSize: Int): Array<BooleanArray> {
        projection?.takeIf { it.inputSize == inputSize }?.let { return it.signs }
        val random = Random(SEED)
        val signs = Array(SIZE) { BooleanArray(inputSize) { random.nextBoolean() } }
        projection = Projection(inputSize, signs)
        return signs
    }

    /** The model's output, made compact. An all-zero output gives an empty array (unusable). */
    fun compact(features: FloatArray): ByteArray {
        val signs = projectionFor(features.size)
        val projected = FloatArray(SIZE) { row ->
            val plus = signs[row]
            var sum = 0f
            for (i in features.indices) sum += if (plus[i]) features[i] else -features[i]
            sum
        }
        val largest = projected.maxOf { abs(it) }
        if (largest == 0f || largest.isNaN()) return ByteArray(0)
        return ByteArray(SIZE) { (projected[it] / largest * 127f).roundToInt().coerceIn(-127, 127).toByte() }
    }

    /** Cosine similarity: 1 for the same direction, around 0 for unrelated photos. */
    fun similarity(a: ByteArray, b: ByteArray): Double {
        if (a.size != b.size || a.isEmpty()) return 0.0
        var dot = 0L
        var aa = 0L
        var bb = 0L
        for (i in a.indices) {
            val x = a[i].toLong()
            val y = b[i].toLong()
            dot += x * y
            aa += x * x
            bb += y * y
        }
        if (aa == 0L || bb == 0L) return 0.0
        return dot / sqrt(aa.toDouble() * bb.toDouble())
    }

    /** True for a vector that came out of [compact] (not a placeholder for an unreadable photo). */
    fun isUsable(vector: ByteArray?): Boolean = vector != null && vector.size == SIZE

    /**
     * The [limit] photos closest to [query], most similar first, leaving out those under
     * [minSimilarity]. Checking every photo takes a few milliseconds even for big libraries.
     */
    fun nearest(query: ByteArray, photos: List<Pair<Long, ByteArray>>, limit: Int, minSimilarity: Double): List<Long> =
        photos.asSequence()
            .map { (id, vector) -> id to similarity(query, vector) }
            .filter { it.second >= minSimilarity }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
            .toList()
}
