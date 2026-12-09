package com.sortr.desktop.data

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.stream.ImageInputStream

/** A photo read at a smaller size, the right way up, with its full size. */
class ScaledPhoto(val image: BufferedImage, val fullWidth: Int, val fullHeight: Int, val exif: ExifInfo)

/**
 * Reads photos small and fast: JPEGs and PNGs are decoded with only every n-th pixel, so a
 * 12-megapixel photo for a 300 px thumbnail costs a fraction of a full decode. Formats Java can't
 * read itself (WebP) go through Skia instead.
 */
object ImageReading {

    fun readScaled(file: File, maxSide: Int): ScaledPhoto? {
        val extension = MediaFiles.extension(file.name)
        if (extension in MediaFiles.HEIF || extension in MediaFiles.VIDEOS) return readWithWindows(file, maxSide, heif = extension in MediaFiles.HEIF)
        val exif = if (extension in setOf("jpg", "jpeg", "tif", "tiff")) Exif.read(file) else ExifInfo()
        val decoded = readWithImageIo(file, maxSide) ?: runCatching { file.readBytes() }.getOrNull()?.let { readWithSkia(it, maxSide) } ?: return null
        return upright(decoded, maxSide, exif)
    }

    /**
     * HEIC photos and video frames, as Windows draws them. Windows already turns HEIC photos the
     * right way up; their full size comes from the file itself.
     */
    private fun readWithWindows(file: File, maxSide: Int, heif: Boolean): ScaledPhoto? {
        val image = WindowsThumbnails.read(file, maxSide) ?: return null
        val exif = if (heif) Exif.read(file) else ExifInfo()
        val full = if (heif) heifSize(file) else null
        val fitted = fit(image, maxSide)
        return ScaledPhoto(fitted, full?.first ?: image.width, full?.second ?: image.height, exif.copy(orientation = 1))
    }

    /**
     * A HEIC photo's size, from its "ispe" boxes near the start: the biggest one is the photo
     * (the others are its tiles and thumbnail).
     */
    fun heifSize(file: File): Pair<Int, Int>? = runCatching {
        val head = file.inputStream().use { it.readNBytes(HEIF_HEAD) }
        var best: Pair<Int, Int>? = null
        var at = 0
        while (at + 16 <= head.size) {
            if (head[at] == 'i'.code.toByte() && head[at + 1] == 's'.code.toByte() && head[at + 2] == 'p'.code.toByte() && head[at + 3] == 'e'.code.toByte()) {
                val width = int32(head, at + 8)
                val height = int32(head, at + 12)
                if (width in 1..100_000 && height in 1..100_000 && width.toLong() * height > (best?.let { it.first.toLong() * it.second } ?: 0)) {
                    best = width to height
                }
                at += 16
            } else {
                at++
            }
        }
        best
    }.getOrNull()

    private fun int32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

    private const val HEIF_HEAD = 64 * 1024

    /** The same from a photo held in memory, as the vault's are: nothing is written to disk. */
    fun readScaled(bytes: ByteArray, maxSide: Int): ScaledPhoto? {
        val exif = Exif.parse(bytes)
        val decoded = readWithImageIo(ByteArrayInputStream(bytes), maxSide) ?: readWithSkia(bytes, maxSide) ?: return null
        return upright(decoded, maxSide, exif)
    }

    private fun upright(decoded: Triple<BufferedImage, Int, Int>, maxSide: Int, exif: ExifInfo): ScaledPhoto {
        val (image, width, height) = decoded
        val upright = orient(fit(image, maxSide), exif.orientation)
        val turned = exif.orientation in 5..8
        return ScaledPhoto(upright, if (turned) height else width, if (turned) width else height, exif)
    }

    /** One 0–255 grey value per pixel, row by row. */
    fun gray(image: BufferedImage): IntArray {
        val w = image.width
        val h = image.height
        val rgb = image.getRGB(0, 0, w, h, null, 0, w)
        return IntArray(w * h) {
            val p = rgb[it]
            (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }
    }

    /** [source] is a file or an input stream. */
    private fun readWithImageIo(source: Any, maxSide: Int): Triple<BufferedImage, Int, Int>? {
        val stream: ImageInputStream = ImageIO.createImageInputStream(source) ?: return null
        stream.use {
            val readers = ImageIO.getImageReaders(stream)
            if (!readers.hasNext()) return null
            val reader: ImageReader = readers.next()
            try {
                reader.input = stream
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                val param = reader.defaultReadParam
                // Every n-th pixel, keeping the long side at least maxSide.
                val step = (maxOf(width, height) / maxSide.coerceAtLeast(1)).coerceAtLeast(1)
                param.setSourceSubsampling(step, step, 0, 0)
                val image = reader.read(0, param) ?: return null
                return Triple(image, width, height)
            } catch (e: Exception) {
                return null
            } finally {
                reader.dispose()
            }
        }
    }

    private fun readWithSkia(bytes: ByteArray, maxSide: Int): Triple<BufferedImage, Int, Int>? = runCatching {
        Image.makeFromEncoded(bytes).use { image ->
            Triple(fit(image.toComposeImageBitmap().toAwtImage(), maxSide), image.width, image.height)
        }
    }.getOrNull()

    /** Shrinks to at most [maxSide] on the long side (subsampling only gets close). */
    private fun fit(image: BufferedImage, maxSide: Int): BufferedImage {
        val long = maxOf(image.width, image.height)
        if (long <= maxSide) return toRgb(image)
        val scale = maxSide.toDouble() / long
        val w = (image.width * scale).toInt().coerceAtLeast(1)
        val h = (image.height * scale).toInt().coerceAtLeast(1)
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        out.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(image, 0, 0, w, h, null)
            dispose()
        }
        return out
    }

    private fun toRgb(image: BufferedImage): BufferedImage {
        if (image.type == BufferedImage.TYPE_INT_RGB || image.type == BufferedImage.TYPE_INT_ARGB) return image
        val out = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_ARGB)
        out.createGraphics().apply {
            drawImage(image, 0, 0, null)
            dispose()
        }
        return out
    }

    /** Applies EXIF orientation 2–8 (mirrors and quarter turns). */
    fun orient(image: BufferedImage, orientation: Int): BufferedImage {
        if (orientation !in 2..8) return image
        val w = image.width.toDouble()
        val h = image.height.toDouble()
        val swap = orientation in 5..8
        val t = AffineTransform()
        when (orientation) {
            2 -> { t.translate(w, 0.0); t.scale(-1.0, 1.0) }
            3 -> { t.translate(w, h); t.rotate(Math.PI) }
            4 -> { t.translate(0.0, h); t.scale(1.0, -1.0) }
            5 -> { t.rotate(Math.PI / 2); t.scale(1.0, -1.0) }
            6 -> { t.translate(h, 0.0); t.rotate(Math.PI / 2) }
            7 -> { t.translate(h, w); t.rotate(Math.PI / 2); t.scale(-1.0, 1.0) }
            8 -> { t.translate(0.0, w); t.rotate(3 * Math.PI / 2) }
        }
        val out = BufferedImage(if (swap) image.height else image.width, if (swap) image.width else image.height, BufferedImage.TYPE_INT_ARGB)
        out.createGraphics().apply {
            drawImage(image, t, null)
            dispose()
        }
        return out
    }
}
