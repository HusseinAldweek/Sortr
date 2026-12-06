package com.sortr.app.vault

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the vault is open. It locks whenever the whole app goes to the background (observed
 * through ProcessLifecycleOwner), so returning to Sortr always asks for the PIN or fingerprint.
 *
 * The one exception is a trip Sortr starts itself, like the file picker for a vault backup: see
 * [expectLeave]. That trip is forgiven only if the user is back within [LEAVE_GRACE_MS].
 */
@Singleton
class VaultLock @Inject constructor() : DefaultLifecycleObserver {

    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    val isUnlocked: Boolean get() = _unlocked.value

    /** Until when (elapsed realtime) the next trip to the background is expected; 0 if none. */
    private var expectedUntil = 0L

    /** Whether the app is in the background on an expected trip, and must check the time on return. */
    private var away = false

    fun unlock() {
        _unlocked.value = true
    }

    fun lock() {
        _unlocked.value = false
        expectedUntil = 0
        away = false
    }

    /** Sortr is about to open another app's screen (a file picker) and will come straight back. */
    fun expectLeave() {
        expectedUntil = SystemClock.elapsedRealtime() + LEAVE_GRACE_MS
    }

    override fun onStop(owner: LifecycleOwner) {
        if (isUnlocked && SystemClock.elapsedRealtime() < expectedUntil) {
            away = true
        } else {
            lock()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        if (away && SystemClock.elapsedRealtime() >= expectedUntil) lock()
        // One trip only: leaving again locks as usual.
        away = false
        expectedUntil = 0
    }

    private companion object {
        const val LEAVE_GRACE_MS = 2 * 60 * 1000L
    }
}
