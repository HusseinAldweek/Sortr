package com.sortr.app.ui.setups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.ui.albums.AlbumNameDialog
import com.sortr.app.ui.albums.AlbumPickerSheet
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.BarTextButton
import com.sortr.app.ui.design.CheckRow
import com.sortr.app.ui.design.GroupedCard
import com.sortr.app.ui.design.GroupedSection
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.design.ScreenPadding
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.swipe.SETUP_COLOR_COUNT
import com.sortr.app.ui.swipe.setupColor
import com.sortr.domain.model.Album
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SetupStep
import com.sortr.domain.model.SwipeSetup
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SwipeSetupsViewModel @Inject constructor(
    private val settings: AppSettings,
    library: LibraryRepository,
) : ViewModel() {

    /** Null until loaded. */
    val setups: StateFlow<List<SwipeSetup>?> = settings.swipeSetups
        .map<List<SwipeSetup>, List<SwipeSetup>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val albums: StateFlow<List<Album>> = library.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(setup: SwipeSetup, onSaved: () -> Unit) {
        viewModelScope.launch {
            val current = settings.swipeSetups.first()
            val updated = if (current.any { it.id == setup.id }) {
                current.map { if (it.id == setup.id) setup else it }
            } else {
                (current + setup).take(SwipeSetup.MAX)
            }
            settings.setSwipeSetups(updated)
            onSaved()
        }
    }

    /** Saves and starts using it at once, so the next session swipes the new way. */
    fun saveAndUse(setup: SwipeSetup, onSaved: () -> Unit) = save(setup) {
        viewModelScope.launch {
            settings.setGfModeActive(false)
            settings.setActiveSwipeSetup(setup.id)
            onSaved()
        }
    }

    fun delete(id: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            settings.setSwipeSetups(settings.swipeSetups.first().filterNot { it.id == id })
            onDeleted()
        }
    }
}

/** Settings → Swipe setups: the user's own sets of swipes, at most [SwipeSetup.MAX]. */
@Composable
fun SwipeSetupsScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: SwipeSetupsViewModel = hiltViewModel(),
) {
    val setups by viewModel.setups.collectAsStateWithLifecycle()
    val list = setups.orEmpty()
    LargeTitleScaffold(title = stringResource(R.string.setups_title), onBack = onBack) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 32.dp),
        ) {
            Text(
                text = stringResource(R.string.setups_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            GroupedSection(
                footer = if (list.size >= SwipeSetup.MAX) pluralStringResource(R.plurals.setups_max, SwipeSetup.MAX, formatCount(SwipeSetup.MAX)) else null,
            ) {
                list.forEach { setup ->
                    row {
                        ListRow(
                            title = setup.name,
                            subtitle = summary(setup),
                            icon = Icons.Rounded.Tune,
                            iconColor = setupColor(setup.color),
                            onClick = { onEdit(setup.id) },
                        )
                    }
                }
                if (list.size < SwipeSetup.MAX) {
                    row {
                        ListRow(
                            title = stringResource(R.string.setups_new),
                            icon = Icons.Rounded.Add,
                            iconColor = MaterialTheme.colorScheme.primary,
                            titleColor = MaterialTheme.colorScheme.primary,
                            onClick = { onEdit(NEW) },
                            showChevron = false,
                        )
                    }
                }
            }
        }
    }
}

/** "→ Keep · ← Delete · ↑ Receipts · ↓ Skip" */
@Composable
private fun summary(setup: SwipeSetup): String {
    val labels = Direction.entries.map { direction -> direction.arrow + " " + stepLabel(direction.of(setup)) }
    return labels.joinToString(" · ")
}

@Composable
private fun stepLabel(step: SetupStep): String =
    if (step.action == SetupAction.MOVE && !step.album.isNullOrBlank()) AlbumPaths.displayName(step.album!!) else stringResource(step.action.labelRes)

/** The four directions in the order the editor shows them. */
private enum class Direction(val arrow: String) {
    RIGHT("→"),
    LEFT("←"),
    UP("↑"),
    DOWN("↓"),
    ;

    fun of(setup: SwipeSetup): SetupStep = when (this) {
        RIGHT -> setup.right
        LEFT -> setup.left
        UP -> setup.up
        DOWN -> setup.down
    }

    fun set(setup: SwipeSetup, step: SetupStep): SwipeSetup = when (this) {
        RIGHT -> setup.copy(right = step)
        LEFT -> setup.copy(left = step)
        UP -> setup.copy(up = step)
        DOWN -> setup.copy(down = step)
    }

    val titleRes: Int
        get() = when (this) {
            RIGHT -> R.string.setups_swipe_right
            LEFT -> R.string.setups_swipe_left
            UP -> R.string.setups_swipe_up
            DOWN -> R.string.setups_swipe_down
        }
}

private val SetupAction.labelRes: Int
    get() = when (this) {
        SetupAction.KEEP -> R.string.action_keep
        SetupAction.TRASH -> R.string.action_delete
        SetupAction.VAULT -> R.string.action_private
        SetupAction.SKIP -> R.string.action_skip
        SetupAction.FAVORITE -> R.string.choice_favorite
        SetupAction.MOVE -> R.string.choice_move
        SetupAction.ASK -> R.string.choice_where_to
    }

private val SetupAction.bodyRes: Int
    get() = when (this) {
        SetupAction.KEEP -> R.string.setups_action_keep_body
        SetupAction.TRASH -> R.string.setups_action_trash_body
        SetupAction.VAULT -> R.string.setups_action_vault_body
        SetupAction.SKIP -> R.string.setups_action_skip_body
        SetupAction.FAVORITE -> R.string.setups_action_favorite_body
        SetupAction.MOVE -> R.string.setups_action_move_body
        SetupAction.ASK -> R.string.setups_action_ask_body
    }

/** Id passed to the editor for a new setup. */
const val NEW = 0L

/** Making or changing one setup: its name, colour and what each direction does. */
@Composable
fun SwipeSetupEditScreen(
    id: Long,
    onDone: () -> Unit,
    viewModel: SwipeSetupsViewModel = hiltViewModel(),
) {
    val setups by viewModel.setups.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    var setup by remember { mutableStateOf<SwipeSetup?>(null) }
    LaunchedEffect(setups) {
        val loaded = setups ?: return@LaunchedEffect
        if (setup == null) {
            setup = loaded.firstOrNull { it.id == id }
                ?: SwipeSetup.blank(System.currentTimeMillis(), color = loaded.size % SETUP_COLOR_COUNT)
        }
    }
    val isNew = setups?.none { it.id == id } ?: true
    var choosingAction by remember { mutableStateOf<Direction?>(null) }
    var choosingAlbum by remember { mutableStateOf<Direction?>(null) }
    var namingAlbum by remember { mutableStateOf<Direction?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val editing = setup

    LargeTitleScaffold(
        title = stringResource(if (isNew) R.string.setups_new else R.string.setups_edit),
        onBack = onDone,
        actions = {
            BarTextButton(
                text = stringResource(R.string.action_save),
                enabled = editing?.isComplete == true,
                bold = true,
                onClick = { editing?.let { if (isNew) viewModel.saveAndUse(it, onDone) else viewModel.save(it, onDone) } },
            )
        },
    ) { padding ->
        if (editing == null) return@LargeTitleScaffold
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 32.dp),
        ) {
            GroupedCard {
                OutlinedTextField(
                    value = editing.name,
                    onValueChange = { setup = editing.copy(name = it.take(SwipeSetup.MAX_NAME)) },
                    label = { Text(stringResource(R.string.setups_name)) },
                    placeholder = { Text(stringResource(R.string.setups_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                )
                ColorPicker(selected = editing.color, onPick = { setup = editing.copy(color = it) })
            }

            Direction.entries.forEach { direction ->
                val step = direction.of(editing)
                GroupedSection(header = stringResource(direction.titleRes)) {
                    row {
                        ListRow(
                            title = stringResource(step.action.labelRes),
                            subtitle = stringResource(step.action.bodyRes),
                            onClick = { choosingAction = direction },
                        )
                    }
                    if (step.action == SetupAction.MOVE) {
                        row {
                            ListRow(
                                title = stringResource(R.string.setups_album),
                                value = step.album?.let(AlbumPaths::displayName) ?: stringResource(R.string.setups_choose_album),
                                titleColor = if (step.album == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                onClick = { choosingAlbum = direction },
                            )
                        }
                    }
                }
            }

            if (!isNew) {
                Spacer(Modifier.height(24.dp))
                TintedButton(
                    text = stringResource(R.string.setups_delete),
                    onClick = { confirmDelete = true },
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    choosingAction?.let { direction ->
        val current = editing?.let { direction.of(it) } ?: return@let
        AlertDialog(
            onDismissRequest = { choosingAction = null },
            title = { Text(stringResource(direction.titleRes)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SetupAction.entries.forEach { action ->
                        CheckRow(
                            title = stringResource(action.labelRes),
                            subtitle = stringResource(action.bodyRes),
                            checked = current.action == action,
                            onClick = {
                                choosingAction = null
                                setup = editing?.let { direction.set(it, SetupStep(action, current.album.takeIf { action == SetupAction.MOVE })) }
                                if (action == SetupAction.MOVE && current.album == null) choosingAlbum = direction
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosingAction = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    choosingAlbum?.let { direction ->
        if (namingAlbum == null) {
            AlbumPickerSheet(
                title = stringResource(R.string.setups_choose_album),
                albums = albums,
                onPick = { album ->
                    choosingAlbum = null
                    setup = editing?.let { direction.set(it, SetupStep(SetupAction.MOVE, album.relativePath)) }
                },
                onNewAlbum = { namingAlbum = direction },
                onDismiss = { choosingAlbum = null },
            )
        }
    }
    namingAlbum?.let { direction ->
        AlbumNameDialog(
            title = stringResource(R.string.album_new_title),
            onConfirm = { name ->
                namingAlbum = null
                choosingAlbum = null
                setup = editing?.let { direction.set(it, SetupStep(SetupAction.MOVE, AlbumPaths.newAlbum(name))) }
            },
            onDismiss = {
                namingAlbum = null
                choosingAlbum = null
            },
        )
    }
    if (confirmDelete && editing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.setups_delete_title, editing.name)) },
            text = { Text(stringResource(R.string.setups_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(editing.id, onDone)
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun ColorPicker(selected: Int, onPick: (Int) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, bottom = 14.dp),
    ) {
        repeat(SETUP_COLOR_COUNT) { index ->
            val color = setupColor(index)
            val label = stringResource(R.string.setups_color, index + 1)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .background(color, CircleShape)
                    .then(if (index == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.surface, CircleShape) else Modifier)
                    .clickable { onPick(index) }
                    .semantics {
                        contentDescription = label
                        this.selected = index == selected
                    },
            ) {
                if (index == selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

