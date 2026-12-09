package com.sortr.desktop.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.sortr.domain.faces.Centroid
import com.sortr.domain.faces.FaceClusterer
import com.sortr.domain.faces.FaceMath
import com.sortr.domain.faces.FaceQuality
import com.sortr.domain.faces.FaceQuestions
import com.sortr.domain.faces.FaceSample
import com.sortr.domain.faces.OpenFace
import com.sortr.domain.faces.Placement
import com.sortr.domain.model.FaceBox
import com.sortr.domain.model.MediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.coroutineContext

/** What face grouping is doing. */
sealed interface FaceState {
    /** OpenCV or a model couldn't be loaded; [reason] is for the log and the screen. */
    data class Off(val reason: String) : FaceState

    data object Idle : FaceState

    data class Scanning(val done: Int, val total: Int) : FaceState
}

/** Someone, as the People pages show them. */
data class PersonSummary(
    val id: Long,
    val name: String?,
    val hidden: Boolean,
    val faceCount: Int,
    val photoCount: Int,
    /** Their clearest face, for the picture. */
    val cover: FaceView?,
)

/** A question that helps the grouping. */
sealed interface Question {
    data class IsThis(val face: FaceView, val person: PersonSummary, val similarity: Float) : Question

    data class SamePerson(val first: PersonSummary, val second: PersonSummary, val similarity: Float) : Question
}

/**
 * Faces and people on the PC: the phone's grouping (:domain) on faces found by [FaceEngine].
 * Photos are scanned in the background after the photo checks, newest first, and every face is
 * saved as it goes, so closing Sortr loses nothing. Faces in the Trash or Private are never
 * shown, counted or used for grouping.
 */
class People(
    private val db: DesktopDatabase,
    private val settings: Settings,
    private val scope: CoroutineScope,
    private val engine: () -> Result<FaceEngine> = FaceEngine::load,
) {
    private val dao = db.faces()
    private val lock = Mutex()
    private var job: Job? = null
    private val loaded: Result<FaceEngine> by lazy { engine() }

    private val _state = MutableStateFlow<FaceState>(FaceState.Idle)
    val state: StateFlow<FaceState> = _state.asStateFlow()

    private val threshold: Float get() = settings.faceThreshold.value

    /** Looks for faces in photos not scanned yet. Does nothing if that's already running. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            val faces = loaded.getOrElse {
                _state.value = FaceState.Off(it.message ?: it.toString())
                return@launch
            }
            lock.withLock {
                try {
                    dao.deleteOrphanFaces()
                    if (settings.skipScreenshotFaces.value) dropScreenshotFaces() else dao.forgetSkipped()
                    val placed = scanAll(faces)
                    if (settings.smallFaces.value) scanSmall(faces)
                    if (placed > 0 && System.currentTimeMillis() - settings.lastRegroup.value > REGROUP_EVERY_MS) regroupLocked()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.log(Level.WARNING, "Face scan failed", e)
                } finally {
                    _state.value = FaceState.Idle
                }
            }
        }
    }

    /** Scans every photo not scanned yet. Returns how many faces were found. */
    private suspend fun scanAll(engine: FaceEngine): Int {
        val centroids = centroids()
        var found = 0
        while (coroutineContext.isActive) {
            val batch = dao.unscanned(BATCH)
            if (batch.isEmpty()) break
            _state.value = FaceState.Scanning(dao.scannedCount(), dao.photoCount())
            for (file in batch) {
                if (settings.skipScreenshotFaces.value && Sources.matches(file, MediaSource.SCREENSHOTS)) {
                    dao.setScanned(file.id, STATE_SKIPPED)
                    continue
                }
                val scan = engine.scan(File(file.path))
                val faces = scan?.faces.orEmpty()
                save(file.id, faces, centroids)
                dao.setScanned(
                    file.id,
                    when {
                        scan == null -> STATE_UNREADABLE
                        scan.needsSmallPass -> STATE_SMALL_PASS
                        else -> STATE_DONE
                    },
                )
                found += faces.size
            }
        }
        return found
    }

    /** Faces found in screenshots before they were left out go, and so do people left with none. */
    private suspend fun dropScreenshotFaces() {
        val shots = dao.withFaces().filter { Sources.matches(it, MediaSource.SCREENSHOTS) }
        if (shots.isEmpty()) return
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                shots.map { it.id }.chunked(CHUNK).forEach { dao.deleteFacesOf(it) }
                shots.forEach { dao.setScanned(it.id, STATE_SKIPPED) }
                dao.deleteEmptyPeople()
            }
        }
    }

    /** Starts again after "Leave out screenshots" changed, so it applies at once. */
    fun restart() {
        scope.launch {
            job?.cancelAndJoin()
            start()
        }
    }

    /**
     * Photos looked at where no face was found, newest first. Screenshots aren't among them:
     * they have their own place on the Organize page.
     */
    fun noFaces(): Flow<List<FileEntity>> = dao.observeNoFaces()
        .map { files -> files.filterNot { Sources.matches(it, MediaSource.SCREENSHOTS) } }
        .flowOn(Dispatchers.Default)

    /** "Include small faces": a closer look at group photos, after the normal scan. */
    private suspend fun scanSmall(engine: FaceEngine) {
        val centroids = centroids()
        while (coroutineContext.isActive && settings.smallFaces.value) {
            val batch = dao.needingSmallPass(BATCH)
            if (batch.isEmpty()) break
            for (file in batch) {
                if (!settings.smallFaces.value) return
                val known = dao.facesOf(file.id).map { FaceBox(it.left, it.top, it.right, it.bottom) }
                val faces = engine.scanSmall(File(file.path), known).orEmpty()
                save(file.id, faces, centroids)
                dao.setScanned(file.id, STATE_SMALL_DONE)
            }
        }
    }

    /** Places [faces] with the people they look like, and saves them, in one go. */
    private suspend fun save(fileId: Long, faces: List<FoundFace>, centroids: MutableList<Centroid>) {
        if (faces.isEmpty()) return
        val clusterer = FaceClusterer(threshold)
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                val rows = faces.map { face ->
                    val sample = FaceSample(face.embedding, face.quality)
                    val personId = when (val placement = clusterer.place(sample, centroids)) {
                        is Placement.Existing -> placement.personId.also { id ->
                            centroids.first { it.personId == id }.add(face.embedding, face.quality)
                        }
                        is Placement.NewPerson -> dao.insertPerson(PersonEntity()).also { id ->
                            centroids += Centroid.fromFaces(id, listOf(sample))
                        }
                        is Placement.Unsorted -> null
                    }
                    FaceEntity(
                        fileId = fileId,
                        left = face.box.left,
                        top = face.box.top,
                        right = face.box.right,
                        bottom = face.box.bottom,
                        embedding = FaceMath.encode(face.embedding),
                        quality = face.quality.name,
                        sizePx = face.sizePx,
                        personId = personId,
                    )
                }
                dao.insertFaces(rows)
            }
        }
    }

    /** Everyone's average and looks, from the faces they have now. */
    private suspend fun centroids(): MutableList<Centroid> =
        dao.samples().filter { it.personId != null }.groupBy { it.personId!! }
            .map { (id, faces) -> Centroid.fromFaces(id, faces.map { it.toSample() }) }
            .toMutableList()

    /** Everyone worth showing: named, or with at least two faces. Most photos first. */
    fun people(): Flow<List<PersonSummary>> = combine(dao.observePeople(), dao.observeFaces()) { people, faces ->
        val byPerson = faces.filter { it.personId != null }.groupBy { it.personId!! }
        people.mapNotNull { person ->
            val own = byPerson[person.id].orEmpty()
            if (person.name == null && own.size < MIN_FACES_TO_SHOW) return@mapNotNull null
            summary(person, own)
        }.sortedWith(compareByDescending<PersonSummary> { it.photoCount }.thenBy { it.name.orEmpty() })
    }.flowOn(Dispatchers.Default)

    fun person(id: Long): Flow<PersonSummary?> = combine(dao.observePeople(), dao.observeFaces()) { people, faces ->
        people.firstOrNull { it.id == id }?.let { person -> summary(person, faces.filter { it.personId == id }) }
    }.flowOn(Dispatchers.Default)

    /** Faces Sortr wasn't sure about, and one-off faces of unnamed people. */
    fun unsorted(): Flow<List<FaceView>> = combine(dao.observePeople(), dao.observeFaces()) { people, faces ->
        val shown = people.filter { person -> person.name != null || faces.count { it.personId == person.id } >= MIN_FACES_TO_SHOW }
            .map { it.id }.toSet()
        faces.filter { it.personId == null || it.personId !in shown }
    }.flowOn(Dispatchers.Default)

    fun photosOf(personId: Long): Flow<List<FileEntity>> = dao.observePhotosOf(personId)

    private fun summary(person: PersonEntity, faces: List<FaceView>) = PersonSummary(
        id = person.id,
        name = person.name,
        hidden = person.hidden,
        faceCount = faces.size,
        photoCount = faces.map { it.fileId }.distinct().size,
        cover = faces.maxWithOrNull(compareBy<FaceView> { if (it.quality == FaceQuality.GOOD.name) 1 else 0 }.thenBy { it.sizePx }),
    )

    suspend fun rename(personId: Long, name: String) = dao.rename(personId, name.trim().ifEmpty { null })

    suspend fun setHidden(ids: List<Long>, hidden: Boolean) = dao.setHidden(ids, hidden)

    /** Puts everyone in [ids] into [into]; a name carries over if [into] has none. */
    suspend fun merge(ids: List<Long>, into: Long) = edit {
        val others = ids.filter { it != into }
        if (others.isEmpty()) return@edit
        val people = dao.people().associateBy { it.id }
        val name = people[into]?.name ?: others.firstNotNullOfOrNull { people[it]?.name }
        dao.movePeople(others, into)
        dao.deletePeople(others)
        dao.rename(into, name)
        others.forEach { dao.keepApart(ApartEntity(minOf(it, into), maxOf(it, into))) }
    }

    /** "Not them": the faces of [personId] in [files] leave them and are never matched to them again. */
    suspend fun notThem(personId: Long, files: List<FileEntity>): Int {
        var removed = 0
        edit {
            val faces = files.map { it.id }.chunked(CHUNK).flatMap { dao.facesOfIn(personId, it) }
            faces.chunked(CHUNK).forEach { dao.reject(it, personId) }
            dao.markEdited(listOf(personId))
            removed = faces.size
        }
        return removed
    }

    /** Makes a new person of [faceIds]. Returns their id. */
    suspend fun newPerson(faceIds: List<Long>): Long {
        var id = 0L
        edit {
            id = dao.insertPerson(PersonEntity(edited = true))
            faceIds.chunked(CHUNK).forEach { dao.setPerson(it, id) }
        }
        return id
    }

    suspend fun addTo(faceIds: List<Long>, personId: Long) = edit {
        faceIds.chunked(CHUNK).forEach { dao.setPerson(it, personId) }
        dao.markEdited(listOf(personId))
    }

    /** The questions worth asking now, closest calls first, leaving out [skipped] ones. */
    suspend fun questions(skipped: Set<String>): List<Question> = withContext(Dispatchers.Default) {
        val samples = dao.samples()
        val people = dao.people().filter { !it.hidden }
        val faces = dao.observeFacesOnce()
        val byPerson = faces.filter { it.personId != null }.groupBy { it.personId!! }
        val shown = people.filter { it.name != null || (byPerson[it.id]?.size ?: 0) >= MIN_FACES_TO_SHOW }
        val summaries = shown.associate { it.id to summary(it, byPerson[it.id].orEmpty()) }
        val centroids = samples.filter { it.personId != null && it.personId in summaries }.groupBy { it.personId!! }
            .map { (id, rows) -> Centroid.fromFaces(id, rows.map { it.toSample() }) }
        val shownIds = summaries.keys
        val open = samples.filter { it.personId == null || it.personId !in shownIds }.map { OpenFace(it.id, it.toSample()) }
        val faceById = faces.associateBy { it.id }
        val apart = dao.apart().map { it.first to it.second }.toSet()
        val isThis = FaceQuestions.isThis(open, centroids, threshold, LIMIT).mapNotNull { pick ->
            val face = faceById[pick.faceId] ?: return@mapNotNull null
            val person = summaries[pick.personId] ?: return@mapNotNull null
            Question.IsThis(face, person, pick.similarity)
        }
        val same = FaceQuestions.samePerson(centroids, apart, threshold, LIMIT).mapNotNull { pick ->
            val first = summaries[pick.first] ?: return@mapNotNull null
            val second = summaries[pick.second] ?: return@mapNotNull null
            Question.SamePerson(first, second, pick.similarity)
        }
        (isThis + same).filter { key(it) !in skipped }.sortedByDescending {
            when (it) {
                is Question.IsThis -> it.similarity
                is Question.SamePerson -> it.similarity
            }
        }
    }

    suspend fun answer(question: Question, yes: Boolean) = edit {
        when (question) {
            is Question.IsThis -> if (yes) {
                dao.setPerson(listOf(question.face.id), question.person.id)
                dao.markEdited(listOf(question.person.id))
            } else {
                dao.reject(listOf(question.face.id), question.person.id)
            }
            is Question.SamePerson -> {
                val (a, b) = question.first to question.second
                if (yes) {
                    // Keep the named one.
                    val keep = if (a.name == null && b.name != null) b else a
                    val other = if (keep == a) b else a
                    dao.movePeople(listOf(other.id), keep.id)
                    dao.deletePeople(listOf(other.id))
                    dao.rename(keep.id, keep.name ?: other.name)
                } else {
                    dao.keepApart(ApartEntity(minOf(a.id, b.id), maxOf(a.id, b.id)))
                    dao.markEdited(listOf(a.id, b.id))
                }
            }
        }
    }

    /**
     * Groups every face again from scratch, keeping the people the user worked on as they are.
     * Used when the strictness changes, and by itself about once a week after a scan.
     */
    suspend fun regroup() = lock.withLock { withContext(Dispatchers.Default) { regroupLocked() } }

    private suspend fun regroupLocked() {
        val people = dao.people()
        val kept = people.filter { it.edited }.map { it.id }.toSet()
        val samples = dao.samples()
        val centroids = samples.filter { it.personId != null && it.personId in kept }.groupBy { it.personId!! }
            .map { (id, rows) -> Centroid.fromFaces(id, rows.map { it.toSample() }) }
            .toMutableList()
        val free = samples.filter { it.personId == null || it.personId !in kept }
        val placements = FaceClusterer(threshold).regroupAll(free.map { it.toSample() }, centroids)
        db.useWriterConnection { connection ->
            connection.immediateTransaction {
                val dropped = people.filter { !it.edited }.map { it.id }
                dropped.chunked(CHUNK).forEach {
                    dao.unassign(it)
                    dao.deletePeople(it)
                }
                val newIds = HashMap<Long, Long>()
                val assignments = HashMap<Long?, MutableList<Long>>()
                placements.forEachIndexed { index, placement ->
                    val target = when (placement) {
                        is Placement.Existing -> if (placement.personId < 0) {
                            newIds.getOrPut(placement.personId) { dao.insertPerson(PersonEntity()) }
                        } else {
                            placement.personId
                        }
                        is Placement.NewPerson -> newIds.getOrPut(placement.personId) { dao.insertPerson(PersonEntity()) }
                        is Placement.Unsorted -> null
                    }
                    assignments.getOrPut(target) { mutableListOf() } += free[index].id
                }
                assignments.forEach { (personId, ids) -> ids.chunked(CHUNK).forEach { dao.setPerson(it, personId) } }
                dao.deleteEmptyPeople()
            }
        }
        settings.setLastRegroup(System.currentTimeMillis())
    }

    /** Forgets every face and person, then scans all photos again. */
    suspend fun rescanAll() {
        job?.cancel()
        lock.withLock {
            db.useWriterConnection { connection ->
                connection.immediateTransaction {
                    dao.deleteAllFaces()
                    dao.deleteAllPeople()
                    dao.deleteAllApart()
                    dao.forgetScans()
                }
            }
        }
        start()
    }

    private suspend fun edit(block: suspend () -> Unit) = lock.withLock {
        db.useWriterConnection { connection -> connection.immediateTransaction { block() } }
    }

    private suspend fun FaceDao.observeFacesOnce(): List<FaceView> = observeFaces().first()

    companion object {
        private val log = Logger.getLogger("People")
        private const val BATCH = 16
        private const val CHUNK = 500
        private const val LIMIT = 30
        private const val MIN_FACES_TO_SHOW = 2
        private const val REGROUP_EVERY_MS = 7L * 24 * 60 * 60 * 1000

        const val STATE_DONE = 1
        const val STATE_SMALL_DONE = 2
        const val STATE_SMALL_PASS = 3

        /** A screenshot, left out. */
        const val STATE_SKIPPED = 4

        /** The photo couldn't be read. */
        const val STATE_UNREADABLE = 5

        /** Identifies a question, so a skipped one isn't asked again this session. */
        fun key(question: Question): String = when (question) {
            is Question.IsThis -> "face:${question.face.id}:${question.person.id}"
            is Question.SamePerson -> "pair:${minOf(question.first.id, question.second.id)}:${maxOf(question.first.id, question.second.id)}"
        }

        private fun FaceSampleRow.toSample() =
            FaceSample(FaceMath.decode(embedding), FaceQuality.valueOf(quality), rejectedPersonId)
    }
}
