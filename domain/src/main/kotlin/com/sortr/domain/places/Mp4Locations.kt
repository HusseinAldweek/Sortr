package com.sortr.domain.places

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Finds and blanks where a video was filmed inside an MP4, MOV or 3GP file.
 *
 * Location entries:
 *  - `©xyz` (most Android phones and older iPhones), and `loci` (3GPP), wherever they are;
 *  - Apple's `com.apple.quicktime.location.*` keys in `moov/meta` (newer iPhones), which
 *    Android's own reader doesn't see.
 *
 * Blanking works the way Android itself hides locations from apps without the location
 * permission: the bytes of every location entry are overwritten with zeros, so the file stays
 * the same size and everything else in it (picture, sound, date, rotation) is untouched.
 */
object Mp4Locations {

    /** Blanks every location entry in [file]. Returns how many were blanked. */
    fun strip(file: File): Int = RandomAccessFile(file, "rw").use { raf ->
        var blanked = 0
        Walker(raf.channel) { start, end ->
            blank(raf.channel, start, end)
            blanked++
        }.walk()
        blanked
    }

    /** The first readable location in [channel] (a whole video file), or null. */
    fun read(channel: FileChannel): Pair<Double, Double>? {
        var found: Pair<Double, Double>? = null
        Walker(channel) { start, end ->
            if (found == null) found = parse(channel, start, end)
        }.walk()
        return found
    }

    /** The ISO 6709 text somewhere in an entry, after its length, language or type fields. */
    private fun parse(channel: FileChannel, start: Long, end: Long): Pair<Double, Double>? {
        val size = (end - start).toInt().coerceAtMost(MAX_ENTRY)
        if (size <= 0) return null
        val bytes = ByteBuffer.allocate(size)
        channel.read(bytes, start)
        val text = String(bytes.array(), 0, bytes.position(), Charsets.ISO_8859_1)
        val from = ISO_START.find(text)?.range?.first ?: return null
        return Iso6709.parse(text.substring(from))
    }

    private fun blank(channel: FileChannel, start: Long, end: Long) {
        if (end <= start) return
        val zeros = ByteBuffer.allocate(minOf(end - start, 64 * 1024L).toInt())
        var pos = start
        while (pos < end) {
            zeros.clear()
            zeros.limit(minOf(end - pos, zeros.capacity().toLong()).toInt())
            pos += channel.write(zeros, pos)
        }
    }

    /** Walks the boxes of a file, calling [onLocation] with the body of each location entry. */
    private class Walker(private val channel: FileChannel, private val onLocation: (start: Long, end: Long) -> Unit) {

        /** Indexes (1-based) of Apple location keys in the `keys` box seen last, for the `ilst` after it. */
        private var locationKeys = emptySet<Int>()
        private val header = ByteBuffer.allocate(16)

        fun walk() = walk(0, channel.size(), depth = 0)

        private fun walk(start: Long, end: Long, depth: Int) {
            if (depth > MAX_DEPTH) return
            var pos = start
            while (pos + HEADER <= end) {
                val box = readHeader(pos, end) ?: return // damaged: leave the rest alone
                when {
                    box.type == XYZ || box.type == LOCI -> onLocation(box.bodyStart, box.end)
                    box.type == META -> walk(metaChildrenStart(box.bodyStart, box.end), box.end, depth + 1)
                    box.type == KEYS -> locationKeys = readLocationKeys(box.bodyStart, box.end)
                    box.type == ILST -> walkIlst(box.bodyStart, box.end)
                    box.type in CONTAINERS -> walk(box.bodyStart, box.end, depth + 1)
                }
                pos = box.end
            }
        }

        private class Box(val type: Int, val bodyStart: Long, val end: Long)

        private fun readHeader(pos: Long, end: Long): Box? {
            header.clear()
            header.limit(16)
            channel.read(header, pos)
            if (header.position() < HEADER) return null
            var size = header.getInt(0).toLong() and 0xFFFFFFFFL
            val type = header.getInt(4)
            var headerSize = HEADER
            when (size) {
                0L -> size = end - pos
                1L -> {
                    if (header.position() < 16) return null
                    size = header.getLong(8)
                    headerSize = 16L
                }
            }
            if (size < headerSize || pos + size > end) return null
            return Box(type, pos + headerSize, pos + size)
        }

        /** In QuickTime's `ilst` an item's type is the index of its key in `keys`; in MP4's, a name like `©xyz`. */
        private fun walkIlst(start: Long, end: Long) {
            var pos = start
            while (pos + HEADER <= end) {
                val item = readHeader(pos, end) ?: return
                if (item.type in locationKeys || item.type == XYZ) onLocation(item.bodyStart, item.end)
                pos = item.end
            }
        }

        private fun readLocationKeys(start: Long, end: Long): Set<Int> {
            val found = mutableSetOf<Int>()
            val count = readInt(start + 4) ?: return found // after version and flags
            var pos = start + 8
            for (index in 1..count) {
                if (pos + 8 > end) break
                val size = (readInt(pos) ?: break).toLong() and 0xFFFFFFFFL
                if (size < 8 || pos + size > end || size > 1024) break
                // After the size, the namespace ("mdta"), then the key's name.
                val name = ByteBuffer.allocate((size - 8).toInt())
                channel.read(name, pos + 8)
                if (String(name.array(), Charsets.UTF_8).startsWith(APPLE_LOCATION)) found += index
                pos += size
            }
            return found
        }

        /**
         * `meta` is a "full box" (4 bytes of version and flags before its children) in MP4
         * files, but a plain box in QuickTime ones. Its first child is always `hdlr`.
         */
        private fun metaChildrenStart(start: Long, end: Long): Long {
            if (start + 12 > end) return start
            return if (readInt(start + 4) == HDLR) start else start + 4
        }

        private fun readInt(pos: Long): Int? {
            val buffer = ByteBuffer.allocate(4)
            channel.read(buffer, pos)
            return if (buffer.position() == 4) buffer.getInt(0) else null
        }
    }

    private const val HEADER = 8L
    private const val MAX_DEPTH = 8
    private const val MAX_ENTRY = 1024
    private const val APPLE_LOCATION = "com.apple.quicktime.location"
    private val ISO_START = Regex("[+-][0-9]")

    private fun fourCc(text: String): Int = text.toByteArray(Charsets.ISO_8859_1).fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }

    private val XYZ = fourCc("©xyz")
    private val LOCI = fourCc("loci")
    private val META = fourCc("meta")
    private val KEYS = fourCc("keys")
    private val ILST = fourCc("ilst")
    private val HDLR = fourCc("hdlr")

    /** Boxes whose children can hold a location. */
    private val CONTAINERS = setOf("moov", "udta", "trak", "mdia", "minf").map(::fourCc).toSet()
}
