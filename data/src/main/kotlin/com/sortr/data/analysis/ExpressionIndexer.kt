package com.sortr.data.analysis

import android.util.Log
import androidx.core.net.toUri
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SortrDatabase
import com.sortr.data.repository.DuplicateIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * For the best-shot pick: reads the faces (eyes open, smiling) of photos that are in a group of
 * similar photos. Only those photos, so it's quick even in a big library.
 */
@Singleton
class ExpressionIndexer @Inject constructor(
    db: SortrDatabase,
    private val duplicates: DuplicateIndex,
    private val reader: ExpressionReader,
) {
    private val libraryDao = db.libraryDao()
    private val dispatcher = Dispatchers.Default.limitedParallelism(2)

    /** Photos still to read, worked out once per run of the background job. */
    private var queue: ArrayDeque<Long>? = null

    /**
     * How many photos in similar groups haven't had their faces read. Works the groups out afresh
     * and doesn't keep the answer: asked before the gallery is read, it would be "none", and later
     * runs would skip photos that were added since.
     */
    suspend fun pending(): Int {
        queue = null
        return findPending().size
    }

    /** Reads the next batch. Returns how many photos it handled; 0 means everything is done. */
    suspend fun readNextBatch(): Int {
        val pending = load()
        if (pending.isEmpty()) {
            queue = null
            return 0
        }
        val ids = List(minOf(BATCH_SIZE, pending.size)) { pending.removeFirst() }
        val rows = libraryDao.withoutFaceScore(ids)
        val results = coroutineScope {
            rows.map { row -> async(dispatcher) { row.mediaStoreId to reader.read(row.uri.toUri()) } }.awaitAll()
        }
        // A photo that can't be read counts as one without faces, so it isn't tried again and again.
        results.forEach { (id, score) -> libraryDao.setFaceScore(id, score ?: NO_FACES) }
        Log.d(TAG, "Read faces in ${rows.size} photos")
        return ids.size
    }

    private suspend fun load(): ArrayDeque<Long> = queue ?: ArrayDeque(findPending()).also { queue = it }

    private suspend fun findPending(): List<Long> {
        val inGroups = duplicates.groups().flatMap { group -> group.photos.filterNot { it.isVideo }.map { it.id } }
        return inGroups.chunked(SQL_CHUNK).flatMap { libraryDao.withoutFaceScore(it) }.map { it.mediaStoreId }
    }

    private companion object {
        const val TAG = "ExpressionIndexer"
        const val BATCH_SIZE = 16
        const val NO_FACES = -1.0
    }
}
