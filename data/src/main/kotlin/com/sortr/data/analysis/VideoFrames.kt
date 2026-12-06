package com.sortr.data.analysis

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** One still from a video, with the time it was asked for. */
class VideoFrame(val timeMs: Long, val bitmap: Bitmap)

/**
 * Reads stills from videos on the phone with Android's own decoder. Frames come from the
 * nearest key frame, which is quick and always gives the same picture for the same time, so a
 * face found at [VideoFrame.timeMs] can be cut out again later.
 */
@Singleton
class VideoFrames @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * Frames at [points] (0..1) through the video, each at most [maxSide] pixels on its longest
     * side. Empty if the video can't be read. Blocking; call off the main thread. The caller
     * recycles the bitmaps.
     */
    fun read(uri: Uri, durationMs: Long?, points: List<Double>, maxSide: Int): List<VideoFrame> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val length = durationMs?.takeIf { it > 0 }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: return emptyList()
            points.mapNotNull { point ->
                val timeMs = (length * point).toLong()
                frame(retriever, timeMs, maxSide)?.let { VideoFrame(timeMs, it) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read frames of $uri", e)
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** The still at [timeMs], or null. */
    fun readAt(uri: Uri, timeMs: Long, maxSide: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            frame(retriever, timeMs, maxSide)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read a frame of $uri", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun frame(retriever: MediaMetadataRetriever, timeMs: Long, maxSide: Int): Bitmap? {
        val bitmap = retriever.getScaledFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxSide, maxSide)
            ?: return null
        return if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false).also { bitmap.recycle() }
        }
    }

    private companion object {
        const val TAG = "VideoFrames"
    }
}
