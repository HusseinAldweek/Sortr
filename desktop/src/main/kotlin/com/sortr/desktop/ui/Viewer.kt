package com.sortr.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.choice_delete
import com.sortr.desktop.resources.choice_favorite
import com.sortr.desktop.resources.choice_keep
import com.sortr.desktop.resources.grid_unfavorite
import com.sortr.desktop.resources.sort_progress
import com.sortr.desktop.resources.viewer_close
import com.sortr.desktop.resources.viewer_open
import com.sortr.desktop.resources.viewer_play
import com.sortr.desktop.resources.viewer_show_in_folder
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.SetupAction
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.io.File
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.PlatformContext
import coil3.size.Size as CoilSize
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import androidx.compose.ui.input.key.isCtrlPressed
import com.sortr.desktop.resources.grid_copied
import com.sortr.desktop.resources.viewer_zoom_fit
import com.sortr.desktop.resources.viewer_zoom_in
import com.sortr.desktop.resources.viewer_zoom_out

/**
 * A photo at full size over the page. Left and right arrows step through the photos, Escape
 * closes. Keep (K), Delete (Delete) and Favorite (F) decide the photo shown; Ctrl+C copies it;
 * videos play in Windows' own player. The mouse wheel, a double click, + and − zoom in and out
 * (0 fits the photo again), and dragging moves a zoomed photo around.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Viewer(state: ViewerState) {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val files = state.files
    val file = files.getOrNull(state.index) ?: return
    var zoom by remember(file.id) { mutableFloatStateOf(1f) }
    var pan by remember(file.id) { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf(IntSize.Zero) }

    fun clampPan(wanted: Offset, scale: Float): Offset {
        val maxX = area.width * (scale - 1) / 2
        val maxY = area.height * (scale - 1) / 2
        return Offset(wanted.x.coerceIn(-maxX, maxX), wanted.y.coerceIn(-maxY, maxY))
    }

    /** Zooms to [target], keeping the point [focus] (from the middle) where it is. */
    fun zoomTo(target: Float, focus: Offset = Offset.Zero) {
        val next = target.coerceIn(1f, MAX_ZOOM)
        pan = if (next == 1f) Offset.Zero else clampPan(focus - (focus - pan) * (next / zoom), next)
        zoom = next
    }

    fun decideShown(action: SetupAction) {
        decide(services, messages, listOf(file), action)
        if (action == SetupAction.TRASH || action == SetupAction.VAULT) {
            state.remove(file.id)
        } else {
            state.update(file.copy(status = PhotoStatus.KEPT.name))
            if (state.index < state.files.size - 1) state.index++
        }
    }

    fun toggleFavorite() {
        val now = !file.favorite
        services.scope.launch { services.library.setFavorite(listOf(file), now) }
        state.update(file.copy(favorite = now))
    }

    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Escape -> state.close()
                Key.DirectionLeft -> if (state.index > 0) state.index--
                Key.DirectionRight -> if (state.index < files.size - 1) state.index++
                Key.Enter -> SystemFiles.open(file.path)
                Key.Delete -> decideShown(SetupAction.TRASH)
                Key.F -> toggleFavorite()
                Key.K -> decideShown(SetupAction.KEEP)
                Key.Equals, Key.Plus, Key.NumPadAdd -> zoomTo(zoom * ZOOM_STEP)
                Key.Minus, Key.NumPadSubtract -> zoomTo(zoom / ZOOM_STEP)
                Key.Zero, Key.NumPad0 -> zoomTo(1f)
                Key.C -> if (event.isCtrlPressed) {
                    services.scope.launch {
                        withContext(Dispatchers.IO) { SystemFiles.copy(listOf(file)) }
                        messages.show { getString(Res.string.grid_copied, formatCount(1)) }
                    }
                }
            }
        }
        true
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            // Clicks on the dark background don't reach the page underneath.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(ltr(file.name), style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            formatDate(file.dateTaken),
                            formatSize(file.size),
                            if (file.width > 0 && file.height > 0) "${file.width} × ${file.height}" else null,
                            ltr(File(file.root, file.folder).path),
                        ).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HoverHint(stringResource(if (file.favorite) Res.string.grid_unfavorite else Res.string.choice_favorite)) {
                    IconButton(onClick = ::toggleFavorite) {
                        Icon(
                            if (file.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(if (file.favorite) Res.string.grid_unfavorite else Res.string.choice_favorite),
                            tint = if (file.favorite) MaterialTheme.palette.pink else Color.White,
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                TintedButton(
                    stringResource(Res.string.choice_keep),
                    onClick = { decideShown(SetupAction.KEEP) },
                    icon = Icons.Rounded.Check,
                    color = SwipeColors.Keep,
                    compact = true,
                )
                Spacer(Modifier.size(8.dp))
                TintedButton(
                    stringResource(Res.string.choice_delete),
                    onClick = { decideShown(SetupAction.TRASH) },
                    icon = Icons.Rounded.Delete,
                    color = SwipeColors.Delete,
                    compact = true,
                )
                Spacer(Modifier.size(8.dp))
                TintedButton(
                    stringResource(if (file.isVideo) Res.string.viewer_play else Res.string.viewer_open),
                    onClick = { SystemFiles.open(file.path) },
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    color = Color.White,
                    compact = true,
                )
                Spacer(Modifier.size(8.dp))
                TintedButton(
                    stringResource(Res.string.viewer_show_in_folder),
                    onClick = { SystemFiles.showInFolder(file.path) },
                    icon = Icons.Rounded.FolderOpen,
                    color = Color.White,
                    compact = true,
                )
                Spacer(Modifier.size(8.dp))
                IconButton(onClick = state::close) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(Res.string.viewer_close), tint = Color.White)
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clipToBounds()
                    .onSizeChanged { area = it }
                    .onPointerEvent(PointerEventType.Scroll) { event ->
                        val change = event.changes.firstOrNull() ?: return@onPointerEvent
                        val middle = Offset(area.width / 2f, area.height / 2f)
                        if (change.scrollDelta.y != 0f) zoomTo(if (change.scrollDelta.y < 0) zoom * ZOOM_STEP else zoom / ZOOM_STEP, change.position - middle)
                    }
                    .pointerInput(file.id) {
                        detectTapGestures(onDoubleTap = { at ->
                            val middle = Offset(size.width / 2f, size.height / 2f)
                            zoomTo(if (zoom > 1f) 1f else DOUBLE_CLICK_ZOOM, at - middle)
                        })
                    }
                    .pointerInput(file.id) {
                        detectDragGestures { change, drag ->
                            if (zoom > 1f) {
                                change.consume()
                                pan = clampPan(pan + drag, zoom)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        },
                ) {
                    Thumbnail(file, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, playSize = 88.dp)
                    // Zoomed in, the photo is read again at full detail on top.
                    if (zoom > 1f && !file.isVideo) {
                        AsyncImage(
                            model = ImageRequest.Builder(PlatformContext.INSTANCE).data(File(file.path)).size(CoilSize.ORIGINAL).build(),
                            imageLoader = LocalImageLoader.current,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                // Arrows sit on the physical left and right, like the arrow keys.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(Modifier.fillMaxSize()) {
                        if (state.index > 0) {
                            RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, Modifier.align(Alignment.CenterStart)) { state.index-- }
                        }
                        if (state.index < files.size - 1) {
                            RoundButton(Icons.AutoMirrored.Rounded.ArrowForward, Modifier.align(Alignment.CenterEnd)) { state.index++ }
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
            ) {
                Text(
                    stringResource(Res.string.sort_progress, formatCount(state.index + 1), formatCount(files.size)),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f),
                )
                if (!file.isVideo) {
                    Spacer(Modifier.width(24.dp))
                    HoverHint(stringResource(Res.string.viewer_zoom_out)) {
                        IconButton(onClick = { zoomTo(zoom / ZOOM_STEP) }, enabled = zoom > 1f) {
                            Icon(Icons.Rounded.ZoomOut, contentDescription = stringResource(Res.string.viewer_zoom_out), tint = Color.White)
                        }
                    }
                    HoverHint(stringResource(Res.string.viewer_zoom_fit)) {
                        Text(
                            "${(zoom * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.width(52.dp).clickable { zoomTo(1f) },
                            textAlign = TextAlign.Center,
                        )
                    }
                    HoverHint(stringResource(Res.string.viewer_zoom_in)) {
                        IconButton(onClick = { zoomTo(zoom * ZOOM_STEP) }, enabled = zoom < MAX_ZOOM) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = stringResource(Res.string.viewer_zoom_in), tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_ZOOM = 8f
private const val ZOOM_STEP = 1.25f
private const val DOUBLE_CLICK_ZOOM = 2.5f

@Composable
private fun RoundButton(icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White)
    }
}
