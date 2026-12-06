package com.sortr.domain.media

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How small a shrunk video gets: its short side and video bitrate. */
enum class ShrinkQuality(val shortSide: Int, val videoBitrate: Int) {
    /** 1080p, good: hard to tell from the original on a phone. */
    HD_1080(1080, 8_000_000),

    /** 720p, smaller: fine for clips you just want to keep. */
    HD_720(720, 4_000_000),
}

/** Sums for shrinking videos: what it saves, what size the copy gets, what it's called. */
object VideoShrink {
    const val AUDIO_BITRATE = 128_000

    /** Below this share of the original saved, shrinking isn't worth it. */
    const val MIN_SAVING = 0.15

    /** Roughly how big the copy will be. */
    fun estimatedBytes(durationMs: Long, quality: ShrinkQuality): Long =
        (quality.videoBitrate.toLong() + AUDIO_BITRATE) * durationMs.coerceAtLeast(0) / 8_000

    /** Roughly how much shrinking saves; 0 when it isn't worth it or the length is unknown. */
    fun saving(sizeBytes: Long, durationMs: Long?, quality: ShrinkQuality): Long {
        if (durationMs == null || durationMs <= 0) return 0
        val saved = sizeBytes - estimatedBytes(durationMs, quality)
        return if (saved >= sizeBytes * MIN_SAVING) saved else 0
    }

    fun worthIt(sizeBytes: Long, durationMs: Long?, quality: ShrinkQuality): Boolean = saving(sizeBytes, durationMs, quality) > 0

    /**
     * The copy's frame size for a video shown as [width] × [height]: scaled down so the short
     * side is at most the quality's, never up, with even numbers (encoders need them).
     */
    fun targetSize(width: Int, height: Int, quality: ShrinkQuality): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return even(width) to even(height)
        val scale = min(1.0, quality.shortSide.toDouble() / min(width, height))
        return even((width * scale).roundToInt()) to even((height * scale).roundToInt())
    }

    /** "Trip.mp4" → "Trip_small.mp4". The copy is always an MP4. */
    fun copyName(displayName: String): String {
        val base = displayName.substringBeforeLast('.', displayName).ifBlank { "video" }
        return "${base}_small.mp4"
    }

    private fun even(value: Int): Int = max(2, value - value % 2)
}
