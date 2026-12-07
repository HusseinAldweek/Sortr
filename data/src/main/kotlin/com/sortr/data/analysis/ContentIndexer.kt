package com.sortr.data.analysis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.sortr.data.db.SortrDatabase
import com.sortr.domain.model.AnalysisProgress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/**
 * Reads what's in each photo with the image model, a batch at a time, for similar photos (bursts
 * of the same scene) and "More like this". Each batch is saved as soon as it's done.
 */
@Singleton
class ContentIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SortrDatabase,
) {
    private val libraryDao = db.libraryDao()
    private val decodeDispatcher = Dispatchers.Default.limitedParallelism(2)
    private val loadLock = Mutex()

    @Volatile
    private var embedder: ContentEmbedder? = null

    suspend fun progress(): AnalysisProgress =
        libraryDao.contentProgress().let { AnalysisProgress(analysed = it.analysed, total = it.total) }

    /** Reads the next batch. Returns how many photos it handled; 0 means everything is done. */
    suspend fun indexNextBatch(batchSize: Int = BATCH_SIZE): Int {
        val photos = libraryDao.unembedded(batchSize)
        if (photos.isEmpty()) return 0
        val model = model()
        val results = coroutineScope {
            photos.map { photo ->
                async(decodeDispatcher) {
                    coroutineContext.ensureActive()
                    val bitmap = decode(photo.uri.toUri(), model.inputSize)
                    // Unreadable photos get an empty vector, so they aren't retried forever.
                    val vector = try {
                        bitmap?.let(model::embed) ?: ByteArray(0)
                    } catch (e: Exception) {
                        Log.w(TAG, "Couldn't read ${photo.mediaStoreId}", e)
                        ByteArray(0)
                    } finally {
                        bitmap?.recycle()
                    }
                    photo.mediaStoreId to vector
                }
            }.awaitAll()
        }
        db.withTransaction { results.forEach { (id, vector) -> libraryDao.setContentVector(id, vector) } }
        Log.d(TAG, "Read ${photos.size} photos")
        return photos.size
    }

    private suspend fun model(): ContentEmbedder =
        embedder ?: loadLock.withLock { embedder ?: ContentEmbedder.load(context.assets).also { embedder = it } }

    /** The whole photo squeezed to the model's square: nothing is cut off. */
    private fun decode(uri: Uri, side: Int): Bitmap? = try {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, _, _ ->
            decoder.setTargetSize(side, side)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        if (bitmap.config == Bitmap.Config.ARGB_8888 && bitmap.width == side && bitmap.height == side) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap.copy(Bitmap.Config.ARGB_8888, false), side, side, true).also { bitmap.recycle() }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't decode $uri", e)
        null
    }

    private companion object {
        const val TAG = "ContentIndexer"
        const val BATCH_SIZE = 32
    }
}
