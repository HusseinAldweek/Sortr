package com.sortr.data.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.edit
import com.sortr.data.db.SortrDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Folders Sortr moved everything out of. Android doesn't delete a folder when it's emptied, so
 * they pile up. Sortr only ever removes folders it emptied itself, only when nothing at all is
 * left in them (not even a `.nomedia` file), and only after the user agreed. That needs folder
 * access to `DCIM` or `Pictures`, given once through Android's folder picker.
 */
@Singleton
class EmptyFolders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SortrDatabase,
) {
    private val prefs by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    private val _count = MutableStateFlow(0)

    /** How many folders Sortr emptied and may offer to remove (not yet checked on disk). */
    val count: StateFlow<Int> = _count.asStateFlow()

    private fun tracked(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty()

    private fun save(paths: Set<String>) {
        prefs.edit { putStringSet(KEY, paths) }
        _count.value = paths.size
    }

    /** Called after photos were moved out of [paths] (MediaStore relative paths like "Pictures/Old/"). */
    @Synchronized
    fun noteMovedOut(paths: Collection<String?>) {
        val worth = paths.filterNotNull().map(::normalize).filter(::mayRemove)
        if (worth.isNotEmpty()) save(tracked() + worth)
    }

    /** Refreshes [count] from what's saved, e.g. when a screen opens. */
    fun refresh() {
        _count.value = tracked().size
    }

    /** Stops offering to remove any folder. */
    @Synchronized
    fun forget() = save(emptySet())

    /**
     * Tracked folders the gallery has nothing left in. Folders that filled up again are dropped
     * from the list; the files Android doesn't index are checked later, in [remove].
     */
    suspend fun emptyCandidates(): List<String> = withContext(Dispatchers.IO) {
        val paths = tracked()
        val stillUsed = paths.filter { path -> db.photoDao().countInFolder(path) > 0 || mediaStoreHas(path) }
        if (stillUsed.isNotEmpty()) synchronized(this@EmptyFolders) { save(tracked() - stillUsed.toSet()) }
        (paths - stillUsed.toSet()).sorted()
    }

    /** Top folders ("DCIM", "Pictures") that [paths] are in and Sortr has no folder access to yet. */
    fun rootsNeedingAccess(paths: Collection<String>): List<String> {
        val granted = grantedRoots().keys
        return paths.map(::rootOf).distinct().filter { it !in granted }
    }

    /** Where Android's folder picker should open to grant access to [root]. */
    fun pickerStart(root: String): Uri = DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE, "primary:$root")

    /**
     * Keeps the access the user just gave in the folder picker. False if they picked some
     * other folder than a top-level `DCIM` or `Pictures`.
     */
    fun keepAccess(tree: Uri): Boolean {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return false
        if (tree.authority != EXTERNAL_STORAGE || docId.substringAfter(':') !in ROOTS) return false
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching { context.contentResolver.takePersistableUriPermission(tree, flags) }.isSuccess
    }

    /** Removes those of [paths] that are truly empty. Returns how many were removed. */
    suspend fun remove(paths: Collection<String>): Int = withContext(Dispatchers.IO) {
        val roots = grantedRoots()
        var removed = 0
        val done = HashSet<String>()
        for (path in paths) {
            val tree = roots[rootOf(path)] ?: continue
            // The phone's storage provider names documents by their path.
            val docId = "primary:" + path.trimEnd('/')
            when (childCount(tree, docId)) {
                // Already gone (or not a folder): nothing to do.
                null -> done += path
                0 -> {
                    val folder = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
                    if (runCatching { DocumentsContract.deleteDocument(context.contentResolver, folder) }.getOrDefault(false)) {
                        removed++
                        done += path
                    } else {
                        Log.w(TAG, "Couldn't remove $path")
                    }
                }
                // Something is still in it (maybe a file the gallery doesn't show): leave it.
                else -> done += path
            }
        }
        synchronized(this@EmptyFolders) { save(tracked() - done) }
        removed
    }

    /** Folder access Sortr holds, by top folder name, as tree URIs. */
    private fun grantedRoots(): Map<String, Uri> =
        context.contentResolver.persistedUriPermissions
            .filter { it.isWritePermission && it.uri.authority == EXTERNAL_STORAGE }
            .mapNotNull { permission ->
                val docId = runCatching { DocumentsContract.getTreeDocumentId(permission.uri) }.getOrNull() ?: return@mapNotNull null
                val root = docId.substringAfter(':')
                if (!docId.startsWith("primary:") || root !in ROOTS) return@mapNotNull null
                root to permission.uri
            }.toMap()

    /** How many files and folders are in folder [docId]; null if it doesn't exist or isn't a folder. */
    private fun childCount(tree: Uri, docId: String): Int? = runCatching {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        val isFolder = context.contentResolver.query(folder, arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)
            ?.use { it.moveToFirst() && it.getString(0) == DocumentsContract.Document.MIME_TYPE_DIR } ?: false
        if (!isFolder) return@runCatching null
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.count }
    }.getOrNull()

    /** Whether MediaStore still lists any file at all in [path] (including ones Sortr doesn't show). */
    private fun mediaStoreHas(path: String): Boolean = runCatching {
        context.contentResolver.query(
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(path),
            null,
        )?.use { it.count > 0 } ?: true
    }.getOrDefault(true)

    companion object {
        private const val TAG = "EmptyFolders"
        private const val FILE = "empty_folders"
        private const val KEY = "paths"
        private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
        val ROOTS = listOf("DCIM", "Pictures")

        /** Folders the phone's own apps rely on stay even when empty. */
        private val KEEP = setOf("DCIM/Camera/", "DCIM/Screenshots/", "Pictures/Screenshots/")

        internal fun normalize(path: String): String = path.trim('/') + "/"

        internal fun rootOf(path: String): String = path.substringBefore('/')

        /** Only sub-folders of DCIM or Pictures, never the top folders themselves or the camera's. */
        internal fun mayRemove(path: String): Boolean {
            val parts = path.trimEnd('/').split('/')
            return parts.size >= 2 && parts[0] in ROOTS && KEEP.none { it.equals(path, ignoreCase = true) }
        }
    }
}
