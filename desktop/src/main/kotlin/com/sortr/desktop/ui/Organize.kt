package com.sortr.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.Album
import com.sortr.desktop.data.DateFolder
import com.sortr.desktop.data.DateLayout
import com.sortr.desktop.data.FaceState
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.FolderMoveProblem
import com.sortr.desktop.data.MoveResult
import com.sortr.desktop.data.OrganizeKind
import com.sortr.desktop.data.ScanState
import com.sortr.desktop.data.screenshotHome
import com.sortr.desktop.resources.Res
import com.sortr.domain.model.MediaSource
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.io.File
import com.sortr.desktop.resources.action_cancel
import com.sortr.desktop.resources.album_move_already
import com.sortr.desktop.resources.album_move_into_itself
import com.sortr.desktop.resources.album_move_pick
import com.sortr.desktop.resources.album_move_picked
import com.sortr.desktop.resources.album_move_title
import com.sortr.desktop.resources.albums_move_body
import com.sortr.desktop.resources.albums_move_title
import com.sortr.desktop.resources.albums_moved
import com.sortr.desktop.resources.no_faces_empty_body
import com.sortr.desktop.resources.no_faces_empty_title
import com.sortr.desktop.resources.not_camera_empty_body
import com.sortr.desktop.resources.not_camera_empty_title
import com.sortr.desktop.resources.org_all_there
import com.sortr.desktop.resources.org_change_folder
import com.sortr.desktop.resources.org_choose_folder
import com.sortr.desktop.resources.org_dates_action
import com.sortr.desktop.resources.org_dates_body
import com.sortr.desktop.resources.org_dates_confirm_body
import com.sortr.desktop.resources.org_dates_confirm_title
import com.sortr.desktop.resources.org_dates_example
import com.sortr.desktop.resources.org_dates_months
import com.sortr.desktop.resources.org_dates_title
import com.sortr.desktop.resources.org_dates_years
import com.sortr.desktop.resources.org_fix_action
import com.sortr.desktop.resources.org_fix_body
import com.sortr.desktop.resources.org_fix_confirm_body
import com.sortr.desktop.resources.org_fix_confirm_title
import com.sortr.desktop.resources.org_fix_failed
import com.sortr.desktop.resources.org_fix_none
import com.sortr.desktop.resources.org_fix_title
import com.sortr.desktop.resources.org_fixed
import com.sortr.desktop.resources.org_folders_body
import com.sortr.desktop.resources.org_folders_title
import com.sortr.desktop.resources.org_goes_to
import com.sortr.desktop.resources.org_move_action
import com.sortr.desktop.resources.org_move_confirm_body
import com.sortr.desktop.resources.org_move_confirm_title
import com.sortr.desktop.resources.org_move_count
import com.sortr.desktop.resources.org_move_failed
import com.sortr.desktop.resources.org_move_to_folder
import com.sortr.desktop.resources.org_moved
import com.sortr.desktop.resources.org_no_faces_body
import com.sortr.desktop.resources.org_no_faces_off
import com.sortr.desktop.resources.org_no_faces_scanning
import com.sortr.desktop.resources.org_no_folder
import com.sortr.desktop.resources.org_not_camera_body
import com.sortr.desktop.resources.org_open_albums
import com.sortr.desktop.resources.org_other_folder
import com.sortr.desktop.resources.org_pick_title
import com.sortr.desktop.resources.org_scanning
import com.sortr.desktop.resources.org_screenshots_body
import com.sortr.desktop.resources.org_subtitle
import com.sortr.desktop.resources.org_suggested
import com.sortr.desktop.resources.org_view
import com.sortr.desktop.resources.page_no_faces
import com.sortr.desktop.resources.page_not_camera
import com.sortr.desktop.resources.page_organize
import com.sortr.desktop.resources.source_screenshots
import androidx.compose.material.icons.rounded.PhotoAlbum

/**
 * Moving photos into a folder the user picks. The folder is asked for the first time and
 * remembered for [kind]; nothing moves before the user confirms, and "Other folder…" in the
 * confirmation picks another. Returns what starts it, for a list of files.
 */
@Composable
fun rememberFolderMove(kind: OrganizeKind, suggested: () -> File?): (List<FileEntity>) -> Unit {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val settings = services.settings
    val chooseTitle = stringResource(Res.string.org_pick_title)
    var confirming by remember(kind) { mutableStateOf<Pair<List<FileEntity>, File>?>(null) }

    fun pick(files: List<FileEntity>, start: File?) {
        val folder = SystemFiles.chooseFolder(chooseTitle, start) ?: return
        settings.setOrganizeFolder(kind, folder.absolutePath)
        confirming = files to folder
    }

    confirming?.let { (files, folder) ->
        MoveConfirmDialog(
            count = files.size,
            folder = folder,
            onMove = {
                confirming = null
                services.scope.launch {
                    report(messages, services.library.moveTo(files, folder))
                    services.scanner.start()
                }
            },
            onOtherFolder = {
                confirming = null
                pick(files, folder)
            },
            onDismiss = { confirming = null },
        )
    }
    return { files ->
        if (files.isNotEmpty()) {
            val saved = settings.organizeFolder(kind)?.let(::File)
            if (saved != null) confirming = files to saved else pick(files, suggested())
        }
    }
}

/** "Moved: 12" and "Couldn't move: 1", as they apply. */
private fun report(messages: Messages, result: MoveResult) {
    if (result.moved > 0) messages.show { getString(Res.string.org_moved, formatCount(result.moved)) }
    if (result.failed > 0) messages.show { getString(Res.string.org_move_failed, formatCount(result.failed)) }
    if (result.moved == 0 && result.failed == 0) messages.show { getString(Res.string.org_all_there) }
}

@Composable
private fun MoveConfirmDialog(count: Int, folder: File, onMove: () -> Unit, onOtherFolder: () -> Unit, onDismiss: () -> Unit) {
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> onMove()
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.org_move_confirm_title, ltr(folder.name.ifEmpty { folder.path }))) },
        text = { Text(stringResource(Res.string.org_move_confirm_body, formatCount(count), ltr(folder.absolutePath)), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onMove) { Text(stringResource(Res.string.org_move_action)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onOtherFolder) { Text(stringResource(Res.string.org_other_folder)) }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/**
 * Moving album folders, with everything in them, into a folder the user picks (remembered),
 * after confirming. [onMoved] runs once they've moved.
 */
@Composable
fun rememberAlbumMove(onMoved: () -> Unit = {}): (List<Album>) -> Unit {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val settings = services.settings
    val chooseTitle = stringResource(Res.string.album_move_pick)
    var confirming by remember { mutableStateOf<Pair<List<Album>, File>?>(null) }

    confirming?.let { (albums, into) ->
        ConfirmDialog(
            title = if (albums.size == 1) {
                stringResource(Res.string.album_move_title, ltr(albums.first().name))
            } else {
                stringResource(Res.string.albums_move_title)
            },
            text = stringResource(
                Res.string.albums_move_body,
                ltr(into.absolutePath),
                albums.joinToString("\n") { "• ${ltr(it.name)} (${formatCount(it.count)})" },
            ),
            confirmLabel = stringResource(Res.string.org_move_action),
            onConfirm = {
                confirming = null
                services.scope.launch {
                    var moved = 0
                    var failed = 0
                    var problem: FolderMoveProblem? = null
                    albums.forEach { album ->
                        val (why, result) = services.library.moveAlbum(album, into)
                        if (why == null) moved++ else problem = why
                        failed += result.failed
                    }
                    when {
                        moved > 0 -> messages.show { getString(Res.string.albums_moved, formatCount(moved)) }
                        problem == FolderMoveProblem.PICKED_FOLDER -> messages.show { getString(Res.string.album_move_picked) }
                        problem == FolderMoveProblem.INTO_ITSELF -> messages.show { getString(Res.string.album_move_into_itself) }
                        problem == FolderMoveProblem.ALREADY_THERE -> messages.show { getString(Res.string.album_move_already) }
                    }
                    if (failed > 0) messages.show { getString(Res.string.org_move_failed, formatCount(failed)) }
                    services.scanner.start()
                    if (moved > 0) onMoved()
                }
            },
            onDismiss = { confirming = null },
        )
    }
    return { albums ->
        val movable = albums.filterNot { it.isPickedFolder }
        if (movable.isEmpty()) {
            messages.show { getString(Res.string.album_move_picked) }
        } else {
            val start = settings.organizeFolder(OrganizeKind.MOVE_FOLDER)?.let(::File)
            SystemFiles.chooseFolder(chooseTitle, start)?.let { folder ->
                settings.setOrganizeFolder(OrganizeKind.MOVE_FOLDER, folder.absolutePath)
                confirming = movable to folder
            }
        }
    }
}

/**
 * Organize: screenshots, photos not from a camera and photos without people each go into a
 * folder the user picks; photos from a camera can be put in folders by the date they were taken,
 * and their dates on disk set right; album folders can be moved. Nothing changes on disk before
 * the user confirms.
 */
@Composable
fun OrganizePage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val library = services.library
    val settings = services.settings
    val folders by library.folders.collectAsState(emptyList())
    val firstRoot = folders.firstOrNull()?.path?.let(::File)
    val screenshots by remember { library.fromSource(MediaSource.SCREENSHOTS) }.collectAsState(null)
    val notCamera by remember { library.notFromCamera() }.collectAsState(null)
    val noFaces by remember { services.people.noFaces() }.collectAsState(null)
    val faceState by services.people.state.collectAsState()
    val scan by services.scanner.state.collectAsState()
    val layout by settings.dateLayout.collectAsState()
    // Folders picked here, read again whenever one changes.
    var picked by remember { mutableIntStateOf(0) }
    fun folderOf(kind: OrganizeKind): File? = picked.let { settings.organizeFolder(kind)?.let(::File) }

    val screenshotsHome = screenshots?.let { screenshotHome(it, firstRoot?.path) }
    val moveScreenshots = rememberFolderMove(OrganizeKind.SCREENSHOTS) { screenshotsHome }
    val moveNotCamera = rememberFolderMove(OrganizeKind.NOT_CAMERA) { firstRoot?.let { File(it, "Downloaded") } }
    val moveNoFaces = rememberFolderMove(OrganizeKind.NO_FACES) { firstRoot?.let { File(it, "No people") } }
    val chooseTitle = stringResource(Res.string.org_pick_title)

    // Arranging by date and fixing dates look at the whole library: worked out when the page
    // opens, after each scan, and when the folder or layout changes.
    var plan by remember { mutableStateOf<Pair<List<FileEntity>, List<DateFolder>>?>(null) }
    var wrongDates by remember { mutableStateOf<List<FileEntity>?>(null) }
    var confirmDates by remember { mutableStateOf(false) }
    var confirmFix by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val dateBase = folderOf(OrganizeKind.BY_DATE) ?: firstRoot
    LaunchedEffect(dateBase, layout, scan is ScanState.Idle, picked, working) {
        if (scan !is ScanState.Idle || working) return@LaunchedEffect
        val leaveOut = listOf(OrganizeKind.SCREENSHOTS, OrganizeKind.NOT_CAMERA, OrganizeKind.NO_FACES).mapNotNull(::folderOf)
        plan = dateBase?.let { library.datePlan(it, layout, leaveOut) }
        wrongDates = library.wrongDates()
    }

    /** Files of [files] not in [folder] yet. */
    fun outside(files: List<FileEntity>?, folder: File?): List<FileEntity> =
        files.orEmpty().filter { folder == null || File(it.path).parentFile?.absoluteFile != folder.absoluteFile }

    LargeTitleScaffold(title = stringResource(Res.string.page_organize), subtitle = stringResource(Res.string.org_subtitle)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 32.dp),
        ) {
            Column(Modifier.widthIn(max = 900.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Spacer(Modifier.height(4.dp))

                val shotsFolder = folderOf(OrganizeKind.SCREENSHOTS)
                val shotsToMove = outside(screenshots, shotsFolder ?: screenshotsHome)
                ToolCard(
                    icon = Icons.Rounded.Screenshot,
                    color = MaterialTheme.palette.blue,
                    title = stringResource(Res.string.source_screenshots),
                    body = stringResource(Res.string.org_screenshots_body),
                    count = screenshots?.size,
                    folder = shotsFolder ?: screenshotsHome,
                    folderChosen = shotsFolder != null,
                    onView = { navigator.open(Page.Source(MediaSource.SCREENSHOTS)) },
                    onChangeFolder = {
                        SystemFiles.chooseFolder(chooseTitle, shotsFolder ?: screenshotsHome)?.let {
                            settings.setOrganizeFolder(OrganizeKind.SCREENSHOTS, it.absolutePath)
                            picked++
                        }
                    },
                    moveCount = shotsToMove.size,
                    onMove = { moveScreenshots(shotsToMove) },
                )

                val cameraFolder = folderOf(OrganizeKind.NOT_CAMERA)
                val cameraToMove = outside(notCamera, cameraFolder)
                ToolCard(
                    icon = Icons.Rounded.Download,
                    color = MaterialTheme.palette.orange,
                    title = stringResource(Res.string.page_not_camera),
                    body = stringResource(Res.string.org_not_camera_body),
                    count = notCamera?.size,
                    folder = cameraFolder,
                    folderChosen = cameraFolder != null,
                    onView = { navigator.open(Page.NotCamera) },
                    onChangeFolder = {
                        SystemFiles.chooseFolder(chooseTitle, cameraFolder ?: firstRoot)?.let {
                            settings.setOrganizeFolder(OrganizeKind.NOT_CAMERA, it.absolutePath)
                            picked++
                        }
                    },
                    moveCount = cameraToMove.size,
                    onMove = { moveNotCamera(cameraToMove) },
                )

                val facesFolder = folderOf(OrganizeKind.NO_FACES)
                val facesToMove = outside(noFaces, facesFolder)
                ToolCard(
                    icon = Icons.Rounded.PersonOff,
                    color = MaterialTheme.palette.teal,
                    title = stringResource(Res.string.page_no_faces),
                    body = stringResource(Res.string.org_no_faces_body),
                    note = when (val state = faceState) {
                        is FaceState.Off -> stringResource(Res.string.org_no_faces_off)
                        is FaceState.Scanning -> stringResource(Res.string.org_no_faces_scanning, formatCount(state.done), formatCount(state.total))
                        FaceState.Idle -> null
                    },
                    count = noFaces?.size,
                    folder = facesFolder,
                    folderChosen = facesFolder != null,
                    onView = { navigator.open(Page.NoFaces) },
                    onChangeFolder = {
                        SystemFiles.chooseFolder(chooseTitle, facesFolder ?: firstRoot)?.let {
                            settings.setOrganizeFolder(OrganizeKind.NO_FACES, it.absolutePath)
                            picked++
                        }
                    },
                    moveCount = facesToMove.size,
                    onMove = { moveNoFaces(facesToMove) },
                )

                val datePlan = plan
                ToolCard(
                    icon = Icons.Rounded.CalendarMonth,
                    color = MaterialTheme.palette.red,
                    title = stringResource(Res.string.org_dates_title),
                    body = stringResource(Res.string.org_dates_body),
                    noteIsWarning = false,
                    note = dateBase?.let {
                        stringResource(Res.string.org_dates_example, ltr(library.dateFolderOf(it, System.currentTimeMillis(), layout).absolutePath))
                    },
                    count = null,
                    folder = dateBase,
                    folderChosen = true,
                    onChangeFolder = {
                        SystemFiles.chooseFolder(chooseTitle, dateBase)?.let {
                            settings.setOrganizeFolder(OrganizeKind.BY_DATE, it.absolutePath)
                            picked++
                        }
                    },
                    moveCount = datePlan?.first?.size ?: 0,
                    moveLabel = stringResource(Res.string.org_dates_action, formatCount(datePlan?.first?.size ?: 0)),
                    onMove = { confirmDates = true },
                    working = working,
                    extra = {
                        SegmentedControl(
                            options = DateLayout.entries,
                            selected = layout,
                            label = { stringResource(if (it == DateLayout.YEAR) Res.string.org_dates_years else Res.string.org_dates_months) },
                            onSelect = settings::setDateLayout,
                            modifier = Modifier.widthIn(max = 360.dp),
                        )
                    },
                )

                val wrong = wrongDates
                ToolCard(
                    icon = Icons.Rounded.EditCalendar,
                    color = MaterialTheme.palette.purple,
                    title = stringResource(Res.string.org_fix_title),
                    body = stringResource(Res.string.org_fix_body),
                    count = null,
                    folder = null,
                    folderChosen = true,
                    showFolder = false,
                    moveCount = wrong?.size ?: 0,
                    moveLabel = if (wrong.isNullOrEmpty()) stringResource(Res.string.org_fix_none) else stringResource(Res.string.org_fix_action, formatCount(wrong.size)),
                    moveIcon = Icons.Rounded.EditCalendar,
                    onMove = { confirmFix = true },
                    working = working,
                )

                ToolCard(
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    color = MaterialTheme.palette.indigo,
                    title = stringResource(Res.string.org_folders_title),
                    body = stringResource(Res.string.org_folders_body),
                    count = null,
                    folder = null,
                    folderChosen = true,
                    showFolder = false,
                    moveCount = 1,
                    moveLabel = stringResource(Res.string.org_open_albums),
                    moveIcon = Icons.Rounded.PhotoAlbum,
                    onMove = { navigator.go(Page.Albums) },
                )

                if (scan !is ScanState.Idle) Footnote(stringResource(Res.string.org_scanning))
            }
        }
    }

    val datePlan = plan
    if (confirmDates && datePlan != null && dateBase != null) {
        val perYear = datePlan.second.groupBy { it.year }.toSortedMap(compareByDescending { it })
            .map { (year, list) -> "• $year: ${formatCount(list.sumOf { it.count })}" }
        ConfirmDialog(
            title = stringResource(Res.string.org_dates_confirm_title),
            text = stringResource(
                Res.string.org_dates_confirm_body,
                formatCount(datePlan.first.size),
                ltr(dateBase.absolutePath),
                perYear.take(MAX_YEARS_SHOWN).joinToString("\n") + if (perYear.size > MAX_YEARS_SHOWN) "\n…" else "",
            ),
            confirmLabel = stringResource(Res.string.org_move_action),
            onConfirm = {
                confirmDates = false
                working = true
                services.scope.launch {
                    settings.setOrganizeFolder(OrganizeKind.BY_DATE, dateBase.absolutePath)
                    report(messages, library.arrangeByDate(datePlan.first, dateBase, layout))
                    working = false
                    services.scanner.start()
                }
            },
            onDismiss = { confirmDates = false },
        )
    }
    val wrong = wrongDates
    if (confirmFix && !wrong.isNullOrEmpty()) {
        ConfirmDialog(
            title = stringResource(Res.string.org_fix_confirm_title),
            text = stringResource(Res.string.org_fix_confirm_body, formatCount(wrong.size)),
            confirmLabel = stringResource(Res.string.org_fix_title),
            onConfirm = {
                confirmFix = false
                working = true
                services.scope.launch {
                    val failed = library.fixDates(wrong)
                    val fixed = wrong.size - failed
                    if (fixed > 0) messages.show { getString(Res.string.org_fixed, formatCount(fixed)) }
                    if (failed > 0) messages.show { getString(Res.string.org_fix_failed, formatCount(failed)) }
                    working = false
                }
            },
            onDismiss = { confirmFix = false },
        )
    }
}

private const val MAX_YEARS_SHOWN = 12

/** One tool on the Organize page: what it does, how many, where they go, and its buttons. */
@Composable
private fun ToolCard(
    icon: ImageVector,
    color: Color,
    title: String,
    body: String,
    count: Int?,
    folder: File?,
    folderChosen: Boolean,
    moveCount: Int,
    onMove: () -> Unit,
    note: String? = null,
    noteIsWarning: Boolean = true,
    onView: (() -> Unit)? = null,
    onChangeFolder: (() -> Unit)? = null,
    moveLabel: String? = null,
    moveIcon: ImageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
    showFolder: Boolean = true,
    working: Boolean = false,
    extra: (@Composable () -> Unit)? = null,
) {
    GroupedCard {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, color, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (count != null) Text(formatCount(count), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Footnote(body, Modifier.padding(top = 8.dp))
            if (note != null) {
                Footnote(
                    note,
                    Modifier.padding(top = 4.dp),
                    color = if (noteIsWarning) MaterialTheme.palette.orange else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showFolder) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    IconBadge(Icons.Rounded.Folder, MaterialTheme.palette.gray, size = 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            folder == null -> stringResource(Res.string.org_no_folder)
                            folderChosen -> stringResource(Res.string.org_goes_to, ltr(folder.absolutePath))
                            else -> stringResource(Res.string.org_suggested, ltr(folder.absolutePath))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (extra != null) {
                Spacer(Modifier.height(12.dp))
                extra()
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TintedButton(
                    moveLabel ?: if (moveCount > 0) stringResource(Res.string.org_move_count, formatCount(moveCount)) else stringResource(Res.string.org_all_there),
                    onClick = onMove,
                    enabled = moveCount > 0 && !working,
                    icon = moveIcon,
                    compact = true,
                )
                if (onChangeFolder != null) {
                    TintedButton(
                        stringResource(if (folderChosen && folder != null) Res.string.org_change_folder else Res.string.org_choose_folder),
                        onClick = onChangeFolder,
                        color = MaterialTheme.palette.gray,
                        compact = true,
                    )
                }
                if (onView != null && (count ?: 0) > 0) {
                    TintedButton(stringResource(Res.string.org_view), onClick = onView, color = MaterialTheme.palette.gray, compact = true)
                }
            }
        }
    }
}

/** Photos and videos that didn't come from a camera: downloaded, saved from apps, received. */
@Composable
fun NotCameraPage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val files by remember { services.library.notFromCamera() }.collectAsState(null)
    val folders by services.library.folders.collectAsState(emptyList())
    val move = rememberFolderMove(OrganizeKind.NOT_CAMERA) { folders.firstOrNull()?.path?.let { File(it, "Downloaded") } }
    LibraryGridPage(
        title = stringResource(Res.string.page_not_camera),
        files = files,
        emptyIcon = Icons.Rounded.Download,
        emptyTitle = stringResource(Res.string.not_camera_empty_title),
        emptyBody = stringResource(Res.string.not_camera_empty_body),
        onBack = if (navigator.canGoBack) navigator::back else null,
        hint = stringResource(Res.string.org_not_camera_body),
        groupByYear = true,
        sortable = true,
        extraActions = {
            if (!files.isNullOrEmpty()) {
                TintedButton(stringResource(Res.string.org_move_to_folder), onClick = { move(files.orEmpty()) }, icon = Icons.AutoMirrored.Rounded.DriveFileMove, compact = true)
            }
        },
        selectionActions = { chosen, selection ->
            TintedButton(stringResource(Res.string.org_move_to_folder), onClick = {
                move(chosen)
                selection.clear()
            }, icon = Icons.AutoMirrored.Rounded.DriveFileMove, compact = true)
        },
    )
}

/** Photos where no face was found. */
@Composable
fun NoFacesPage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val files by remember { services.people.noFaces() }.collectAsState(null)
    val state by services.people.state.collectAsState()
    val folders by services.library.folders.collectAsState(emptyList())
    val move = rememberFolderMove(OrganizeKind.NO_FACES) { folders.firstOrNull()?.path?.let { File(it, "No people") } }
    val scanning = (state as? FaceState.Scanning)?.let { stringResource(Res.string.org_no_faces_scanning, formatCount(it.done), formatCount(it.total)) }
    LibraryGridPage(
        title = stringResource(Res.string.page_no_faces),
        files = files,
        emptyIcon = Icons.Rounded.PersonOff,
        emptyTitle = stringResource(Res.string.no_faces_empty_title),
        emptyBody = if (state is FaceState.Off) stringResource(Res.string.org_no_faces_off) else stringResource(Res.string.no_faces_empty_body),
        onBack = if (navigator.canGoBack) navigator::back else null,
        hint = listOfNotNull(stringResource(Res.string.org_no_faces_body), scanning).joinToString("\n"),
        groupByYear = true,
        sortable = true,
        extraActions = {
            if (!files.isNullOrEmpty()) {
                TintedButton(stringResource(Res.string.org_move_to_folder), onClick = { move(files.orEmpty()) }, icon = Icons.AutoMirrored.Rounded.DriveFileMove, compact = true)
            }
        },
        selectionActions = { chosen, selection ->
            TintedButton(stringResource(Res.string.org_move_to_folder), onClick = {
                move(chosen)
                selection.clear()
            }, icon = Icons.AutoMirrored.Rounded.DriveFileMove, compact = true)
        },
    )
}
