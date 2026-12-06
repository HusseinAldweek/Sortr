package com.sortr.app.ui.swipe

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.ui.navigation.SwipeRoute
import com.sortr.domain.model.Album
import com.sortr.domain.model.Photo
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.GallerySync
import com.sortr.domain.repository.LibraryRepository
import com.sortr.domain.repository.PeopleRepository
import com.sortr.domain.repository.PhotoRepository
import com.sortr.domain.repository.VaultAuth
import com.sortr.domain.repository.VaultRepository
import com.sortr.domain.session.SwipeDeck
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/** Tally of this session's decisions, for the summary at the end. */
data class SessionCounts(
    val kept: Int = 0,
    val trashed: Int = 0,
    val skipped: Int = 0,
    val vaulted: Int = 0,
    /** GF mode: sorted into My GF. */
    val gf: Int = 0,
    /** GF mode: sorted into another album. */
    val elsewhere: Int = 0,
) {
    fun adjust(choice: SwipeChoice, delta: Int) = when (choice) {
        SwipeChoice.KEEP, SwipeChoice.GENERAL -> copy(kept = kept + delta)
        SwipeChoice.DELETE -> copy(trashed = trashed + delta)
        SwipeChoice.SKIP -> copy(skipped = skipped + delta)
        SwipeChoice.PRIVATE -> copy(vaulted = vaulted + delta)
        SwipeChoice.GF -> copy(gf = gf + delta)
        SwipeChoice.WHERE_TO -> copy(elsewhere = elsewhere + delta)
    }
}

sealed interface SwipeUiState {
    data object Loading : SwipeUiState

    data class Ready(
        val current: Photo?,
        val upcoming: List<Photo>,
        val position: Int,
        val total: Int,
        val canUndo: Boolean,
        val counts: SessionCounts,
        /** Bumped on every update, so a card whose save failed snaps back into place. */
        val revision: Int,
    ) : SwipeUiState
}

enum class SwipeMessage { SAVE_FAILED, VAULT_FAILED, UNDO_BLOCKED }

@HiltViewModel
class SwipeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val photos: PhotoRepository,
    private val vault: VaultRepository,
    private val gallerySync: GallerySync,
    vaultAuth: VaultAuth,
    people: PeopleRepository,
    library: LibraryRepository,
    private val settings: AppSettings,
) : ViewModel() {

    val filter: SessionFilter = SessionFilter.fromKey(savedStateHandle.toRoute<SwipeRoute>().filterKey)

    /** GF mode was switched on in Settings, so sessions show its switch. */
    val gfAvailable: StateFlow<Boolean> = settings.gfModeEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** What each swipe direction does right now. */
    val mode: StateFlow<SwipeMode> = combine(settings.gfModeEnabled, settings.gfModeActive) { enabled, active ->
        if (enabled && active) SwipeMode.GF else SwipeMode.NORMAL
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SwipeMode.NORMAL)

    /** Albums for GF mode's "Where to…". */
    val albums: StateFlow<List<Album>> = library.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleMode() {
        viewModelScope.launch { settings.setGfModeActive(mode.value != SwipeMode.GF) }
    }

    /** Rapid mode: no card animation, the next photo appears at once. */
    val rapid: StateFlow<Boolean> = settings.rapidMode.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleRapid() {
        viewModelScope.launch { settings.setRapidMode(!rapid.value) }
    }

    /** Swiping up needs a vault PIN first. */
    val vaultReady: StateFlow<Boolean> =
        vaultAuth.isSetUp.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The person's name, for a person session. */
    val personName: StateFlow<String?> = when (val f = filter) {
        is SessionFilter.Person -> people.observePerson(f.personId).map { it?.name }
        else -> flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Decisions and undos are applied one at a time, in the order the user made them.
    private val mutex = Mutex()
    private var deck: SwipeDeck? = null

    /** The choice behind each decision the deck can still undo, newest last. */
    private val choices = ArrayDeque<SwipeChoice>()
    private var counts = SessionCounts()
    private var revision = 0

    private val _state = MutableStateFlow<SwipeUiState>(SwipeUiState.Loading)
    val state: StateFlow<SwipeUiState> = _state.asStateFlow()

    private val _messages = Channel<SwipeMessage>(Channel.BUFFERED)
    val messages: Flow<SwipeMessage> = _messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            // Ids are cheap even for a whole library; full details come in parts, so the
            // first card shows at once and the rest fills in behind it.
            val ids = photos.loadSessionIds(filter)
            mutex.withLock {
                deck = SwipeDeck(photos.photosByIds(ids.take(FIRST_PART)), expectedTotal = ids.size)
                publish()
            }
            val rest = ids.drop(FIRST_PART).chunked(LATER_PART)
            rest.forEachIndexed { index, part ->
                val loaded = photos.photosByIds(part)
                mutex.withLock {
                    deck?.extend(loaded, last = index == rest.lastIndex)
                    // Same revision: a card being dragged right now must not snap back.
                    publish(newRevision = false)
                }
            }
            if (rest.isEmpty()) mutex.withLock { deck?.extend(emptyList(), last = true) }
        }
        viewModelScope.launch {
            vault.encryptionFailures.collect { _messages.send(SwipeMessage.VAULT_FAILED) }
        }
    }

    /** Swiping up needs a vault, and only photos can go in it. */
    fun canCommit(photo: Photo, choice: SwipeChoice): Boolean =
        choice.action != SwipeAction.PRIVATE || (vaultReady.value && !photo.isVideo)

    /** [target] is the album picked for "Where to…". */
    fun onSwipe(swiped: Photo, choice: SwipeChoice, target: String? = null) {
        if (!canCommit(swiped, choice)) return
        val moveTo = when (choice) {
            SwipeChoice.GF -> GF_ALBUM
            SwipeChoice.WHERE_TO -> target ?: return
            else -> null
        }
        viewModelScope.launch {
            mutex.withLock {
                val deck = deck ?: return@withLock
                // Ignore stale commits, e.g. a card that finished flying out after an undo.
                val photo = deck.current?.takeIf { it.id == swiped.id } ?: return@withLock
                runSaving {
                    deck.commit(photos.applyDecision(photo, choice.action, moveTo))
                    choices.addLast(choice)
                    if (choices.size > SwipeDeck.DEFAULT_UNDO_CAPACITY) choices.removeFirst()
                    counts = counts.adjust(choice, +1)
                    if (choice.action == SwipeAction.PRIVATE) vault.enqueue(photo)
                }
                publish()
            }
        }
    }

    fun onUndo() {
        viewModelScope.launch {
            mutex.withLock {
                val deck = deck ?: return@withLock
                val decision = deck.lastDecision ?: return@withLock
                val photoId = decision.photo.id
                if (decision.action == SwipeAction.PRIVATE && gallerySync.existingIds(listOf(photoId)).isEmpty()) {
                    // The original already left the gallery; the photo now lives only in the vault.
                    deck.clearHistory()
                    choices.clear()
                    _messages.send(SwipeMessage.UNDO_BLOCKED)
                    publish()
                    return@withLock
                }
                runSaving {
                    photos.undoDecision(decision)
                    deck.undoLast()
                    val choice = choices.removeLastOrNull() ?: SwipeChoice.entries.first { it.action == decision.action }
                    counts = counts.adjust(choice, -1)
                    // After the status is restored, so a queued encryption skips the photo.
                    if (decision.action == SwipeAction.PRIVATE) vault.cancel(photoId)
                }
                publish()
            }
        }
    }

    /** Vaulted originals were deleted, so those decisions can no longer be undone. */
    fun onOriginalsRemoved() {
        viewModelScope.launch {
            mutex.withLock {
                deck?.clearHistory()
                choices.clear()
                publish()
            }
        }
    }

    private suspend fun runSaving(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProblemLog.warn(TAG, "Saving a decision failed", e)
            _messages.send(SwipeMessage.SAVE_FAILED)
        }
    }

    private fun publish(newRevision: Boolean = true) {
        val deck = deck ?: return
        // Swiped past what's loaded so far (only possible on a very slow phone): wait for more.
        if (deck.current == null && deck.isLoading) {
            _state.value = SwipeUiState.Loading
            return
        }
        if (newRevision || _state.value !is SwipeUiState.Ready) revision++
        _state.value = SwipeUiState.Ready(
            current = deck.current,
            upcoming = deck.upcoming(PRELOAD_COUNT),
            position = deck.position,
            total = deck.total,
            canUndo = deck.canUndo,
            counts = counts,
            revision = revision,
        )
    }

    private companion object {
        const val TAG = "SwipeViewModel"
        // Enough that rapid mode never waits for a photo to load.
        const val PRELOAD_COUNT = 5
        const val FIRST_PART = 60
        const val LATER_PART = 2_000
    }
}
