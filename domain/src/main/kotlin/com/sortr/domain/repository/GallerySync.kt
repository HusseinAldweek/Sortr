package com.sortr.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Keeps the local database in step with the device's MediaStore. */
interface GallerySync {

    val isSyncing: StateFlow<Boolean>

    /** Queues a sync. Requests made while one is running collapse into a single follow-up run. */
    fun requestSync()

    /** Emits whenever the device's image collection changes. */
    fun mediaChanges(): Flow<Unit>

    /**
     * These items are coming back from the phone's Trash: the next sync adds them as Kept, since
     * the user chose to keep them, rather than as photos to sort again.
     */
    fun expectReturning(ids: Collection<Long>)

    /** Which of [ids] still exist on the device. */
    suspend fun existingIds(ids: Collection<Long>): Set<Long>
}
