package com.sortr.desktop.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.RecycleBin
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.page_trash
import com.sortr.desktop.resources.trash_confirm_action
import com.sortr.desktop.resources.trash_confirm_body
import com.sortr.desktop.resources.trash_confirm_title
import com.sortr.desktop.resources.trash_delete_chosen
import com.sortr.desktop.resources.trash_deleted
import com.sortr.desktop.resources.trash_empty
import com.sortr.desktop.resources.trash_empty_body
import com.sortr.desktop.resources.trash_empty_title
import com.sortr.desktop.resources.trash_failed
import com.sortr.desktop.resources.trash_hint
import com.sortr.desktop.resources.trash_hint_no_bin
import com.sortr.desktop.resources.trash_no_bin_action
import com.sortr.desktop.resources.trash_no_bin_body
import com.sortr.desktop.resources.trash_no_bin_title
import com.sortr.desktop.resources.trash_recycled
import com.sortr.desktop.resources.trash_restore
import com.sortr.desktop.resources.trash_restore_all
import com.sortr.desktop.resources.trash_restored
import com.sortr.desktop.resources.trash_subtitle
import com.sortr.domain.model.PhotoStatus
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Sortr's Trash. Files stay where they are until the Trash is emptied; then, after one
 * confirmation, they go to the Windows Recycle Bin. On a drive without one (some network
 * drives), Sortr asks again before deleting them for good.
 */
@Composable
fun TrashPage() {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val library = services.library
    val files by library.trash().collectAsState(null)
    val selection = remember { GridSelection() }
    var emptying by remember { mutableStateOf<List<FileEntity>?>(null) }
    var noBin by remember { mutableStateOf<List<FileEntity>?>(null) }
    var working by remember { mutableStateOf(false) }
    val list = files.orEmpty()
    val chosen = selection.chosen(list)

    fun restore(restored: List<FileEntity>) {
        services.scope.launch { library.setStatus(restored, PhotoStatus.UNREVIEWED) }
        selection.clear()
        messages.show { getPluralString(Res.plurals.trash_restored, restored.size, formatCount(restored.size)) }
    }

    LargeTitleScaffold(
        title = stringResource(Res.string.page_trash),
        subtitle = files?.let { trash ->
            pluralStringResource(Res.plurals.trash_subtitle, trash.size, formatCount(trash.size), formatSize(trash.sumOf { it.size }))
        },
        actions = {
            if (list.isNotEmpty()) {
                TintedButton(stringResource(Res.string.trash_restore_all), onClick = { restore(list) }, icon = Icons.AutoMirrored.Rounded.Undo, compact = true)
                TintedButton(
                    stringResource(Res.string.trash_empty),
                    onClick = { emptying = list },
                    enabled = !working,
                    icon = Icons.Rounded.DeleteForever,
                    color = MaterialTheme.palette.red,
                    compact = true,
                )
            }
        },
        bottomBar = {
            SelectionBar(chosen.size, selection::clear) {
                TintedButton(stringResource(Res.string.trash_restore), onClick = { restore(chosen) }, icon = Icons.AutoMirrored.Rounded.Undo, compact = true)
                TintedButton(
                    stringResource(Res.string.trash_delete_chosen),
                    onClick = { emptying = chosen },
                    enabled = !working,
                    icon = Icons.Rounded.DeleteForever,
                    color = MaterialTheme.palette.red,
                    compact = true,
                )
            }
        },
    ) {
        when {
            files == null -> Unit
            list.isEmpty() -> EmptyState(Icons.Rounded.Delete, stringResource(Res.string.trash_empty_title), stringResource(Res.string.trash_empty_body))
            else -> PhotoGrid(
                files = list,
                selection = selection,
                header = {
                    fullLine {
                        Footnote(
                            stringResource(if (RecycleBin.isAvailable) Res.string.trash_hint else Res.string.trash_hint_no_bin),
                            Modifier.padding(bottom = 8.dp),
                        )
                    }
                },
            )
        }
    }

    emptying?.let { toEmpty ->
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.trash_confirm_title, toEmpty.size, formatCount(toEmpty.size)),
            text = stringResource(Res.string.trash_confirm_body, formatSize(toEmpty.sumOf { it.size })),
            confirmLabel = stringResource(Res.string.trash_confirm_action),
            destructive = true,
            onConfirm = {
                emptying = null
                selection.clear()
                working = true
                services.scope.launch {
                    val result = library.emptyTrash(toEmpty)
                    working = false
                    if (result.recycled > 0) messages.show { getPluralString(Res.plurals.trash_recycled, result.recycled, formatCount(result.recycled)) }
                    if (result.failed > 0) messages.show { getPluralString(Res.plurals.trash_failed, result.failed, formatCount(result.failed)) }
                    if (result.noRecycleBin.isNotEmpty()) noBin = result.noRecycleBin
                }
            },
            onDismiss = { emptying = null },
        )
    }

    noBin?.let { forGood ->
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.trash_no_bin_title, forGood.size, formatCount(forGood.size)),
            text = stringResource(Res.string.trash_no_bin_body),
            confirmLabel = stringResource(Res.string.trash_no_bin_action),
            destructive = true,
            onConfirm = {
                noBin = null
                services.scope.launch {
                    val failed = library.deleteForGood(forGood)
                    val deleted = forGood.size - failed
                    if (deleted > 0) messages.show { getPluralString(Res.plurals.trash_deleted, deleted, formatCount(deleted)) }
                    if (failed > 0) messages.show { getPluralString(Res.plurals.trash_failed, failed, formatCount(failed)) }
                }
            },
            onDismiss = { noBin = null },
        )
    }
}
