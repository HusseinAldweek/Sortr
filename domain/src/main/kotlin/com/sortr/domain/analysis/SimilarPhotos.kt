package com.sortr.domain.analysis

/** A photo's fingerprints for finding similar ones. [vector] is null until the image model has read it. */
class SimilarCandidate(val id: Long, val hash: Long, val vector: ByteArray?, val dateTaken: Long)

/**
 * Similar photos, from two signals:
 *
 * - **Copies:** perceptual hashes within [DuplicateFinder.DEFAULT_MAX_DISTANCE] bits (resized,
 *   recompressed or lightly edited copies), as long as the image model doesn't see different
 *   things in them. That keeps apart pictures that only share a layout, such as the same drawing
 *   in other colours.
 * - **Same scene:** photos taken within [SAME_SCENE_WINDOW_MS] of each other whose content is
 *   very close, such as a burst where the subject moved, even though their hashes differ.
 *
 * Photos the model hasn't read yet are grouped by hash alone, as before.
 */
object SimilarPhotos {

    /**
     * A hash match is a copy unless the content is less alike than this. Tuned on test photos:
     * 93% of copy and burst pairs whose hashes matched scored at least this, while more than
     * half of the recoloured drawings that matched by hash scored below it.
     */
    const val COPY_MIN_SIMILARITY = 0.75

    /**
     * Photos taken this close together count as one scene when their content is this alike.
     * Tuned on test photos: shifted, turned or relit copies of a photo scored 0.82 to 0.99,
     * unrelated photos mostly under 0.3.
     */
    const val SAME_SCENE_MIN_SIMILARITY = 0.85
    const val SAME_SCENE_WINDOW_MS = 5L * 60 * 1000

    /** In a long run of photos with the same time (a restored backup), only this many neighbours are compared. */
    private const val MAX_NEIGHBOURS = 200

    /** Groups of two or more ids, each in input order; groups ordered by their first member. */
    fun groups(photos: List<SimilarCandidate>): List<List<Long>> {
        if (photos.size < 2) return emptyList()
        val sets = UnionFind(photos.size)
        val hashes = LongArray(photos.size) { photos[it].hash }
        DuplicateFinder.forEachClosePair(hashes, DuplicateFinder.DEFAULT_MAX_DISTANCE) { i, j ->
            val a = photos[i].vector
            val b = photos[j].vector
            if (!ContentVectors.isUsable(a) || !ContentVectors.isUsable(b) ||
                ContentVectors.similarity(a!!, b!!) >= COPY_MIN_SIMILARITY
            ) {
                sets.union(i, j)
            }
        }

        val withVectors = photos.indices.filter { ContentVectors.isUsable(photos[it].vector) }.sortedBy { photos[it].dateTaken }
        for (x in withVectors.indices) {
            val i = withVectors[x]
            val end = minOf(withVectors.size, x + 1 + MAX_NEIGHBOURS)
            for (y in x + 1 until end) {
                val j = withVectors[y]
                if (photos[j].dateTaken - photos[i].dateTaken > SAME_SCENE_WINDOW_MS) break
                if (sets.find(i) == sets.find(j)) continue
                if (ContentVectors.similarity(photos[i].vector!!, photos[j].vector!!) >= SAME_SCENE_MIN_SIMILARITY) sets.union(i, j)
            }
        }

        return photos.indices
            .groupBy { sets.find(it) }
            .values
            .filter { it.size >= 2 }
            .sortedBy { it.first() }
            .map { members -> members.map { photos[it].id } }
    }
}
