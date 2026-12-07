package com.sortr.domain.analysis

class HashedPhoto(val id: Long, val hash: Long)

/** What decides which copy in a group of duplicates is worth keeping. */
data class DuplicateCandidate(
    val id: Long,
    val pixels: Long,
    val sharpness: Double?,
    val sizeBytes: Long,
    val dateTaken: Long,
    /** How good the faces look (see [BestShot.faceScore]); −1 for no faces, null if not checked. */
    val faces: Double? = null,
    /** 0–1 (see [Exposure]); null or −1 if not known. */
    val exposure: Double? = null,
)

/**
 * Groups photos whose hashes are at most [maxDistance] bits apart, and union-find joins chains of
 * neighbours into groups.
 *
 * Neighbours are found by splitting each 64-bit hash into maxDistance + 1 blocks: two hashes at
 * most maxDistance bits apart can't differ in every block, so they match exactly in at least one.
 * Sorting by each block in turn puts such pairs next to each other, and only photos that share a
 * block are compared. At 30,000 photos this takes milliseconds, where a BK-tree took minutes.
 */
object DuplicateFinder {

    const val DEFAULT_MAX_DISTANCE = 6

    /** Groups of two or more ids, each in input order; groups ordered by their first member. */
    fun groups(photos: List<HashedPhoto>, maxDistance: Int = DEFAULT_MAX_DISTANCE): List<List<Long>> {
        if (photos.size < 2) return emptyList()
        require(maxDistance in 0..63) { "maxDistance must be 0..63" }
        require(photos.size <= INDEX_MASK) { "Too many photos" }
        val hashes = LongArray(photos.size) { photos[it].hash }
        val sets = UnionFind(photos.size)
        // More blocks than maxDistance + 1 is still correct; at least 2 keeps a block within 32 bits.
        val blocks = maxOf(2, maxDistance + 1)
        val keys = LongArray(photos.size)
        var bit = 0
        for (block in 0 until blocks) {
            // Blocks as even as possible: 64 bits over 7 blocks gives 10, 9, 9, 9, 9, 9, 9.
            val width = 64 / blocks + if (block < 64 % blocks) 1 else 0
            val mask = (1L shl width) - 1
            for (i in hashes.indices) keys[i] = (((hashes[i] ushr bit) and mask) shl INDEX_BITS) or i.toLong()
            keys.sort()
            var runStart = 0
            while (runStart < keys.size) {
                val value = keys[runStart] ushr INDEX_BITS
                var runEnd = runStart + 1
                while (runEnd < keys.size && keys[runEnd] ushr INDEX_BITS == value) runEnd++
                for (a in runStart until runEnd - 1) {
                    val i = (keys[a] and INDEX_MASK).toInt()
                    for (b in a + 1 until runEnd) {
                        val j = (keys[b] and INDEX_MASK).toInt()
                        if (PerceptualHash.distance(hashes[i], hashes[j]) <= maxDistance) sets.union(i, j)
                    }
                }
                runStart = runEnd
            }
            bit += width
        }
        return photos.indices
            .groupBy { sets.find(it) }
            .values
            .filter { it.size >= 2 }
            .sortedBy { it.first() }
            .map { members -> members.map { photos[it].id } }
    }

    /**
     * The copy to keep. A smaller copy (more than 10% fewer pixels) never wins over a full-size
     * one. Among the full-size ones, the best shot ([BestShot.quality]: sharp, eyes open,
     * smiling, well exposed), then the most pixels, the largest file, and the oldest (usually
     * the original rather than a re-saved copy).
     */
    fun pickBest(candidates: List<DuplicateCandidate>): Long {
        require(candidates.isNotEmpty()) { "No candidates" }
        val most = candidates.maxOf { it.pixels }
        val fullSize = candidates.filter { it.pixels * 10 >= most * 9 }
        val sharpest = fullSize.maxOf { (it.sharpness ?: 0.0).coerceAtLeast(0.0) }
        val withFaces = fullSize.any { (it.faces ?: -1.0) >= 0 }
        return fullSize.maxWith(
            compareBy<DuplicateCandidate> { BestShot.quality(it, sharpest, withFaces) }
                .thenBy { it.pixels }
                .thenBy { it.sizeBytes }
                .thenByDescending { it.dateTaken },
        ).id
    }

    private class UnionFind(size: Int) {
        private val parent = IntArray(size) { it }

        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) root = parent[root]
            var node = x
            while (parent[node] != root) {
                val next = parent[node]
                parent[node] = root
                node = next
            }
            return root
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[maxOf(ra, rb)] = minOf(ra, rb)
        }
    }

    /** Photo indexes take the low 24 bits of a sort key (up to 16 million photos); block values sit above. */
    private const val INDEX_BITS = 24
    private const val INDEX_MASK = (1L shl INDEX_BITS) - 1
}
