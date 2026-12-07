package com.sortr.domain.faces

/** A face that could be asked about: "Is this…?" */
class OpenFace(val faceId: Long, val sample: FaceSample)

data class IsThisPick(val faceId: Long, val personId: Long, val similarity: Float)

data class SamePersonPick(val first: Long, val second: Long, val similarity: Float)

/**
 * Picks the questions worth asking: faces that nearly matched someone, and people who nearly
 * look like one person. Closest calls first, since an answer there helps most.
 */
object FaceQuestions {

    /** Faces down to this far below the grouping threshold are asked about. */
    const val IS_THIS_RANGE = 0.16f

    /** People this close to the threshold are asked about. */
    const val SAME_PERSON_RANGE = 0.08f

    /** At most this many "Is this…?" questions about the same person in one go. */
    const val PER_PERSON = 5

    fun isThis(faces: List<OpenFace>, people: List<Centroid>, threshold: Float, limit: Int): List<IsThisPick> {
        val picks = faces.mapNotNull { face ->
            people.asSequence()
                .filter { it.personId != face.sample.rejectedPersonId && it.count > 0 }
                .map { IsThisPick(face.faceId, it.personId, it.similarity(face.sample.embedding)) }
                .maxByOrNull { it.similarity }
                ?.takeIf { it.similarity >= threshold - IS_THIS_RANGE }
        }
        val perPerson = HashMap<Long, Int>()
        val chosen = mutableListOf<IsThisPick>()
        for (pick in picks.sortedByDescending { it.similarity }) {
            if (chosen.size == limit) break
            val asked = perPerson[pick.personId] ?: 0
            if (asked >= PER_PERSON) continue
            perPerson[pick.personId] = asked + 1
            chosen += pick
        }
        return chosen
    }

    /** Pairs of people at least nearly as alike as one person's faces, except pairs in [apart]. */
    fun samePerson(people: List<Centroid>, apart: Set<Pair<Long, Long>>, threshold: Float, limit: Int): List<SamePersonPick> {
        val picks = mutableListOf<SamePersonPick>()
        for (i in people.indices) {
            for (j in i + 1 until people.size) {
                val a = people[i]
                val b = people[j]
                val key = minOf(a.personId, b.personId) to maxOf(a.personId, b.personId)
                if (key in apart) continue
                val similarity = similarity(a, b)
                if (similarity >= threshold - SAME_PERSON_RANGE) picks += SamePersonPick(a.personId, b.personId, similarity)
            }
        }
        return picks.sortedByDescending { it.similarity }.take(limit)
    }

    /** How alike two people are: their closest pair of average or settled looks. */
    fun similarity(a: Centroid, b: Centroid): Float {
        var best = -1f
        for (x in a.matchVectors()) for (y in b.matchVectors()) best = maxOf(best, FaceMath.cosine(x, y))
        return best
    }

    private fun Centroid.matchVectors(): List<FloatArray> =
        listOf(mean) + looks.filter { it.count >= Centroid.MIN_LOOK_FACES }.map { it.mean }
}
