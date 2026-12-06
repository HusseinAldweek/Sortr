package com.sortr.app.diagnostics

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One recorded problem: a crash, or an error Sortr recovered from. */
data class ProblemReport(
    val time: Long,
    val crash: Boolean,
    /** The error's type and message, e.g. "IllegalStateException: no such album". */
    val summary: String,
    /** The whole report, ready to share. */
    val text: String,
)

/**
 * Problems Sortr ran into, kept only on the phone. Nothing is ever sent anywhere: Settings →
 * About → Problem reports lets the user look at them and share them by hand.
 *
 * Reports hold the app and Android versions, the phone model and where the code failed. File
 * paths and file names are blanked out, and no photo content is ever included.
 */
object ProblemLog {

    private const val DIR = "problems"
    private const val KEEP = 10
    private const val MAX_TRACE_CHARS = 8_000
    private const val SUMMARY_PREFIX = "Summary: "

    @Volatile
    private var appContext: Context? = null

    /** Records crashes from now on. Call once, first thing in Application.onCreate. */
    fun install(context: Context) {
        appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(crash = true, where = "Crash on thread ${thread.name}", error = error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /**
     * Logs [error] and keeps a report of it. For failures Sortr recovers from but that shouldn't
     * happen, not for expected ones like a wrong password.
     */
    fun warn(tag: String, message: String, error: Throwable) {
        Log.w(tag, message, error)
        runCatching { write(crash = false, where = "$tag: $message", error = error) }
    }

    /** Newest first. */
    fun reports(context: Context): List<ProblemReport> =
        dir(context).listFiles { file -> file.name.endsWith(".txt") }.orEmpty()
            .mapNotNull(::read)
            .sortedByDescending { it.time }

    fun clear(context: Context) {
        dir(context).listFiles().orEmpty().forEach { it.delete() }
    }

    /** Every report in one text, for sharing. */
    fun shareText(context: Context): String = reports(context).joinToString("\n\n----------\n\n") { it.text }

    private fun dir(context: Context): File = File(context.filesDir, DIR)

    @Synchronized
    private fun write(crash: Boolean, where: String, error: Throwable) {
        val context = appContext ?: return
        val dir = dir(context).apply { mkdirs() }
        val now = System.currentTimeMillis()
        val text = buildString {
            appendLine(SUMMARY_PREFIX + scrub(summaryOf(error)))
            appendLine("Sortr ${versionOf(context)}")
            appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(now)))
            appendLine(if (crash) "CRASH" else "ERROR")
            appendLine(scrub(where))
            appendLine()
            append(scrub(Log.getStackTraceString(error)).take(MAX_TRACE_CHARS))
        }
        File(dir, "$now-${if (crash) "crash" else "error"}.txt").writeText(text)
        // Only the newest few are kept.
        dir.listFiles().orEmpty().sortedByDescending { it.name }.drop(KEEP).forEach { it.delete() }
    }

    private fun read(file: File): ProblemReport? = runCatching {
        val parts = file.nameWithoutExtension.split('-')
        val text = file.readText()
        ProblemReport(
            time = parts[0].toLong(),
            crash = parts.getOrNull(1) == "crash",
            summary = text.lineSequence().first().removePrefix(SUMMARY_PREFIX),
            text = text,
        )
    }.getOrNull()

    private fun summaryOf(error: Throwable): String {
        val root = generateSequence(error) { it.cause }.last()
        return listOfNotNull(root.javaClass.simpleName, root.message?.lineSequence()?.firstOrNull()).joinToString(": ")
    }

    private fun versionOf(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${info.longVersionCode})"
    }.getOrDefault("?")

    private const val MEDIA_EXTENSIONS = "jpe?g|png|heic|heif|webp|gif|dng|bmp|mp4|mov|3gp|mkv|webm|avi"

    /** A path to a photo or video, spaces included: up to its extension. */
    private val mediaPath = Regex("""(/storage/|/sdcard/)[^\n]*?\.($MEDIA_EXTENSIONS)\b""", RegexOption.IGNORE_CASE)
    private val storagePath = Regex("""(/storage/|/sdcard/)[^\s:;,'")]+""")
    private val mediaFileName = Regex("""[^\s/:;,'"()]+\.($MEDIA_EXTENSIONS)\b""", RegexOption.IGNORE_CASE)

    /** Blanks out paths and file names, so reports never say which photos were involved. */
    internal fun scrub(text: String): String =
        text.replace(mediaPath, "<path>").replace(storagePath, "<path>").replace(mediaFileName, "<file>")
}
