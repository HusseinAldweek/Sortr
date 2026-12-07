package com.sortr.app.videos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sortr.app.R
import com.sortr.app.launch.LaunchRequests
import com.sortr.app.media.ShrinkOutcome
import com.sortr.app.media.VideoShrinker
import com.sortr.app.ui.common.formatBytes
import com.sortr.app.ui.common.formatCount
import com.sortr.domain.media.ShrinkQuality
import com.sortr.domain.repository.GallerySync
import com.sortr.domain.repository.PhotoRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** A video Sortr made a smaller copy of; the original waits for the user to remove it. */
data class ShrunkVideo(val originalId: Long, val copyId: Long, val bytesBefore: Long, val bytesAfter: Long) {
    val saved: Long get() = (bytesBefore - bytesAfter).coerceAtLeast(0)
}

/** Shrunk videos whose originals are still on the phone. Kept in a small preferences file. */
@Singleton
class ShrinkResults @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }
    private val _items = MutableStateFlow<List<ShrunkVideo>>(emptyList())
    private var loaded = false

    val items: StateFlow<List<ShrunkVideo>>
        get() {
            load()
            return _items.asStateFlow()
        }

    @Synchronized
    private fun load() {
        if (loaded) return
        loaded = true
        _items.value = prefs.getStringSet(KEY, emptySet()).orEmpty().mapNotNull(::parse).sortedBy { it.originalId }
    }

    @Synchronized
    fun add(item: ShrunkVideo) {
        load()
        save(_items.value.filterNot { it.originalId == item.originalId } + item)
    }

    /** Forgets these originals: they were removed, or the user chose to keep them. */
    @Synchronized
    fun remove(originalIds: Collection<Long>) {
        load()
        val gone = originalIds.toSet()
        save(_items.value.filterNot { it.originalId in gone })
    }

    private fun save(list: List<ShrunkVideo>) {
        _items.value = list.sortedBy { it.originalId }
        prefs.edit { putStringSet(KEY, list.map { "${it.originalId},${it.copyId},${it.bytesBefore},${it.bytesAfter}" }.toSet()) }
    }

    private fun parse(line: String): ShrunkVideo? = runCatching {
        val (original, copy, before, after) = line.split(',').map { it.toLong() }
        ShrunkVideo(original, copy, before, after)
    }.getOrNull()

    private companion object {
        const val FILE = "shrunk_videos"
        const val KEY = "items"
    }
}

/** Queues shrink jobs, one after another, and tells the screens whether one is running. */
@Singleton
class ShrinkScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val workManager get() = WorkManager.getInstance(context)

    fun start(ids: Collection<Long>, quality: ShrinkQuality) {
        if (ids.isEmpty()) return
        val request = OneTimeWorkRequestBuilder<ShrinkWorker>()
            .setInputData(workDataOf(ShrinkWorker.KEY_IDS to ids.toLongArray(), ShrinkWorker.KEY_QUALITY to quality.name))
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
    }

    /** True while a shrink job runs or waits. */
    val running: Flow<Boolean> = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }

    companion object {
        const val WORK_NAME = "shrink_videos"
    }
}

/**
 * Shrinks the chosen videos one at a time in the foreground (a notification shows progress and
 * can cancel). Each finished copy is added to the gallery as kept; the originals stay until the
 * user moves them to the phone's Trash from the "Smaller copies" page.
 */
@HiltWorker
class ShrinkWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val shrinker: VideoShrinker,
    private val photos: PhotoRepository,
    private val results: ShrinkResults,
    private val gallerySync: GallerySync,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ids = inputData.getLongArray(KEY_IDS)?.toList().orEmpty()
        val quality = runCatching { ShrinkQuality.valueOf(inputData.getString(KEY_QUALITY).orEmpty()) }.getOrDefault(ShrinkQuality.HD_1080)
        val videos = photos.photosByIds(ids).filter { it.isVideo }
        if (videos.isEmpty()) return Result.success()
        ShrinkNotifications.createChannel(applicationContext)
        var done = 0
        var saved = 0L
        var skipped = 0
        videos.forEachIndexed { index, video ->
            if (isStopped) return Result.success()
            runCatching { setForeground(foregroundInfo(index, videos.size, 0f)) }
            var lastShown = -1
            val outcome = shrinker.shrink(video, quality) { progress ->
                val percent = (progress * 100).toInt()
                if (percent != lastShown) {
                    lastShown = percent
                    ShrinkNotifications.show(
                        applicationContext,
                        ShrinkNotifications.PROGRESS_ID to ShrinkNotifications.progress(applicationContext, index, videos.size, progress, id),
                    )
                }
            }
            when (outcome) {
                is ShrinkOutcome.Done -> {
                    done++
                    saved += outcome.bytesBefore - outcome.bytesAfter
                    results.add(ShrunkVideo(outcome.originalId, outcome.copyId, outcome.bytesBefore, outcome.bytesAfter))
                    // The copy is the video the user decided to keep.
                    gallerySync.expectReturning(listOf(outcome.copyId))
                }
                // Failures were logged where they happened.
                is ShrinkOutcome.Skipped, ShrinkOutcome.Failed -> skipped++
            }
        }
        ShrinkNotifications.show(applicationContext, ShrinkNotifications.finished(applicationContext, done, skipped, saved))
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(0, 1, 0f)

    private fun foregroundInfo(index: Int, total: Int, progress: Float): ForegroundInfo {
        val notification = ShrinkNotifications.progress(applicationContext, index, total, progress, id)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            ForegroundInfo(ShrinkNotifications.PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else {
            ForegroundInfo(ShrinkNotifications.PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        }
    }

    companion object {
        const val KEY_IDS = "ids"
        const val KEY_QUALITY = "quality"
    }
}

object ShrinkNotifications {
    const val PROGRESS_ID = 1101
    private const val DONE_ID = 1102
    private const val CHANNEL_ID = "shrink_videos"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.shrink_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = context.getString(R.string.shrink_channel_body) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun show(context: Context, notification: Pair<Int, Notification>) {
        runCatching { context.getSystemService(NotificationManager::class.java).notify(notification.first, notification.second) }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        3,
        LaunchRequests.openAppIntent(context),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progress(context: Context, index: Int, total: Int, progress: Float, workId: java.util.UUID): Notification {
        val cancel = WorkManager.getInstance(context).createCancelPendingIntent(workId)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.shrink_progress_title, formatCount(index + 1), formatCount(total)))
            .setContentText(context.getString(R.string.shrink_progress_body, formatCount((progress * 100).toInt())))
            .setProgress(100, (progress * 100).toInt(), false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.action_cancel), cancel)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun finished(context: Context, done: Int, skipped: Int, saved: Long): Pair<Int, Notification> {
        val text = buildList {
            if (done > 0) add(context.resources.getQuantityString(R.plurals.shrink_done, done, formatCount(done), formatBytes(context, saved)))
            if (skipped > 0) add(context.resources.getQuantityString(R.plurals.shrink_skipped, skipped, formatCount(skipped)))
        }.joinToString(" ")
        return DONE_ID to NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.shrink_finished_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
    }
}
