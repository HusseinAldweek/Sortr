package com.sortr.data.analysis

import android.util.Log
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.sortr.data.db.SortrDatabase
import com.sortr.domain.analysis.VideoSimilarity
import com.sortr.domain.model.AnalysisProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * Works through photos that haven't been checked for duplicates and blur yet, then videos that
 * haven't been checked for near-identical copies, a batch at a time. Each batch is saved as soon
 * as it's done, so stopping loses at most one batch.
 */
@Singleton
class PhotoAnalysisIndexer @Inject constructor(
    private val db: SortrDatabase,
    private val analyzer: PhotoAnalyzer,
    private val frames: VideoFrames,
) {
    private val libraryDao = db.libraryDao()
    private val analysisDispatcher = Dispatchers.Default.limitedParallelism(PARALLEL_PHOTOS)

    // Video decoding mostly runs in Android's media service; two at a time is plenty.
    private val videoDispatcher = Dispatchers.IO.limitedParallelism(2)

    suspend fun progress(): AnalysisProgress =
        libraryDao.analysisProgress().let { AnalysisProgress(analysed = it.analysed, total = it.total) }

    /** Analyses the next batch. Returns how many photos it handled; 0 means everything is done. */
    suspend fun analyseNextBatch(batchSize: Int = BATCH_SIZE): Int {
        val photos = libraryDao.unanalysed(batchSize)
        if (photos.isEmpty()) return analyseNextVideos()
        // Several photos at once: each one is mostly decoding, which runs well side by side.
        val results = coroutineScope {
            photos.map { photo ->
                async(analysisDispatcher) {
                    coroutineContext.ensureActive()
                    photo to analyzer.analyze(photo.uri.toUri())
                }
            }.awaitAll()
        }
        db.withTransaction {
            results.forEach { (photo, result) ->
                // Photos that can't be read get −1 so they aren't retried forever or flagged as blurry or plain.
                libraryDao.setAnalysis(
                    photo.mediaStoreId, result?.hash,
                    result?.sharpness?.score ?: UNREADABLE, result?.sharpness?.detail ?: UNREADABLE,
                    result?.exposure ?: UNREADABLE,
                )
                // Without a MediaStore capture date the photo was filed under the day it was
                // added to the phone. Its own date wins when it's clearly different; a real
                // MediaStore date is never more than a time-zone difference away from it.
                // Photos read from hidden folders arrive without a size.
                if (result != null && photo.width == 0 && result.width > 0) {
                    libraryDao.setDimensions(photo.mediaStoreId, result.width, result.height)
                }
                val exifDate = result?.exifDateTaken
                if (exifDate != null && abs(exifDate - photo.dateTaken) > DATE_TOLERANCE_MS) {
                    libraryDao.setDateTaken(photo.mediaStoreId, exifDate)
                }
            }
        }
        Log.d(TAG, "Analysed ${photos.size} photos")
        return photos.size
    }

    /** Hashes a few frames of each of the next videos. Returns how many it handled. */
    private suspend fun analyseNextVideos(): Int {
        val videos = libraryDao.unanalysedVideos(VIDEO_BATCH_SIZE)
        if (videos.isEmpty()) return 0
        val results = coroutineScope {
            videos.map { video ->
                async(videoDispatcher) {
                    coroutineContext.ensureActive()
                    val stills = frames.read(video.uri.toUri(), video.durationMs, VideoSimilarity.FRAME_POINTS, FRAME_SIDE)
                    val hashes = try {
                        stills.map { analyzer.hash(it.bitmap) }
                    } finally {
                        stills.forEach { it.bitmap.recycle() }
                    }
                    // Unreadable videos (or ones missing a frame) get "" so they aren't retried forever.
                    video.mediaStoreId to if (hashes.size == VideoSimilarity.FRAME_POINTS.size) VideoSimilarity.encode(hashes) else ""
                }
            }.awaitAll()
        }
        db.withTransaction { results.forEach { (id, hashes) -> libraryDao.setVideoHashes(id, hashes) } }
        Log.d(TAG, "Analysed ${videos.size} videos")
        return videos.size
    }

    private companion object {
        const val TAG = "PhotoAnalysis"
        const val BATCH_SIZE = 48
        const val VIDEO_BATCH_SIZE = 8

        /** Frames only need to be big enough for the 9×8 hash. */
        const val FRAME_SIDE = 256

        /** Up to four photos at once, leaving the phone's other cores free. */
        val PARALLEL_PHOTOS = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
        const val UNREADABLE = -1.0
        const val DATE_TOLERANCE_MS = 26L * 60 * 60 * 1000
    }
}
