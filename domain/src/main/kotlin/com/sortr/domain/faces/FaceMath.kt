package com.sortr.domain.faces

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Vector maths for face embeddings. */
object FaceMath {

    fun dot(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size) { "Embedding sizes differ: ${a.size} vs ${b.size}" }
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    fun norm(v: FloatArray): Float = sqrt(dot(v, v))

    /** Unit-length copy of [v]. A zero vector is returned unchanged. */
    fun l2Normalize(v: FloatArray): FloatArray {
        val length = norm(v)
        if (length == 0f) return v.copyOf()
        return FloatArray(v.size) { v[it] / length }
    }

    /** Cosine similarity in [-1, 1]; 0 if either vector is zero. Neither input needs to be normalised. */
    fun cosine(a: FloatArray, b: FloatArray): Float {
        val lengths = norm(a) * norm(b)
        if (lengths == 0f) return 0f
        return (dot(a, b) / lengths).coerceIn(-1f, 1f)
    }

    /** Little-endian float32 bytes, for storing embeddings as BLOBs. */
    fun encode(v: FloatArray): ByteArray =
        ByteBuffer.allocate(v.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asFloatBuffer().put(v) }.array()

    fun decode(bytes: ByteArray): FloatArray {
        require(bytes.size % 4 == 0) { "Embedding blob size ${bytes.size} isn't a multiple of 4" }
        val floats = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(floats.remaining()).also(floats::get)
    }

    /** A person's looks as one BLOB: how many, the length of each, then per look its face count and average. */
    fun encodeLooks(looks: List<Look>): ByteArray {
        val dimension = looks.firstOrNull()?.mean?.size ?: 0
        val buffer = ByteBuffer.allocate(8 + looks.size * (4 + dimension * 4)).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(looks.size).putInt(dimension)
        for (look in looks) {
            buffer.putInt(look.count)
            look.mean.forEach(buffer::putFloat)
        }
        return buffer.array()
    }

    /** The looks stored by [encodeLooks]; empty for null or damaged data. */
    fun decodeLooks(bytes: ByteArray?): List<Look> {
        if (bytes == null || bytes.size < 8) return emptyList()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val size = buffer.getInt()
        val dimension = buffer.getInt()
        if (size !in 0..MAX_STORED_LOOKS || dimension !in 0..MAX_DIMENSION || bytes.size != 8 + size * (4 + dimension * 4)) return emptyList()
        return List(size) {
            val count = buffer.getInt()
            Look(FloatArray(dimension) { buffer.getFloat() }, count)
        }
    }

    private const val MAX_STORED_LOOKS = 64
    private const val MAX_DIMENSION = 4096
}
