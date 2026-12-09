package com.sortr.desktop.data

import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SetupAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Paths
import java.time.LocalDate
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A real database and real files in a temporary folder: scanning, deciding, undo, moves and the Trash. */
class LibraryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: DesktopDatabase
    private lateinit var library: Library
    private lateinit var scanner: Scanner
    private lateinit var root: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun setUp() {
        // No desktop here, so there's no Recycle Bin: the "ask before deleting for good" path.
        System.setProperty("java.awt.headless", "true")
        root = temp.newFolder("photos")
        val camera = File(root, "Camera").apply { mkdirs() }
        photo(File(camera, "a.jpg"), Color.RED)
        photo(File(camera, "b.png"), Color.BLUE)
        File(camera, "a.jpg").copyTo(File(root, "a copy.jpg"))
        File(root, "notes.txt").writeText("not a photo")
        File(root, ".hidden").mkdirs()
        photo(File(root, ".hidden/secret.jpg"), Color.GREEN)
        db = DesktopDatabase.open(File(temp.root, "sortr.db"))
        library = Library(db)
        scanner = Scanner(db, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun photo(file: File, color: Color) {
        val image = BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            this.color = color
            fillRect(0, 0, 64, 48)
            this.color = Color.WHITE
            fillOval(10, 10, 20, 20)
            dispose()
        }
        ImageIO.write(image, file.extension.replace("jpg", "jpeg"), file)
    }

    private suspend fun scan(count: Int = 3) {
        library.addFolder(root)
        scanner.start()
        withTimeout(20_000) {
            while (true) {
                delay(50)
                val files = library.allFiles()
                if (files.size == count && files.all { it.analysed } && files.filter { it.size == files[0].size }.all { it.contentHash != null }) break
            }
        }
        // Let the scan finish its last step.
        withTimeout(20_000) { while (scanner.state.value != ScanState.Idle) delay(50) }
    }

    @Test
    fun scanningFindsPhotosButNotHiddenFoldersOrOtherFiles() = runBlocking {
        scan()
        val files = library.allFiles().sortedBy { it.name }
        assertEquals(listOf("a copy.jpg", "a.jpg", "b.png"), files.map { it.name })
        assertEquals(listOf("", "Camera/", "Camera/"), files.map { it.folder })
        assertTrue(files.all { it.width == 64 && it.height == 48 && it.dHash != null })
        assertEquals(1, library.exactGroups().first().size)
        assertEquals(3, library.toSort(Selection.Everything).size)
        assertEquals(2, library.toSort(Selection.Album(root.absolutePath, "Camera/")).size)
    }

    @Test
    fun aDecisionCanBeUndone() = runBlocking {
        scan()
        val photo = library.toSort(Selection.Everything).first()
        val decision = library.decide(photo, SetupAction.FAVORITE, null)
        val decided = assertNotNull(library.file(photo.id))
        assertEquals(PhotoStatus.KEPT.name, decided.status)
        assertTrue(decided.favorite)
        library.undo(decision)
        val undone = assertNotNull(library.file(photo.id))
        assertEquals(PhotoStatus.UNREVIEWED.name, undone.status)
        assertFalse(undone.favorite)
    }

    @Test
    fun movesWaitForConfirmationThenGoIntoTheAlbumFolder() = runBlocking {
        scan()
        val photo = library.toSort(Selection.Everything).first { it.displayName == "b.png" }
        library.decide(photo, SetupAction.MOVE, "Best")
        val waiting = library.pendingMoves().first()
        assertEquals(listOf(File(root, "Best").absolutePath), waiting.map { it.pendingMove })
        // Nothing has moved yet.
        assertTrue(File(root, "Camera/b.png").exists())

        // A file with the same name is already there: the moved one gets a new name.
        File(root, "Best").mkdirs()
        File(root, "Best/b.png").writeText("someone else's file")
        assertEquals(MoveResult(moved = 1, failed = 0), library.applyMoves(waiting))
        assertFalse(File(root, "Camera/b.png").exists())
        val moved = assertNotNull(library.file(photo.id))
        assertEquals(File(root, "Best/b (2).png").absolutePath, moved.path)
        assertEquals("Best/", moved.folder)
        assertNull(moved.pendingMove)
        assertTrue(library.pendingMoves().first().isEmpty())
    }

    @Test
    fun emptyingTheTrashWithoutARecycleBinDeletesNothingUntilAskedAgain() = runBlocking {
        scan()
        val copy = library.allFiles().first { it.name == "a copy.jpg" }
        library.setStatus(listOf(copy), PhotoStatus.TRASHED)
        val trash = library.trash().first()
        val result = library.emptyTrash(trash)
        assertEquals(0, result.recycled)
        assertEquals(listOf(copy.id), result.noRecycleBin.map { it.id })
        assertTrue(File(copy.path).exists())
        assertEquals(PhotoStatus.TRASHED.name, library.file(copy.id)?.status)

        assertEquals(0, library.deleteForGood(result.noRecycleBin))
        assertFalse(File(copy.path).exists())
        assertNull(library.file(copy.id))
    }

    @Test
    fun keepingTheBestOfEveryGroupTrashesTheOthersAndCanBeUndone() = runBlocking {
        scan()
        val group = library.exactGroups().first().single()
        val other = group.files.first { it.id != group.bestId }
        // The user picks the other copy to keep.
        val (actions, trashed) = library.keepOne(listOf(group to setOf(other.id)))
        assertEquals(1, trashed)
        assertEquals(PhotoStatus.KEPT.name, library.file(other.id)?.status)
        assertEquals(PhotoStatus.TRASHED.name, library.file(group.bestId)?.status)
        assertTrue(library.exactGroups().first().isEmpty())
        // Both decisions show in Recent and count towards today's goal.
        assertEquals(2, library.recent().first().size)
        assertEquals(2, library.sortedPerDay().first()[LocalDate.now()])

        library.undoActions(actions)
        assertTrue(group.files.all { library.file(it.id)?.status == PhotoStatus.UNREVIEWED.name })
        assertEquals(1, library.exactGroups().first().size)
    }

    @Test
    fun keepingAllCopiesHidesTheGroup() = runBlocking {
        scan()
        val group = library.exactGroups().first().single()
        library.keepAll(listOf(group))
        assertTrue(library.exactGroups().first().isEmpty())
        assertTrue(group.files.all { library.file(it.id)?.status == PhotoStatus.KEPT.name })
    }

    @Test
    fun resettingReviewedPhotosLeavesTheTrashAlone() = runBlocking {
        scan()
        val (a, b, c) = library.allFiles().sortedBy { it.name }
        library.decideAll(listOf(a), SetupAction.KEEP)
        library.decideAll(listOf(b), SetupAction.SKIP)
        library.decideAll(listOf(c), SetupAction.TRASH)
        library.resetReviewed()
        assertEquals(PhotoStatus.UNREVIEWED.name, library.file(a.id)?.status)
        assertEquals(PhotoStatus.UNREVIEWED.name, library.file(b.id)?.status)
        assertEquals(PhotoStatus.TRASHED.name, library.file(c.id)?.status)
        // Skips don't count towards the goal.
        assertEquals(2, library.sortedPerDay().first()[LocalDate.now()])
    }

    @Test
    fun quickCleanSuggestsTheExtraCopy() = runBlocking {
        scan()
        val suggested = library.quickClean().mapNotNull { library.file(it)?.name }
        assertEquals(1, suggested.count { it == "a.jpg" || it == "a copy.jpg" })
    }

    @Test
    fun removingAFolderForgetsItsFilesButLeavesThemOnDisk() = runBlocking {
        scan()
        library.removeFolder(root.absolutePath)
        assertTrue(library.allFiles().isEmpty())
        assertTrue(File(root, "Camera/a.jpg").exists())
    }

    @Test
    fun renamingAnAlbumRenamesItsFolderAndKeepsDecisions() = runBlocking {
        scan()
        val camera = library.albums().first().first { it.folder == "Camera/" }
        val a = library.allFiles().first { it.name == "a.jpg" }
        library.setStatus(listOf(a), PhotoStatus.KEPT)
        // A photo waiting to move into the album follows the new name.
        val copy = library.allFiles().first { it.name == "a copy.jpg" }
        library.sortIntoAlbum(listOf(copy), camera.path)

        assertEquals(RenameResult.BAD_NAME, library.renameAlbum(camera, "bad:name"))
        File(root, "Taken").mkdirs()
        assertEquals(RenameResult.NAME_TAKEN, library.renameAlbum(camera, "Taken"))
        assertEquals(RenameResult.DONE, library.renameAlbum(camera, "Holiday"))

        assertFalse(File(root, "Camera").exists())
        val renamed = assertNotNull(library.file(a.id))
        assertEquals(File(root, "Holiday/a.jpg").absolutePath, renamed.path)
        assertEquals("Holiday/", renamed.folder)
        assertEquals(PhotoStatus.KEPT.name, renamed.status)
        assertTrue(File(renamed.path).exists())
        assertEquals(File(root, "Holiday").absolutePath, library.file(copy.id)?.pendingMove)
        // The picked folder itself can't be renamed.
        val top = library.albums().first().first { it.isPickedFolder }
        assertEquals(RenameResult.BAD_NAME, library.renameAlbum(top, "Other"))
    }

    @Test
    fun mergingAlbumsMovesEverythingIntoOneFolder() = runBlocking {
        scan()
        val albums = library.albums().first()
        val camera = albums.first { it.folder == "Camera/" }
        val top = albums.first { it.isPickedFolder }
        val target = File(root, "All")
        assertEquals(MoveResult(moved = 3, failed = 0), library.mergeAlbums(listOf(camera, top), target))
        assertFalse(File(root, "Camera").exists())
        assertTrue(File(root, "notes.txt").exists())
        assertEquals(setOf("All/"), library.allFiles().map { it.folder }.toSet())
        assertTrue(library.allFiles().all { File(it.path).exists() })
        assertEquals(listOf("All"), library.albums().first().map { it.name })
    }

    @Test
    fun organizingByYearMakesOneFolderPerYearNextToTheAlbum() = runBlocking {
        scan()
        val camera = library.albums().first().first { it.folder == "Camera/" }
        val year = Library.yearOf(library.allFiles().first { it.name == "a.jpg" }.dateTaken)
        val planned = library.yearFolders(camera)
        assertEquals(listOf(File(root, "Camera $year").absolutePath), planned.map { it.folder.absolutePath })
        assertEquals(2, planned.single().count)

        assertEquals(MoveResult(moved = 2, failed = 0), library.organizeByYear(camera))
        assertFalse(File(root, "Camera").exists())
        assertTrue(File(root, "Camera $year/a.jpg").exists())
        assertTrue(File(root, "Camera $year/b.png").exists())
        assertEquals(setOf("", "Camera $year/"), library.allFiles().map { it.folder }.toSet())
    }

    @Test
    fun photosAndVideosCanBeSortedApart() = runBlocking {
        scan()
        assertEquals(3, library.toSort(Selection.Everything, SortMedia.PHOTOS).size)
        assertTrue(library.toSort(Selection.Everything, SortMedia.VIDEOS).isEmpty())
        assertEquals(3, library.toSort(Selection.Everything, SortMedia.ALL, SortOrder.RANDOM).size)
    }

    @Test
    fun arrangingByDateMovesCameraFilesIntoTheirDatesFolder() = runBlocking {
        scan()
        val a = library.allFiles().first { it.name == "a.jpg" }
        val b = library.allFiles().first { it.name == "b.png" }
        db.files().setOrigin(a.id, MediaFiles.ORIGIN_CAMERA)
        db.files().setOrigin(b.id, MediaFiles.ORIGIN_CAMERA)
        val base = File(root, "By date")
        // Folders chosen for other things are left alone.
        assertTrue(library.datePlan(base, DateLayout.YEAR_MONTH, leaveOut = listOf(File(root, "Camera"))).first.isEmpty())

        val (moving, folders) = library.datePlan(base, DateLayout.YEAR_MONTH, leaveOut = emptyList())
        assertEquals(setOf(a.id, b.id), moving.map { it.id }.toSet())
        assertEquals(2, folders.sumOf { it.count })
        assertEquals(MoveResult(moved = 2, failed = 0), library.arrangeByDate(moving, base, DateLayout.YEAR_MONTH))
        val movedA = assertNotNull(library.file(a.id))
        assertEquals(File(library.dateFolderOf(base, a.dateTaken, DateLayout.YEAR_MONTH), "a.jpg").absolutePath, movedA.path)
        assertTrue(File(movedA.path).exists())
        // The emptied folder is gone, the copy (not from a camera) stays, and nothing is left to do.
        assertFalse(File(root, "Camera").exists())
        assertTrue(File(root, "a copy.jpg").exists())
        assertTrue(library.datePlan(base, DateLayout.YEAR_MONTH, emptyList()).first.isEmpty())
        assertEquals(File(base, Library.yearOf(a.dateTaken).toString()), library.dateFolderOf(base, a.dateTaken, DateLayout.YEAR))
    }

    @Test
    fun fixingDatesSetsTheFileDateToWhenThePhotoWasTaken() = runBlocking {
        photo(File(root, "IMG_20200101_120000.jpg"), Color.YELLOW)
        scan(count = 4)
        val dated = library.allFiles().first { it.name == "IMG_20200101_120000.jpg" }
        val wrong = library.wrongDates()
        assertEquals(listOf(dated.id), wrong.map { it.id })
        assertEquals(0, library.fixDates(wrong))
        assertEquals(dated.dateTaken, File(dated.path).lastModified())
        assertTrue(library.wrongDates().isEmpty())
    }

    @Test
    fun movingFilesToAFolderOutsideTheLibraryAddsThatFolder() = runBlocking {
        scan()
        val copy = library.allFiles().first { it.name == "a copy.jpg" }
        library.setStatus(listOf(copy), PhotoStatus.KEPT)
        val shots = File(temp.root, "Shots")
        assertEquals(MoveResult(moved = 1, failed = 0), library.moveTo(listOf(copy), shots))
        val moved = assertNotNull(library.file(copy.id))
        assertEquals(File(shots, "a copy.jpg").absolutePath, moved.path)
        assertEquals(shots.absolutePath, moved.root)
        assertEquals(PhotoStatus.KEPT.name, moved.status)
        assertTrue(File(moved.path).exists())
        // The picked folder itself is never removed, even when emptied.
        assertTrue(root.exists())
    }

    @Test
    fun movingAFolderTakesEverythingInItAndKeepsDecisions() = runBlocking {
        scan()
        val albums = library.albums().first()
        val camera = albums.first { it.folder == "Camera/" }
        val top = albums.first { it.isPickedFolder }
        val a = library.allFiles().first { it.name == "a.jpg" }
        library.setStatus(listOf(a), PhotoStatus.KEPT)
        assertEquals(FolderMoveProblem.PICKED_FOLDER, library.moveAlbum(top, temp.root).first)
        assertEquals(FolderMoveProblem.INTO_ITSELF, library.moveAlbum(camera, File(root, "Camera/Inner")).first)
        assertEquals(FolderMoveProblem.ALREADY_THERE, library.moveAlbum(camera, root).first)

        val elsewhere = temp.newFolder("elsewhere")
        val (problem, result) = library.moveAlbum(camera, elsewhere)
        assertNull(problem)
        assertEquals(MoveResult(moved = 2, failed = 0), result)
        assertFalse(File(root, "Camera").exists())
        val moved = assertNotNull(library.file(a.id))
        assertEquals(File(elsewhere, "Camera/a.jpg").absolutePath, moved.path)
        assertEquals(PhotoStatus.KEPT.name, moved.status)
        assertTrue(File(moved.path).exists())
        // The folder's new place is one of Sortr's folders now.
        assertEquals(File(elsewhere, "Camera").absolutePath, moved.root)
        assertEquals("", moved.folder)
    }

    @Test
    fun freeNameAndFolderOf() {
        val dir = temp.newFolder("names")
        assertEquals("x.jpg", Library.freeName(dir, "x.jpg").name)
        File(dir, "x.jpg").writeText("1")
        File(dir, "x (2).jpg").writeText("2")
        assertEquals("x (3).jpg", Library.freeName(dir, "x.jpg").name)
        assertEquals("noext (2)", Library.freeName(dir.also { File(it, "noext").writeText("") }, "noext").name)
        val r = Paths.get("/p")
        assertEquals("", Scanner.folderOf(r, Paths.get("/p/a.jpg")))
        assertEquals("A/B/", Scanner.folderOf(r, Paths.get("/p/A/B/a.jpg")))
    }
}
