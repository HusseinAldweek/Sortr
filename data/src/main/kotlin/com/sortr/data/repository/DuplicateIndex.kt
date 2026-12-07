package com.sortr.data.repository

import android.os.SystemClock
import android.util.Log
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SortrDatabase
import com.sortr.data.db.toDomain
import com.sortr.domain.analysis.DuplicateCandidate
import com.sortr.domain.analysis.DuplicateFinder
import com.sortr.domain.analysis.HashedPhoto
import com.sortr.domain.analysis.HashedVideo
import com.sortr.domain.analysis.VideoSimilarity
import com.sortr.domain.model.DuplicateGroup
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Groups of similar photos, and of near-identical videos, worked out from the stored perceptual hashes. */
@Singleton
class DuplicateIndex @Inject constructor(db: SortrDatabase) {

    private val libraryDao = db.libraryDao()

    /**
     * Groups biggest saving first; inside a group the best copy comes first, then newest first.
     * A group where the user kept every copy is treated as "not duplicates" and left out.
     */
    suspend fun groups(): List<DuplicateGroup> {
        val t0 = SystemClock.elapsedRealtime()
        val hashes = libraryDao.hashes()
        val videos = libraryDao.videoHashes()
        val t1 = SystemClock.elapsedRealtime()
        val grouped = withContext(Dispatchers.Default) {
            DuplicateFinder.groups(hashes.map { HashedPhoto(it.mediaStoreId, it.dHash) }) +
                VideoSimilarity.groups(
                    videos.map { HashedVideo(it.mediaStoreId, it.durationMs ?: 0, VideoSimilarity.decode(it.videoHashes)) },
                )
        }
        val t2 = SystemClock.elapsedRealtime()
        if (grouped.isEmpty()) return emptyList()
        // Full rows only for photos that are in a group, usually a small part of the library.
        val byId = grouped.flatten().chunked(SQL_CHUNK).flatMap { libraryDao.byIds(it) }.associateBy { it.mediaStoreId }
        val t3 = SystemClock.elapsedRealtime()
        Log.d("DuplicateIndex", "hashes ${hashes.size}+${videos.size} ${t1 - t0} ms, groups ${grouped.size} ${t2 - t1} ms, rows ${byId.size} ${t3 - t2} ms")
        return withContext(Dispatchers.Default) {
            grouped
                .map { ids -> ids.filter(byId::containsKey) }
                .filter { it.size >= 2 }
                .map { ids ->
                    val rows = ids.map { byId.getValue(it) }
                    val members = rows.map { it.toDomain() }
                    val bestId = DuplicateFinder.pickBest(
                        rows.map {
                            DuplicateCandidate(
                                id = it.mediaStoreId,
                                pixels = it.width.toLong() * it.height,
                                sharpness = it.blurScore,
                                sizeBytes = it.size,
                                dateTaken = it.dateTaken,
                                faces = it.faceScore,
                                exposure = it.exposureScore,
                            )
                        },
                    )
                    DuplicateGroup(
                        photos = members.sortedWith(compareByDescending<Photo> { it.id == bestId }.thenByDescending { it.dateTaken }),
                        bestId = bestId,
                    )
                }
                .filterNot { group -> group.photos.all { it.status == PhotoStatus.KEPT } }
                .sortedByDescending { it.reclaimableBytes }
        }
    }
}
