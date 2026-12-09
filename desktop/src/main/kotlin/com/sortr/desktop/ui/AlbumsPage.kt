package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.Album
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.Library
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.albums_count
import com.sortr.desktop.resources.albums_empty_body
import com.sortr.desktop.resources.albums_empty_title
import com.sortr.desktop.resources.albums_merge
import com.sortr.desktop.resources.albums_select
import com.sortr.desktop.resources.albums_select_done
import com.sortr.desktop.resources.albums_select_hint
import com.sortr.desktop.resources.albums_sort_largest
import com.sortr.desktop.resources.albums_sort_most
import com.sortr.desktop.resources.albums_sort_name
import com.sortr.desktop.resources.albums_sort_recent
import com.sortr.desktop.resources.albums_sort_year
import com.sortr.desktop.resources.grid_count
import com.sortr.desktop.resources.merge_body
import com.sortr.desktop.resources.merge_confirm_body
import com.sortr.desktop.resources.merge_confirm_title
import com.sortr.desktop.resources.merge_title
import com.sortr.desktop.resources.moves_cancel
import com.sortr.desktop.resources.moves_confirm_action
import com.sortr.desktop.resources.moves_confirm_body
import com.sortr.desktop.resources.moves_confirm_title
import com.sortr.desktop.resources.moves_done
import com.sortr.desktop.resources.moves_failed
import com.sortr.desktop.resources.moves_move_now
import com.sortr.desktop.resources.moves_waiting
import com.sortr.desktop.resources.moves_waiting_body
import com.sortr.desktop.resources.page_albums
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.text.Collator
import com.sortr.desktop.resources.albums_move_to
import com.sortr.desktop.data.MediaFiles

/** How the album list is ordered, like on the phone. */
enum class AlbumSort(val label: StringResource) {
    MOST(Res.string.albums_sort_most),
    LARGEST(Res.string.albums_sort_largest),
    NAME(Res.string.albums_sort_name),
    RECENT(Res.string.albums_sort_recent),
    YEAR(Res.string.albums_sort_year),
}

/**
 * Albums are folders. Photos sorted into an album wait at the top of this page until the user
 * confirms the move, like on the phone; then they're moved into that folder. Choosing two or
 * more albums (Select, or Ctrl+click) offers Merge.
 */
@Composable
fun AlbumsPage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val library = services.library
    val albums by library.albums().collectAsState(null)
    val pending by library.pendingMoves().collectAsState(emptyList())
    val sortName by services.settings.albumSort.collectAsState()
    val sort = AlbumSort.entries.firstOrNull { it.name == sortName } ?: AlbumSort.MOST
    var confirming by remember { mutableStateOf<List<FileEntity>?>(null) }
    var working by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(emptySet<String>()) }
    var merging by remember { mutableStateOf<List<Album>?>(null) }
    var mergeInto by remember { mutableStateOf<MergePlan?>(null) }
    val list = albums.orEmpty()
    val chosenAlbums = list.filter { it.path in chosen }
    val clearChoice = {
        chosen = emptySet()
        selecting = false
    }
    val moveAlbums = rememberAlbumMove { clearChoice() }

    KeyHandler(enabled = selecting || chosen.isNotEmpty()) { event ->
        if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return@KeyHandler false
        clearChoice()
        true
    }

    LargeTitleScaffold(
        title = stringResource(Res.string.page_albums),
        subtitle = albums?.let { pluralStringResource(Res.plurals.albums_count, it.size, formatCount(it.size)) },
        actions = {
            if (list.isNotEmpty()) {
                TintedButton(
                    stringResource(if (selecting) Res.string.albums_select_done else Res.string.albums_select),
                    onClick = { if (selecting) clearChoice() else selecting = true },
                    compact = true,
                )
            }
        },
        bottomBar = {
            SelectionBar(chosenAlbums.size, clearChoice) {
                TintedButton(
                    stringResource(Res.string.albums_merge),
                    onClick = { merging = chosenAlbums },
                    enabled = chosenAlbums.size >= 2,
                    icon = Icons.Rounded.CallMerge,
                    compact = true,
                )
                TintedButton(
                    stringResource(Res.string.albums_move_to),
                    onClick = { moveAlbums(chosenAlbums) },
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    compact = true,
                )
            }
        },
    ) {
        if (albums == null) return@LargeTitleScaffold
        if (list.isEmpty() && pending.isEmpty()) {
            EmptyState(Icons.Rounded.Folder, stringResource(Res.string.albums_empty_title), stringResource(Res.string.albums_empty_body))
            return@LargeTitleScaffold
        }
        val sorted = remember(list, sort) { sortAlbums(list, sort) }
        val choosing = selecting || chosen.isNotEmpty()
        val tile: @Composable (Album) -> Unit = { album ->
            AlbumTile(
                album = album,
                chosen = album.path in chosen,
                choosing = choosing,
                onClick = { ctrl ->
                    if (choosing || ctrl) {
                        chosen = if (album.path in chosen) chosen - album.path else chosen + album.path
                    } else {
                        navigator.open(Page.AlbumPage(album))
                    }
                },
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(180.dp),
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (list.size > 1) {
                fullLine {
                    SegmentedControl(
                        options = AlbumSort.entries,
                        selected = sort,
                        label = { stringResource(it.label) },
                        onSelect = { services.settings.setAlbumSort(it.name) },
                        modifier = Modifier.widthIn(max = 620.dp),
                    )
                }
            }
            if (selecting) fullLine { Footnote(stringResource(Res.string.albums_select_hint)) }
            if (pending.isNotEmpty()) {
                fullLine {
                    PendingMovesCard(
                        pending = pending,
                        working = working,
                        onMove = { confirming = pending },
                        onCancel = { services.scope.launch { library.cancelMoves(pending) } },
                    )
                }
            }
            if (sort == AlbumSort.YEAR) {
                sorted.groupBy { Library.yearOf(it.newest) }.forEach { (year, group) ->
                    item(key = "year-$year", span = { GridItemSpan(maxLineSpan) }) {
                        Text(year.toString(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(group, key = { it.path }) { tile(it) }
                }
            } else {
                items(sorted, key = { it.path }) { tile(it) }
            }
        }
    }

    confirming?.let { files ->
        ConfirmMovesDialog(files, onWorking = { working = it }, onClose = { confirming = null })
    }
    merging?.let { sources ->
        AlbumPickerDialog(
            albums = sources,
            title = stringResource(Res.string.merge_title),
            body = stringResource(Res.string.merge_body),
            onPick = { pick ->
                merging = null
                val target = File(pick).takeIf { it.isAbsolute } ?: File(sources.first().root, pick)
                services.scope.launch { mergeInto = MergePlan(sources, target, library.mergeCount(sources, target)) }
            },
            onDismiss = { merging = null },
        )
    }
    mergeInto?.let { (sources, target, moving) ->
        ConfirmDialog(
            title = stringResource(Res.string.merge_confirm_title, ltr(target.name)),
            text = pluralStringResource(Res.plurals.merge_confirm_body, moving, formatCount(moving), ltr(target.absolutePath)),
            confirmLabel = stringResource(Res.string.albums_merge),
            onConfirm = {
                mergeInto = null
                clearChoice()
                working = true
                services.scope.launch {
                    val result = library.mergeAlbums(sources, target)
                    working = false
                    if (result.moved > 0) messages.show { getPluralString(Res.plurals.moves_done, result.moved, formatCount(result.moved)) }
                    if (result.failed > 0) messages.show { getPluralString(Res.plurals.moves_failed, result.failed, formatCount(result.failed)) }
                }
            },
            onDismiss = { mergeInto = null },
        )
    }
}

/** What Merge is about to do, for its confirmation: every file of [sources] moves into [target]. */
private data class MergePlan(val sources: List<Album>, val target: File, val count: Int)

private fun sortAlbums(albums: List<Album>, sort: AlbumSort): List<Album> {
    val byName = Collator.getInstance()
    return when (sort) {
        AlbumSort.MOST -> albums.sortedByDescending { it.count }
        AlbumSort.LARGEST -> albums.sortedByDescending { it.size }
        AlbumSort.NAME -> albums.sortedWith { a, b -> byName.compare(a.name, b.name) }
        AlbumSort.RECENT, AlbumSort.YEAR -> albums.sortedByDescending { it.newest }
    }
}

/** An album's cover, name and count. A click opens it, or chooses it while albums are being chosen. */
@Composable
private fun AlbumTile(album: Album, chosen: Boolean, choosing: Boolean, onClick: (ctrl: Boolean) -> Unit) {
    Column(
        Modifier.pointerInput(album.path, choosing) {
            awaitEachGesture {
                awaitFirstDown()
                val keys = currentEvent.keyboardModifiers
                waitForUpOrCancellation() ?: return@awaitEachGesture
                onClick(keys.isCtrlPressed || keys.isMetaPressed)
            }
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.palette.fill)
                .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val cover = album.cover
            if (cover != null) {
                Thumbnail(coverFile(cover), Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
            }
            if (choosing) SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Text(
            ltr(album.name),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            pluralStringResource(Res.plurals.grid_count, album.count, formatCount(album.count)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The one confirmation before photos waiting for an album are moved into its folder: lists the
 * folders, then moves them and says how it went.
 */
@Composable
fun ConfirmMovesDialog(files: List<FileEntity>, onWorking: (Boolean) -> Unit, onClose: () -> Unit) {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val folders = files.mapNotNull { it.pendingMove }.distinct()
    ConfirmDialog(
        title = pluralStringResource(Res.plurals.moves_confirm_title, files.size, formatCount(files.size)),
        text = stringResource(Res.string.moves_confirm_body, folders.joinToString("\n") { "• ${ltr(it)}" }),
        confirmLabel = stringResource(Res.string.moves_confirm_action),
        onConfirm = {
            onClose()
            onWorking(true)
            services.scope.launch {
                val result = services.library.applyMoves(files)
                onWorking(false)
                if (result.moved > 0) messages.show { getPluralString(Res.plurals.moves_done, result.moved, formatCount(result.moved)) }
                if (result.failed > 0) messages.show { getPluralString(Res.plurals.moves_failed, result.failed, formatCount(result.failed)) }
            }
        },
        onDismiss = onClose,
    )
}

/** Photos sorted into albums, waiting for one confirmation before they move. */
@Composable
private fun PendingMovesCard(pending: List<FileEntity>, working: Boolean, onMove: () -> Unit, onCancel: () -> Unit) {
    GroupedCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            IconBadge(Icons.AutoMirrored.Rounded.DriveFileMove, MaterialTheme.palette.blue, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(Res.plurals.moves_waiting, pending.size, formatCount(pending.size)), style = MaterialTheme.typography.titleMedium)
                Footnote(stringResource(Res.string.moves_waiting_body))
            }
            Spacer(Modifier.width(12.dp))
            TintedButton(stringResource(Res.string.moves_cancel), onClick = onCancel, color = MaterialTheme.palette.gray, compact = true)
            Spacer(Modifier.width(8.dp))
            TintedButton(stringResource(Res.string.moves_move_now), onClick = onMove, enabled = !working, compact = true)
        }
    }
}

/** Just enough of a file for its thumbnail. */
internal fun coverFile(path: String) = FileEntity(
    path = path,
    root = "",
    folder = "",
    name = File(path).name,
    size = 0,
    modified = 0,
    dateTaken = 0,
    isVideo = MediaFiles.isVideo(path),
)
