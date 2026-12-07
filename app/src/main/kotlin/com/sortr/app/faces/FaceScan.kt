package com.sortr.app.faces

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sortr.app.MainActivity
import com.sortr.app.R
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.ui.common.formatCount
import com.sortr.data.analysis.ContentIndexer
import com.sortr.data.analysis.ExactDuplicateIndexer
import com.sortr.data.analysis.ExpressionIndexer
import com.sortr.data.analysis.PhotoAnalysisIndexer
import com.sortr.data.analysis.SmartIndexer
import com.sortr.data.faces.FaceIndexer
import com.sortr.data.places.LocationIndexer
import com.sortr.data.repository.PeopleBackup
import com.sortr.domain.model.FaceModelState
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.PeopleRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class ScanStatus {
    IDLE,

    /** Queued: waiting for the charger, enough battery, or its turn. */
    WAITING,
    RUNNING,
}

/**
 * Starts the background library scan: duplicates and blur first, then faces when the face
 * model is available. Safe to call often: an active scan is left alone.
 */
@Singleton
class FaceScanScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AppSettings,
) {
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    /** [restart] replaces a running scan, e.g. after the charging setting changed. Progress is kept. */
    suspend fun schedule(restart: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiresCharging(settings.scanOnlyWhileCharging.first())
            .setRequiresBatteryNotLow(true)
            .build()
        val request = OneTimeWorkRequestBuilder<FaceScanWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            WORK_NAME,
            if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /**
     * The scan paused because Sortr was left on battery: start it again once the phone is
     * charging. Opening Sortr starts it sooner anyway.
     */
    fun resumeWhenCharging() {
        val request = OneTimeWorkRequestBuilder<ScanResumeWorker>()
            .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
            .build()
        workManager.enqueueUniqueWork(RESUME_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    fun status(): Flow<ScanStatus> = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos ->
        when (infos.firstOrNull()?.state) {
            WorkInfo.State.RUNNING -> ScanStatus.RUNNING
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> ScanStatus.WAITING
            else -> ScanStatus.IDLE
        }
    }

    private companion object {
        const val WORK_NAME = "face-scan"
        const val RESUME_WORK_NAME = "face-scan-resume"
    }
}

/** Starts the paused scan again, once the phone is charging. */
@HiltWorker
class ScanResumeWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scheduler: FaceScanScheduler,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        scheduler.schedule()
        return Result.success()
    }
}

/**
 * Checks photos for similar copies and blur, then files for exact copies, places, what's in each
 * photo (image model), and eyes and smiles in similar photos for the best shot, then scans photos
 * for faces, until nothing is left.
 * Runs in the foreground with a progress notification so Android doesn't pause it; if that
 * isn't allowed (e.g. started while the app is in the background) it carries on as a normal
 * job. Progress is saved after every batch.
 */
@HiltWorker
class FaceScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val analysis: PhotoAnalysisIndexer,
    private val exactDuplicates: ExactDuplicateIndexer,
    private val locations: LocationIndexer,
    private val content: ContentIndexer,
    private val expressions: ExpressionIndexer,
    private val smart: SmartIndexer,
    private val indexer: FaceIndexer,
    private val people: PeopleRepository,
    private val peopleBackup: PeopleBackup,
    private val settings: AppSettings,
    private val visibility: AppVisibility,
    private val scheduler: FaceScanScheduler,
) : CoroutineWorker(context, params) {

    private var inForeground = false

    private val facesEnabled: Boolean get() = people.modelState.value == FaceModelState.READY

    override suspend fun doWork(): Result {
        if (facesEnabled) indexer.cleanUp()
        val analysed = analysis.progress()
        val faces = if (facesEnabled) indexer.progress() else null
        val exactPending = exactDuplicates.pending()
        val locationsPending = locations.pending()
        val smartDone = smart.progress().isComplete
        val contentDone = content.progress().isComplete
        // Only worth working out once every photo has a hash and a content vector: it needs the similar groups.
        val expressionsPending = if (analysed.isComplete && contentDone) expressions.pending() else 1
        val smallFacesPending = facesEnabled && indexer.smallFacesPending()
        if (analysed.isComplete && exactPending == 0 && locationsPending == 0 && contentDone && expressionsPending == 0 && smartDone &&
            (faces == null || faces.isComplete) && !smallFacesPending
        ) {
            if (faces != null) {
                restorePeople(final = true)
                regroupIfDue()
                prepareFacePictures()
            }
            return Result.success()
        }

        inForeground = try {
            setForeground(foregroundInfo(currentStage()))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(TAG, "Scanning without a foreground notification", e)
            false
        }

        val analysisResult = runBatches(ScanStage.Kind.ANALYSIS) { analysis.analyseNextBatch() }
        if (analysisResult != null) return analysisResult
        val exactResult = runBatches(ScanStage.Kind.ANALYSIS) { exactDuplicates.fingerprintNextBatch() }
        if (exactResult != null) return exactResult
        // Locations are quick to read: only the start of each file.
        val locationResult = runBatches(ScanStage.Kind.ANALYSIS) { locations.readNextBatch() }
        if (locationResult != null) return locationResult
        // What's in each photo, for bursts of the same scene and "More like this".
        val contentResult = runBatches(ScanStage.Kind.ANALYSIS) { content.indexNextBatch() }
        if (contentResult != null) return contentResult
        // Eyes and smiles in similar photos, for the best-shot star.
        val expressionResult = runBatches(ScanStage.Kind.ANALYSIS) { expressions.readNextBatch() }
        if (expressionResult != null) return expressionResult
        if (facesEnabled) {
            val faceResult = runBatches(ScanStage.Kind.FACES) { indexer.indexNextBatch() }
            if (faceResult != null) {
                return if (people.modelState.value == FaceModelState.UNSUPPORTED) Result.failure() else faceResult
            }
            // "Include small faces": group photos looked at again for people in the back.
            val smallResult = runBatches(ScanStage.Kind.FACES) { indexer.indexSmallFacesNextBatch() }
            if (smallResult != null) return smallResult
            indexer.cleanUp()
            restorePeople(final = true)
            regroupIfDue()
        }
        // Categories and text search last: the slowest step, and the least needed for sorting.
        val smartResult = runBatches(ScanStage.Kind.SMART) { smart.indexNextBatch() }
        if (smartResult != null) return smartResult
        if (facesEnabled) prepareFacePictures()
        return Result.success()
    }

    /**
     * About once a week, while charging, groups every face again from scratch. Grouping as photos
     * come in depends a little on their order; this evens that out. People the user named,
     * merged, hid or corrected stay as they are.
     */
    private suspend fun regroupIfDue() {
        val battery = applicationContext.getSystemService(BatteryManager::class.java) ?: return
        if (!battery.isCharging || isStopped) return
        val now = System.currentTimeMillis()
        val last = settings.lastFaceRegroupAt.first()
        if (last != null && now - last in 0 until REGROUP_EVERY_MS) return
        try {
            people.regroup(settings.faceSimilarityThreshold.first())
            settings.setLastFaceRegroupAt(now)
            Log.i(TAG, "Regrouped people")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProblemLog.warn(TAG, "Regrouping people failed", e)
        }
    }

    /** While charging, cuts the face pictures People will show, so it opens without blank squares. */
    private suspend fun prepareFacePictures() {
        val battery = applicationContext.getSystemService(BatteryManager::class.java) ?: return
        try {
            val made = indexer.prepareFacePictures { battery.isCharging && !isStopped }
            if (made > 0) Log.i(TAG, "Prepared $made face pictures")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProblemLog.warn(TAG, "Preparing face pictures failed", e)
        }
    }

    /** Names people restored from a progress file, now that their faces have been found. */
    private suspend fun restorePeople(final: Boolean) {
        try {
            peopleBackup.applyPending(final)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProblemLog.warn(TAG, "Restoring people failed", e)
        }
    }

    /**
     * Away from the charger, the scan only keeps going while Sortr is in use, or just after: a
     * first scan of a big library takes hours of hard work, which belongs on the charger.
     */
    private fun shouldPause(): Boolean {
        val charging = applicationContext.getSystemService(BatteryManager::class.java)?.isCharging ?: true
        return !charging && !visibility.recentlyVisible(AWAY_GRACE_MS)
    }

    /** Runs [batch] until it reports nothing left. Returns a result only if it has to stop early. */
    private suspend fun runBatches(kind: ScanStage.Kind, batch: suspend () -> Int): Result? {
        while (true) {
            if (shouldPause()) {
                Log.i(TAG, "Paused on battery while Sortr isn't in use; carries on when charging")
                scheduler.resumeWhenCharging()
                return Result.success()
            }
            val handled = try {
                batch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProblemLog.warn(TAG, "Scan batch failed ($kind)", e)
                return Result.retry()
            }
            if (handled == 0) return null
            if (inForeground) runCatching { setForeground(foregroundInfo(currentStage())) }
        }
    }

    private suspend fun currentStage(): ScanStage {
        val analysed = analysis.progress()
        if (!analysed.isComplete) return ScanStage(ScanStage.Kind.ANALYSIS, analysed.analysed, analysed.total)
        val read = content.progress()
        if (!read.isComplete) return ScanStage(ScanStage.Kind.ANALYSIS, read.analysed, read.total)
        val faces = if (facesEnabled) indexer.progress() else null
        if (faces != null && !faces.isComplete) return ScanStage(ScanStage.Kind.FACES, faces.indexed, faces.total)
        val categories = smart.progress()
        return ScanStage(ScanStage.Kind.SMART, categories.analysed, categories.total)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(currentStage())

    private fun foregroundInfo(stage: ScanStage): ForegroundInfo =
        ForegroundInfo(
            ScanNotifications.NOTIFICATION_ID,
            ScanNotifications.build(applicationContext, stage),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

    private companion object {
        const val TAG = "LibraryScan"
        const val REGROUP_EVERY_MS = 7L * 24 * 60 * 60 * 1000

        /** Leaving Sortr for less than this doesn't pause the scan: a few new photos finish in time. */
        const val AWAY_GRACE_MS = 60_000L
    }
}

/** What the background scan is doing, for its notification. */
data class ScanStage(val kind: Kind, val done: Int, val total: Int) {
    enum class Kind { ANALYSIS, FACES, SMART }
}

object ScanNotifications {
    const val NOTIFICATION_ID = 1001
    private const val CHANNEL_ID = "face_scan"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_scan),
            NotificationManager.IMPORTANCE_LOW,
        ).apply { description = context.getString(R.string.notification_channel_scan_body) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun build(context: Context, stage: ScanStage): Notification {
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_scan_title))
            .setContentText(
                context.getString(
                    when (stage.kind) {
                        ScanStage.Kind.ANALYSIS -> R.string.notification_analysis_progress
                        ScanStage.Kind.FACES -> R.string.notification_scan_progress
                        ScanStage.Kind.SMART -> R.string.notification_smart_progress
                    },
                    formatCount(stage.done),
                    formatCount(stage.total),
                ),
            )
            .setProgress(stage.total.coerceAtLeast(1), stage.done, false)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
