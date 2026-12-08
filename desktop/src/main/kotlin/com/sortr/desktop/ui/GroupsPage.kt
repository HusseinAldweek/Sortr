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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.PhotoGroup
import com.sortr.desktop.data.Selection
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.exact_empty_body
import com.sortr.desktop.resources.exact_empty_title
import com.sortr.desktop.resources.exact_hint
import com.sortr.desktop.resources.grid_sort_these
import com.sortr.desktop.resources.grid_trashed
import com.sortr.desktop.resources.groups_best
import com.sortr.desktop.resources.groups_count
import com.sortr.desktop.resources.groups_keep_all
import com.sortr.desktop.resources.groups_keep_best
import com.sortr.desktop.resources.page_exact
import com.sortr.desktop.resources.page_similar
import com.sortr.desktop.resources.similar_empty_body
import com.sortr.desktop.resources.similar_empty_title
import com.sortr.desktop.resources.similar_hint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File

/**
 * Similar photos ([exact] false) or exact duplicates ([exact] true), in groups with the photo
 * Sortr would keep marked by a star. Keep best puts the others in Sortr's Trash.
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
    val list = groups.orEmpty()

    LargeTitleScaffold(
        title = stringResource(if (exact) Res.string.page_exact else Res.string.page_similar),
        subtitle = groups?.let { pluralStringResource(Res.plurals.groups_count, it.size, formatCount(it.size)) },
    ) {
        when {
            groups == null -> Unit
            list.isEmpty() -> EmptyState(
                icon = if (exact) Icons.Rounded.ContentCopy else Icons.Rounded.AutoAwesome,
                title = stringResource(if (exact) Res.string.exact_empty_title else Res.string.similar_empty_title),
                body = stringResource(if (exact) Res.string.exact_empty_body else Res.string.similar_empty_body),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { Footnote(stringResource(if (exact) Res.string.exact_hint else Res.string.similar_hint)) }
                items(list, key = { group -> group.files.joinToString(",") { it.id.toString() } }) { group ->
                    GroupedCard {
                        Column(Modifier.padding(14.dp)) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(group.files, key = { _, file -> file.id }) { index, file ->
                                    val best = file.id == group.bestId
                                    Box(
                                        Modifier
                                            .size(150.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .then(if (best) Modifier.border(3.dp, SwipeColors.Keep, RoundedCornerShape(8.dp)) else Modifier)
                                            .clickable { viewer.open(group.files, index) },
                                    ) {
                                        Thumbnail(file, Modifier.fillMaxSize())
                                        if (best) {
                                            Icon(
                                                Icons.Rounded.Star,
                                                contentDescription = stringResource(Res.string.groups_best),
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(SwipeColors.Keep)
                                                    .padding(3.dp)
                                                    .size(14.dp),
                                            )
                                        }
                                        Text(
                                            formatSize(file.size),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.size(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TintedButton(
                                    stringResource(Res.string.groups_keep_best),
                                    onClick = {
                                        services.scope.launch { library.keepBest(group) }
                                        val others = group.files.size - 1
                                        messages.show { getPluralString(Res.plurals.grid_trashed, others, formatCount(others)) }
                                    },
                                    icon = Icons.Rounded.Star,
                                    color = SwipeColors.Keep,
                                    compact = true,
                                )
                                TintedButton(
                                    stringResource(Res.string.groups_keep_all),
                                    onClick = { services.scope.launch { library.keepAll(group) } },
                                    color = MaterialTheme.palette.gray,
                                    compact = true,
                                )
                                TintedButton(
                                    stringResource(Res.string.grid_sort_these),
                                    onClick = { navigator.open(Page.Sort(Selection.Files(group.files.map { it.id }), SortKind.CHOSEN)) },
                                    icon = Icons.Rounded.Swipe,
                                    compact = true,
                                )
                                Spacer(Modifier.width(8.dp))
                                Footnote(ltr(group.files.first().let { File(it.root, it.folder).path }))
                            }
                        }
                    }
                }
            }
        }
    }
}
