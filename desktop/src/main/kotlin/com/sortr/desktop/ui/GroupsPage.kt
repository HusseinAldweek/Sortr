package com.sortr.desktop.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Swipe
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.PhotoGroup
import com.sortr.desktop.data.Selection
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.exact_empty_body
import com.sortr.desktop.resources.exact_empty_title
import com.sortr.desktop.resources.exact_hint
import com.sortr.desktop.resources.grid_sort_these
import com.sortr.desktop.resources.grid_trashed
import com.sortr.desktop.resources.groups_best
import com.sortr.desktop.resources.groups_clean_all_body
import com.sortr.desktop.resources.groups_clean_all_title
import com.sortr.desktop.resources.groups_count
import com.sortr.desktop.resources.groups_freeable
import com.sortr.desktop.resources.groups_keep_all
import com.sortr.desktop.resources.groups_keep_best
import com.sortr.desktop.resources.groups_keep_badge
import com.sortr.desktop.resources.groups_keep_best_all
import com.sortr.desktop.resources.groups_keep_everything
import com.sortr.desktop.resources.groups_keep_everything_body
import com.sortr.desktop.resources.groups_keep_everything_title
import com.sortr.desktop.resources.groups_keep_one
import com.sortr.desktop.resources.groups_keep_one_all
import com.sortr.desktop.resources.groups_keep_this
import com.sortr.desktop.resources.groups_kept
import com.sortr.desktop.resources.groups_sort_all
import com.sortr.desktop.resources.groups_still_checking
import com.sortr.desktop.resources.page_exact
import com.sortr.desktop.resources.page_similar
import com.sortr.desktop.resources.similar_empty_body
import com.sortr.desktop.resources.similar_empty_title
import com.sortr.desktop.resources.similar_hint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import com.sortr.desktop.resources.groups_click_hint
import com.sortr.desktop.resources.groups_click_hint_opens
import com.sortr.desktop.resources.groups_keep_chosen

/**
 * Similar photos ([exact] false) or exact duplicates ([exact] true), in groups. Sortr picks the
 * one to keep in each group; a click on the circle of another photo keeps that one instead.
 * At the top: keep the best of every group at once, keep everything, or sort them one by one.
 * Every choice can be undone, here or on the Recent page.
 */
@Composable
fun GroupsPage(exact: Boolean) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val viewer = LocalViewer.current
    val library = services.library
    val flow: Flow<List<PhotoGroup>> = remember(exact) { if (exact) library.exactGroups() else library.similarGroups() }
    val groups by flow.collectAsState(null)
    val checked by library.checked.collectAsState(0 to 0)
    // The photos to keep in a group, when the user picked others than Sortr's. Keyed by the
    // group's lowest id so a choice survives the list being worked out again.
    var keepers by remember(exact) { mutableStateOf(emptyMap<Long, Set<Long>>()) }
    val clickOpens by services.settings.clickOpens.collectAsState()
    var confirmAll by remember { mutableStateOf(false) }
    var confirmKeepAll by remember { mutableStateOf(false) }
    val list = groups.orEmpty()
    val title = stringResource(if (exact) Res.string.page_exact else Res.string.page_similar)

    fun keepersOf(group: PhotoGroup): Set<Long> {
        val ids = group.files.mapTo(HashSet()) { it.id }
        return keepers[group.key]?.filter { it in ids }?.toSet()?.takeIf { it.isNotEmpty() } ?: setOf(group.bestId)
    }

    /** A click on a photo: it's kept, or not; at least one photo of a group always is. */
    fun toggleKeeper(group: PhotoGroup, file: FileEntity) {
        val now = keepersOf(group)
        val next = if (file.id in now) now - file.id else now + file.id
        if (next.isNotEmpty()) keepers = keepers + (group.key to next)
    }

    fun keepOne(chosen: List<PhotoGroup>) {
        val choices = chosen.map { it to keepersOf(it) }
        services.scope.launch {
            val (actions, trashed) = library.keepOne(choices)
            messages.showUndo({ getPluralString(Res.plurals.grid_trashed, trashed, formatCount(trashed)) }) {
                services.scope.launch { library.undoActions(actions) }
            }
        }
    }

    fun keepAll(chosen: List<PhotoGroup>) {
        services.scope.launch {
            val actions = library.keepAll(chosen)
            val count = chosen.sumOf { it.files.size }
            messages.showUndo({ getString(Res.string.groups_kept, formatCount(count)) }) {
                services.scope.launch { library.undoActions(actions) }
            }
        }
    }

    LargeTitleScaffold(
        title = title,
        subtitle = groups?.let { pluralStringResource(Res.plurals.groups_count, it.size, formatCount(it.size)) },
    ) {
        val stillChecking = checked.first < checked.second
        val checkingText = if (stillChecking) stringResource(Res.string.groups_still_checking, formatCount(checked.first), formatCount(checked.second)) else null
        when {
            groups == null -> Unit
            list.isEmpty() -> EmptyState(
                icon = if (exact) Icons.Rounded.ContentCopy else Icons.Rounded.AutoAwesome,
                title = stringResource(if (exact) Res.string.exact_empty_title else Res.string.similar_empty_title),
                body = checkingText ?: stringResource(if (exact) Res.string.exact_empty_body else Res.string.similar_empty_body),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "summary") {
                    val extras = list.sumOf { group -> group.files.count { it.id !in keepersOf(group) } }
                    val freeable = list.sumOf { group -> group.files.filter { it.id !in keepersOf(group) }.sumOf { it.size } }
                    GroupedCard {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                stringResource(
                                    Res.string.groups_freeable,
                                    pluralStringResource(Res.plurals.groups_count, list.size, formatCount(list.size)),
                                    formatSize(freeable),
                                ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Footnote(stringResource(if (exact) Res.string.exact_hint else Res.string.similar_hint), Modifier.padding(top = 4.dp))
                            Footnote(stringResource(if (clickOpens) Res.string.groups_click_hint_opens else Res.string.groups_click_hint), Modifier.padding(top = 2.dp))
                            if (checkingText != null) Footnote(checkingText, Modifier.padding(top = 4.dp))
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                PillButton(
                                    text = stringResource(if (exact) Res.string.groups_keep_one_all else Res.string.groups_keep_best_all),
                                    onClick = { if (extras > 0) confirmAll = true },
                                    icon = if (exact) Icons.Rounded.Check else Icons.Rounded.Star,
                                    modifier = Modifier.widthIn(max = 300.dp),
                                )
                                TintedButton(
                                    stringResource(Res.string.groups_sort_all),
                                    onClick = {
                                        val ids = list.flatMap { group -> group.files.map { it.id } }
                                        navigator.open(Page.Sort(Selection.Files(ids), SortKind.CHOSEN, title))
                                    },
                                    icon = Icons.Rounded.Swipe,
                                )
                                TintedButton(
                                    stringResource(Res.string.groups_keep_everything),
                                    onClick = { confirmKeepAll = true },
                                    color = MaterialTheme.palette.gray,
                                )
                            }
                        }
                    }
                }
                items(list, key = { it.key }) { group ->
                    GroupCard(
                        group = group,
                        exact = exact,
                        keeperIds = keepersOf(group),
                        clickOpens = clickOpens,
                        onOpen = { index -> viewer.open(group.files, index) },
                        onChoose = { file -> toggleKeeper(group, file) },
                        onKeepOne = { keepOne(listOf(group)) },
                        onKeepAll = { keepAll(listOf(group)) },
                        onSort = { navigator.open(Page.Sort(Selection.Files(group.files.map { it.id }), SortKind.CHOSEN, title)) },
                    )
                }
            }
        }
    }

    if (confirmAll) {
        val extras = list.sumOf { group -> group.files.count { it.id !in keepersOf(group) } }
        ConfirmDialog(
            title = stringResource(Res.string.groups_clean_all_title),
            text = stringResource(Res.string.groups_clean_all_body, formatCount(extras)),
            confirmLabel = stringResource(if (exact) Res.string.groups_keep_one_all else Res.string.groups_keep_best_all),
            destructive = true,
            onConfirm = {
                confirmAll = false
                keepOne(list)
            },
            onDismiss = { confirmAll = false },
        )
    }
    if (confirmKeepAll) {
        val count = list.sumOf { it.files.size }
        ConfirmDialog(
            title = stringResource(Res.string.groups_keep_everything_title),
            text = stringResource(Res.string.groups_keep_everything_body, formatCount(count)),
            confirmLabel = stringResource(Res.string.groups_keep_everything),
            onConfirm = {
                confirmKeepAll = false
                keepAll(list)
            },
            onDismiss = { confirmKeepAll = false },
        )
    }
}

/** A group's lowest id: stays the same while the group is worked out again. */
private val PhotoGroup.key: Long get() = files.minOf { it.id }

@Composable
private fun GroupCard(
    group: PhotoGroup,
    exact: Boolean,
    keeperIds: Set<Long>,
    clickOpens: Boolean,
    onOpen: (Int) -> Unit,
    onChoose: (FileEntity) -> Unit,
    onKeepOne: () -> Unit,
    onKeepAll: () -> Unit,
    onSort: () -> Unit,
) {
    GroupedCard {
        Column(Modifier.padding(14.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(group.files, key = { _, file -> file.id }) { index, file ->
                    CopyTile(
                        file = file,
                        exact = exact,
                        isKeeper = file.id in keeperIds,
                        isBestShot = !exact && file.id == group.bestId,
                        clickOpens = clickOpens,
                        onOpen = { onOpen(index) },
                        onChoose = { onChoose(file) },
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val chosenOwn = keeperIds != setOf(group.bestId)
                TintedButton(
                    when {
                        chosenOwn -> stringResource(Res.string.groups_keep_chosen, formatCount(keeperIds.size))
                        exact -> stringResource(Res.string.groups_keep_one)
                        else -> stringResource(Res.string.groups_keep_best)
                    },
                    onClick = onKeepOne,
                    icon = if (exact) Icons.Rounded.Check else Icons.Rounded.Star,
                    color = SwipeColors.Keep,
                    compact = true,
                )
                TintedButton(
                    stringResource(Res.string.groups_keep_all),
                    onClick = onKeepAll,
                    color = MaterialTheme.palette.gray,
                    compact = true,
                )
                TintedButton(
                    stringResource(Res.string.grid_sort_these),
                    onClick = onSort,
                    icon = Icons.Rounded.Swipe,
                    compact = true,
                )
                Spacer(Modifier.width(8.dp))
                if (!exact) Footnote(ltr(group.files.first().let { File(it.root, it.folder).path }))
            }
        }
    }
}

/**
 * One photo of a group. A click marks it to keep or not, and a double click opens it (or, with
 * "Clicking a photo opens it", a click opens and the circle in its corner marks it). In similar
 * groups a star marks Sortr's pick of the best shot, and stays if another is kept.
 */
@Composable
private fun CopyTile(
    file: FileEntity,
    exact: Boolean,
    isKeeper: Boolean,
    isBestShot: Boolean,
    clickOpens: Boolean,
    onOpen: () -> Unit,
    onChoose: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    // Exact copies are all the same size: where they are tells them apart.
    val caption = if (exact) File(file.path).parentFile?.name.orEmpty() else formatSize(file.size)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(150.dp)
                .clip(shape)
                .then(if (isKeeper) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                .photoClicks(file.id, clickOpens, onChoose, onOpen),
        ) {
            Thumbnail(file, Modifier.fillMaxSize())
            if (file.isVideo) {
                Icon(
                    Icons.Rounded.PlayCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(22.dp),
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
                    Text(stringResource(if (exact) Res.string.groups_keep_badge else Res.string.groups_best), color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            KeepCircle(isKeeper, onChoose, Modifier.align(Alignment.TopEnd))
        }
        Text(
            ltr(caption),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(150.dp).padding(top = 4.dp),
        )
    }
}

/** The round mark that picks the photo to keep. */
@Composable
private fun KeepCircle(chosen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    HoverHint(stringResource(Res.string.groups_keep_this), modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(40.dp).clickable(onClick = onClick),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (chosen) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.3f))
                    .border(2.dp, Color.White, CircleShape),
            ) {
                if (chosen) Icon(Icons.Rounded.Check, contentDescription = stringResource(Res.string.groups_keep_this), tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
    }
}
