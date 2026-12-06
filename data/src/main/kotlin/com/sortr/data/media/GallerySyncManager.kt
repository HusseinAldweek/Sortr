package com.sortr.data.media

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.room.withTransaction
import com.sortr.data.db.PhotoEntity
import com.sortr.data.db.PhotoMetadataUpdate
import com.sortr.data.db.PhotoSyncKey
import com.sortr.data.db.RememberedDecisionEntity
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SortrDatabase
import com.sortr.data.di.ApplicationScope
import com.sortr.domain.model.MediaType
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.repository.GallerySync
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mirrors MediaStore into the photos table (videos included) and writes only what changed: new
 * items, edited items, moved items, and rows whose file no longer exists. Review status is never
 * touched for photos that still exist.
 *
 * Usually only items MediaStore marks as changed since the last sync are read, plus the list of
 * ids (to spot deletions). The whole gallery is read on the first sync, after a permission or
 * storage change, with "Select photos" access, and at least once a day.
 */
@Singleton
class GallerySyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SortrDatabase,
    private val media: MediaStoreSource,
    private val hiddenFolders: HiddenFolders,
    private val locator: MediaLocator,
    private val syncState: GallerySyncState,
    @ApplicationScope scope: CoroutineScope,
) : GallerySync {

    private val photoDao = db.photoDao()
    private val returning = java.util.Collections.synchronizedSet(HashSet<Long>())
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val _isSyncing = MutableStateFlow(false)

    override val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            for (request in requests) {
                _isSyncing.value = true
                try {
                    syncNow()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Gallery sync failed", e)
                } finally {
                    _isSyncing.value = false
                }
            }
        }
    }

    override fun expectReturning(ids: Collection<Long>) {
        returning += ids
        requestSync()
    }

    override fun requestSync() {
        requests.trySend(Unit)
    }

    @OptIn(FlowPreview::class)
    override fun mediaChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        for (type in MediaType.entries) {
            context.contentResolver.registerContentObserver(media.collection(type), true, observer)
        }
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.debounce(CHANGE_DEBOUNCE_MS)

    override suspend fun existingIds(ids: Collection<Long>): Set<Long> = locator.existingIds(ids)

    private suspend fun syncNow() {
        // Without read access MediaStore returns an empty list, which would look like every
        // photo had been deleted and wipe all review progress. The same goes for each media
        // type on its own: rows of a type we can't read right now are left alone.
        val readable = MediaType.entries.filter(media::hasAccess)
        if (readable.isEmpty()) return
        val started = SystemClock.elapsedRealtime()

        // Read MediaStore's change counters first: anything that changes while we read is
        // picked up again next time.
        val marks = media.marks()
        val access = readable.joinToString(",") + if (media.isSelectedOnlyAccess()) ":selected" else ""
        val previous = syncState.load()
        val wallClock = System.currentTimeMillis()
        val incremental = marks != null && previous != null && canReadChangesOnly(previous, marks, access, wallClock)

        // Either every item, or (most of the time) just the ones added or changed since the
        // last sync plus a cheap list of ids to spot deleted ones.
        val readableIds = photoDao.idsOfTypes(readable)
        var items: List<MediaItem> = emptyList()
        var seen: Set<Long> = emptySet()
        var known: Map<Long, PhotoSyncKey> = emptyMap()
        var readChanges = incremental
        if (readChanges) {
            items = readable.flatMap { type ->
                marks!!.keys.flatMap { volume ->
                    media.queryChanged(type, volume, previous!!.volumes.getValue(volume).generation) ?: return
                }
            }.distinctBy { it.id }
            seen = readable.flatMapTo(HashSet()) { type -> media.queryIds(type) ?: return }
            // Items Sortr has never stored that aren't marked as changed (the database was
            // reset, say): only a full read can add them.
            val stored = readableIds.toHashSet()
            val changed = items.mapTo(HashSet()) { it.id }
            if (seen.any { it !in stored && it !in changed }) readChanges = false
            else known = items.map { it.id }.chunked(SQL_CHUNK).flatMap { photoDao.syncKeysOf(it) }.associateBy { it.mediaStoreId }
        }
        if (!readChanges) {
            items = readable.flatMap { type -> media.queryAll(type) ?: return }
            seen = items.mapTo(HashSet(items.size)) { it.id }
            known = photoDao.syncKeys().associateBy { it.mediaStoreId }
        }
        val now = System.currentTimeMillis()
        val inserts = ArrayList<PhotoEntity>()
        val updates = ArrayList<PhotoMetadataUpdate>()
        val moves = ArrayList<MediaItem>()
        val favorites = HashMap<Boolean, MutableList<Long>>()
        // Decisions on photos that dropped out of "Select photos" access, to put back if they return.
        photoDao.forgetDecisionsBefore(wallClock - REMEMBER_MS)
        val remembered = RememberedDecisions(photoDao.rememberedDecisions())

        for (item in items) {
            val existing = known[item.id]
            when {
                existing == null -> {
                    val kept = returning.remove(item.id)
                    val earlier = if (kept) null else remembered.match(item.id, item.relativePath, item.displayName, item.size)
                    inserts += item.toNewEntity(now, kept).let { entity ->
                        if (earlier == null) entity else entity.copy(status = earlier.status, statusChangedAt = earlier.statusChangedAt)
                    }
                }
                existing.dateModified != item.dateModified || existing.size != item.size ->
                    updates += item.toMetadataUpdate()
                existing.relativePath != item.relativePath -> moves += item
            }
            if (existing != null && existing.isFavorite != item.isFavorite) favorites.getOrPut(item.isFavorite) { ArrayList() } += item.id
        }
        val removed = readableIds.filterNot(seen::contains)
        if (access.endsWith(":selected") && removed.isNotEmpty()) {
            val decided = removed.chunked(SQL_CHUNK).flatMap { photoDao.decidedOf(it) }
            photoDao.remember(
                decided.map {
                    RememberedDecisionEntity(it.mediaStoreId, it.relativePath, it.displayName, it.size, it.status, it.statusChangedAt, wallClock)
                },
            )
        }
        remembered.used.chunked(SQL_CHUNK).forEach { photoDao.forgetDecisions(it) }

        inserts.chunked(SQL_CHUNK).forEach { db.withTransaction { photoDao.insertAll(it) } }
        updates.chunked(SQL_CHUNK).forEach { chunk ->
            db.withTransaction {
                photoDao.updateMetadata(chunk)
                // An edited photo gets its faces found again.
                db.faceDao().deleteForPhotos(chunk.map { it.mediaStoreId })
            }
        }
        // Moved to another album outside the app: same file, new folder.
        moves.groupBy { it.relativePath to it.bucketName }.forEach { (location, group) ->
            val (path, bucket) = location
            group.map { it.id }.chunked(SQL_CHUNK).forEach { photoDao.setLocation(it, path, bucket) }
        }
        removed.chunked(SQL_CHUNK).forEach { photoDao.deleteByIds(it) }
        favorites.forEach { (favorite, ids) -> ids.chunked(SQL_CHUNK).forEach { photoDao.setFavorite(it, favorite) } }

        if (marks != null) {
            syncState.save(GallerySyncPoint(marks, access, fullSyncAt = if (readChanges) previous!!.fullSyncAt else wallClock))
        }
        Log.i(
            TAG,
            "Sync (${if (readChanges) "changes only" else "full"}): ${seen.size} items, ${items.size} read, " +
                "+${inserts.size} ~${updates.size} >${moves.size} -${removed.size} in ${SystemClock.elapsedRealtime() - started} ms",
        )
        syncHiddenFolders(now)
    }

    /**
     * Reading only changes is safe when the same volumes are there with the same database
     * versions, access hasn't changed, it isn't "Select photos" access (picking more photos
     * doesn't count as a change), and the whole gallery was read within the last day.
     */
    private fun canReadChangesOnly(previous: GallerySyncPoint, marks: Map<String, VolumeMark>, access: String, now: Long): Boolean =
        previous.access == access &&
            !access.endsWith(":selected") &&
            previous.volumes.keys == marks.keys &&
            marks.all { (volume, mark) ->
                val before = previous.volumes[volume]
                before != null && before.version == mark.version && before.generation <= mark.generation
            } &&
            now - previous.fullSyncAt in 0 until FULL_SYNC_EVERY_MS

    /**
     * Same idea for folders the gallery hides (WhatsApp's sent and private media), read through
     * the folder permission the user gave. If any folder can't be read, nothing is removed.
     */
    private suspend fun syncHiddenFolders(now: Long) {
        val started = SystemClock.elapsedRealtime()
        val scans = hiddenFolders.grantedFolders().map { tree -> hiddenFolders.scan(tree) ?: return }
        val items = scans.flatten().distinctBy { it.id }
        val known = photoDao.hiddenFolderKeys().associateBy { it.mediaStoreId }
        val inserts = ArrayList<PhotoEntity>()
        val updates = ArrayList<PhotoMetadataUpdate>()
        for (item in items) {
            val existing = known[item.id]
            when {
                existing == null -> inserts += item.toNewEntity(now)
                existing.dateModified != item.lastModified / 1000 || existing.size != item.size -> updates += item.toMetadataUpdate()
            }
        }
        val seen = items.mapTo(HashSet()) { it.id }
        val removed = known.keys.filterNot(seen::contains)
        if (inserts.isEmpty() && updates.isEmpty() && removed.isEmpty()) return

        inserts.chunked(SQL_CHUNK).forEach { db.withTransaction { photoDao.insertAll(it) } }
        updates.chunked(SQL_CHUNK).forEach { chunk ->
            db.withTransaction {
                photoDao.updateMetadata(chunk)
                db.faceDao().deleteForPhotos(chunk.map { it.mediaStoreId })
            }
        }
        removed.chunked(SQL_CHUNK).forEach { photoDao.deleteByIds(it) }
        Log.i(
            TAG,
            "Hidden folders: ${items.size} items, +${inserts.size} ~${updates.size} -${removed.size} " +
                "in ${SystemClock.elapsedRealtime() - started} ms",
        )
    }

    private fun FolderItem.toNewEntity(now: Long) = PhotoEntity(
        mediaStoreId = id,
        uri = uri.toString(),
        displayName = displayName,
        mimeType = mimeType,
        // WhatsApp strips capture dates; the file's time is when it was sent or received.
        dateTaken = lastModified,
        size = size,
        // Filled in by the similar/blurry check, which decodes the photo anyway.
        width = 0,
        height = 0,
        bucketName = bucketName,
        relativePath = relativePath,
        dateModified = lastModified / 1000,
        status = PhotoStatus.UNREVIEWED,
        statusChangedAt = now,
        mediaType = mediaType,
        fromHiddenFolder = true,
    )

    private fun FolderItem.toMetadataUpdate() = PhotoMetadataUpdate(
        mediaStoreId = id,
        uri = uri.toString(),
        displayName = displayName,
        mimeType = mimeType,
        dateTaken = lastModified,
        size = size,
        width = 0,
        height = 0,
        bucketName = bucketName,
        relativePath = relativePath,
        dateModified = lastModified / 1000,
        mediaType = mediaType,
        durationMs = null,
    )

    private fun MediaItem.toNewEntity(now: Long, kept: Boolean = false) = PhotoEntity(
        mediaStoreId = id,
        uri = media.uriFor(id, mediaType).toString(),
        displayName = displayName,
        mimeType = mimeType,
        dateTaken = dateTaken,
        size = size,
        width = width,
        height = height,
        bucketName = bucketName,
        relativePath = relativePath,
        dateModified = dateModified,
        status = if (kept) PhotoStatus.KEPT else PhotoStatus.UNREVIEWED,
        statusChangedAt = now,
        mediaType = mediaType,
        durationMs = durationMs,
        isFavorite = isFavorite,
    )

    private fun MediaItem.toMetadataUpdate() = PhotoMetadataUpdate(
        mediaStoreId = id,
        uri = media.uriFor(id, mediaType).toString(),
        displayName = displayName,
        mimeType = mimeType,
        dateTaken = dateTaken,
        size = size,
        width = width,
        height = height,
        bucketName = bucketName,
        relativePath = relativePath,
        dateModified = dateModified,
        mediaType = mediaType,
        durationMs = durationMs,
    )

    private companion object {
        const val TAG = "GallerySync"
        const val CHANGE_DEBOUNCE_MS = 1_500L
        val FULL_SYNC_EVERY_MS = java.util.concurrent.TimeUnit.DAYS.toMillis(1)
        val REMEMBER_MS = java.util.concurrent.TimeUnit.DAYS.toMillis(90)
    }
}
