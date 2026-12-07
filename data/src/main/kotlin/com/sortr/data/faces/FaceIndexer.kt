package com.sortr.data.faces

import android.util.Log
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.sortr.data.db.BOX_SCALE
import com.sortr.data.db.FaceEntity
import com.sortr.data.db.SortrDatabase
import com.sortr.domain.faces.FaceClusterer
import com.sortr.domain.faces.FaceMath
import com.sortr.domain.faces.FaceSample
import com.sortr.domain.faces.PixelBox
import com.sortr.domain.faces.Placement
import com.sortr.domain.model.FaceBox
import com.sortr.domain.model.FaceIndexProgress
import com.sortr.domain.model.FaceRef
import com.sortr.domain.model.MediaType
import com.sortr.domain.repository.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** Serialises everything that changes faces or people: the indexer and the user's edits. */
@Singleton
class FaceLock @Inject constructor() {
    val mutex = Mutex()
}

/**
 * Scans photos for faces in small batches. Each batch is analysed first (slow, no lock held),
 * then grouped and saved in one transaction, so stopping at any point loses at most one batch
 * and the next run carries on from there.
 */
@Singleton
class FaceIndexer @Inject constructor(
    private val db: SortrDatabase,
    private val analyzer: FaceAnalyzer,
    private val lock: FaceLock,
    private val settings: AppSettings,
    private val crops: FaceCropLoader,
) {
    private val photoDao = db.photoDao()
    private val faceDao = db.faceDao()
    private val analysisDispatcher = Dispatchers.Default.limitedParallelism(PARALLEL_PHOTOS)

    suspend fun progress(): FaceIndexProgress =
        photoDao.indexProgress().let { FaceIndexProgress(indexed = it.scanned, total = it.total) }

    /**
     * Drops people whose faces have all gone, e.g. because the photos were deleted, and cached
     * face pictures that can no longer be shown.
     */
    suspend fun cleanUp() {
        val shown = lock.mutex.withLock {
            faceDao.deleteEmptyPeople()
            faceDao.shownFaceIds().toSet()
        }
        crops.prune(shown)
    }

    /**
     * Cuts face pictures ahead of time, so the People screens open without blank squares. Runs
     * after the scan, only while [keepGoing] (charging, worker not stopped), and stays well under
     * the cache limit. Returns how many pictures it made.
     */
    suspend fun prepareFacePictures(keepGoing: () -> Boolean): Int {
        val faces = faceDao.facesToPrepare(PREPARE_LIMIT)
        var made = 0
        for (row in faces) {
            if (!keepGoing()) break
            coroutineContext.ensureActive()
            val face = FaceRef(
                faceId = row.faceId,
                photoId = row.photoId,
                photoUri = row.photoUri,
                box = FaceBox(
                    left = row.left.toFloat() / BOX_SCALE,
                    top = row.top.toFloat() / BOX_SCALE,
                    right = row.right.toFloat() / BOX_SCALE,
                    bottom = row.bottom.toFloat() / BOX_SCALE,
                ),
                personId = row.personId,
                frameMs = row.frameMs,
            )
            if (crops.isCached(face)) continue
            crops.load(face)?.let {
                it.recycle()
                made++
            }
        }
        return made
    }

    /** Scans the next batch. Returns how many photos it handled; 0 means everything is done. */
    suspend fun indexNextBatch(batchSize: Int = BATCH_SIZE): Int {
        val photos = photoDao.unindexed(batchSize)
        if (photos.isEmpty()) return 0

        // Two photos at a time: decoding and detection overlap; the embedding step is locked.
        val analysed = coroutineScope {
            photos.map { photo ->
                async(analysisDispatcher) {
                    coroutineContext.ensureActive()
                    photo.mediaStoreId to if (photo.mediaType == MediaType.VIDEO) {
                        analyzer.analyzeVideo(photo.uri.toUri(), photo.durationMs)
                    } else {
                        analyzer.analyze(photo.uri.toUri())
                    }
                }
            }.awaitAll()
        }
        val threshold = settings.faceSimilarityThreshold.first()

        lock.mutex.withLock {
            db.withTransaction {
                // Photos may have been trashed, vaulted or deleted while they were being analysed.
                val scannable = photoDao.stillScannable(analysed.map { it.first }).toSet()
                val faces = analysed.filter { it.first in scannable }.flatMap { (photoId, found) -> found.map { photoId to it } }
                if (faces.isNotEmpty()) saveFaces(faces, threshold)
                photoDao.markIndexed(photos.map { it.mediaStoreId })
            }
        }
        Log.d(TAG, "Indexed ${photos.size} photos, ${analysed.sumOf { it.second.size }} faces")
        return photos.size
    }

    /** Group photos still to be looked at again for small faces, when that setting is on. */
    suspend fun smallFacesPending(): Boolean =
        settings.includeSmallFaces.first() && photoDao.withoutSmallFaceCheck(1).isNotEmpty()

    /**
     * "Include small faces": looks again at the next group photos for people in the back.
     * Returns how many photos it handled; 0 when the setting is off or nothing is left.
     */
    suspend fun indexSmallFacesNextBatch(): Int {
        if (!settings.includeSmallFaces.first()) return 0
        val photos = photoDao.withoutSmallFaceCheck(SMALL_BATCH_SIZE)
        if (photos.isEmpty()) return 0
        val known = faceDao.facesInPhotos(photos.map { it.mediaStoreId }).groupBy { it.photoId }
        val analysed = photos.map { photo ->
            coroutineContext.ensureActive()
            val boxes = known[photo.mediaStoreId].orEmpty().map { PixelBox(it.left, it.top, it.right, it.bottom) }
            photo.mediaStoreId to analyzer.analyzeSmall(photo.uri.toUri(), boxes)
        }
        val threshold = settings.faceSimilarityThreshold.first()
        lock.mutex.withLock {
            db.withTransaction {
                val scannable = photoDao.stillScannable(analysed.map { it.first }).toSet()
                val faces = analysed.filter { it.first in scannable }.flatMap { (photoId, found) -> found.map { photoId to it } }
                if (faces.isNotEmpty()) saveFaces(faces, threshold)
                photoDao.markSmallFacesChecked(photos.map { it.mediaStoreId })
            }
        }
        Log.d(TAG, "Looked again at ${photos.size} group photos, ${analysed.sumOf { it.second.size }} small faces")
        return photos.size
    }

    private suspend fun saveFaces(faces: List<Pair<Long, DetectedFace>>, threshold: Float) {
        val centroids = PersonCentroids.loadAll(faceDao)
        val placements = FaceClusterer(threshold).placeAll(
            faces.map { (_, face) -> FaceSample(face.embedding, face.quality) },
            centroids,
        )

        // New people have negative temporary ids until they're saved.
        val savedIds = HashMap<Long, Long>()
        for (centroid in centroids) {
            if (centroid.personId < 0) savedIds[centroid.personId] = PersonCentroids.insert(faceDao, centroid)
        }
        val grown = placements.filterIsInstance<Placement.Existing>().map { it.personId }.filter { it > 0 }.toSet()
        centroids.filter { it.personId in grown }.forEach { PersonCentroids.save(faceDao, it) }

        faceDao.insertFaces(
            faces.mapIndexed { index, (photoId, face) ->
                val placement = placements[index]
                val personId = when (placement) {
                    is Placement.Existing -> savedIds[placement.personId] ?: placement.personId
                    is Placement.NewPerson -> savedIds.getValue(placement.personId)
                    is Placement.Unsorted -> null
                }
                FaceEntity(
                    photoId = photoId,
                    left = face.left,
                    top = face.top,
                    right = face.right,
                    bottom = face.bottom,
                    embedding = FaceMath.encode(face.embedding),
                    personId = personId,
                    confidence = placement.similarity.coerceAtLeast(0f),
                    quality = face.quality.ordinal,
                    frameMs = face.frameMs,
                )
            },
        )
    }

    private companion object {
        const val TAG = "FaceIndexer"
        const val BATCH_SIZE = 16
        const val SMALL_BATCH_SIZE = 8
        const val PARALLEL_PHOTOS = 2

        // About 40 MB of pictures, well under the 100 MB cache limit.
        const val PREPARE_LIMIT = 3_000
    }
}
