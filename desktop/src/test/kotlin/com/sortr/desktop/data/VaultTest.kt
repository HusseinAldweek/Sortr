package com.sortr.desktop.data

import com.sortr.domain.model.VaultBackupException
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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The PC vault: password, adding photos, getting them back, and backups both ways. */
class VaultTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var db: DesktopDatabase
    private lateinit var library: Library
    private lateinit var scanner: Scanner
    private lateinit var vault: Vault
    private lateinit var root: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Few rounds, so the tests are quick; the app uses VaultCrypto.ITERATIONS.
    private val rounds = 2_000

    @Before
    fun setUp() {
        System.setProperty("java.awt.headless", "true")
        root = temp.newFolder("photos")
        listOf(Color.RED, Color.BLUE).forEachIndexed { index, color ->
            val image = BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply {
                this.color = color
                fillRect(0, 0, 640, 480)
                this.color = Color.WHITE
                fillOval(100 + index * 50, 100, 200, 200)
                dispose()
            }
            ImageIO.write(image, "jpeg", File(root, "photo$index.jpg"))
        }
        db = DesktopDatabase.open(File(temp.root, "sortr.db"))
        library = Library(db)
        scanner = Scanner(db, scope)
        vault = Vault(db, File(temp.root, "vault"), rounds)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private suspend fun scan(): List<FileEntity> {
        library.addFolder(root)
        scanner.start()
        withTimeout(30_000) {
            while (library.allFiles().size < 2 || scanner.state.value != ScanState.Idle) delay(50)
        }
        return library.allFiles().sortedBy { it.name }
    }

    @Test
    fun passwordOpensAndLocksTheVault() = runBlocking {
        assertEquals(VaultState.NONE, vault.state.value)
        vault.create("correct horse".toCharArray())
        assertEquals(VaultState.UNLOCKED, vault.state.value)
        vault.lock()
        assertEquals(VaultState.LOCKED, vault.state.value)
        assertFalse(vault.unlock("wrong".toCharArray()))
        assertEquals(VaultState.LOCKED, vault.state.value)
        assertTrue(vault.unlock("correct horse".toCharArray()))

        // A new password; the old one stops working.
        assertFalse(vault.changePassword("wrong".toCharArray(), "new one".toCharArray()))
        assertTrue(vault.changePassword("correct horse".toCharArray(), "new one".toCharArray()))
        vault.lock()
        assertFalse(vault.unlock("correct horse".toCharArray()))
        assertTrue(vault.unlock("new one".toCharArray()))

        // A fresh Vault object on the same folder finds it locked.
        assertEquals(VaultState.LOCKED, Vault(db, File(temp.root, "vault"), rounds).state.value)
    }

    @Test
    fun photosGoInEncryptedAndComeBackTheSame() = runBlocking {
        val files = scan()
        val originals = files.map { File(it.path).readBytes() }
        vault.create("pw".toCharArray())

        val result = vault.add(files)
        assertEquals(VaultAddResult(added = 2, failed = 0, notRemoved = 0), result)
        // The originals are gone, and Sortr forgot them.
        files.forEach { assertFalse(File(it.path).exists()) }
        assertTrue(library.allFiles().isEmpty())

        val items = vault.items().first().sortedBy { it.originalName }
        assertEquals(listOf("photo0.jpg", "photo1.jpg"), items.map { it.originalName })
        assertEquals(640, items[0].width)
        // Nothing in the vault folder is a readable photo.
        File(temp.root, "vault").listFiles()!!.filter { it.name.endsWith(".svf") || it.name.endsWith(".svt") }.forEach { file ->
            assertNull(ImageIO.read(file), file.name)
            assertFalse(file.readBytes().indexOf(originals[0].copyOfRange(0, 64)) >= 0)
        }
        assertContentEquals(originals[0], vault.photo(items[0]))
        assertNotNull(vault.thumbnail(items[0]))

        // Locked: nothing can be read.
        vault.lock()
        assertNull(vault.photo(items[0]))
        assertTrue(vault.unlock("pw".toCharArray()))

        // Taken out: back where it was, the same bytes, and out of the vault.
        assertEquals(VaultTakeOutResult(1, 0), vault.takeOut(listOf(items[0]), null))
        assertContentEquals(originals[0], File(root, "photo0.jpg").readBytes())
        assertEquals(listOf("photo1.jpg"), vault.items().first().map { it.originalName })

        vault.delete(vault.items().first())
        assertTrue(vault.items().first().isEmpty())
        assertTrue(File(temp.root, "vault").listFiles()!!.none { it.name.endsWith(".svf") })
    }

    @Test
    fun backupsMoveBetweenVaults() = runBlocking {
        val files = scan()
        val originals = files.map { File(it.path).readBytes() }
        vault.create("pw".toCharArray())
        vault.add(files)
        val backup = File(temp.root, "sortr-vault.sortrvault")
        assertEquals(2, vault.exportBackup(backup, "backup pw".toCharArray()))

        val other = Vault(db, File(temp.root, "vault2"), rounds)
        other.create("other".toCharArray())
        // Same database here, so the photos count as already there; that's the "skip" path.
        assertEquals(VaultImportResult(0, 2), other.importBackup(backup, "backup pw".toCharArray()))
        assertFailsWith<VaultBackupException> { other.importBackup(backup, "wrong".toCharArray()) }

        val freshDb = DesktopDatabase.open(File(temp.root, "fresh.db"))
        try {
            val fresh = Vault(freshDb, File(temp.root, "vault3"), rounds)
            fresh.create("x".toCharArray())
            assertEquals(VaultImportResult(2, 0), fresh.importBackup(backup, "backup pw".toCharArray()))
            val items = fresh.items().first().sortedBy { it.originalName }
            assertContentEquals(originals[1], fresh.photo(items[1]))
            assertEquals("", items[1].originalFolder)
            // A photo from a backup goes to the folder given, as it has no folder of its own.
            val out = temp.newFolder("out")
            assertEquals(VaultTakeOutResult(1, 0), fresh.takeOut(listOf(items[1]), out))
            assertContentEquals(originals[1], File(out, "photo1.jpg").readBytes())
        } finally {
            freshDb.close()
        }
    }

    @Test
    fun theBackupFormatMatchesThePhones() {
        // Written and read the phone's way: the same chunks, checked the same way.
        val out = java.io.ByteArrayOutputStream()
        val writer = VaultBackupWriter(out, "pw".toCharArray(), 1, iterations = rounds)
        val meta = BackupItemMeta("a.jpg", "image/jpeg", 3, 1, 2, 4, 5, "abc")
        writer.writeItem(meta, byteArrayOf(1, 2, 3), null)
        writer.finish()
        val bytes = out.toByteArray()
        assertEquals("SORTRBAK", String(bytes, 0, 8, Charsets.US_ASCII))
        val reader = VaultBackupReader(bytes.inputStream(), "pw".toCharArray())
        val entry = reader.next()!!
        assertEquals(meta, entry.meta)
        assertContentEquals(byteArrayOf(1, 2, 3), entry.photo)
        assertNull(reader.next())
        // Cut short: noticed.
        val cut = VaultBackupReader(bytes.copyOfRange(0, bytes.size - 10).inputStream(), "pw".toCharArray())
        assertFailsWith<VaultBackupException> { while (cut.next() != null) Unit }
    }

    private fun ByteArray.indexOf(part: ByteArray): Int {
        outer@ for (i in 0..size - part.size) {
            for (j in part.indices) if (this[i + j] != part[j]) continue@outer
            return i
        }
        return -1
    }
}
