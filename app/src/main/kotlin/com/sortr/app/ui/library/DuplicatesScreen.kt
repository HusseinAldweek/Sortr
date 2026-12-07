package com.sortr.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.sortr.app.R
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.image.MediaThumbnail
import com.sortr.app.ui.common.formatBytes
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.common.formatDate
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.GroupedCard
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.ScreenPadding
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.navigation.DuplicatesRoute
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.viewer.FullScreenViewer
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.AnalysisProgress
import com.sortr.domain.model.Decision
import com.sortr.domain.model.DuplicateGroup
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** A group as shown: [keeperId] is the best copy unless the user picked another one. */
data class GroupUi(val key: Long, val group: DuplicateGroup, val keeperId: Long) {
    val extras: List<Photo> get() = group.photos.filter { it.id != keeperId }
}

data class DuplicatesUiState(
    /** Exact copies (any photo or video) rather than similar photos. */
    val exact: Boolean = false,
    /** Null while loading. */
    val groups: List<GroupUi>? = null,
    val analysis: AnalysisProgress = AnalysisProgress(0, 0),
    /** Files still to be checked for exact copies. */
    val exactPending: Int = 0,
) {
    val stillChecking: Boolean get() = if (exact) exactPending > 0 else !analysis.isComplete

    val extraCount: Int get() = groups.orEmpty().sumOf { it.extras.size }
    val reclaimableBytes: Long get() = groups.orEmpty().sumOf { g -> g.extras.sumOf { it.sizeBytes } }
}

sealed interface DuplicatesMessage {
    data class Trashed(val count: Int) : DuplicatesMessage
    data object Failed : DuplicatesMessage
}

@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    library: LibraryRepository,
    private val photos: PhotoRepository,
) : ViewModel() {

    private val exact = savedStateHandle.toRoute<DuplicatesRoute>().exact

    private val keepers = MutableStateFlow<Map<Long, Long>>(emptyMap())
    private val mutex = Mutex()
    private var lastDecisions: List<Decision> = emptyList()

    // Shown at once, then redone at most every few seconds while photos are being checked.
    // (Waiting for a quiet moment instead never ended during a big scan.) A grouping that's
    // under way is finished, not restarted, so the list always arrives.
    private val groups = combine(photos.observeSummary(), library.observeAnalysisProgress(), library.observeExactCheckPending(), ::Triple)
        .conflate()
        .transform {
            emit(if (exact) library.exactDuplicateGroups() else library.duplicateGroups())
            delay(REFRESH_THROTTLE_MS)
        }

    val state: StateFlow<DuplicatesUiState> = combine(
        groups,
        keepers,
        library.observeAnalysisProgress(),
        library.observeExactCheckPending(),
    ) { groups, keepers, analysis, exactPending ->
        DuplicatesUiState(
            exact = exact,
            groups = groups.map { group ->
                // Keyed by the lowest id so a choice survives the list being recomputed.
                val key = group.photos.minOf { it.id }
                val chosen = keepers[key]?.takeIf { id -> group.photos.any { it.id == id } }
                GroupUi(key, group, chosen ?: group.bestId)
            },
            analysis = analysis,
            exactPending = exactPending,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DuplicatesUiState(exact = exact))

    private val _messages = Channel<DuplicatesMessage>(Channel.BUFFERED)
    val messages: Flow<DuplicatesMessage> = _messages.receiveAsFlow()

    fun choose(group: GroupUi, photoId: Long) {
        keepers.value = keepers.value + (group.key to photoId)
    }

    /** Keeps the chosen copy and moves the rest of the group to the Trash. */
    fun keepBest(group: GroupUi) = cleanUp(listOf(group))

    fun cleanUpAll() = cleanUp(state.value.groups.orEmpty())

    /** The user says these aren't duplicates: keeping every copy hides the group. */
    fun keepAll(group: GroupUi) {
        decide { photos.applyDecisions(group.group.photos.filter { it.status != PhotoStatus.KEPT }, SwipeAction.KEEP) }
    }

    fun undo() {
        viewModelScope.launch {
            mutex.withLock {
                val decisions = lastDecisions
                lastDecisions = emptyList()
                runCatching { photos.undoDecisions(decisions) }.onFailure { ProblemLog.warn(TAG, "Undo failed", it) }
            }
        }
    }

    private fun cleanUp(groups: List<GroupUi>) {
        if (groups.isEmpty()) return
        decide {
            val keep = groups.mapNotNull { g -> g.group.photos.firstOrNull { it.id == g.keeperId && it.status != PhotoStatus.KEPT } }
            val trash = groups.flatMap { it.extras }
            val decisions = photos.applyDecisions(keep, SwipeAction.KEEP) + photos.applyDecisions(trash, SwipeAction.DELETE)
            _messages.send(DuplicatesMessage.Trashed(trash.size))
            decisions
        }
    }

    private fun decide(block: suspend () -> List<Decision>) {
        viewModelScope.launch {
            mutex.withLock {
                lastDecisions = try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ProblemLog.warn(TAG, "Saving decisions failed", e)
                    _messages.send(DuplicatesMessage.Failed)
                    emptyList()
                }
            }
        }
    }

    private companion object {
        const val TAG = "Duplicates"
        const val REFRESH_THROTTLE_MS = 3_000L
    }
}

@Composable
fun DuplicatesScreen(
    onBack: () -> Unit,
    onStartSession: (filterKey: String) -> Unit,
    viewModel: DuplicatesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmAll by rememberSaveable { mutableStateOf(false) }
    /** A group's photos open in the viewer, and which one is showing. */
    var viewing by remember { mutableStateOf<Pair<List<Photo>, Int>?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            when (message) {
                is DuplicatesMessage.Trashed -> {
                    val result = snackbarHostState.showSnackbar(
                        message = resources.getQuantityString(
                            if (state.exact) R.plurals.exact_trashed else R.plurals.dup_trashed,
                            message.count,
                            formatCount(message.count),
                        ),
                        actionLabel = resources.getString(R.string.action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.undo()
                }
                DuplicatesMessage.Failed -> snackbarHostState.showSnackbar(resources.getString(R.string.swipe_error_save))
            }
        }
    }

    LargeTitleScaffold(
        title = stringResource(if (state.exact) R.string.exact_title else R.string.dup_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val groups = state.groups
        when {
            groups == null -> CircularProgressIndicator(Modifier.padding(padding).padding(32.dp))
            groups.isEmpty() -> EmptyState(
                icon = if (state.exact) Icons.Rounded.ContentCopy else Icons.Rounded.FilterNone,
                iconColor = MaterialTheme.palette.indigo,
                title = stringResource(if (state.exact) R.string.exact_empty_title else R.string.dup_empty_title),
                body = stillCheckingText(state) ?: stringResource(if (state.exact) R.string.exact_empty_body else R.string.dup_empty_body),
                modifier = Modifier.padding(padding),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                item {
                    SummaryCard(
                        state = state,
                        onCleanAll = { confirmAll = true },
                        onReview = { onStartSession(if (state.exact) SessionFilter.ExactDuplicates.key else SessionFilter.Duplicates.key) },
                    )
                }
                items(groups, key = { it.key }) { group ->
                    GroupCard(
                        group = group,
                        exact = state.exact,
                        onChoose = { viewModel.choose(group, it.id) },
                        onOpen = { photo -> viewing = group.group.photos to group.group.photos.indexOf(photo) },
                        onKeepBest = { viewModel.keepBest(group) },
                        onKeepAll = { viewModel.keepAll(group) },
                    )
                }
            }
        }
    }

    viewing?.let { (photos, index) -> FullScreenViewer(photos, index.coerceAtLeast(0), onDismiss = { viewing = null }) }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text(stringResource(R.string.dup_clean_all_confirm_title)) },
            text = {
                Text(
                    pluralStringResource(
                        if (state.exact) R.plurals.exact_clean_all_confirm_body else R.plurals.dup_clean_all_confirm_body,
                        state.extraCount,
                        formatCount(state.extraCount),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmAll = false
                        viewModel.cleanUpAll()
                    },
                ) { Text(stringResource(R.string.dup_clean_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAll = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun SummaryCard(state: DuplicatesUiState, onCleanAll: () -> Unit, onReview: () -> Unit) {
    val context = LocalContext.current
    val groups = state.groups.orEmpty()
    GroupedCard {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = pluralStringResource(
                    if (state.exact) R.plurals.exact_summary else R.plurals.dup_summary,
                    groups.size,
                    formatCount(groups.size),
                    formatBytes(context, state.reclaimableBytes),
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(if (state.exact) R.string.exact_hint else R.string.dup_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            stillCheckingText(state)?.let { checking ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = checking,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
            PillButton(text = stringResource(R.string.dup_clean_all), onClick = onCleanAll)
            Spacer(Modifier.height(8.dp))
            TintedButton(
                text = stringResource(R.string.dup_review_one_by_one),
                onClick = onReview,
                icon = Icons.Rounded.Style,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GroupCard(
    group: GroupUi,
    exact: Boolean,
    onChoose: (Photo) -> Unit,
    onOpen: (Photo) -> Unit,
    onKeepBest: () -> Unit,
    onKeepAll: () -> Unit,
) {
    GroupedCard {
        LazyRow(
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(group.group.photos, key = { it.id }) { photo ->
                CopyTile(
                    photo = photo,
                    isKeeper = photo.id == group.keeperId,
                    isBestShot = !exact && photo.id == group.group.bestId,
                    exact = exact,
                    onOpen = { onOpen(photo) },
                    onChoose = { onChoose(photo) },
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp, end = 12.dp, bottom = 12.dp),
        ) {
            TextButton(onClick = onKeepAll) { Text(stringResource(if (exact) R.string.exact_keep_all else R.string.dup_not_duplicates)) }
            Spacer(Modifier.weight(1f))
            TintedButton(
                text = pluralStringResource(if (exact) R.plurals.exact_keep_one else R.plurals.dup_keep_best, group.extras.size, formatCount(group.extras.size)),
                onClick = onKeepBest,
                color = MaterialTheme.palette.red,
                compact = true,
            )
        }
    }
}

/**
 * Tapping the photo opens it; the circle in its corner makes it the copy to keep. In similar
 * groups, a star marks Sortr's pick of the best shot, and stays there if you keep another one.
 */
@Composable
private fun CopyTile(photo: Photo, isKeeper: Boolean, isBestShot: Boolean, exact: Boolean, onOpen: () -> Unit, onChoose: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    val size = formatBytes(context, photo.sizeBytes)
    // Exact copies all have the same size; where they are is what tells them apart.
    val caption = if (exact) photo.relativePath?.let(AlbumPaths::displayName).orEmpty() else size
    val description = stringResource(
        when {
            isBestShot -> R.string.dup_photo_best_shot_description
            isKeeper -> R.string.dup_photo_best_description
            else -> R.string.dup_photo_description
        },
        formatDate(photo.dateTaken),
        size,
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(116.dp)
                .clip(shape)
                .then(if (isKeeper) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(role = Role.Image, onClickLabel = stringResource(R.string.swipe_open_full_screen), onClick = onOpen),
        ) {
            AsyncImage(
                model = MediaThumbnail(photo.uri.toUri()),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (photo.isVideo) {
                Icon(
                    Icons.Rounded.PlayCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(22.dp),
                )
            }
            if (if (exact) isKeeper else isBestShot) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Icon(if (exact) Icons.Rounded.Check else Icons.Rounded.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        stringResource(if (exact) R.string.exact_keep_badge else R.string.dup_best),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            KeepCircle(
                chosen = isKeeper,
                onClick = onChoose,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(116.dp),
            textAlign = TextAlign.Center,
        )
    }
}

/** "Still checking…", or null once everything has been checked. */
@Composable
private fun stillCheckingText(state: DuplicatesUiState): String? = when {
    !state.stillChecking -> null
    state.exact -> pluralStringResource(R.plurals.exact_still_checking, state.exactPending, formatCount(state.exactPending))
    else -> stringResource(R.string.dup_still_checking, formatCount(state.analysis.analysed), formatCount(state.analysis.total))
}

/** The radio circle that picks the copy to keep; a big touch area around a small mark. */
@Composable
private fun KeepCircle(chosen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .semantics { selected = chosen }
            .clickable(role = Role.RadioButton, onClickLabel = stringResource(R.string.dup_keep_this), onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (chosen) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.3f))
                .border(2.dp, Color.White, CircleShape),
        ) {
            if (chosen) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}
