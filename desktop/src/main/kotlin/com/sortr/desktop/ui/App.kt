package com.sortr.desktop.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.KeyEvent
import com.sortr.desktop.data.Album
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.Library
import com.sortr.desktop.data.People
import com.sortr.desktop.data.Scanner
import com.sortr.desktop.data.Selection
import com.sortr.desktop.data.Settings
import com.sortr.desktop.data.Vault
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.sort_undo
import com.sortr.domain.model.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** What the app is made of, for every page. */
class Services(
    val library: Library,
    val scanner: Scanner,
    val settings: Settings,
    val people: People,
    val vault: Vault,
    val scope: CoroutineScope,
)

/** A page of the app. */
sealed interface Page {
    data object Home : Page
    data object AllPhotos : Page
    data object Albums : Page
    data class AlbumPage(val album: Album) : Page
    data object Favorites : Page
    data object People : Page
    data class Person(val id: Long) : Page
    data object UnsortedFaces : Page
    data object Similar : Page
    data object Exact : Page
    data object Blurry : Page
    data object Videos : Page
    data object Plain : Page
    data object Large : Page
    data object Trash : Page
    data object Private : Page
    data object Settings : Page
    data object Dates : Page
    data class Year(val year: Int) : Page
    data class Taken(val year: Int, val month: Int) : Page
    data object Apps : Page
    data object WhatsApp : Page
    data object Screenshots : Page
    data class Source(val source: MediaSource, val olderThanDays: Int? = null) : Page
    data object OnThisDay : Page
    data object Recent : Page
    data object Stats : Page
    data object Custom : Page
    data object Organize : Page
    data object NotCamera : Page
    data object NoFaces : Page

    /** Sorting [selection] by swiping. [kind] says what it is, for the title. */
    data class Sort(val selection: Selection, val kind: SortKind = SortKind.EVERYTHING, val title: String? = null) : Page
}

enum class SortKind { EVERYTHING, ALBUM, QUICK_CLEAN, CHOSEN }

/** Where the user is: a sidebar page, and pages opened from it on top. */
class Navigator {
    var stack by mutableStateOf(listOf<Page>(Page.Home))
        private set

    val current: Page get() = stack.last()

    val canGoBack: Boolean get() = stack.size > 1

    /** Opens a sidebar page: what was open before is closed. */
    fun go(page: Page) {
        stack = listOf(page)
    }

    fun open(page: Page) {
        stack = stack + page
    }

    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    /** Swaps the open page for [page], as after renaming the album that's open. */
    fun replace(page: Page) {
        stack = stack.dropLast(1) + page
    }
}

/**
 * Keys pressed anywhere in the window go to the topmost handler first (the photo viewer over a
 * grid, say). A handler returns true when it used the key.
 */
class KeyRouter {
    private val handlers = ArrayList<(KeyEvent) -> Boolean>()

    fun add(handler: (KeyEvent) -> Boolean) {
        handlers += handler
    }

    fun remove(handler: (KeyEvent) -> Boolean) {
        handlers.remove(handler)
    }

    fun handle(event: KeyEvent): Boolean = handlers.asReversed().any { it(event) }
}

/** Listens to keys while this is on screen. */
@Composable
fun KeyHandler(enabled: Boolean = true, onKey: (KeyEvent) -> Boolean) {
    val router = LocalKeys.current
    val latest by rememberUpdatedState(onKey)
    DisposableEffect(router, enabled) {
        val handler: (KeyEvent) -> Boolean = { latest(it) }
        if (enabled) router.add(handler)
        onDispose { router.remove(handler) }
    }
}

/** Short messages at the bottom of the window. */
class Messages(private val host: SnackbarHostState, private val scope: CoroutineScope) {
    fun show(text: suspend () -> String) {
        scope.launch { host.showSnackbar(text()) }
    }

    /** A message with an Undo button; [onUndo] runs if it's clicked. */
    fun showUndo(text: suspend () -> String, onUndo: () -> Unit) {
        scope.launch {
            val result = host.showSnackbar(text(), actionLabel = getString(Res.string.sort_undo), duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }
}

/** The full-size photo viewer, over whatever page is open. */
class ViewerState {
    var files by mutableStateOf<List<FileEntity>>(emptyList())
        private set
    var index by mutableStateOf(0)

    val isOpen: Boolean get() = files.isNotEmpty()

    fun open(files: List<FileEntity>, index: Int) {
        this.files = files
        this.index = index.coerceIn(0, (files.size - 1).coerceAtLeast(0))
    }

    fun close() {
        files = emptyList()
    }

    /** Shows [file] as it is now (after a favorite was added, say). */
    fun update(file: FileEntity) {
        files = files.map { if (it.id == file.id) file else it }
    }

    /** Takes [id] out of the photos being shown, after it was decided; closes when none are left. */
    fun remove(id: Long) {
        val at = files.indexOfFirst { it.id == id }
        if (at < 0) return
        files = files.filterIndexed { i, _ -> i != at }
        if (files.isNotEmpty()) index = index.coerceAtMost(files.size - 1)
    }
}

val LocalServices = staticCompositionLocalOf<Services> { error("No services") }
val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
val LocalKeys = staticCompositionLocalOf<KeyRouter> { error("No key router") }
val LocalMessages = staticCompositionLocalOf<Messages> { error("No messages") }
val LocalViewer = staticCompositionLocalOf<ViewerState> { error("No viewer") }
