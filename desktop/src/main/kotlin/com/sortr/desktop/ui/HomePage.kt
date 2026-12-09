package com.sortr.desktop.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.Counts
import com.sortr.desktop.data.FolderEntity
import com.sortr.desktop.data.ScanState
import com.sortr.desktop.data.Selection
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.custom_row_body
import com.sortr.desktop.resources.custom_title
import com.sortr.desktop.resources.folder_add
import com.sortr.desktop.resources.folder_choose
import com.sortr.desktop.resources.folder_overlaps
import com.sortr.desktop.resources.folder_remove
import com.sortr.desktop.resources.folder_remove_body
import com.sortr.desktop.resources.folder_remove_title
import com.sortr.desktop.resources.folder_scan_again
import com.sortr.desktop.resources.folder_scan_again_subtitle
import com.sortr.desktop.resources.home_clean_up
import com.sortr.desktop.resources.home_empty_body
import com.sortr.desktop.resources.home_empty_title
import com.sortr.desktop.resources.home_folders
import com.sortr.desktop.resources.home_folders_footer
import com.sortr.desktop.resources.home_keys_hint
import com.sortr.desktop.resources.home_start_sorting
import com.sortr.desktop.resources.goal_progress
import com.sortr.desktop.resources.goal_reached
import com.sortr.desktop.resources.goal_streak
import com.sortr.desktop.resources.goal_streak_none
import com.sortr.desktop.resources.groups_count
import com.sortr.desktop.resources.home_tile_to_sort
import com.sortr.desktop.resources.home_to_sort
import com.sortr.desktop.resources.moves_waiting
import com.sortr.desktop.resources.moves_waiting_body
import com.sortr.desktop.resources.home_total
import com.sortr.desktop.resources.on_this_day_body
import com.sortr.desktop.resources.page_blurry
import com.sortr.desktop.resources.page_exact
import com.sortr.desktop.resources.page_favorites
import com.sortr.desktop.resources.page_home
import com.sortr.desktop.resources.page_large
import com.sortr.desktop.resources.page_plain
import com.sortr.desktop.resources.page_on_this_day
import com.sortr.desktop.resources.page_similar
import com.sortr.desktop.resources.page_trash
import com.sortr.desktop.resources.page_videos
import com.sortr.desktop.resources.quick_clean_caption
import com.sortr.desktop.resources.quick_clean_nothing
import com.sortr.desktop.resources.quick_clean_title
import com.sortr.desktop.resources.scan_checking
import com.sortr.desktop.resources.scan_listing
import com.sortr.domain.model.DailyGoal
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.time.LocalDate
import com.sortr.desktop.data.MediaCountsRow
import com.sortr.desktop.data.SortMedia
import com.sortr.desktop.resources.home_left_to_sort
import com.sortr.desktop.resources.home_organize_body
import com.sortr.desktop.resources.home_split
import com.sortr.desktop.resources.home_start_photos
import com.sortr.desktop.resources.home_start_videos
import com.sortr.desktop.resources.home_tile_to_sort_count
import com.sortr.desktop.resources.page_organize
import com.sortr.desktop.resources.sort_media_all_count
import com.sortr.desktop.resources.sort_media_photos_count
import com.sortr.desktop.resources.sort_media_videos_count

/** Home: how much is left to sort, the clean-up shortcuts, and the folders Sortr looks in. */
@Composable
fun HomePage() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val messages = LocalMessages.current
    val library = services.library
    val folders by library.folders.collectAsState(null)
    val counts by library.counts.collectAsState(Counts(0, 0, 0, 0))
    val scan by services.scanner.state.collectAsState()
    var removing by remember { mutableStateOf<FolderEntity?>(null) }
    var quickClean by remember { mutableStateOf<List<Long>?>(null) }
    var groupCounts by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val quick by library.quickCounts.collectAsState(null)
    val chooseTitle = stringResource(Res.string.folder_choose)

    // Worked out again whenever what's left to sort changes, or a scan finishes.
    LaunchedEffect(counts, scan is ScanState.Idle) {
        if (scan is ScanState.Idle) {
            quickClean = library.quickClean()
            groupCounts = library.groupCounts()
        }
    }

    fun addFolder() {
        val folder = SystemFiles.chooseFolder(chooseTitle) ?: return
        services.scope.launch {
            val known = folders.orEmpty().map { File(it.path) }
            val inside = known.firstOrNull { folder.absoluteFile.startsWith(it) || it.startsWith(folder.absoluteFile) }
            if (inside != null) {
                messages.show { getString(Res.string.folder_overlaps, ltr(inside.absolutePath)) }
            } else {
                library.addFolder(folder)
                services.scanner.start()
            }
        }
    }

    LargeTitleScaffold(title = stringResource(Res.string.page_home)) {
        val list = folders ?: return@LargeTitleScaffold
        if (list.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.FolderOpen,
                title = stringResource(Res.string.home_empty_title),
                body = stringResource(Res.string.home_empty_body),
            ) {
                PillButton(stringResource(Res.string.folder_add), onClick = ::addFolder, icon = Icons.Rounded.Add, modifier = Modifier.widthIn(max = 320.dp))
            }
            return@LargeTitleScaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding, vertical = 8.dp),
        ) {
            Column(Modifier.widthIn(max = 980.dp)) {
                val byType by library.toSortByType.collectAsState(MediaCountsRow(0, 0))
                val media by services.settings.sortMedia.collectAsState()
                SortCard(counts, byType, scan, media, onMedia = services.settings::setSortMedia) { navigator.open(Page.Sort(Selection.Everything)) }

                val onThisDay by remember { library.onThisDay() }.collectAsState(emptyList())
                val favorites by remember { library.favorites() }.collectAsState(emptyList())
                val goal by services.settings.dailyGoal.collectAsState()
                val perDay by remember { library.sortedPerDay() }.collectAsState(emptyMap())
                val pending by remember { library.pendingMoves() }.collectAsState(emptyList())
                val progress = DailyGoal.progress(perDay, goal, LocalDate.now())
                GroupedSection(Modifier.padding(top = 12.dp)) {
                    if (pending.isNotEmpty()) {
                        row {
                            ListRow(
                                title = pluralStringResource(Res.plurals.moves_waiting, pending.size, formatCount(pending.size)),
                                subtitle = stringResource(Res.string.moves_waiting_body),
                                icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                                iconColor = MaterialTheme.palette.blue,
                                onClick = { navigator.go(Page.Albums) },
                            )
                        }
                    }
                    if (progress.enabled) {
                        row {
                            ListRow(
                                title = if (progress.reached) {
                                    stringResource(Res.string.goal_reached)
                                } else {
                                    stringResource(Res.string.goal_progress, formatCount(progress.today), formatCount(progress.goal))
                                },
                                subtitle = if (progress.streak > 0) {
                                    stringResource(Res.string.goal_streak, formatCount(progress.streak))
                                } else {
                                    stringResource(Res.string.goal_streak_none)
                                },
                                icon = Icons.Rounded.Flag,
                                iconColor = MaterialTheme.palette.green,
                                onClick = if (counts.toSort > 0) ({ navigator.open(Page.Sort(Selection.Everything)) }) else null,
                                trailing = {
                                    CircularProgressIndicator(
                                        progress = { progress.fraction },
                                        modifier = Modifier.size(26.dp),
                                        color = MaterialTheme.palette.green,
                                        trackColor = MaterialTheme.palette.fill,
                                        strokeWidth = 4.dp,
                                    )
                                },
                            )
                        }
                    }
                    if (onThisDay.isNotEmpty()) {
                        row {
                            ListRow(
                                title = stringResource(Res.string.page_on_this_day),
                                subtitle = pluralStringResource(Res.plurals.on_this_day_body, onThisDay.size, formatCount(onThisDay.size)),
                                icon = Icons.Rounded.Today,
                                iconColor = MaterialTheme.palette.orange,
                                onClick = { navigator.open(Page.OnThisDay) },
                            )
                        }
                    }
                    if (favorites.isNotEmpty()) {
                        row {
                            ListRow(
                                title = stringResource(Res.string.page_favorites),
                                value = formatCount(favorites.size),
                                icon = Icons.Rounded.Favorite,
                                iconColor = MaterialTheme.palette.pink,
                                onClick = { navigator.go(Page.Favorites) },
                            )
                        }
                    }
                    row {
                        ListRow(
                            title = stringResource(Res.string.custom_title),
                            subtitle = stringResource(Res.string.custom_row_body),
                            icon = Icons.Rounded.Tune,
                            iconColor = MaterialTheme.palette.purple,
                            onClick = { navigator.open(Page.Custom) },
                        )
                    }
                    row {
                        ListRow(
                            title = stringResource(Res.string.page_organize),
                            subtitle = stringResource(Res.string.home_organize_body),
                            icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                            iconColor = MaterialTheme.palette.teal,
                            onClick = { navigator.go(Page.Organize) },
                        )
                    }
                }

                SectionTitle(stringResource(Res.string.home_clean_up))
                val clean = quickClean.orEmpty()
                val p = MaterialTheme.palette
                TileGrid(
                    columns = 3,
                    tiles = listOf(
                        { m ->
                            SmartTile(
                                title = stringResource(Res.string.quick_clean_title),
                                icon = Icons.Rounded.Bolt,
                                color = p.orange,
                                count = formatCount(clean.size),
                                caption = stringResource(Res.string.quick_clean_caption),
                                modifier = m,
                                onClick = {
                                    if (clean.isEmpty()) {
                                        messages.show { getString(Res.string.quick_clean_nothing) }
                                    } else {
                                        navigator.open(Page.Sort(Selection.Files(clean), SortKind.QUICK_CLEAN))
                                    }
                                },
                            )
                        },
                        { m ->
                            SmartTile(
                                stringResource(Res.string.page_similar), Icons.Rounded.AutoAwesome, p.purple, { navigator.go(Page.Similar) }, m,
                                count = groupCounts?.first?.let(::formatCount),
                                caption = groupCounts?.first?.let { pluralStringResource(Res.plurals.groups_count, it, formatCount(it)) },
                            )
                        },
                        { m ->
                            SmartTile(
                                stringResource(Res.string.page_exact), Icons.Rounded.ContentCopy, p.orange, { navigator.go(Page.Exact) }, m,
                                count = groupCounts?.second?.let(::formatCount),
                                caption = groupCounts?.second?.let { pluralStringResource(Res.plurals.groups_count, it, formatCount(it)) },
                            )
                        },
                        { m -> SmartTile(stringResource(Res.string.page_blurry), Icons.Rounded.BlurOn, p.teal, { navigator.go(Page.Blurry) }, m, count = quick?.blurry?.let(::formatCount)) },
                        { m -> SmartTile(stringResource(Res.string.page_plain), Icons.Rounded.CropSquare, p.blue, { navigator.go(Page.Plain) }, m, count = quick?.plain?.let(::formatCount)) },
                        { m ->
                            SmartTile(
                                stringResource(Res.string.page_videos), Icons.Rounded.Videocam, p.indigo, { navigator.go(Page.Videos) }, m,
                                count = quick?.allVideos?.let(::formatCount),
                                caption = quick?.takeIf { it.allVideos > 0 }?.let { stringResource(Res.string.home_tile_to_sort_count, formatCount(it.videos)) },
                            )
                        },
                        { m ->
                            SmartTile(
                                stringResource(Res.string.page_large), Icons.Rounded.SdStorage, p.orange, { navigator.go(Page.Large) }, m,
                                count = quick?.allLarge?.let(::formatCount),
                                caption = quick?.takeIf { it.allLarge > 0 }?.let { stringResource(Res.string.home_tile_to_sort_count, formatCount(it.large)) },
                            )
                        },
                        { m ->
                            SmartTile(
                                stringResource(Res.string.page_trash),
                                Icons.Rounded.Delete,
                                p.red,
                                { navigator.go(Page.Trash) },
                                m,
                                count = formatCount(counts.trashed),
                            )
                        },
                    ),
                )

                GroupedSection(
                    header = stringResource(Res.string.home_folders),
                    footer = stringResource(Res.string.home_folders_footer),
                ) {
                    list.forEach { folder ->
                        row {
                            ListRow(
                                title = ltr(File(folder.path).name.ifEmpty { folder.path }),
                                subtitle = ltr(folder.path),
                                icon = Icons.Rounded.Folder,
                                iconColor = MaterialTheme.palette.blue,
                                onClick = { SystemFiles.open(folder.path) },
                                showChevron = false,
                                trailing = {
                                    TintedButton(
                                        stringResource(Res.string.folder_remove),
                                        onClick = { removing = folder },
                                        color = MaterialTheme.palette.red,
                                        compact = true,
                                    )
                                },
                            )
                        }
                    }
                    row {
                        ListRow(
                            title = stringResource(Res.string.folder_add),
                            icon = Icons.Rounded.Add,
                            iconColor = MaterialTheme.palette.green,
                            titleColor = MaterialTheme.colorScheme.primary,
                            showChevron = false,
                            onClick = ::addFolder,
                        )
                    }
                    row {
                        ListRow(
                            title = stringResource(Res.string.folder_scan_again),
                            subtitle = stringResource(Res.string.folder_scan_again_subtitle),
                            icon = Icons.Rounded.Refresh,
                            iconColor = MaterialTheme.palette.gray,
                            showChevron = false,
                            onClick = { services.scanner.start() },
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    removing?.let { folder ->
        ConfirmDialog(
            title = stringResource(Res.string.folder_remove_title),
            text = stringResource(Res.string.folder_remove_body, ltr(folder.path)),
            confirmLabel = stringResource(Res.string.folder_remove),
            destructive = true,
            onConfirm = {
                removing = null
                services.scope.launch { library.removeFolder(folder.path) }
            },
            onDismiss = { removing = null },
        )
    }
}

/**
 * The big card at the top: what's left to sort (photos and videos apart), the progress bar, and
 * Start sorting for everything, only photos or only videos.
 */
@Composable
private fun SortCard(
    counts: Counts,
    byType: MediaCountsRow,
    scan: ScanState,
    media: SortMedia,
    onMedia: (SortMedia) -> Unit,
    onStart: () -> Unit,
) {
    val left = when (media) {
        SortMedia.ALL -> counts.toSort
        SortMedia.PHOTOS -> byType.photos
        SortMedia.VIDEOS -> byType.videos
    }
    GroupedCard {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Swipe, MaterialTheme.colorScheme.primary, size = 44.dp)
                Spacer(Modifier.padding(start = 14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(Res.string.home_left_to_sort, formatCount(counts.toSort)),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        stringResource(Res.string.home_split, formatCount(byType.photos), formatCount(byType.videos)) + "  ·  " +
                            pluralStringResource(Res.plurals.home_total, counts.total, formatCount(counts.total)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            val sorted = if (counts.total == 0) 0f else (counts.total - counts.toSort).toFloat() / counts.total
            LinearProgressIndicator(
                progress = { sorted },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small),
                trackColor = MaterialTheme.palette.fill,
                drawStopIndicator = {},
                gapSize = 0.dp,
            )
            when (scan) {
                ScanState.Idle -> Unit
                is ScanState.Listing -> Footnote(
                    pluralStringResource(Res.plurals.scan_listing, scan.found, formatCount(scan.found)),
                    Modifier.padding(top = 8.dp),
                )
                is ScanState.Checking -> Footnote(
                    stringResource(Res.string.scan_checking, formatCount(scan.done), formatCount(scan.total)),
                    Modifier.padding(top = 8.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            SegmentedControl(
                options = SortMedia.entries,
                selected = media,
                label = {
                    when (it) {
                        SortMedia.ALL -> stringResource(Res.string.sort_media_all_count, formatCount(counts.toSort))
                        SortMedia.PHOTOS -> stringResource(Res.string.sort_media_photos_count, formatCount(byType.photos))
                        SortMedia.VIDEOS -> stringResource(Res.string.sort_media_videos_count, formatCount(byType.videos))
                    }
                },
                onSelect = onMedia,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = stringResource(
                    when (media) {
                        SortMedia.ALL -> Res.string.home_start_sorting
                        SortMedia.PHOTOS -> Res.string.home_start_photos
                        SortMedia.VIDEOS -> Res.string.home_start_videos
                    },
                ),
                onClick = onStart,
                enabled = left > 0,
                modifier = Modifier.widthIn(max = 320.dp),
            )
            Footnote(stringResource(Res.string.home_keys_hint), Modifier.padding(top = 10.dp))
        }
    }
}
