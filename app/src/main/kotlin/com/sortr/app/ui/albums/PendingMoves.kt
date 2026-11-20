package com.sortr.app.ui.albums

import androidx.lifecycle.viewModelScope
import com.sortr.app.media.DeleteRequestFactory
import com.sortr.app.media.WriteRequestFactory
import com.sortr.data.media.MediaLocator
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Photos sorted into an album in GF mode wait here, so one Android confirmation can move them
 * all instead of one per swipe.
 */
@HiltViewModel
class PendingMovesViewModel @Inject constructor(
    library: LibraryRepository,
    private val photos: PhotoRepository,
    writeRequests: WriteRequestFactory,
    deleteRequests: DeleteRequestFactory,
    locator: MediaLocator,
) : MovingViewModel(library, writeRequests, deleteRequests, locator) {

    val count: StateFlow<Int> = photos.observePendingMoveCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Moves every waiting photo to its album. */
    fun moveAll() {
        if (moving.value) return
        viewModelScope.launch {
            photos.clearFinishedMoves()
            val plan = photos.pendingMoves()
            if (plan.isNotEmpty()) startPlan(plan.map { it.photo to it.relativePath })
        }
    }

    // Photos that moved are now in their album; ones still waiting (Deny, or failed) stay marked.
    override fun onFinished() {
        viewModelScope.launch { photos.clearFinishedMoves() }
    }
}
