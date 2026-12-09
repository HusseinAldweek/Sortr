package com.sortr.desktop.data

import java.io.File
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** What Sortr needs from a photo's EXIF block: which way up it is, when it was taken, and by what camera. */
data class ExifInfo(
    /** EXIF orientation, 1 (upright) to 8. */
    val orientation: Int = 1,
    /** Epoch millis, or null when the photo doesn't say. */
    val takenAt: Long? = null,
    /** The camera's maker and model ("samsung SM-A356E"), or null when the photo names none. */
    val camera: String? = null,
)

/**
 * A small EXIF reader for JPEG, TIFF and HEIC: only the start of the file is read, and anything
 * odd gives the defaults.
 */
object Exif {

    private const val HEAD_BYTES = 128 * 1024

    /** HEIC keeps its EXIF block wherever the camera put it: further in is looked at too. */
    private const val HEIF_HEAD_BYTES = 1024 * 1024
    private val DATE = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    fun read(file: File): ExifInfo = runCatching {
        val heif = MediaFiles.extension(file.name) in MediaFiles.HEIF
        val head = file.inputStream().use { it.readNBytes(if (heif) HEIF_HEAD_BYTES else HEAD_BYTES) }
        parse(head)
    }.getOrDefault(ExifInfo())

    fun parse(bytes: ByteArray): ExifInfo {
        if (bytes.size < 8) return ExifInfo()
        // A TIFF file is one EXIF block.
        val tiffStart = String(bytes, 0, 4, Charsets.ISO_8859_1)
        if (tiffStart == "II*\u0000" || tiffStart == "MM\u0000*") return tiff(bytes, 0, bytes.size)
        if (String(bytes, 4, 4, Charsets.ISO_8859_1) == "ftyp") return heif(bytes)
        if (u8(bytes, 0) != 0xFF || u8(bytes, 1) != 0xD8) return ExifInfo()
        var at = 2
        while (at + 4 <= bytes.size) {
            if (u8(bytes, at) != 0xFF) return ExifInfo()
            val marker = u8(bytes, at + 1)
            val length = (u8(bytes, at + 2) shl 8) or u8(bytes, at + 3)
            if (marker == 0xDA || length < 2) return ExifInfo()
            if (marker == 0xE1 && at + 10 <= bytes.size && String(bytes, at + 4, 6, Charsets.ISO_8859_1) == "Exif\u0000\u0000") {
                return tiff(bytes, at + 10, minOf(bytes.size, at + 2 + length))
            }
            at += 2 + length
        }
        return ExifInfo()
    }

    /** HEIC and HEIF: the EXIF item starts with "Exif", two zero bytes and a TIFF header. */
    private fun heif(bytes: ByteArray): ExifInfo {
        val marker = "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        var at = 0
        while (true) {
            at = indexOf(bytes, marker, at)
            if (at < 0 || at + 10 > bytes.size) return ExifInfo()
            val order = String(bytes, at + 6, 2, Charsets.ISO_8859_1)
            if (order == "II" || order == "MM") return tiff(bytes, at + 6, bytes.size)
            at += marker.size
        }
    }

    private fun indexOf(bytes: ByteArray, pattern: ByteArray, from: Int): Int {
        outer@ for (i in from..bytes.size - pattern.size) {
            for (j in pattern.indices) if (bytes[i + j] != pattern[j]) continue@outer
            return i
        }
        return -1
    }

    private fun tiff(b: ByteArray, start: Int, end: Int): ExifInfo {
        // A file cut off before the TIFF header ends has nothing to read.
        if (start + 8 > end) return ExifInfo()
        val little = when (String(b, start, 2, Charsets.ISO_8859_1)) {
            "II" -> true
            "MM" -> false
            else -> return ExifInfo()
        }
        fun u16(at: Int): Int = if (at + 2 > end) -1 else if (little) u8(b, at) or (u8(b, at + 1) shl 8) else (u8(b, at) shl 8) or u8(b, at + 1)
        fun u32(at: Int): Long =
            if (at + 4 > end) -1 else if (little) (u16(at).toLong() or (u16(at + 2).toLong() shl 16)) else ((u16(at).toLong() shl 16) or u16(at + 2).toLong())

        var orientation = 1
        var exifIfd = -1L
        var taken: String? = null
        var offset: String? = null
        var make: String? = null
        var model: String? = null

        fun ascii(entry: Int): String? {
            val count = u32(entry + 4).toInt()
            if (count <= 0 || count > 64) return null
            val at = if (count <= 4) entry + 8 else start + u32(entry + 8).toInt()
            if (at < start || at + count > end) return null
            return String(b, at, count, Charsets.ISO_8859_1).trimEnd('\u0000', ' ')
        }

        fun readIfd(ifd: Long, onEntry: (tag: Int, entry: Int) -> Unit) {
            val at = start + ifd.toInt()
            if (ifd <= 0 || at + 2 > end) return
            val count = u16(at)
            for (i in 0 until count.coerceAtMost(500)) {
                val entry = at + 2 + i * 12
                if (entry + 12 > end) return
                onEntry(u16(entry), entry)
            }
        }

        readIfd(u32(start + 4)) { tag, entry ->
            when (tag) {
                0x0112 -> orientation = u16(entry + 8).takeIf { it in 1..8 } ?: 1
                0x8769 -> exifIfd = u32(entry + 8)
                0x0132 -> if (taken == null) taken = ascii(entry)
                0x010F -> make = ascii(entry)?.takeIf { it.isNotBlank() }
                0x0110 -> model = ascii(entry)?.takeIf { it.isNotBlank() }
            }
        }
        readIfd(exifIfd) { tag, entry ->
            when (tag) {
                0x9003 -> taken = ascii(entry) ?: taken
                0x9011 -> offset = ascii(entry)
            }
        }
        val camera = listOfNotNull(make, model).joinToString(" ").takeIf { it.isNotBlank() }
        return ExifInfo(orientation, taken?.let { toMillis(it, offset) }, camera)
    }

    private fun toMillis(date: String, offset: String?): Long? = runCatching {
        val local = LocalDateTime.parse(date.take(19), DATE)
        val zone = offset?.let { runCatching { ZoneOffset.of(it) }.getOrNull() }
        if (zone != null) OffsetDateTime.of(local, zone).toInstant().toEpochMilli() else local.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()?.takeIf { it > 0 }

    private fun u8(b: ByteArray, at: Int): Int = b[at].toInt() and 0xFF
}
