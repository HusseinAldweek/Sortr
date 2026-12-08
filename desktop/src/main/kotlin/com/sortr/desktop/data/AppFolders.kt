package com.sortr.desktop.data

import java.io.File

/** Where Sortr keeps its own files: the database, settings and the encrypted vault, never plain photos. */
object AppFolders {

    /** `%LOCALAPPDATA%\Sortr` on Windows; `~/.local/share/sortr` elsewhere. */
    val data: File by lazy {
        val windows = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
        val dir = if (windows != null) File(windows, "Sortr") else File(System.getProperty("user.home"), ".local/share/sortr")
        dir.apply { mkdirs() }
    }

    val database: File get() = File(data, "sortr.db")

    val settings: File get() = File(data, "settings.properties")

    /** The vault's encrypted files and its key file, locked with the vault password. */
    val vault: File get() = File(data, "vault")
}
