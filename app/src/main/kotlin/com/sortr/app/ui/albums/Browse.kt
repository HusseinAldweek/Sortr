package com.sortr.app.ui.albums

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.LabelOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.media.DeleteRequestFactory
import com.sortr.app.media.Favorites
import com.sortr.app.media.WriteRequestFactory
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.common.formatYear
import com.sortr.app.ui.common.yearOf
import com.sortr.app.ui.design.BarTextButton
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.MediaTile
import com.sortr.app.ui.design.SelectionToolbar
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.design.ToolbarItem
import com.sortr.app.ui.design.dragToSelect
import com.sortr.app.ui.library.countSummary
import com.sortr.app.ui.places.rememberPhotoSharer
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.videos.ShrinkSheet
import com.sortr.app.ui.videos.shrinkable
import com.sortr.app.ui.viewer.FullScreenViewer
import com.sortr.data.media.MediaLocator
import com.sortr.domain.model.Album
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.Decision
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PhotoRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a page of photos can do with a selection: move it to an album or put it in the Trash. */
abstract class BrowseViewModel(
    library: LibraryRepository,
    private val photoRepository: PhotoRepository,
    writeRequests: WriteRequestFactory,
    deleteRequests: DeleteRequestFactory,
    locator: MediaLocator,
) : MovingViewModel(library, writeRequests, deleteRequests, locator) {

    val albums: StateFlow<List<Album>> = library.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _trashed = Channel<Int>(Channel.BUFFERED)

    /** How many photos the last Delete moved to the Trash, for the Undo message. */
    val trashed: Flow<Int> = _trashed.receiveAsFlow()

    private var lastTrash: List<Decision> = emptyList()

    /** After photos were taken out of a category: how many similar ones left it with them. */
    open val categoryFollowers: Flow<Int> = emptyFlow()

    open fun move(photos: List<Photo>, target: String) = startMove(photos, target)

    /** Moves the photos to Sortr's Trash, like swiping left. */
    fun trash(photos: List<Photo>) {
        if (photos.isEmpty()) return
        viewModelScope.launch {
            lastTrash = photoRepository.applyDecisions(photos.filter { it.status != PhotoStatus.TRASHED }, SwipeAction.DELETE)
            _trashed.send(lastTrash.size)
        }
    }

    fun undoTrash() {
        val decisions = lastTrash
        lastTrash = emptyList()
        viewModelScope.launch { photoRepository.undoDecisions(decisions) }
    }
}

/**
 * A page of photos and videos: what's there with a Sort button, then the grid. Tapping a photo
 * opens it; Select, or holding one and dragging, picks photos to share, move or delete.
 */
@Composable
fun PhotoBrowser(
    title: String,
    photos: List<Photo>?,
    viewModel: BrowseViewModel,
    onBack: () -> Unit,
    onSort: () -> Unit,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyBody: String,
    byYear: Boolean = true,
    sortLabel: String = stringResource(R.string.person_sort_photos),
    /** The album these photos are in, left out of the Move to… list. */
    currentAlbum: String? = null,
    /** Adds "More like this" to the photo viewer. */
    onMoreLikeThis: ((Photo) -> Unit)? = null,
    /** A category page: the label of the selection action that takes photos out of it. */
    removeLabel: String? = null,
    onRemove: (List<Photo>) -> Unit = {},
    menu: @Composable () -> Unit = {},
) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val moving by viewModel.moving.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selected by rememberSaveable { mutableStateOf(setOf<Long>()) }
    var selectMode by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var shrinking by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val gridState = rememberLazyGridState()

    MoveEffects(viewModel, snackbarHostState)
    LaunchedEffect(viewModel) {
        viewModel.trashed.collect { count ->
            val result = snackbarHostState.showSnackbar(
                message = resources.getQuantityString(R.plurals.dup_trashed, count, formatCount(count)),
                actionLabel = resources.getString(R.string.action_undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoTrash()
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.categoryFollowers.collect { count ->
            if (count > 0) snackbarHostState.showSnackbar(resources.getQuantityString(R.plurals.category_removed_similar, count, formatCount(count)))
        }
    }

    val items = photos.orEmpty()
    val selecting = selectMode || selected.isNotEmpty()
    fun stopSelecting() {
        selectMode = false
        selected = emptySet()
    }
    BackHandler(enabled = selecting) { stopSelecting() }
    val share = rememberPhotoSharer()
    val selectedPhotos = items.filter { it.id in selected }
    val markable = selectedPhotos.filter(Favorites::canMark)
    val shrinkableVideos = shrinkable(selectedPhotos)
    // Every selected photo is a favorite already: the button takes them out instead.
    val unfavorite = markable.isNotEmpty() && markable.all { it.isFavorite }
    val favoriteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) stopSelecting()
    }
    // Already in display order, so grouping keeps the newest year first.
    val groups = remember(items, byYear) { if (byYear) items.groupBy { yearOf(it.dateTaken) }.toList() else listOf(null to items) }

    LargeTitleScaffold(
        title = title,
        onBack = if (selecting) null else onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            if (selecting) {
                BarTextButton(text = stringResource(R.string.action_select_all), onClick = { selected = items.map { it.id }.toSet() })
                BarTextButton(text = stringResource(R.string.action_cancel), onClick = ::stopSelecting, bold = true)
            } else if (items.isNotEmpty()) {
                BarTextButton(text = stringResource(R.string.action_select), onClick = { selectMode = true }, enabled = !moving)
                menu()
            }
        },
        bottomBar = {
            if (selecting) {
                SelectionToolbar(
                    count = selected.size,
                    items = listOf(
                        ToolbarItem(Icons.Rounded.Share, stringResource(R.string.action_share), {
                            share(selectedPhotos)
                        }, enabled = selected.isNotEmpty()),
                        ToolbarItem(
                            if (unfavorite) Icons.Rounded.HeartBroken else Icons.Rounded.FavoriteBorder,
                            stringResource(if (unfavorite) R.string.favorite_remove_short else R.string.favorite_add_short),
                            {
                                runCatching { Favorites.request(context, markable, !unfavorite) }.getOrNull()
                                    ?.let { favoriteLauncher.launch(IntentSenderRequest.Builder(it).build()) }
                            },
                            enabled = markable.isNotEmpty(),
                        ),
                        ToolbarItem(
                            Icons.AutoMirrored.Rounded.DriveFileMove,
                            stringResource(R.string.album_move_to),
                            { picking = true },
                            enabled = selected.isNotEmpty() && !moving,
                        ),
                        ToolbarItem(
                            Icons.Rounded.Compress,
                            stringResource(R.string.shrink_action),
                            { shrinking = true },
                            enabled = shrinkableVideos.isNotEmpty(),
                        ),
                    ) + listOfNotNull(
                        removeLabel?.let { label ->
                            ToolbarItem(
                                Icons.Rounded.LabelOff,
                                label,
                                {
                                    onRemove(selectedPhotos)
                                    stopSelecting()
                                },
                                enabled = selected.isNotEmpty(),
                            )
                        },
                    ) + listOf(
                        ToolbarItem(
                            Icons.Rounded.Delete,
                            stringResource(R.string.action_delete),
                            {
                                viewModel.trash(selectedPhotos)
                                stopSelecting()
                            },
                            enabled = selected.isNotEmpty(),
                            tint = MaterialTheme.palette.red,
                        ),
                    ),
                )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (moving) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            when {
                photos == null -> CircularProgressIndicator(Modifier.padding(32.dp))
                photos.isEmpty() -> EmptyState(icon = emptyIcon, iconColor = MaterialTheme.palette.blue, title = emptyTitle, body = emptyBody)
                else -> LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .dragToSelect(gridState, photos.map { it.id }, selected) { if (!moving) selected = it },
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                        val toReview = photos.count { it.status == PhotoStatus.UNREVIEWED || it.status == PhotoStatus.SKIPPED }
                        BrowseHeader(summary = countSummary(photos.size, toReview), sortLabel = sortLabel.takeIf { toReview > 0 }, onSort = onSort)
                    }
                    groups.forEach { (year, groupPhotos) ->
                        if (year != null) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "year-$year") {
                                val ids = groupPhotos.map { it.id }
                                val allSelected = ids.all { it in selected }
                                YearHeader(
                                    year = year,
                                    count = groupPhotos.size,
                                    selecting = selecting,
                                    allSelected = allSelected,
                                    onToggle = { selected = if (allSelected) selected - ids.toSet() else selected + ids },
                                )
                            }
                        }
                        items(groupPhotos, key = { it.id }) { photo ->
                            MediaTile(
                                photo = photo,
                                selected = if (selecting) photo.id in selected else null,
                                onClick = {
                                    if (selecting) {
                                        selected = if (photo.id in selected) selected - photo.id else selected + photo.id
                                    } else {
                                        viewerIndex = photos.indexOf(photo)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    viewerIndex?.let { index ->
        FullScreenViewer(
            photos = items,
            initialIndex = index,
            onDismiss = { viewerIndex = null },
            onMoreLikeThis = onMoreLikeThis?.let { open ->
                { photo ->
                    viewerIndex = null
                    open(photo)
                }
            },
        )
    }

    if (picking) {
        AlbumPickerSheet(
            title = stringResource(R.string.album_move_title),
            albums = albums.filter { it.relativePath != currentAlbum },
            onPick = { target ->
                picking = false
                viewModel.move(selectedPhotos, target.relativePath)
                stopSelecting()
            },
            onNewAlbum = {
                picking = false
                naming = true
            },
            onDismiss = { picking = false },
        )
    }
    if (shrinking) {
        ShrinkSheet(
            videos = shrinkableVideos,
            onStarted = {
                shrinking = false
                stopSelecting()
            },
            onDismiss = { shrinking = false },
        )
    }
    if (naming) {
        AlbumNameDialog(
            title = stringResource(R.string.album_new_title),
            onConfirm = { name ->
                naming = false
                viewModel.move(selectedPhotos, AlbumPaths.newAlbum(name))
                stopSelecting()
            },
            onDismiss = { naming = false },
        )
    }
}

/** "120 items · 40 to review" with a button to sort them. */
@Composable
private fun BrowseHeader(summary: String, sortLabel: String?, onSort: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
    ) {
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (sortLabel != null) {
            TintedButton(text = sortLabel, onClick = onSort, icon = Icons.Rounded.Style, compact = true)
        }
    }
}

/** "2024 · 312 items", with Select or Deselect for the whole year while selecting. */
@Composable
private fun YearHeader(year: Int, count: Int, selecting: Boolean, allSelected: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)
            // Room for the Select button, so the grid doesn't jump when selecting starts.
            .heightIn(min = 48.dp),
    ) {
        Text(formatYear(year), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(10.dp))
        Text(
            pluralStringResource(R.plurals.count_items, count, formatCount(count)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (selecting) {
            TextButton(onClick = onToggle) {
                Text(stringResource(if (allSelected) R.string.action_deselect else R.string.action_select))
            }
        }
    }
}
