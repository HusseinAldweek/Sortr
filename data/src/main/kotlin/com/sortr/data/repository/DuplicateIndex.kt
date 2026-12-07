package com.sortr.data.repository

import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SortrDatabase
import com.sortr.data.db.toDomain
import com.sortr.domain.analysis.DuplicateCandidate
import com.sortr.domain.analysis.DuplicateFinder
import com.sortr.domain.analysis.HashedVideo
import com.sortr.domain.analysis.SimilarCandidate
import com.sortr.domain.analysis.SimilarPhotos
import com.sortr.domain.analysis.VideoSimilarity
import com.sortr.domain.model.DuplicateGroup
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Groups of similar photos (copies, and bursts of the same scene), and of near-identical videos,
 * worked out from the stored hashes and content vectors.
 */
@Singleton
class DuplicateIndex @Inject constructor(db: SortrDatabase) {

    private val libraryDao = db.libraryDao()

    /**
     * Groups biggest saving first; inside a group the best copy comes first, then newest first.
     * A group where the user kept every copy is treated as "not duplicates" and left out.
     */
    suspend fun groups(): List<DuplicateGroup> {
        val photos = libraryDao.similarInputs()
        val videos = libraryDao.videoHashes()
        val grouped = withContext(Dispatchers.Default) {
            SimilarPhotos.groups(photos.map { SimilarCandidate(it.mediaStoreId, it.dHash, it.contentVector, it.dateTaken) }) +
                VideoSimilarity.groups(
                    videos.map { HashedVideo(it.mediaStoreId, it.durationMs ?: 0, VideoSimilarity.decode(it.videoHashes)) },
                )
        }
        if (grouped.isEmpty()) return emptyList()
        // Full rows only for photos that are in a group, usually a small part of the library.
        val byId = grouped.flatten().chunked(SQL_CHUNK).flatMap { libraryDao.byIds(it) }.associateBy { it.mediaStoreId }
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
