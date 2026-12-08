package com.sortr.desktop.data

import com.sortr.domain.model.MediaSource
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
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** From apps, WhatsApp's parts, screenshots, dates, Recent and Stats on a copy of a phone's folders. */
class BrowseTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: DesktopDatabase
    private lateinit var library: Library
    private lateinit var scanner: Scanner
    private lateinit var root: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val layout = listOf(
        "DCIM/Camera/IMG_1.jpg",
        "Pictures/Screenshots/Screenshot_1.png",
        "Download/Screenshot_2.png",
        "Download/flyer.jpg",
        "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-1.jpg",
        "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/IMG-2.jpg",
        "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Private/IMG-3.jpg",
        "Pictures/Telegram/t.jpg",
    )

    @Before
    fun setUp() {
        System.setProperty("java.awt.headless", "true")
        root = temp.newFolder("Phone")
        layout.forEachIndexed { index, path ->
            val file = File(root, path).apply { parentFile.mkdirs() }
            val image = BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply {
                color = Color(index * 30, 255 - index * 30, 90)
                fillRect(0, 0, 40, 30)
                color = Color.WHITE
                fillRect(index * 4, 4, 6, 6)
                dispose()
            }
            ImageIO.write(image, file.extension.replace("jpg", "jpeg"), file)
        }
        db = DesktopDatabase.open(File(temp.root, "sortr.db"))
        library = Library(db)
        scanner = Scanner(db, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private suspend fun scan() {
        library.addFolder(root)
        scanner.start()
        withTimeout(30_000) {
            while (library.allFiles().size < layout.size || scanner.state.value != ScanState.Idle) delay(50)
        }
    }

    private suspend fun names(source: MediaSource) = library.fromSource(source).first().map { it.name }.sorted()

    @Test
    fun appsAreFoundByFolderWhereverTheCopySits() = runBlocking {
        scan()
        val apps = library.sources().first().associate { it.source to it.count }
        assertEquals(1, apps[MediaSource.CAMERA])
        assertEquals(2, apps[MediaSource.SCREENSHOTS])
        assertEquals(3, apps[MediaSource.WHATSAPP])
        assertEquals(1, apps[MediaSource.TELEGRAM])
        assertEquals(2, apps[MediaSource.DOWNLOADS])
        assertEquals(null, apps[MediaSource.TIKTOK])
        // A screenshot saved in Downloads counts, by its name.
        assertEquals(listOf("Screenshot_1.png", "Screenshot_2.png"), names(MediaSource.SCREENSHOTS))
        assertEquals(listOf("IMG-1.jpg", "IMG-2.jpg", "IMG-3.jpg"), names(MediaSource.WHATSAPP_PHOTOS))
        assertEquals(listOf("IMG-2.jpg"), names(MediaSource.WHATSAPP_SENT))
        assertEquals(listOf("IMG-3.jpg"), names(MediaSource.WHATSAPP_PRIVATE))
        assertEquals(emptyList(), names(MediaSource.WHATSAPP_VIDEOS))
        // Picking the DCIM folder itself still finds the camera, by the folder's own name.
        assertTrue(Sources.paths(File(root, "DCIM").absolutePath, "Camera/").contains("DCIM/Camera/"))
    }

    @Test
    fun recentListsDecisionsThatStillHoldAndUndoesThem() = runBlocking {
        scan()
        val photos = library.toSort(Selection.Everything).take(3)
        library.decide(photos[0], SetupAction.TRASH, null)
        library.decide(photos[1], SetupAction.KEEP, null)
        library.decide(photos[2], SetupAction.SKIP, null)
        val recent = library.recent().first()
        assertEquals(setOf(PhotoStatus.TRASHED, PhotoStatus.KEPT, PhotoStatus.SKIPPED), recent.map { it.decision }.toSet())

        // Changed since (restored from the Trash by hand): no longer listed.
        library.setStatus(listOf(library.file(photos[0].id)!!), PhotoStatus.UNREVIEWED)
        assertEquals(2, library.recent().first().size)

        library.undoActions(library.recent().first().map { it.actionId })
        assertTrue(library.recent().first().isEmpty())
        assertEquals(PhotoStatus.UNREVIEWED.name, library.file(photos[1].id)!!.status)
        // Pruning a session keeps the last 30 days.
        library.decide(photos[1], SetupAction.KEEP, null)
        library.pruneUndo()
        assertEquals(1, library.recent().first().size)
    }

    @Test
    fun statsCountDecisionsYearsAndDeletedFiles() = runBlocking {
        scan()
        val photos = library.toSort(Selection.Everything)
        library.decide(photos[0], SetupAction.KEEP, null)
        library.decide(photos[1], SetupAction.TRASH, null)
        val trashed = listOf(library.file(photos[1].id)!!)
        var stats = library.stats().first()
        assertEquals(layout.size, stats.total)
        assertEquals(1, stats.kept)
        assertEquals(1, stats.trashed)
        assertEquals(layout.size - 1, stats.perYear.sumOf { it.second })
        assertEquals(layout.size - 2, stats.toSort)

        assertEquals(0, library.deleteForGood(trashed))
        stats = library.stats().first()
        assertEquals(1L, stats.deleted)
        assertEquals(trashed[0].size, stats.freedBytes)
        assertEquals(1, library.years().first().size)
        val year = library.years().first().single().year
        assertEquals(layout.size - 1, library.taken(year).first().size)
    }
}
