package com.sortr.desktop.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import java.io.File

/** A folder the user picked. Everything inside it (and its subfolders) is in Sortr. */
@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val path: String,
    val addedAt: Long,
)

/** A photo or video in one of the picked folders. */
@Entity(
    tableName = "files",
    indices = [Index("path", unique = true), Index("status"), Index("root"), Index("size"), Index("analysed"), Index("contentHash")],
)
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The full path on this PC. */
    val path: String,
    /** The picked folder this file is in. */
    val root: String,
    /** The folder inside [root], with forward slashes and a trailing one ("" for the root itself). */
    val folder: String,
    val name: String,
    val size: Long,
    val modified: Long,
    /** When the photo was taken (from the photo itself), else [modified]. */
    val dateTaken: Long,
    val isVideo: Boolean,
    /** A [com.sortr.domain.model.PhotoStatus] name. */
    val status: String = "UNREVIEWED",
    val statusChangedAt: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    /** The checks below have run (or the file couldn't be read). */
    val analysed: Boolean = false,
    val dHash: Long? = null,
    /** Sharpness (see BlurMeter); −1 if the photo couldn't be read. */
    val blurScore: Double? = null,
    val detail: Double? = null,
    val exposure: Double? = null,
    /** SHA-256 of the whole file, only worked out when another file has the same size. */
    val contentHash: String? = null,
    @ColumnInfo(defaultValue = "0")
    val favorite: Boolean = false,
    /** Sorted into this album (a folder inside [root]) and waiting for the move to be confirmed. */
    val pendingMove: String? = null,
    /** Faces: 0 not looked for yet, 1 done, 2 done with the small-faces look, 3 done but a group photo worth a closer look. */
    @ColumnInfo(defaultValue = "0")
    val facesScanned: Int = 0,
    /** Where it came from: a [MediaFiles.ORIGIN_UNKNOWN], [MediaFiles.ORIGIN_CAMERA] or [MediaFiles.ORIGIN_NOT_CAMERA]. */
    @ColumnInfo(defaultValue = "0")
    val camera: Int = 0,
)

/** A face in a photo. The box is in fractions of the upright photo; [embedding] is SFace's 128 numbers. */
@Entity(tableName = "faces", indices = [Index("fileId"), Index("personId")])
class FaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileId: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val embedding: ByteArray,
    /** A [com.sortr.domain.faces.FaceQuality] name. */
    val quality: String,
    val sizePx: Int,
    val personId: Long? = null,
    /** The user said this face isn't that person. */
    val rejectedPersonId: Long? = null,
)

/**
 * Someone Sortr grouped faces into. [edited] people (named, merged, hidden, corrected or asked
 * about) stay as they are when everyone else is grouped again.
 */
@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String? = null,
    val hidden: Boolean = false,
    val edited: Boolean = false,
)

/** Two people the user said aren't the same person, so Sortr doesn't ask again. */
@Entity(tableName = "people_apart", primaryKeys = ["first", "second"])
data class ApartEntity(val first: Long, val second: Long)

/** A face as the screens need it, without its numbers. */
data class FaceView(
    val id: Long,
    val fileId: Long,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val quality: String,
    val sizePx: Int,
    val personId: Long?,
    val path: String,
    val name: String,
    val dateTaken: Long,
)

/** A face as the grouping needs it. */
class FaceSampleRow(val id: Long, val embedding: ByteArray, val quality: String, val personId: Long?, val rejectedPersonId: Long?)

/** One decision, so it can be undone. */
@Entity(tableName = "actions", indices = [Index("fileId")])
data class ActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileId: Long,
    val action: String,
    val previousStatus: String,
    val previousFavorite: Boolean,
    val previousPendingMove: String?,
    val at: Long,
)

/** Just what change detection needs. */
data class FileKey(val id: Long, val path: String, val size: Long, val modified: Long)

data class AlbumRow(val root: String, val folder: String, val count: Int, val cover: String?, val size: Long, val newest: Long)

data class CountRow(val status: String, val count: Int)

/** A decision from the last 30 days, with the photo as it is now. */
data class RecentRow(
    val actionId: Long,
    /** The [com.sortr.domain.model.SetupAction] name. */
    val kind: String,
    val at: Long,
    @Embedded val file: FileEntity,
)

/**
 * Counts for Home's Clean up tiles: blurry and plain photos not kept; videos and large files,
 * all of them (as their pages show) and those still to sort.
 */
data class QuickCountsRow(
    val blurry: Int,
    val plain: Int,
    val videos: Int,
    val large: Int,
    val allVideos: Int = 0,
    val allLarge: Int = 0,
)

/** Photos and videos still to sort. */
data class MediaCountsRow(val photos: Int, val videos: Int)

/** How many photos were sorted on [day] (yyyy-MM-dd). */
data class DayCountRow(val day: String, val count: Int)

/** A running total for Stats ("deleted", "freed"), kept after the files themselves are gone. */
@Entity(tableName = "tallies")
data class TallyEntity(@PrimaryKey val name: String, val value: Long)

@Dao
interface FileDao {

    @Query("SELECT * FROM folders ORDER BY addedAt")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY addedAt")
    suspend fun folders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFolder(folder: FolderEntity)

    @Transaction
    suspend fun removeFolder(path: String) {
        deleteFolder(path)
        deleteFilesIn(path)
    }

    @Query("DELETE FROM folders WHERE path = :path")
    suspend fun deleteFolder(path: String)

    @Query("DELETE FROM files WHERE root = :root")
    suspend fun deleteFilesIn(root: String)

    @Query("SELECT id, path, size, modified FROM files WHERE root = :root")
    suspend fun keys(root: String): List<FileKey>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(files: List<FileEntity>)

    @Query(
        "UPDATE files SET size = :size, modified = :modified, dateTaken = :modified, analysed = 0, dHash = NULL, " +
            "blurScore = NULL, detail = NULL, exposure = NULL, contentHash = NULL, facesScanned = 0, camera = 0 WHERE id = :id",
    )
    suspend fun markChanged(id: Long, size: Long, modified: Long)

    @Query("DELETE FROM files WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("SELECT * FROM files WHERE id = :id")
    suspend fun byId(id: Long): FileEntity?

    @Query("SELECT * FROM files WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<FileEntity>

    @Query("SELECT * FROM files WHERE analysed = 0 ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun unanalysed(limit: Int): List<FileEntity>

    @Query(
        "UPDATE files SET analysed = 1, width = :width, height = :height, dateTaken = :dateTaken, dHash = :dHash, " +
            "blurScore = :blurScore, detail = :detail, exposure = :exposure, camera = :camera WHERE id = :id",
    )
    suspend fun setAnalysis(id: Long, width: Int, height: Int, dateTaken: Long, dHash: Long?, blurScore: Double?, detail: Double?, exposure: Double?, camera: Int)

    /** HEIC photos checked before Sortr could read them are checked again. */
    @Query(
        "UPDATE files SET analysed = 0, facesScanned = 0 WHERE isVideo = 0 AND analysed = 1 AND blurScore IS NULL " +
            "AND (lower(name) LIKE '%.heic' OR lower(name) LIKE '%.heif')",
    )
    suspend fun recheckHeif()

    /** Files checked before Sortr looked at where they came from. */
    @Query("SELECT * FROM files WHERE camera = 0 AND analysed = 1 LIMIT :limit")
    suspend fun originUnknown(limit: Int): List<FileEntity>

    @Query("UPDATE files SET camera = :camera WHERE id = :id")
    suspend fun setOrigin(id: Long, camera: Int)

    /** The file's date on disk was set to [modified] by Sortr. */
    @Query("UPDATE files SET modified = :modified WHERE id = :id")
    suspend fun setModified(id: Long, modified: Long)

    /** Photos (and videos) that didn't come from a camera: downloaded, saved from apps, received. */
    @Query("SELECT * FROM files WHERE camera = 2 AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY dateTaken DESC")
    fun observeNotFromCamera(): Flow<List<FileEntity>>

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN isVideo = 0 THEN 1 ELSE 0 END), 0) AS photos, " +
            "COALESCE(SUM(CASE WHEN isVideo = 1 THEN 1 ELSE 0 END), 0) AS videos FROM files WHERE status IN ('UNREVIEWED', 'SKIPPED')",
    )
    fun observeToSortByType(): Flow<MediaCountsRow>

    /** Files that share their size with another file and haven't been fingerprinted yet. */
    @Query(
        "SELECT * FROM files WHERE contentHash IS NULL AND size > 0 AND size IN " +
            "(SELECT size FROM files GROUP BY size HAVING COUNT(*) > 1) LIMIT :limit",
    )
    suspend fun unfingerprinted(limit: Int): List<FileEntity>

    @Query("UPDATE files SET contentHash = :hash WHERE id = :id")
    suspend fun setContentHash(id: Long, hash: String)

    @Query("SELECT COUNT(*) FROM files")
    fun observeTotal(): Flow<Int>

    @Query("SELECT COUNT(*) FROM files")
    suspend fun totalNow(): Int

    @Query("SELECT COUNT(*) FROM files WHERE analysed = 1")
    suspend fun analysedNow(): Int

    @Query("SELECT COUNT(*) FROM files WHERE analysed = 1")
    fun observeAnalysed(): Flow<Int>

    @Query("SELECT status, COUNT(*) AS count FROM files GROUP BY status")
    fun observeCounts(): Flow<List<CountRow>>

    /** To sort: never decided first, then skipped; newest first. */
    @Query(
        "SELECT * FROM files WHERE status IN ('UNREVIEWED', 'SKIPPED') AND (:root IS NULL OR (root = :root AND folder = :folder)) " +
            "ORDER BY status = 'SKIPPED', dateTaken DESC",
    )
    suspend fun toSort(root: String?, folder: String?): List<FileEntity>

    @Query("SELECT * FROM files WHERE status NOT IN ('TRASHED', 'VAULTED') ORDER BY dateTaken DESC")
    fun observeLibrary(): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE root = :root AND folder = :folder AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY dateTaken DESC")
    fun observeAlbum(root: String, folder: String): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE status = :status ORDER BY statusChangedAt DESC")
    fun observeWithStatus(status: String): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE favorite = 1 AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY dateTaken DESC")
    fun observeFavorites(): Flow<List<FileEntity>>

    @Query(
        "SELECT * FROM files WHERE isVideo = 0 AND blurScore >= 0 AND blurScore < :threshold AND detail >= :plain " +
            "AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY blurScore",
    )
    fun observeBlurry(threshold: Double, plain: Double): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE isVideo = 1 AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY size DESC")
    fun observeVideos(): Flow<List<FileEntity>>

    /** Photos with almost nothing in them (a wall, the sky, a black frame), plainest first. */
    @Query(
        "SELECT * FROM files WHERE isVideo = 0 AND detail >= 0 AND detail < :plain " +
            "AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY detail",
    )
    fun observePlain(plain: Double): Flow<List<FileEntity>>

    /** Files of at least [min] bytes, biggest first. */
    @Query("SELECT * FROM files WHERE size >= :min AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY size DESC")
    fun observeLarge(min: Long): Flow<List<FileEntity>>

    /** What the Clean up tiles on Home count. */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN isVideo = 0 AND blurScore >= 0 AND blurScore < :threshold AND detail >= :plain AND status != 'KEPT' THEN 1 ELSE 0 END), 0) AS blurry, " +
            "COALESCE(SUM(CASE WHEN isVideo = 0 AND detail >= 0 AND detail < :plain AND status != 'KEPT' THEN 1 ELSE 0 END), 0) AS plain, " +
            "COALESCE(SUM(CASE WHEN isVideo = 1 AND status IN ('UNREVIEWED', 'SKIPPED') THEN 1 ELSE 0 END), 0) AS videos, " +
            "COALESCE(SUM(CASE WHEN size >= :large AND status IN ('UNREVIEWED', 'SKIPPED') THEN 1 ELSE 0 END), 0) AS large, " +
            "COALESCE(SUM(CASE WHEN isVideo = 1 THEN 1 ELSE 0 END), 0) AS allVideos, " +
            "COALESCE(SUM(CASE WHEN size >= :large THEN 1 ELSE 0 END), 0) AS allLarge " +
            "FROM files WHERE status NOT IN ('TRASHED', 'VAULTED')",
    )
    fun observeQuickCounts(threshold: Double, plain: Double, large: Long): Flow<QuickCountsRow>

    @Query("SELECT * FROM files WHERE dHash IS NOT NULL AND isVideo = 0 AND status NOT IN ('TRASHED', 'VAULTED')")
    fun observeHashed(): Flow<List<FileEntity>>

    @Query(
        "SELECT * FROM files WHERE contentHash IN (SELECT contentHash FROM files WHERE contentHash IS NOT NULL " +
            "AND status NOT IN ('TRASHED', 'VAULTED') GROUP BY contentHash HAVING COUNT(*) > 1) " +
            "AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY contentHash, dateTaken",
    )
    fun observeExactCopies(): Flow<List<FileEntity>>

    @Query(
        "SELECT * FROM files WHERE contentHash IN (SELECT contentHash FROM files WHERE contentHash IS NOT NULL " +
            "AND status NOT IN ('TRASHED', 'VAULTED') GROUP BY contentHash HAVING COUNT(*) > 1) " +
            "AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY contentHash, dateTaken",
    )
    suspend fun exactCopiesNow(): List<FileEntity>

    @Query(
        "SELECT * FROM files WHERE isVideo = 0 AND blurScore >= 0 AND blurScore < :threshold AND detail >= :plain " +
            "AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY blurScore LIMIT :limit",
    )
    suspend fun blurryNow(threshold: Double, plain: Double, limit: Int): List<FileEntity>

    @Query("SELECT * FROM files WHERE dHash IS NOT NULL AND isVideo = 0 AND status NOT IN ('TRASHED', 'VAULTED')")
    suspend fun hashedNow(): List<FileEntity>

    @Query("SELECT * FROM files WHERE isVideo = 1 AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY size DESC LIMIT :limit")
    suspend fun biggestVideosNow(limit: Int): List<FileEntity>

    @Query(
        "SELECT root, folder, COUNT(*) AS count, COALESCE(MAX(CASE WHEN isVideo = 0 THEN path END), MAX(path)) AS cover, " +
            "SUM(size) AS size, MAX(dateTaken) AS newest FROM files " +
            "WHERE status NOT IN ('TRASHED', 'VAULTED') GROUP BY root, folder ORDER BY root, folder",
    )
    fun observeAlbums(): Flow<List<AlbumRow>>

    /** Every file directly in one folder, whatever its status. */
    @Query("SELECT * FROM files WHERE root = :root AND folder = :folder")
    suspend fun inFolder(root: String, folder: String): List<FileEntity>

    /** Every file in [prefix] or a folder under it (prefix ends in a slash). */
    @Query("SELECT * FROM files WHERE root = :root AND substr(folder, 1, length(:prefix)) = :prefix")
    suspend fun under(root: String, prefix: String): List<FileEntity>

    /** A file moved on disk; unlike [moved], an album it's waiting for stays. */
    @Query("UPDATE files SET path = :path, root = :root, folder = :folder, name = :name WHERE id = :id")
    suspend fun relocate(id: Long, path: String, root: String, folder: String, name: String)

    @Query("SELECT * FROM files WHERE pendingMove IS NOT NULL")
    suspend fun pendingNow(): List<FileEntity>

    @Query("SELECT * FROM files WHERE pendingMove IS NOT NULL AND status NOT IN ('TRASHED', 'VAULTED')")
    fun observePendingMoves(): Flow<List<FileEntity>>

    @Query("UPDATE files SET status = :status, statusChangedAt = :at WHERE id IN (:ids)")
    suspend fun setStatus(ids: List<Long>, status: String, at: Long)

    @Query("UPDATE files SET status = 'UNREVIEWED', statusChangedAt = :at WHERE status IN ('KEPT', 'SKIPPED')")
    suspend fun resetReviewed(at: Long)

    @Query("UPDATE files SET favorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavorite(ids: List<Long>, favorite: Boolean)

    @Query("UPDATE files SET pendingMove = :album WHERE id IN (:ids)")
    suspend fun setPendingMove(ids: List<Long>, album: String?)

    @Query("UPDATE files SET path = :path, root = :root, folder = :folder, name = :name, pendingMove = NULL WHERE id = :id")
    suspend fun moved(id: Long, path: String, root: String, folder: String, name: String)

    @Query("SELECT * FROM files WHERE status IN ('KEPT', 'SKIPPED', 'TRASHED')")
    suspend fun decided(): List<FileEntity>

    @Query("SELECT * FROM files")
    suspend fun all(): List<FileEntity>

    @Insert
    suspend fun log(action: ActionEntity): Long

    @Query("SELECT * FROM actions WHERE id = :id")
    suspend fun action(id: Long): ActionEntity?

    @Query("DELETE FROM actions WHERE id = :id")
    suspend fun deleteAction(id: Long)

    /**
     * Old decisions go. Those of files that are gone stay until then: the daily goal's streak
     * still counts them.
     */
    @Query("DELETE FROM actions WHERE at < :before")
    suspend fun pruneActions(before: Long)

    /** Photos sorted on each day since [since] (skips don't count), on this PC's calendar. */
    @Query(
        "SELECT date(at / 1000, 'unixepoch', 'localtime') AS day, COUNT(*) AS count FROM actions " +
            "WHERE at >= :since AND `action` != 'SKIP' GROUP BY day",
    )
    fun observeSortedPerDay(since: Long): Flow<List<DayCountRow>>

    /** Each photo's latest decision since [since], newest first. */
    @Query(
        "SELECT a.id AS actionId, a.`action` AS kind, a.at AS at, f.* FROM actions a JOIN files f ON f.id = a.fileId " +
            "WHERE a.at >= :since AND a.id = (SELECT MAX(b.id) FROM actions b WHERE b.fileId = a.fileId) ORDER BY a.at DESC",
    )
    fun observeRecent(since: Long): Flow<List<RecentRow>>

    @Query("INSERT OR IGNORE INTO tallies (name, value) VALUES (:name, 0)")
    suspend fun startTally(name: String)

    @Query("UPDATE tallies SET value = value + :amount WHERE name = :name")
    suspend fun addToTally(name: String, amount: Long)

    @Query("SELECT * FROM tallies")
    fun observeTallies(): Flow<List<TallyEntity>>
}

/** Faces and people. Faces of photos in the Trash or Private are never shown or counted. */
@Dao
interface FaceDao {
    @Query(
        "SELECT * FROM files WHERE facesScanned = 0 AND isVideo = 0 AND analysed = 1 AND status NOT IN ('TRASHED', 'VAULTED') " +
            "ORDER BY dateTaken DESC LIMIT :limit",
    )
    suspend fun unscanned(limit: Int): List<FileEntity>

    @Query("SELECT * FROM files WHERE facesScanned = 3 AND status NOT IN ('TRASHED', 'VAULTED') ORDER BY dateTaken DESC LIMIT :limit")
    suspend fun needingSmallPass(limit: Int): List<FileEntity>

    @Query("SELECT COUNT(*) FROM files WHERE isVideo = 0 AND status NOT IN ('TRASHED', 'VAULTED')")
    suspend fun photoCount(): Int

    @Query("SELECT COUNT(*) FROM files WHERE isVideo = 0 AND facesScanned != 0 AND status NOT IN ('TRASHED', 'VAULTED')")
    suspend fun scannedCount(): Int

    @Query("UPDATE files SET facesScanned = :state WHERE id = :id")
    suspend fun setScanned(id: Long, state: Int)

    @Query("UPDATE files SET facesScanned = 0")
    suspend fun forgetScans()

    /** Screenshots left out of face scanning get looked at after all. */
    @Query("UPDATE files SET facesScanned = 0 WHERE facesScanned = 4")
    suspend fun forgetSkipped()

    /** Photos with at least one face, for leaving screenshots out. */
    @Query("SELECT * FROM files WHERE id IN (SELECT DISTINCT fileId FROM faces)")
    suspend fun withFaces(): List<FileEntity>

    /** Photos looked at for faces where none were found, newest first. */
    @Query(
        "SELECT * FROM files WHERE isVideo = 0 AND facesScanned IN (1, 2, 3) AND status NOT IN ('TRASHED', 'VAULTED') " +
            "AND id NOT IN (SELECT DISTINCT fileId FROM faces) ORDER BY dateTaken DESC",
    )
    fun observeNoFaces(): Flow<List<FileEntity>>

    @Insert
    suspend fun insertFaces(faces: List<FaceEntity>): List<Long>

    @Query("SELECT * FROM faces WHERE fileId = :fileId")
    suspend fun facesOf(fileId: Long): List<FaceEntity>

    @Query("DELETE FROM faces WHERE fileId IN (:fileIds)")
    suspend fun deleteFacesOf(fileIds: List<Long>)

    @Query("DELETE FROM faces")
    suspend fun deleteAllFaces()

    @Query("DELETE FROM faces WHERE fileId NOT IN (SELECT id FROM files)")
    suspend fun deleteOrphanFaces()

    @Query(
        "SELECT faces.id, faces.embedding, faces.quality, faces.personId, faces.rejectedPersonId FROM faces " +
            "JOIN files ON files.id = faces.fileId WHERE files.status NOT IN ('TRASHED', 'VAULTED')",
    )
    suspend fun samples(): List<FaceSampleRow>

    @Query(
        "SELECT faces.id, faces.fileId, faces.left, faces.top, faces.right, faces.bottom, faces.quality, faces.sizePx, faces.personId, " +
            "files.path, files.name, files.dateTaken FROM faces JOIN files ON files.id = faces.fileId " +
            "WHERE files.status NOT IN ('TRASHED', 'VAULTED') ORDER BY files.dateTaken DESC",
    )
    fun observeFaces(): Flow<List<FaceView>>

    @Query(
        "SELECT DISTINCT files.* FROM files JOIN faces ON faces.fileId = files.id " +
            "WHERE faces.personId = :personId AND files.status NOT IN ('TRASHED', 'VAULTED') ORDER BY files.dateTaken DESC",
    )
    fun observePhotosOf(personId: Long): Flow<List<FileEntity>>

    @Query("UPDATE faces SET personId = :personId WHERE id IN (:faceIds)")
    suspend fun setPerson(faceIds: List<Long>, personId: Long?)

    @Query("UPDATE faces SET personId = NULL, rejectedPersonId = :personId WHERE id IN (:faceIds)")
    suspend fun reject(faceIds: List<Long>, personId: Long)

    @Query("UPDATE faces SET personId = :into WHERE personId IN (:from)")
    suspend fun movePeople(from: List<Long>, into: Long)

    @Query("UPDATE faces SET personId = NULL WHERE personId IN (:ids)")
    suspend fun unassign(ids: List<Long>)

    @Query("SELECT id FROM faces WHERE personId = :personId AND fileId IN (:fileIds)")
    suspend fun facesOfIn(personId: Long, fileIds: List<Long>): List<Long>

    @Insert
    suspend fun insertPerson(person: PersonEntity): Long

    @Query("SELECT * FROM people")
    suspend fun people(): List<PersonEntity>

    @Query("SELECT * FROM people")
    fun observePeople(): Flow<List<PersonEntity>>

    @Query("UPDATE people SET name = :name, edited = 1 WHERE id = :id")
    suspend fun rename(id: Long, name: String?)

    @Query("UPDATE people SET hidden = :hidden, edited = 1 WHERE id IN (:ids)")
    suspend fun setHidden(ids: List<Long>, hidden: Boolean)

    @Query("UPDATE people SET edited = 1 WHERE id IN (:ids)")
    suspend fun markEdited(ids: List<Long>)

    @Query("DELETE FROM people WHERE id IN (:ids)")
    suspend fun deletePeople(ids: List<Long>)

    @Query("DELETE FROM people")
    suspend fun deleteAllPeople()

    /** People left with no faces at all, unless they have a name. */
    @Query("DELETE FROM people WHERE name IS NULL AND id NOT IN (SELECT DISTINCT personId FROM faces WHERE personId IS NOT NULL)")
    suspend fun deleteEmptyPeople()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun keepApart(pair: ApartEntity)

    @Query("SELECT * FROM people_apart")
    suspend fun apart(): List<ApartEntity>

    @Query("DELETE FROM people_apart")
    suspend fun deleteAllApart()
}

/**
 * A photo in the vault. Like on the phone, the name, size and dates are plain so the vault can be
 * listed while locked; the photo, its thumbnail and its key are encrypted (see [VaultCrypto]).
 */
@Entity(tableName = "vault_items", indices = [Index("sha256")])
class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** The files' name in the vault folder, without `.svf` or `.svt`. */
    val fileName: String,
    val hasThumbnail: Boolean,
    val originalName: String,
    /** Where it came from on this PC, for Take out; "" for photos from a phone backup. */
    val originalFolder: String,
    val mimeType: String,
    val originalSize: Long,
    val dateTaken: Long,
    val addedAt: Long,
    val width: Int,
    val height: Int,
    val sha256: String,
    /** This photo's key, encrypted with the vault key. */
    val wrappedKey: ByteArray,
)

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY dateTaken DESC, id DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items ORDER BY dateTaken DESC, id DESC")
    suspend fun all(): List<VaultItemEntity>

    @Insert
    suspend fun insert(item: VaultItemEntity): Long

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM vault_items WHERE sha256 = :sha256")
    suspend fun countWithHash(sha256: String): Int

    @Query("SELECT COUNT(*) FROM vault_items")
    fun observeCount(): Flow<Int>
}

@Database(
    entities = [
        FolderEntity::class, FileEntity::class, ActionEntity::class, FaceEntity::class, PersonEntity::class, ApartEntity::class,
        VaultItemEntity::class, TallyEntity::class,
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)],
)
abstract class DesktopDatabase : RoomDatabase() {
    abstract fun files(): FileDao

    abstract fun faces(): FaceDao

    abstract fun vault(): VaultDao

    companion object {
        fun open(file: File): DesktopDatabase =
            Room.databaseBuilder<DesktopDatabase>(name = file.absolutePath)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
