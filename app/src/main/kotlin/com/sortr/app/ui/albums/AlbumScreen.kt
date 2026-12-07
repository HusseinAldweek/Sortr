package com.sortr.app.ui.albums

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.sortr.app.R
import com.sortr.app.media.DeleteRequestFactory
import com.sortr.app.media.WriteRequestFactory
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.common.formatYear
import com.sortr.app.ui.common.yearOf
import com.sortr.app.ui.navigation.AlbumRoute
import com.sortr.data.media.MediaLocator
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.Photo
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AlbumViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val library: LibraryRepository,
    photoRepository: PhotoRepository,
    writeRequests: WriteRequestFactory,
    deleteRequests: DeleteRequestFactory,
    locator: MediaLocator,
) : BrowseViewModel(library, photoRepository, writeRequests, deleteRequests, locator) {

    private val path = MutableStateFlow(savedStateHandle.toRoute<AlbumRoute>().relativePath)
    val relativePath: StateFlow<String> = path.asStateFlow()

    /** Null while loading. Newest first. */
    val photos: StateFlow<List<Photo>?> = path.flatMapLatest { library.observeAlbumPhotos(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var renameTarget: String? = null

    override fun move(photos: List<Photo>, target: String) {
        renameTarget = null
        super.move(photos, target)
    }

    /** Moves everything into a folder called [name]; the screen then follows the album there. */
    fun rename(name: String) {
        val target = AlbumPaths.renamed(path.value, name)
        if (target == path.value) return
        viewModelScope.launch {
            renameTarget = target
            startMove(library.observeAlbumPhotos(path.value).first(), target)
        }
    }

    /** Splits the album into one album per year: "Camera 2023", "Camera 2024", ... */
    fun organizeByYear() {
        val name = AlbumPaths.cleanName(AlbumPaths.displayName(path.value)) ?: return
        viewModelScope.launch {
            renameTarget = null
            val photos = library.observeAlbumPhotos(path.value).first()
            startPlan(photos.map { it to yearAlbum(name, yearOf(it.dateTaken)) })
        }
    }

    override fun onMoved(target: String) {
        if (target == renameTarget) path.value = target
        renameTarget = null
    }

    companion object {
        fun yearAlbum(name: String, year: Int): String = AlbumPaths.newAlbum("$name $year")
    }
}

@Composable
fun AlbumScreen(
    onBack: () -> Unit,
    onStartSession: (filterKey: String) -> Unit,
    onOpenFilter: (filterKey: String) -> Unit,
    viewModel: AlbumViewModel = hiltViewModel(),
) {
    val relativePath by viewModel.relativePath.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val moving by viewModel.moving.collectAsStateWithLifecycle()
    var renaming by rememberSaveable { mutableStateOf(false) }
    var organizing by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val albumName = AlbumPaths.displayName(relativePath)
    // Newest year first, as the photos are already sorted.
    val years = remember(photos) { photos.orEmpty().map { yearOf(it.dateTaken) }.distinct() }

    PhotoBrowser(
        title = albumName,
        photos = photos,
        viewModel = viewModel,
        onBack = onBack,
        onSort = { onStartSession(SessionFilter.Album(relativePath).key) },
        emptyIcon = Icons.Rounded.Collections,
        emptyTitle = stringResource(R.string.album_empty_title),
        emptyBody = stringResource(R.string.album_empty_body),
        sortLabel = stringResource(R.string.album_sort_this),
        currentAlbum = relativePath,
        onMoreLikeThis = { photo -> onOpenFilter(SessionFilter.MoreLikeThis(photo.id).key) },
        menu = {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.action_more), tint = MaterialTheme.colorScheme.primary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.album_organize_by_year)) },
                        enabled = !moving && years.size > 1,
                        onClick = {
                            menu = false
                            organizing = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        enabled = !moving,
                        onClick = {
                            menu = false
                            renaming = true
                        },
                    )
                }
            }
        },
    )

    if (renaming) {
        AlbumNameDialog(
            title = stringResource(R.string.album_rename_title),
            body = stringResource(R.string.album_rename_body),
            initial = albumName,
            confirmLabel = stringResource(R.string.action_rename),
            onConfirm = { name ->
                renaming = false
                viewModel.rename(name)
            },
            onDismiss = { renaming = false },
        )
    }
    if (organizing) {
        val newest = years.firstOrNull()
        val oldest = years.lastOrNull()
        AlertDialog(
            onDismissRequest = { organizing = false },
            title = { Text(stringResource(R.string.album_organize_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.album_organize_body,
                        formatCount(years.size),
                        "$albumName ${oldest?.let(::formatYear).orEmpty()}",
                        "$albumName ${newest?.let(::formatYear).orEmpty()}",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        organizing = false
                        viewModel.organizeByYear()
                    },
                ) { Text(stringResource(R.string.album_organize_action)) }
            },
            dismissButton = {
                TextButton(onClick = { organizing = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
