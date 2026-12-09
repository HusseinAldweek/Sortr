package com.sortr.desktop.data

import com.sun.nio.file.ExtendedWatchEventModifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.nio.file.FileSystems
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchEvent
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Notices photos added, changed or removed in Sortr's folders while it's open, and scans again
 * once things have been quiet for a few seconds (a big copy doesn't start a scan per photo).
 * Windows watches whole folder trees at once, so this costs next to nothing.
 */
class FolderWatcher(
    private val library: Library,
    private val scanner: Scanner,
    private val settings: Settings,
    private val scope: CoroutineScope,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        scope.launch {
            combine(library.folders, settings.watchFolders) { folders, on -> if (on) folders.map { it.path } else emptyList() }
                .distinctUntilChanged()
                .collectLatest { roots -> if (roots.isNotEmpty()) watch(roots) }
        }
    }

    private suspend fun watch(roots: List<String>) = withContext(Dispatchers.IO) {
        val service = runCatching { FileSystems.getDefault().newWatchService() }.getOrNull() ?: return@withContext
        try {
            roots.forEach { root ->
                runCatching {
                    Paths.get(root).register(service, KINDS, ExtendedWatchEventModifier.FILE_TREE)
                }.onFailure { log.log(Level.INFO, "Can't watch $root", it) }
            }
            var changedAt = 0L
            while (isActive) {
                val key = runInterruptible { service.poll(1, TimeUnit.SECONDS) }
                if (key != null) {
                    if (key.pollEvents().any(::matters)) changedAt = System.currentTimeMillis()
                    key.reset()
                }
                if (changedAt > 0 && System.currentTimeMillis() - changedAt >= QUIET_MS) {
                    changedAt = 0
                    scanner.start()
                }
            }
        } finally {
            runCatching { service.close() }
        }
    }

    /** Photos and videos, folders coming and going, and lost events (too many at once). */
    private fun matters(event: WatchEvent<*>): Boolean {
        if (event.kind() == StandardWatchEventKinds.OVERFLOW) return true
        val name = (event.context() as? Path)?.fileName?.toString() ?: return true
        if (MediaFiles.isMedia(name)) return true
        return event.kind() != StandardWatchEventKinds.ENTRY_MODIFY && MediaFiles.extension(name).isEmpty()
    }

    private companion object {
        val log: Logger = Logger.getLogger("FolderWatcher")
        val KINDS = arrayOf<WatchEvent.Kind<*>>(
            StandardWatchEventKinds.ENTRY_CREATE,
            StandardWatchEventKinds.ENTRY_DELETE,
            StandardWatchEventKinds.ENTRY_MODIFY,
        )
        const val QUIET_MS = 4_000L
    }
}
