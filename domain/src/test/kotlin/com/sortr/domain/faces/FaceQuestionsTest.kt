package com.sortr.domain.faces

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FaceQuestionsTest {

    private fun at(degrees: Double): FloatArray {
        val r = Math.toRadians(degrees)
        return floatArrayOf(cos(r).toFloat(), sin(r).toFloat(), 0f, 0f)
    }

    private fun person(id: Long, degrees: Double) = Centroid.fromFaces(id, List(3) { FaceSample(at(degrees), FaceQuality.GOOD) })
    private fun face(id: Long, degrees: Double, rejected: Long? = null) = OpenFace(id, FaceSample(at(degrees), FaceQuality.GOOD, rejected))

    @Test
    fun `faces that nearly match someone are asked about, closest first`() {
        val people = listOf(person(1, 0.0), person(2, 180.0))
        // cos 55° ≈ 0.57 and cos 62° ≈ 0.47 are within 0.16 of 0.6; cos 80° ≈ 0.17 isn't.
        val picks = FaceQuestions.isThis(listOf(face(10, 62.0), face(11, 55.0), face(12, 80.0)), people, threshold = 0.6f, limit = 10)
        assertEquals(listOf(11L, 10L), picks.map { it.faceId })
        assertTrue(picks.all { it.personId == 1L })
    }

    @Test
    fun `a face isn't suggested for someone it was taken away from`() {
        val picks = FaceQuestions.isThis(listOf(face(10, 55.0, rejected = 1)), listOf(person(1, 0.0)), threshold = 0.6f, limit = 10)
        assertTrue(picks.isEmpty())
    }

    @Test
    fun `one person doesn't take every question`() {
        val faces = List(9) { face(it.toLong(), 50.0) }
        val picks = FaceQuestions.isThis(faces, listOf(person(1, 0.0)), threshold = 0.6f, limit = 20)
        assertEquals(FaceQuestions.PER_PERSON, picks.size)
    }

    @Test
    fun `people who look alike are asked about, unless the user said they're different`() {
        val people = listOf(person(1, 0.0), person(2, 50.0), person(3, 150.0))
        // cos 50° ≈ 0.64: above 0.6 − 0.08.
        assertEquals(listOf(SamePersonPick(1, 2, FaceQuestions.similarity(people[0], people[1]))), FaceQuestions.samePerson(people, emptySet(), 0.6f, 10))
        assertTrue(FaceQuestions.samePerson(people, setOf(1L to 2L), 0.6f, 10).isEmpty())
    }
}
