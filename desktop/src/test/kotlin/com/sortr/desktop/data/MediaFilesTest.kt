package com.sortr.desktop.data

import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MediaFilesTest {

    @Test
    fun ordinaryAlbumNamesAreAllowed() {
        listOf("Trips", "My GF", "2024 Summer", "رحلات", "con man", "Console", "a.b").forEach {
            assertTrue(MediaFiles.isValidAlbumName(it), it)
        }
    }

    @Test
    fun namesWindowsRefusesAreNot() {
        listOf("", "   ", "CON", "con", "Con.txt", "PRN", "AUX", "NUL", "COM1", "lpt9", "LPT1.jpg", "a:b", "a/b", "a\\b", "why?", "star*", "pipe|", "quote\"", "<x>", "dot.", "space ", ".", "..", "tab\there", "x".repeat(101))
            .forEach { assertFalse(MediaFiles.isValidAlbumName(it), it) }
    }

    @Test
    fun photosAndVideosAreRecognised() {
        assertTrue(MediaFiles.isMedia("IMG_1.JPG"))
        assertTrue(MediaFiles.isMedia("clip.mp4"))
        assertTrue(MediaFiles.isVideo("clip.MOV"))
        assertFalse(MediaFiles.isMedia("notes.txt"))
        assertFalse(MediaFiles.isMedia("noextension"))
    }

    @Test
    fun systemFoldersAreSkipped() {
        listOf(".thumbnails", "\$RECYCLE.BIN", "System Volume Information", "Thumbs").forEach { assertTrue(MediaFiles.skipFolder(it), it) }
        assertFalse(MediaFiles.skipFolder("Camera"))
    }

    @Test
    fun datesAreReadFromPhoneFileNames() {
        fun at(y: Int, mo: Int, d: Int, h: Int = 12, mi: Int = 0, s: Int = 0) =
            LocalDateTime.of(y, mo, d, h, mi, s).toInstant(ZoneOffset.UTC).toEpochMilli()
        fun read(name: String) = MediaFiles.dateFromName(name, ZoneOffset.UTC, now = at(2026, 1, 1))
        assertEquals(at(2023, 1, 3), read("IMG-20230103-WA0002.jpg"))
        assertEquals(at(2023, 1, 6, 14, 22, 33), read("IMG_20230106_142233.jpg"))
        assertEquals(at(2023, 1, 5, 10, 10, 10), read("Screenshot_20230105-101010.png"))
        assertEquals(at(2019, 7, 1), read("VID-20190701-WA0010.mp4"))
        assertNull(read("IMG_1001.jpg"))
        assertNull(read("IMG-20231345-WA0001.jpg"))
        assertNull(read("IMG-20270101-WA0001.jpg"))
        assertNull(read("12345678901.jpg"))
    }
}
