package com.sortr.data.places

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.sortr.data.db.PhotoEntity
import com.sortr.data.db.SortrDatabase
import com.sortr.domain.model.MediaType
import com.sortr.domain.places.Iso6709
import com.sortr.domain.places.Mp4Locations
import com.sortr.domain.places.PlaceIndex
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads where photos and videos were taken, a batch at a time, and files each one under a
 * country and city. Android only shows apps the location in a file once they hold the
 * "photo location" permission; without it nothing is read, so nothing is wrongly marked as
 * having no location.
 */
@Singleton
class LocationIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SortrDatabase,
    private val names: PlaceNames,
) {
    private val libraryDao = db.libraryDao()
    private val readers = Dispatchers.IO.limitedParallelism(PARALLEL)

    val allowed: Boolean
        get() = context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun pending(): Int = if (allowed) libraryDao.locationsToRead() else 0

    /** Reads the next batch. Returns how many it handled; 0 means done (or not allowed). */
    suspend fun readNextBatch(batchSize: Int = BATCH_SIZE): Int {
        if (!allowed) return 0
        // Without the city list every photo would be filed as "no place" for good.
        if (names.index.size == 0) return 0
        val photos = libraryDao.unreadLocations(batchSize)
        if (photos.isEmpty()) return 0
        val found = coroutineScope {
            photos.map { photo -> async(readers) { photo.mediaStoreId to read(photo) } }.awaitAll()
        }
        val withPlaces = found.map { (id, point) ->
            val match = point?.let { names.lookup(it.first, it.second) }
            LocationUpdate(id, point, match?.countryCode, match?.city?.id, match?.let(names::searchText))
        }
        db.withTransaction {
            withPlaces.forEach {
                libraryDao.setLocation(it.id, it.point?.first, it.point?.second, it.country, it.cityId, it.text)
            }
        }
        Log.d(TAG, "Read ${photos.size} locations, ${withPlaces.count { it.point != null }} found")
        return photos.size
    }

    private class LocationUpdate(val id: Long, val point: Pair<Double, Double>?, val country: String?, val cityId: Int?, val text: String?)

    private fun read(photo: PhotoEntity): Pair<Double, Double>? {
        val uri = photo.uri.toUri()
        // Gallery files hide their location unless asked for the original; files from hidden
        // folders are read directly and keep theirs.
        val original = if (uri.authority == MediaStore.AUTHORITY) runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri) else uri
        return try {
            if (photo.mediaType == MediaType.VIDEO) videoLocation(original) else photoLocation(original)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read the location of ${photo.mediaStoreId}", e)
            null
        }
    }

    private fun photoLocation(uri: Uri): Pair<Double, Double>? =
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val point = FloatArray(2)
            if (!ExifInterface(stream).getLatLong(point)) return@use null
            val lat = point[0].toDouble()
            val lon = point[1].toDouble()
            (lat to lon).takeIf { PlaceIndex.isValid(lat, lon) }
        }

    private fun videoLocation(uri: Uri): Pair<Double, Double>? {
        val retriever = MediaMetadataRetriever()
        val android = try {
            retriever.setDataSource(context, uri)
            Iso6709.parse(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        } finally {
            runCatching { retriever.release() }
        }
        // Android doesn't read the location newer iPhones save; look for it in the file itself.
        return android ?: context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
            FileInputStream(fd.fileDescriptor).use { Mp4Locations.read(it.channel) }
        }
    }

    private companion object {
        const val TAG = "LocationIndexer"
        const val BATCH_SIZE = 64
        const val PARALLEL = 4
    }
}
