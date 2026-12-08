package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.Album
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.Library
import com.sortr.desktop.data.MediaFiles
import com.sortr.desktop.data.RenameResult
import com.sortr.desktop.data.Selection
import com.sortr.desktop.data.YearFolder
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.action_cancel
import com.sortr.desktop.resources.album_empty_body
import com.sortr.desktop.resources.album_empty_title
import com.sortr.desktop.resources.album_invalid_name
import com.sortr.desktop.resources.album_more
import com.sortr.desktop.resources.album_organize_action
import com.sortr.desktop.resources.album_organize_body
import com.sortr.desktop.resources.album_organize_by_year
import com.sortr.desktop.resources.album_organize_title
import com.sortr.desktop.resources.album_rename
import com.sortr.desktop.resources.album_rename_body
import com.sortr.desktop.resources.album_rename_failed
import com.sortr.desktop.resources.album_rename_taken
import com.sortr.desktop.resources.album_rename_title
import com.sortr.desktop.resources.album_renamed
import com.sortr.desktop.resources.album_select_year
import com.sortr.desktop.resources.album_show_in_explorer
import com.sortr.desktop.resources.album_sort
import com.sortr.desktop.resources.all_empty_body
import com.sortr.desktop.resources.all_empty_title
import com.sortr.desktop.resources.blurry_empty_body
import com.sortr.desktop.resources.blurry_empty_title
import com.sortr.desktop.resources.blurry_hint
import com.sortr.desktop.resources.choice_delete
import com.sortr.desktop.resources.cleanup_delete_all
import com.sortr.desktop.resources.cleanup_delete_all_body
import com.sortr.desktop.resources.cleanup_delete_all_title
import com.sortr.desktop.resources.choice_favorite
import com.sortr.desktop.resources.choice_keep
import com.sortr.desktop.resources.choice_move
import com.sortr.desktop.resources.choice_private
import com.sortr.desktop.resources.favorites_empty_body
import com.sortr.desktop.resources.favorites_empty_title
import com.sortr.desktop.resources.grid_chosen
import com.sortr.desktop.resources.grid_clear
import com.sortr.desktop.resources.grid_count
import com.sortr.desktop.resources.grid_hint
import com.sortr.desktop.resources.grid_moving
import com.sortr.desktop.resources.grid_made_private
import com.sortr.desktop.resources.grid_select_all
import com.sortr.desktop.resources.grid_sort_count
import com.sortr.desktop.resources.grid_sort_these
import com.sortr.desktop.resources.groups_kept
import com.sortr.desktop.resources.grid_trashed
import com.sortr.desktop.resources.grid_unfavorite
import com.sortr.desktop.resources.moves_done
import com.sortr.desktop.resources.moves_failed
import com.sortr.desktop.resources.page_all_photos
import com.sortr.desktop.resources.groups_keep_all
import com.sortr.desktop.resources.large_empty_body
import com.sortr.desktop.resources.large_empty_title
import com.sortr.desktop.resources.large_hint
import com.sortr.desktop.resources.page_blurry
import com.sortr.desktop.resources.page_large
import com.sortr.desktop.resources.page_plain
import com.sortr.desktop.resources.plain_empty_body
import com.sortr.desktop.resources.plain_empty_title
import com.sortr.desktop.resources.plain_hint
import com.sortr.desktop.resources.page_favorites
import com.sortr.desktop.resources.page_private
import com.sortr.desktop.resources.page_videos
import com.sortr.desktop.resources.private_empty_body
import com.sortr.desktop.resources.private_empty_title
import com.sortr.desktop.resources.private_hint
import com.sortr.desktop.resources.private_take_out
import com.sortr.desktop.resources.videos_empty_body
import com.sortr.desktop.resources.videos_empty_title
import com.sortr.desktop.resources.videos_hint
import com.sortr.desktop.data.toSort
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SetupAction
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Which photos of a grid are chosen. Click chooses one, Ctrl+click adds or removes one,
 * Shift+click chooses everything from the last clicked photo; a double click opens it.
 */
class GridSelection {
    var ids by mutableStateOf(emptySet<Long>())
        private set
    private var anchor = -1
    private var lastClickAt = 0L
    private var lastClickId = -1L

    fun chosen(files: List<FileEntity>): List<FileEntity> = files.filter { it.id in ids }

    /** Returns true for a double click, which opens the photo. */
    fun click(files: List<FileEntity>, index: Int, ctrl: Boolean, shift: Boolean): Boolean {
        val file = files[index]
        val now = System.currentTimeMillis()
        val double = !ctrl && !shift && file.id == lastClickId && now - lastClickAt < DOUBLE_CLICK_MS
        lastClickAt = now
        lastClickId = file.id
        when {
            shift && anchor in files.indices -> {
                val range = (minOf(anchor, index)..maxOf(anchor, index)).map { files[it].id }
                ids = if (ctrl) ids + range else range.toSet()
            }
            ctrl -> {
                ids = if (file.id in ids) ids - file.id else ids + file.id
                anchor = index
            }
            else -> {
                ids = setOf(file.id)
                anchor = index
            }
        }
        return double
    }

    /** Adds [files] to the choice, as a year's Select button does. */
    fun add(files: List<FileEntity>) {
        ids = ids + files.map { it.id }
    }

    fun selectAll(files: List<FileEntity>) {
        ids = files.map { it.id }.toSet()
    }

    fun clear() {
        ids = emptySet()
        anchor = -1
    }

    private companion object {
        const val DOUBLE_CLICK_MS = 400L
    }
}

/**
 * A grid of square thumbnails. Ctrl+A chooses all, Escape clears, Enter opens the first chosen
 * photo and Delete calls [onDelete] for the chosen ones.
 */
@Composable
fun PhotoGrid(
    files: List<FileEntity>,
    selection: GridSelection,
    modifier: Modifier = Modifier,
    onDelete: ((List<FileEntity>) -> Unit)? = null,
    badge: @Composable BoxScope.(FileEntity) -> Unit = {},
    header: (LazyGridScope.() -> Unit)? = null,
    groupByYear: Boolean = false,
    sectionOf: ((FileEntity) -> String)? = null,
) {
    val viewer = LocalViewer.current
    val section = sectionOf ?: if (groupByYear) { file -> Library.yearOf(file.dateTaken).toString() } else null
    val state = rememberLazyGridState()
    KeyHandler(enabled = !viewer.isOpen) { event ->
        if (event.type != KeyEventType.KeyDown) return@KeyHandler false
        val ctrl = event.isCtrlPressed || event.isMetaPressed
        when {
            ctrl && event.key == Key.A -> selection.selectAll(files)
            event.key == Key.Escape && selection.ids.isNotEmpty() -> selection.clear()
            event.key == Key.Enter -> files.indexOfFirst { it.id in selection.ids }.takeIf { it >= 0 }?.let { viewer.open(files, it) }
            event.key == Key.Delete && onDelete != null && selection.ids.isNotEmpty() -> onDelete(selection.chosen(files))
            else -> return@KeyHandler false
        }
        true
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = state,
        contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        header?.invoke(this)
        if (section != null) {
            // In order, so each section is one run of the list.
            var start = 0
            while (start < files.size) {
                val title = section(files[start])
                var end = start
                while (end < files.size && section(files[end]) == title) end++
                val first = start
                val run = files.subList(first, end)
                item(key = "section-$title-$first", span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.weight(1f))
                        BarTextButton(stringResource(Res.string.album_select_year), { selection.add(run) })
                    }
                }
                items(run.size, key = { files[first + it].id }) { offset ->
                    PhotoTile(files, first + offset, selection, badge)
                }
                start = end
            }
        } else {
            itemsIndexed(files, key = { _, file -> file.id }) { index, _ ->
                PhotoTile(files, index, selection, badge)
            }
        }
    }
}

/** One square of a [PhotoGrid]. */
@Composable
private fun PhotoTile(files: List<FileEntity>, index: Int, selection: GridSelection, badge: @Composable BoxScope.(FileEntity) -> Unit) {
    val viewer = LocalViewer.current
    val file = files[index]
    val chosen = file.id in selection.ids
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)) else Modifier)
            .pointerInput(file.id, files) {
                awaitEachGesture {
                    awaitFirstDown()
                    val keys = currentEvent.keyboardModifiers
                    waitForUpOrCancellation() ?: return@awaitEachGesture
                    val open = selection.click(files, index, ctrl = keys.isCtrlPressed || keys.isMetaPressed, shift = keys.isShiftPressed)
                    if (open) viewer.open(files, index)
                }
            },
    ) {
        Thumbnail(file, Modifier.fillMaxSize())
        if (file.favorite) {
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).size(16.dp),
            )
        }
        badge(file)
        if (selection.ids.isNotEmpty()) SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

/** A full-width line in a grid, for explanations above the photos. */
fun LazyGridScope.fullLine(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

/** The bar under a grid while photos are chosen: how many, and what can be done with them. */
@Composable
fun SelectionBar(count: Int, onClear: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    if (count == 0) return
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp),
        ) {
            Text(pluralStringResource(Res.plurals.grid_chosen, count, formatCount(count)), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(8.dp))
            BarTextButton(stringResource(Res.string.grid_clear), onClear)
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                content = actions,
            )
        }
    }
}

/** What can be done with chosen photos on the library pages. */
@Composable
fun RowScope.LibraryActions(chosen: List<FileEntity>, selection: GridSelection, onMove: () -> Unit) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val library = services.library
    val p = MaterialTheme.palette
    TintedButton(stringResource(Res.string.grid_sort_these), onClick = {
        navigator.open(Page.Sort(Selection.Files(chosen.map { it.id }), SortKind.CHOSEN))
        selection.clear()
    }, icon = Icons.Rounded.Swipe, compact = true)
    TintedButton(stringResource(Res.string.choice_keep), onClick = {
        decide(services, messages, chosen, SetupAction.KEEP)
        selection.clear()
    }, icon = Icons.Rounded.Check, color = SwipeColors.Keep, compact = true)
    val allFavorite = chosen.all { it.favorite }
    TintedButton(
        stringResource(if (allFavorite) Res.string.grid_unfavorite else Res.string.choice_favorite),
        onClick = { services.scope.launch { library.setFavorite(chosen, !allFavorite) } },
        icon = if (allFavorite) Icons.Rounded.FavoriteBorder else Icons.Rounded.Favorite,
        color = p.pink,
        compact = true,
    )
    TintedButton(stringResource(Res.string.choice_move), onClick = onMove, icon = Icons.AutoMirrored.Rounded.DriveFileMove, color = p.blue, compact = true)
    TintedButton(stringResource(Res.string.choice_private), onClick = {
        decide(services, messages, chosen, SetupAction.VAULT)
        selection.clear()
    }, icon = Icons.Rounded.Lock, color = SwipeColors.Private, compact = true)
    TintedButton(stringResource(Res.string.choice_delete), onClick = {
        trash(services, messages, chosen)
        selection.clear()
    }, icon = Icons.Rounded.Delete, color = SwipeColors.Delete, compact = true)
}

/** Puts photos in Sortr's Trash. Nothing leaves the disk until the Trash is emptied and that's confirmed. */
fun trash(services: Services, messages: Messages, files: List<FileEntity>) = decide(services, messages, files, SetupAction.TRASH)

/**
 * Decides [files] the way swipes would: they show in Recent, count towards the daily goal, and
 * the message that follows has Undo.
 */
fun decide(services: Services, messages: Messages, files: List<FileEntity>, action: SetupAction) {
    if (files.isEmpty()) return
    services.scope.launch {
        val actions = services.library.decideAll(files, action)
        val count = files.size
        messages.showUndo(
            {
                when (action) {
                    SetupAction.TRASH -> getPluralString(Res.plurals.grid_trashed, count, formatCount(count))
                    SetupAction.VAULT -> getString(Res.string.grid_made_private, formatCount(count))
                    else -> getString(Res.string.groups_kept, formatCount(count))
                }
            },
        ) { services.scope.launch { services.library.undoActions(actions) } }
    }
}

/**
 * A page of photos with the usual choices: [files] null while loading. [extraActions] sit next
 * to the title; [selectionActions] come before the usual ones while photos are chosen; [hint]
 * explains the page above the photos.
 */
@Composable
fun LibraryGridPage(
    title: String,
    files: List<FileEntity>?,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyTitle: String,
    emptyBody: String,
    onBack: (() -> Unit)? = null,
    hint: String? = null,
    badge: @Composable BoxScope.(FileEntity) -> Unit = {},
    groupByYear: Boolean = false,
    sectionOf: ((FileEntity) -> String)? = null,
    extraActions: @Composable RowScope.() -> Unit = {},
    selectionActions: @Composable RowScope.(List<FileEntity>, GridSelection) -> Unit = { _, _ -> },
    key: Any = title,
    sortable: Boolean = false,
) {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val navigator = LocalNavigator.current
    val selection = remember(key) { GridSelection() }
    var moving by remember { mutableStateOf<List<FileEntity>?>(null) }
    val albums by services.library.albums().collectAsState(emptyList())
    val list = files.orEmpty()
    val chosen = selection.chosen(list)
    LargeTitleScaffold(
        title = title,
        subtitle = files?.let { pluralStringResource(Res.plurals.grid_count, it.size, formatCount(it.size)) },
        onBack = onBack,
        actions = {
            extraActions()
            if (list.isNotEmpty() && selection.ids.size < list.size) {
                BarTextButton(stringResource(Res.string.grid_select_all), { selection.selectAll(list) })
            }
            val toSort = if (sortable) list.filter { it.toSort } else emptyList()
            if (toSort.isNotEmpty()) {
                TintedButton(
                    stringResource(Res.string.grid_sort_count, formatCount(toSort.size)),
                    onClick = { navigator.open(Page.Sort(Selection.Files(toSort.map { it.id }), SortKind.CHOSEN, title)) },
                    icon = Icons.Rounded.Swipe,
                    compact = true,
                )
            }
        },
        bottomBar = {
            SelectionBar(chosen.size, selection::clear) {
                selectionActions(chosen, selection)
                LibraryActions(chosen, selection, onMove = { moving = chosen })
            }
        },
    ) {
        when {
            files == null -> Unit
            files.isEmpty() -> EmptyState(emptyIcon, emptyTitle, emptyBody)
            else -> PhotoGrid(
                files = list,
                selection = selection,
                onDelete = { trash(services, messages, it); selection.clear() },
                badge = badge,
                header = hint?.let { text -> { fullLine { Footnote(text, Modifier.padding(bottom = 8.dp)) } } },
                groupByYear = groupByYear,
                sectionOf = sectionOf,
            )
        }
    }
    moving?.let { files ->
        AlbumPickerDialog(
            albums = albums,
            onPick = { album ->
                moving = null
                selection.clear()
                services.scope.launch { services.library.sortIntoAlbum(files, album) }
                messages.show { getPluralString(Res.plurals.grid_moving, files.size, formatCount(files.size)) }
            },
            onDismiss = { moving = null },
        )
    }
}

@Composable
fun AllPhotosPage() {
    val files by LocalServices.current.library.library().collectAsState(null)
    LibraryGridPage(
        title = stringResource(Res.string.page_all_photos),
        files = files,
        emptyIcon = Icons.Rounded.PhotoLibrary,
        emptyTitle = stringResource(Res.string.all_empty_title),
        emptyBody = stringResource(Res.string.all_empty_body),
        hint = stringResource(Res.string.grid_hint),
        sortable = true,
    )
}

/**
 * One album, its photos grouped by year. ⋯ offers Rename (not for the folder the user picked)
 * and Organize by year; both change folders on disk only after the user confirms.
 */
@Composable
fun AlbumPage(album: Album) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val files by services.library.album(album.root, album.folder).collectAsState(null)
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var years by remember { mutableStateOf<List<YearFolder>?>(null) }
    LibraryGridPage(
        title = ltr(album.name),
        files = files,
        emptyIcon = Icons.Rounded.FolderOpen,
        emptyTitle = stringResource(Res.string.album_empty_title),
        emptyBody = stringResource(Res.string.album_empty_body),
        onBack = navigator::back,
        hint = ltr(album.path),
        groupByYear = true,
        extraActions = {
            TintedButton(stringResource(Res.string.album_show_in_explorer), onClick = { SystemFiles.open(album.path) }, compact = true)
            TintedButton(
                stringResource(Res.string.album_sort),
                onClick = { navigator.open(Page.Sort(Selection.Album(album.root, album.folder), SortKind.ALBUM, album.name)) },
                icon = Icons.Rounded.Swipe,
                compact = true,
            )
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(Res.string.album_more), tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!album.isPickedFolder) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.album_rename)) },
                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                menu = false
                                renaming = true
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.album_organize_by_year)) },
                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                        enabled = !files.isNullOrEmpty(),
                        onClick = {
                            menu = false
                            services.scope.launch { years = services.library.yearFolders(album) }
                        },
                    )
                }
            }
        },
    )
    if (renaming) {
        RenameAlbumDialog(
            album = album,
            onRenamed = { renamed ->
                renaming = false
                navigator.replace(Page.AlbumPage(renamed))
                messages.show { getString(Res.string.album_renamed) }
            },
            onDismiss = { renaming = false },
        )
    }
    years?.let { planned ->
        ConfirmDialog(
            title = stringResource(Res.string.album_organize_title),
            text = stringResource(
                Res.string.album_organize_body,
                planned.joinToString("\n") { "• ${ltr(it.folder.name)} (${formatCount(it.count)})" },
            ),
            confirmLabel = stringResource(Res.string.album_organize_action),
            onConfirm = {
                years = null
                services.scope.launch {
                    val result = services.library.organizeByYear(album)
                    if (result.moved > 0) messages.show { getPluralString(Res.plurals.moves_done, result.moved, formatCount(result.moved)) }
                    if (result.failed > 0) messages.show { getPluralString(Res.plurals.moves_failed, result.failed, formatCount(result.failed)) }
                }
                navigator.back()
            },
            onDismiss = { years = null },
        )
    }
}

/** Asks for an album's new name and renames its folder. Typing the name and pressing Rename is the confirmation. */
@Composable
private fun RenameAlbumDialog(album: Album, onRenamed: (Album) -> Unit, onDismiss: () -> Unit) {
    val services = LocalServices.current
    var name by remember { mutableStateOf(album.name) }
    var problem by remember { mutableStateOf<RenameResult?>(null) }
    var working by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val trimmed = name.trim()
    val valid = MediaFiles.isValidAlbumName(trimmed) && trimmed != album.name
    val rename = {
        if (valid && !working) {
            working = true
            services.scope.launch {
                val result = services.library.renameAlbum(album, trimmed)
                working = false
                if (result == RenameResult.DONE) {
                    val parent = album.folder.trimEnd('/').substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
                    onRenamed(album.copy(folder = "$parent$trimmed/"))
                } else {
                    problem = result
                }
            }
        }
    }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> rename()
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    val error = when {
        name.isNotBlank() && !MediaFiles.isValidAlbumName(trimmed) -> stringResource(Res.string.album_invalid_name)
        problem == RenameResult.NAME_TAKEN -> stringResource(Res.string.album_rename_taken)
        problem == RenameResult.FAILED -> stringResource(Res.string.album_rename_failed)
        problem == RenameResult.BAD_NAME -> stringResource(Res.string.album_invalid_name)
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.album_rename_title)) },
        text = {
            Column(Modifier.width(400.dp)) {
                Footnote(stringResource(Res.string.album_rename_body), Modifier.padding(bottom = 12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(MediaFiles.MAX_NAME)
                        problem = null
                    },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = rename, enabled = valid && !working) { Text(stringResource(Res.string.album_rename)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

@Composable
fun FavoritesPage() {
    val files by LocalServices.current.library.favorites().collectAsState(null)
    LibraryGridPage(
        title = stringResource(Res.string.page_favorites),
        files = files,
        emptyIcon = Icons.Rounded.Favorite,
        emptyTitle = stringResource(Res.string.favorites_empty_title),
        emptyBody = stringResource(Res.string.favorites_empty_body),
        sortable = true,
    )
}

@Composable
fun BlurryPage() {
    val files by LocalServices.current.library.blurry().collectAsState(null)
    CleanUpGridPage(
        title = stringResource(Res.string.page_blurry),
        // A blurry photo the user chose to keep isn't suggested again.
        files = files?.filter { it.status != PhotoStatus.KEPT.name },
        emptyIcon = Icons.Rounded.BlurOn,
        emptyTitle = stringResource(Res.string.blurry_empty_title),
        emptyBody = stringResource(Res.string.blurry_empty_body),
        hint = stringResource(Res.string.blurry_hint),
    )
}

@Composable
fun PlainPage() {
    val files by LocalServices.current.library.plain().collectAsState(null)
    CleanUpGridPage(
        title = stringResource(Res.string.page_plain),
        files = files,
        emptyIcon = Icons.Rounded.CropSquare,
        emptyTitle = stringResource(Res.string.plain_empty_title),
        emptyBody = stringResource(Res.string.plain_empty_body),
        hint = stringResource(Res.string.plain_hint),
    )
}

/**
 * Photos Sortr suggests getting rid of. Besides sorting them one by one, all of them can go to
 * the Trash at once (after a confirmation) or be kept at once; both can be undone.
 */
@Composable
private fun CleanUpGridPage(
    title: String,
    files: List<FileEntity>?,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyTitle: String,
    emptyBody: String,
    hint: String,
) {
    val services = LocalServices.current
    val messages = LocalMessages.current
    var confirming by remember { mutableStateOf<List<FileEntity>?>(null) }
    val list = files.orEmpty()
    LibraryGridPage(
        title = title,
        files = files,
        emptyIcon = emptyIcon,
        emptyTitle = emptyTitle,
        emptyBody = emptyBody,
        hint = hint,
        sortable = true,
        extraActions = {
            if (list.isNotEmpty()) {
                TintedButton(
                    stringResource(Res.string.cleanup_delete_all),
                    onClick = { confirming = list },
                    icon = Icons.Rounded.Delete,
                    color = SwipeColors.Delete,
                    compact = true,
                )
                TintedButton(
                    stringResource(Res.string.groups_keep_all),
                    onClick = { decide(services, messages, list, SetupAction.KEEP) },
                    icon = Icons.Rounded.Check,
                    color = SwipeColors.Keep,
                    compact = true,
                )
            }
        },
    )
    confirming?.let { chosen ->
        ConfirmDialog(
            title = stringResource(Res.string.cleanup_delete_all_title, formatCount(chosen.size)),
            text = stringResource(Res.string.cleanup_delete_all_body),
            confirmLabel = stringResource(Res.string.cleanup_delete_all),
            destructive = true,
            onConfirm = {
                confirming = null
                trash(services, messages, chosen)
            },
            onDismiss = { confirming = null },
        )
    }
}

@Composable
fun VideosPage() {
    val files by LocalServices.current.library.videos().collectAsState(null)
    LibraryGridPage(
        title = stringResource(Res.string.page_videos),
        files = files,
        emptyIcon = Icons.Rounded.Videocam,
        emptyTitle = stringResource(Res.string.videos_empty_title),
        emptyBody = stringResource(Res.string.videos_empty_body),
        hint = stringResource(Res.string.videos_hint),
        sortable = true,
        badge = { file -> SizeBadge(file) },
    )
}

@Composable
fun LargePage() {
    val files by LocalServices.current.library.large().collectAsState(null)
    LibraryGridPage(
        title = stringResource(Res.string.page_large),
        files = files,
        emptyIcon = Icons.Rounded.SdStorage,
        emptyTitle = stringResource(Res.string.large_empty_title),
        emptyBody = stringResource(Res.string.large_empty_body),
        hint = stringResource(Res.string.large_hint),
        sortable = true,
        badge = { file -> SizeBadge(file) },
    )
}

/** The file's size in the corner of its tile. */
@Composable
private fun BoxScope.SizeBadge(file: FileEntity) {
    Text(
        formatSize(file.size),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
