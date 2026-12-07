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
import com.sortr.data.media.MediaLocator
import com.sortr.domain.model.Photo
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class FilterViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    library: LibraryRepository,
    photoRepository: PhotoRepository,
    writeRequests: WriteRequestFactory,
    deleteRequests: DeleteRequestFactory,
    locator: MediaLocator,
) : BrowseViewModel(library, photoRepository, writeRequests, deleteRequests, locator) {

    val filter: SessionFilter = SessionFilter.fromKey(savedStateHandle.toRoute<FilterRoute>().filterKey)

    /** Year headings only make sense when the photos come newest first. */
    val byYear: Boolean = library.isDateOrdered(filter)

    /** Null while loading. */
    val photos: StateFlow<List<Photo>?> = library.observeFilterPhotos(filter)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** What a tile or row on Home and elsewhere opens: its photos first, then Sort when you're ready. */
@Composable
fun FilterScreen(
    onBack: () -> Unit,
    onStartSession: (filterKey: String) -> Unit,
    viewModel: FilterViewModel = hiltViewModel(),
) {
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    PhotoBrowser(
        title = sessionTitle(viewModel.filter),
        photos = photos,
        viewModel = viewModel,
        onBack = onBack,
        onSort = { onStartSession(viewModel.filter.key) },
        emptyIcon = Icons.Rounded.PhotoLibrary,
        emptyTitle = stringResource(R.string.browse_empty_title),
        emptyBody = stringResource(R.string.browse_empty_body),
        byYear = viewModel.byYear,
    )
}
