package com.sortr.desktop.data

import java.awt.Desktop
import java.io.File
import java.nio.file.Files

/** Sends files to the Windows Recycle Bin (the system Trash elsewhere). */
object RecycleBin {

    val isAvailable: Boolean by lazy {
        runCatching { Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH) }.getOrDefault(false)
    }

    /**
     * True when the file went to the Recycle Bin. False when this drive has none (some network
     * drives), so the caller can ask before deleting it for good.
     */
    fun moveToTrash(file: File): Boolean {
        if (!isAvailable) return false
        return runCatching { Desktop.getDesktop().moveToTrash(file) }.getOrDefault(false) && !file.exists()
    }

    /** Deletes for good. Read-only files are made writable first. Returns false if it's still there. */
    fun deleteForGood(file: File): Boolean {
        if (!file.exists()) return true
        if (!file.canWrite()) file.setWritable(true)
        return runCatching { Files.deleteIfExists(file.toPath()) }.getOrDefault(false) || !file.exists()
    }
}
