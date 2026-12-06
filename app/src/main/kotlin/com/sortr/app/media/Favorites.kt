package com.sortr.app.media

import android.content.Context
import android.content.IntentSender
import android.provider.MediaStore
import androidx.core.net.toUri
import com.sortr.domain.model.Photo

/**
 * Favorites live in Android itself (MediaStore's IS_FAVORITE), so gallery apps see them too.
 * Changing them goes through Android's own dialog; the gallery sync then reads the new state.
 */
object Favorites {
    /** Null if none of [photos] can be marked (files from hidden folders aren't in MediaStore). */
    fun request(context: Context, photos: Collection<Photo>, favorite: Boolean): IntentSender? {
        val uris = photos.map { it.uri.toUri() }.filter { it.authority == MediaStore.AUTHORITY }
        if (uris.isEmpty()) return null
        return MediaStore.createFavoriteRequest(context.contentResolver, uris, favorite).intentSender
    }

    fun canMark(photo: Photo): Boolean = !photo.fromHiddenFolder && photo.uri.toUri().authority == MediaStore.AUTHORITY
}
