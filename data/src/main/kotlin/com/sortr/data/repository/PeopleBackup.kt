package com.sortr.data.repository

import android.content.Context
import android.util.JsonReader
import android.util.JsonWriter
import com.sortr.data.db.FaceBoxRow
import com.sortr.data.db.ProgressRow
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SortrDatabase
import com.sortr.data.faces.FaceLock
import com.sortr.domain.repository.PeopleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.hypot

/** A face in the progress file: which photo, and where in it (centre, in 1/10,000 units). */
internal data class SavedFace(val path: String, val name: String, val size: Long, val cx: Int, val cy: Int)

/** A named person in the progress file. */
internal data class SavedPerson(
    val name: String,
    val hidden: Boolean,
    val faces: List<SavedFace>,
    /** Faces the user said aren't them. */
    val notThem: List<SavedFace>,
    /** Set once restored, so later scans add faces to the same person. */
    val restoredId: Long? = null,
)

/**
 * Saves named people with the sorting progress and brings them back after a reinstall.
 *
 * Face ids don't survive a reinstall, but faces do: the same photo gives the same face box. So
 * each face is saved as its photo (album, name, size) and the centre of its box, and found
 * again after the new install has scanned that photo. People whose photos aren't scanned yet
 * wait in a small file until the scan reaches them.
 */
@Singleton
class PeopleBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SortrDatabase,
    private val people: PeopleRepository,
    private val faceLock: FaceLock,
) {
    private val faceDao = db.faceDao()
    private val photoDao = db.photoDao()
    private val pendingFile get() = File(context.filesDir, PENDING_FILE)
    private val pendingLock = Mutex()

    /** Writes the "people" array. Returns how many people were written. */
    internal suspend fun write(json: JsonWriter): Int {
        val rows = faceDao.namedPeopleFaces()
        val byPerson = rows.groupBy { it.personId }
        json.name("people").beginArray()
        byPerson.values.forEach { faces ->
            val first = faces.first()
            json.beginObject()
            json.name("name").value(first.name)
            json.name("hidden").value(first.hidden)
            val (rejected, members) = faces.partition { it.rejected }
            json.name("faces").beginArray()
            members.forEach { writeFace(json, it.relativePath, it.displayName, it.size, it.left, it.top, it.right, it.bottom) }
            json.endArray()
            json.name("notThem").beginArray()
            rejected.forEach { writeFace(json, it.relativePath, it.displayName, it.size, it.left, it.top, it.right, it.bottom) }
            json.endArray()
            json.endObject()
        }
        json.endArray()
        return byPerson.size
    }

    private fun writeFace(json: JsonWriter, path: String?, name: String, size: Long, left: Int, top: Int, right: Int, bottom: Int) {
        json.beginObject()
        json.name("path").value(path.orEmpty())
        json.name("name").value(name)
        json.name("size").value(size)
        json.name("cx").value((left + right) / 2)
        json.name("cy").value((top + bottom) / 2)
        json.endObject()
    }

    internal fun read(json: JsonReader): List<SavedPerson> {
        val result = mutableListOf<SavedPerson>()
        json.beginArray()
        while (json.hasNext()) {
            var name: String? = null
            var hidden = false
            var faces = emptyList<SavedFace>()
            var notThem = emptyList<SavedFace>()
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "name" -> name = json.nextString()
                    "hidden" -> hidden = json.nextBoolean()
                    "faces" -> faces = readFaces(json)
                    "notThem" -> notThem = readFaces(json)
                    else -> json.skipValue()
                }
            }
            json.endObject()
            if (!name.isNullOrBlank() && faces.isNotEmpty()) result += SavedPerson(name.trim(), hidden, faces, notThem)
        }
        json.endArray()
        return result
    }

    private fun readFaces(json: JsonReader): List<SavedFace> {
        val faces = mutableListOf<SavedFace>()
        json.beginArray()
        while (json.hasNext()) {
            var path = ""
            var name: String? = null
            var size = -1L
            var cx = -1
            var cy = -1
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "path" -> path = json.nextString()
                    "name" -> name = json.nextString()
                    "size" -> size = json.nextLong()
                    "cx" -> cx = json.nextInt()
                    "cy" -> cy = json.nextInt()
                    else -> json.skipValue()
                }
            }
            json.endObject()
            if (name != null && size >= 0 && cx >= 0 && cy >= 0) faces += SavedFace(path, name, size, cx, cy)
        }
        json.endArray()
        return faces
    }

    /** Queues [saved] people and restores whoever can be found already. Returns how many were restored. */
    internal suspend fun restore(saved: List<SavedPerson>): Int {
        if (saved.isEmpty()) return 0
        pendingLock.withLock {
            // Names already waiting are replaced by the newer file's version.
            val names = saved.map { it.name }.toSet()
            savePending(loadPending().filter { it.name !in names } + saved)
        }
        return applyPending(final = false)
    }

    /**
     * Gives waiting people their faces as far as the scan has reached. With [final] (the face
     * scan has finished), anyone left is given up on. Returns how many people got faces.
     */
    suspend fun applyPending(final: Boolean): Int = withContext(Dispatchers.IO) {
        pendingLock.withLock {
            val pending = loadPending()
            if (pending.isEmpty()) return@withLock 0
            val rows = photoDao.progressRows()
            val match = PhotoMatcher(rows)
            var restored = 0
            val stillWaiting = mutableListOf<SavedPerson>()
            for (person in pending) {
                val (done, rest) = applyPerson(person, match)
                if (done != null) restored++
                if (rest != null) stillWaiting += rest
            }
            savePending(if (final) emptyList() else stillWaiting)
            restored
        }
    }

    /** Returns the person's new id if any faces were placed, and what's still waiting. */
    private suspend fun applyPerson(person: SavedPerson, match: PhotoMatcher): Pair<Long?, SavedPerson?> {
        // Faces whose photo isn't on this phone any more are dropped.
        val members = person.faces.mapNotNull { face -> match.photoId(face)?.let { face to it } }
        val notThem = person.notThem.mapNotNull { face -> match.photoId(face)?.let { face to it } }
        if (members.isEmpty()) return null to null

        val photoIds = (members + notThem).map { it.second }.distinct()
        val facesByPhoto = photoIds.chunked(SQL_CHUNK).flatMap { faceDao.facesInPhotos(it) }.groupBy { it.photoId }
        fun find(face: SavedFace, photoId: Long): FaceBoxRow? =
            facesByPhoto[photoId]
                ?.minByOrNull { distance(it, face) }
                ?.takeIf { distance(it, face) <= MAX_CENTRE_DISTANCE }

        val found = members.mapNotNull { (face, photoId) -> find(face, photoId) }
        // A photo with no faces yet hasn't been scanned; its faces may still turn up.
        val unscanned = members.filter { (_, photoId) -> facesByPhoto[photoId].isNullOrEmpty() }.map { it.first }
        if (found.isEmpty()) return null to person.copy(faces = unscanned, notThem = person.notThem).takeIf { unscanned.isNotEmpty() }

        val existing = person.restoredId?.takeIf { faceDao.person(it) != null }
        // Join the group most of their faces are already in, if nobody has named it yet.
        val target = existing ?: found.mapNotNull { it.personId }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?.takeIf { faceDao.person(it)?.name == null }
        val id = people.moveFaces(found.map { it.id }, target)
        people.rename(id, person.name)
        if (person.hidden) people.setHidden(id, true)
        val rejected = notThem.mapNotNull { (face, photoId) -> find(face, photoId) }.map { it.id }
        if (rejected.isNotEmpty()) faceLock.mutex.withLock { faceDao.reject(rejected, id) }

        val rest = person.copy(faces = unscanned, restoredId = id).takeIf { unscanned.isNotEmpty() }
        return id to rest
    }

    private fun distance(row: FaceBoxRow, face: SavedFace): Double =
        hypot(((row.left + row.right) / 2 - face.cx).toDouble(), ((row.top + row.bottom) / 2 - face.cy).toDouble())

    /** Finds photos by album, name and size, or by a unique name and size if the album changed. */
    private class PhotoMatcher(rows: List<ProgressRow>) {
        private val byPath = rows.associateBy { Triple(it.relativePath.orEmpty(), it.displayName, it.size) }
        private val byName = rows.groupBy { it.displayName to it.size }.filterValues { it.size == 1 }.mapValues { it.value.single() }

        fun photoId(face: SavedFace): Long? =
            (byPath[Triple(face.path, face.name, face.size)] ?: byName[face.name to face.size])?.mediaStoreId
    }

    private fun loadPending(): List<SavedPerson> = runCatching {
        val file = pendingFile
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            SavedPerson(
                name = o.getString("name"),
                hidden = o.optBoolean("hidden"),
                faces = facesFrom(o.getJSONArray("faces")),
                notThem = facesFrom(o.optJSONArray("notThem") ?: JSONArray()),
                restoredId = if (o.has("restoredId")) o.getLong("restoredId") else null,
            )
        }
    }.getOrDefault(emptyList())

    private fun facesFrom(array: JSONArray): List<SavedFace> = (0 until array.length()).map { i ->
        val f = array.getJSONObject(i)
        SavedFace(f.getString("path"), f.getString("name"), f.getLong("size"), f.getInt("cx"), f.getInt("cy"))
    }

    private fun savePending(people: List<SavedPerson>) {
        val file = pendingFile
        if (people.isEmpty()) {
            file.delete()
            return
        }
        val array = JSONArray()
        people.forEach { person ->
            array.put(
                JSONObject()
                    .put("name", person.name)
                    .put("hidden", person.hidden)
                    .put("faces", facesTo(person.faces))
                    .put("notThem", facesTo(person.notThem))
                    .apply { person.restoredId?.let { put("restoredId", it) } },
            )
        }
        file.writeText(array.toString())
    }

    private fun facesTo(faces: List<SavedFace>): JSONArray = JSONArray().apply {
        faces.forEach { put(JSONObject().put("path", it.path).put("name", it.name).put("size", it.size).put("cx", it.cx).put("cy", it.cy)) }
    }

    private companion object {
        const val PENDING_FILE = "people_restore.json"

        /** How far apart, in 1/10,000 of the photo, a saved face and a found one can be. */
        const val MAX_CENTRE_DISTANCE = 400.0
    }
}
