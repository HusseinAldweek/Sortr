package com.sortr.desktop.data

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
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Scanning a folder for faces with the real models, grouping them, and the edits on top. */
class PeopleTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: DesktopDatabase
    private lateinit var library: Library
    private lateinit var scanner: Scanner
    private lateinit var settings: Settings
    private lateinit var people: People
    private lateinit var root: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun setUp() {
        System.setProperty("java.awt.headless", "true")
        root = temp.newFolder("photos")
        // Twice the size, so the face is big enough (over 112 px) to start a person.
        val small = ImageIO.read(javaClass.getResource("/faces/astronaut.jpg"))
        val source = BufferedImage(small.width * 2, small.height * 2, BufferedImage.TYPE_INT_RGB)
        source.createGraphics().apply {
            drawImage(small, 0, 0, source.width, source.height, null)
            dispose()
        }
        ImageIO.write(source, "jpeg", File(root, "one.jpg"))
        val mirrored = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        mirrored.createGraphics().apply {
            drawImage(source, AffineTransform(-1.0, 0.0, 0.0, 1.0, source.width.toDouble(), 0.0), null)
            dispose()
        }
        ImageIO.write(mirrored, "jpeg", File(root, "two.jpg"))
        val plain = BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB)
        plain.createGraphics().apply {
            color = Color.GREEN
            fillRect(0, 0, 400, 300)
            dispose()
        }
        ImageIO.write(plain, "jpeg", File(root, "grass.jpg"))
        db = DesktopDatabase.open(File(temp.root, "sortr.db"))
        library = Library(db)
        scanner = Scanner(db, scope)
        settings = Settings(File(temp.root, "settings.properties"))
        people = People(db, settings, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private suspend fun scanEverything() {
        library.addFolder(root)
        scanner.start()
        withTimeout(30_000) {
            while (library.allFiles().size < 3 || library.allFiles().any { !it.analysed } || scanner.state.value != ScanState.Idle) delay(50)
        }
        people.start()
        withTimeout(60_000) {
            while (library.allFiles().any { it.facesScanned == 0 } || people.state.value != FaceState.Idle) delay(50)
        }
    }

    @Test
    fun theSameFaceInTwoPhotosBecomesOnePerson() = runBlocking {
        scanEverything()
        val found = people.people().first()
        assertEquals(1, found.size, "$found")
        val person = found.single()
        assertEquals(2, person.photoCount)
        assertEquals(setOf("one.jpg", "two.jpg"), people.photosOf(person.id).first().map { it.name }.toSet())
        assertTrue(people.unsorted().first().isEmpty())

        // Photos in the Trash don't count.
        val one = library.allFiles().first { it.name == "one.jpg" }
        library.setStatus(listOf(one), com.sortr.domain.model.PhotoStatus.TRASHED)
        assertEquals(1, people.person(person.id).first()?.photoCount)
        library.setStatus(listOf(one), com.sortr.domain.model.PhotoStatus.KEPT)

        // Named, then "Not them" on one photo: they keep their name and one photo.
        people.rename(person.id, "Eileen")
        assertEquals(1, people.notThem(person.id, listOf(one)))
        val after = people.person(person.id).first()!!
        assertEquals("Eileen", after.name)
        assertEquals(1, after.photoCount)
        val loose = people.unsorted().first().single()
        assertEquals(one.id, loose.fileId)

        // Regrouping keeps the named person and never puts the rejected face back.
        people.regroup()
        assertEquals(1, people.person(person.id).first()?.photoCount)
        assertTrue(people.questions(emptySet()).none { it is Question.IsThis && it.person.id == person.id })

        // The loose face can still be added by hand.
        people.addTo(listOf(loose.id), person.id)
        assertEquals(2, people.person(person.id).first()?.photoCount)
    }

    @Test
    fun rescanningStartsOver() = runBlocking {
        scanEverything()
        people.rescanAll()
        withTimeout(60_000) {
            while (library.allFiles().any { it.facesScanned == 0 } || people.state.value != FaceState.Idle) delay(50)
        }
        assertEquals(1, people.people().first().size)
    }
}
