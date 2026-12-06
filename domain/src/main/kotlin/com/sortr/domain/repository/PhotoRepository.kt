package com.sortr.domain.repository

import com.sortr.domain.model.Decision
import com.sortr.domain.model.LibrarySummary
import com.sortr.domain.model.PendingMove
import com.sortr.domain.model.Photo
import com.sortr.domain.model.RecentDecision
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.model.SwipeAction
import kotlinx.coroutines.flow.Flow

interface PhotoRepository {

    fun observeSummary(): Flow<LibrarySummary>

    fun observeTrash(): Flow<List<Photo>>

    /**
     * Ids of the photos for a new session: unreviewed first, then previously skipped, each in
     * the filter's order (usually newest first). Load the photos themselves with [photosByIds].
     */
    suspend fun loadSessionIds(filter: SessionFilter): List<Long>

    /** The photos with these ids that are still known, in the order of [ids]. */
    suspend fun photosByIds(ids: Collection<Long>): List<Photo>

    /**
     * Records [action] for [photo]. [moveTo] marks the photo to be moved into that album later
     * (GF mode); null clears any earlier mark.
     */
    suspend fun applyDecision(photo: Photo, action: SwipeAction, moveTo: String? = null): Decision

    /** The same decision for several photos at once, e.g. "keep the best, trash the rest". */
    suspend fun applyDecisions(photos: Collection<Photo>, action: SwipeAction): List<Decision>

    suspend fun undoDecisions(decisions: Collection<Decision>)

    /**
     * Keep, Delete, Private and Skip decisions made since [sinceMillis] that still hold (the
     * photo hasn't been decided on again, restored or reset since), newest first.
     */
    fun observeRecentDecisions(sinceMillis: Long, limit: Int): Flow<List<RecentDecision>>

    /** Photos sorted into an album they haven't been moved to yet. */
    fun observePendingMoveCount(): Flow<Int>

    /** Each photo waiting to be moved, with the album it goes to. */
    suspend fun pendingMoves(): List<PendingMove>

    /** Forgets moves that are done, or no longer needed. */
    suspend fun clearFinishedMoves()

    /** Puts the photo back to the status it had before [decision] and drops the log entry. */
    suspend fun undoDecision(decision: Decision)

    /** Moves trashed photos back to unreviewed. */
    suspend fun restoreFromTrash(ids: Collection<Long>)

    /**
     * Records photos the system has deleted from the device and removes them from the
     * database. Takes the photos rather than ids because a gallery sync may already have
     * dropped their rows by the time this runs. Returns the number of bytes freed.
     */
    suspend fun markPurged(photos: Collection<Photo>): Long

    /** Makes kept and skipped photos show up in sessions again. */
    suspend fun resetReviewed()
}
