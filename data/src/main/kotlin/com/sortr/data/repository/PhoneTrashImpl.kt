package com.sortr.data.repository

import com.sortr.data.media.MediaStoreSource
import com.sortr.domain.model.MediaType
import com.sortr.domain.model.Photo
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.repository.PhoneTrash
import com.sortr.domain.repository.PhoneTrashItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PhoneTrashImpl @Inject constructor(
    private val media: MediaStoreSource,
) : PhoneTrash {

    override suspend fun items(): List<PhoneTrashItem>? = withContext(Dispatchers.IO) {
        MediaType.entries.filter(media::hasAccess)
            .flatMap { type ->
                val found = runCatching { media.queryTrashed(type) }.getOrNull() ?: return@withContext null
                found.map { (item, expiresAt) ->
                    PhoneTrashItem(
                        photo = Photo(
                            id = item.id,
                            uri = media.uriFor(item.id, type).toString(),
                            displayName = item.displayName,
                            mimeType = item.mimeType,
                            dateTaken = item.dateTaken,
                            sizeBytes = item.size,
                            width = item.width,
                            height = item.height,
                            bucketName = item.bucketName,
                            relativePath = item.relativePath,
                            status = PhotoStatus.TRASHED,
                            mediaType = type,
                            durationMs = item.durationMs,
                        ),
                        expiresAt = expiresAt,
                    )
                }
            }
            .sortedBy { it.expiresAt }
    }
}
