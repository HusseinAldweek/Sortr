package com.sortr.desktop.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Which files Sortr shows, and the rules for names Windows accepts. */
object MediaFiles {

    val PHOTOS = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "tif", "tiff")
    val VIDEOS = setOf("mp4", "mov", "m4v", "3gp", "mkv", "avi", "wmv", "webm", "mts", "m2ts")

    /** Photos Java can read itself, so Sortr can check them for copies and blur. */
    val READABLE = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "tif", "tiff")

    /** Phones' high-efficiency photos: Windows draws them for Sortr (see [WindowsThumbnails]). */
    val HEIF = setOf("heic", "heif")

    /** Photos Sortr can look at, one way or another. */
    fun canRead(name: String): Boolean = extension(name).let { it in READABLE || (it in HEIF && WindowsThumbnails.available) }

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun isMedia(name: String): Boolean = extension(name).let { it in PHOTOS || it in VIDEOS }

    fun isVideo(name: String): Boolean = extension(name) in VIDEOS

    /**
     * The date in a phone's file name, for photos with no date inside them: WhatsApp's
     * "IMG-20230103-WA0002.jpg" (WhatsApp removes the photo's own date), the camera's
     * "IMG_20230106_142233.jpg" and "Screenshot_20230105-101010.png". Noon when there's no time.
     * Null if there's no believable date, or it's in the future.
     */
    fun dateFromName(name: String, zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): Long? {
        val match = NAME_DATE.find(name.substringBeforeLast('.')) ?: return null
        val (y, mo, d, h, mi, se) = match.destructured
        val date = runCatching { LocalDate.of(y.toInt(), mo.toInt(), d.toInt()) }.getOrNull() ?: return null
        val time = if (h.isEmpty()) LocalTime.NOON else runCatching { LocalTime.of(h.toInt(), mi.toInt(), se.toInt()) }.getOrNull() ?: LocalTime.NOON
        val millis = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
        return millis.takeIf { date.year >= 1990 && it <= now }
    }

    private val NAME_DATE = Regex("""(?<!\d)((?:19|20)\d{2})(\d{2})(\d{2})(?:[_-](\d{2})(\d{2})(\d{2}))?(?!\d)""")

    /** Where a file came from, as the "Not from a camera" page sorts them. */
    const val ORIGIN_UNKNOWN = 0
    const val ORIGIN_CAMERA = 1
    const val ORIGIN_NOT_CAMERA = 2

    /**
     * A photo is from a camera when it names one (EXIF make or model); phones' own HEIC photos
     * count too. Everything else (downloaded, saved from an app, received) is not.
     */
    fun photoOrigin(name: String, exif: ExifInfo): Int = when {
        exif.camera != null -> ORIGIN_CAMERA
        extension(name) in HEIF -> ORIGIN_CAMERA
        else -> ORIGIN_NOT_CAMERA
    }

    /**
     * Videos don't say which camera made them, so their name and folder tell: a camera's
     * "VID_20240301_101010.mp4", "20240301_101010.mp4", "PXL_…", "IMG_1234.MOV", "GOPR…", "DJI_…",
     * or anything in a DCIM folder. WhatsApp's "VID-20240301-WA0001.mp4" is not.
     */
    fun videoOrigin(folder: String, name: String): Int {
        val base = name.substringBeforeLast('.')
        return when {
            WHATSAPP_NAME.containsMatchIn(base) -> ORIGIN_NOT_CAMERA
            CAMERA_VIDEO_NAME.matches(base) -> ORIGIN_CAMERA
            folder.split('/').any { it.equals("DCIM", ignoreCase = true) || it.equals("Camera", ignoreCase = true) } -> ORIGIN_CAMERA
            else -> ORIGIN_NOT_CAMERA
        }
    }

    private val WHATSAPP_NAME = Regex("""-WA\d{3,}""", RegexOption.IGNORE_CASE)
    private val CAMERA_VIDEO_NAME = Regex(
        """(?:VID|PXL|MVIMG|IMG|DJI|GOPR|GH\d|GX\d|MAH|MOV|DSC|DSCF|MVI|P\d{3})[_\-]?\d.*|\d{8}_\d{6}.*|C\d{4}""",
        RegexOption.IGNORE_CASE,
    )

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
