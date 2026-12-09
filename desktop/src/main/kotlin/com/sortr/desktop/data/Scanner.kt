package com.sortr.desktop.data

import com.sortr.domain.analysis.BlurMeter
import com.sortr.domain.analysis.Exposure
import com.sortr.domain.analysis.PerceptualHash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.coroutineContext

/** What the background scan is doing. */
sealed interface ScanState {
    data object Idle : ScanState

    /** Looking through the folders; [found] files so far. */
    data class Listing(val found: Int) : ScanState

    /** Checking photos for copies and blur. */
    data class Checking(val done: Int, val total: Int) : ScanState
}

/**
 * Finds the photos and videos in the picked folders, then checks each photo once for copies
 * (perceptual hash), blur and exposure, and fingerprints files that share a size with another
 * (exact copies). Everything is saved as it goes, so a scan that's stopped carries on where it
 * left off.
 */
class Scanner(private val db: DesktopDatabase, private val scope: CoroutineScope) {

    private val dao = db.files()
    private val lock = Mutex()
    private val workers = Dispatchers.Default.limitedParallelism(maxOf(1, Runtime.getRuntime().availableProcessors() / 2))
    private var job: Job? = null

    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    /** Fires each time a scan ends, so face grouping can look at what's new. */
    private val _finished = MutableSharedFlow<Unit>(replay = 1)
    val finished: SharedFlow<Unit> = _finished.asSharedFlow()

    /** Set when a scan was asked for while one was running: another follows it. */
    @Volatile
    private var again = false

    /** Looks through every folder again, then checks what's new. If a scan is running, another follows it. */
    @Synchronized
    fun start() {
        if (job?.isActive == true) {
            again = true
            return
        }
        again = false
        job = scope.launch(Dispatchers.IO) {
            lock.withLock {
                try {
                    for (folder in dao.folders()) list(File(folder.path))
                    if (MediaFiles.canRead("photo.heic")) dao.recheckHeif()
                    check()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.log(Level.WARNING, "Scan failed", e)
                } finally {
                    _state.value = ScanState.Idle
                    _finished.tryEmit(Unit)
                }
            }
        }.also { started ->
            started.invokeOnCompletion { cause -> if (cause == null && again) start() }
        }
    }

    /** Lists one picked folder: adds new files, notices changed ones, forgets deleted ones. */
    private suspend fun list(root: File) {
        if (!root.isDirectory) return
        val rootPath = root.absolutePath
        val known = dao.keys(rootPath).associateBy { it.path }
        val seen = HashSet<String>()
        val added = ArrayList<FileEntity>()
        val changed = ArrayList<Pair<Long, Pair<Long, Long>>>()
        var found = 0
        val now = System.currentTimeMillis()
        Files.walkFileTree(
            root.toPath(),
            object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (dir != root.toPath()) {
                        val name = dir.fileName?.toString().orEmpty()
                        if (MediaFiles.skipFolder(name) || runCatching { Files.isHidden(dir) }.getOrDefault(false)) return FileVisitResult.SKIP_SUBTREE
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    val name = file.fileName.toString()
                    if (!attrs.isRegularFile || !MediaFiles.isMedia(name)) return FileVisitResult.CONTINUE
                    val path = file.toAbsolutePath().toString()
                    seen += path
                    val size = attrs.size()
                    val modified = attrs.lastModifiedTime().toMillis()
                    val old = known[path]
                    if (old == null) {
                        added += FileEntity(
                            path = path,
                            root = rootPath,
                            folder = folderOf(root.toPath(), file),
                            name = name,
                            size = size,
                            modified = modified,
                            dateTaken = MediaFiles.dateFromName(name) ?: modified,
                            isVideo = MediaFiles.isVideo(name),
                            statusChangedAt = now,
                        )
                    } else if (old.size != size || old.modified != modified) {
                        changed += old.id to (size to modified)
                    }
                    if (++found % 500 == 0) _state.value = ScanState.Listing(found)
                    return FileVisitResult.CONTINUE
                }

                // Folders it can't open (no permission, a path that's too long) are skipped.
                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
            },
        )
        coroutineContext.ensureActive()
        added.chunked(CHUNK).forEach { dao.insert(it) }
        changed.forEach { (id, change) -> dao.markChanged(id, change.first, change.second) }
        val gone = known.values.filter { it.path !in seen }.map { it.id }
        gone.chunked(CHUNK).forEach { dao.delete(it) }
    }

    /** Checks photos in batches until all are done. */
    private suspend fun check() {
        while (coroutineContext.isActive) {
            val batch = dao.unanalysed(BATCH)
            if (batch.isEmpty()) break
            val total = (dao.totalNow()).coerceAtLeast(1)
            _state.value = ScanState.Checking(dao.analysedNow(), total)
            coroutineScope {
                batch.map { file -> async(workers) { analyse(file) } }.awaitAll()
            }
        }
        while (coroutineContext.isActive) {
            val batch = dao.unfingerprinted(BATCH)
            if (batch.isEmpty()) break
            batch.forEach { file ->
                val hash = withContext(workers) { sha256(File(file.path)) }
                // A file that can't be read gets a hash of its own, so it isn't tried again and matches nothing.
                dao.setContentHash(file.id, hash ?: "unreadable:${file.id}")
            }
        }
        // Files checked by an older Sortr: where they came from is all that's missing.
        while (coroutineContext.isActive) {
            val batch = dao.originUnknown(BATCH)
            if (batch.isEmpty()) break
            batch.forEach { file ->
                val origin = if (file.isVideo) {
                    MediaFiles.videoOrigin(file.folder, file.name)
                } else {
                    MediaFiles.photoOrigin(file.name, withContext(workers) { Exif.read(File(file.path)) })
                }
                dao.setOrigin(file.id, origin)
            }
        }
    }

    private suspend fun analyse(file: FileEntity) {
        val source = File(file.path)
        if (file.isVideo) {
            dao.setAnalysis(file.id, 0, 0, file.dateTaken, null, null, null, null, MediaFiles.videoOrigin(file.folder, file.name))
            return
        }
        if (!MediaFiles.canRead(file.name)) {
            dao.setAnalysis(file.id, 0, 0, file.dateTaken, null, null, null, null, MediaFiles.photoOrigin(file.name, ExifInfo()))
            return
        }
        val photo = runCatching { ImageReading.readScaled(source, ANALYSIS_SIDE) }.getOrNull()
        if (photo == null) {
            dao.setAnalysis(file.id, 0, 0, file.dateTaken, null, -1.0, null, null, MediaFiles.photoOrigin(file.name, Exif.read(source)))
            return
        }
        val image = photo.image
        val gray = ImageReading.gray(image)
        val sharpness = BlurMeter.measure(gray, image.width, image.height)
        dao.setAnalysis(
            id = file.id,
            width = photo.fullWidth,
            height = photo.fullHeight,
            dateTaken = photo.exif.takenAt ?: file.dateTaken,
            dHash = PerceptualHash.dHash(gray, image.width, image.height),
            blurScore = sharpness.score,
            detail = sharpness.detail,
            exposure = Exposure.score(gray, image.width, image.height),
            camera = MediaFiles.photoOrigin(file.name, photo.exif),
        )
    }

    private fun sha256(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1 shl 16).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        private val log = Logger.getLogger("Scanner")
        private const val CHUNK = 500
        private const val BATCH = 48

        /** The same size the phone checks blur on, so the same thresholds apply. */
        const val ANALYSIS_SIDE = 512

        /** "Holidays/2024/" for a file in root\Holidays\2024; "" for one directly in root. */
        fun folderOf(root: Path, file: Path): String {
            val parent = file.parent ?: return ""
            val relative = root.relativize(parent).toString().replace('\\', '/')
            return if (relative.isEmpty()) "" else "$relative/"
        }
    }
}
