package com.sortr.domain.analysis

import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Small synthetic greyscale images for analysis tests. */
internal class GrayImage(val width: Int, val height: Int, val pixels: IntArray) {

    fun map(transform: (Int) -> Int) = GrayImage(width, height, IntArray(pixels.size) { transform(pixels[it]).coerceIn(0, 255) })

    /** Nearest-neighbour resize, like a re-saved smaller copy. */
    fun resized(newWidth: Int, newHeight: Int) = GrayImage(
        newWidth,
        newHeight,
        IntArray(newWidth * newHeight) { i ->
            val x = (i % newWidth) * width / newWidth
            val y = (i / newWidth) * height / newHeight
            pixels[y * width + x]
        },
    )

    /** Box blur of the given radius, a stand-in for an out-of-focus shot. */
    fun blurred(radius: Int): GrayImage {
        val out = IntArray(pixels.size)
        for (y in 0 until height) for (x in 0 until width) {
            var sum = 0
            var count = 0
            for (dy in -radius..radius) for (dx in -radius..radius) {
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until width && ny in 0 until height) {
                    sum += pixels[ny * width + nx]
                    count++
                }
            }
            out[y * width + x] = sum / count
        }
        return GrayImage(width, height, out)
    }

    /** Each pixel averaged with the next [length] − 1 to its right: a stand-in for a shaken shot. */
    fun smeared(length: Int): GrayImage {
        val out = IntArray(pixels.size)
        for (y in 0 until height) for (x in 0 until width) {
            var sum = 0
            var count = 0
            for (dx in 0 until length) {
                val nx = x + dx
                if (nx < width) {
                    sum += pixels[y * width + nx]
                    count++
                }
            }
            out[y * width + x] = sum / count
        }
        return GrayImage(width, height, out)
    }

    /** This image with the rectangle from [other] pasted in. */
    fun withPatchFrom(other: GrayImage, x0: Int, y0: Int, x1: Int, y1: Int) =
        GrayImage(width, height, IntArray(pixels.size) { i ->
            val x = i % width
            val y = i / width
            if (x in x0 until x1 && y in y0 until y1) other.pixels[i] else pixels[i]
        })

    companion object {
        /** A "photo": smooth shapes plus fine texture, different for each seed. */
        fun scene(seed: Int, width: Int = 160, height: Int = 120): GrayImage {
            val random = Random(seed)
            val fx = random.nextDouble(0.02, 0.08)
            val fy = random.nextDouble(0.02, 0.08)
            val phase = random.nextDouble(0.0, 6.0)
            val pixels = IntArray(width * height) { i ->
                val x = i % width
                val y = i / width
                val smooth = 128 + 80 * sin(x * fx + phase) * sin(y * fy + phase / 2)
                val edges = if ((x / 8 + y / 8 + seed) % 5 == 0) 40 else 0
                val texture = random.nextInt(-20, 21)
                (smooth + edges + texture).roundToInt().coerceIn(0, 255)
            }
            return GrayImage(width, height, pixels)
        }

        /** Sharp-edged squares of random greys, [size] px each: strong edges in every direction. */
        fun tiles(seed: Int, size: Int = 6, width: Int = 160, height: Int = 120): GrayImage {
            val random = Random(seed)
            val greys = IntArray((width / size + 1) * (height / size + 1)) { random.nextInt(30, 226) }
            return GrayImage(width, height, IntArray(width * height) { i -> greys[(i / width / size) * (width / size + 1) + (i % width) / size] })
        }

        /** Sharp horizontal stripes, like window blinds: edges in one direction only, but not shaken. */
        fun stripes(width: Int = 160, height: Int = 120) =
            GrayImage(width, height, IntArray(width * height) { i -> if ((i / width / 5) % 2 == 0) 40 else 210 })

        /** A clear sky: a soft gradient with a little sensor noise. */
        fun sky(seed: Int, width: Int = 160, height: Int = 120): GrayImage {
            val random = Random(seed)
            return GrayImage(width, height, IntArray(width * height) { i -> 150 + 40 * (i / width) / height + random.nextInt(-4, 5) })
        }

        /** A dark night shot: almost black, with more noise. */
        fun night(seed: Int, width: Int = 160, height: Int = 120): GrayImage {
            val random = Random(seed)
            return GrayImage(width, height, IntArray(width * height) { 14 + random.nextInt(-6, 7) })
        }

        fun flat(value: Int, width: Int = 64, height: Int = 64) = GrayImage(width, height, IntArray(width * height) { value })
    }
}
