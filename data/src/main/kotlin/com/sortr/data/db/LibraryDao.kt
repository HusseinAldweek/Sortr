package com.sortr.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

/** Everything that isn't in the vault or the Trash. */
private const val IN_LIBRARY = "status NOT IN ('VAULTED', 'TRASHED')"
private const val TO_REVIEW = "status IN ('UNREVIEWED', 'SKIPPED')"

/** Photos checked for duplicates and blur, videos checked for near-identical copies. */
private const val ANALYSED = "((mediaType = 'IMAGE' AND blurScore IS NOT NULL) OR (mediaType = 'VIDEO' AND videoHashes IS NOT NULL))"

@Dao
interface LibraryDao {

    @Query(
        "SELECT p.relativePath AS relativePath, MAX(p.bucketName) AS bucketName, COUNT(*) AS count, " +
            "COALESCE(SUM(p.size), 0) AS sizeBytes, SUM(CASE WHEN p.$TO_REVIEW THEN 1 ELSE 0 END) AS toReview, " +
            "MAX(p.dateTaken) AS newest, " +
            "(SELECT c.uri FROM photos c WHERE c.relativePath = p.relativePath AND c.$IN_LIBRARY " +
            "ORDER BY c.dateTaken DESC LIMIT 1) AS coverUri " +
            "FROM photos p WHERE p.$IN_LIBRARY AND p.relativePath IS NOT NULL GROUP BY p.relativePath",
    )
    fun observeAlbums(): Flow<List<AlbumRow>>

    @Query("SELECT * FROM photos WHERE relativePath = :relativePath AND $IN_LIBRARY ORDER BY dateTaken DESC, mediaStoreId DESC")
    fun observeAlbumPhotos(relativePath: String): Flow<List<PhotoEntity>>

    @Query(
        "SELECT CAST(strftime('%Y', dateTaken / 1000, 'unixepoch', 'localtime') AS INTEGER) AS year, " +
            "CAST(strftime('%m', dateTaken / 1000, 'unixepoch', 'localtime') AS INTEGER) AS month, " +
            "COUNT(*) AS count, COALESCE(SUM(size), 0) AS sizeBytes, " +
            "SUM(CASE WHEN $TO_REVIEW THEN 1 ELSE 0 END) AS toReview " +
            "FROM photos WHERE $IN_LIBRARY GROUP BY year, month ORDER BY year DESC, month DESC",
    )
    fun observeDateBuckets(): Flow<List<DateBucketRow>>

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' AND $TO_REVIEW THEN 1 ELSE 0 END), 0) AS videosToReview, " +
            "COALESCE(SUM(CASE WHEN mediaType = 'VIDEO' THEN 1 ELSE 0 END), 0) AS videos, " +
            "COALESCE(SUM(CASE WHEN mediaType = 'IMAGE' AND blurScore >= 0 AND blurScore < :blurThreshold " +
            "AND detailScore >= :plainDetail AND $TO_REVIEW THEN 1 ELSE 0 END), 0) AS blurryToReview, " +
            "COALESCE(SUM(CASE WHEN mediaType = 'IMAGE' AND detailScore >= 0 AND detailScore < :plainDetail AND $TO_REVIEW " +
            "THEN 1 ELSE 0 END), 0) AS plainToReview, " +
            "COALESCE(SUM(CASE WHEN size >= :largeBytes AND $TO_REVIEW THEN 1 ELSE 0 END), 0) AS largeToReview, " +
            "COALESCE(SUM(isFavorite), 0) AS favorites " +
            "FROM photos WHERE $IN_LIBRARY",
    )
    fun observeQuickCounts(blurThreshold: Double, plainDetail: Double, largeBytes: Long): Flow<QuickCountsRow>

    @Query(
        "SELECT (SELECT COUNT(*) FROM actions WHERE action = 'KEEP') AS kept, " +
            "(SELECT COUNT(*) FROM actions WHERE action = 'DELETE') AS movedToTrash, " +
            "(SELECT COUNT(*) FROM actions WHERE action = 'PURGE') AS deletedFromPhone, " +
            "(SELECT COALESCE(SUM(sizeBytes), 0) FROM actions WHERE action = 'PURGE') AS freedBytes, " +
            "(SELECT COUNT(*) FROM actions WHERE action = 'PRIVATE') AS movedToVault, " +
            "(SELECT COUNT(*) FROM actions WHERE action = 'SKIP') AS skipped, " +
            "(SELECT COUNT(*) FROM vault_items) AS inVault",
    )
    fun observeStats(): Flow<StatsRow>

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN $ANALYSED THEN 1 ELSE 0 END), 0) AS analysed " +
            "FROM photos WHERE mediaType IN ('IMAGE', 'VIDEO') AND $IN_LIBRARY",
    )
    fun observeAnalysisProgress(): Flow<AnalysisRow>

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN $ANALYSED THEN 1 ELSE 0 END), 0) AS analysed " +
            "FROM photos WHERE mediaType IN ('IMAGE', 'VIDEO') AND $IN_LIBRARY",
    )
    suspend fun analysisProgress(): AnalysisRow

    /** Photos still to be checked for duplicates and blur, newest first. */
    @Query("SELECT * FROM photos WHERE blurScore IS NULL AND mediaType = 'IMAGE' AND $IN_LIBRARY ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun unanalysed(limit: Int): List<PhotoEntity>

    @Query(
        "UPDATE photos SET dHash = :hash, blurScore = :blurScore, detailScore = :detailScore, exposureScore = :exposureScore " +
            "WHERE mediaStoreId = :id",
    )
    suspend fun setAnalysis(id: Long, hash: Long?, blurScore: Double, detailScore: Double, exposureScore: Double)

    /** Of [ids], the photos whose faces haven't been checked for the best-shot pick yet. */
    @Query("SELECT mediaStoreId, uri FROM photos WHERE mediaStoreId IN (:ids) AND faceScore IS NULL AND mediaType = 'IMAGE'")
    suspend fun withoutFaceScore(ids: List<Long>): List<PhotoUriRow>

    @Query("UPDATE photos SET faceScore = :score WHERE mediaStoreId = :id")
    suspend fun setFaceScore(id: Long, score: Double)

    @Query("UPDATE photos SET width = :width, height = :height WHERE mediaStoreId = :id")
    suspend fun setDimensions(id: Long, width: Int, height: Int)

    @Query("UPDATE photos SET dateTaken = :dateTaken WHERE mediaStoreId = :id")
    suspend fun setDateTaken(id: Long, dateTaken: Long)

    /** Videos still to be checked for near-identical copies, newest first. */
    @Query("SELECT * FROM photos WHERE videoHashes IS NULL AND mediaType = 'VIDEO' AND $IN_LIBRARY ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun unanalysedVideos(limit: Int): List<PhotoEntity>

    @Query("UPDATE photos SET videoHashes = :hashes WHERE mediaStoreId = :id")
    suspend fun setVideoHashes(id: Long, hashes: String)

    @Query(
        "SELECT mediaStoreId, durationMs, videoHashes FROM photos " +
            "WHERE mediaType = 'VIDEO' AND videoHashes IS NOT NULL AND videoHashes != '' AND $IN_LIBRARY",
    )
    suspend fun videoHashes(): List<VideoHashRow>

    @Query("SELECT COUNT(*) FROM photos WHERE locationRead = 0 AND $IN_LIBRARY")
    suspend fun locationsToRead(): Int

    /** Photos and videos whose location hasn't been read, newest first. */
    @Query("SELECT * FROM photos WHERE locationRead = 0 AND $IN_LIBRARY ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun unreadLocations(limit: Int): List<PhotoEntity>

    @Query(
        "UPDATE photos SET latitude = :latitude, longitude = :longitude, placeCountry = :country, placeId = :cityId, " +
            "placeText = :text, locationRead = 1 WHERE mediaStoreId = :id",
    )
    suspend fun setLocation(id: Long, latitude: Double?, longitude: Double?, country: String?, cityId: Int?, text: String?)

    /** Photo counts per country and city. */
    @Query(
        "SELECT placeCountry AS countryCode, placeId AS cityId, COUNT(*) AS count, " +
            "COALESCE(SUM(CASE WHEN $TO_REVIEW THEN 1 ELSE 0 END), 0) AS toReview " +
            "FROM photos WHERE placeCountry IS NOT NULL AND $IN_LIBRARY GROUP BY placeCountry, placeId",
    )
    fun observePlaceCounts(): Flow<List<PlaceCountRow>>

    /** Everything [com.sortr.domain.analysis.SimilarPhotos] needs, and nothing more, so grouping a big library stays light. */
    @Query("SELECT mediaStoreId, dHash, contentVector, dateTaken FROM photos WHERE dHash IS NOT NULL AND mediaType = 'IMAGE' AND $IN_LIBRARY")
    suspend fun similarInputs(): List<SimilarRow>

    /** Photos the image model hasn't read yet, newest first. */
    @Query("SELECT * FROM photos WHERE contentVector IS NULL AND mediaType = 'IMAGE' AND $IN_LIBRARY ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun unembedded(limit: Int): List<PhotoEntity>

    /** [vector] is empty for a photo that couldn't be read, so it isn't retried forever. */
    @Query("UPDATE photos SET contentVector = :vector WHERE mediaStoreId = :id")
    suspend fun setContentVector(id: Long, vector: ByteArray)

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN contentVector IS NOT NULL THEN 1 ELSE 0 END), 0) AS analysed " +
            "FROM photos WHERE mediaType = 'IMAGE' AND $IN_LIBRARY",
    )
    suspend fun contentProgress(): AnalysisRow

    @Query("SELECT contentVector FROM photos WHERE mediaStoreId = :id")
    suspend fun contentVector(id: Long): ByteArray?

    /** Read photos in the library, for "More like this". */
    @Query("SELECT mediaStoreId, contentVector FROM photos WHERE length(contentVector) > 0 AND mediaType = 'IMAGE' AND $IN_LIBRARY")
    suspend fun contentVectors(): List<ContentVectorRow>

    @Query("SELECT * FROM photos WHERE mediaStoreId IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<PhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorrections(rows: List<CategoryCorrectionEntity>)

    /** Content vectors of the photos taken out of a category, by category bit. */
    @Query(
        "SELECT c.category AS category, p.contentVector AS contentVector FROM category_corrections c " +
            "JOIN photos p ON p.mediaStoreId = c.photoId WHERE length(p.contentVector) > 0",
    )
    suspend fun correctionVectors(): List<CorrectionVectorRow>

    /** Photos in the library that are in [bit]'s category, with their content vectors. */
    @Query(
        "SELECT mediaStoreId, contentVector FROM photos WHERE (smartCategories & :bit) != 0 " +
            "AND length(contentVector) > 0 AND $IN_LIBRARY",
    )
    suspend fun inCategoryWithVectors(bit: Int): List<ContentVectorRow>

    /** Takes [ids] out of [bit]'s category. */
    @Query("UPDATE photos SET smartCategories = smartCategories & ~:bit WHERE mediaStoreId IN (:ids)")
    suspend fun removeCategory(ids: List<Long>, bit: Int)

    @RawQuery
    suspend fun photos(query: SupportSQLiteQuery): List<PhotoEntity>

    @RawQuery
    suspend fun count(query: SupportSQLiteQuery): Int

    @RawQuery
    suspend fun ids(query: SupportSQLiteQuery): List<Long>

    @RawQuery(observedEntities = [PhotoEntity::class])
    fun observeScreenshotFolders(query: SupportSQLiteQuery): Flow<List<ScreenshotFolderRow>>

    /** Photos for a browse page; also reruns when faces or read text change. */
    @RawQuery(observedEntities = [PhotoEntity::class, FaceEntity::class, PhotoTextEntity::class])
    fun observePhotos(query: SupportSQLiteQuery): Flow<List<PhotoEntity>>

    /** Files without a fingerprint whose size matches another file's: the only ones that can be exact copies. */
    @Query("SELECT * FROM photos WHERE contentHash IS NULL AND $SAME_SIZE ORDER BY size LIMIT :limit")
    suspend fun unfingerprinted(limit: Int): List<PhotoEntity>

    @Query("SELECT COUNT(*) FROM photos WHERE contentHash IS NULL AND $SAME_SIZE")
    fun observeUnfingerprinted(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE contentHash IS NULL AND $SAME_SIZE")
    suspend fun unfingerprintedCount(): Int

    @Query("UPDATE photos SET contentHash = :hash WHERE mediaStoreId = :id")
    suspend fun setContentHash(id: Long, hash: String)

    /** Photos not read for categories and text yet, newest first. */
    @Query("SELECT * FROM photos WHERE smartCategories IS NULL AND mediaType = 'IMAGE' AND $IN_LIBRARY ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun unclassified(limit: Int): List<PhotoEntity>

    @Query("UPDATE photos SET smartCategories = :mask WHERE mediaStoreId = :id")
    suspend fun setSmartCategories(id: Long, mask: Int)

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN smartCategories IS NOT NULL THEN 1 ELSE 0 END), 0) AS analysed " +
            "FROM photos WHERE mediaType = 'IMAGE' AND $IN_LIBRARY",
    )
    fun observeSmartProgress(): Flow<AnalysisRow>

    @Query(
        "SELECT COUNT(*) AS total, COALESCE(SUM(CASE WHEN smartCategories IS NOT NULL THEN 1 ELSE 0 END), 0) AS analysed " +
            "FROM photos WHERE mediaType = 'IMAGE' AND $IN_LIBRARY",
    )
    suspend fun smartProgress(): AnalysisRow

    /** Photos per category mask, split by whether they're still to be sorted. */
    @Query(
        "SELECT smartCategories AS mask, COUNT(*) AS count, SUM(CASE WHEN $TO_REVIEW THEN 1 ELSE 0 END) AS toReview " +
            "FROM photos WHERE smartCategories > 0 AND $IN_LIBRARY GROUP BY smartCategories",
    )
    fun observeCategoryMasks(): Flow<List<CategoryMaskRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertText(row: PhotoTextEntity)

    @Query("DELETE FROM photo_text WHERE rowid = :photoId")
    suspend fun deleteText(photoId: Long)

    /** Text of photos that are gone or in the vault. Photos in the Trash keep theirs in case they come back. */
    @Query("DELETE FROM photo_text WHERE rowid NOT IN (SELECT mediaStoreId FROM photos WHERE status != 'VAULTED')")
    suspend fun deleteOrphanText()

    /** Fingerprinted files outside the Trash and the vault. */
    @Query("SELECT mediaStoreId, size, contentHash AS hash FROM photos WHERE contentHash IS NOT NULL AND contentHash != '' AND $IN_LIBRARY")
    suspend fun fingerprints(): List<FingerprintRow>
}

/** In the library, with a size, and not the only file of that exact size. */
private const val SAME_SIZE = "$IN_LIBRARY AND size > 0 AND size IN " +
    "(SELECT size FROM photos WHERE $IN_LIBRARY AND size > 0 GROUP BY size HAVING COUNT(*) > 1)"

data class FingerprintRow(val mediaStoreId: Long, val size: Long, val hash: String)

data class CategoryMaskRow(val mask: Int, val count: Int, val toReview: Int)

data class ScreenshotFolderRow(val relativePath: String, val count: Int, val sizeBytes: Long, val toReview: Int, val oldToReview: Int)

data class AlbumRow(
    val relativePath: String,
    val bucketName: String?,
    val count: Int,
    val sizeBytes: Long,
    val toReview: Int,
    val newest: Long,
    val coverUri: String?,
)

data class DateBucketRow(val year: Int, val month: Int, val count: Int, val sizeBytes: Long, val toReview: Int)

data class QuickCountsRow(val videosToReview: Int, val videos: Int, val blurryToReview: Int, val plainToReview: Int, val largeToReview: Int, val favorites: Int)

data class StatsRow(
    val kept: Int,
    val movedToTrash: Int,
    val deletedFromPhone: Int,
    val freedBytes: Long,
    val movedToVault: Int,
    val skipped: Int,
    val inVault: Int,
)

data class AnalysisRow(val total: Int, val analysed: Int)

@Suppress("ArrayInDataClass")
data class SimilarRow(val mediaStoreId: Long, val dHash: Long, val contentVector: ByteArray?, val dateTaken: Long)

@Suppress("ArrayInDataClass")
data class ContentVectorRow(val mediaStoreId: Long, val contentVector: ByteArray)

@Suppress("ArrayInDataClass")
data class CorrectionVectorRow(val category: Int, val contentVector: ByteArray)

data class PlaceCountRow(val countryCode: String, val cityId: Int?, val count: Int, val toReview: Int)

data class VideoHashRow(val mediaStoreId: Long, val durationMs: Long?, val videoHashes: String)
