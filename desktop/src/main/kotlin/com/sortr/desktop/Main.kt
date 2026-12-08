package com.sortr.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sortr.desktop.data.AppFolders
import com.sortr.desktop.data.DesktopDatabase
import com.sortr.desktop.data.Library
import com.sortr.desktop.data.People
import com.sortr.desktop.data.Scanner
import com.sortr.desktop.data.Settings
import com.sortr.desktop.data.Vault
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

    application {
        val keys = remember { KeyRouter() }
        val navigator = remember { Navigator() }
        val state = rememberWindowState(size = DpSize(1280.dp, 840.dp), position = WindowPosition(Alignment.Center))
        Window(
            onCloseRequest = {
                db.close()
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
                SortrTheme {
                    SortrRoot(services, navigator, keys)
                }
            }
        }
    }
}

private const val MIN_WIDTH = 960
private const val MIN_HEIGHT = 640
