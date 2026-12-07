package com.sortr.app.ui.trash

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sortr.app.R
import com.sortr.app.media.ShareItem
import com.sortr.app.media.Sharing
import com.sortr.app.ui.common.formatBytes
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.common.formatDate
import com.sortr.app.ui.design.BarTextButton
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.IconBadge
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.MediaTile
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.SelectionToolbar
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.design.ToolbarItem
import com.sortr.app.ui.design.dragToSelect
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.viewer.FullScreenViewer
import com.sortr.app.ui.whatsapp.HiddenDeleteDialog
import kotlinx.coroutines.launch

@Composable
fun TrashScreen(
    onBack: () -> Unit,
    onOpenRecentlyDeleted: () -> Unit,
    viewModel: TrashViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var freedBytes by rememberSaveable { mutableStateOf<Long?>(null) }
    var freedLater by rememberSaveable { mutableStateOf(false) }
    var confirmPermanent by rememberSaveable { mutableStateOf(false) }
    var hiddenToConfirm by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectMode by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val selecting = selectMode || state.selected.isNotEmpty()
    fun stopSelecting() {
        selectMode = false
        viewModel.clearSelection()
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onDeletionResult(accepted = result.resultCode == Activity.RESULT_OK)
    }

    // An emptied Trash has nothing left to pick.
    LaunchedEffect(state.items.isEmpty()) {
        if (state.items.isEmpty()) selectMode = false
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TrashEvent.ConfirmDeletion ->
                    deleteLauncher.launch(IntentSenderRequest.Builder(event.request).build())
                is TrashEvent.Freed -> {
                    freedLater = event.later
                    freedBytes = event.bytes
                }
                is TrashEvent.ConfirmHiddenDeletion -> hiddenToConfirm = event.count
                TrashEvent.HiddenNotDeleted -> scope.launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.hidden_needs_folder_again))
                }
                TrashEvent.DeletionCancelled -> scope.launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.trash_delete_cancelled))
                }
                TrashEvent.DeletionFailed -> scope.launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.trash_delete_failed))
                }
                is TrashEvent.Restored -> scope.launch {
                    selectMode = false
                    snackbarHostState.showSnackbar(
                        resources.getQuantityString(R.plurals.trash_restored, event.count, formatCount(event.count)),
                    )
                }
            }
        }
    }

    BackHandler(enabled = selecting) { stopSelecting() }

    LargeTitleScaffold(
        title = stringResource(R.string.trash_title),
        onBack = onBack,
        actions = {
            if (selecting) {
                BarTextButton(text = stringResource(R.string.action_cancel), onClick = ::stopSelecting, bold = true)
            } else if (state.items.isNotEmpty()) {
                BarTextButton(text = stringResource(R.string.action_select), onClick = { selectMode = true })
            }
        },
        bottomBar = {
            if (selecting) {
                val chosen = state.items.filter { it.id in state.selected }
                SelectionToolbar(
                    count = state.selected.size,
                    items = listOf(
                        ToolbarItem(Icons.Rounded.RestoreFromTrash, stringResource(R.string.trash_restore), viewModel::restoreSelected, enabled = !state.busy),
                        ToolbarItem(
                            Icons.Rounded.DeleteOutline,
                            stringResource(R.string.trash_delete),
                            { viewModel.deleteSelected(permanently = false) },
                            enabled = !state.busy,
                            tint = MaterialTheme.palette.red,
                        ),
                        ToolbarItem(
                            Icons.Rounded.DeleteForever,
                            stringResource(R.string.trash_delete_permanently),
                            { viewModel.deleteSelected(permanently = true) },
                            enabled = !state.busy,
                            tint = MaterialTheme.palette.red,
                        ),
                        ToolbarItem(Icons.Rounded.Share, stringResource(R.string.action_share), {
                            Sharing.share(context, chosen.map { ShareItem(it.uri.toUri(), it.mimeType) })
                        }),
                    ),
                )
            } else if (state.items.isNotEmpty()) {
                TrashActions(
                    busy = state.busy,
                    onRestoreAll = viewModel::restoreAll,
                    onEmptyTrash = viewModel::emptyTrash,
                    onDeletePermanently = { confirmPermanent = true },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                !state.loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.items.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.DeleteOutline,
                    iconColor = MaterialTheme.palette.gray,
                    title = stringResource(R.string.trash_empty_title),
                    body = stringResource(R.string.trash_empty_body),
                ) {
                    TintedButton(
                        text = stringResource(R.string.recently_deleted_title),
                        onClick = onOpenRecentlyDeleted,
                        icon = Icons.Rounded.History,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
                else -> TrashGrid(
                    state = state,
                    selecting = selecting,
                    onOpen = { viewerIndex = it },
                    onToggle = viewModel::toggleSelection,
                    onSelectionChange = viewModel::setSelection,
                    onOpenRecentlyDeleted = onOpenRecentlyDeleted,
                )
            }
        }
    }

    viewerIndex?.let { index -> FullScreenViewer(state.items, index, onDismiss = { viewerIndex = null }) }

    hiddenToConfirm?.let { count ->
        HiddenDeleteDialog(
            count = count,
            onConfirm = {
                hiddenToConfirm = null
                viewModel.onHiddenDeletionResult(accepted = true)
            },
            onDismiss = {
                hiddenToConfirm = null
                viewModel.onHiddenDeletionResult(accepted = false)
            },
        )
    }

    freedBytes?.let { bytes ->
        AlertDialog(
            onDismissRequest = { freedBytes = null },
            icon = { IconBadge(Icons.Rounded.Check, MaterialTheme.palette.green, size = 48.dp) },
            title = { Text(stringResource(if (freedLater) R.string.trash_moved_title else R.string.trash_freed_title)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(if (freedLater) R.string.trash_freed_later else R.string.trash_freed, formatBytes(context, bytes)),
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                    if (freedLater) {
                        Text(
                            text = stringResource(R.string.trash_freed_later_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { freedBytes = null }) { Text(stringResource(R.string.action_done)) }
            },
        )
    }

    if (confirmPermanent) {
        AlertDialog(
            onDismissRequest = { confirmPermanent = false },
            title = { Text(stringResource(R.string.trash_delete_permanently_title)) },
            text = { Text(stringResource(R.string.trash_delete_permanently_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmPermanent = false
                    viewModel.deleteAllPermanently()
                }) { Text(stringResource(R.string.trash_delete_permanently), color = MaterialTheme.palette.red) }
            },
            dismissButton = {
                TextButton(onClick = { confirmPermanent = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun TrashGrid(
    state: TrashUiState,
    selecting: Boolean,
    onOpen: (index: Int) -> Unit,
    onToggle: (Long) -> Unit,
    onSelectionChange: (Set<Long>) -> Unit,
    onOpenRecentlyDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val gridState = rememberLazyGridState()
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 108.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxSize()
            .dragToSelect(gridState, state.items.map { it.id }, state.selected, onSelectionChange),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)) {
                Text(
                    text = if (state.selected.isNotEmpty()) {
                        pluralStringResource(R.plurals.trash_selected, state.selected.size, formatCount(state.selected.size))
                    } else {
                        pluralStringResource(
                            R.plurals.trash_summary,
                            state.items.size,
                            formatCount(state.items.size),
                            formatBytes(context, state.totalBytes),
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.trash_select_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.trash_recently_deleted_link),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clickable(role = Role.Button, onClick = onOpenRecentlyDeleted),
                )
            }
        }
        itemsIndexed(state.items, key = { _, photo -> photo.id }) { index, photo ->
            MediaTile(
                photo = photo,
                selected = if (selecting) photo.id in state.selected else null,
                onClick = { if (selecting) onToggle(photo.id) else onOpen(index) },
                contentDescription = stringResource(R.string.trash_photo_description, formatDate(photo.dateTaken)),
            )
        }
    }
}

@Composable
private fun TrashActions(
    busy: Boolean,
    onRestoreAll: () -> Unit,
    onEmptyTrash: () -> Unit,
    onDeletePermanently: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            TintedButton(
                text = stringResource(R.string.trash_restore_all),
                onClick = onRestoreAll,
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            PillButton(
                text = stringResource(R.string.trash_empty_action),
                onClick = onEmptyTrash,
                enabled = !busy,
                color = MaterialTheme.palette.red,
                modifier = Modifier.weight(1f),
            )
        }
        TextButton(onClick = onDeletePermanently, enabled = !busy) {
            Text(stringResource(R.string.trash_delete_all_permanently), color = MaterialTheme.palette.red)
        }
        }
    }
}
