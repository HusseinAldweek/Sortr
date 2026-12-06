package com.sortr.app.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.SortingProgress
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves the sorting progress file (decisions, people, a few settings) to a folder the user
 * picked, once a week while charging. The 4 newest copies are kept; older automatic ones are
 * deleted, and files the user saved by hand are never touched.
 */
@Singleton
class AutoBackup @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AppSettings,
    private val progress: SortingProgress,
) {
    private val resolver get() = context.contentResolver
    /** One backup at a time: two at once would each delete the other's file for today. */
    private val writing = Mutex()
    private val workManager get() = WorkManager.getInstance(context)

    /** Turns automatic backup on with [folder] (from the folder picker), or off with null. */
    suspend fun setFolder(folder: Uri?) {
        settings.autoBackupFolder.first()?.toUri()?.let { old ->
            if (old != folder) runCatching { resolver.releasePersistableUriPermission(old, PERMISSIONS) }
        }
        if (folder == null) {
            settings.setAutoBackupFolder(null)
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        resolver.takePersistableUriPermission(folder, PERMISSIONS)
        settings.setAutoBackupFolder(folder.toString())
        schedule()
    }

    /** The folder's name, or null if it's no longer there or the permission is gone. */
    suspend fun folderName(folder: Uri): String? = withContext(Dispatchers.IO) {
        if (!canWrite(folder)) return@withContext null
        runCatching {
            resolver.query(folderDocument(folder), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
    }

    fun canWrite(folder: Uri): Boolean =
        resolver.persistedUriPermissions.any { it.uri == folder && it.isWritePermission }

    /** Writes today's backup now. Returns how many decisions it holds, or null when backup is off. */
    suspend fun backUpNow(): Int? = withContext(Dispatchers.IO) { writing.withLock { write() } }

    /** The weekly run: skipped when a copy was made in the last few days (by hand, or on turning it on). */
    suspend fun weeklyBackUp() {
        val last = settings.lastAutoBackupAt.first()
        if (last != null && System.currentTimeMillis() - last in 0 until RECENT_MS) return
        backUpNow()
    }

    private suspend fun write(): Int? {
        val folder = settings.autoBackupFolder.first()?.toUri() ?: return null
        if (!canWrite(folder)) throw IOException("No permission for the backup folder any more")
        val name = "$PREFIX${LocalDate.now()}.json"
        // One file per day: today's earlier copy is replaced.
        children(folder).filter { it.second == name }.forEach { delete(folder, it.first) }
        val document = DocumentsContract.createDocument(resolver, folderDocument(folder), "application/json", name)
            ?: throw IOException("Couldn't create the backup file")
        val count = resolver.openOutputStream(document, "wt")?.use { progress.export(it) }
            ?: throw IOException("Couldn't write the backup file")
        children(folder)
            .filter { it.second.startsWith(PREFIX) && it.second.endsWith(".json") }
            .sortedByDescending { it.second }
            .drop(KEEP)
            .forEach { delete(folder, it.first) }
        settings.setLastAutoBackupAt(System.currentTimeMillis())
        return count
    }

    private fun schedule() {
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresCharging(true).setRequiresBatteryNotLow(true).build())
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun folderDocument(folder: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))

    /** (document id, name) of each file in the folder. */
    private fun children(folder: Uri): List<Pair<String, String>> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return resolver.query(uri, columns, null, null, null)?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0) to (cursor.getString(1) ?: "")) }
        }.orEmpty()
    }

    private fun delete(folder: Uri, documentId: String) {
        runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(folder, documentId)) }
    }

    companion object {
        /** Automatic copies only; "sortr-progress-<date>.json" saved by hand is left alone. */
        const val PREFIX = "sortr-progress-auto-"
        private const val KEEP = 4
        private val RECENT_MS = TimeUnit.DAYS.toMillis(3)
        private const val WORK_NAME = "auto-backup"
        private const val PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backup: AutoBackup,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        backup.weeklyBackUp()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ProblemLog.warn(TAG, "Automatic backup failed", e)
        // A lost folder won't come back by retrying; Settings shows it.
        if (runAttemptCount < 2) Result.retry() else Result.failure()
    }

    private companion object {
        const val TAG = "AutoBackup"
    }
}
