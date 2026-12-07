package com.sortr.data.media

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** What the last gallery sync saw, so the next one can read only what changed since. */
data class GallerySyncPoint(
    val volumes: Map<String, VolumeMark>,
    /** Which media types were readable, and how ("photos,videos" or "...:selected"). */
    val access: String,
    /** When the whole gallery was last read. */
    val fullSyncAt: Long,
)

/** Keeps the [GallerySyncPoint] in a small private preferences file. */
@Singleton
class GallerySyncState @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    fun load(): GallerySyncPoint? {
        val volumes = prefs.getString(KEY_VOLUMES, null) ?: return null
        val access = prefs.getString(KEY_ACCESS, null) ?: return null
        return GallerySyncPoint(decode(volumes) ?: return null, access, prefs.getLong(KEY_FULL_AT, 0))
    }

    fun save(point: GallerySyncPoint) {
        prefs.edit {
            putString(KEY_VOLUMES, encode(point.volumes))
            putString(KEY_ACCESS, point.access)
            putLong(KEY_FULL_AT, point.fullSyncAt)
        }
    }

    /** Forces the next sync to read everything. */
    fun clear() {
        prefs.edit { clear() }
    }

    companion object {
        // Bumped when sync starts reading a new column (v2: favorites), so the next sync reads everything.
        private const val FILE = "gallery_sync_v2"
        private const val KEY_VOLUMES = "volumes"
        private const val KEY_ACCESS = "access"
        private const val KEY_FULL_AT = "full_at"

        // Volume names and versions never contain tabs or newlines.
        internal fun encode(volumes: Map<String, VolumeMark>): String =
            volumes.entries.joinToString("\n") { (name, mark) -> "$name\t${mark.version}\t${mark.generation}" }

        internal fun decode(text: String): Map<String, VolumeMark>? = runCatching {
            text.lines().filter { it.isNotBlank() }.associate { line ->
                val (name, version, generation) = line.split('\t')
                name to VolumeMark(version, generation.toLong())
            }
        }.getOrNull()
    }
}
