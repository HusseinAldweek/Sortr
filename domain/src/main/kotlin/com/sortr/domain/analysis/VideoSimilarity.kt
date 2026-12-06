package com.sortr.domain.analysis

import kotlin.math.abs
import kotlin.math.max

/** A video's length and the perceptual hashes of a few frames spread through it. */
data class HashedVideo(val id: Long, val durationMs: Long, val frameHashes: List<Long>)

/**
 * Near-identical videos: the same moment filmed twice, or a clip saved again by another app.
 * Two videos match when their lengths are within 10% and every sampled frame looks alike.
 */
object VideoSimilarity {
    /** Frames at these points through the video (10%, 50%, 90%). */
    val FRAME_POINTS = listOf(0.1, 0.5, 0.9)

    /** Most differing hash bits for two frames to count as the same picture. */
    const val MAX_FRAME_DISTANCE = 10

    const val MAX_LENGTH_DIFFERENCE = 0.10

    fun similar(a: HashedVideo, b: HashedVideo): Boolean {
        if (a.frameHashes.size != b.frameHashes.size || a.frameHashes.isEmpty()) return false
        val longest = max(a.durationMs, b.durationMs)
        if (longest <= 0 || abs(a.durationMs - b.durationMs) > longest * MAX_LENGTH_DIFFERENCE) return false
        return a.frameHashes.zip(b.frameHashes).all { (x, y) -> PerceptualHash.distance(x, y) <= MAX_FRAME_DISTANCE }
    }

    /**
     * Groups of two or more similar videos (ids). Videos are compared only with others of about
     * the same length, so thousands of videos stay quick.
     */
    fun groups(videos: List<HashedVideo>): List<List<Long>> {
        val sorted = videos.filter { it.durationMs > 0 && it.frameHashes.isNotEmpty() }.sortedBy { it.durationMs }
        val parent = IntArray(sorted.size) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) {
                parent[x] = parent[parent[x]]
                x = parent[x]
            }
            return x
        }
        for (i in sorted.indices) {
            var j = i + 1
            // Sorted by length: once the next one is more than 10% longer, none after it can match.
            while (j < sorted.size && sorted[j].durationMs - sorted[i].durationMs <= sorted[j].durationMs * MAX_LENGTH_DIFFERENCE) {
                if (similar(sorted[i], sorted[j])) parent[find(j)] = find(i)
                j++
            }
        }
        return sorted.indices.groupBy(::find).values
            .filter { it.size >= 2 }
            .map { members -> members.map { sorted[it].id } }
    }

    /** Stored as comma-separated hex, one hash per frame. */
    fun encode(hashes: List<Long>): String = hashes.joinToString(",") { java.lang.Long.toHexString(it) }

    fun decode(text: String?): List<Long> =
        text?.split(',')?.mapNotNull { part -> part.trim().takeIf { it.isNotEmpty() }?.let { java.lang.Long.parseUnsignedLong(it, 16) } }.orEmpty()
}
