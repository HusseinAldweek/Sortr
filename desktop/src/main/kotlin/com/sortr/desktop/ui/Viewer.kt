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
import androidx.compose.material.icons.rounded.Close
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
import com.sortr.desktop.resources.sort_progress
import com.sortr.desktop.resources.viewer_close
import com.sortr.desktop.resources.viewer_open
import com.sortr.desktop.resources.viewer_play
import com.sortr.desktop.resources.viewer_show_in_folder
import org.jetbrains.compose.resources.stringResource
import java.io.File

/**
 * A photo at full size over the page. Left and right arrows step through the photos, Escape
 * closes. Videos play in Windows' own player.
 */
@Composable
fun Viewer(state: ViewerState) {
    val files = state.files
    val file = files.getOrNull(state.index) ?: return
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Escape -> state.close()
                Key.DirectionLeft -> if (state.index > 0) state.index--
                Key.DirectionRight -> if (state.index < files.size - 1) state.index++
                Key.Enter -> SystemFiles.open(file.path)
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
                        listOf(formatDate(file.dateTaken), formatSize(file.size), ltr(File(file.root, file.folder).path)).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Thumbnail(file, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, playSize = 88.dp)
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
            Text(
                stringResource(Res.string.sort_progress, formatCount(state.index + 1), formatCount(files.size)),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp),
            )
        }
    }
}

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
