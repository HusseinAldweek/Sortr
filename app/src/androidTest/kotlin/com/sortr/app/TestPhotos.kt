package com.sortr.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/**
 * Puts a small, known set of photos on the phone for the screen tests: [COUNT_A] in the album
 * [ALBUM_A] and one in [ALBUM_B]. Any left from an earlier run are deleted first, so every test
 * sees the same photos.
 *
 * Clearing Sortr's data also makes Android forget that Sortr made them, so they're removed
 * through the shell, and moving them asks for permission like any other photo.
 */
class TestPhotos(private val context: () -> Context) : ExternalResource() {

    override fun before() {
        // Album names have no spaces: the shell command below is split on them.
        shell("rm -rf /sdcard/${pathOf(ALBUM_A)} /sdcard/${pathOf(ALBUM_B)}")
        val now = System.currentTimeMillis()
        repeat(COUNT_A) { add(ALBUM_A, "test_a_$it.jpg", now - it * 60_000L, it) }
        add(ALBUM_B, "test_b_0.jpg", now - 3_600_000L, 7)
    }

    private fun add(album: String, name: String, takenAt: Long, seed: Int) {
        val resolver = context().contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, pathOf(album))
            put(MediaStore.Images.Media.DATE_TAKEN, takenAt)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("Couldn't add $name")
        resolver.openOutputStream(uri)!!.use { picture(seed).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    }

    /** A sharp, colourful picture that differs per [seed], so none look alike. */
    private fun picture(seed: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.HSVToColor(floatArrayOf(seed * 47f % 360, 0.5f, 0.9f)))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 12) {
            paint.color = Color.HSVToColor(floatArrayOf((seed * 97f + i * 31f) % 360, 0.8f, 0.4f + (i % 3) * 0.2f))
            val x = (seed * 131 + i * 67) % 700f
            val y = (seed * 53 + i * 89) % 500f
            if (i % 2 == 0) canvas.drawCircle(x + 50, y + 50, 30f + i * 3, paint) else canvas.drawRect(x, y, x + 90, y + 40, paint)
        }
        return bitmap
    }

    private fun shell(command: String) {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        // The command has finished once its output closes.
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    companion object {
        const val ALBUM_A = "SortrTestA"
        const val ALBUM_B = "SortrTestB"
        const val COUNT_A = 5

        fun pathOf(album: String) = "Pictures/$album/"
    }
}
