package com.sortr.app.ui.trash

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestoreFromTrash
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sortr.app.R
import com.sortr.app.ui.common.formatBytes
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.common.formatDate
import com.sortr.app.ui.design.BarTextButton
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.MediaTile
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.SelectionToolbar
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.design.ToolbarItem
import com.sortr.app.ui.design.dragToSelect
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.viewer.FullScreenViewer
import kotlinx.coroutines.launch
import kotlin.math.ceil

/** The phone's own Trash ("Recently deleted"): photos stay there for 30 days and can be put back. */
@Composable
fun RecentlyDeletedScreen(
    onBack: () -> Unit,
    viewModel: RecentlyDeletedViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectMode by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val items = state.items.orEmpty()
    val selecting = selectMode || state.selected.isNotEmpty()
    fun stopSelecting() {
        selectMode = false
        viewModel.clearSelection()
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        viewModel.onResult(accepted = result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) selectMode = false
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is RecentlyDeletedEvent.Confirm -> {
                    launcher.launch(IntentSenderRequest.Builder(event.request).build())
                    null
                }
                is RecentlyDeletedEvent.Restored -> {
                    selectMode = false
                    resources.getQuantityString(R.plurals.trash_restored, event.count, formatCount(event.count))
                }
                is RecentlyDeletedEvent.Deleted -> {
                    selectMode = false
                    resources.getString(R.string.trash_freed, formatBytes(context, event.bytes))
                }
                RecentlyDeletedEvent.Cancelled -> resources.getString(R.string.recently_deleted_cancelled)
                RecentlyDeletedEvent.Failed -> resources.getString(R.string.recently_deleted_action_failed)
            }
            if (message != null) scope.launch { snackbarHostState.showSnackbar(message) }
        }
    }

    BackHandler(enabled = selecting) { stopSelecting() }

    LargeTitleScaffold(
        title = stringResource(R.string.recently_deleted_title),
        onBack = onBack,
        actions = {
            if (selecting) {
                BarTextButton(text = stringResource(R.string.action_cancel), onClick = ::stopSelecting, bold = true)
            } else if (items.isNotEmpty()) {
                BarTextButton(text = stringResource(R.string.action_select), onClick = { selectMode = true })
            }
        },
        bottomBar = {
            if (selecting) {
                SelectionToolbar(
                    count = state.selected.size,
                    items = listOf(
                        ToolbarItem(Icons.Rounded.RestoreFromTrash, stringResource(R.string.trash_restore), viewModel::restoreSelected, enabled = !state.busy),
                        ToolbarItem(
                            Icons.Rounded.DeleteForever,
                            stringResource(R.string.trash_delete_permanently),
                            viewModel::deleteSelected,
                            enabled = !state.busy,
                            tint = MaterialTheme.palette.red,
                        ),
                    ),
                )
            } else if (items.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                    ) {
                        TintedButton(
                            text = stringResource(R.string.trash_restore_all),
                            onClick = viewModel::restoreAll,
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f),
                        )
                        PillButton(
                            text = stringResource(R.string.recently_deleted_delete_all),
                            onClick = { confirmDeleteAll = true },
                            enabled = !state.busy,
                            color = MaterialTheme.palette.red,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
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
                state.items == null && !state.failed -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                items.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.History,
                    iconColor = MaterialTheme.palette.gray,
                    title = stringResource(if (state.failed) R.string.recently_deleted_failed else R.string.recently_deleted_empty_title),
                    body = stringResource(R.string.recently_deleted_empty_body),
                )
                else -> RecentlyDeletedGrid(
                    state = state,
                    selecting = selecting,
                    onOpen = { viewerIndex = it },
                    onToggle = viewModel::toggleSelection,
                    onSelectionChange = viewModel::setSelection,
                )
            }
        }
    }

    viewerIndex?.let { index -> FullScreenViewer(items.map { it.photo }, index, onDismiss = { viewerIndex = null }) }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.trash_delete_permanently_title)) },
            text = { Text(stringResource(R.string.recently_deleted_delete_all_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    viewModel.deleteAll()
                }) { Text(stringResource(R.string.trash_delete_permanently), color = MaterialTheme.palette.red) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun RecentlyDeletedGrid(
    state: RecentlyDeletedUiState,
    selecting: Boolean,
    onOpen: (index: Int) -> Unit,
    onToggle: (Long) -> Unit,
    onSelectionChange: (Set<Long>) -> Unit,
) {
    val context = LocalContext.current
    val items = state.items.orEmpty()
    val gridState = rememberLazyGridState()
    val now = remember(items) { System.currentTimeMillis() }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 108.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxSize()
            .dragToSelect(gridState, items.map { it.photo.id }, state.selected, onSelectionChange),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp)) {
                Text(
                    text = if (state.selected.isNotEmpty()) {
                        pluralStringResource(R.plurals.trash_selected, state.selected.size, formatCount(state.selected.size))
                    } else {
                        pluralStringResource(
                            R.plurals.recently_deleted_summary,
                            items.size,
                            formatCount(items.size),
                            formatBytes(context, state.totalBytes),
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.recently_deleted_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsIndexed(items, key = { _, item -> item.photo.id }) { index, item ->
            Box {
                MediaTile(
                    photo = item.photo,
                    selected = if (selecting) item.photo.id in state.selected else null,
                    onClick = { if (selecting) onToggle(item.photo.id) else onOpen(index) },
                    contentDescription = stringResource(R.string.trash_photo_description, formatDate(item.photo.dateTaken)),
                )
                if (item.expiresAt > 0) {
                    val days = ceil((item.expiresAt - now) / DAY_MS).toInt().coerceAtLeast(0)
                    Text(
                        text = pluralStringResource(R.plurals.recently_deleted_days_left, days, formatCount(days)),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

private const val DAY_MS = 24.0 * 60 * 60 * 1000
