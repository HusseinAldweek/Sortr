package com.sortr.domain.places

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Mp4LocationsTest {

    private val file: File = File.createTempFile("video", ".mp4")

    @AfterTest
    fun cleanUp() {
        file.delete()
    }

    @Test
    fun `android and apple locations are blanked, everything else is kept`() {
        val android = "+48.8584+002.2945/"
        val apple = "+31.9539+035.9106+780.000/"
        val bytes = box("ftyp", "isom".toByteArray()) +
            box(
                "moov",
                box("udta", box("©xyz", byteArrayOf(0, android.length.toByte(), 0x15, 0xC7.toByte()) + android.toByteArray())) +
                    // QuickTime style: meta without version and flags, keys and ilst by index.
                    box(
                        "meta",
                        box("hdlr", ByteArray(25)) +
                            box("keys", int(0) + int(2) + key("com.apple.quicktime.make") + key("com.apple.quicktime.location.ISO6709")) +
                            box("ilst", item(1, "Apple") + item(2, apple)),
                    ) +
                    box("trak", box("mdia", box("minf", ByteArray(16)))),
            ) +
            box("mdat", ByteArray(64) { 7 })
        file.writeBytes(bytes)

        assertEquals(48.8584 to 2.2945, read(), "the first location found")
        assertEquals(2, Mp4Locations.strip(file))
        assertNull(read(), "nothing left to read")

        val after = file.readBytes()
        assertEquals(bytes.size, after.size)
        val text = after.toString(Charsets.ISO_8859_1)
        assertFalse(android in text)
        assertFalse(apple in text)
        assertTrue("Apple" in text)
        assertTrue("com.apple.quicktime.location.ISO6709" in text, "the key name itself stays")
        assertTrue(after.takeLast(64).all { it == 7.toByte() }, "the video data is untouched")
    }

    @Test
    fun `mp4 style metadata with a full meta box is blanked too`() {
        val location = "+40.7128-074.0060/"
        val bytes = box(
            "moov",
            box("udta", box("meta", int(0) + box("hdlr", ByteArray(25)) + box("ilst", box("©xyz", location.toByteArray())))),
        )
        file.writeBytes(bytes)

        assertEquals(40.7128 to -74.0060, read())
        assertEquals(1, Mp4Locations.strip(file))
        assertFalse(location in file.readBytes().toString(Charsets.ISO_8859_1))
    }

    @Test
    fun `apple locations alone are read too`() {
        file.writeBytes(
            box(
                "moov",
                box(
                    "meta",
                    box("hdlr", ByteArray(25)) +
                        box("keys", int(0) + int(1) + key("com.apple.quicktime.location.ISO6709")) +
                        box("ilst", item(1, "+31.9539+035.9106+780.000/")),
                ),
            ),
        )
        assertEquals(31.9539 to 35.9106, read())
    }

    @Test
    fun `a file without a location or a damaged one is left alone`() {
        val clean = box("moov", box("udta", box("name", "holiday".toByteArray())))
        file.writeBytes(clean)
        assertNull(read())
        assertEquals(0, Mp4Locations.strip(file))
        assertTrue(clean.contentEquals(file.readBytes()))

        // A box claiming to be bigger than the file.
        val damaged = int(9999) + "moov".toByteArray() + ByteArray(8)
        file.writeBytes(damaged)
        assertEquals(0, Mp4Locations.strip(file))
        assertTrue(damaged.contentEquals(file.readBytes()))
    }

    private fun read(): Pair<Double, Double>? = FileInputStream(file).use { Mp4Locations.read(it.channel) }

    private fun box(type: String, body: ByteArray): ByteArray = int(8 + body.size) + type.toByteArray(Charsets.ISO_8859_1) + body

    private fun key(name: String): ByteArray = int(8 + name.length) + "mdta".toByteArray() + name.toByteArray()

    /** An ilst entry for key [index], holding a `data` box with [value]. */
    private fun item(index: Int, value: String): ByteArray {
        val data = box("data", int(1) + int(0) + value.toByteArray())
        return int(8 + data.size) + int(index) + data
    }

    private fun int(value: Int): ByteArray = ByteArrayOutputStream().also { DataOutputStream(it).writeInt(value) }.toByteArray()
}
