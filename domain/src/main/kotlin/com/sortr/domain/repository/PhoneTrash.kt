package com.sortr.domain.repository

import com.sortr.domain.model.Photo

/** A photo or video in Android's own Trash, which Android deletes for good at [expiresAt]. */
data class PhoneTrashItem(val photo: Photo, val expiresAt: Long)

/**
 * Android's own Trash (Android 11+): photos moved there can be restored for 30 days. Moving in,
 * restoring and deleting for good all go through Android's confirmation dialog.
 */
interface PhoneTrash {
    /** Everything in it that Sortr can see, deleted soonest first; null when it can't be read. */
    suspend fun items(): List<PhoneTrashItem>?
}
