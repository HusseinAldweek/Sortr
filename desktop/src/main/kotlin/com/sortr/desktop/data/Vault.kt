package com.sortr.desktop.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import javax.imageio.ImageIO

/** Whether there's a vault, and whether it's open. */
enum class VaultState { NONE, LOCKED, UNLOCKED }

/** How adding photos went: [notRemoved] are in the vault but their original couldn't be deleted. */
data class VaultAddResult(val added: Int, val failed: Int, val notRemoved: Int)

data class VaultTakeOutResult(val restored: Int, val failed: Int)

data class VaultImportResult(val imported: Int, val alreadyInVault: Int)

/**
 * The PC's vault: photos encrypted with a password only the user knows, in
 * `%LOCALAPPDATA%\Sortr\vault`. While it's unlocked, the vault key is in memory only; [lock]
 * wipes it. Photos are decrypted into memory to be shown and never written anywhere in plain,
 * except when the user takes one out of the vault on purpose. Videos stay out, as on the phone.
 */
class Vault(
    private val db: DesktopDatabase,
    private val folder: File = AppFolders.vault,
    private val iterations: Int = VaultCrypto.ITERATIONS,
) {
    private val dao = db.vault()
    private val files = db.files()
    private val faces = db.faces()
    private val mutex = Mutex()
    private val keyFile get() = File(folder, KEY_FILE)

    @Volatile
    private var vaultKey: ByteArray? = null

    private val _state = MutableStateFlow(if (keyFile.isFile) VaultState.LOCKED else VaultState.NONE)
    val state: StateFlow<VaultState> = _state.asStateFlow()

    fun items(): Flow<List<VaultItemEntity>> = dao.observeAll()

    fun count(): Flow<Int> = dao.observeCount()

    /** Makes a new, empty vault locked with [password], and opens it. */
    suspend fun create(password: CharArray) = mutex.withLock {
        withContext(Dispatchers.IO) {
            check(!keyFile.isFile) { "There's a vault already" }
            val key = VaultCrypto.newKey()
            VaultCrypto.writeKeyFile(keyFile, key, password, iterations)
            vaultKey = key
            _state.value = VaultState.UNLOCKED
        }
    }

    /** Opens the vault. False if [password] is wrong. */
    suspend fun unlock(password: CharArray): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val key = VaultCrypto.readKeyFile(keyFile, password) ?: return@withContext false
            vaultKey = key
            _state.value = VaultState.UNLOCKED
            true
        }
    }

    /** Wipes the key from memory. */
    fun lock() {
        vaultKey?.fill(0)
        vaultKey = null
        if (_state.value == VaultState.UNLOCKED) _state.value = VaultState.LOCKED
    }

    /** Locks the vault with [new] instead of [old]. The photos stay as they are. False if [old] is wrong. */
    suspend fun changePassword(old: CharArray, new: CharArray): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val key = VaultCrypto.readKeyFile(keyFile, old) ?: return@withContext false
            try {
                VaultCrypto.writeKeyFile(keyFile, key, new, iterations)
            } finally {
                if (key !== vaultKey) key.fill(0)
            }
            true
        }
    }

    /**
     * Encrypts [photos] into the vault and then deletes each original, once its encrypted copy
     * has been read back and matches. The caller has asked the user first. Videos are skipped.
     */
    suspend fun add(photos: List<FileEntity>, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): VaultAddResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val key = requireKey()
            val list = photos.filter { !it.isVideo }
            var added = 0
            var failed = 0
            var notRemoved = 0
            list.forEachIndexed { index, photo ->
                val original = File(photo.path)
                try {
                    val bytes = original.readBytes()
                    val sha = sha256(bytes)
                    // Already in the vault (an earlier try that couldn't delete the original).
                    if (dao.countWithHash(sha) == 0) store(bytes, sha, photo.name, File(photo.path).parent.orEmpty(), photo.dateTaken, key)
                    added++
                    if (removeOriginal(original)) forget(photo.id) else notRemoved++
                } catch (e: Exception) {
                    log.log(Level.WARNING, "Couldn't add ${photo.path} to the vault", e)
                    failed++
                }
                onProgress(index + 1, list.size)
            }
            VaultAddResult(added, failed, notRemoved)
        }
    }

    /** The photo's small picture, decrypted into memory. */
    suspend fun thumbnail(item: VaultItemEntity): ByteArray? = withContext(Dispatchers.IO) {
        val key = vaultKey ?: return@withContext null
        val name = if (item.hasThumbnail) "${item.fileName}.svt" else "${item.fileName}.svf"
        runCatching { decryptFile(name, item, key) }.getOrNull()
    }

    /** The whole photo, decrypted into memory. */
    suspend fun photo(item: VaultItemEntity): ByteArray? = withContext(Dispatchers.IO) {
        val key = vaultKey ?: return@withContext null
        runCatching { decryptFile("${item.fileName}.svf", item, key) }.getOrNull()
    }

    /**
     * Takes [items] out of the vault: each is written back as a normal photo where it came from
     * (or into [fallback] for photos from a phone backup), then removed from the vault.
     */
    suspend fun takeOut(items: List<VaultItemEntity>, fallback: File?): VaultTakeOutResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val key = requireKey()
            var restored = 0
            var failed = 0
            for (item in items) {
                try {
                    val bytes = decryptFile("${item.fileName}.svf", item, key)
                    val dir = File(item.originalFolder).takeIf { item.originalFolder.isNotEmpty() && (it.isDirectory || it.mkdirs()) }
                        ?: fallback?.takeIf { it.isDirectory }
                        ?: throw IOException("Nowhere to put ${item.originalName}")
                    val target = freeName(dir, item.originalName)
                    Files.write(target.toPath(), bytes, StandardOpenOption.CREATE_NEW)
                    if (item.dateTaken > 0) target.setLastModified(item.dateTaken)
                    removeItem(item)
                    restored++
                } catch (e: Exception) {
                    log.log(Level.WARNING, "Couldn't take ${item.originalName} out of the vault", e)
                    failed++
                }
            }
            VaultTakeOutResult(restored, failed)
        }
    }

    /** Deletes [items] from the vault for good. The caller has asked the user first. */
    suspend fun delete(items: List<VaultItemEntity>) = mutex.withLock {
        withContext(Dispatchers.IO) { items.forEach { removeItem(it) } }
    }

    /** Writes every photo to [output] in the phone's backup format, locked with [password]. */
    suspend fun exportBackup(output: File, password: CharArray, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            val key = requireKey()
            val items = dao.all()
            onProgress(0, items.size)
            val part = File(output.parentFile, "${output.name}.part")
            try {
                part.outputStream().use { stream ->
                    val writer = VaultBackupWriter(stream, password, items.size)
                    items.forEachIndexed { index, item ->
                        writer.writeItem(
                            meta = BackupItemMeta(
                                originalName = item.originalName,
                                mimeType = item.mimeType,
                                originalSize = item.originalSize,
                                dateTaken = item.dateTaken,
                                addedAt = item.addedAt,
                                width = item.width,
                                height = item.height,
                                sha256 = item.sha256,
                            ),
                            photo = decryptFile("${item.fileName}.svf", item, key),
                            thumbnail = if (item.hasThumbnail) decryptFile("${item.fileName}.svt", item, key) else null,
                        )
                        onProgress(index + 1, items.size)
                    }
                    writer.finish()
                }
                Files.move(part.toPath(), output.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                part.delete()
            }
            items.size
        }
    }

    /**
     * Adds the photos of a backup (from the phone or this PC) to the vault. Photos already in it
     * are skipped. Throws [com.sortr.domain.model.VaultBackupException] for a wrong password or a
     * damaged file; photos read before the damage stay in the vault.
     */
    suspend fun importBackup(input: File, password: CharArray, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): VaultImportResult =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val key = requireKey()
                input.inputStream().use { stream ->
                    val reader = VaultBackupReader(stream, password)
                    var imported = 0
                    var skipped = 0
                    onProgress(0, reader.itemCount)
                    while (true) {
                        val entry = reader.next() ?: break
                        val sha = sha256(entry.photo)
                        if (dao.countWithHash(sha) > 0) {
                            skipped++
                        } else {
                            store(entry.photo, sha, entry.meta.originalName, "", entry.meta.dateTaken, key, entry.meta.addedAt, entry.thumbnail)
                            imported++
                        }
                        onProgress(imported + skipped, reader.itemCount)
                    }
                    VaultImportResult(imported, skipped)
                }
            }
        }

    /** Encrypts one photo and its thumbnail, checks the copy, and records it. */
    private suspend fun store(
        bytes: ByteArray,
        sha: String,
        name: String,
        originalFolder: String,
        dateTaken: Long,
        vaultKey: ByteArray,
        addedAt: Long = System.currentTimeMillis(),
        thumbnail: ByteArray? = null,
    ) {
        folder.mkdirs()
        val base = UUID.randomUUID().toString()
        val photoFile = File(folder, "$base.svf")
        val thumbFile = File(folder, "$base.svt")
        val itemKey = VaultCrypto.newKey()
        try {
            val scaled = ImageReading.readScaled(bytes, THUMB_SIDE)
            val small = thumbnail ?: scaled?.let { jpeg(it.image) }
            photoFile.writeBytes(VaultCrypto.encrypt(bytes, itemKey))
            if (small != null) thumbFile.writeBytes(VaultCrypto.encrypt(small, itemKey))
            // Read it back before anything else happens to the original.
            check(sha256(VaultCrypto.decrypt(photoFile.readBytes(), itemKey)) == sha) { "The encrypted copy doesn't match" }
            dao.insert(
                VaultItemEntity(
                    fileName = base,
                    hasThumbnail = small != null,
                    originalName = name,
                    originalFolder = originalFolder,
                    mimeType = mimeType(name),
                    originalSize = bytes.size.toLong(),
                    dateTaken = dateTaken,
                    addedAt = addedAt,
                    width = scaled?.fullWidth ?: 0,
                    height = scaled?.fullHeight ?: 0,
                    sha256 = sha,
                    wrappedKey = VaultCrypto.encrypt(itemKey, vaultKey),
                ),
            )
        } catch (e: Exception) {
            photoFile.delete()
            thumbFile.delete()
            throw e
        } finally {
            itemKey.fill(0)
        }
    }

    private fun decryptFile(name: String, item: VaultItemEntity, vaultKey: ByteArray): ByteArray {
        val itemKey = VaultCrypto.decrypt(item.wrappedKey, vaultKey)
        try {
            return VaultCrypto.decrypt(File(folder, name).readBytes(), itemKey)
        } finally {
            itemKey.fill(0)
        }
    }

    private suspend fun removeItem(item: VaultItemEntity) {
        // The row holds the photo's key: once it's gone, a leftover file can't be read.
        dao.delete(item.id)
        File(folder, "${item.fileName}.svf").delete()
        File(folder, "${item.fileName}.svt").delete()
    }

    private fun removeOriginal(file: File): Boolean = runCatching { Files.deleteIfExists(file.toPath()); !file.exists() }.getOrDefault(false)

    /** The original is gone: Sortr forgets the file and its faces. */
    private suspend fun forget(fileId: Long) {
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                faces.deleteFacesOf(listOf(fileId))
                files.delete(listOf(fileId))
            }
        }
    }

    private fun requireKey(): ByteArray = vaultKey ?: throw IllegalStateException("The vault is locked")

    companion object {
        private val log = Logger.getLogger("Vault")
        const val KEY_FILE = "key.bin"
        private const val THUMB_SIDE = 480
        private const val JPEG = "jpg"

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun jpeg(image: BufferedImage): ByteArray? {
            val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
            rgb.createGraphics().apply {
                drawImage(image, 0, 0, null)
                dispose()
            }
            val out = ByteArrayOutputStream()
            return if (ImageIO.write(rgb, JPEG, out)) out.toByteArray() else null
        }

        fun mimeType(name: String): String = when (MediaFiles.extension(name)) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            else -> "image/*"
        }

        /** [name] in [dir], or "name (2).jpg" and so on if that's taken. */
        fun freeName(dir: File, name: String): File {
            val first = File(dir, name)
            if (!first.exists()) return first
            val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
            val stem = name.substring(0, dot)
            val ext = name.substring(dot)
            var n = 2
            while (true) {
                val next = File(dir, "$stem ($n)$ext")
                if (!next.exists()) return next
                n++
            }
        }
    }
}
