package com.sortr.desktop.data

import com.sortr.domain.model.PhotoStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProgressFileTest {

    private fun file(id: Long, folder: String, name: String, size: Long, status: String = "UNREVIEWED") = FileEntity(
        id = id,
        path = "/photos/$folder$name",
        root = "/photos",
        folder = folder,
        name = name,
        size = size,
        modified = 0,
        dateTaken = 0,
        isVideo = false,
        status = status,
    )

    @Test
    fun savedDecisionsComeBack() {
        val files = listOf(
            file(1, "Camera/", "a.jpg", 10, "KEPT"),
            file(2, "Camera/", "b.jpg", 20, "TRASHED"),
            file(3, "", "c.jpg", 30, "SKIPPED"),
            file(4, "", "d.jpg", 40, "UNREVIEWED"),
            file(5, "", "e.jpg", 50, "VAULTED"),
        )
        val saved = ProgressFile.read(ProgressFile.write(files, now = 1))
        // Undecided and private photos aren't saved, the same as on the phone.
        assertEquals(
            listOf(
                SavedDecision("Camera/", "a.jpg", 10, PhotoStatus.KEPT),
                SavedDecision("Camera/", "b.jpg", 20, PhotoStatus.TRASHED),
                SavedDecision("", "c.jpg", 30, PhotoStatus.SKIPPED),
            ),
            saved,
        )
    }

    @Test
    fun photosAreMatchedByFolderNameAndSizeThenByAUniqueNameAndSize() {
        val here = listOf(
            file(1, "Camera/", "a.jpg", 10),
            file(2, "Other/", "b.jpg", 20),
            file(3, "One/", "same.jpg", 5),
            file(4, "Two/", "same.jpg", 5),
            file(5, "", "kept.jpg", 7, "KEPT"),
            file(6, "", "skipped.jpg", 8, "SKIPPED"),
        )
        val saved = listOf(
            SavedDecision("Camera/", "a.jpg", 10, PhotoStatus.KEPT),
            // Another folder on the phone: still found, the name and size are unique here.
            SavedDecision("DCIM/Camera/", "b.jpg", 20, PhotoStatus.TRASHED),
            // Two photos here have this name and size: not guessed.
            SavedDecision("DCIM/", "same.jpg", 5, PhotoStatus.KEPT),
            SavedDecision("", "kept.jpg", 7, PhotoStatus.TRASHED),
            SavedDecision("", "skipped.jpg", 8, PhotoStatus.KEPT),
            SavedDecision("", "missing.jpg", 9, PhotoStatus.KEPT),
        )
        val (updates, result) = ProgressFile.match(saved, here)
        assertEquals(listOf(1L, 6L), updates[PhotoStatus.KEPT])
        assertEquals(listOf(2L), updates[PhotoStatus.TRASHED])
        assertEquals(ImportResult(restored = 3, alreadySorted = 1, notFound = 2), result)
    }

    @Test
    fun aPhoneFileIsRead() {
        val phone = """
            {"format":"sortr-progress","version":2,"exportedAt":5,"items":[
              {"path":"DCIM/Camera/","name":"IMG_1.jpg","size":100,"status":"KEPT"},
              {"path":"DCIM/Camera/","name":"IMG_2.jpg","size":200,"status":"VAULTED"}
            ],"people":[{"name":"Sara"}],"settings":{"theme":"dark"}}
        """.trimIndent()
        assertEquals(listOf(SavedDecision("DCIM/Camera/", "IMG_1.jpg", 100, PhotoStatus.KEPT)), ProgressFile.read(phone))
    }

    @Test
    fun otherFilesAreRefused() {
        assertFailsWith<ProgressFileException> { ProgressFile.read("not json") }
        assertFailsWith<ProgressFileException> { ProgressFile.read("""{"format":"something-else"}""") }
        assertFailsWith<ProgressFileException> { ProgressFile.read("""{"format":"sortr-progress","version":99,"items":[]}""") }
        assertTrue(ProgressFile.read("""{"format":"sortr-progress","version":2}""").isEmpty())
    }
}
