package com.sortr.app.image

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.core.net.toUri
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.sortr.domain.model.Photo

/**
 * Request for a photo shown on a swipe card. The swipe screen preloads upcoming cards with
 * this exact request, so the explicit cache key guarantees the card finds the preloaded image.
 * [crossfade] off shows the photo the moment it's ready, for rapid mode.
 */
fun cardImageRequest(context: PlatformContext, photo: Photo, size: IntSize, crossfade: Boolean = true): ImageRequest =
    ImageRequest.Builder(context)
        // Videos show a still frame from the system's thumbnailer.
        .data(if (photo.isVideo) MediaThumbnail(photo.uri.toUri()) else photo.uri.toUri())
        .size(size.width, size.height)
        .memoryCacheKey("card:${photo.id}:${photo.sizeBytes}:${size.width}x${size.height}")
        .crossfade(crossfade)
        .build()

/** Request for the full screen viewer: up to twice the screen size so zooming stays sharp. */
fun viewerImageRequest(context: PlatformContext, photo: Photo, screen: IntSize): ImageRequest {
    val width = (screen.width * 2).coerceAtMost(MAX_VIEWER_PX)
    val height = (screen.height * 2).coerceAtMost(MAX_VIEWER_PX)
    return ImageRequest.Builder(context)
        .data(photo.uri.toUri())
        .size(width, height)
        .build()
}

/**
 * The size of Sortr's window in pixels, for sizing full screen images. Falls back to the
 * display size for the moment before the window has been measured.
 */
@Composable
fun windowSize(): IntSize {
    val window = LocalWindowInfo.current.containerSize
    if (window.width > 0 && window.height > 0) return window
    val display = LocalResources.current.displayMetrics
    return IntSize(display.widthPixels, display.heightPixels)
}

private const val MAX_VIEWER_PX = 4096
