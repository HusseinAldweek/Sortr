package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.size.pxOrElse
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.WindowsThumbnails
import com.sortr.desktop.data.ImageReading
import com.sortr.desktop.data.MediaFiles
import kotlinx.coroutines.runInterruptible
import java.io.File

/**
 * Sortr's image loader: photos are read from disk at the size they're shown, turned the way the
 * camera meant (EXIF), and kept in memory only. It has no network or disk cache, so it never
 * fetches anything and never writes copies of photos.
 */
object Thumbnails {

    fun loader(): ImageLoader = ImageLoader.Builder(PlatformContext.INSTANCE)
        .components { add(PhotoDecoder.Factory()) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(PlatformContext.INSTANCE, 0.25).build() }
        .diskCache(null)
        .build()

    /** Starts reading [files] so the next cards show at once. */
    fun preload(loader: ImageLoader, files: List<String>, side: Int) {
        files.forEach { path ->
            loader.enqueue(ImageRequest.Builder(PlatformContext.INSTANCE).data(File(path)).size(side).build())
        }
    }
}

val LocalImageLoader = staticCompositionLocalOf<ImageLoader> { error("No image loader") }

/** Reads JPEG, PNG and the other formats Java knows, scaled down while reading. */
private class PhotoDecoder(private val file: File, private val options: Options) : Decoder {

    override suspend fun decode(): DecodeResult = runInterruptible {
        val side = maxOf(options.size.width.pxOrElse { FULL_SIDE }, options.size.height.pxOrElse { FULL_SIDE }).coerceIn(MIN_SIDE, FULL_SIDE)
        val photo = checkNotNull(ImageReading.readScaled(file, side)) { "Can't read ${file.name}" }
        val image = photo.image
        DecodeResult(
            image = image.toComposeImageBitmap().asSkiaBitmap().asImage(),
            isSampled = maxOf(image.width, image.height) < maxOf(photo.fullWidth, photo.fullHeight),
        )
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            val file = result.source.fileOrNull()?.toFile() ?: return null
            // Photos Java reads, and HEIC photos and video frames Windows draws.
            if (!MediaFiles.canRead(file.name) && !(MediaFiles.isVideo(file.name) && WindowsThumbnails.available)) return null
            return PhotoDecoder(file, options)
        }
    }

    private companion object {
        const val MIN_SIDE = 64
        const val FULL_SIDE = 4096
    }
}

/**
 * A photo's thumbnail, cropped to fill. Videos show a frame (as File Explorer does) with a play
 * symbol on it; files nothing can draw get a symbol instead.
 */
@Composable
fun Thumbnail(
    file: FileEntity,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    playSize: Dp = 36.dp,
) {
    var failed by remember(file.path) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.palette.fill), contentAlignment = Alignment.Center) {
        val drawable = !file.isVideo || WindowsThumbnails.available
        when {
            failed || !drawable -> if (!file.isVideo) Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
            else -> AsyncImage(
                model = File(file.path),
                imageLoader = LocalImageLoader.current,
                contentDescription = file.name,
                contentScale = contentScale,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (file.isVideo) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(playSize)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.padding(4.dp).fillMaxSize())
            }
        }
    }
}
