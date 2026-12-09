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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import com.sortr.desktop.resources.album_move_folder
import com.sortr.desktop.resources.grid_copied
import com.sortr.desktop.resources.grid_copy
import com.sortr.desktop.resources.grid_move_to_album
import com.sortr.desktop.resources.grid_move_to_trash
import com.sortr.desktop.resources.grid_open
import com.sortr.desktop.resources.search_clear
import com.sortr.desktop.resources.search_found
import com.sortr.desktop.resources.search_hint
import com.sortr.desktop.resources.search_none
import com.sortr.desktop.resources.search_placeholder
import com.sortr.desktop.resources.viewer_show_in_folder

/**
 * Which photos of a grid are chosen. A click chooses or unchooses a photo and a double click
 * opens it (or, with "Clicking a photo opens it", a click opens); Ctrl+click always chooses or
 * unchooses, and Shift+click chooses everything from the last clicked photo.
 */
class GridSelection {
    var ids by mutableStateOf(emptySet<Long>())
        private set
    private var anchor = -1
    private var lastClickAt = 0L
    private var lastClickId = -1L
    private var beforeClick = emptySet<Long>()

    fun chosen(files: List<FileEntity>): List<FileEntity> = files.filter { it.id in ids }

    /** Returns true when the photo should open. */
    fun click(files: List<FileEntity>, index: Int, ctrl: Boolean, shift: Boolean, clickOpens: Boolean): Boolean {
        val file = files[index]
        val now = System.currentTimeMillis()
        val double = !ctrl && !shift && file.id == lastClickId && now - lastClickAt < DOUBLE_CLICK_MS
        // A third quick click starts again rather than opening twice.
        lastClickAt = if (double) 0L else now
        lastClickId = file.id
        if (clickOpens && !ctrl && !shift) return true
        if (double) {
            // The double click's first click chose or unchose the photo: that's put back.
            ids = beforeClick
            return true
        }
        beforeClick = ids
        if (shift && anchor in files.indices) {
            ids = ids + (minOf(anchor, index)..maxOf(anchor, index)).map { files[it].id }
        } else {
            ids = if (file.id in ids) ids - file.id else ids + file.id
            anchor = index
        }
        return false
    }

    /** Adds [files] to the choice, as a year's Select button does. */
    fun add(files: List<FileEntity>) {
        ids = ids + files.map { it.id }
    }

    /** Exactly these, as dragging a box over photos chooses. */
    fun set(chosen: Set<Long>) {
        ids = chosen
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

/** A box being dragged over a grid to choose photos: [start] where it began, in the grid's own place. */
private class Band(val start: Offset, val base: Set<Long>) {
    var end by mutableStateOf(start)

    /** How far the grid scrolled since, so the box keeps its start while the grid moves. */
    var scrolled by mutableFloatStateOf(0f)
    var speed = 0f

    /** Photos the box went over that have since scrolled out of sight. */
    val swept = HashSet<Long>()

    val rect: Rect
        get() {
            val startY = start.y - scrolled
            return Rect(minOf(start.x, end.x), minOf(startY, end.y), maxOf(start.x, end.x), maxOf(startY, end.y))
        }
}

/**
 * A grid of square thumbnails. Ctrl+A chooses all, Escape clears, Enter opens the first chosen
 * photo, Ctrl+C copies the chosen ones and Delete calls [onDelete] for them. Dragging a box
 * over photos chooses them; Ctrl and the mouse wheel (or Ctrl and + or −) make photos bigger or
 * smaller. A right click offers [menu] for the photo, or for all the chosen ones.
 */
@OptIn(ExperimentalComposeUiApi::class)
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
    menu: (List<FileEntity>) -> List<ContextMenuItem> = { emptyList() },
) {
    val viewer = LocalViewer.current
    val services = LocalServices.current
    val messages = LocalMessages.current
    val settings = services.settings
    val tile by settings.tileSize.collectAsState()
    val clickOpens by settings.clickOpens.collectAsState()
    val section = sectionOf ?: if (groupByYear) { file -> Library.yearOf(file.dateTaken).toString() } else null
    val state = rememberLazyGridState()
    var band by remember { mutableStateOf<Band?>(null) }
    val bandColor = MaterialTheme.colorScheme.primary

    fun copy(chosen: List<FileEntity>) {
        if (chosen.isEmpty()) return
        services.scope.launch {
            withContext(Dispatchers.IO) { SystemFiles.copy(chosen) }
            messages.show { getString(Res.string.grid_copied, formatCount(chosen.size)) }
        }
    }

    // The right-click menu: what's common to every grid, then the page's own choices.
    val openLabel = stringResource(Res.string.grid_open)
    val copyLabel = stringResource(Res.string.grid_copy)
    val folderLabel = stringResource(Res.string.viewer_show_in_folder)
    fun menuFor(file: FileEntity): List<ContextMenuItem> {
        val targets = if (file.id in selection.ids) selection.chosen(files) else listOf(file)
        return buildList {
            if (targets.size == 1) add(ContextMenuItem(openLabel) { viewer.open(files, files.indexOf(file)) })
            add(ContextMenuItem(copyLabel) { copy(targets) })
            if (targets.size == 1) add(ContextMenuItem(folderLabel) { SystemFiles.showInFolder(file.path) })
            addAll(menu(targets))
        }
    }

    fun updateBand(b: Band) {
        val rect = b.rect
        val seen = HashSet<Long>()
        val hit = HashSet<Long>()
        state.layoutInfo.visibleItemsInfo.forEach { item ->
            val id = item.key as? Long ?: return@forEach
            seen += id
            val bounds = Rect(
                item.offset.x.toFloat(),
                item.offset.y.toFloat(),
                (item.offset.x + item.size.width).toFloat(),
                (item.offset.y + item.size.height).toFloat(),
            )
            if (bounds.overlaps(rect)) hit += id
        }
        b.swept.retainAll { it !in seen }
        b.swept += hit
        selection.set(b.base + b.swept)
    }

    KeyHandler(enabled = !viewer.isOpen) { event ->
        if (event.type != KeyEventType.KeyDown) return@KeyHandler false
        val ctrl = event.isCtrlPressed || event.isMetaPressed
        when {
            ctrl && event.key == Key.A -> selection.selectAll(files)
            ctrl && event.key == Key.C && selection.ids.isNotEmpty() -> copy(selection.chosen(files))
            ctrl && (event.key == Key.Equals || event.key == Key.Plus || event.key == Key.NumPadAdd) -> settings.setTileSize(tile + TILE_STEP)
            ctrl && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> settings.setTileSize(tile - TILE_STEP)
            event.key == Key.Escape && selection.ids.isNotEmpty() -> selection.clear()
            event.key == Key.Enter -> files.indexOfFirst { it.id in selection.ids }.takeIf { it >= 0 }?.let { viewer.open(files, it) }
            event.key == Key.Delete && onDelete != null && selection.ids.isNotEmpty() -> onDelete(selection.chosen(files))
            else -> return@KeyHandler false
        }
        true
    }

    // While a box is dragged near the top or bottom, the grid scrolls along.
    LaunchedEffect(band) {
        val b = band ?: return@LaunchedEffect
        while (true) {
            if (b.speed != 0f) {
                b.scrolled += state.scrollBy(b.speed)
                updateBand(b)
            }
            delay(16)
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
                if (event.keyboardModifiers.isCtrlPressed) {
                    val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (dy != 0f) settings.setTileSize(tile - (dy * TILE_STEP).toInt())
                    event.changes.forEach { it.consume() }
                }
            }
            .pointerInput(files) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.type != PointerType.Mouse || !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                    val keys = currentEvent.keyboardModifiers
                    val adding = keys.isCtrlPressed || keys.isShiftPressed || keys.isMetaPressed
                    var dragged: Band? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (dragged == null && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragged = Band(down.position, if (adding) selection.ids else emptySet()).also { band = it }
                        }
                        val b = dragged ?: continue
                        change.consume()
                        b.end = change.position
                        val edge = EDGE.toPx()
                        b.speed = when {
                            change.position.y < edge -> -(edge - change.position.y) / 3
                            change.position.y > size.height - edge -> (change.position.y - (size.height - edge)) / 3
                            else -> 0f
                        }
                        updateBand(b)
                    }
                    band = null
                }
            },
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(tile.dp),
            state = state,
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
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
                            Spacer(Modifier.width(10.dp))
                            Footnote(formatCount(run.size))
                            Spacer(Modifier.weight(1f))
                            BarTextButton(stringResource(Res.string.album_select_year), { selection.add(run) })
                        }
                    }
                    items(run.size, key = { files[first + it].id }) { offset ->
                        PhotoTile(files, first + offset, selection, clickOpens, badge, ::menuFor)
                    }
                    start = end
                }
            } else {
                itemsIndexed(files, key = { _, file -> file.id }) { index, _ ->
                    PhotoTile(files, index, selection, clickOpens, badge, ::menuFor)
                }
            }
        }
        band?.let { b ->
            Canvas(Modifier.fillMaxSize()) {
                val rect = b.rect
                drawRect(bandColor.copy(alpha = 0.15f), rect.topLeft, rect.size)
                drawRect(bandColor, rect.topLeft, rect.size, style = Stroke(1.dp.toPx()))
            }
        }
    }
}

private const val TILE_STEP = 20
private val EDGE = 48.dp

/**
 * Clicks on a photo outside a grid: a click calls [onChoose] and a double click [onOpen] (the
 * second click undoes the first's choice by calling [onChoose] again); with [clickOpens], a
 * click opens. Only the left button: the right one is for menus.
 */
fun Modifier.photoClicks(key: Any, clickOpens: Boolean, onChoose: () -> Unit, onOpen: () -> Unit): Modifier = composed {
    val choose by rememberUpdatedState(onChoose)
    val open by rememberUpdatedState(onOpen)
    val lastUp = remember { longArrayOf(0L) }
    pointerInput(key, clickOpens) {
        awaitEachGesture {
            awaitFirstDown()
            if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            up.consume()
            when {
                clickOpens -> open()
                up.uptimeMillis - lastUp[0] < viewConfiguration.doubleTapTimeoutMillis -> {
                    lastUp[0] = 0L
                    choose()
                    open()
                }
                else -> {
                    lastUp[0] = up.uptimeMillis
                    choose()
                }
            }
        }
    }
}

/** One square of a [PhotoGrid]. Hovering shows a circle to choose it and a button to open it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoTile(
    files: List<FileEntity>,
    index: Int,
    selection: GridSelection,
    clickOpens: Boolean,
    badge: @Composable BoxScope.(FileEntity) -> Unit,
    menu: (FileEntity) -> List<ContextMenuItem>,
) {
    val viewer = LocalViewer.current
    val file = files[index]
    val chosen = file.id in selection.ids
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    ContextMenuArea(items = { menu(file) }) {
        Box(
            Modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp))
                .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)) else Modifier)
                .hoverable(hover)
                .pointerInput(file.id, files, clickOpens) {
                    awaitEachGesture {
                        awaitFirstDown()
                        // The right button opens the menu instead.
                        if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                        val keys = currentEvent.keyboardModifiers
                        waitForUpOrCancellation() ?: return@awaitEachGesture
                        val open = selection.click(files, index, ctrl = keys.isCtrlPressed || keys.isMetaPressed, shift = keys.isShiftPressed, clickOpens = clickOpens)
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
            if (selection.ids.isNotEmpty() || (hovered && !clickOpens)) SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(6.dp))
            if (hovered && !clickOpens) {
                HoverHint(stringResource(Res.string.grid_open), Modifier.align(Alignment.TopStart).padding(6.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { viewer.open(files, index) },
                    ) {
                        Icon(Icons.Rounded.OpenInFull, contentDescription = stringResource(Res.string.grid_open), tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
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
    searchable: Boolean = false,
) {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val navigator = LocalNavigator.current
    val selection = remember(key) { GridSelection() }
    var moving by remember { mutableStateOf<List<FileEntity>?>(null) }
    var query by remember(key) { mutableStateOf("") }
    val albums by services.library.albums().collectAsState(emptyList())
    val everything = files.orEmpty()
    val list = remember(everything, query) { if (query.isBlank()) everything else everything.filter { matches(it, query) } }
    val chosen = selection.chosen(list)
    val library = services.library
    val labels = MenuLabels(
        sort = stringResource(Res.string.grid_sort_these),
        keep = stringResource(Res.string.choice_keep),
        favorite = stringResource(Res.string.choice_favorite),
        unfavorite = stringResource(Res.string.grid_unfavorite),
        move = stringResource(Res.string.grid_move_to_album),
        private = stringResource(Res.string.choice_private),
        delete = stringResource(Res.string.grid_move_to_trash),
    )
    val menu: (List<FileEntity>) -> List<ContextMenuItem> = { targets ->
        val allFavorite = targets.all { it.favorite }
        listOf(
            ContextMenuItem(labels.sort) {
                navigator.open(Page.Sort(Selection.Files(targets.map { it.id }), SortKind.CHOSEN))
                selection.clear()
            },
            ContextMenuItem(labels.keep) { decide(services, messages, targets, SetupAction.KEEP) },
            ContextMenuItem(if (allFavorite) labels.unfavorite else labels.favorite) {
                services.scope.launch { library.setFavorite(targets, !allFavorite) }
            },
            ContextMenuItem(labels.move) { moving = targets },
            ContextMenuItem(labels.private) {
                decide(services, messages, targets, SetupAction.VAULT)
                selection.clear()
            },
            ContextMenuItem(labels.delete) {
                trash(services, messages, targets)
                selection.clear()
            },
        )
    }
    LargeTitleScaffold(
        title = title,
        subtitle = files?.let {
            if (query.isBlank()) {
                pluralStringResource(Res.plurals.grid_count, it.size, formatCount(it.size))
            } else {
                stringResource(Res.string.search_found, formatCount(list.size), formatCount(it.size))
            }
        },
        onBack = onBack,
        actions = {
            if (searchable && everything.isNotEmpty()) SearchField(query, { query = it })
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
            list.isEmpty() -> EmptyState(Icons.Rounded.Search, stringResource(Res.string.search_none, query.trim()), stringResource(Res.string.search_hint))
            else -> PhotoGrid(
                files = list,
                selection = selection,
                onDelete = { trash(services, messages, it); selection.clear() },
                badge = badge,
                header = hint?.let { text -> { fullLine { Footnote(text, Modifier.padding(bottom = 8.dp)) } } },
                groupByYear = groupByYear,
                sectionOf = sectionOf,
                menu = menu,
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

/** The labels of the right-click menu, read once per page. */
private class MenuLabels(
    val sort: String,
    val keep: String,
    val favorite: String,
    val unfavorite: String,
    val move: String,
    val private: String,
    val delete: String,
)

/**
 * Whether [file] fits what was typed: every word must be in its name, its folder, or when it
 * was taken (the year, or the month's name).
 */
private fun matches(file: FileEntity, query: String): Boolean {
    val date = Instant.ofEpochMilli(file.dateTaken).atZone(ZoneId.systemDefault())
    val text = listOf(
        file.name,
        File(file.root).name,
        file.folder,
        date.year.toString(),
        date.month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
        date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
    ).joinToString(" ").lowercase()
    return query.lowercase().split(' ').filter { it.isNotBlank() }.all { it in text }
}

/** A small search box for a page's title bar. Escape empties it. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.search_placeholder), style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.search_clear), modifier = Modifier.size(18.dp))
                }
            }
        } else {
            null
        },
        textStyle = MaterialTheme.typography.bodyMedium,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .width(280.dp)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && query.isNotEmpty()) {
                    onChange("")
                    true
                } else {
                    false
                }
            },
    )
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
        searchable = true,
        groupByYear = true,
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
    val moveFolder = rememberAlbumMove { navigator.back() }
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
                    if (!album.isPickedFolder) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.album_move_folder)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null) },
                            onClick = {
                                menu = false
                                moveFolder(listOf(album))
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
