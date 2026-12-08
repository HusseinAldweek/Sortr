package com.sortr.desktop.data

import com.sortr.domain.faces.FaceMath
import com.sortr.domain.faces.FaceQuality
import com.sortr.domain.faces.FaceRules
import com.sortr.domain.faces.PixelBox
import com.sortr.domain.model.FaceBox
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.FaceDetectorYN
import org.opencv.objdetect.FaceRecognizerSF
import java.awt.image.BufferedImage
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A face found in a photo: where it is (fractions of the upright photo), how clear, and what it looks like. */
class FoundFace(val box: FaceBox, val quality: FaceQuality, val embedding: FloatArray, val sizePx: Int)

/** What a photo's faces were: [needsSmallPass] when the first look found two or more faces. */
class FaceScan(val faces: List<FoundFace>, val needsSmallPass: Boolean)

/** Head angles in degrees, from the five face landmarks. */
data class HeadAngles(val yaw: Float, val pitch: Float, val roll: Float)

/**
 * Finds faces with OpenCV's YuNet and describes each one with SFace (128 numbers), the same
 * way for every photo, so photos of one person end up close together. Both models come from
 * OpenCV's own model zoo and ship in the app folder; nothing is fetched while Sortr runs.
 * The grouping itself is the phone's (:domain).
 */
class FaceEngine private constructor(
    private val detector: FaceDetectorYN,
    private val recognizer: FaceRecognizerSF,
) {

    /** The faces in [file], or null if it can't be read. One photo at a time: OpenCV's objects aren't shared. */
    @Synchronized
    fun scan(file: File): FaceScan? {
        val photo = runCatching { ImageReading.readScaled(file, FIRST_SIDE) }.getOrNull() ?: return null
        val (faces, raw) = find(photo.image, FaceRules.MIN_FACE_PX)
        return FaceScan(faces, needsSmallPass = raw >= 2)
    }

    /**
     * "Include small faces": a closer look at a group photo, down to 48 px faces. Returns only
     * faces that don't overlap one of [known].
     */
    @Synchronized
    fun scanSmall(file: File, known: List<FaceBox>): List<FoundFace>? {
        val photo = runCatching { ImageReading.readScaled(file, SMALL_SIDE) }.getOrNull() ?: return null
        val (faces, _) = find(photo.image, FaceRules.SMALL_FACE_PX)
        val fresh = FaceRules.newFaces(faces.map { it.box.toUnits() }, known.map { it.toUnits() })
        return fresh.map { faces[it] }
    }

    /** Detects, checks and describes faces. Returns them with the number of raw detections. */
    private fun find(image: BufferedImage, minPx: Int): Pair<List<FoundFace>, Int> {
        val mat = toBgr(image)
        try {
            detector.inputSize = Size(image.width.toDouble(), image.height.toDouble())
            val rows = Mat()
            detector.detect(mat, rows)
            val detections = (0 until rows.rows()).map { i -> FloatArray(DETECTION_SIZE).also { rows.row(i).get(0, 0, it) } }
            val boxes = detections.map { PixelBox(it[0].toInt(), it[1].toInt(), (it[0] + it[2]).toInt(), (it[1] + it[3]).toInt()) }
            val found = FaceRules.distinctFaces(boxes).mapNotNull { index ->
                val d = detections[index]
                val angles = angles(d.copyOfRange(4, 14))
                val quality = FaceRules.classify(d[2].toInt(), d[3].toInt(), angles.yaw, angles.pitch, angles.roll, minPx)
                    ?: return@mapNotNull null
                describe(mat, rows.row(index), d, quality, image.width, image.height)
            }
            rows.release()
            return found to detections.size
        } finally {
            mat.release()
        }
    }

    private fun describe(mat: Mat, row: Mat, d: FloatArray, quality: FaceQuality, width: Int, height: Int): FoundFace? {
        val aligned = Mat()
        val feature = Mat()
        try {
            recognizer.alignCrop(mat, row, aligned)
            recognizer.feature(aligned, feature)
            val embedding = FloatArray(feature.total().toInt()).also { feature.get(0, 0, it) }
            if (embedding.isEmpty()) return null
            val box = FaceBox(
                left = (d[0] / width).coerceIn(0f, 1f),
                top = (d[1] / height).coerceIn(0f, 1f),
                right = ((d[0] + d[2]) / width).coerceIn(0f, 1f),
                bottom = ((d[1] + d[3]) / height).coerceIn(0f, 1f),
            )
            return FoundFace(box, FaceRules.withSharpness(quality, sharpness(aligned)), FaceMath.l2Normalize(embedding), minOf(d[2], d[3]).toInt())
        } finally {
            aligned.release()
            feature.release()
        }
    }

    /** The phone's face sharpness: Laplacian variance over brightness variance, on the 112 px face. */
    private fun sharpness(aligned: Mat): Double {
        val gray = Mat()
        val laplacian = Mat()
        try {
            Imgproc.cvtColor(aligned, gray, Imgproc.COLOR_BGR2GRAY)
            Imgproc.Laplacian(gray, laplacian, CvType.CV_64F)
            return FaceRules.relativeSharpness(variance(laplacian), variance(gray))
        } finally {
            gray.release()
            laplacian.release()
        }
    }

    private fun variance(mat: Mat): Double {
        val mean = MatOfDouble()
        val deviation = MatOfDouble()
        Core.meanStdDev(mat, mean, deviation)
        val sd = deviation.toArray().firstOrNull() ?: 0.0
        return sd * sd
    }

    companion object {
        private val log = Logger.getLogger("FaceEngine")

        /** The phone decodes at most 1280 px for faces, and 1920 px for the small-faces look. */
        const val FIRST_SIDE = 1280
        const val SMALL_SIDE = 1920

        private const val DETECTION_SIZE = 15
        private const val SCORE = 0.9f
        private const val NMS = 0.3f
        private const val TOP_K = 5000

        const val DETECTOR_FILE = "face_detection_yunet_2023mar.onnx"
        const val RECOGNIZER_FILE = "face_recognition_sface_2021dec.onnx"

        /**
         * SFace's own scale: OpenCV gives 0.363 as its "same person" line. Tried on 4,275 faces
         * of 1,664 people, 0.52 put 99.7% of grouped faces with the right person while keeping
         * most people in one group, so that's the default.
         */
        const val DEFAULT_THRESHOLD = 0.52f
        const val MIN_THRESHOLD = 0.40f
        const val MAX_THRESHOLD = 0.65f

        /** Where the models and OpenCV's library are: the app folder, or the build's copy in tests. */
        private fun folders(): List<File> {
            val app = System.getProperty("compose.application.resources.dir")?.let(::File)
            val test = System.getProperty("sortr.faceFiles")?.split('|')?.let { (root, os) -> listOf(File(root, "common"), File(root, os)) }
            return listOfNotNull(app) + test.orEmpty()
        }

        private fun find(name: String): File? = folders().map { File(it, name) }.firstOrNull { it.isFile }

        /** Loads OpenCV and the two models, or says why it couldn't. */
        fun load(): Result<FaceEngine> = runCatching {
            val native = folders().flatMap { it.listFiles()?.toList().orEmpty() }.firstOrNull { it.name.contains("opencv_java") }
                ?: error("OpenCV's library isn't in the app folder")
            System.load(native.absolutePath)
            val detectorFile = find("models/$DETECTOR_FILE") ?: error("The face detector model is missing")
            val recognizerFile = find("models/$RECOGNIZER_FILE") ?: error("The face recognizer model is missing")
            val detector = FaceDetectorYN.create(detectorFile.absolutePath, "", Size(320.0, 320.0), SCORE, NMS, TOP_K)
            val recognizer = FaceRecognizerSF.create(recognizerFile.absolutePath, "")
            FaceEngine(detector, recognizer)
        }.onFailure { log.log(Level.WARNING, "Face grouping is off", it) }

        /**
         * Head angles from YuNet's landmarks (right eye, left eye, nose, right and left mouth
         * corner, as x, y pairs). Roll is the tilt of the eye line. With that undone, yaw comes
         * from how far the nose sits off the middle of the eyes (half the eye distance ≈ 45°),
         * pitch from how far down it sits between the eyes and the mouth (0.57 on straight-on
         * faces). Measured on LFW, where most faces are within ±20° both ways.
         */
        fun angles(landmarks: FloatArray): HeadAngles {
            val (rx, ry, lx, ly, nx, ny) = landmarks
            val mouthX = (landmarks[6] + landmarks[8]) / 2
            val mouthY = (landmarks[7] + landmarks[9]) / 2
            val roll = Math.toDegrees(atan2((ly - ry).toDouble(), (lx - rx).toDouble()))
            val eyes = hypot((lx - rx).toDouble(), (ly - ry).toDouble()).coerceAtLeast(1.0)
            val midX = (rx + lx) / 2.0
            val midY = (ry + ly) / 2.0
            val turn = Math.toRadians(-roll)
            fun upright(x: Double, y: Double): Pair<Double, Double> {
                val dx = x - midX
                val dy = y - midY
                return (dx * cos(turn) - dy * sin(turn)) to (dx * sin(turn) + dy * cos(turn))
            }
            val (noseX, noseY) = upright(nx.toDouble(), ny.toDouble())
            val (_, mouth) = upright(mouthX.toDouble(), mouthY.toDouble())
            val yaw = noseX / (eyes / 2) * YAW_PER_HALF_EYES
            val pitch = if (abs(mouth) < 1e-3) 0.0 else (noseY / mouth - STRAIGHT_NOSE) * PITCH_PER_UNIT
            return HeadAngles(yaw.toFloat(), pitch.toFloat(), roll.toFloat())
        }

        private const val YAW_PER_HALF_EYES = 45.0
        private const val STRAIGHT_NOSE = 0.57
        private const val PITCH_PER_UNIT = 200.0

        private operator fun FloatArray.component6() = this[5]

        /** A box in 1/10,000 of the photo, for comparing boxes found at different sizes. */
        private fun FaceBox.toUnits() = PixelBox((left * UNITS).toInt(), (top * UNITS).toInt(), (right * UNITS).toInt(), (bottom * UNITS).toInt())

        private const val UNITS = 10_000

        private fun toBgr(image: BufferedImage): Mat {
            val w = image.width
            val h = image.height
            val rgb = image.getRGB(0, 0, w, h, null, 0, w)
            val bytes = ByteArray(w * h * 3)
            for (i in rgb.indices) {
                val p = rgb[i]
                bytes[i * 3] = (p and 0xFF).toByte()
                bytes[i * 3 + 1] = ((p shr 8) and 0xFF).toByte()
                bytes[i * 3 + 2] = ((p shr 16) and 0xFF).toByte()
            }
            return Mat(h, w, CvType.CV_8UC3).apply { put(0, 0, bytes) }
        }
    }
}
