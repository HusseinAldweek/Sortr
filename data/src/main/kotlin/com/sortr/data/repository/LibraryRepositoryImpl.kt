package com.sortr.data.repository

import androidx.room.withTransaction
import com.sortr.data.db.CategoryCorrectionEntity
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SessionQueries
import com.sortr.data.db.SortrDatabase
import com.sortr.data.db.toDomain
import com.sortr.data.media.MediaMover
import com.sortr.data.util.throttleLatest
import com.sortr.domain.analysis.BlurMeter
import com.sortr.domain.analysis.CategoryCorrections
import com.sortr.domain.analysis.CleanCandidate
import com.sortr.domain.analysis.ContentVectors
import com.sortr.domain.analysis.SmartCategory
import com.sortr.domain.model.Album
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.AnalysisProgress
import com.sortr.domain.model.CategoryCount
import com.sortr.domain.model.DateBucket
import com.sortr.domain.model.DuplicateGroup
import com.sortr.domain.model.LibraryStats
import com.sortr.domain.model.MediaSource
import com.sortr.domain.model.MoveResult
import com.sortr.domain.model.MovedCopy
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.QuickCounts
import com.sortr.domain.model.ScreenshotFolder
import com.sortr.domain.model.ScreenshotRules
import com.sortr.domain.model.ScreenshotSummary
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.model.SourceCount
import com.sortr.domain.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepositoryImpl @Inject constructor(
    private val db: SortrDatabase,
    private val duplicates: DuplicateIndex,
    private val exactDuplicates: ExactDuplicateIndex,
    private val mover: MediaMover,
    private val quickClean: QuickCleanFinder,
) : LibraryRepository {

    private val libraryDao = db.libraryDao()

    override fun observeAlbums(): Flow<List<Album>> = libraryDao.observeAlbums().map { rows ->
        rows.map {
            Album(
                relativePath = it.relativePath,
                name = it.bucketName?.takeIf(String::isNotBlank) ?: AlbumPaths.displayName(it.relativePath),
                count = it.count,
                sizeBytes = it.sizeBytes,
                toReview = it.toReview,
                newest = it.newest,
                coverUri = it.coverUri,
            )
        }
    }.distinctUntilChanged()

    override fun observeAlbumPhotos(relativePath: String): Flow<List<Photo>> =
        libraryDao.observeAlbumPhotos(relativePath)
            .throttleLatest(BROWSE_THROTTLE_MS)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()

    override fun observeDateBuckets(): Flow<List<DateBucket>> = libraryDao.observeDateBuckets().map { rows ->
        rows.map { DateBucket(year = it.year, month = it.month, count = it.count, sizeBytes = it.sizeBytes, toReview = it.toReview) }
    }.distinctUntilChanged()

    /** Worked out from the album list: a source is a set of folder patterns. */
    override fun observeSources(): Flow<List<SourceCount>> = observeAlbums().map { albums ->
        MediaSource.entries.mapNotNull { source ->
            val matching = albums.filter { source.matches(it.relativePath) }
            if (matching.isEmpty()) {
                null
            } else {
                SourceCount(source, count = matching.sumOf { it.count }, toReview = matching.sumOf { it.toReview })
            }
        }
    }.distinctUntilChanged()

    override fun observeQuickCounts(): Flow<QuickCounts> = combine(
        libraryDao.observeQuickCounts(BlurMeter.BLURRY_THRESHOLD, BlurMeter.PLAIN_DETAIL, SessionFilter.LARGE_FILE_BYTES),
        observeAlbums(),
        observeDateBuckets(),
    ) { counts, albums, buckets ->
        QuickCounts(
            videosToReview = counts.videosToReview,
            videos = counts.videos,
            blurryToReview = counts.blurryToReview,
            plainToReview = counts.plainToReview,
            largeToReview = counts.largeToReview,
            albums = albums.size,
            years = buckets.map { it.year }.distinct().size,
            favorites = counts.favorites,
        )
    }.distinctUntilChanged()

    override fun observeStats(): Flow<LibraryStats> = libraryDao.observeStats().map {
        LibraryStats(
            kept = it.kept,
            movedToTrash = it.movedToTrash,
            deletedFromPhone = it.deletedFromPhone,
            freedBytes = it.freedBytes,
            movedToVault = it.movedToVault,
            skipped = it.skipped,
            inVault = it.inVault,
        )
    }.distinctUntilChanged()

    override fun observeAnalysisProgress(): Flow<AnalysisProgress> =
        libraryDao.observeAnalysisProgress().map { AnalysisProgress(analysed = it.analysed, total = it.total) }.distinctUntilChanged()

    override suspend fun duplicateGroups(): List<DuplicateGroup> = duplicates.groups()

    override suspend fun exactDuplicateGroups(): List<DuplicateGroup> = exactDuplicates.groups()

    override fun observeExactCheckPending(): Flow<Int> = libraryDao.observeUnfingerprinted().distinctUntilChanged()

    override suspend fun quickCleanCandidates(): List<CleanCandidate> = quickClean.candidates()

    override suspend fun countToReview(filter: SessionFilter): Int =
        if (filter == SessionFilter.QuickClean) {
            quickClean.candidates().size
        } else if (filter == SessionFilter.Duplicates || filter == SessionFilter.ExactDuplicates) {
            val groups = if (filter == SessionFilter.Duplicates) duplicates.groups() else exactDuplicates.groups()
            groups.sumOf { group -> group.photos.count { it.id != group.bestId && it.status in TO_REVIEW } }
        } else {
            libraryDao.count(SessionQueries.countToReview(filter))
        }

    override fun observeFilterPhotos(filter: SessionFilter): Flow<List<Photo>> =
        libraryDao.observePhotos(SessionQueries.browse(filter))
            .throttleLatest(BROWSE_THROTTLE_MS)
            .map { rows -> rows.map { it.toDomain() } }
            // The scans write to the same table without changing anything a grid shows.
            .distinctUntilChanged()

    override fun isDateOrdered(filter: SessionFilter): Boolean = SessionQueries.isDateOrdered(filter)

    override fun observeSmartProgress(): Flow<AnalysisProgress> =
        libraryDao.observeSmartProgress().map { AnalysisProgress(analysed = it.analysed, total = it.total) }.distinctUntilChanged()

    override fun observeCategories(): Flow<List<CategoryCount>> = libraryDao.observeCategoryMasks().map { rows ->
        SmartCategory.entries.mapNotNull { category ->
            val matching = rows.filter { it.mask and category.bit != 0 }
            if (matching.isEmpty()) null else CategoryCount(category, matching.sumOf { it.count }, matching.sumOf { it.toReview })
        }
    }.distinctUntilChanged()

    /** Photos with [input] in their text or their place name, the same as a search session. */
    override fun searchText(input: String): Flow<List<Photo>> {
        if (input.isBlank()) return flowOf(emptyList())
        return libraryDao.observePhotos(SessionQueries.browse(SessionFilter.TextSearch(input), SEARCH_LIMIT))
            .map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeScreenshots(): Flow<ScreenshotSummary> {
        val oldBefore = System.currentTimeMillis() - ScreenshotRules.OLD_AFTER_DAYS * 24 * 60 * 60 * 1000L
        return libraryDao.observeScreenshotFolders(SessionQueries.screenshotFolders(oldBefore)).map { rows ->
            ScreenshotSummary(
                total = rows.sumOf { it.count },
                sizeBytes = rows.sumOf { it.sizeBytes },
                toReview = rows.sumOf { it.toReview },
                oldToReview = rows.sumOf { it.oldToReview },
                folders = rows.map { ScreenshotFolder(it.relativePath, it.count) }.sortedByDescending { it.count },
            )
        }.distinctUntilChanged()
    }

    override suspend fun screenshotsOutside(album: String): List<Photo> =
        libraryDao.photos(SessionQueries.screenshotsOutside(album)).map { it.toDomain() }

    override suspend fun movePhotos(photos: Collection<Photo>, relativePath: String): MoveResult =
        mover.move(photos, relativePath)

    override suspend fun completeCopies(copies: Collection<MovedCopy>): Int = mover.completeCopies(copies)

    override suspend fun moreLikeThis(photoId: Long): SessionFilter.MoreLikeThis {
        val query = libraryDao.contentVector(photoId)
        if (!ContentVectors.isUsable(query)) return SessionFilter.MoreLikeThis(photoId)
        val others = libraryDao.contentVectors().filter { it.mediaStoreId != photoId }
        val ids = withContext(Dispatchers.Default) {
            ContentVectors.nearest(query!!, others.map { it.mediaStoreId to it.contentVector }, MORE_LIKE_THIS_LIMIT, MORE_LIKE_THIS_MIN)
        }
        // The photo itself first, so the page shows what the others are like.
        return SessionFilter.MoreLikeThis(photoId, listOf(photoId) + ids)
    }

    override suspend fun removeFromCategory(photos: Collection<Photo>, category: SmartCategory): Int {
        if (photos.isEmpty()) return 0
        val ids = photos.map { it.id }
        val now = System.currentTimeMillis()
        return db.withTransaction {
            libraryDao.insertCorrections(ids.map { CategoryCorrectionEntity(it, category.bit, now) })
            ids.chunked(SQL_CHUNK).forEach { libraryDao.removeCategory(it, category.bit) }
            // Photos still in the category that look like a corrected one follow it out.
            val corrected = libraryDao.correctionVectors().filter { it.category == category.bit }.map { it.contentVector }
            val following = libraryDao.inCategoryWithVectors(category.bit)
                .filter { CategoryCorrections.followsCorrection(it.contentVector, corrected) }
                .map { it.mediaStoreId }
            following.chunked(SQL_CHUNK).forEach { libraryDao.removeCategory(it, category.bit) }
            following.size
        }
    }

    private companion object {
        val TO_REVIEW = setOf(PhotoStatus.UNREVIEWED, PhotoStatus.SKIPPED)
        const val SEARCH_LIMIT = 1_000
        const val BROWSE_THROTTLE_MS = 500L
        const val MORE_LIKE_THIS_LIMIT = 120
        /**
         * Photos of the same kind (two different receipts) score about 0.3 to 0.9, unrelated ones
         * mostly under 0.3. At 0.5, More like this on a test receipt gave 93% receipts.
         */
        const val MORE_LIKE_THIS_MIN = 0.50
    }
}
