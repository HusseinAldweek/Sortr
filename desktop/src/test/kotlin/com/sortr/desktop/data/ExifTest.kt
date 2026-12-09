package com.sortr.desktop.data

import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExifTest {

    /** An EXIF block: IFD0 with the orientation and maybe the camera maker, the Exif IFD with the date and its offset. */
    private fun tiffBlock(orientation: Int, date: String?, offset: String?, littleEndian: Boolean = false, make: String? = null): ByteArray {
        val tiff = Tiff(littleEndian)
        val exifEntries = listOfNotNull(date?.let { 0x9003 to "$it\u0000" }, offset?.let { 0x9011 to "$it\u0000" })
        val makeText = make?.let { "$it\u0000" }
        val ifd0Count = if (makeText != null) 3 else 2
        val ifd0At = 8
        val ifd0Size = 2 + ifd0Count * 12 + 4
        val exifAt = ifd0At + ifd0Size
        var dataAt = exifAt + 2 + exifEntries.size * 12 + 4
        val makeAt = dataAt + exifEntries.sumOf { it.second.length }
        tiff.bytes(if (littleEndian) "II" else "MM").u16(42).u32(ifd0At.toLong())
        tiff.u16(ifd0Count)
        if (makeText != null) tiff.u16(0x010F).u16(2).u32(makeText.length.toLong()).u32(makeAt.toLong())
        tiff.u16(0x0112).u16(3).u32(1).u16(orientation).u16(0)
        tiff.u16(0x8769).u16(4).u32(1).u32(exifAt.toLong())
        tiff.u32(0)
        tiff.u16(exifEntries.size)
        exifEntries.forEach { (tag, text) ->
            tiff.u16(tag).u16(2).u32(text.length.toLong()).u32(dataAt.toLong())
            dataAt += text.length
        }
        tiff.u32(0)
        exifEntries.forEach { (_, text) -> tiff.bytes(text) }
        if (makeText != null) tiff.bytes(makeText)
        return "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1) + tiff.out.toByteArray()
    }

    /** A JPEG start with an EXIF block. */
    private fun jpeg(orientation: Int, date: String?, offset: String?, littleEndian: Boolean = false, make: String? = null): ByteArray {
        val body = tiffBlock(orientation, date, offset, littleEndian, make)
        val length = body.size + 2
        return byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + body +
            byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0, 2)
    }

    private class Tiff(val little: Boolean) {
        val out = ByteArrayOutputStream()

        fun bytes(text: String) = apply { out.write(text.toByteArray(Charsets.ISO_8859_1)) }

        fun u16(v: Int) = apply {
            if (little) out.write(byteArrayOf(v.toByte(), (v shr 8).toByte())) else out.write(byteArrayOf((v shr 8).toByte(), v.toByte()))
        }

        fun u32(v: Long) = apply {
            if (little) {
                u16((v and 0xFFFF).toInt()); u16((v shr 16).toInt())
            } else {
                u16((v shr 16).toInt()); u16((v and 0xFFFF).toInt())
            }
        }
    }

    @Test
    fun orientationAndDateWithItsOffsetAreRead() {
        val info = Exif.parse(jpeg(orientation = 6, date = "2021:06:15 10:30:00", offset = "+03:00"))
        assertEquals(6, info.orientation)
        assertEquals(OffsetDateTime.parse("2021-06-15T10:30:00+03:00").toInstant().toEpochMilli(), info.takenAt)
    }

    @Test
    fun littleEndianFilesAreReadToo() {
        val info = Exif.parse(jpeg(orientation = 8, date = "2019:01:02 03:04:05", offset = "-05:00", littleEndian = true))
        assertEquals(8, info.orientation)
        assertEquals(OffsetDateTime.parse("2019-01-02T03:04:05-05:00").toInstant().toEpochMilli(), info.takenAt)
    }

    @Test
    fun missingOrBrokenDataGivesTheDefaults() {
        assertEquals(ExifInfo(), Exif.parse(ByteArray(0)))
        assertEquals(ExifInfo(), Exif.parse("not a jpeg at all".toByteArray()))
        assertNull(Exif.parse(jpeg(orientation = 1, date = null, offset = null)).takenAt)
        assertNull(Exif.parse(jpeg(orientation = 1, date = "0000:00:00 00:00:00", offset = null)).takenAt)
        // An orientation outside 1 to 8 is treated as upright.
        assertEquals(1, Exif.parse(jpeg(orientation = 42, date = null, offset = null)).orientation)
        // Cut off in the middle: no crash.
        val whole = jpeg(orientation = 3, date = "2020:01:01 00:00:00", offset = null)
        for (size in whole.indices) Exif.parse(whole.copyOf(size))
    }

    @Test
    fun theCameraIsReadWhenThePhotoNamesOne() {
        assertNull(Exif.parse(jpeg(orientation = 1, date = null, offset = null)).camera)
        assertEquals("samsung", Exif.parse(jpeg(orientation = 1, date = "2024:03:01 10:00:00", offset = null, make = "samsung")).camera)
        assertEquals("Canon", Exif.parse(jpeg(orientation = 1, date = null, offset = null, littleEndian = true, make = "Canon")).camera)
    }

    @Test
    fun heicKeepsItsExifFurtherIn() {
        // An "ftyp" box, some other boxes, then the EXIF item.
        val start = byteArrayOf(0, 0, 0, 24) + "ftypheic".toByteArray(Charsets.ISO_8859_1) + ByteArray(12)
        val heic = start + ByteArray(300) { 7 } + tiffBlock(orientation = 6, date = "2023:12:24 18:00:00", offset = "+00:00", make = "Apple")
        val info = Exif.parse(heic)
        assertEquals("Apple", info.camera)
        assertEquals(6, info.orientation)
        assertEquals(OffsetDateTime.parse("2023-12-24T18:00:00Z").toInstant().toEpochMilli(), info.takenAt)
        assertEquals(ExifInfo(), Exif.parse(start + ByteArray(100)))
    }
}
