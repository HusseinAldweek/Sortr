package com.sortr.desktop.data

import com.sortr.domain.faces.FaceMath
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The real models on a real face: found once, described the same way in a changed copy, and nothing in a plain picture. */
class FaceEngineTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val engine by lazy { FaceEngine.load().getOrThrow() }

    private fun astronaut(): BufferedImage = ImageIO.read(javaClass.getResource("/faces/astronaut.jpg"))

    private fun save(image: BufferedImage, name: String): File = File(temp.root, name).also { ImageIO.write(image, "jpeg", it) }

    @Test
    fun findsTheFaceAndRecognisesItInAMirroredSmallerCopy() {
        val original = assertNotNull(engine.scan(save(astronaut(), "a.jpg")))
        val face = original.faces.single()
        assertEquals(128, face.embedding.size)
        assertTrue(abs(FaceMath.norm(face.embedding) - 1f) < 1e-3)
        assertTrue(face.box.left in 0.3f..0.45f && face.box.right in 0.45f..0.6f, "box ${face.box}")

        // Mirrored and a little darker: still the same person.
        val source = astronaut()
        val copy = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        copy.createGraphics().apply {
            drawImage(source, AffineTransform(-1.0, 0.0, 0.0, 1.0, copy.width.toDouble(), 0.0), null)
            color = Color(0, 0, 0, 40)
            fillRect(0, 0, copy.width, copy.height)
            dispose()
        }
        val mirrored = assertNotNull(engine.scan(save(copy, "b.jpg"))).faces.single()
        val similarity = FaceMath.cosine(face.embedding, mirrored.embedding)
        assertTrue(similarity > FaceEngine.DEFAULT_THRESHOLD, "similarity $similarity")
    }

    @Test
    fun aPictureWithoutPeopleHasNoFaces() {
        val plain = BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB)
        plain.createGraphics().apply {
            color = Color(30, 120, 200)
            fillRect(0, 0, 640, 480)
            color = Color.ORANGE
            fillOval(200, 150, 200, 120)
            dispose()
        }
        assertTrue(assertNotNull(engine.scan(save(plain, "plain.jpg"))).faces.isEmpty())
    }

    @Test
    fun headAnglesFromLandmarks() {
        // Eyes level 40 px apart, nose centred 57% of the way down to the mouth: straight on.
        val straight = FaceEngine.angles(floatArrayOf(80f, 100f, 120f, 100f, 100f, 117.1f, 85f, 130f, 115f, 130f))
        assertTrue(abs(straight.yaw) < 1f && abs(straight.pitch) < 1f && abs(straight.roll) < 1f, "$straight")
        // Nose right under one eye: turned about 45°.
        val turned = FaceEngine.angles(floatArrayOf(80f, 100f, 120f, 100f, 120f, 117.1f, 85f, 130f, 115f, 130f))
        assertTrue(turned.yaw in 40f..50f, "$turned")
        // The same face tilted 30° keeps its yaw and pitch.
        val t = Math.toRadians(30.0)
        fun turn(x: Float, y: Float) = floatArrayOf((x * kotlin.math.cos(t) - y * kotlin.math.sin(t)).toFloat(), (x * kotlin.math.sin(t) + y * kotlin.math.cos(t)).toFloat())
        val points = listOf(80f to 100f, 120f to 100f, 100f to 117.1f, 85f to 130f, 115f to 130f).flatMap { (x, y) -> turn(x, y).toList() }
        val tilted = FaceEngine.angles(points.toFloatArray())
        assertTrue(abs(tilted.roll - 30f) < 1f && abs(tilted.yaw) < 1f && abs(tilted.pitch) < 1f, "$tilted")
    }
}
