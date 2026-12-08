package com.sortr.desktop.ui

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.albums_count
import com.sortr.desktop.resources.albums_empty_body
import com.sortr.desktop.resources.albums_empty_title
import com.sortr.desktop.resources.grid_count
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
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File

/**
 * Albums are folders. Photos sorted into an album wait at the top of this page until the user
 * confirms the move, like on the phone; then they're moved into that folder.
 */
@Composable
fun AlbumsPage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val library = services.library
    val albums by library.albums().collectAsState(null)
    val pending by library.pendingMoves().collectAsState(emptyList())
    var confirming by remember { mutableStateOf<List<FileEntity>?>(null) }
    var working by remember { mutableStateOf(false) }

    LargeTitleScaffold(
        title = stringResource(Res.string.page_albums),
        subtitle = albums?.let { pluralStringResource(Res.plurals.albums_count, it.size, formatCount(it.size)) },
    ) {
        val list = albums ?: return@LargeTitleScaffold
        if (list.isEmpty() && pending.isEmpty()) {
            EmptyState(Icons.Rounded.Folder, stringResource(Res.string.albums_empty_title), stringResource(Res.string.albums_empty_body))
            return@LargeTitleScaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(180.dp),
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (pending.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    PendingMovesCard(
                        pending = pending,
                        working = working,
                        onMove = { confirming = pending },
                        onCancel = { services.scope.launch { library.cancelMoves(pending) } },
                    )
                }
            }
            items(list, key = { it.path }) { album ->
                Column(Modifier.clip(RoundedCornerShape(10.dp))) {
                    Surface(
                        onClick = { navigator.open(Page.AlbumPage(album)) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.palette.fill,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    ) {
                        val cover = album.cover
                        if (cover != null) {
                            Thumbnail(coverFile(cover), Modifier.fillMaxSize())
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
                            }
                        }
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
        }
    }

    confirming?.let { files ->
        ConfirmMovesDialog(files, onWorking = { working = it }, onClose = { confirming = null })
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
private fun coverFile(path: String) = FileEntity(
    path = path,
    root = "",
    folder = "",
    name = File(path).name,
    size = 0,
    modified = 0,
    dateTaken = 0,
    isVideo = false,
)
