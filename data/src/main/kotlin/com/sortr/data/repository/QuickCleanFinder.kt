package com.sortr.data.repository

import com.sortr.data.db.SessionQueries
import com.sortr.data.db.SortrDatabase
import com.sortr.domain.analysis.CleanCandidate
import com.sortr.domain.analysis.CleanReason
import com.sortr.domain.analysis.QuickClean
import com.sortr.domain.model.MediaSource
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SessionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Gathers Quick clean's candidates from every source and ranks them. */
@Singleton
class QuickCleanFinder @Inject constructor(
    db: SortrDatabase,
    private val duplicates: DuplicateIndex,
    private val exactDuplicates: ExactDuplicateIndex,
) {
    private val libraryDao = db.libraryDao()

    suspend fun candidates(): List<CleanCandidate> = withContext(Dispatchers.Default) {
        val found = ArrayList<CleanCandidate>()
        fun extras(groups: List<com.sortr.domain.model.DuplicateGroup>, reason: CleanReason) = groups.forEach { group ->
            group.photos.filter { it.id != group.bestId && it.status in TO_REVIEW }
                .forEach { found += CleanCandidate(it.id, reason, it.sizeBytes) }
        }
        extras(exactDuplicates.groups(), CleanReason.EXACT_COPY)
        extras(duplicates.groups(), CleanReason.SIMILAR)

        libraryDao.photos(SessionQueries.toReview(SessionFilter.Blurry, QuickClean.BLURRIEST))
            .forEach { found += CleanCandidate(it.mediaStoreId, CleanReason.BLURRY, it.size, blurScore = it.blurScore) }
        libraryDao.photos(SessionQueries.toReview(SessionFilter.Screenshots(QuickClean.OLD_SCREENSHOT_DAYS), POOL, BIGGEST_FIRST))
            .forEach { found += CleanCandidate(it.mediaStoreId, CleanReason.OLD_SCREENSHOT, it.size) }
        libraryDao.photos(SessionQueries.toReview(SessionFilter.Videos, QuickClean.BIG_VIDEOS, BIGGEST_FIRST))
            .filter { it.size >= BIG_VIDEO_BYTES }
            .forEach { found += CleanCandidate(it.mediaStoreId, CleanReason.BIG_VIDEO, it.size) }
        val oldBefore = System.currentTimeMillis() - QuickClean.OLD_WHATSAPP_DAYS * DAY_MS
        libraryDao.photos(SessionQueries.toReview(SessionFilter.Source(MediaSource.WHATSAPP), POOL, BIGGEST_FIRST))
            .filter { it.dateTaken in 1 until oldBefore }
            .forEach { found += CleanCandidate(it.mediaStoreId, CleanReason.OLD_WHATSAPP, it.size) }

        QuickClean.rank(found)
    }

    private companion object {
        val TO_REVIEW = setOf(PhotoStatus.UNREVIEWED, PhotoStatus.SKIPPED)
        const val POOL = 1_000
        const val BIGGEST_FIRST = "size DESC, mediaStoreId DESC"
        const val BIG_VIDEO_BYTES = 20L * 1024 * 1024
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
