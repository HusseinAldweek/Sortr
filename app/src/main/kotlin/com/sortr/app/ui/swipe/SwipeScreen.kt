package com.sortr.app.ui.swipe

import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sortr.app.R
import com.sortr.app.media.Favorites
import com.sortr.app.ui.albums.AlbumNameDialog
import com.sortr.app.ui.albums.AlbumPickerSheet
import com.sortr.app.ui.albums.MoveEffects
import com.sortr.app.ui.albums.PendingMovesViewModel
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.BackButton
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.GroupedSection
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.TintedButton
import com.sortr.app.ui.library.sessionTitle
import com.sortr.app.ui.theme.SwipeColors
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.vault.RemoveOriginalsCard
import com.sortr.app.ui.viewer.FullScreenViewer
import com.sortr.domain.analysis.CleanCandidate
import com.sortr.domain.model.Album
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.Photo
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.model.SwipeSetup
import kotlinx.coroutines.launch

@Composable
fun SwipeScreen(
    onBack: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenVault: () -> Unit,
    onEditSetups: () -> Unit,
    viewModel: SwipeViewModel = hiltViewModel(),
    pendingMoves: PendingMovesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val personName by viewModel.personName.collectAsStateWithLifecycle()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val gfAvailable by viewModel.gfAvailable.collectAsStateWithLifecycle()
    val setups by viewModel.setups.collectAsStateWithLifecycle()
    val rapid by viewModel.rapid.collectAsStateWithLifecycle()
    val reasons by viewModel.reasons.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val pendingCount by pendingMoves.count.collectAsStateWithLifecycle()
    val movingPending by pendingMoves.moving.collectAsStateWithLifecycle()
    val ready = state as? SwipeUiState.Ready
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var viewerPhoto by remember { mutableStateOf<Photo?>(null) }
    var askVaultSetup by remember { mutableStateOf(false) }
    var autoMoved by rememberSaveable { mutableStateOf(false) }

    MoveEffects(pendingMoves, snackbarHostState)
    // Once the session is done, photos sorted into albums move with one confirmation.
    val done = ready != null && ready.total > 0 && ready.current == null
    LaunchedEffect(done, pendingCount) {
        if (done && pendingCount > 0 && !autoMoved) {
            autoMoved = true
            pendingMoves.moveAll()
        }
    }

    // Favorites live in Android, so marking one goes through its (usually silent) request.
    val favoriteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    LaunchedEffect(viewModel) {
        viewModel.favorites.collect { request ->
            val sender = runCatching { Favorites.request(context, listOf(request.photo), request.favorite) }.getOrNull()
            if (sender != null) favoriteLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val text = when (message) {
                SwipeMessage.SAVE_FAILED -> R.string.swipe_error_save
                SwipeMessage.VAULT_FAILED -> R.string.swipe_vault_error
                SwipeMessage.UNDO_BLOCKED -> R.string.swipe_undo_vault_blocked
            }
            scope.launch { snackbarHostState.showSnackbar(resources.getString(text)) }
        }
    }

    Scaffold(
        topBar = {
            SwipeTopBar(
                title = sessionTitle(viewModel.filter, personName),
                state = ready,
                mode = mode,
                gfAvailable = gfAvailable,
                setups = setups,
                rapid = rapid,
                onUseSetup = viewModel::useSetup,
                onUseGf = viewModel::useGf,
                onEditSetups = onEditSetups,
                onToggleRapid = {
                    viewModel.toggleRapid()
                    val text = if (rapid) R.string.swipe_rapid_off else R.string.swipe_rapid_on
                    scope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(resources.getString(text))
                    }
                },
                onBack = onBack,
                onUndo = viewModel::onUndo,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (pendingCount > 0 || movingPending) {
                PendingMovesBar(
                    count = pendingCount,
                    moving = movingPending,
                    color = when (mode) {
                        SwipeMode.GF -> SwipeColors.Gf
                        else -> mode.setup?.let { setupColor(it.color) } ?: SwipeColors.WhereTo
                    },
                    onMoveNow = pendingMoves::moveAll,
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val current = ready?.current
                when {
                    ready == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    ready.total == 0 -> EmptySession(onBack = onBack)
                    current == null -> SessionDone(
                        counts = ready.counts,
                        snackbarHostState = snackbarHostState,
                        onOriginalsRemoved = viewModel::onOriginalsRemoved,
                        onOpenTrash = onOpenTrash,
                        onBack = onBack,
                    )
                    else -> SwipeContent(
                        current = current,
                        state = ready,
                        mode = mode,
                        rapid = rapid,
                        albums = albums,
                        reasons = reasons,
                        canCommit = { choice -> viewModel.canCommit(current, choice) },
                        onBlocked = {
                            if (current.isVideo) {
                                scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.swipe_video_private_blocked)) }
                            } else {
                                askVaultSetup = true
                            }
                        },
                        onCommit = { photo, choice, target -> viewModel.onSwipe(photo, choice, target) },
                        onOpen = { viewerPhoto = it },
                    )
                }
            }
        }
    }

    viewerPhoto?.let { photo ->
        FullScreenViewer(photo = photo, onDismiss = { viewerPhoto = null })
    }

    if (askVaultSetup) {
        AlertDialog(
            onDismissRequest = { askVaultSetup = false },
            icon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            title = { Text(stringResource(R.string.swipe_vault_setup_title)) },
            text = { Text(stringResource(R.string.swipe_vault_setup_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        askVaultSetup = false
                        onOpenVault()
                    },
                ) { Text(stringResource(R.string.swipe_vault_setup_action)) }
            },
            dismissButton = {
                TextButton(onClick = { askVaultSetup = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeTopBar(
    title: String,
    state: SwipeUiState.Ready?,
    mode: SwipeMode,
    gfAvailable: Boolean,
    setups: List<SwipeSetup>,
    rapid: Boolean,
    onUseSetup: (Long?) -> Unit,
    onUseGf: () -> Unit,
    onEditSetups: () -> Unit,
    onToggleRapid: () -> Unit,
    onBack: () -> Unit,
    onUndo: () -> Unit,
) {
    CenterAlignedTopAppBar(
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state != null && state.total > 0) {
                    val shown = (state.position + 1).coerceAtMost(state.total)
                    val progress = stringResource(R.string.swipe_progress, formatCount(shown), formatCount(state.total))
                    val modeName = when {
                        mode == SwipeMode.GF -> stringResource(R.string.swipe_gf_label)
                        else -> mode.setup?.name
                    }
                    Text(
                        text = if (modeName != null) stringResource(R.string.count_with_review, modeName, progress) else progress,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            mode == SwipeMode.GF -> SwipeColors.Gf
                            mode.setup != null -> setupColor(mode.setup.color)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = { BackButton(onBack) },
        actions = {
            IconButton(onClick = onToggleRapid) {
                Icon(
                    if (rapid) Icons.Rounded.Bolt else Icons.Outlined.Bolt,
                    contentDescription = stringResource(if (rapid) R.string.swipe_rapid_turn_off else R.string.swipe_rapid_turn_on),
                    tint = if (rapid) SwipeColors.Rapid else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SetupSwitcher(
                mode = mode,
                gfAvailable = gfAvailable,
                setups = setups,
                onUseSetup = onUseSetup,
                onUseGf = onUseGf,
                onEditSetups = onEditSetups,
            )
            TextButton(onClick = onUndo, enabled = state?.canUndo == true) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.swipe_undo), style = MaterialTheme.typography.bodyLarge)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun SwipeContent(
    current: Photo,
    state: SwipeUiState.Ready,
    mode: SwipeMode,
    rapid: Boolean,
    albums: List<Album>,
    reasons: Map<Long, CleanCandidate>,
    canCommit: (SwipeChoice) -> Boolean,
    onBlocked: (SwipeChoice) -> Unit,
    onCommit: (Photo, SwipeChoice, target: String?) -> Unit,
    onOpen: (Photo) -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val cardState = remember(current.id, state.revision) { SwipeCardState() }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    // GF mode's down swipe asks where the photo goes before it leaves.
    var choosingAlbum by remember(current.id) { mutableStateOf(false) }
    var namingAlbum by remember(current.id) { mutableStateOf(false) }
    // Rapid mode: a quick flash of what the last flick did, since the card doesn't fly off.
    var flash by remember { mutableStateOf<RapidFlash?>(null) }

    val commitWithHaptics: (Photo, SwipeChoice, String?) -> Unit = { photo, choice, target ->
        view.performHapticFeedback(
            if (choice.action == SwipeAction.DELETE) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.CONFIRM,
        )
        if (rapid) flash = RapidFlash(choice, mode.albumFor(choice)?.takeIf { choice.isMove }?.let(AlbumPaths::displayName), (flash?.id ?: 0) + 1)
        onCommit(photo, choice, target)
    }
    val sendTo: (String) -> Unit = { target ->
        choosingAlbum = false
        namingAlbum = false
        scope.launch {
            val direction = mode.directionOf(SwipeChoice.WHERE_TO) ?: SwipeDirection.DOWN
            if (cardState.leave(direction, cardSize, rapid)) commitWithHaptics(current, SwipeChoice.WHERE_TO, target)
        }
    }
    // "Where to…" never flies straight off: it settles back and opens the album list.
    val canCommitNow: (SwipeChoice) -> Boolean = { choice -> choice != SwipeChoice.WHERE_TO && canCommit(choice) }
    val blocked: (SwipeChoice) -> Unit = { choice -> if (choice == SwipeChoice.WHERE_TO) choosingAlbum = true else onBlocked(choice) }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .onSizeChanged { cardSize = it },
        ) {
            SwipeStack(
                current = current,
                upcoming = state.upcoming,
                cardState = cardState,
                cardSize = cardSize,
                mode = mode,
                rapid = rapid,
                canCommit = canCommitNow,
                onBlocked = blocked,
                onCommit = { photo, choice -> commitWithHaptics(photo, choice, null) },
                onOpen = onOpen,
                reasonOf = { reasons[it.id] },
                modifier = Modifier.fillMaxSize(),
            )
            if (rapid) {
                flash?.let { shown ->
                    key(shown.id) { RapidFlashBadge(shown.choice, shown.album, Modifier.align(Alignment.TopCenter).padding(top = 16.dp)) }
                }
            }
        }
        SwipeButtons(
            mode = mode,
            onAction = { direction ->
                val choice = mode.choiceFor(direction)
                when {
                    cardSize == IntSize.Zero -> Unit
                    !canCommitNow(choice) -> blocked(choice)
                    else -> scope.launch {
                        if (cardState.leave(direction, cardSize, rapid)) commitWithHaptics(current, choice, null)
                    }
                }
            },
        )
    }

    if (choosingAlbum && !namingAlbum) {
        AlbumPickerSheet(
            title = stringResource(R.string.swipe_where_to_title),
            albums = albums.filter { it.relativePath != current.relativePath },
            onPick = { album -> sendTo(album.relativePath) },
            onNewAlbum = { namingAlbum = true },
            onDismiss = { choosingAlbum = false },
        )
    }
    if (namingAlbum) {
        AlbumNameDialog(
            title = stringResource(R.string.album_new_title),
            onConfirm = { name -> sendTo(AlbumPaths.newAlbum(name)) },
            onDismiss = {
                namingAlbum = false
                choosingAlbum = false
            },
        )
    }
}

/** Picks what the swipes do: Normal, one of the user's setups, or GF mode. */
@Composable
private fun SetupSwitcher(
    mode: SwipeMode,
    gfAvailable: Boolean,
    setups: List<SwipeSetup>,
    onUseSetup: (Long?) -> Unit,
    onUseGf: () -> Unit,
    onEditSetups: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val tint = when {
        mode == SwipeMode.GF -> SwipeColors.Gf
        mode.setup != null -> setupColor(mode.setup.color)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                if (mode == SwipeMode.GF) Icons.Rounded.Favorite else Icons.Rounded.Tune,
                contentDescription = stringResource(R.string.swipe_setup_switch),
                tint = tint,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun option(label: String, color: Color, selected: Boolean, onClick: () -> Unit) = DropdownMenuItem(
                text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Box(Modifier.size(12.dp).background(color, CircleShape)) },
                trailingIcon = { if (selected) Icon(Icons.Rounded.Check, contentDescription = null) },
                onClick = {
                    open = false
                    onClick()
                },
            )
            option(stringResource(R.string.swipe_setup_normal), SwipeColors.Keep, mode == SwipeMode.NORMAL) { onUseSetup(null) }
            setups.forEach { setup ->
                option(setup.name, setupColor(setup.color), mode.setup?.id == setup.id) { onUseSetup(setup.id) }
            }
            if (gfAvailable) {
                option(stringResource(R.string.swipe_gf_label), SwipeColors.Gf, mode == SwipeMode.GF, onUseGf)
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.swipe_setup_edit)) },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                onClick = {
                    open = false
                    onEditSetups()
                },
            )
        }
    }
}

/** The last rapid-mode decision; [id] restarts the flash for repeated choices. */
private data class RapidFlash(val choice: SwipeChoice, val album: String?, val id: Int)

/** "Keep" in its colour, fading out quickly. It never blocks the next flick. */
@Composable
private fun RapidFlashBadge(choice: SwipeChoice, album: String?, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(Unit) { alpha.animateTo(0f, tween(durationMillis = 350, delayMillis = 200)) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer { this.alpha = alpha.value }
            .background(choice.color, CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Icon(choice.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(album ?: stringResource(choice.labelRes), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** "5 waiting to move · Move now": album moves from GF mode or a swipe setup, done together with one confirmation. */
@Composable
private fun PendingMovesBar(count: Int, moving: Boolean, color: Color, onMoveNow: () -> Unit) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 4.dp)) {
            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = pluralStringResource(R.plurals.pending_moves_bar, count, formatCount(count)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (moving) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(12.dp).size(18.dp))
            } else {
                TextButton(onClick = onMoveNow) { Text(stringResource(R.string.pending_move_now)) }
            }
        }
    }
}

/** Same decisions as the swipes, for people who prefer tapping or use accessibility tools. */
@Composable
private fun SwipeButtons(
    mode: SwipeMode,
    onAction: (SwipeDirection) -> Unit,
) {
    // Buttons follow the physical swipe directions, so they stay put in right-to-left layouts.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            ButtonOrder.forEach { direction ->
                val action = mode.choiceFor(direction)
                val label = mode.labelOf(action)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = { onAction(direction) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(62.dp)
                            .semantics { contentDescription = label },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(action.icon, contentDescription = null, tint = action.color, modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 80.dp)
                            .clearAndSetSemantics { },
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionDone(
    counts: SessionCounts,
    snackbarHostState: SnackbarHostState,
    onOriginalsRemoved: () -> Unit,
    onOpenTrash: () -> Unit,
    onBack: () -> Unit,
) {
    EmptyState(
        icon = Icons.Rounded.Check,
        iconColor = MaterialTheme.palette.green,
        title = stringResource(R.string.swipe_done_title),
        body = stringResource(R.string.swipe_done_body),
    ) {
        val lines = buildList {
            if (counts.gf > 0) add(pluralStringResource(R.plurals.swipe_done_gf, counts.gf, formatCount(counts.gf)))
            if (counts.elsewhere > 0) add(pluralStringResource(R.plurals.swipe_done_elsewhere, counts.elsewhere, formatCount(counts.elsewhere)))
            if (counts.kept > 0) add(pluralStringResource(R.plurals.swipe_done_kept, counts.kept, formatCount(counts.kept)))
            if (counts.trashed > 0) add(pluralStringResource(R.plurals.swipe_done_trashed, counts.trashed, formatCount(counts.trashed)))
            if (counts.vaulted > 0) add(pluralStringResource(R.plurals.swipe_done_vaulted, counts.vaulted, formatCount(counts.vaulted)))
            if (counts.skipped > 0) add(pluralStringResource(R.plurals.swipe_done_skipped, counts.skipped, formatCount(counts.skipped)))
        }
        if (lines.isNotEmpty()) {
            GroupedSection(separatorIndent = 16.dp) {
                lines.forEach { line -> row { ListRow(title = line) } }
            }
            Spacer(Modifier.height(20.dp))
        }
        RemoveOriginalsCard(
            snackbarHostState = snackbarHostState,
            onRemoved = onOriginalsRemoved,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        if (counts.trashed > 0) {
            PillButton(text = stringResource(R.string.swipe_go_to_trash), onClick = onOpenTrash)
            Spacer(Modifier.height(8.dp))
        }
        TintedButton(
            text = stringResource(R.string.swipe_back_home),
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EmptySession(onBack: () -> Unit) {
    EmptyState(
        icon = Icons.Rounded.CheckCircle,
        iconColor = MaterialTheme.palette.green,
        title = stringResource(R.string.swipe_empty_title),
        body = stringResource(R.string.swipe_empty_body),
    ) {
        TintedButton(
            text = stringResource(R.string.swipe_back_home),
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
