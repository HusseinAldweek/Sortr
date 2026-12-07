package com.sortr.data.faces

import com.sortr.data.db.FaceDao
import com.sortr.data.db.FaceVectorRow
import com.sortr.data.db.PersonEntity
import com.sortr.domain.faces.Centroid
import com.sortr.domain.faces.FaceMath
import com.sortr.domain.faces.FaceQuality
import com.sortr.domain.faces.FaceSample

/** Loading and saving people as the grouping sees them (average plus looks). Call under the face lock. */
internal object PersonCentroids {

    fun sample(row: FaceVectorRow) = FaceSample(FaceMath.decode(row.embedding), quality(row.quality), row.rejectedPersonId)

    fun quality(ordinal: Int) = FaceQuality.entries.getOrElse(ordinal) { FaceQuality.WEAK }

    /**
     * Every person. People saved before looks existed get theirs worked out from their faces
     * now, once.
     */
    suspend fun loadAll(faceDao: FaceDao): MutableList<Centroid> = faceDao.centroids().mapNotNull { row ->
        if (row.looks == null && row.faceCount > 0) {
            rebuild(faceDao, row.id)
        } else {
            Centroid(row.id, FaceMath.decode(row.averageEmbedding), row.faceCount, FaceMath.decodeLooks(row.looks))
        }
    }.toMutableList()

    /**
     * Works a person out again from the faces they have now, and saves it. Deletes the person
     * and returns null when no faces are left.
     */
    suspend fun rebuild(faceDao: FaceDao, personId: Long): Centroid? {
        val members = faceDao.faceVectorsOf(personId)
        if (members.isEmpty()) {
            faceDao.deletePeople(listOf(personId))
            return null
        }
        return Centroid.fromFaces(personId, members.map(::sample)).also { save(faceDao, it) }
    }

    suspend fun save(faceDao: FaceDao, centroid: Centroid) =
        faceDao.updateCentroid(centroid.personId, FaceMath.encode(centroid.mean), centroid.count, FaceMath.encodeLooks(centroid.looks))

    /** A new person row for [centroid]; returns its id. */
    suspend fun insert(faceDao: FaceDao, centroid: Centroid, pinned: Boolean = false): Long = faceDao.insertPerson(
        PersonEntity(
            name = null,
            averageEmbedding = FaceMath.encode(centroid.mean),
            coverFaceId = null,
            faceCount = centroid.count,
            pinned = pinned,
            looks = FaceMath.encodeLooks(centroid.looks),
        ),
    )
}
