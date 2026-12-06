package com.sortr.data.repository

import androidx.room.withTransaction
import com.sortr.data.db.ActionEntity
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SessionQueries
import com.sortr.data.db.SortrDatabase
import com.sortr.data.db.toDomain
import com.sortr.data.util.throttleLatest
import com.sortr.domain.model.ActionType
import com.sortr.domain.model.Decision
import com.sortr.domain.model.LibrarySummary
import com.sortr.domain.model.PendingMove
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.RecentDecision
import com.sortr.domain.model.SessionFilter
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.repository.PhotoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhotoRepositoryImpl @Inject constructor(
    private val db: SortrDatabase,
    private val duplicates: DuplicateIndex,
    private val exactDuplicates: ExactDuplicateIndex,
    private val quickClean: QuickCleanFinder,
) : PhotoRepository {

    private val photoDao = db.photoDao()
    private val libraryDao = db.libraryDao()
    private val actionDao = db.actionDao()

    override fun observeSummary(): Flow<LibrarySummary> =
        photoDao.observeSummary().map { it.toDomain() }

    override fun observeTrash(): Flow<List<Photo>> =
        photoDao.observeByStatusRecentlyChanged(PhotoStatus.TRASHED)
            .throttleLatest(TRASH_THROTTLE_MS)
            .map { rows -> rows.map { it.toDomain() } }
            .distinctUntilChanged()

    override suspend fun loadSessionIds(filter: SessionFilter): List<Long> {
        if (filter == SessionFilter.QuickClean) return quickClean.candidates().map { it.photoId }
        if (filter == SessionFilter.Duplicates || filter == SessionFilter.ExactDuplicates) {
            // Every copy except the best one, group by group.
            val groups = if (filter == SessionFilter.Duplicates) duplicates.groups() else exactDuplicates.groups()
            val extras = groups.flatMap { group -> group.photos.filter { it.id != group.bestId } }
            return (extras.filter { it.status == PhotoStatus.UNREVIEWED } + extras.filter { it.status == PhotoStatus.SKIPPED }).map { it.id }
        }
        return db.withTransaction {
            libraryDao.ids(SessionQueries.selectIds(filter, PhotoStatus.UNREVIEWED)) +
                libraryDao.ids(SessionQueries.selectIds(filter, PhotoStatus.SKIPPED))
        }
    }

    override suspend fun photosByIds(ids: Collection<Long>): List<Photo> {
        val byId = ids.distinct().chunked(SQL_CHUNK).flatMap { libraryDao.byIds(it) }.associateBy { it.mediaStoreId }
        return ids.mapNotNull { byId[it]?.toDomain() }
    }

    override suspend fun applyDecision(photo: Photo, action: SwipeAction, moveTo: String?): Decision = db.withTransaction {
        val now = System.currentTimeMillis()
        photoDao.updateStatus(photo.id, action.resultStatus, now)
        photoDao.setPendingMove(photo.id, moveTo?.takeIf { it != photo.relativePath })
        val actionId = actionDao.insert(
            ActionEntity(
                photoId = photo.id,
                action = action.actionType,
                previousStatus = photo.status,
                sizeBytes = photo.sizeBytes,
                timestamp = now,
            ),
        )
        Decision(actionId, photo, action, photo.status)
    }

    override suspend fun applyDecisions(photos: Collection<Photo>, action: SwipeAction): List<Decision> = db.withTransaction {
        val now = System.currentTimeMillis()
        photos.map { it.id }.chunked(SQL_CHUNK).forEach { photoDao.updateStatuses(it, action.resultStatus, now) }
        photos.map { photo ->
            val actionId = actionDao.insert(
                ActionEntity(
                    photoId = photo.id,
                    action = action.actionType,
                    previousStatus = photo.status,
                    sizeBytes = photo.sizeBytes,
                    timestamp = now,
                ),
            )
            Decision(actionId, photo, action, photo.status)
        }
    }

    override suspend fun undoDecisions(decisions: Collection<Decision>) = db.withTransaction {
        val now = System.currentTimeMillis()
        decisions.forEach {
            photoDao.updateStatus(it.photo.id, it.previousStatus, now)
            actionDao.delete(it.actionId)
        }
        decisions.map { it.photo.id }.chunked(SQL_CHUNK).forEach { photoDao.clearPendingMoves(it) }
    }

    override fun observePendingMoveCount(): Flow<Int> = photoDao.observePendingMoveCount().distinctUntilChanged()

    override suspend fun pendingMoves(): List<PendingMove> =
        photoDao.pendingMoves().mapNotNull { row -> row.pendingMovePath?.let { PendingMove(row.toDomain(), it) } }

    override suspend fun clearFinishedMoves() = photoDao.clearFinishedMoves()

    override fun observeRecentDecisions(sinceMillis: Long, limit: Int): Flow<List<RecentDecision>> =
        actionDao.observeRecent(sinceMillis, limit).map { rows ->
            rows.mapNotNull { row ->
                val action = SwipeAction.entries.firstOrNull { it.actionType == row.actionType } ?: return@mapNotNull null
                val photo = row.photo.toDomain()
                RecentDecision(Decision(row.actionId, photo, action, row.previousStatus ?: PhotoStatus.UNREVIEWED), row.decidedAt)
            }
        }

    override suspend fun undoDecision(decision: Decision) = db.withTransaction {
        photoDao.updateStatus(decision.photo.id, decision.previousStatus, System.currentTimeMillis())
        photoDao.setPendingMove(decision.photo.id, null)
        actionDao.delete(decision.actionId)
    }

    /** Taking a photo back out of the Trash is a choice to keep it, logged so Recent can undo it. */
    override suspend fun restoreFromTrash(ids: Collection<Long>) = db.withTransaction {
        val now = System.currentTimeMillis()
        ids.chunked(SQL_CHUNK).forEach { photoDao.updateStatuses(it, PhotoStatus.KEPT, now) }
        actionDao.insertAll(
            ids.map {
                ActionEntity(
                    photoId = it,
                    action = ActionType.KEEP,
                    previousStatus = PhotoStatus.TRASHED,
                    sizeBytes = 0,
                    timestamp = now,
                )
            },
        )
    }

    override suspend fun markPurged(photos: Collection<Photo>): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        actionDao.insertAll(
            photos.map {
                ActionEntity(
                    photoId = it.id,
                    action = ActionType.PURGE,
                    previousStatus = it.status,
                    sizeBytes = it.sizeBytes,
                    timestamp = now,
                )
            },
        )
        photos.map { it.id }.chunked(SQL_CHUNK).forEach { photoDao.deleteByIds(it) }
        photos.sumOf { it.sizeBytes }
    }

    override suspend fun resetReviewed() {
        photoDao.resetReviewed(System.currentTimeMillis())
    }

    private companion object {
        const val TRASH_THROTTLE_MS = 500L
    }
}
