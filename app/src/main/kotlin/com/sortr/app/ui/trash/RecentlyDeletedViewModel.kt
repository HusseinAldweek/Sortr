package com.sortr.app.ui.trash

import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.media.DeleteRequestFactory
import com.sortr.domain.model.Photo
import com.sortr.domain.repository.GallerySync
import com.sortr.domain.repository.PhoneTrash
import com.sortr.domain.repository.PhoneTrashItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RecentlyDeletedUiState(
    /** Null until loaded, or when Android's Trash can't be read. */
    val items: List<PhoneTrashItem>? = null,
    val failed: Boolean = false,
    val selected: Set<Long> = emptySet(),
    val busy: Boolean = false,
) {
    val totalBytes: Long get() = items.orEmpty().sumOf { it.photo.sizeBytes }
}

sealed interface RecentlyDeletedEvent {
    data class Confirm(val request: IntentSender) : RecentlyDeletedEvent
    data class Restored(val count: Int) : RecentlyDeletedEvent
    data class Deleted(val bytes: Long) : RecentlyDeletedEvent
    data object Cancelled : RecentlyDeletedEvent
    data object Failed : RecentlyDeletedEvent
}

/** The phone's own Trash: what's in it, and taking photos back out or deleting them for good. */
@HiltViewModel
class RecentlyDeletedViewModel @Inject constructor(
    private val phoneTrash: PhoneTrash,
    private val gallerySync: GallerySync,
    private val requests: DeleteRequestFactory,
) : ViewModel() {

    private val _state = MutableStateFlow(RecentlyDeletedUiState())
    val state: StateFlow<RecentlyDeletedUiState> = _state.asStateFlow()

    private val _events = Channel<RecentlyDeletedEvent>(Channel.BUFFERED)
    val events: Flow<RecentlyDeletedEvent> = _events.receiveAsFlow()

    private enum class Pending { RESTORE, DELETE }

    private var pending: Pending? = null
    private var pendingPhotos: List<Photo> = emptyList()

    init {
        refresh()
        // Photos trashed or restored in other apps show up here too.
        viewModelScope.launch { gallerySync.mediaChanges().collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch {
            val items = try {
                phoneTrash.items()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ProblemLog.warn(TAG, "Couldn't read the phone's Trash", e)
                null
            }
            _state.update { old ->
                val ids = items.orEmpty().mapTo(HashSet()) { it.photo.id }
                old.copy(items = items ?: old.items.orEmpty(), failed = items == null, selected = old.selected intersect ids)
            }
        }
    }

    fun toggleSelection(id: Long) = _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun setSelection(ids: Set<Long>) = _state.update { it.copy(selected = ids) }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    fun restoreSelected() = ask(Pending.RESTORE, chosen())

    fun restoreAll() = ask(Pending.RESTORE, all())

    fun deleteSelected() = ask(Pending.DELETE, chosen())

    fun deleteAll() = ask(Pending.DELETE, all())

    private fun all() = state.value.items.orEmpty().map { it.photo }

    private fun chosen() = all().filter { it.id in state.value.selected }

    private fun ask(kind: Pending, photos: List<Photo>) {
        if (photos.isEmpty() || state.value.busy) return
        val request = try {
            if (kind == Pending.RESTORE) requests.untrash(photos) else requests.create(photos)
        } catch (e: Exception) {
            ProblemLog.warn(TAG, "Couldn't ask Android ($kind)", e)
            null
        }
        if (request == null) {
            viewModelScope.launch { _events.send(RecentlyDeletedEvent.Failed) }
            return
        }
        pending = kind
        pendingPhotos = photos
        _state.update { it.copy(busy = true) }
        viewModelScope.launch { _events.send(RecentlyDeletedEvent.Confirm(request)) }
    }

    /** Android's answer to the restore or delete dialog. */
    fun onResult(accepted: Boolean) {
        val kind = pending
        val photos = pendingPhotos
        pending = null
        pendingPhotos = emptyList()
        viewModelScope.launch {
            when {
                kind == null -> Unit
                !accepted -> _events.send(RecentlyDeletedEvent.Cancelled)
                kind == Pending.RESTORE -> {
                    // They come back into their albums; the user chose to keep them.
                    gallerySync.expectReturning(photos.map { it.id })
                    _events.send(RecentlyDeletedEvent.Restored(photos.size))
                }
                else -> _events.send(RecentlyDeletedEvent.Deleted(photos.sumOf { it.sizeBytes }))
            }
            _state.update { it.copy(busy = false, selected = if (accepted) emptySet() else it.selected) }
            refresh()
        }
    }

    private companion object {
        const val TAG = "RecentlyDeleted"
    }
}
