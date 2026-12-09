package com.sortr.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sortr.desktop.data.AppFolders
import com.sortr.desktop.data.DesktopDatabase
import com.sortr.desktop.data.FolderWatcher
import com.sortr.desktop.data.Library
import com.sortr.desktop.data.People
import com.sortr.desktop.data.Scanner
import com.sortr.desktop.data.Settings
import com.sortr.desktop.data.ThemeMode
import com.sortr.desktop.data.Vault
import com.sortr.desktop.data.WindowBounds
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.app_name
import com.sortr.desktop.resources.sortr_icon
import com.sortr.desktop.ui.KeyRouter
import com.sortr.desktop.ui.LocalImageLoader
import com.sortr.desktop.ui.Navigator
import com.sortr.desktop.ui.Services
import com.sortr.desktop.ui.SortrRoot
import com.sortr.desktop.ui.SortrTheme
import com.sortr.desktop.ui.Thumbnails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.util.Locale
import javax.swing.UIManager

/**
 * Sortr for Windows. Everything stays on this PC: the database and settings live in
 * %LOCALAPPDATA%\Sortr, photos are only read until the user confirms a move or a delete.
 */
fun main() {
    // Folder and file pickers look like Windows' own.
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = DesktopDatabase.open(AppFolders.database)
    val settings = Settings(AppFolders.settings)
    val services = Services(
        library = Library(db),
        scanner = Scanner(db, scope),
        settings = settings,
        people = People(db, settings, scope),
        vault = Vault(db),
        scope = scope,
    )
    val loader = Thumbnails.loader()
    // New, changed and deleted files since last time are picked up in the background.
    // Faces are looked for after each scan, once the photo checks are done.
    scope.launch { services.scanner.finished.collect { services.people.start() } }
    services.scanner.start()
    FolderWatcher(services.library, services.scanner, settings, scope).start()

    // Where the window was last time, if that place is still on one of the screens.
    val saved = settings.windowBounds?.takeIf { bounds ->
        val screens = runCatching { GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }.getOrDefault(emptyList())
        screens.any { it.intersects(Rectangle(bounds.x, bounds.y, bounds.width, bounds.height)) }
    }

    application {
        val keys = remember { KeyRouter() }
        val navigator = remember { Navigator() }
        val state = rememberWindowState(
            placement = if (saved?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = saved?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1280.dp, 840.dp),
            position = saved?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center),
        )
        Window(
            onCloseRequest = {
                // Remembered in the window's own units, as it's put back.
                val position = state.position
                val maximized = state.placement == WindowPlacement.Maximized
                val before = settings.windowBounds
                when {
                    // Maximized: the size to go back to stays the one from before.
                    maximized && before != null -> settings.setWindowBounds(before.copy(maximized = true))
                    position is WindowPosition.Absolute -> settings.setWindowBounds(
                        WindowBounds(
                            position.x.value.toInt(),
                            position.y.value.toInt(),
                            state.size.width.value.toInt(),
                            state.size.height.value.toInt(),
                            maximized,
                        ),
                    )
                }
                // The database isn't closed by hand: a page or a scan may still be reading it on
                // another thread, and closing it under them crashed Sortr on the way out. Ending
                // the process is safe for SQLite: everything saved is already on disk.
                exitApplication()
            },
            title = stringResource(Res.string.app_name),
            icon = painterResource(Res.drawable.sortr_icon),
            state = state,
            onKeyEvent = { keys.handle(it) },
        ) {
            remember { window.minimumSize = Dimension(MIN_WIDTH, MIN_HEIGHT) }
            val direction = if (Locale.getDefault().language == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction, LocalImageLoader provides loader) {
                val theme by settings.theme.collectAsState()
                val dark = when (theme) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                SortrTheme(darkTheme = dark) {
                    SortrRoot(services, navigator, keys)
                }
            }
        }
    }
}

private const val MIN_WIDTH = 960
private const val MIN_HEIGHT = 640
