package com.sortr.app.faces

import android.os.SystemClock
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether Sortr is on screen, and since when it isn't. Away from the charger, the background
 * scan only keeps going while Sortr is in use (see [FaceScanWorker]).
 */
@Singleton
class AppVisibility @Inject constructor() : DefaultLifecycleObserver {

    @Volatile
    private var visible = false

    /** When Sortr last left the screen (elapsed realtime); 0 if it hasn't been shown since the app started. */
    @Volatile
    private var hiddenSince = 0L

    override fun onStart(owner: LifecycleOwner) {
        visible = true
    }

    override fun onStop(owner: LifecycleOwner) {
        visible = false
        hiddenSince = SystemClock.elapsedRealtime()
    }

    /** On screen now, or left it less than [graceMs] ago. */
    fun recentlyVisible(graceMs: Long): Boolean =
        visible || (hiddenSince != 0L && SystemClock.elapsedRealtime() - hiddenSince < graceMs)
}
