package com.sortr.desktop.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.sortr.domain.analysis.BlurMeter
import com.sortr.domain.analysis.CleanCandidate
import com.sortr.domain.analysis.CleanReason
import com.sortr.domain.analysis.DuplicateCandidate
import com.sortr.domain.analysis.DuplicateFinder
import com.sortr.domain.analysis.ExactCopies
import com.sortr.domain.analysis.QuickClean
import com.sortr.domain.analysis.SimilarCandidate
import com.sortr.domain.analysis.SimilarPhotos
import com.sortr.domain.model.DailyGoal
import com.sortr.domain.model.Decision
import com.sortr.domain.model.MediaSource
import com.sortr.domain.model.MediaType
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SwipeAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** Which photos a page or a sorting session covers. */
sealed interface Selection {
    data object Everything : Selection

    /** One folder: [folder] inside the picked folder [root]. */
    data class Album(val root: String, val folder: String) : Selection

    /** Exactly these files, in this order (a group of similar photos, say). */
    data class Files(val ids: List<Long>) : Selection
}

/** Photos that look alike, with the one Sortr would keep. */
data class PhotoGroup(val files: List<FileEntity>, val bestId: Long)

data class Album(
    val root: String,
    val folder: String,
    val count: Int,
    val cover: String?,
    val size: Long = 0,
    /** When the newest photo in it was taken. */
    val newest: Long = 0,
) {
    val path: String get() = File(root, folder).absolutePath
    val name: String get() = folder.trimEnd('/').substringAfterLast('/').ifEmpty { File(root).name.ifEmpty { root } }

    /** The folder the user picked can't be renamed or emptied from inside Sortr; its subfolders can. */
    val isPickedFolder: Boolean get() = folder.isEmpty()
}

enum class RenameResult { DONE, NAME_TAKEN, BAD_NAME, FAILED }

/** One folder that organizing by year would make, and how many photos go into it. */
data class YearFolder(val year: Int, val folder: File, val count: Int)

data class Counts(val total: Int, val toSort: Int, val trashed: Int, val private: Int)

/** What happened when the Trash was emptied. */
data class EmptyResult(val recycled: Int, val noRecycleBin: List<FileEntity>, val failed: Int)

data class MoveResult(val moved: Int, val failed: Int)

/** A folder arranging by date would fill, and how many photos go into it. */
data class DateFolder(val folder: File, val year: Int, val count: Int)

/** Why a folder couldn't be moved. */
enum class FolderMoveProblem { PICKED_FOLDER, INTO_ITSELF, ALREADY_THERE }

/**
 * Everything the screens read and change. Files on disk change only in [emptyTrash],
 * [deleteForGood], [applyMoves], [renameAlbum], [mergeAlbums] and [organizeByYear], each after
 * the user confirmed.
 */
class Library(private val db: DesktopDatabase) {

    private val dao = db.files()

    val folders: Flow<List<FolderEntity>> = dao.observeFolders()

    val counts: Flow<Counts> = dao.observeCounts().map { rows ->
        val by = rows.associate { it.status to it.count }
        Counts(
            total = rows.sumOf { it.count },
            toSort = (by["UNREVIEWED"] ?: 0) + (by["SKIPPED"] ?: 0),
            trashed = by["TRASHED"] ?: 0,
            private = by["VAULTED"] ?: 0,
        )
    }.distinctUntilChanged()

    val checked: Flow<Pair<Int, Int>> = combine(dao.observeAnalysed(), dao.observeTotal()) { done, total -> done to total }

    suspend fun addFolder(folder: File) = dao.addFolder(FolderEntity(folder.absolutePath, System.currentTimeMillis()))

    /** Sortr forgets the folder and its decisions; the files stay where they are. */
    suspend fun removeFolder(path: String) = dao.removeFolder(path)

    fun library(): Flow<List<FileEntity>> = dao.observeLibrary()

    fun album(root: String, folder: String): Flow<List<FileEntity>> = dao.observeAlbum(root, folder)

    fun trash(): Flow<List<FileEntity>> = dao.observeWithStatus(PhotoStatus.TRASHED.name)

    fun private(): Flow<List<FileEntity>> = dao.observeWithStatus(PhotoStatus.VAULTED.name)

    fun favorites(): Flow<List<FileEntity>> = dao.observeFavorites()

    fun blurry(): Flow<List<FileEntity>> = dao.observeBlurry(BlurMeter.BLURRY_THRESHOLD, BlurMeter.PLAIN_DETAIL)

    fun videos(): Flow<List<FileEntity>> = dao.observeVideos()

    /** Photos with almost nothing in them, plainest first; ones the user kept aren't suggested again. */
    fun plain(): Flow<List<FileEntity>> = dao.observePlain(BlurMeter.PLAIN_DETAIL).map { files -> files.filter { it.status != PhotoStatus.KEPT.name } }

    /** Photos and videos of at least [SessionFilter.LARGE_FILE_BYTES], biggest first. */
    fun large(): Flow<List<FileEntity>> = dao.observeLarge(SessionFilter.LARGE_FILE_BYTES)

    /** The counts on Home's Clean up tiles that a query can give. */
    val quickCounts: Flow<QuickCountsRow> =
        dao.observeQuickCounts(BlurMeter.BLURRY_THRESHOLD, BlurMeter.PLAIN_DETAIL, SessionFilter.LARGE_FILE_BYTES).distinctUntilChanged()

    /** How many groups of similar photos and of exact copies there are now. */
    suspend fun groupCounts(): Pair<Int, Int> = withContext(Dispatchers.Default) {
        similarGroupsOf(dao.hashedNow()).size to exactGroupsOf(dao.exactCopiesNow()).size
    }

    /** Photos sorted on each day of the last [DailyGoal.STREAK_WINDOW_DAYS] days, for the daily goal. */
    fun sortedPerDay(): Flow<Map<LocalDate, Int>> {
        val since = LocalDate.now().minusDays(DailyGoal.STREAK_WINDOW_DAYS.toLong()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return dao.observeSortedPerDay(since).map { rows ->
            rows.mapNotNull { row -> runCatching { LocalDate.parse(row.day) to row.count }.getOrNull() }.toMap()
        }
    }

    fun albums(): Flow<List<Album>> = dao.observeAlbums().map { rows -> rows.map { Album(it.root, it.folder, it.count, it.cover, it.size, it.newest) } }

    fun pendingMoves(): Flow<List<FileEntity>> = dao.observePendingMoves()

    /** Similar photos: copies by perceptual hash, best shot first. Groups where every photo was kept are left out. */
    fun similarGroups(): Flow<List<PhotoGroup>> = dao.observeHashed().map(::similarGroupsOf).flowOn(Dispatchers.Default)

    /** Byte-identical files, with the copy to keep. */
    fun exactGroups(): Flow<List<PhotoGroup>> = dao.observeExactCopies().map(::exactGroupsOf).flowOn(Dispatchers.Default)

    private fun similarGroupsOf(files: List<FileEntity>): List<PhotoGroup> {
        val byId = files.associateBy { it.id }
        return SimilarPhotos.groups(files.map { SimilarCandidate(it.id, it.dHash ?: 0, null, it.dateTaken) })
            .map { ids -> ids.mapNotNull(byId::get) }
            .filterNot { group -> group.all { it.status == PhotoStatus.KEPT.name } }
            .map { group -> PhotoGroup(group, DuplicateFinder.pickBest(group.map(::candidate))) }
            .sortedByDescending { group -> group.files.maxOf { it.dateTaken } }
    }

    private fun exactGroupsOf(files: List<FileEntity>): List<PhotoGroup> =
        files.groupBy { it.contentHash }.values
            .filter { it.size > 1 }
            // Every copy kept on purpose: the user said they're all wanted.
            .filterNot { group -> group.all { it.status == PhotoStatus.KEPT.name } }
            .map { group -> PhotoGroup(group, ExactCopies.pickKeeper(group.map { it.toPhoto() })) }
            .sortedByDescending { group -> group.files.maxOf { it.dateTaken } }

    /**
     * Photos to sort for [selection]: never decided first, then skipped. Everything and albums
     * show only [media], in [order]; chosen photos come as they were chosen.
     */
    suspend fun toSort(selection: Selection, media: SortMedia = SortMedia.ALL, order: SortOrder = SortOrder.NEWEST): List<Photo> = when (selection) {
        Selection.Everything -> arrange(dao.toSort(null, null), media, order)
        is Selection.Album -> arrange(dao.toSort(selection.root, selection.folder), media, order)
        is Selection.Files -> dao.byIds(selection.ids).let { found ->
            val byId = found.associateBy { it.id }
            selection.ids.mapNotNull(byId::get).filter { it.status == "UNREVIEWED" || it.status == "SKIPPED" }
        }
    }.map { it.toPhoto() }

    private fun arrange(files: List<FileEntity>, media: SortMedia, order: SortOrder): List<FileEntity> {
        val wanted = when (media) {
            SortMedia.ALL -> files
            SortMedia.PHOTOS -> files.filter { !it.isVideo }
            SortMedia.VIDEOS -> files.filter { it.isVideo }
        }
        // Skipped photos still come after the ones never decided.
        val (fresh, skipped) = wanted.partition { it.status != PhotoStatus.SKIPPED.name }
        fun ordered(list: List<FileEntity>) = when (order) {
            SortOrder.NEWEST -> list
            SortOrder.OLDEST -> list.sortedBy { it.dateTaken }
            SortOrder.BIGGEST -> list.sortedByDescending { it.size }
            SortOrder.RANDOM -> list.shuffled()
        }
        return ordered(fresh) + ordered(skipped)
    }

    /** Photos and videos still to sort, counted apart. */
    val toSortByType: Flow<MediaCountsRow> = dao.observeToSortByType().distinctUntilChanged()

    /** Photos and videos that didn't come from a camera, screenshots left out (they have their own place). */
    fun notFromCamera(): Flow<List<FileEntity>> = dao.observeNotFromCamera()
        .map { files -> files.filterNot { Sources.matches(it, MediaSource.SCREENSHOTS) } }
        .flowOn(Dispatchers.Default)

    suspend fun file(id: Long): FileEntity? = dao.byId(id)

    /**
     * Records a decision from a swipe. [album] is where a MOVE or ASK step sends the photo: a
     * folder path, or an album name for a folder inside the photo's picked folder. The move
     * itself waits for confirmation on the Albums page.
     */
    suspend fun decide(photo: Photo, action: SetupAction, album: String?): Decision {
        val file = checkNotNull(dao.byId(photo.id)) { "Photo ${photo.id} is gone" }
        val target = album?.let { albumPath(file, it) }
        val swipe = swipeOf(action)
        val now = System.currentTimeMillis()
        val actionId = db.useWriterConnection { connection ->
            connection.immediateTransaction {
                val id = dao.log(ActionEntity(fileId = file.id, action = action.name, previousStatus = file.status, previousFavorite = file.favorite, previousPendingMove = file.pendingMove, at = now))
                dao.setStatus(listOf(file.id), swipe.resultStatus.name, now)
                if (action == SetupAction.FAVORITE) dao.setFavorite(listOf(file.id), true)
                if ((action == SetupAction.MOVE || action == SetupAction.ASK) && target != null) dao.setPendingMove(listOf(file.id), target)
                id
            }
        }
        return Decision(actionId, photo, swipe, PhotoStatus.valueOf(file.status))
    }

    /** Puts a photo back exactly as it was before [decision]. */
    suspend fun undo(decision: Decision) = undoAction(decision.actionId)

    /** Puts photos back as they were before these decisions (Recent's Undo). */
    suspend fun undoActions(actionIds: List<Long>) = actionIds.forEach { undoAction(it) }

    private suspend fun undoAction(actionId: Long) {
        val action = dao.action(actionId) ?: return
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                dao.setStatus(listOf(action.fileId), action.previousStatus, System.currentTimeMillis())
                dao.setFavorite(listOf(action.fileId), action.previousFavorite)
                dao.setPendingMove(listOf(action.fileId), action.previousPendingMove)
                dao.deleteAction(action.id)
            }
        }
    }

    /**
     * Decisions are kept for the daily goal's streak (Recent shows the last [RECENT_DAYS] days);
     * older ones go when a session starts.
     */
    suspend fun pruneUndo() = dao.pruneActions(System.currentTimeMillis() - DailyGoal.STREAK_WINDOW_DAYS * DAY)

    /** Each photo's latest decision from the last [RECENT_DAYS] days, while it still holds. */
    fun recent(): Flow<List<RecentItem>> = dao.observeRecent(System.currentTimeMillis() - RECENT_DAYS * DAY).map { rows ->
        rows.mapNotNull { row ->
            val decision = runCatching { swipeOf(SetupAction.valueOf(row.kind)).resultStatus }.getOrNull() ?: return@mapNotNull null
            if (row.file.status != decision.name) return@mapNotNull null
            RecentItem(row.actionId, row.file, decision, row.at)
        }
    }.flowOn(Dispatchers.Default)

    /** The apps photos came from, with counts; only apps with photos. */
    fun sources(parts: List<MediaSource> = Sources.APPS): Flow<List<SourceEntry>> = library().map { files ->
        Sources.group(files, parts).mapNotNull { (source, list) ->
            if (list.isEmpty()) null else SourceEntry(source, list.size, list.count { it.toSort })
        }
    }.flowOn(Dispatchers.Default)

    /** Photos and videos from [source], newest first; only those older than [olderThanDays] if given. */
    fun fromSource(source: MediaSource, olderThanDays: Int? = null): Flow<List<FileEntity>> = library().map { files ->
        val before = olderThanDays?.let { System.currentTimeMillis() - it * DAY }
        Sources.group(files, listOf(source)).getValue(source).filter { before == null || it.dateTaken < before }
    }.flowOn(Dispatchers.Default)

    /** Every year with photos, newest first. */
    fun years(): Flow<List<DateEntry>> = library().map { files ->
        files.groupBy { yearOf(it.dateTaken) }.map { (year, list) -> dateEntry(year, 0, list) }.sortedByDescending { it.year }
    }.flowOn(Dispatchers.Default)

    /** The months of [year] with photos, newest first. */
    fun months(year: Int): Flow<List<DateEntry>> = library().map { files ->
        files.filter { yearOf(it.dateTaken) == year }
            .groupBy { monthOf(it.dateTaken) }
            .map { (month, list) -> dateEntry(year, month, list) }
            .sortedByDescending { it.month }
    }.flowOn(Dispatchers.Default)

    /** Photos of [year], or of one [month] (1 to 12) of it. */
    fun taken(year: Int, month: Int = 0): Flow<List<FileEntity>> = library().map { files ->
        files.filter { yearOf(it.dateTaken) == year && (month == 0 || monthOf(it.dateTaken) == month) }
    }.flowOn(Dispatchers.Default)

    /** Photos taken on today's date in earlier years, newest first. */
    fun onThisDay(): Flow<List<FileEntity>> = library().map { files ->
        val today = LocalDate.now()
        files.filter { file ->
            val date = Instant.ofEpochMilli(file.dateTaken).atZone(ZoneId.systemDefault()).toLocalDate()
            date.year < today.year && date.monthValue == today.monthValue && date.dayOfMonth == today.dayOfMonth
        }
    }.flowOn(Dispatchers.Default)

    /** Totals for the Stats page. */
    fun stats(): Flow<LibraryStats> = combine(dao.observeCounts(), db.vault().observeCount(), dao.observeTallies(), library()) { rows, inVault, tallies, files ->
        val by = rows.associate { it.status to it.count }
        val tally = tallies.associate { it.name to it.value }
        LibraryStats(
            total = rows.sumOf { it.count },
            toSort = (by["UNREVIEWED"] ?: 0) + (by["SKIPPED"] ?: 0),
            kept = by["KEPT"] ?: 0,
            skipped = by["SKIPPED"] ?: 0,
            trashed = by["TRASHED"] ?: 0,
            waitingForVault = by["VAULTED"] ?: 0,
            inVault = inVault,
            deleted = tally[TALLY_DELETED] ?: 0,
            freedBytes = tally[TALLY_FREED] ?: 0,
            photos = files.count { !it.isVideo },
            videos = files.count { it.isVideo },
            albums = files.mapTo(HashSet()) { it.root to it.folder }.size,
            perYear = files.groupingBy { yearOf(it.dateTaken) }.eachCount().toList().sortedByDescending { it.first },
        )
    }.flowOn(Dispatchers.Default)

    /** Counts deleted files for Stats. */
    private suspend fun tallyDeleted(files: List<FileEntity>) {
        if (files.isEmpty()) return
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                dao.startTally(TALLY_DELETED)
                dao.startTally(TALLY_FREED)
                dao.addToTally(TALLY_DELETED, files.size.toLong())
                dao.addToTally(TALLY_FREED, files.sumOf { it.size })
            }
        }
    }

    private fun dateEntry(year: Int, month: Int, files: List<FileEntity>) =
        DateEntry(year, month, files.size, files.count { it.toSort }, files.sumOf { it.size })

    /** Kept and skipped photos come back to be sorted again; the Trash and Private aren't touched. */
    suspend fun resetReviewed() = dao.resetReviewed(System.currentTimeMillis())

    suspend fun setStatus(files: Collection<FileEntity>, status: PhotoStatus) {
        files.map { it.id }.chunked(CHUNK).forEach { dao.setStatus(it, status.name, System.currentTimeMillis()) }
    }

    suspend fun setFavorite(files: Collection<FileEntity>, favorite: Boolean) {
        files.map { it.id }.chunked(CHUNK).forEach { dao.setFavorite(it, favorite) }
    }

    /**
     * Sorts [files] into [album] (a folder path, or a name for a folder inside each file's picked
     * folder). They move once the user confirms.
     */
    suspend fun sortIntoAlbum(files: Collection<FileEntity>, album: String) {
        files.groupBy { albumPath(it, album) }.forEach { (target, group) ->
            group.map { it.id }.chunked(CHUNK).forEach { dao.setPendingMove(it, target) }
        }
    }

    suspend fun cancelMoves(files: Collection<FileEntity>) {
        files.map { it.id }.chunked(CHUNK).forEach { dao.setPendingMove(it, null) }
    }

    /**
     * Records [action] for every one of [files], as if each had been swiped: Recent lists them,
     * they count towards the daily goal, and [undoActions] with the returned ids puts them back.
     */
    suspend fun decideAll(files: Collection<FileEntity>, action: SetupAction): List<Long> {
        if (files.isEmpty()) return emptyList()
        val status = swipeOf(action).resultStatus.name
        val now = System.currentTimeMillis()
        return db.useWriterConnection { connection ->
            connection.immediateTransaction {
                val ids = files.map { file ->
                    dao.log(
                        ActionEntity(
                            fileId = file.id,
                            action = action.name,
                            previousStatus = file.status,
                            previousFavorite = file.favorite,
                            previousPendingMove = file.pendingMove,
                            at = now,
                        ),
                    )
                }
                files.map { it.id }.chunked(CHUNK).forEach { chunk ->
                    dao.setStatus(chunk, status, now)
                    if (action == SetupAction.FAVORITE) dao.setFavorite(chunk, true)
                }
                ids
            }
        }
    }

    /**
     * For each group, keeps the chosen photos and puts the others in Sortr's Trash. Returns the
     * decisions, for Undo, and how many went to the Trash.
     */
    suspend fun keepOne(choices: List<Pair<PhotoGroup, Set<Long>>>): Pair<List<Long>, Int> {
        val keep = choices.flatMap { (group, keepers) -> group.files.filter { it.id in keepers && it.status != PhotoStatus.KEPT.name } }
        val trash = choices.flatMap { (group, keepers) -> group.files.filter { it.id !in keepers } }
        return (decideAll(keep, SetupAction.KEEP) + decideAll(trash, SetupAction.TRASH)) to trash.size
    }

    /** Not copies after all: every photo is kept, and the groups go away. */
    suspend fun keepAll(groups: List<PhotoGroup>): List<Long> =
        decideAll(groups.flatMap { group -> group.files.filter { it.status != PhotoStatus.KEPT.name } }, SetupAction.KEEP)

    /**
     * Sends [files] to the Recycle Bin, after the user confirmed. Files on a drive without one
     * are returned, so the user can be asked about deleting them for good.
     */
    suspend fun emptyTrash(files: List<FileEntity>): EmptyResult = withContext(Dispatchers.IO) {
        var recycled = 0
        var failed = 0
        val gone = ArrayList<Long>()
        val noBin = ArrayList<FileEntity>()
        val binned = ArrayList<FileEntity>()
        for (file in files) {
            val source = File(file.path)
            when {
                !source.exists() -> gone += file.id
                RecycleBin.moveToTrash(source) -> {
                    gone += file.id
                    binned += file
                    recycled++
                }
                RecycleBin.isAvailable && source.exists() && !source.canWrite() -> failed++
                else -> noBin += file
            }
        }
        gone.chunked(CHUNK).forEach { dao.delete(it) }
        tallyDeleted(binned)
        EmptyResult(recycled, noBin, failed)
    }

    /** Deletes [files] for good, after the user confirmed. Returns how many couldn't be deleted. */
    suspend fun deleteForGood(files: List<FileEntity>): Int = withContext(Dispatchers.IO) {
        val (deleted, failed) = files.partition { RecycleBin.deleteForGood(File(it.path)) }
        deleted.map { it.id }.chunked(CHUNK).forEach { dao.delete(it) }
        tallyDeleted(deleted)
        failed.size
    }

    /** Moves the waiting files into their albums, after the user confirmed. */
    suspend fun applyMoves(files: List<FileEntity>): MoveResult = withContext(Dispatchers.IO) {
        val roots = dao.folders().map { it.path }
        var moved = 0
        var failed = 0
        for (file in files) {
            val targetDir = File(file.pendingMove ?: continue)
            when (moveFile(file, targetDir, roots, keepPending = false)) {
                true -> moved++
                false -> failed++
                null -> dao.setPendingMove(listOf(file.id), null)
            }
        }
        MoveResult(moved, failed)
    }

    /**
     * Renames an album's folder on disk, after the user typed the new name. Photos in folders
     * inside it go along, and so do photos waiting to move into it.
     */
    suspend fun renameAlbum(album: Album, newName: String): RenameResult = withContext(Dispatchers.IO) {
        val name = newName.trim()
        if (album.isPickedFolder || !MediaFiles.isValidAlbumName(name)) return@withContext RenameResult.BAD_NAME
        val source = File(album.path)
        val target = File(source.parentFile, name)
        if (target.name == source.name) return@withContext RenameResult.DONE
        // On Windows "trip" and "Trip" are the same folder: that rename is allowed.
        val sameFolder = target.exists() && runCatching { Files.isSameFile(source.toPath(), target.toPath()) }.getOrDefault(false)
        if (target.exists() && !sameFolder) return@withContext RenameResult.NAME_TAKEN
        runCatching { Files.move(source.toPath(), target.toPath()) }.getOrElse { return@withContext RenameResult.FAILED }

        val newFolder = Scanner.folderOf(File(album.root).toPath(), File(target, "x").toPath())
        val oldPath = source.absolutePath
        val newPath = target.absolutePath
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                dao.under(album.root, album.folder).forEach { file ->
                    val folder = newFolder + file.folder.removePrefix(album.folder)
                    dao.relocate(file.id, File(File(album.root, folder), file.name).absolutePath, album.root, folder, file.name)
                }
                dao.pendingNow().forEach { file ->
                    val waiting = file.pendingMove ?: return@forEach
                    if (waiting == oldPath || waiting.startsWith(oldPath + File.separator)) {
                        dao.setPendingMove(listOf(file.id), newPath + waiting.removePrefix(oldPath))
                    }
                }
            }
        }
        RenameResult.DONE
    }

    /**
     * Moves every photo of [sources] into [target] (a folder path, which may be new), after the
     * user confirmed. A source folder left with nothing at all in it is removed.
     */
    suspend fun mergeAlbums(sources: List<Album>, target: File): MoveResult = withContext(Dispatchers.IO) {
        val roots = dao.folders().map { it.path }
        var moved = 0
        var failed = 0
        for (album in sources) {
            if (File(album.path).absolutePath == target.absolutePath) continue
            dao.inFolder(album.root, album.folder).forEach { file ->
                when (moveFile(file, target, roots, keepPending = true)) {
                    true -> moved++
                    false -> failed++
                    null -> Unit
                }
            }
            if (!album.isPickedFolder) removeIfEmpty(File(album.path))
        }
        MoveResult(moved, failed)
    }

    /** How many files merging [sources] into [target] moves, Trash and Private included, for the confirmation. */
    suspend fun mergeCount(sources: List<Album>, target: File): Int =
        sources.filter { File(it.path).absolutePath != target.absolutePath }.sumOf { dao.inFolder(it.root, it.folder).size }

    /** Where organizing [album] by year would put its photos: one folder per year, next to it. */
    suspend fun yearFolders(album: Album): List<YearFolder> = withContext(Dispatchers.IO) {
        val parent = yearParent(album)
        dao.inFolder(album.root, album.folder)
            .groupBy { yearOf(it.dateTaken) }
            .toSortedMap()
            .map { (year, files) -> YearFolder(year, File(parent, "${album.name} $year"), files.size) }
    }

    /**
     * Moves every photo of [album] into one folder per year ("Trip 2023", "Trip 2024", ...), next
     * to the album, after the user confirmed. The album's folder goes if nothing is left in it.
     */
    suspend fun organizeByYear(album: Album): MoveResult = withContext(Dispatchers.IO) {
        val roots = dao.folders().map { it.path }
        val parent = yearParent(album)
        var moved = 0
        var failed = 0
        dao.inFolder(album.root, album.folder).forEach { file ->
            val target = File(parent, "${album.name} ${yearOf(file.dateTaken)}")
            when (moveFile(file, target, roots, keepPending = true)) {
                true -> moved++
                false -> failed++
                null -> Unit
            }
        }
        if (!album.isPickedFolder) removeIfEmpty(File(album.path))
        MoveResult(moved, failed)
    }

    /** Year folders go next to the album, or inside the picked folder when the album is that folder. */
    private fun yearParent(album: Album): File = if (album.isPickedFolder) File(album.root) else File(album.path).parentFile

    /**
     * Moves one file into [targetDir] and updates its row: true when moved, false when it
     * couldn't be, null when it was already there.
     */
    private suspend fun moveFile(file: FileEntity, targetDir: File, roots: List<String>, keepPending: Boolean): Boolean? {
        val source = File(file.path)
        if (source.parentFile?.absolutePath == targetDir.absolutePath) return null
        val target = runCatching {
            Files.createDirectories(targetDir.toPath())
            val destination = freeName(targetDir, file.name)
            Files.move(source.toPath(), destination.toPath())
            destination
        }.getOrNull() ?: return false
        val root = roots.filter { targetDir.absoluteFile.startsWith(File(it)) }.maxByOrNull { it.length }
        when {
            root == null -> dao.delete(listOf(file.id))
            keepPending -> dao.relocate(file.id, target.absolutePath, root, Scanner.folderOf(File(root).toPath(), target.toPath()), target.name)
            else -> dao.moved(file.id, target.absolutePath, root, Scanner.folderOf(File(root).toPath(), target.toPath()), target.name)
        }
        return true
    }

    /**
     * Moves [files] into [target] (made if needed), after the user confirmed. A folder outside
     * Sortr's folders is added to them, so the photos stay in Sortr with their decisions.
     */
    suspend fun moveTo(files: Collection<FileEntity>, target: File): MoveResult = withContext(Dispatchers.IO) {
        val roots = rootsWith(target.absoluteFile)
        var moved = 0
        var failed = 0
        val emptied = HashSet<File>()
        for (file in files) {
            when (moveFile(file, target.absoluteFile, roots, keepPending = true)) {
                true -> {
                    moved++
                    File(file.path).parentFile?.let { emptied += it }
                }
                false -> failed++
                null -> Unit
            }
        }
        emptied.filter { dir -> roots.none { File(it).absoluteFile == dir.absoluteFile } }.forEach(::removeIfEmpty)
        MoveResult(moved, failed)
    }

    /** Sortr's folders, with [folder] added to them when it's outside all of them and holds none. */
    private suspend fun rootsWith(folder: File): List<String> {
        val roots = dao.folders().map { it.path }
        if (roots.any { folder.startsWith(File(it)) || File(it).startsWith(folder) }) return roots
        addFolder(folder)
        return roots + folder.absolutePath
    }

    /** Where arranging by date puts a photo taken at [millis]: "2024" or "2024\03 March" inside [base]. */
    fun dateFolderOf(base: File, millis: Long, layout: DateLayout): File {
        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        val year = File(base, date.year.toString())
        if (layout == DateLayout.YEAR) return year
        val month = date.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
        return File(year, String.format(Locale.ROOT, "%02d", date.monthValue) + " " + month)
    }

    /**
     * What arranging by date would move: photos and videos from a camera that aren't in their
     * date's folder yet. Files in [leaveOut] folders (where the Organize page put screenshots and
     * the like) stay where they are.
     */
    suspend fun datePlan(base: File, layout: DateLayout, leaveOut: List<File>): Pair<List<FileEntity>, List<DateFolder>> =
        withContext(Dispatchers.Default) {
            val moving = dao.all().filter { file ->
                file.status != PhotoStatus.TRASHED.name && file.status != PhotoStatus.VAULTED.name &&
                    file.camera == MediaFiles.ORIGIN_CAMERA &&
                    leaveOut.none { File(file.path).startsWith(it) } &&
                    File(file.path).parentFile?.absoluteFile != dateFolderOf(base, file.dateTaken, layout).absoluteFile
            }
            val folders = moving.groupBy { dateFolderOf(base, it.dateTaken, layout) }
                .map { (folder, list) -> DateFolder(folder, yearOf(list.first().dateTaken), list.size) }
                .sortedBy { it.folder.path }
            moving to folders
        }

    /** Moves each of [files] into its date's folder inside [base], after the user confirmed. */
    suspend fun arrangeByDate(files: List<FileEntity>, base: File, layout: DateLayout): MoveResult = withContext(Dispatchers.IO) {
        val roots = rootsWith(base.absoluteFile)
        var moved = 0
        var failed = 0
        val emptied = HashSet<File>()
        for (file in files) {
            when (moveFile(file, dateFolderOf(base.absoluteFile, file.dateTaken, layout), roots, keepPending = true)) {
                true -> {
                    moved++
                    File(file.path).parentFile?.let { emptied += it }
                }
                false -> failed++
                null -> Unit
            }
        }
        emptied.filter { dir -> roots.none { File(it).absoluteFile == dir.absoluteFile } }.forEach(::removeIfEmpty)
        MoveResult(moved, failed)
    }

    /**
     * Photos whose date on disk is off from when they were taken (by the photo's EXIF, or the
     * date in its name) by more than a minute: Windows and phones list those in the wrong place.
     */
    suspend fun wrongDates(): List<FileEntity> = withContext(Dispatchers.Default) {
        dao.all().filter { file ->
            file.status != PhotoStatus.TRASHED.name && file.status != PhotoStatus.VAULTED.name && file.analysed &&
                abs(file.modified - file.dateTaken) > DATE_SLACK_MS
        }
    }

    /** Sets each file's dates on disk to when it was taken, after the user confirmed. Returns how many couldn't be. */
    suspend fun fixDates(files: List<FileEntity>): Int = withContext(Dispatchers.IO) {
        var failed = 0
        for (file in files) {
            val time = FileTime.fromMillis(file.dateTaken)
            val done = runCatching {
                Files.getFileAttributeView(File(file.path).toPath(), BasicFileAttributeView::class.java).setTimes(time, null, time)
            }.isSuccess
            if (done) {
                // What Windows stores may be rounded: the scan must see the file as unchanged.
                dao.setModified(file.id, File(file.path).lastModified())
            } else {
                failed++
            }
        }
        failed
    }

    /**
     * Moves an album's folder, with everything in it, into [destination], after the user
     * confirmed. A folder outside Sortr's folders becomes one of them. Returns null when it
     * moved, or why it couldn't.
     */
    suspend fun moveAlbum(album: Album, destination: File): Pair<FolderMoveProblem?, MoveResult> = withContext(Dispatchers.IO) {
        val none = MoveResult(0, 0)
        if (album.isPickedFolder) return@withContext FolderMoveProblem.PICKED_FOLDER to none
        val source = File(album.path).absoluteFile
        val into = destination.absoluteFile
        if (into.startsWith(source)) return@withContext FolderMoveProblem.INTO_ITSELF to none
        if (source.parentFile == into) return@withContext FolderMoveProblem.ALREADY_THERE to none
        val target = freeName(into, source.name)
        val rows = dao.under(album.root, album.folder)
        Files.createDirectories(into.toPath())
        // The same drive: one rename. Another drive: file by file, then the empty folders go.
        val whole = runCatching { Files.move(source.toPath(), target.toPath()) }.isSuccess
        var failed = 0
        if (!whole) {
            source.walkTopDown().filter { it.isFile }.forEach { file ->
                val to = File(target, file.relativeTo(source).path)
                val ok = runCatching {
                    Files.createDirectories(to.parentFile.toPath())
                    Files.move(file.toPath(), to.toPath())
                }.isSuccess
                if (!ok) failed++
            }
            source.walkBottomUp().filter { it.isDirectory }.forEach(::removeIfEmpty)
        }
        val inLibrary = dao.folders().map { it.path }.filter { target.startsWith(File(it)) }.maxByOrNull { it.length }
        val root = inLibrary ?: target.absolutePath.also { rootsWith(target) }
        var moved = 0
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                rows.forEach { file ->
                    val now = File(File(target, file.folder.removePrefix(album.folder)), file.name)
                    if (now.exists() && !File(file.path).exists()) {
                        dao.relocate(file.id, now.absolutePath, root, Scanner.folderOf(File(root).toPath(), now.toPath()), file.name)
                        moved++
                    }
                }
                dao.pendingNow().forEach { file ->
                    val waiting = file.pendingMove ?: return@forEach
                    if (waiting == source.absolutePath || waiting.startsWith(source.absolutePath + File.separator)) {
                        dao.setPendingMove(listOf(file.id), target.absolutePath + waiting.removePrefix(source.absolutePath))
                    }
                }
            }
        }
        null to MoveResult(moved, failed)
    }

    /** Removes a folder only when nothing at all is left in it, not even a hidden file. */
    private fun removeIfEmpty(dir: File) {
        if (dir.isDirectory && dir.list()?.isEmpty() == true) runCatching { Files.delete(dir.toPath()) }
    }

    /** All files, for the progress file. */
    suspend fun allFiles(): List<FileEntity> = dao.all()

    suspend fun applyImported(updates: Map<PhotoStatus, List<Long>>) {
        val now = System.currentTimeMillis()
        updates.forEach { (status, ids) -> ids.chunked(CHUNK).forEach { dao.setStatus(it, status.name, now) } }
    }

    /**
     * What Quick clean suggests deleting, best first: copies of photos being kept, the blurriest
     * photos, weaker shots of similar photos, old screenshots, old WhatsApp media and the biggest
     * videos. Only photos still to sort.
     */
    suspend fun quickClean(): List<Long> = withContext(Dispatchers.Default) {
        val toSort = setOf(PhotoStatus.UNREVIEWED.name, PhotoStatus.SKIPPED.name)
        val candidates = ArrayList<CleanCandidate>()
        val exact = dao.exactCopiesNow()
        exact.groupBy { it.contentHash }.values.filter { it.size > 1 }.forEach { group ->
            val keeper = ExactCopies.pickKeeper(group.map { it.toPhoto() })
            group.filter { it.id != keeper && it.status in toSort }
                .forEach { candidates += CleanCandidate(it.id, CleanReason.EXACT_COPY, it.size) }
        }
        dao.blurryNow(BlurMeter.BLURRY_THRESHOLD, BlurMeter.PLAIN_DETAIL, QuickClean.BLURRIEST)
            .filter { it.status in toSort }
            .forEach { candidates += CleanCandidate(it.id, CleanReason.BLURRY, it.size, it.blurScore) }
        val hashed = dao.hashedNow()
        val byId = hashed.associateBy { it.id }
        SimilarPhotos.groups(hashed.map { SimilarCandidate(it.id, it.dHash ?: 0, null, it.dateTaken) }).forEach { ids ->
            val group = ids.mapNotNull(byId::get)
            val best = DuplicateFinder.pickBest(group.map(::candidate))
            group.filter { it.id != best && it.status in toSort }
                .forEach { candidates += CleanCandidate(it.id, CleanReason.SIMILAR, it.size) }
        }
        // Old screenshots and old WhatsApp media, as on the phone.
        val now = System.currentTimeMillis()
        val fromApps = Sources.group(dao.toSort(null, null), listOf(MediaSource.SCREENSHOTS, MediaSource.WHATSAPP))
        fromApps.getValue(MediaSource.SCREENSHOTS).filter { it.dateTaken < now - QuickClean.OLD_SCREENSHOT_DAYS * DAY }
            .forEach { candidates += CleanCandidate(it.id, CleanReason.OLD_SCREENSHOT, it.size) }
        fromApps.getValue(MediaSource.WHATSAPP).filter { it.dateTaken < now - QuickClean.OLD_WHATSAPP_DAYS * DAY }
            .forEach { candidates += CleanCandidate(it.id, CleanReason.OLD_WHATSAPP, it.size) }
        dao.biggestVideosNow(QuickClean.BIG_VIDEOS)
            .filter { it.status in toSort }
            .forEach { candidates += CleanCandidate(it.id, CleanReason.BIG_VIDEO, it.size) }
        QuickClean.rank(candidates).map { it.photoId }
    }

    private fun albumPath(file: FileEntity, album: String): String =
        File(album).takeIf { it.isAbsolute }?.absolutePath ?: File(file.root, album).absolutePath

    private fun candidate(file: FileEntity) = DuplicateCandidate(
        id = file.id,
        pixels = file.width.toLong() * file.height,
        sharpness = file.blurScore,
        sizeBytes = file.size,
        dateTaken = file.dateTaken,
        exposure = file.exposure,
    )

    companion object {
        private const val CHUNK = 500

        /** The year a photo was taken, on this PC's calendar. */
        fun yearOf(millis: Long): Int =
            Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).year

        /** The month (1 to 12) a photo was taken, on this PC's calendar. */
        fun monthOf(millis: Long): Int =
            Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).monthValue

        /** Swipe decisions that Recent lists. */
        fun swipeOf(action: SetupAction): SwipeAction = when (action) {
            SetupAction.TRASH -> SwipeAction.DELETE
            SetupAction.VAULT -> SwipeAction.PRIVATE
            SetupAction.SKIP -> SwipeAction.SKIP
            SetupAction.KEEP, SetupAction.FAVORITE, SetupAction.MOVE, SetupAction.ASK -> SwipeAction.KEEP
        }

        const val RECENT_DAYS = 30
        private const val DAY = 24 * 60 * 60 * 1000L
        private const val TALLY_DELETED = "deleted"
        private const val TALLY_FREED = "freed"
        private const val DATE_SLACK_MS = 60_000L

        /** [name], or "name (2).jpg" and so on if a file with that name is already there. */
        fun freeName(dir: File, name: String): File {
            var candidate = File(dir, name)
            val base = name.substringBeforeLast('.', name)
            val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
            var n = 2
            while (candidate.exists()) candidate = File(dir, "$base ($n)$ext").also { n++ }
            return candidate
        }
    }
}

fun FileEntity.toPhoto() = Photo(
    id = id,
    uri = path,
    displayName = name,
    mimeType = if (isVideo) "video/*" else "image/${MediaFiles.extension(name)}",
    dateTaken = dateTaken,
    sizeBytes = size,
    width = width,
    height = height,
    bucketName = folder.trimEnd('/').substringAfterLast('/').ifEmpty { File(root).name },
    relativePath = folder,
    status = PhotoStatus.valueOf(status),
    mediaType = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
    blurScore = blurScore,
    isFavorite = favorite,
)
