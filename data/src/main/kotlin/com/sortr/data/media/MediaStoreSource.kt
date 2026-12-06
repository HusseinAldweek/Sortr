package com.sortr.data.media

import android.Manifest
import android.content.ContentUris
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.sortr.data.db.SQL_CHUNK
import com.sortr.domain.model.MediaType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One row of the MediaStore images or videos table. */
data class MediaItem(
    val id: Long,
    val mediaType: MediaType,
    val displayName: String,
    val mimeType: String,
    val dateTaken: Long,
    val dateModified: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val bucketName: String?,
    val relativePath: String?,
    val durationMs: Long?,
    /** Marked as a favorite in Android (shared with gallery apps). */
    val isFavorite: Boolean = false,
)

/** Where MediaStore's change counter stands on one storage volume. */
data class VolumeMark(val version: String, val generation: Long)

/**
 * Reads photos and videos from MediaStore. Both live in the same MediaStore table, so their
 * ids never collide.
 */
@Singleton
class MediaStoreSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val images: Uri = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    private val videos: Uri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)

    fun collection(type: MediaType): Uri = if (type == MediaType.VIDEO) videos else images

    fun uriFor(id: Long, type: MediaType = MediaType.IMAGE): Uri = ContentUris.withAppendedId(collection(type), id)

    /** Each storage volume's database version and change counter, read before a sync. */
    fun marks(): Map<String, VolumeMark>? = runCatching {
        MediaStore.getExternalVolumeNames(context).associateWith { volume ->
            VolumeMark(MediaStore.getVersion(context, volume), MediaStore.getGeneration(context, volume))
        }
    }.getOrNull()

    /**
     * "Select photos" access: Sortr sees only what the user picked. Picking more photos doesn't
     * mark them as changed, so syncs must read the whole list then.
     */
    fun isSelectedOnlyAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        return !granted(Manifest.permission.READ_MEDIA_IMAGES) && !granted(Manifest.permission.READ_MEDIA_VIDEO) &&
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }

    /**
     * Items of [type] in Android's own Trash, the ones deleted soonest first, with the time
     * Android will delete each for good (epoch millis).
     */
    fun queryTrashed(type: MediaType): List<Pair<MediaItem, Long>>? {
        val extras = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${MediaStore.MediaColumns.DATE_EXPIRES} ASC")
        }
        val withExpiry = projection(type) + MediaStore.MediaColumns.DATE_EXPIRES
        val cursor = context.contentResolver.query(collection(type), withExpiry, extras, null) ?: return null
        return cursor.use { c ->
            val expiresCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_EXPIRES)
            readItems(c, type).mapIndexed { index, item ->
                c.moveToPosition(index)
                item to c.getLong(expiresCol) * 1000
            }
        }
    }

    /** Ids of every item of [type] the app can see, or null when the query fails. */
    fun queryIds(type: MediaType): Set<Long>? {
        val cursor = context.contentResolver.query(collection(type), arrayOf(MediaStore.MediaColumns._ID), null, null, null)
            ?: return null
        return cursor.use { c ->
            HashSet<Long>(c.count).also { ids -> while (c.moveToNext()) ids += c.getLong(0) }
        }
    }

    /** True when the app may read at least some of the user's photos or videos. */
    fun hasReadAccess(): Boolean = hasAccess(MediaType.IMAGE) || hasAccess(MediaType.VIDEO)

    fun hasAccess(type: MediaType): Boolean {
        fun granted(permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        val images = granted(Manifest.permission.READ_MEDIA_IMAGES)
        val videos = granted(Manifest.permission.READ_MEDIA_VIDEO)
        if (if (type == MediaType.VIDEO) videos else images) return true
        // "Select photos" access covers photos and videos the user picked. Android also reports
        // it as granted next to full access, so it only counts when neither full permission is.
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !images && !videos &&
            granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    }

    /**
     * Reads every item of [type] the app can see. Returns null when the query itself fails, so
     * callers can tell "nothing there" apart from "couldn't read the gallery".
     */
    fun queryAll(type: MediaType): List<MediaItem>? = query(type, collection(type), null, null)

    /** Items of [type] on [volume] changed (or added) after MediaStore generation [after]. */
    fun queryChanged(type: MediaType, volume: String, after: Long): List<MediaItem>? {
        val collection = if (type == MediaType.VIDEO) {
            MediaStore.Video.Media.getContentUri(volume)
        } else {
            MediaStore.Images.Media.getContentUri(volume)
        }
        return query(type, collection, "${MediaStore.MediaColumns.GENERATION_MODIFIED} > ?", arrayOf(after.toString()))
    }

    private fun query(type: MediaType, collection: Uri, selection: String?, args: Array<String>?): List<MediaItem>? {
        val cursor = context.contentResolver.query(collection, projection(type), selection, args, null)
            ?: return null
        return cursor.use { readItems(it, type) }
    }

    private fun projection(type: MediaType): Array<String> = buildList {
        add(MediaStore.MediaColumns._ID)
        add(MediaStore.MediaColumns.DISPLAY_NAME)
        add(MediaStore.MediaColumns.MIME_TYPE)
        add(MediaStore.MediaColumns.DATE_TAKEN)
        add(MediaStore.MediaColumns.DATE_MODIFIED)
        add(MediaStore.MediaColumns.DATE_ADDED)
        add(MediaStore.MediaColumns.SIZE)
        add(MediaStore.MediaColumns.WIDTH)
        add(MediaStore.MediaColumns.HEIGHT)
        add(MediaStore.MediaColumns.ORIENTATION)
        add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        add(MediaStore.MediaColumns.RELATIVE_PATH)
        add(MediaStore.MediaColumns.IS_FAVORITE)
        if (type == MediaType.VIDEO) add(MediaStore.MediaColumns.DURATION)
    }.toTypedArray()

    /** Reads every row of [c] (a query with [projection]) as items. */
    private fun readItems(c: Cursor, type: MediaType): List<MediaItem> {
        val isVideo = type == MediaType.VIDEO
        val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val mimeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
        val takenCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
        val modifiedCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
        val addedCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
        val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
        val widthCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
        val heightCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
        val orientationCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.ORIENTATION)
        val bucketCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        val pathCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
        val favoriteCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_FAVORITE)
        val durationCol = if (isVideo) c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION) else -1

        val items = ArrayList<MediaItem>(c.count)
        while (c.moveToNext()) {
            val modifiedSeconds = c.getLong(modifiedCol)
            val dateTaken = c.getLong(takenCol).takeIf { it > 0 }
                ?: c.getLong(addedCol).takeIf { it > 0 }?.times(1000)
                ?: (modifiedSeconds * 1000)
            // Store the dimensions as the item is displayed, not as encoded.
            val rotated = c.getInt(orientationCol).let { it == 90 || it == 270 }
            val width = c.getInt(widthCol)
            val height = c.getInt(heightCol)
            items += MediaItem(
                id = c.getLong(idCol),
                mediaType = type,
                displayName = c.getString(nameCol).orEmpty(),
                mimeType = c.getString(mimeCol) ?: if (isVideo) "video/*" else "image/*",
                dateTaken = dateTaken,
                dateModified = modifiedSeconds,
                size = c.getLong(sizeCol),
                width = if (rotated) height else width,
                height = if (rotated) width else height,
                bucketName = c.getString(bucketCol),
                relativePath = c.getString(pathCol),
                durationMs = if (isVideo) c.getLong(durationCol).takeIf { it > 0 } else null,
                isFavorite = c.getInt(favoriteCol) == 1,
            )
        }
        return items
    }

    /** Which of [ids] still exist in MediaStore, as photos or videos. */
    fun existingIds(ids: Collection<Long>): Set<Long> {
        val found = HashSet<Long>(ids.size)
        for (collection in listOf(images, videos)) {
            ids.filterNot(found::contains).chunked(SQL_CHUNK).forEach { chunk ->
                val selection = "${MediaStore.MediaColumns._ID} IN (${chunk.joinToString(",") { "?" }})"
                context.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns._ID),
                    selection,
                    chunk.map(Long::toString).toTypedArray(),
                    null,
                )?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    while (c.moveToNext()) found += c.getLong(idCol)
                }
            }
        }
        return found
    }
}
