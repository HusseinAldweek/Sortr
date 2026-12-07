package com.sortr.data.faces

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.sortr.data.analysis.VideoFrames
import com.sortr.data.db.BOX_SCALE
import com.sortr.domain.analysis.BlurMeter
import com.sortr.domain.analysis.VideoSimilarity
import com.sortr.domain.faces.FaceAlignment
import com.sortr.domain.faces.FaceClusterer
import com.sortr.domain.faces.FaceQuality
import com.sortr.domain.faces.FaceRules
import com.sortr.domain.faces.PixelBox
import com.sortr.domain.faces.Point
import com.sortr.domain.faces.Similarity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/** A face found in a photo, ready to be grouped. Box units are 1/[BOX_SCALE] of the photo. */
class DetectedFace(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val embedding: FloatArray,
    val quality: FaceQuality,
    /** For a face found in a video: the time of the frame, so its picture can be cut out again. */
    val frameMs: Long? = null,
    /** Width in pixels of the image it was found in; used to prefer larger faces. */
    val sizePx: Int = 0,
)

/**
 * Photo → faces: decode a downscaled copy, detect faces with ML Kit's bundled (offline)
 * detector, drop faces that are too small or turned away, line each one up by its eyes, and
 * embed it with MobileFaceNet. Videos: the same on a few frames, keeping one face per person.
 */
@Singleton
class FaceAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val model: FaceModel,
    private val frames: VideoFrames,
) {
    private val detector: FaceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setMinFaceSize(MIN_FACE_FRACTION)
                .build(),
        )
    }

    /** For the second, closer look at group photos: smaller faces too. */
    private val smallDetector: FaceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setMinFaceSize(SMALL_FACE_FRACTION)
                .build(),
        )
    }

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /**
     * Blocking; call off the main thread. A photo that can't be read or analysed yields no
     * faces, but a broken model throws so the photo isn't wrongly marked as scanned.
     */
    fun analyze(uri: Uri): List<DetectedFace> {
        val embedder = model.embedder()
        val bitmap = decode(uri) ?: return emptyList()
        try {
            return analyzeBitmap(bitmap, embedder, frameMs = null, source = uri)
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * "Include small faces": looks at a group photo again in a bigger copy ([SMALL_MAX_SIDE]),
     * down to [FaceRules.SMALL_FACE_PX], and returns only faces that aren't among [known]
     * (boxes in 1/[BOX_SCALE] units).
     */
    fun analyzeSmall(uri: Uri, known: List<PixelBox>): List<DetectedFace> {
        val embedder = model.embedder()
        val bitmap = decode(uri, SMALL_MAX_SIDE) ?: return emptyList()
        try {
            val all = analyzeBitmap(bitmap, embedder, frameMs = null, source = uri, detector = smallDetector, minPx = FaceRules.SMALL_FACE_PX)
            val boxes = all.map { PixelBox(it.left, it.top, it.right, it.bottom) }
            return FaceRules.newFaces(boxes, known).map { all[it] }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Faces in a video, from frames at 10%, 50% and 90% of the way through. Someone seen in
     * several frames counts once, with their clearest face.
     */
    fun analyzeVideo(uri: Uri, durationMs: Long?): List<DetectedFace> {
        val embedder = model.embedder()
        val stills = frames.read(uri, durationMs, VideoSimilarity.FRAME_POINTS, MAX_SIDE)
        val found = try {
            stills.flatMap { analyzeBitmap(it.bitmap, embedder, it.timeMs, uri) }
        } finally {
            stills.forEach { it.bitmap.recycle() }
        }
        return FaceRules.onePerPerson(
            embeddings = found.map { it.embedding },
            qualities = found.map { it.quality },
            sizes = found.map { it.sizePx },
            samePerson = FaceClusterer.DEFAULT_THRESHOLD,
        ).map { found[it] }
    }

    private fun analyzeBitmap(
        bitmap: Bitmap,
        embedder: FaceEmbedder,
        frameMs: Long?,
        source: Uri,
        detector: FaceDetector = this.detector,
        minPx: Int = FaceRules.MIN_FACE_PX,
    ): List<DetectedFace> {
        val faces = try {
            Tasks.await(detector.process(InputImage.fromBitmap(bitmap, 0)))
        } catch (e: Exception) {
            Log.w(TAG, "Face detection failed for $source", e)
            return emptyList()
        }
        val boxes = faces.map { PixelBox(it.boundingBox.left, it.boundingBox.top, it.boundingBox.right, it.boundingBox.bottom) }
        return FaceRules.distinctFaces(boxes).mapNotNull { analyzeFace(bitmap, faces[it], embedder, frameMs, minPx) }
    }

    private fun analyzeFace(bitmap: Bitmap, face: Face, embedder: FaceEmbedder, frameMs: Long?, minPx: Int): DetectedFace? {
        val box = face.boundingBox
        val quality = FaceRules.classify(
            widthPx = box.width(),
            heightPx = box.height(),
            yaw = face.headEulerAngleY,
            pitch = face.headEulerAngleX,
            roll = face.headEulerAngleZ,
            minPx = minPx,
        ) ?: return null

        val size = embedder.inputSize
        val eyes = listOfNotNull(
            face.getLandmark(FaceLandmark.LEFT_EYE)?.position,
            face.getLandmark(FaceLandmark.RIGHT_EYE)?.position,
        ).sortedBy { it.x }
        val transform = if (eyes.size == 2 && eyes[1].x - eyes[0].x > 1f) {
            FaceAlignment.eyesToTemplate(Point(eyes[0].x, eyes[0].y), Point(eyes[1].x, eyes[1].y), size)
        } else {
            FaceAlignment.boxToCrop(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat(), size)
        }

        val crop = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        var sharpness = 0.0
        val embedding = try {
            Canvas(crop).apply {
                drawColor(Color.BLACK)
                drawBitmap(bitmap, transform.toMatrix(), paint)
            }
            sharpness = sharpness(crop)
            embedder.embed(crop)
        } finally {
            crop.recycle()
        }

        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        fun scaleX(x: Int) = (x / w * BOX_SCALE).roundToInt().coerceIn(0, BOX_SCALE)
        fun scaleY(y: Int) = (y / h * BOX_SCALE).roundToInt().coerceIn(0, BOX_SCALE)
        return DetectedFace(
            left = scaleX(box.left),
            top = scaleY(box.top),
            right = scaleX(box.right),
            bottom = scaleY(box.bottom),
            embedding = embedding,
            quality = FaceRules.withSharpness(quality, sharpness),
            frameMs = frameMs,
            sizePx = box.width(),
        )
    }

    /** Sharpness of the face picture the model sees, for the quality gate. */
    private fun sharpness(crop: Bitmap): Double {
        val pixels = IntArray(crop.width * crop.height)
        crop.getPixels(pixels, 0, crop.width, 0, 0, crop.width, crop.height)
        val gray = IntArray(pixels.size) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }
        // The middle only: the edges can be black where the face was near the photo's border.
        val w = crop.width
        val h = crop.height
        val x0 = w / 7
        val y0 = h / 7
        val x1 = w * 6 / 7
        val y1 = h * 6 / 7
        var sum = 0.0
        var sumOfSquares = 0.0
        for (y in y0 until y1) for (x in x0 until x1) {
            val v = gray[y * w + x].toDouble()
            sum += v
            sumOfSquares += v * v
        }
        val n = (x1 - x0) * (y1 - y0)
        val brightnessVariance = sumOfSquares / n - (sum / n) * (sum / n)
        val edges = BlurMeter.laplacianVariance(gray, w, h, x0 = x0, y0 = y0, x1 = x1, y1 = y1)
        return FaceRules.relativeSharpness(edges, brightnessVariance).also { Log.v(TAG, "Face sharpness $it") }
    }

    /** A software ARGB copy at most [MAX_SIDE] pixels on its longest side, with EXIF rotation applied. */
    private fun decode(uri: Uri, maxSide: Int = MAX_SIDE): Bitmap? = try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false).also { bitmap.recycle() }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't decode $uri", e)
        null
    }

    private fun Similarity.toMatrix() = Matrix().apply { setValues(floatArrayOf(a, -b, tx, b, a, ty, 0f, 0f, 1f)) }

    private companion object {
        const val TAG = "FaceAnalyzer"
        /** Longest side of the copy faces are detected in. */
        const val MAX_SIDE = 1280
        /** Faces below 80 px in a 1280 px image are dropped anyway; don't ask ML Kit for them. */
        const val MIN_FACE_FRACTION = 0.05f

        /** The second look at group photos: a bigger copy, and faces down to 48 px in it. */
        const val SMALL_MAX_SIDE = 1920
        const val SMALL_FACE_FRACTION = 0.02f
    }
}
