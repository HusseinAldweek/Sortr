package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.Counts
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.app_name
import com.sortr.desktop.resources.page_albums
import com.sortr.desktop.resources.page_all_photos
import com.sortr.desktop.resources.page_blurry
import com.sortr.desktop.resources.page_dates
import com.sortr.desktop.resources.page_exact
import com.sortr.desktop.resources.page_favorites
import com.sortr.desktop.resources.page_home
import com.sortr.desktop.resources.page_large
import com.sortr.desktop.resources.page_plain
import com.sortr.desktop.resources.page_people
import com.sortr.desktop.resources.page_private
import com.sortr.desktop.resources.page_recent
import com.sortr.desktop.resources.page_settings
import com.sortr.desktop.resources.page_similar
import com.sortr.desktop.resources.page_sources
import com.sortr.desktop.resources.page_stats
import com.sortr.desktop.resources.page_trash
import com.sortr.desktop.resources.page_videos
import com.sortr.desktop.resources.sidebar_clean_up
import com.sortr.desktop.resources.sidebar_sorted
import org.jetbrains.compose.resources.stringResource
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import com.sortr.desktop.resources.page_organize

/** The whole window: the sidebar on the leading side, the open page next to it. */
@Composable
fun SortrRoot(services: Services, navigator: Navigator, keys: KeyRouter) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messages = remember(snackbar, scope) { Messages(snackbar, scope) }
    val viewer = remember { ViewerState() }
    CompositionLocalProvider(
        LocalServices provides services,
        LocalNavigator provides navigator,
        LocalKeys provides keys,
        LocalMessages provides messages,
        LocalViewer provides viewer,
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(Modifier.fillMaxSize()) {
                Sidebar(navigator)
                VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.palette.separator)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (val page = navigator.current) {
                        Page.Home -> HomePage()
                        Page.AllPhotos -> AllPhotosPage()
                        Page.Albums -> AlbumsPage()
                        is Page.AlbumPage -> AlbumPage(page.album)
                        Page.Favorites -> FavoritesPage()
                        Page.People -> PeoplePage()
                        is Page.Person -> PersonPage(page.id)
                        Page.UnsortedFaces -> UnsortedFacesPage()
                        Page.Similar -> GroupsPage(exact = false)
                        Page.Exact -> GroupsPage(exact = true)
                        Page.Blurry -> BlurryPage()
                        Page.Videos -> VideosPage()
                        Page.Plain -> PlainPage()
                        Page.Large -> LargePage()
                        Page.Trash -> TrashPage()
                        Page.Private -> PrivatePage()
                        Page.Settings -> SettingsPage()
                        Page.Dates -> DatesPage()
                        is Page.Year -> YearPage(page.year)
                        is Page.Taken -> TakenPage(page.year, page.month)
                        Page.Apps -> AppsPage()
                        Page.WhatsApp -> WhatsAppPage()
                        Page.Screenshots -> ScreenshotsPage()
                        is Page.Source -> SourcePage(page.source, page.olderThanDays)
                        Page.OnThisDay -> OnThisDayPage()
                        Page.Recent -> RecentPage()
                        Page.Stats -> StatsPage()
                        Page.Custom -> CustomPage()
                        Page.Organize -> OrganizePage()
                        Page.NotCamera -> NotCameraPage()
                        Page.NoFaces -> NoFacesPage()
                        is Page.Sort -> SortPage(page)
                    }
                }
            }
            if (viewer.isOpen) Viewer(viewer)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
        }
    }
}

/** The list of pages, like the sidebar of Apple's Photos app. */
@Composable
private fun Sidebar(navigator: Navigator) {
    val services = LocalServices.current
    val counts by services.library.counts.collectAsState(Counts(0, 0, 0, 0))
    // Private counts what's in the vault and what's waiting to go in, as its page shows.
    val inVault by remember { services.vault.count() }.collectAsState(0)
    val current = navigator.stack.first()
    val p = MaterialTheme.palette
    Column(
        Modifier
            .width(232.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 16.dp),
    ) {
        Text(
            stringResource(Res.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 10.dp, bottom = 12.dp),
        )
        SidebarItem(Icons.Rounded.Home, p.blue, stringResource(Res.string.page_home), current == Page.Home, counts.toSort) { navigator.go(Page.Home) }
        SidebarItem(Icons.Rounded.PhotoLibrary, p.blue, stringResource(Res.string.page_all_photos), current == Page.AllPhotos) { navigator.go(Page.AllPhotos) }
        SidebarItem(Icons.Rounded.Folder, p.blue, stringResource(Res.string.page_albums), current == Page.Albums) { navigator.go(Page.Albums) }
        SidebarItem(Icons.Rounded.Favorite, p.pink, stringResource(Res.string.page_favorites), current == Page.Favorites) { navigator.go(Page.Favorites) }
        SidebarItem(Icons.Rounded.People, p.teal, stringResource(Res.string.page_people), current == Page.People) { navigator.go(Page.People) }
        SidebarItem(Icons.Rounded.CalendarMonth, p.red, stringResource(Res.string.page_dates), current == Page.Dates) { navigator.go(Page.Dates) }
        SidebarItem(Icons.Rounded.Apps, p.green, stringResource(Res.string.page_sources), current == Page.Apps) { navigator.go(Page.Apps) }
        SidebarItem(Icons.AutoMirrored.Rounded.DriveFileMove, p.teal, stringResource(Res.string.page_organize), current == Page.Organize) { navigator.go(Page.Organize) }

        SidebarHeader(stringResource(Res.string.sidebar_clean_up))
        SidebarItem(Icons.Rounded.AutoAwesome, p.purple, stringResource(Res.string.page_similar), current == Page.Similar) { navigator.go(Page.Similar) }
        SidebarItem(Icons.Rounded.ContentCopy, p.orange, stringResource(Res.string.page_exact), current == Page.Exact) { navigator.go(Page.Exact) }
        SidebarItem(Icons.Rounded.BlurOn, p.teal, stringResource(Res.string.page_blurry), current == Page.Blurry) { navigator.go(Page.Blurry) }
        SidebarItem(Icons.Rounded.CropSquare, p.blue, stringResource(Res.string.page_plain), current == Page.Plain) { navigator.go(Page.Plain) }
        SidebarItem(Icons.Rounded.Videocam, p.indigo, stringResource(Res.string.page_videos), current == Page.Videos) { navigator.go(Page.Videos) }
        SidebarItem(Icons.Rounded.SdStorage, p.orange, stringResource(Res.string.page_large), current == Page.Large) { navigator.go(Page.Large) }

        SidebarHeader(stringResource(Res.string.sidebar_sorted))
        SidebarItem(Icons.Rounded.Delete, p.red, stringResource(Res.string.page_trash), current == Page.Trash, counts.trashed) { navigator.go(Page.Trash) }
        SidebarItem(Icons.Rounded.Lock, p.indigo, stringResource(Res.string.page_private), current == Page.Private, counts.private + inVault) { navigator.go(Page.Private) }
        SidebarItem(Icons.Rounded.History, p.blue, stringResource(Res.string.page_recent), current == Page.Recent) { navigator.go(Page.Recent) }
        SidebarItem(Icons.Rounded.BarChart, p.gray, stringResource(Res.string.page_stats), current == Page.Stats) { navigator.go(Page.Stats) }

        Spacer(Modifier.height(16.dp))
        SidebarItem(Icons.Rounded.Settings, p.gray, stringResource(Res.string.page_settings), current == Page.Settings) { navigator.go(Page.Settings) }
    }
}

@Composable
private fun SidebarHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun SidebarItem(icon: ImageVector, color: Color, label: String, selected: Boolean, count: Int = 0, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.palette.fill else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        IconBadge(icon, color, size = 24.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (count > 0) {
            Text(formatCount(count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
