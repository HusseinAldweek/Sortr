package com.sortr.app.ui.albums

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.sortr.app.R
import com.sortr.app.media.DeleteRequestFactory
import com.sortr.app.media.WriteRequestFactory
import com.sortr.app.ui.library.sessionTitle
import com.sortr.app.ui.navigation.FilterRoute
import com.sortr.app.ui.smart.labelRes
import com.sortr.data.media.MediaLocator
import com.sortr.domain.model.Photo
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FilterViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val library: LibraryRepository,
    photoRepository: PhotoRepository,
    writeRequests: WriteRequestFactory,
    deleteRequests: DeleteRequestFactory,
    locator: MediaLocator,
) : BrowseViewModel(library, photoRepository, writeRequests, deleteRequests, locator) {

    val filter: SessionFilter = SessionFilter.fromKey(savedStateHandle.toRoute<FilterRoute>().filterKey)

    /** Year headings only make sense when the photos come newest first. */
    val byYear: Boolean = library.isDateOrdered(filter)

    /** [filter] with "More like this" photos worked out, once the page has opened. */
    private var resolved: SessionFilter = filter

    /** The session the Sort button starts. */
    val sessionKey: String get() = resolved.key

    /** Null while loading. */
    val photos: StateFlow<List<Photo>?> = flow {
        if (filter is SessionFilter.MoreLikeThis && filter.ids.isEmpty()) resolved = library.moreLikeThis(filter.photoId)
        emitAll(library.observeFilterPhotos(resolved))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _categoryFollowers = Channel<Int>(Channel.BUFFERED)
    override val categoryFollowers: Flow<Int> = _categoryFollowers.receiveAsFlow()

    /** Category pages: takes [photos] out of the category, and similar photos with them. */
    fun removeFromCategory(photos: List<Photo>) {
        val category = (filter as? SessionFilter.Category)?.category ?: return
        viewModelScope.launch { _categoryFollowers.send(library.removeFromCategory(photos, category)) }
    }
}

/** What a tile or row on Home and elsewhere opens: its photos first, then Sort when you're ready. */
@Composable
fun FilterScreen(
    onBack: () -> Unit,
    onStartSession: (filterKey: String) -> Unit,
    onOpenFilter: (filterKey: String) -> Unit,
    viewModel: FilterViewModel = hiltViewModel(),
) {
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val filter = viewModel.filter
    PhotoBrowser(
        title = sessionTitle(filter),
        photos = photos,
        viewModel = viewModel,
        onBack = onBack,
        onSort = { onStartSession(viewModel.sessionKey) },
        emptyIcon = Icons.Rounded.PhotoLibrary,
        emptyTitle = stringResource(R.string.browse_empty_title),
        emptyBody = stringResource(if (filter is SessionFilter.MoreLikeThis) R.string.more_like_this_empty_body else R.string.browse_empty_body),
        byYear = viewModel.byYear,
        onMoreLikeThis = { photo -> onOpenFilter(SessionFilter.MoreLikeThis(photo.id).key) },
        removeLabel = (filter as? SessionFilter.Category)?.let { stringResource(R.string.category_remove, stringResource(it.category.labelRes)) },
        onRemove = viewModel::removeFromCategory,
    )
}
