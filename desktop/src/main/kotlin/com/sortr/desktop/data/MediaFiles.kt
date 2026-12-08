package com.sortr.desktop.data

/** Which files Sortr shows, and the rules for names Windows accepts. */
object MediaFiles {

    val PHOTOS = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "tif", "tiff")
    val VIDEOS = setOf("mp4", "mov", "m4v", "3gp", "mkv", "avi", "wmv", "webm", "mts", "m2ts")

    /** Photos Java can read itself, so Sortr can check them for copies and blur. */
    val READABLE = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "tif", "tiff")

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun isMedia(name: String): Boolean = extension(name).let { it in PHOTOS || it in VIDEOS }

    fun isVideo(name: String): Boolean = extension(name) in VIDEOS

    /** Folders that hold system files, never photos to sort. */
    fun skipFolder(name: String): Boolean =
        name.startsWith('.') || name.equals("\$RECYCLE.BIN", ignoreCase = true) ||
            name.equals("System Volume Information", ignoreCase = true) || name.equals("Thumbs", ignoreCase = true)

    private val RESERVED = setOf("CON", "PRN", "AUX", "NUL") + (1..9).flatMap { listOf("COM$it", "LPT$it") }
    private val FORBIDDEN = setOf('<', '>', ':', '"', '/', '\\', '|', '?', '*')

    /**
     * An album name Windows accepts as a folder: no `<>:"/\|?*` or control characters, not a
     * reserved device name like CON or LPT1 (with or without an extension), not ending in a dot
     * or space, and not too long.
     */
    fun isValidAlbumName(name: String): Boolean {
        if (name.isBlank() || name.length > MAX_NAME) return false
        if (name.any { it in FORBIDDEN || it.code < 32 }) return false
        if (name.endsWith('.') || name.endsWith(' ')) return false
        if (name.trim() == "." || name.trim() == "..") return false
        return name.substringBefore('.').trim().uppercase() !in RESERVED
    }

    const val MAX_NAME = 100
}
