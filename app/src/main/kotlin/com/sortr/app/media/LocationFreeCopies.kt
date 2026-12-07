package com.sortr.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import com.sortr.domain.model.Photo
import com.sortr.domain.places.Iso6709
import com.sortr.domain.places.Mp4Locations
import java.io.File
import kotlin.math.sqrt

/**
 * Copies of photos and videos without the place they were taken, for sharing. The original is
 * never touched. Photos lose their GPS tags (HEIC and other photos whose tags can't be edited
 * become a JPEG); videos have their location entries blanked. Every copy is checked before it's
 * shared, and one that still has a location is never shared. Copies live in the app's cache and
 * are removed on the next launch.
 */
object LocationFreeCopies {

    /** Share items for [photos]: copies without location where needed, the originals otherwise. Blocking. */
    fun prepare(context: Context, photos: List<Photo>): List<ShareItem> = photos.mapNotNull { photo ->
        if (!photo.hasLocation) return@mapNotNull ShareItem(photo.uri.toUri(), photo.mimeType)
        runCatching { copyWithoutLocation(context, photo) }
            .onFailure { Log.w(TAG, "Couldn't make a copy without location of ${photo.id}", it) }
            // Never fall back to sharing the original: the user asked for no location.
            .getOrNull()
    }

    /** Deletes copies left from earlier shares. */
    fun clear(context: Context) {
        File(context.cacheDir, DIR).deleteRecursively()
    }

    private fun copyWithoutLocation(context: Context, photo: Photo): ShareItem {
        val source = photo.uri.toUri()
        val folder = File(File(context.cacheDir, DIR), photo.id.toString()).apply { mkdirs() }
        val name = photo.displayName.replace('/', '_').ifBlank { "photo" }
        // Android leaves the location in files read by apps holding the location permission,
        // as Sortr does, so it's removed here and then checked.
        if (!photo.isVideo && photo.mimeType !in EDITABLE) return jpegCopy(context, photo, File(folder, name.substringBeforeLast('.') + ".jpg"))
        val copy = File(folder, name)
        context.contentResolver.openInputStream(source)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
            ?: error("Couldn't open ${photo.id}")
        if (photo.isVideo) Mp4Locations.strip(copy) else clearGps(copy)
        if (if (photo.isVideo) videoHasLocation(copy) else hasGps(copy)) {
            copy.delete()
            error("The location couldn't be removed from ${photo.mimeType}")
        }
        return ShareItem(FileProvider.getUriForFile(context, authority(context), copy), photo.mimeType)
    }

    /**
     * Photos whose tags can't be edited in place (HEIC, say) are shared as a JPEG made from the
     * picture, with the date and camera but nothing else from the original's tags.
     */
    private fun jpegCopy(context: Context, photo: Photo, copy: File): ShareItem {
        val resolver = context.contentResolver
        val source = photo.uri.toUri()
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val pixels = info.size.width.toLong() * info.size.height
            if (pixels > MAX_JPEG_PIXELS) {
                val scale = sqrt(MAX_JPEG_PIXELS.toDouble() / pixels)
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        }
        try {
            copy.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        } finally {
            bitmap.recycle()
        }
        val kept = runCatching {
            resolver.openInputStream(source)?.use { stream -> ExifInterface(stream).let { exif -> KEPT_TAGS.associateWith { exif.getAttribute(it) } } }
        }.getOrNull().orEmpty()
        val exif = ExifInterface(copy.path)
        kept.forEach { (tag, value) -> if (value != null) exif.setAttribute(tag, value) }
        exif.saveAttributes()
        if (hasGps(copy)) {
            copy.delete()
            error("The location couldn't be removed from ${photo.mimeType}")
        }
        return ShareItem(FileProvider.getUriForFile(context, authority(context), copy), "image/jpeg")
    }

    private fun videoHasLocation(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            // A blanked location may still be there as zeros: check it can't be read.
            Iso6709.parse(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)) != null
        } catch (e: Exception) {
            true // can't tell, so don't share it
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun hasGps(file: File): Boolean = runCatching { ExifInterface(file.path).latLong != null }.getOrDefault(false)

    private fun clearGps(file: File) {
        if (!hasGps(file)) return
        val exif = ExifInterface(file.path)
        GPS_TAGS.forEach { exif.setAttribute(it, null) }
        exif.saveAttributes()
    }

    fun authority(context: Context) = "${context.packageName}.files"

    private const val TAG = "LocationFreeCopies"
    private const val DIR = "shared"
    private val EDITABLE = setOf("image/jpeg", "image/png", "image/webp")
    private const val MAX_JPEG_PIXELS = 40_000_000L
    private const val JPEG_QUALITY = 95
    private val KEPT_TAGS = listOf(
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
    )
    private val GPS_TAGS = listOf(
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_IMG_DIRECTION, ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE, ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LONGITUDE, ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_TRACK, ExifInterface.TAG_GPS_TRACK_REF,
        ExifInterface.TAG_GPS_MAP_DATUM, ExifInterface.TAG_GPS_SATELLITES,
    )
}
