package com.sortr.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.Library
import com.sortr.desktop.data.Selection
import com.sortr.desktop.data.toSort
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.custom_albums
import com.sortr.desktop.resources.custom_any_album
import com.sortr.desktop.resources.custom_any_month
import com.sortr.desktop.resources.custom_any_year
import com.sortr.desktop.resources.custom_date
import com.sortr.desktop.resources.custom_nothing
import com.sortr.desktop.resources.custom_show_all_albums
import com.sortr.desktop.resources.custom_size
import com.sortr.desktop.resources.custom_size_any
import com.sortr.desktop.resources.custom_size_over
import com.sortr.desktop.resources.custom_start
import com.sortr.desktop.resources.custom_title
import com.sortr.desktop.resources.custom_type
import com.sortr.desktop.resources.custom_type_all
import com.sortr.desktop.resources.custom_type_photos
import com.sortr.desktop.resources.custom_type_videos
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

private enum class MediaKind { ALL, PHOTOS, VIDEOS }

/**
 * A sorting session made to measure, as on the phone: photos, videos or both, one year or month,
 * some albums, files over a size. Only what's still to sort is counted and sorted.
 */
@Composable
fun CustomPage() {
    val navigator = LocalNavigator.current
    val library = LocalServices.current.library
    val files by remember { library.library() }.collectAsState(null)
    var kind by remember { mutableStateOf(MediaKind.ALL) }
    var year by remember { mutableStateOf<Int?>(null) }
    var month by remember { mutableStateOf<Int?>(null) }
    var albums by remember { mutableStateOf(emptySet<String>()) }
    var showAllAlbums by remember { mutableStateOf(false) }
    var minSize by remember { mutableStateOf(0L) }

    val toSort = files.orEmpty().filter { it.toSort }
    val years = toSort.map { Library.yearOf(it.dateTaken) }.distinct().sortedDescending()
    val months = year?.let { y -> toSort.filter { Library.yearOf(it.dateTaken) == y }.map { Library.monthOf(it.dateTaken) }.distinct().sorted() }.orEmpty()
    // Albums with photos to sort, the fullest first.
    val albumCounts = toSort.groupingBy(::albumOf).eachCount().entries.sortedByDescending { it.value }
    val matches = toSort.filter { file ->
        (kind == MediaKind.ALL || file.isVideo == (kind == MediaKind.VIDEOS)) &&
            (year == null || Library.yearOf(file.dateTaken) == year) &&
            (month == null || Library.monthOf(file.dateTaken) == month) &&
            (albums.isEmpty() || albumOf(file) in albums) &&
            file.size >= minSize
    }
    val title = stringResource(Res.string.custom_title)

    LargeTitleScaffold(title = title, onBack = navigator::back) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
        ) {
            Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Section(stringResource(Res.string.custom_type)) {
                    SegmentedControl(
                        options = MediaKind.entries,
                        selected = kind,
                        label = {
                            stringResource(
                                when (it) {
                                    MediaKind.ALL -> Res.string.custom_type_all
                                    MediaKind.PHOTOS -> Res.string.custom_type_photos
                                    MediaKind.VIDEOS -> Res.string.custom_type_videos
                                },
                            )
                        },
                        onSelect = { kind = it },
                    )
                }

                Section(stringResource(Res.string.custom_date)) {
                    Chips {
                        Capsule(stringResource(Res.string.custom_any_year), year == null, {
                            year = null
                            month = null
                        })
                        years.forEach { y ->
                            Capsule(y.toString(), year == y, {
                                year = y
                                month = null
                            })
                        }
                    }
                    if (year != null) {
                        Chips(Modifier.padding(top = 8.dp)) {
                            Capsule(stringResource(Res.string.custom_any_month), month == null, { month = null })
                            months.forEach { m ->
                                Capsule(Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()), month == m, { month = m })
                            }
                        }
                    }
                }

                Section(stringResource(Res.string.custom_albums)) {
                    GroupedSection(separatorIndent = 16.dp) {
                        row { CheckRow(stringResource(Res.string.custom_any_album), albums.isEmpty(), { albums = emptySet() }) }
                        val shown = if (showAllAlbums) albumCounts else albumCounts.take(ALBUMS_SHOWN)
                        shown.forEach { (path, count) ->
                            row {
                                CheckRow(
                                    title = ltr(File(path).name.ifEmpty { path }),
                                    subtitle = "${ltr(path)} · ${formatCount(count)}",
                                    checked = path in albums,
                                    onClick = { albums = if (path in albums) albums - path else albums + path },
                                )
                            }
                        }
                        if (!showAllAlbums && albumCounts.size > ALBUMS_SHOWN) {
                            row {
                                ListRow(
                                    stringResource(Res.string.custom_show_all_albums),
                                    titleColor = MaterialTheme.colorScheme.primary,
                                    showChevron = false,
                                    onClick = { showAllAlbums = true },
                                )
                            }
                        }
                    }
                }

                Section(stringResource(Res.string.custom_size)) {
                    Chips {
                        Capsule(stringResource(Res.string.custom_size_any), minSize == 0L, { minSize = 0L })
                        SIZE_STEPS.forEach { bytes ->
                            Capsule(stringResource(Res.string.custom_size_over, formatSize(bytes)), minSize == bytes, { minSize = bytes })
                        }
                    }
                }

                PillButton(
                    text = if (matches.isEmpty()) {
                        stringResource(Res.string.custom_nothing)
                    } else {
                        stringResource(Res.string.custom_start, formatCount(matches.size))
                    },
                    onClick = { navigator.open(Page.Sort(Selection.Files(matches.map { it.id }), SortKind.CHOSEN, title)) },
                    enabled = matches.isNotEmpty(),
                    icon = Icons.Rounded.Swipe,
                    modifier = Modifier.widthIn(max = 360.dp).padding(top = 8.dp),
                )
            }
        }
    }
}

private fun albumOf(file: FileEntity): String = File(file.root, file.folder).absolutePath

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Footnote(title.uppercase(), Modifier.padding(start = 16.dp, bottom = 6.dp, top = 8.dp))
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

private const val ALBUMS_SHOWN = 8

/** Round sizes, as on the phone. */
private val SIZE_STEPS = listOf(5_000_000L, 20_000_000L, 100_000_000L)
