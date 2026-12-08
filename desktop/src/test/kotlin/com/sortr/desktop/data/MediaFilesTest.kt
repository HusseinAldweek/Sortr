package com.sortr.desktop.data

import org.junit.Test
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
}
