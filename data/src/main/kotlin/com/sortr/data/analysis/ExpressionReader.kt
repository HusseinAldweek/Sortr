package com.sortr.data.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.sortr.domain.analysis.BestShot
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Reads how good the faces in a photo look (eyes open, smiling) with ML Kit's bundled, offline
 * face detector. Works without the face-grouping model.
 */
@Singleton
class ExpressionReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val detector: FaceDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(MIN_FACE_FRACTION)
                .build(),
        )
    }

    /**
     * [BestShot.photoScore] of the photo's main faces: faces much smaller than the biggest one
     * (people passing in the background) don't count. −1 when there are no faces; null when the
     * photo can't be read. Blocking; call off the main thread.
     */
    fun read(uri: Uri): Double? {
        val bitmap = decode(uri) ?: return null
        return try {
            val faces = Tasks.await(detector.process(InputImage.fromBitmap(bitmap, 0)))
            val largest = faces.maxOfOrNull { it.boundingBox.width() } ?: 0
            BestShot.photoScore(
                faces.filter { it.boundingBox.width() * MAIN_FACE_RATIO >= largest }
                    .map { BestShot.faceScore(it.leftEyeOpenProbability, it.rightEyeOpenProbability, it.smilingProbability) },
            )
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read faces in $uri", e)
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun decode(uri: Uri): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't decode $uri", e)
        null
    }

    private companion object {
        const val TAG = "ExpressionReader"
        const val MAX_SIDE = 960
        const val MIN_FACE_FRACTION = 0.08f

        /** Faces under a third of the biggest face's width are in the background. */
        const val MAIN_FACE_RATIO = 3
    }
}
