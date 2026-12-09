package com.sortr.desktop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.moves_move_now
import com.sortr.desktop.resources.quick_clean_title
import com.sortr.desktop.resources.setup_gf
import com.sortr.desktop.resources.setup_normal
import com.sortr.desktop.resources.sort_back_home
import com.sortr.desktop.resources.sort_done_gf
import com.sortr.desktop.resources.sort_done_kept
import com.sortr.desktop.resources.sort_done_title
import com.sortr.desktop.resources.sort_done_trashed
import com.sortr.desktop.resources.sort_nothing_body
import com.sortr.desktop.resources.sort_nothing_title
import com.sortr.desktop.resources.sort_open_trash
import com.sortr.desktop.resources.sort_pending_moves
import com.sortr.desktop.resources.sort_photo_gone
import com.sortr.desktop.resources.sort_play_video
import com.sortr.desktop.resources.sort_progress
import com.sortr.desktop.resources.sort_rapid
import com.sortr.desktop.resources.sort_rapid_off
import com.sortr.desktop.resources.sort_rapid_on
import com.sortr.desktop.resources.sort_title
import com.sortr.desktop.resources.sort_title_chosen
import com.sortr.desktop.resources.sort_undo
import com.sortr.desktop.resources.sort_undone
import com.sortr.domain.model.Photo
import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SetupStep
import com.sortr.domain.model.SwipeSetup
import com.sortr.domain.session.SwipeDeck
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import kotlin.math.abs
import com.sortr.desktop.data.SortMedia
import com.sortr.desktop.data.Selection
import androidx.compose.foundation.layout.width
import com.sortr.desktop.resources.sort_media_all
import com.sortr.desktop.resources.sort_media_photos
import com.sortr.desktop.resources.sort_media_videos
import com.sortr.desktop.resources.sort_title_photos
import com.sortr.desktop.resources.sort_title_videos

/**
 * Sorting by swiping: drag the photo with the mouse, press an arrow key or click a button.
 * Ctrl+Z takes back the last decision; Escape leaves.
 */
@Composable
fun SortPage(page: Page.Sort) {
    val services = LocalServices.current
    val library = services.library
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val loader = LocalImageLoader.current
    val scope = rememberCoroutineScope()

    var deck by remember(page) { mutableStateOf<SwipeDeck?>(null) }
    // SwipeDeck isn't observable: this changes whenever it does, so the page redraws.
    var version by remember(page) { mutableIntStateOf(0) }
    var current by remember(page) { mutableStateOf<FileEntity?>(null) }
    var busy by remember(page) { mutableStateOf(false) }
    // The ASK step waiting for the user to pick an album.
    var asking by remember(page) { mutableStateOf<SetupStep?>(null) }
    val tally = remember(page) { mutableMapOf<SetupAction, Int>() }
    // Each decision, and whether it sent the photo to My GF, so Undo can take it off the tally.
    val decided = remember(page) { ArrayDeque<Pair<SetupAction, Boolean>>() }
    var toGf by remember(page) { mutableIntStateOf(0) }
    // Rapid mode's badge: what was just decided, shown for a moment.
    var flash by remember(page) { mutableStateOf<Flash?>(null) }
    var confirmingMoves by remember(page) { mutableStateOf<List<FileEntity>?>(null) }
    var moving by remember(page) { mutableStateOf(false) }
    var autoMoved by remember(page) { mutableStateOf(false) }

    val settings = services.settings
    val setups by settings.setups.collectAsState()
    val activeId by settings.activeSetup.collectAsState()
    val rapid by settings.rapidMode.collectAsState()
    val gfEnabled by settings.gfEnabled.collectAsState()
    val setup = BuiltInSetups.find(activeId, setups, gfEnabled)
    val albums by library.albums().collectAsState(emptyList())
    val pending by library.pendingMoves().collectAsState(emptyList())
    // Everything and albums follow Home's choice of photos, videos or both, in the order chosen in Settings.
    val choosesMedia = page.selection !is Selection.Files
    val media by settings.sortMedia.collectAsState()
    val order by settings.sortOrder.collectAsState()
    val shownMedia = if (choosesMedia) media else SortMedia.ALL

    val offset = remember(page) { Animatable(Offset.Zero, Offset.VectorConverter) }

    LaunchedEffect(page, shownMedia) {
        library.pruneUndo()
        deck = SwipeDeck(library.toSort(page.selection, shownMedia, order))
        version++
    }
    LaunchedEffect(version) {
        val d = deck ?: return@LaunchedEffect
        current = d.current?.let { library.file(it.id) }
        // Rapid mode shows the next photo at once, so it loads more of them ahead.
        val ahead = if (rapid) RAPID_PRELOAD else PRELOAD
        Thumbnails.preload(loader, d.upcoming(ahead).filterNot { it.isVideo }.map { it.uri }, PRELOAD_SIDE)
    }
    LaunchedEffect(flash) {
        if (flash != null) {
            delay(FLASH_MS)
            flash = null
        }
    }

    fun commit(photo: Photo, step: SetupStep, album: String?, direction: Direction?, shown: Flash) {
        val d = deck ?: return
        busy = true
        scope.launch {
            try {
                if (direction != null && !rapid) offset.animateTo(flyOut(direction), tween(FLY_MS))
                val decision = library.decide(photo, step.action, album)
                d.commit(decision)
                tally[step.action] = (tally[step.action] ?: 0) + 1
                val gf = setup.id == BuiltInSetups.GF_ID && direction == Direction.RIGHT
                if (gf) toGf++
                decided.addLast(step.action to gf)
                if (rapid) flash = shown
            } catch (e: IllegalStateException) {
                // The photo's folder was removed meanwhile: start again with what's left.
                deck = SwipeDeck(library.toSort(page.selection, shownMedia, order))
                messages.show { getString(Res.string.sort_photo_gone) }
            } finally {
                offset.snapTo(Offset.Zero)
                version++
                busy = false
            }
        }
    }

    fun decide(direction: Direction, shown: Flash) {
        val photo = deck?.current ?: return
        if (busy || asking != null) return
        val step = setup.step(direction)
        when (step.action) {
            SetupAction.ASK -> scope.launch {
                if (rapid) offset.snapTo(Offset.Zero) else offset.animateTo(Offset.Zero, spring())
                asking = step
            }
            SetupAction.MOVE -> commit(photo, step, step.album, direction, shown)
            else -> commit(photo, step, null, direction, shown)
        }
    }

    // What a direction is called right now, for Rapid mode's badge.
    val flashes = Direction.entries.associateWith { Flash(choiceLabel(setup, it), choiceColor(setup, it), choiceIcon(setup, it)) }
    fun decide(direction: Direction) = decide(direction, flashes.getValue(direction))

    fun toggleRapid() {
        val now = !rapid
        settings.setRapidMode(now)
        scope.launch { offset.snapTo(Offset.Zero) }
        messages.show { getString(if (now) Res.string.sort_rapid_on else Res.string.sort_rapid_off) }
    }

    fun undo() {
        val d = deck ?: return
        if (busy || asking != null || !d.canUndo) return
        busy = true
        scope.launch {
            val decision = d.undoLast()
            if (decision != null) {
                library.undo(decision)
                decided.removeLastOrNull()?.let { (action, gf) ->
                    tally[action] = (tally[action] ?: 1) - 1
                    if (gf) toGf--
                }
                messages.show { getString(Res.string.sort_undone) }
            }
            version++
            busy = false
        }
    }

    KeyHandler(enabled = asking == null) { event ->
        if (event.type != KeyEventType.KeyDown) return@KeyHandler false
        when {
            event.key == Key.Z && (event.isCtrlPressed || event.isMetaPressed) -> undo()
            event.key == Key.DirectionLeft -> decide(Direction.LEFT)
            event.key == Key.DirectionRight -> decide(Direction.RIGHT)
            event.key == Key.DirectionUp -> decide(Direction.UP)
            event.key == Key.DirectionDown -> decide(Direction.DOWN)
            event.key == Key.Escape -> navigator.back()
            event.key == Key.Enter -> current?.let { SystemFiles.open(it.path) }
            else -> return@KeyHandler false
        }
        true
    }

    // Reading the version here redraws the page whenever the deck changes.
    val d = deck.takeIf { version >= 0 }
    val title = page.title ?: when (page.kind) {
        SortKind.EVERYTHING, SortKind.ALBUM -> when (shownMedia) {
            SortMedia.ALL -> stringResource(Res.string.sort_title)
            SortMedia.PHOTOS -> stringResource(Res.string.sort_title_photos)
            SortMedia.VIDEOS -> stringResource(Res.string.sort_title_videos)
        }
        SortKind.QUICK_CLEAN -> stringResource(Res.string.quick_clean_title)
        SortKind.CHOSEN -> stringResource(Res.string.sort_title_chosen)
    }
    LargeTitleScaffold(
        title = title,
        subtitle = d?.takeIf { !it.isFinished && it.total > 0 }?.let {
            stringResource(Res.string.sort_progress, formatCount(it.position + 1), formatCount(it.total))
        },
        onBack = navigator::back,
        actions = {
            if (choosesMedia) {
                SegmentedControl(
                    options = SortMedia.entries,
                    selected = media,
                    label = {
                        when (it) {
                            SortMedia.ALL -> stringResource(Res.string.sort_media_all)
                            SortMedia.PHOTOS -> stringResource(Res.string.sort_media_photos)
                            SortMedia.VIDEOS -> stringResource(Res.string.sort_media_videos)
                        }
                    },
                    onSelect = settings::setSortMedia,
                    modifier = Modifier.width(300.dp),
                )
            }
            TintedButton(
                text = stringResource(Res.string.sort_rapid),
                onClick = ::toggleRapid,
                icon = Icons.Rounded.Bolt,
                color = if (rapid) MaterialTheme.palette.orange else MaterialTheme.palette.gray,
                compact = true,
            )
            TintedButton(
                text = stringResource(Res.string.sort_undo),
                onClick = ::undo,
                enabled = d?.canUndo == true && !busy,
                icon = Icons.AutoMirrored.Rounded.Undo,
                compact = true,
            )
        },
    ) {
        when {
            d == null -> Unit
            d.isFinished -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    Finished(tally, toGf, total = d.total, onUndo = if (d.canUndo) ::undo else null)
                }
                PendingMovesBar(pending.size, moving, Modifier.padding(ScreenPadding)) { confirmingMoves = pending }
            }
            else -> Column(Modifier.fillMaxSize().padding(horizontal = ScreenPadding)) {
                SetupChooser(setups, setup, gfEnabled) { settings.setActiveSetup(it) }
                Spacer(Modifier.height(12.dp))
                Card(
                    file = current,
                    setup = setup,
                    rapid = rapid,
                    flash = flash,
                    offset = offset.value,
                    onDrag = { amount -> scope.launch { offset.snapTo(offset.value + amount) } },
                    onRelease = { threshold ->
                        val o = offset.value
                        val direction = when {
                            maxOf(abs(o.x), abs(o.y)) < threshold -> null
                            abs(o.x) >= abs(o.y) -> if (o.x > 0) Direction.RIGHT else Direction.LEFT
                            else -> if (o.y < 0) Direction.UP else Direction.DOWN
                        }
                        if (direction == null) scope.launch { offset.animateTo(Offset.Zero, spring()) } else decide(direction)
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Buttons(setup, enabled = !busy, onDecide = { decide(it) })
                Spacer(Modifier.height(12.dp))
                PendingMovesBar(pending.size, moving, Modifier) { confirmingMoves = pending }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    asking?.let { step ->
        val photo = d?.current
        AlbumPickerDialog(
            albums = albums,
            onPick = { album ->
                asking = null
                if (photo != null) commit(photo, step, album, null, flashes.getValue(Direction.DOWN))
            },
            onDismiss = { asking = null },
        )
    }

    // Finishing a session moves what's waiting, after one confirmation, like on the phone.
    LaunchedEffect(d?.isFinished, pending.isNotEmpty()) {
        if (d?.isFinished == true && pending.isNotEmpty() && !autoMoved) {
            autoMoved = true
            confirmingMoves = pending
        }
    }
    confirmingMoves?.let { files ->
        ConfirmMovesDialog(files, onWorking = { moving = it }, onClose = { confirmingMoves = null })
    }
}

/** Rapid mode's badge: what the last photo became. */
private data class Flash(val label: String, val color: Color, val icon: androidx.compose.ui.graphics.vector.ImageVector)

/** "5 waiting to move · Move now": album moves wait and go together, after one confirmation. */
@Composable
private fun PendingMovesBar(count: Int, moving: Boolean, modifier: Modifier, onMoveNow: () -> Unit) {
    if (count == 0 && !moving) return
    GroupedCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                pluralStringResource(Res.plurals.sort_pending_moves, count, formatCount(count)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TintedButton(stringResource(Res.string.moves_move_now), onClick = onMoveNow, enabled = !moving && count > 0, compact = true)
        }
    }
}

/** Normal, GF and the user's own setups, as capsules. */
@Composable
private fun SetupChooser(own: List<SwipeSetup>, active: SwipeSetup, gfEnabled: Boolean, onChoose: (Long) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        Capsule(stringResource(Res.string.setup_normal), active.id == BuiltInSetups.NORMAL_ID, { onChoose(BuiltInSetups.NORMAL_ID) })
        if (gfEnabled) {
            Capsule(stringResource(Res.string.setup_gf), active.id == BuiltInSetups.GF_ID, { onChoose(BuiltInSetups.GF_ID) })
        }
        own.filter { it.isComplete }.forEach { setup ->
            Capsule(setup.name, active.id == setup.id, { onChoose(setup.id) })
        }
    }
}

/** The photo, which follows the mouse while it's dragged and shows where it's going. */
@Composable
private fun Card(
    file: FileEntity?,
    setup: SwipeSetup,
    rapid: Boolean,
    flash: Flash?,
    offset: Offset,
    onDrag: (Offset) -> Unit,
    onRelease: (threshold: Float) -> Unit,
    modifier: Modifier,
) {
    // Rapid mode: the photo stays put and a short drag is enough.
    val threshold = with(LocalDensity.current) { (if (rapid) RAPID_THRESHOLD else DRAG_THRESHOLD).toPx() }
    Column(modifier) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (file == null) return@BoxWithConstraints
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!rapid) {
                            translationX = offset.x
                            translationY = offset.y
                            rotationZ = (offset.x / size.width.coerceAtLeast(1f)) * MAX_TILT
                        }
                    }
                    .pointerInput(file.id, rapid) {
                        detectDragGestures(
                            onDragEnd = { onRelease(threshold) },
                            onDragCancel = { onRelease(Float.MAX_VALUE) },
                        ) { change, amount ->
                            change.consume()
                            onDrag(amount)
                        }
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Thumbnail(file, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, playSize = 72.dp)
                if (file.isVideo) {
                    TintedButton(
                        text = stringResource(Res.string.sort_play_video),
                        onClick = { SystemFiles.open(file.path) },
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        compact = true,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
                    )
                }
                DragHint(setup, offset, threshold)
                if (flash != null) Badge(flash, Modifier.align(Alignment.TopCenter).padding(top = 20.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (file != null) {
            Footnote(
                listOf(ltr(file.name), formatDate(file.dateTaken), formatSize(file.size), ltr(File(file.root, file.folder).path)).joinToString("  ·  "),
                Modifier.fillMaxWidth(),
            )
        }
    }
}

/** While dragging, the label of where the photo would go, stronger the further it's dragged. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.DragHint(setup: SwipeSetup, offset: Offset, threshold: Float) {
    val distance = maxOf(abs(offset.x), abs(offset.y))
    if (distance < threshold / 4) return
    val direction = if (abs(offset.x) >= abs(offset.y)) {
        if (offset.x > 0) Direction.RIGHT else Direction.LEFT
    } else {
        if (offset.y < 0) Direction.UP else Direction.DOWN
    }
    val color = choiceColor(setup, direction)
    val strength = (distance / threshold).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxSize()
            .background(color.copy(alpha = 0.25f * strength)),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer { alpha = strength }
            .clip(RoundedCornerShape(14.dp))
            .background(color)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Icon(choiceIcon(setup, direction), contentDescription = null, tint = Color.White)
        Spacer(Modifier.padding(start = 8.dp))
        Text(choiceLabel(setup, direction), style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

/** Rapid mode's small coloured badge saying what the last photo became. */
@Composable
private fun Badge(flash: Flash, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(flash.color)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Icon(flash.icon, contentDescription = null, tint = Color.White)
        Spacer(Modifier.padding(start = 6.dp))
        Text(flash.label, style = MaterialTheme.typography.titleSmall, color = Color.White)
    }
}

/** One button per direction, laid out left to right like the arrow keys, even in Arabic. */
@Composable
private fun Buttons(setup: SwipeSetup, enabled: Boolean, onDecide: (Direction) -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Direction.entries.forEach { direction ->
                val arrow = when (direction) {
                    Direction.LEFT -> Icons.AutoMirrored.Rounded.ArrowBack
                    Direction.DOWN -> Icons.Rounded.ArrowDownward
                    Direction.UP -> Icons.Rounded.ArrowUpward
                    Direction.RIGHT -> Icons.AutoMirrored.Rounded.ArrowForward
                }
                TintedButton(
                    text = choiceLabel(setup, direction),
                    onClick = { onDecide(direction) },
                    enabled = enabled,
                    color = choiceColor(setup, direction),
                    icon = arrow,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Every photo in the session has been decided on. */
@Composable
private fun Finished(tally: Map<SetupAction, Int>, toGf: Int, total: Int, onUndo: (() -> Unit)?) {
    val navigator = LocalNavigator.current
    val trashed = tally[SetupAction.TRASH] ?: 0
    val kept = (tally[SetupAction.KEEP] ?: 0) + (tally[SetupAction.FAVORITE] ?: 0) + (tally[SetupAction.MOVE] ?: 0) + (tally[SetupAction.ASK] ?: 0) - toGf
    val body = if (total == 0) {
        stringResource(Res.string.sort_nothing_body)
    } else {
        listOfNotNull(
            pluralStringResource(Res.plurals.sort_done_kept, kept, formatCount(kept)),
            if (toGf > 0) pluralStringResource(Res.plurals.sort_done_gf, toGf, formatCount(toGf)) else null,
            pluralStringResource(Res.plurals.sort_done_trashed, trashed, formatCount(trashed)),
        ).joinToString("\n")
    }
    EmptyState(
        icon = Icons.Rounded.CheckCircle,
        iconColor = SwipeColors.Keep,
        title = stringResource(if (total == 0) Res.string.sort_nothing_title else Res.string.sort_done_title),
        body = body,
    ) {
        Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (trashed > 0) {
                PillButton(stringResource(Res.string.sort_open_trash), onClick = { navigator.go(Page.Trash) })
            }
            TintedButton(stringResource(Res.string.sort_back_home), onClick = { navigator.go(Page.Home) }, modifier = Modifier.fillMaxWidth())
            if (onUndo != null) {
                TintedButton(
                    stringResource(Res.string.sort_undo),
                    onClick = onUndo,
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    color = MaterialTheme.palette.gray,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun flyOut(direction: Direction): Offset = when (direction) {
    Direction.LEFT -> Offset(-FLY_DISTANCE, 0f)
    Direction.RIGHT -> Offset(FLY_DISTANCE, 0f)
    Direction.UP -> Offset(0f, -FLY_DISTANCE)
    Direction.DOWN -> Offset(0f, FLY_DISTANCE)
}

private val DRAG_THRESHOLD = 120.dp
private val RAPID_THRESHOLD = 40.dp
private const val PRELOAD = 3
private const val RAPID_PRELOAD = 5
private const val FLASH_MS = 600L
private const val FLY_DISTANCE = 1600f
private const val FLY_MS = 160
private const val MAX_TILT = 8f
private const val PRELOAD_SIDE = 1200
