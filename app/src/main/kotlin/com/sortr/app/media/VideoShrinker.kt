package com.sortr.app.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.domain.media.ShrinkQuality
import com.sortr.domain.media.VideoShrink
import com.sortr.domain.model.Photo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** How shrinking one video went. */
sealed interface ShrinkOutcome {
    data class Done(val originalId: Long, val copyId: Long, val bytesBefore: Long, val bytesAfter: Long) : ShrinkOutcome

    data class Skipped(val reason: Reason) : ShrinkOutcome

    data object Failed : ShrinkOutcome

    enum class Reason {
        /** HDR videos would lose their colours; the first version leaves them alone. */
        HDR,

        /** Already about as small as the chosen quality. */
        SMALL_ALREADY,

        /** Not a gallery video Android lets Sortr read and add next to. */
        UNSUPPORTED,
    }
}

/**
 * Makes a smaller copy of a video on the phone's own hardware encoder (HEVC when there is one,
 * otherwise H.264), next to the original in the same album, keeping its date. The original is
 * left alone: the user checks the copy, then moves originals to the phone's Trash through
 * Android's dialog. Everything happens on the phone; Media3 here reads and writes local files only.
 */
@OptIn(UnstableApi::class)
@Singleton
class VideoShrinker @Inject constructor(@ApplicationContext private val context: Context) {

    private val resolver get() = context.contentResolver

    suspend fun shrink(photo: Photo, quality: ShrinkQuality, onProgress: (Float) -> Unit): ShrinkOutcome {
        val source = photo.uri.toUri()
        if (!photo.isVideo || source.authority != MediaStore.AUTHORITY) return ShrinkOutcome.Skipped(ShrinkOutcome.Reason.UNSUPPORTED)
        if (!VideoShrink.worthIt(photo.sizeBytes, photo.durationMs, quality)) return ShrinkOutcome.Skipped(ShrinkOutcome.Reason.SMALL_ALREADY)
        val info = withContext(Dispatchers.IO) { readInfo(source) } ?: return ShrinkOutcome.Skipped(ShrinkOutcome.Reason.UNSUPPORTED)
        if (info.hdr) return ShrinkOutcome.Skipped(ShrinkOutcome.Reason.HDR)

        val temp = File(context.cacheDir, "shrink").apply { mkdirs() }.resolve("${photo.id}.mp4")
        try {
            val (width, height) = VideoShrink.targetSize(info.width, info.height, quality)
            if (!export(source, temp, width, height, quality, onProgress)) return ShrinkOutcome.Failed
            if (temp.length() <= 0 || temp.length() >= photo.sizeBytes) return ShrinkOutcome.Skipped(ShrinkOutcome.Reason.SMALL_ALREADY)
            val copy = withContext(Dispatchers.IO) { publish(temp, photo) } ?: return ShrinkOutcome.Failed
            return ShrinkOutcome.Done(photo.id, ContentUris.parseId(copy), photo.sizeBytes, temp.length())
        } finally {
            temp.delete()
        }
    }

    private data class Info(val width: Int, val height: Int, val hdr: Boolean)

    /** The size the video is shown at (after rotation) and whether it's HDR. */
    private fun readInfo(uri: Uri): Info? = runCatching {
        val retriever = MediaMetadataRetriever()
        val (width, height) = try {
            retriever.setDataSource(context, uri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation % 180 != 0) h to w else w to h
        } finally {
            retriever.release()
        }
        if (width <= 0 || height <= 0) return@runCatching null
        Info(width, height, isHdr(uri))
    }.onFailure { ProblemLog.warn(TAG, "Couldn't read a video", it) }.getOrNull()

    private fun isHdr(uri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).any { index ->
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_COLOR_TRANSFER) &&
                    format.getInteger(MediaFormat.KEY_COLOR_TRANSFER).let {
                        it == MediaFormat.COLOR_TRANSFER_ST2084 || it == MediaFormat.COLOR_TRANSFER_HLG
                    }
            }
        } catch (e: Exception) {
            false
        } finally {
            extractor.release()
        }
    }

    /** Runs Media3's Transformer, which needs a thread with a Looper: the main one. */
    private suspend fun export(
        source: Uri,
        output: File,
        width: Int,
        height: Int,
        quality: ShrinkQuality,
        onProgress: (Float) -> Unit,
    ): Boolean = withContext(Dispatchers.Main) {
        output.delete()
        val encoders = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(quality.videoBitrate).build())
            .setEnableFallback(true)
            .build()
        var transformer: Transformer? = null
        val ticker = launch {
            val progress = ProgressHolder()
            while (true) {
                delay(PROGRESS_TICK_MS)
                val running = transformer ?: continue
                if (running.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(progress.progress / 100f)
            }
        }
        try {
            suspendCancellableCoroutine { continuation ->
                val built = Transformer.Builder(context)
                    .setVideoMimeType(if (hasHevcEncoder) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264)
                    .setEncoderFactory(encoders)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            ProblemLog.warn(TAG, "Shrinking a video failed", exportException)
                            if (continuation.isActive) continuation.resume(false)
                        }
                    })
                    .build()
                transformer = built
                val edited = EditedMediaItem.Builder(MediaItem.fromUri(source))
                    .setEffects(Effects(emptyList(), listOf(Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT))))
                    .build()
                // Transformer must be called on the thread it was made on.
                continuation.invokeOnCancellation { Handler(Looper.getMainLooper()).post { built.cancel() } }
                built.start(edited, output.absolutePath)
            }
        } finally {
            ticker.cancel()
        }
    }

    /** Adds [file] to the gallery next to [original], with its date. Null if Android refuses. */
    private fun publish(file: File, original: Photo): Uri? {
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        // Videos may only live under DCIM, Movies or Pictures; anything else goes to Movies.
        val folder = original.relativePath?.takeIf { path -> ALLOWED_ROOTS.any { path.startsWith(it, ignoreCase = true) } }
            ?: FALLBACK_FOLDER
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, VideoShrink.copyName(original.displayName))
            put(MediaStore.MediaColumns.MIME_TYPE, MimeTypes.VIDEO_MP4)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            if (original.dateTaken > 0) put(MediaStore.MediaColumns.DATE_TAKEN, original.dateTaken)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = runCatching { resolver.insert(collection, values) }
            .onFailure { ProblemLog.warn(TAG, "Couldn't add the smaller copy", it) }
            .getOrNull() ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: error("No output stream")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            uri
        } catch (e: CancellationException) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        } catch (e: Exception) {
            ProblemLog.warn(TAG, "Couldn't write the smaller copy", e)
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    private val hasHevcEncoder: Boolean by lazy {
        runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                info.isEncoder && info.isHardwareAccelerated && info.supportedTypes.any { it.equals(MimeTypes.VIDEO_H265, ignoreCase = true) }
            }
        }.getOrDefault(false)
    }

    private companion object {
        const val TAG = "VideoShrinker"
        const val PROGRESS_TICK_MS = 500L
        val ALLOWED_ROOTS = listOf("DCIM/", "Movies/", "Pictures/")
        const val FALLBACK_FOLDER = "Movies/Sortr/"
    }
}
