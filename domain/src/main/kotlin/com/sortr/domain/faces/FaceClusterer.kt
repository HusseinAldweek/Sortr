package com.sortr.domain.faces

/** One of a person's "looks" (an angle, an age, glasses or not): the average of similar faces. */
class Look(mean: FloatArray, count: Int) {
    var mean: FloatArray = mean.copyOf()
        private set
    var count: Int = count
        private set

    fun add(embedding: FloatArray, weight: Int = 1) {
        val n = count + weight
        for (i in mean.indices) mean[i] += (embedding[i] - mean[i]) * weight / n
        count = n
    }
}

/**
 * A person as the grouping sees them: the plain average of all their faces ([mean], not
 * re-normalised, so it can be updated exactly), plus up to [MAX_LOOKS] looks built from their
 * clear faces only. A face is compared with the average and with every look that has at least
 * [MIN_LOOK_FACES] faces, and the best match counts: someone photographed from the side, or
 * years apart, still matches the look that fits, while a single odd face can't pull strangers in.
 */
class Centroid(
    val personId: Long,
    mean: FloatArray,
    count: Int,
    looks: List<Look> = emptyList(),
) {
    var mean: FloatArray = mean.copyOf()
        private set
    var count: Int = count
        private set
    private val _looks = looks.map { Look(it.mean, it.count) }.toMutableList()
    val looks: List<Look> get() = _looks

    /** How much [embedding] looks like this person: the best of the average and the settled looks. */
    fun similarity(embedding: FloatArray): Float {
        var best = FaceMath.cosine(embedding, mean)
        for (look in _looks) {
            if (look.count >= MIN_LOOK_FACES) best = maxOf(best, FaceMath.cosine(embedding, look.mean))
        }
        return best
    }

    /** Adds a face. Only [FaceQuality.GOOD] faces shape the looks. */
    fun add(embedding: FloatArray, quality: FaceQuality = FaceQuality.GOOD) {
        val n = count + 1
        for (i in mean.indices) mean[i] += (embedding[i] - mean[i]) / n
        count = n
        if (quality == FaceQuality.GOOD) addToLooks(embedding, 1)
    }

    private fun addToLooks(embedding: FloatArray, weight: Int) {
        val nearest = _looks.maxByOrNull { FaceMath.cosine(embedding, it.mean) }
        when {
            nearest != null && FaceMath.cosine(embedding, nearest.mean) >= LOOK_JOIN -> nearest.add(embedding, weight)
            _looks.size < MAX_LOOKS -> _looks += Look(embedding, weight)
            else -> nearest!!.add(embedding, weight)
        }
    }

    /** Takes a member back out of the average. Returns false when nothing is left. */
    fun remove(embedding: FloatArray): Boolean {
        if (count <= 1) {
            count = 0
            return false
        }
        val n = count - 1
        for (i in mean.indices) mean[i] = (mean[i] * count - embedding[i]) / n
        count = n
        return true
    }

    fun absorb(other: Centroid) {
        val n = count + other.count
        if (n == 0) return
        for (i in mean.indices) mean[i] = (mean[i] * count + other.mean[i] * other.count) / n
        count = n
        other.looks.forEach { addToLooks(it.mean, it.count) }
    }

    companion object {
        const val MAX_LOOKS = 5

        /** A look needs this many faces before it's used for matching. */
        const val MIN_LOOK_FACES = 2

        /** Faces at least this alike share a look. */
        const val LOOK_JOIN = 0.75f

        fun of(personId: Long, embeddings: List<FloatArray>): Centroid =
            fromFaces(personId, embeddings.map { FaceSample(it, FaceQuality.GOOD) })

        /** Builds a person from their faces, clear ones first so the looks start from those. */
        fun fromFaces(personId: Long, faces: List<FaceSample>): Centroid {
            require(faces.isNotEmpty()) { "A centroid needs at least one face" }
            val ordered = faces.sortedBy { if (it.quality == FaceQuality.GOOD) 0 else 1 }
            val first = ordered.first()
            val centroid = Centroid(personId, first.embedding, 1)
            if (first.quality == FaceQuality.GOOD) centroid.addToLooks(first.embedding, 1)
            ordered.drop(1).forEach { centroid.add(it.embedding, it.quality) }
            return centroid
        }
    }
}

class FaceSample(
    val embedding: FloatArray,
    val quality: FaceQuality,
    /** The user said this face isn't this person, so it's never matched to them again. */
    val rejectedPersonId: Long? = null,
)

sealed interface Placement {
    val similarity: Float

    data class Existing(val personId: Long, override val similarity: Float) : Placement

    /** Starts a new person. [personId] is the temporary id given by [FaceClusterer.placeAll]. */
    data class NewPerson(val personId: Long, override val similarity: Float) : Placement

    /** Not confident enough: goes to "Unsorted faces". */
    data class Unsorted(override val similarity: Float) : Placement
}

/**
 * Incremental grouping by cosine similarity. Each face is compared with every person's average:
 * at or above [threshold] it joins the closest person and that average is updated; a little
 * below (within [unsureMargin]) it's left unsorted rather than guessed; clearly below, a good
 * face starts a new person. Weak faces never start a new person, to avoid clutter.
 */
class FaceClusterer(
    val threshold: Float,
    val unsureMargin: Float = DEFAULT_UNSURE_MARGIN,
) {
    init {
        require(threshold in -1f..1f) { "Threshold must be a cosine similarity" }
    }

    /** Decides where one face goes, without changing anything. */
    fun place(sample: FaceSample, centroids: Collection<Centroid>): Placement {
        var best: Centroid? = null
        var bestSimilarity = -1f
        for (centroid in centroids) {
            if (centroid.personId == sample.rejectedPersonId || centroid.count == 0) continue
            val similarity = centroid.similarity(sample.embedding)
            if (similarity > bestSimilarity) {
                best = centroid
                bestSimilarity = similarity
            }
        }
        return when {
            best != null && bestSimilarity >= threshold -> Placement.Existing(best.personId, bestSimilarity)
            sample.quality == FaceQuality.WEAK -> Placement.Unsorted(bestSimilarity)
            best != null && bestSimilarity >= threshold - unsureMargin -> Placement.Unsorted(bestSimilarity)
            else -> Placement.NewPerson(personId = 0, similarity = bestSimilarity)
        }
    }

    /**
     * Places [samples] in order, updating [centroids] as it goes. New people get negative
     * temporary ids (−1, −2, …) and are added to [centroids]. Good faces are placed first, so
     * people are seeded from the clearest pictures.
     */
    fun placeAll(samples: List<FaceSample>, centroids: MutableList<Centroid>): List<Placement> {
        var nextTempId = -1L
        val placements = arrayOfNulls<Placement>(samples.size)
        val order = samples.indices.sortedBy { if (samples[it].quality == FaceQuality.GOOD) 0 else 1 }
        for (index in order) {
            val sample = samples[index]
            val placement = when (val decision = place(sample, centroids)) {
                is Placement.Existing -> {
                    centroids.first { it.personId == decision.personId }.add(sample.embedding, sample.quality)
                    decision
                }
                is Placement.NewPerson -> {
                    val id = nextTempId--
                    centroids += Centroid.fromFaces(id, listOf(sample))
                    Placement.NewPerson(id, decision.similarity)
                }
                is Placement.Unsorted -> decision
            }
            placements[index] = placement
        }
        return placements.map { it!! }
    }

    /**
     * Groups everything again from scratch, in two passes so the order faces come in doesn't
     * matter. Pass one is [placeAll]. Then each new person is rebuilt from the faces it got, and
     * pass two moves every face to the person it now matches best, without changing anyone. A
     * face that matches nobody in pass two keeps its pass-one place. [centroids] holds the
     * people that stay as they are (the ones the user worked on); new people are added to it.
     */
    fun regroupAll(samples: List<FaceSample>, centroids: MutableList<Centroid>): List<Placement> {
        val first = placeAll(samples, centroids)
        val members = HashMap<Long, MutableList<FaceSample>>()
        first.forEachIndexed { index, placement ->
            val id = when (placement) {
                is Placement.NewPerson -> placement.personId
                is Placement.Existing -> placement.personId.takeIf { it < 0 }
                is Placement.Unsorted -> null
            } ?: return@forEachIndexed
            members.getOrPut(id) { mutableListOf() } += samples[index]
        }
        for (i in centroids.indices) {
            val faces = members[centroids[i].personId] ?: continue
            centroids[i] = Centroid.fromFaces(centroids[i].personId, faces)
        }
        return samples.mapIndexed { index, sample ->
            when (val placement = place(sample, centroids)) {
                is Placement.Existing -> when (val before = first[index]) {
                    // A face that started a person stays its seed when it fits there too.
                    is Placement.NewPerson -> if (before.personId == placement.personId) before else placement
                    else -> placement
                }
                else -> first[index]
            }
        }
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.6f
        const val DEFAULT_UNSURE_MARGIN = 0.08f
        const val MIN_THRESHOLD = 0.4f
        const val MAX_THRESHOLD = 0.85f
    }
}
