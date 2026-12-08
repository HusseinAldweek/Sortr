package com.sortr.desktop.data

import com.sortr.domain.model.MediaSource
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.ScreenshotRules
import java.io.File

/** Not decided yet, or skipped: still to sort. */
val FileEntity.toSort: Boolean get() = status == PhotoStatus.UNREVIEWED.name || status == PhotoStatus.SKIPPED.name

/** An app in the From apps list: how many photos and videos came from it, and how many are left to sort. */
data class SourceEntry(val source: MediaSource, val count: Int, val toSort: Int)

/** A year or a month ([month] 1 to 12, or 0 for the whole year) on the By date pages. */
data class DateEntry(val year: Int, val month: Int, val count: Int, val toSort: Int, val size: Long)

/** A decision from the last 30 days that still holds, so it can be undone. */
data class RecentItem(val actionId: Long, val file: FileEntity, val decision: PhotoStatus, val at: Long)

/** What the Stats page shows. */
data class LibraryStats(
    val total: Int = 0,
    val toSort: Int = 0,
    val kept: Int = 0,
    val skipped: Int = 0,
    val trashed: Int = 0,
    val waitingForVault: Int = 0,
    val inVault: Int = 0,
    val deleted: Long = 0,
    val freedBytes: Long = 0,
    val photos: Int = 0,
    val videos: Int = 0,
    val albums: Int = 0,
    val perYear: List<Pair<Int, Int>> = emptyList(),
) {
    /** Photos with a decision: kept, in the Trash, Private, or already deleted. */
    val sorted: Long get() = kept.toLong() + trashed + waitingForVault + inVault + deleted

    /** How much of everything Sortr has seen is sorted, 0 to 100. */
    val percent: Int get() = if (sorted + toSort == 0L) 0 else (sorted * 100 / (sorted + toSort)).toInt()
}

/**
 * Where tidying up puts every screenshot: the folder already holding the most of them, if its
 * name says screenshots, else a "Screenshots" folder in [firstRoot].
 */
fun screenshotHome(screenshots: List<FileEntity>, firstRoot: String?): File? {
    val best = screenshots.groupingBy { File(it.path).parentFile }.eachCount()
        .filterKeys { it != null && it.name.contains("screenshot", ignoreCase = true) }
        .maxByOrNull { it.value }?.key
    return best ?: firstRoot?.let { File(it, "Screenshots") }
}

/**
 * Which app a photo came from, from its folder, as the phone works it out. A copy of a phone on
 * the PC can sit anywhere ("D:\Backup\Phone\DCIM\Camera"), so every tail of the path is tried
 * ("Phone/DCIM/Camera/", "DCIM/Camera/", "Camera/"), with the picked folder's own name in front.
 */
object Sources {
    /** The apps of the From apps list, in the phone's order. */
    val APPS: List<MediaSource> = MediaSource.entries.filter { it.partOf == null }

    /** WhatsApp's own page: Photos, Videos, Sent and Private. */
    val WHATSAPP_PARTS: List<MediaSource> = MediaSource.entries.filter { it.partOf == MediaSource.WHATSAPP }

    /** The files of [files] that came from each of [sources], newest first as given. */
    fun group(files: List<FileEntity>, sources: List<MediaSource>): Map<MediaSource, List<FileEntity>> {
        val result = sources.associateWith { ArrayList<FileEntity>() }
        val byFolder = LinkedHashMap<Pair<String, String>, MutableList<FileEntity>>()
        files.forEach { byFolder.getOrPut(it.root to it.folder) { ArrayList() } += it }
        for ((key, group) in byFolder) {
            val paths = paths(key.first, key.second)
            for (source in sources) {
                val list = result.getValue(source)
                when {
                    paths.any { folderMatches(source, it) } -> list += group
                    source == MediaSource.SCREENSHOTS -> group.filterTo(list) { ScreenshotRules.isScreenshot(null, it.name) }
                }
            }
        }
        return result.mapValues { (_, list) -> list.sortedByDescending { it.dateTaken } }
    }

    fun matches(file: FileEntity, source: MediaSource): Boolean =
        paths(file.root, file.folder).any { folderMatches(source, it) } ||
            (source == MediaSource.SCREENSHOTS && ScreenshotRules.isScreenshot(null, file.name))

    /** The folder seen from each of its parents: "Phone/DCIM/Camera/", "DCIM/Camera/", "Camera/". */
    fun paths(root: String, folder: String): List<String> {
        val rootName = File(root).name
        val full = if (rootName.isEmpty()) folder else "$rootName/$folder"
        val list = arrayListOf(full)
        var slash = full.indexOf('/')
        while (slash in 0 until full.length - 1) {
            list += full.substring(slash + 1)
            slash = full.indexOf('/', slash + 1)
        }
        return list
    }

    private fun folderMatches(source: MediaSource, path: String): Boolean = when (source) {
        MediaSource.SCREENSHOTS -> ScreenshotRules.isScreenshot(path, "")
        // Windows' own folder is "Downloads"; the phone's is "Download".
        MediaSource.DOWNLOADS -> source.matches(path) || path.startsWith("Downloads/", ignoreCase = true)
        else -> source.matches(path)
    }
}
