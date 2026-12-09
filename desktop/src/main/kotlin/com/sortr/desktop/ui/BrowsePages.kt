package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.DateEntry
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.Library
import com.sortr.desktop.data.RecentItem
import com.sortr.desktop.data.Selection
import com.sortr.desktop.data.Sources
import com.sortr.desktop.data.screenshotHome
import com.sortr.desktop.data.toSort
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.all_empty_body
import com.sortr.desktop.resources.all_empty_title
import com.sortr.desktop.resources.browse_all_sorted
import com.sortr.desktop.resources.browse_to_sort
import com.sortr.desktop.resources.dates_sort_year
import com.sortr.desktop.resources.dates_whole_year
import com.sortr.desktop.resources.grid_count
import com.sortr.desktop.resources.grid_moving
import com.sortr.desktop.resources.grid_sort_these
import com.sortr.desktop.resources.on_this_day_body
import com.sortr.desktop.resources.on_this_day_empty_body
import com.sortr.desktop.resources.on_this_day_empty_title
import com.sortr.desktop.resources.page_dates
import com.sortr.desktop.resources.page_on_this_day
import com.sortr.desktop.resources.page_sources
import com.sortr.desktop.resources.page_stats
import com.sortr.desktop.resources.recent_deleted
import com.sortr.desktop.resources.recent_empty_body
import com.sortr.desktop.resources.recent_empty_title
import com.sortr.desktop.resources.recent_filter_all
import com.sortr.desktop.resources.recent_filter_deleted
import com.sortr.desktop.resources.recent_filter_kept
import com.sortr.desktop.resources.recent_filter_private
import com.sortr.desktop.resources.recent_filter_skipped
import com.sortr.desktop.resources.recent_hint
import com.sortr.desktop.resources.recent_kept
import com.sortr.desktop.resources.recent_private
import com.sortr.desktop.resources.recent_skipped
import com.sortr.desktop.resources.recent_title
import com.sortr.desktop.resources.recent_today
import com.sortr.desktop.resources.recent_undo
import com.sortr.desktop.resources.recent_undone
import com.sortr.desktop.resources.recent_yesterday
import com.sortr.desktop.resources.screenshots_all
import com.sortr.desktop.resources.screenshots_empty_body
import com.sortr.desktop.resources.screenshots_empty_title
import com.sortr.desktop.resources.screenshots_old
import com.sortr.desktop.resources.screenshots_tidy_action
import com.sortr.desktop.resources.screenshots_tidy_body
import com.sortr.desktop.resources.screenshots_tidy_confirm_body
import com.sortr.desktop.resources.screenshots_tidy_confirm_title
import com.sortr.desktop.resources.screenshots_tidy_done
import com.sortr.desktop.resources.screenshots_tidy_title
import com.sortr.desktop.resources.source_camera
import com.sortr.desktop.resources.source_downloads
import com.sortr.desktop.resources.source_instagram
import com.sortr.desktop.resources.source_messenger
import com.sortr.desktop.resources.source_screen_recordings
import com.sortr.desktop.resources.source_screenshots
import com.sortr.desktop.resources.source_snapchat
import com.sortr.desktop.resources.source_telegram
import com.sortr.desktop.resources.source_tiktok
import com.sortr.desktop.resources.source_whatsapp
import com.sortr.desktop.resources.source_whatsapp_photos
import com.sortr.desktop.resources.source_whatsapp_private
import com.sortr.desktop.resources.source_whatsapp_sent
import com.sortr.desktop.resources.source_whatsapp_videos
import com.sortr.desktop.resources.sources_empty_body
import com.sortr.desktop.resources.sources_empty_title
import com.sortr.desktop.resources.sources_hint
import com.sortr.desktop.resources.stats_albums
import com.sortr.desktop.resources.stats_deleted
import com.sortr.desktop.resources.stats_footer
import com.sortr.desktop.resources.stats_freed
import com.sortr.desktop.resources.stats_in_trash
import com.sortr.desktop.resources.stats_in_vault
import com.sortr.desktop.resources.stats_kept
import com.sortr.desktop.resources.stats_left
import com.sortr.desktop.resources.stats_photos
import com.sortr.desktop.resources.stats_reviewed
import com.sortr.desktop.resources.stats_section_decisions
import com.sortr.desktop.resources.stats_section_library
import com.sortr.desktop.resources.stats_section_years
import com.sortr.desktop.resources.stats_skipped
import com.sortr.desktop.resources.stats_sorted_percent
import com.sortr.desktop.resources.stats_videos
import com.sortr.desktop.resources.stats_waiting
import com.sortr.desktop.resources.whatsapp_empty_body
import com.sortr.desktop.resources.whatsapp_empty_title
import com.sortr.desktop.resources.whatsapp_everything
import com.sortr.desktop.resources.whatsapp_hint
import com.sortr.desktop.resources.whatsapp_part_photos
import com.sortr.desktop.resources.whatsapp_part_private
import com.sortr.desktop.resources.whatsapp_part_sent
import com.sortr.desktop.resources.whatsapp_part_videos
import com.sortr.domain.model.MediaSource
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.ScreenshotRules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import com.sortr.desktop.data.OrganizeKind
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import com.sortr.desktop.resources.org_goes_to
import com.sortr.desktop.resources.org_move_screenshots
import com.sortr.desktop.resources.org_move_screenshots_body

/** The name, symbol and colour of an app in the From apps list. */
private class SourceLook(val name: StringResource, val icon: ImageVector, val color: @Composable () -> Color)

private val looks: Map<MediaSource, SourceLook> = mapOf(
    MediaSource.CAMERA to SourceLook(Res.string.source_camera, Icons.Rounded.PhotoCamera) { MaterialTheme.palette.gray },
    MediaSource.SCREENSHOTS to SourceLook(Res.string.source_screenshots, Icons.Rounded.Screenshot) { MaterialTheme.palette.blue },
    MediaSource.SCREEN_RECORDINGS to SourceLook(Res.string.source_screen_recordings, Icons.Rounded.ScreenshotMonitor) { MaterialTheme.palette.indigo },
    MediaSource.WHATSAPP to SourceLook(Res.string.source_whatsapp, Icons.Rounded.Chat) { MaterialTheme.palette.green },
    MediaSource.SNAPCHAT to SourceLook(Res.string.source_snapchat, Icons.Rounded.PhotoCamera) { MaterialTheme.palette.yellow },
    MediaSource.TELEGRAM to SourceLook(Res.string.source_telegram, Icons.AutoMirrored.Rounded.Send) { MaterialTheme.palette.teal },
    MediaSource.INSTAGRAM to SourceLook(Res.string.source_instagram, Icons.Rounded.PhotoLibrary) { MaterialTheme.palette.pink },
    MediaSource.MESSENGER to SourceLook(Res.string.source_messenger, Icons.Rounded.Forum) { MaterialTheme.palette.blue },
    MediaSource.TIKTOK to SourceLook(Res.string.source_tiktok, Icons.Rounded.MusicNote) { MaterialTheme.palette.red },
    MediaSource.DOWNLOADS to SourceLook(Res.string.source_downloads, Icons.Rounded.Download) { MaterialTheme.palette.orange },
    MediaSource.WHATSAPP_PHOTOS to SourceLook(Res.string.source_whatsapp_photos, Icons.Rounded.PhotoLibrary) { MaterialTheme.palette.green },
    MediaSource.WHATSAPP_VIDEOS to SourceLook(Res.string.source_whatsapp_videos, Icons.Rounded.Videocam) { MaterialTheme.palette.green },
    MediaSource.WHATSAPP_SENT to SourceLook(Res.string.source_whatsapp_sent, Icons.AutoMirrored.Rounded.Send) { MaterialTheme.palette.green },
    MediaSource.WHATSAPP_PRIVATE to SourceLook(Res.string.source_whatsapp_private, Icons.Rounded.VisibilityOff) { MaterialTheme.palette.green },
)

/** WhatsApp's own page uses the short names. */
private val whatsAppPartNames = mapOf(
    MediaSource.WHATSAPP_PHOTOS to Res.string.whatsapp_part_photos,
    MediaSource.WHATSAPP_VIDEOS to Res.string.whatsapp_part_videos,
    MediaSource.WHATSAPP_SENT to Res.string.whatsapp_part_sent,
    MediaSource.WHATSAPP_PRIVATE to Res.string.whatsapp_part_private,
)

/** "12 to sort", or "All sorted". */
@Composable
private fun toSortText(toSort: Int): String =
    if (toSort == 0) stringResource(Res.string.browse_all_sorted) else pluralStringResource(Res.plurals.browse_to_sort, toSort, formatCount(toSort))

/** A page of rows, scrolling, at most as wide as reads well. */
@Composable
private fun ListPage(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    LargeTitleScaffold(title = title, subtitle = subtitle, onBack = onBack, actions = actions) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
        ) {
            Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

/** A grid of photos with a Sort button. */
@Composable
private fun SortableGridPage(
    title: String,
    files: List<FileEntity>?,
    emptyIcon: ImageVector,
    emptyTitle: String,
    emptyBody: String,
    hint: String? = null,
    groupByYear: Boolean = false,
) {
    val navigator = LocalNavigator.current
    LibraryGridPage(
        title = title,
        files = files,
        emptyIcon = emptyIcon,
        emptyTitle = emptyTitle,
        emptyBody = emptyBody,
        onBack = navigator::back,
        hint = hint,
        groupByYear = groupByYear,
        sortable = true,
    )
}

// ---- By date ----

@Composable
fun DatesPage() {
    val navigator = LocalNavigator.current
    val years by LocalServices.current.library.years().collectAsState(null)
    val list = years ?: return LargeTitleScaffold(title = stringResource(Res.string.page_dates)) {}
    if (list.isEmpty()) {
        LargeTitleScaffold(title = stringResource(Res.string.page_dates)) {
            EmptyState(Icons.Rounded.CalendarMonth, stringResource(Res.string.all_empty_title), stringResource(Res.string.all_empty_body))
        }
        return
    }
    ListPage(stringResource(Res.string.page_dates)) {
        GroupedSection {
            list.forEach { year ->
                row { DateRow(year, year.year.toString()) { navigator.open(Page.Year(year.year)) } }
            }
        }
    }
}

@Composable
private fun DateRow(entry: DateEntry, title: String, onClick: () -> Unit) {
    ListRow(
        title = title,
        subtitle = toSortText(entry.toSort),
        value = "${formatCount(entry.count)} · ${formatSize(entry.size)}",
        icon = Icons.Rounded.CalendarMonth,
        iconColor = MaterialTheme.palette.red,
        onClick = onClick,
    )
}

/** The months of one year, each opening its photos, and the whole year to sort at once. */
@Composable
fun YearPage(year: Int) {
    val navigator = LocalNavigator.current
    val services = LocalServices.current
    val months by services.library.months(year).collectAsState(null)
    val list = months.orEmpty()
    val toSort = list.sumOf { it.toSort }
    ListPage(
        title = year.toString(),
        onBack = navigator::back,
        subtitle = months?.let { pluralStringResource(Res.plurals.grid_count, list.sumOf { it.count }, formatCount(list.sumOf { it.count })) },
        actions = {
            if (toSort > 0) {
                TintedButton(
                    stringResource(Res.string.dates_sort_year),
                    onClick = {
                        services.scope.launch {
                            val ids = services.library.taken(year).first().filter { it.toSort }.map { it.id }
                            navigator.open(Page.Sort(Selection.Files(ids), SortKind.CHOSEN, year.toString()))
                        }
                    },
                    icon = Icons.Rounded.Swipe,
                    compact = true,
                )
            }
        },
    ) {
        GroupedSection {
            row {
                ListRow(
                    title = stringResource(Res.string.dates_whole_year, year.toString()),
                    subtitle = toSortText(toSort),
                    icon = Icons.Rounded.PhotoLibrary,
                    iconColor = MaterialTheme.palette.blue,
                    onClick = { navigator.open(Page.Taken(year, 0)) },
                )
            }
        }
        GroupedSection {
            list.forEach { month -> row { DateRow(month, monthName(month.month)) { navigator.open(Page.Taken(year, month.month)) } } }
        }
    }
}

/** The photos of a year or one of its months. */
@Composable
fun TakenPage(year: Int, month: Int) {
    val files by LocalServices.current.library.taken(year, month).collectAsState(null)
    SortableGridPage(
        title = if (month == 0) year.toString() else "${monthName(month)} $year",
        files = files,
        emptyIcon = Icons.Rounded.CalendarMonth,
        emptyTitle = stringResource(Res.string.all_empty_title),
        emptyBody = stringResource(Res.string.all_empty_body),
    )
}

private fun monthName(month: Int): String =
    java.time.Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())

// ---- From apps ----

@Composable
fun AppsPage() {
    val navigator = LocalNavigator.current
    val sources by LocalServices.current.library.sources().collectAsState(null)
    val list = sources ?: return LargeTitleScaffold(title = stringResource(Res.string.page_sources)) {}
    if (list.isEmpty()) {
        LargeTitleScaffold(title = stringResource(Res.string.page_sources)) {
            EmptyState(Icons.Rounded.Apps, stringResource(Res.string.sources_empty_title), stringResource(Res.string.sources_empty_body))
        }
        return
    }
    ListPage(stringResource(Res.string.page_sources)) {
        GroupedSection(footer = stringResource(Res.string.sources_hint)) {
            list.forEach { entry ->
                val look = looks.getValue(entry.source)
                row {
                    ListRow(
                        title = stringResource(look.name),
                        subtitle = toSortText(entry.toSort),
                        value = formatCount(entry.count),
                        icon = look.icon,
                        iconColor = look.color(),
                        onClick = {
                            navigator.open(
                                when (entry.source) {
                                    MediaSource.WHATSAPP -> Page.WhatsApp
                                    MediaSource.SCREENSHOTS -> Page.Screenshots
                                    else -> Page.Source(entry.source)
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

/** WhatsApp's photos, videos, sent media and private chats, each on its own. */
@Composable
fun WhatsAppPage() {
    val navigator = LocalNavigator.current
    val library = LocalServices.current.library
    val all by library.sources(listOf(MediaSource.WHATSAPP)).collectAsState(null)
    val parts by library.sources(Sources.WHATSAPP_PARTS).collectAsState(null)
    val whole = all?.firstOrNull()
    if (all != null && whole == null) {
        LargeTitleScaffold(title = stringResource(Res.string.source_whatsapp), onBack = navigator::back) {
            EmptyState(Icons.Rounded.Chat, stringResource(Res.string.whatsapp_empty_title), stringResource(Res.string.whatsapp_empty_body))
        }
        return
    }
    ListPage(
        title = stringResource(Res.string.source_whatsapp),
        onBack = navigator::back,
        subtitle = whole?.let { toSortText(it.toSort) },
    ) {
        GroupedSection(footer = stringResource(Res.string.whatsapp_hint)) {
            parts.orEmpty().forEach { entry ->
                val look = looks.getValue(entry.source)
                row {
                    ListRow(
                        title = stringResource(whatsAppPartNames.getValue(entry.source)),
                        subtitle = toSortText(entry.toSort),
                        value = formatCount(entry.count),
                        icon = look.icon,
                        iconColor = look.color(),
                        onClick = { navigator.open(Page.Source(entry.source)) },
                    )
                }
            }
        }
        if (whole != null) {
            GroupedSection {
                row {
                    ListRow(
                        title = stringResource(Res.string.whatsapp_everything),
                        subtitle = toSortText(whole.toSort),
                        value = formatCount(whole.count),
                        icon = Icons.Rounded.Chat,
                        iconColor = MaterialTheme.palette.green,
                        onClick = { navigator.open(Page.Source(MediaSource.WHATSAPP)) },
                    )
                }
            }
        }
    }
}

/** All screenshots, the older ones, and putting them all in one folder. */
@Composable
fun ScreenshotsPage() {
    val navigator = LocalNavigator.current
    val services = LocalServices.current
    val messages = LocalMessages.current
    val files by services.library.fromSource(MediaSource.SCREENSHOTS).collectAsState(null)
    val folders by services.library.folders.collectAsState(emptyList())
    var confirming by remember { mutableStateOf(false) }
    val list = files ?: return LargeTitleScaffold(title = stringResource(Res.string.source_screenshots), onBack = navigator::back) {}
    if (list.isEmpty()) {
        LargeTitleScaffold(title = stringResource(Res.string.source_screenshots), onBack = navigator::back) {
            EmptyState(Icons.Rounded.Screenshot, stringResource(Res.string.screenshots_empty_title), stringResource(Res.string.screenshots_empty_body))
        }
        return
    }
    val oldBefore = System.currentTimeMillis() - ScreenshotRules.OLD_AFTER_DAYS * 24L * 60 * 60 * 1000
    val old = list.filter { it.dateTaken < oldBefore }
    val home = screenshotHome(list, folders.firstOrNull()?.path)
    val outside = home?.let { folder -> list.filter { File(it.path).parentFile != folder && it.pendingMove == null } }.orEmpty()
    // Or straight into a folder the user picks (the Organize page's, remembered).
    val move = rememberFolderMove(OrganizeKind.SCREENSHOTS) { home }
    val chosenFolder = services.settings.organizeFolder(OrganizeKind.SCREENSHOTS)?.let(::File)
    val notInChosen = list.filter { chosenFolder == null || File(it.path).parentFile?.absoluteFile != chosenFolder.absoluteFile }
    ListPage(
        title = stringResource(Res.string.source_screenshots),
        onBack = navigator::back,
        subtitle = toSortText(list.count { it.toSort }),
    ) {
        GroupedSection {
            row {
                ListRow(
                    title = stringResource(Res.string.screenshots_all),
                    subtitle = toSortText(list.count { it.toSort }),
                    value = formatCount(list.size),
                    icon = Icons.Rounded.Screenshot,
                    iconColor = MaterialTheme.palette.blue,
                    onClick = { navigator.open(Page.Source(MediaSource.SCREENSHOTS)) },
                )
            }
            row {
                ListRow(
                    title = stringResource(Res.string.screenshots_old, formatCount(ScreenshotRules.OLD_AFTER_DAYS)),
                    subtitle = toSortText(old.count { it.toSort }),
                    value = formatCount(old.size),
                    icon = Icons.Rounded.History,
                    iconColor = MaterialTheme.palette.orange,
                    onClick = { navigator.open(Page.Source(MediaSource.SCREENSHOTS, ScreenshotRules.OLD_AFTER_DAYS)) },
                )
            }
        }
        if (home != null) {
            GroupedSection {
                row {
                    if (outside.isEmpty()) {
                        ListRow(
                            title = stringResource(Res.string.screenshots_tidy_done, ltr(home.name)),
                            icon = Icons.Rounded.Check,
                            iconColor = MaterialTheme.palette.green,
                        )
                    } else {
                        ListRow(
                            title = stringResource(Res.string.screenshots_tidy_title, ltr(home.name)),
                            subtitle = pluralStringResource(Res.plurals.screenshots_tidy_body, outside.size, formatCount(outside.size)),
                            icon = Icons.Rounded.Screenshot,
                            iconColor = MaterialTheme.palette.blue,
                            onClick = { confirming = true },
                        )
                    }
                }
            }
        }
        GroupedSection {
            row {
                ListRow(
                    title = stringResource(Res.string.org_move_screenshots),
                    subtitle = if (chosenFolder != null) {
                        stringResource(Res.string.org_goes_to, ltr(chosenFolder.absolutePath))
                    } else {
                        stringResource(Res.string.org_move_screenshots_body)
                    },
                    value = if (notInChosen.isNotEmpty()) formatCount(notInChosen.size) else null,
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    iconColor = MaterialTheme.palette.teal,
                    onClick = if (notInChosen.isNotEmpty()) ({ move(notInChosen) }) else null,
                )
            }
        }
    }
    if (confirming && home != null) {
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.screenshots_tidy_confirm_title, outside.size, formatCount(outside.size)),
            text = stringResource(Res.string.screenshots_tidy_confirm_body, ltr(home.name), ltr(home.absolutePath)),
            confirmLabel = stringResource(Res.string.screenshots_tidy_action),
            onConfirm = {
                confirming = false
                services.scope.launch { services.library.sortIntoAlbum(outside, home.absolutePath) }
                messages.show { getPluralString(Res.plurals.grid_moving, outside.size, formatCount(outside.size)) }
            },
            onDismiss = { confirming = false },
        )
    }
}

/** Photos from one app, or one part of WhatsApp. */
@Composable
fun SourcePage(source: MediaSource, olderThanDays: Int?) {
    val files by LocalServices.current.library.fromSource(source, olderThanDays).collectAsState(null)
    val look = looks.getValue(source)
    SortableGridPage(
        title = if (olderThanDays != null) stringResource(Res.string.screenshots_old, formatCount(olderThanDays)) else stringResource(look.name),
        files = files,
        emptyIcon = look.icon,
        emptyTitle = stringResource(Res.string.sources_empty_title),
        emptyBody = stringResource(Res.string.sources_empty_body),
        groupByYear = true,
    )
}

// ---- On this day ----

@Composable
fun OnThisDayPage() {
    val files by LocalServices.current.library.onThisDay().collectAsState(null)
    SortableGridPage(
        title = stringResource(Res.string.page_on_this_day),
        files = files,
        emptyIcon = Icons.Rounded.Today,
        emptyTitle = stringResource(Res.string.on_this_day_empty_title),
        emptyBody = stringResource(Res.string.on_this_day_empty_body),
        hint = files?.let { pluralStringResource(Res.plurals.on_this_day_body, it.size, formatCount(it.size)) },
        groupByYear = true,
    )
}

// ---- Recent ----

private enum class RecentFilter(val label: StringResource, val status: PhotoStatus?) {
    ALL(Res.string.recent_filter_all, null),
    KEPT(Res.string.recent_filter_kept, PhotoStatus.KEPT),
    DELETED(Res.string.recent_filter_deleted, PhotoStatus.TRASHED),
    PRIVATE(Res.string.recent_filter_private, PhotoStatus.VAULTED),
    SKIPPED(Res.string.recent_filter_skipped, PhotoStatus.SKIPPED),
}

/** Decisions from the last 30 days, grouped by day, any of which can be undone. */
@Composable
fun RecentPage() {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val items by services.library.recent().collectAsState(null)
    var filter by remember { mutableStateOf(RecentFilter.ALL) }
    val shown = items?.filter { filter.status == null || it.decision == filter.status }
    val byFile: Map<Long, RecentItem> = shown.orEmpty().associateBy { it.file.id }
    val today = stringResource(Res.string.recent_today)
    val yesterday = stringResource(Res.string.recent_yesterday)
    LibraryGridPage(
        title = stringResource(Res.string.recent_title),
        files = shown?.map { it.file },
        emptyIcon = Icons.Rounded.History,
        emptyTitle = stringResource(Res.string.recent_empty_title),
        emptyBody = stringResource(Res.string.recent_empty_body),
        hint = stringResource(Res.string.recent_hint),
        key = "recent-$filter",
        sectionOf = { file -> byFile[file.id]?.let { dayTitle(it.at, today, yesterday) }.orEmpty() },
        badge = { file -> byFile[file.id]?.let { DecisionBadge(it.decision, Modifier.align(Alignment.BottomStart)) } },
        extraActions = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                RecentFilter.entries.forEach { option ->
                    Capsule(stringResource(option.label), selected = filter == option, onClick = { filter = option })
                }
            }
        },
        selectionActions = { chosen, selection ->
            TintedButton(
                stringResource(Res.string.recent_undo),
                onClick = {
                    val ids = chosen.mapNotNull { byFile[it.id]?.actionId }
                    selection.clear()
                    services.scope.launch { services.library.undoActions(ids) }
                    messages.show { getPluralString(Res.plurals.recent_undone, ids.size, formatCount(ids.size)) }
                },
                icon = Icons.AutoMirrored.Rounded.Undo,
                compact = true,
            )
        },
    )
}

private fun dayTitle(at: Long, today: String, yesterday: String): String {
    val date = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    val now = LocalDate.now()
    return when (date) {
        now -> today
        now.minusDays(1) -> yesterday
        else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.getDefault()))
    }
}

/** A round symbol on a photo saying what was decided. */
@Composable
private fun DecisionBadge(decision: PhotoStatus, modifier: Modifier = Modifier) {
    val p = MaterialTheme.palette
    val (icon, color, label) = when (decision) {
        PhotoStatus.TRASHED -> Triple(Icons.Rounded.Delete, p.red, Res.string.recent_deleted)
        PhotoStatus.VAULTED -> Triple(Icons.Rounded.Lock, p.indigo, Res.string.recent_private)
        PhotoStatus.SKIPPED -> Triple(Icons.Rounded.SkipNext, p.gray, Res.string.recent_skipped)
        else -> Triple(Icons.Rounded.Check, p.green, Res.string.recent_kept)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .padding(6.dp)
            .size(24.dp)
            .background(color, CircleShape),
    ) {
        Icon(icon, contentDescription = stringResource(label), tint = Color.White, modifier = Modifier.size(15.dp))
    }
}

// ---- Stats ----

@Composable
fun StatsPage() {
    val stats by LocalServices.current.library.stats().collectAsState(null)
    val s = stats ?: return LargeTitleScaffold(title = stringResource(Res.string.page_stats)) {}
    ListPage(stringResource(Res.string.page_stats), subtitle = stringResource(Res.string.stats_sorted_percent, formatCount(s.percent))) {
        GroupedCard {
            Column(Modifier.padding(16.dp)) {
                Row {
                    StatNumber(stringResource(Res.string.stats_reviewed), formatCount(s.sorted.toInt()), Modifier.weight(1f))
                    StatNumber(stringResource(Res.string.stats_freed), formatSize(s.freedBytes), Modifier.weight(1f))
                }
                Box(
                    Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(MaterialTheme.palette.separator, RoundedCornerShape(4.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(s.percent / 100f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
                    )
                }
            }
        }
        GroupedSection(header = stringResource(Res.string.stats_section_decisions), footer = stringResource(Res.string.stats_footer)) {
            row { ListRow(stringResource(Res.string.stats_kept), value = formatCount(s.kept), icon = Icons.Rounded.Check, iconColor = MaterialTheme.palette.green) }
            row { ListRow(stringResource(Res.string.stats_in_trash), value = formatCount(s.trashed), icon = Icons.Rounded.Delete, iconColor = MaterialTheme.palette.red) }
            row { ListRow(stringResource(Res.string.stats_deleted), value = formatCount(s.deleted.toInt()), icon = Icons.Rounded.Delete, iconColor = MaterialTheme.palette.gray) }
            row { ListRow(stringResource(Res.string.stats_waiting), value = formatCount(s.waitingForVault), icon = Icons.Rounded.Lock, iconColor = MaterialTheme.palette.indigo) }
            row { ListRow(stringResource(Res.string.stats_in_vault), value = formatCount(s.inVault), icon = Icons.Rounded.Lock, iconColor = MaterialTheme.palette.indigo) }
            row { ListRow(stringResource(Res.string.stats_skipped), value = formatCount(s.skipped), icon = Icons.Rounded.SkipNext, iconColor = MaterialTheme.palette.gray) }
        }
        GroupedSection(header = stringResource(Res.string.stats_section_library)) {
            row { ListRow(stringResource(Res.string.stats_photos), value = formatCount(s.photos), icon = Icons.Rounded.PhotoLibrary, iconColor = MaterialTheme.palette.blue) }
            row { ListRow(stringResource(Res.string.stats_videos), value = formatCount(s.videos), icon = Icons.Rounded.Videocam, iconColor = MaterialTheme.palette.indigo) }
            row { ListRow(stringResource(Res.string.stats_albums), value = formatCount(s.albums), icon = Icons.Rounded.PhotoLibrary, iconColor = MaterialTheme.palette.orange) }
            row { ListRow(stringResource(Res.string.stats_left), value = formatCount(s.toSort), icon = Icons.Rounded.Swipe, iconColor = MaterialTheme.palette.blue) }
        }
        if (s.perYear.isNotEmpty()) {
            val most = s.perYear.maxOf { it.second }.coerceAtLeast(1)
            GroupedSection(header = stringResource(Res.string.stats_section_years)) {
                s.perYear.forEach { (year, count) ->
                    row {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(year.toString(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.width(56.dp))
                            Box(Modifier.weight(1f).height(10.dp)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(count.toFloat() / most)
                                        .fillMaxHeight()
                                        .background(MaterialTheme.palette.blue, RoundedCornerShape(5.dp)),
                                )
                            }
                            Text(
                                formatCount(count),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatNumber(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Footnote(label)
    }
}
