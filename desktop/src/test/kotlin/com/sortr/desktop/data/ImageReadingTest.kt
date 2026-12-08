package com.sortr.desktop.data

import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.random.Random
import kotlin.test.assertEquals

class ImageReadingTest {

    private val w = 3
    private val h = 2
    private val source = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply {
        val random = Random(7)
        for (y in 0 until h) for (x in 0 until w) setRGB(x, y, random.nextInt() or (0xFF shl 24))
    }

    /** Where EXIF says each source pixel shows, for orientations 1 to 8. */
    private fun expected(orientation: Int, x: Int, y: Int): Pair<Int, Int> = when (orientation) {
        2 -> (w - 1 - x) to y
        3 -> (w - 1 - x) to (h - 1 - y)
        4 -> x to (h - 1 - y)
        5 -> y to x
        6 -> (h - 1 - y) to x
        7 -> (h - 1 - y) to (w - 1 - x)
        8 -> y to (w - 1 - x)
        else -> x to y
    }

    @Test
    fun everyOrientationTurnsThePhotoUpright() {
        for (orientation in 1..8) {
            val out = ImageReading.orient(source, orientation)
            val turned = orientation in 5..8
            assertEquals(if (turned) h else w, out.width, "width for $orientation")
            assertEquals(if (turned) w else h, out.height, "height for $orientation")
            for (y in 0 until h) for (x in 0 until w) {
                val (dx, dy) = expected(orientation, x, y)
                assertEquals(source.getRGB(x, y), out.getRGB(dx, dy), "pixel $x,$y for orientation $orientation")
            }
        }
    }
}
