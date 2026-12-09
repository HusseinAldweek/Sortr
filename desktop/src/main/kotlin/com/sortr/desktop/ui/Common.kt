package com.sortr.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.Album
import com.sortr.desktop.data.MediaFiles
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.action_cancel
import com.sortr.desktop.resources.album_invalid_name
import com.sortr.desktop.resources.album_new
import com.sortr.desktop.resources.album_new_hint
import com.sortr.desktop.resources.album_picker_empty
import com.sortr.desktop.resources.album_picker_title
import com.sortr.desktop.resources.size_bytes
import com.sortr.desktop.resources.size_gb
import com.sortr.desktop.resources.size_kb
import com.sortr.desktop.resources.size_mb
import org.jetbrains.compose.resources.stringResource
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.ImageReading
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.swing.JFileChooser

/**
 * Keeps a path or file name reading left to right inside Arabic text, so its slashes and
 * extension stay where they belong.
 */
fun ltr(text: String): String = "\u2066$text\u2069"

/** Numbers in the user's language (Arabic digits in Arabic, say). */
fun formatCount(count: Int): String = NumberFormat.getIntegerInstance(Locale.getDefault()).format(count)

@Composable
fun formatSize(bytes: Long): String {
    val number = NumberFormat.getNumberInstance(Locale.getDefault()).apply { maximumFractionDigits = 1 }
    return when {
        bytes >= GB -> stringResource(Res.string.size_gb, number.format(bytes / GB.toDouble()))
        bytes >= MB -> stringResource(Res.string.size_mb, number.format(bytes / MB.toDouble()))
        bytes >= KB -> stringResource(Res.string.size_kb, number.format(bytes / KB.toDouble()))
        else -> stringResource(Res.string.size_bytes, formatCount(bytes.toInt()))
    }
}

fun formatDate(millis: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private const val KB = 1024L
private const val MB = KB * 1024
private const val GB = MB * 1024

/** Opening files and folders with Windows' own apps and dialogs. None of these reach the network. */
object SystemFiles {

    private val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    /** Opens a photo or video in the app Windows uses for it (videos play with the system's codecs). */
    fun open(path: String) {
        runCatching { Desktop.getDesktop().open(File(path)) }
    }

    /** Opens the folder in File Explorer with the file selected. */
    fun showInFolder(path: String) {
        val file = File(path)
        runCatching {
            when {
                isWindows -> ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start()
                Desktop.getDesktop().isSupported(Desktop.Action.BROWSE_FILE_DIR) -> Desktop.getDesktop().browseFileDirectory(file)
                else -> Desktop.getDesktop().open(file.parentFile ?: file)
            }
        }
    }

    /** Windows' folder picker, opened at [start] when given. */
    fun chooseFolder(title: String, start: File? = null): File? {
        val chooser = JFileChooser().apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
            if (start != null) {
                val existing = generateSequence(start) { it.parentFile }.firstOrNull { it.isDirectory }
                if (existing != null) currentDirectory = existing.parentFile ?: existing
                if (existing == start) selectedFile = start
            }
        }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }

    /**
     * Puts photos on the clipboard, to paste in File Explorer, WhatsApp, an email and so on: as
     * files, and a single photo also as a picture.
     */
    fun copy(files: List<FileEntity>) {
        if (files.isEmpty()) return
        val list = files.map { File(it.path) }
        val picture = files.singleOrNull()?.takeIf { !it.isVideo }?.let { file ->
            runCatching { ImageReading.readScaled(File(file.path), CLIPBOARD_SIDE)?.image }.getOrNull()
        }
        val flavors = listOfNotNull(DataFlavor.javaFileListFlavor, picture?.let { DataFlavor.imageFlavor }).toTypedArray()
        val contents = object : Transferable {
            override fun getTransferDataFlavors(): Array<DataFlavor> = flavors

            override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor in flavors

            override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
                DataFlavor.javaFileListFlavor -> list
                DataFlavor.imageFlavor -> picture ?: throw UnsupportedFlavorException(flavor)
                else -> throw UnsupportedFlavorException(flavor)
            }
        }
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(contents, null) }
    }

    private const val CLIPBOARD_SIDE = 4096

    fun chooseSaveFile(title: String, suggested: String, extension: String = "json"): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE).apply {
            file = suggested
            isVisible = true
        }
        val name = dialog.file ?: return null
        return File(dialog.directory, if (name.endsWith(".$extension", ignoreCase = true)) name else "$name.$extension")
    }

    fun chooseOpenFile(title: String, extension: String = "json"): File? {
        val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
            setFilenameFilter { _, name -> name.endsWith(".$extension", ignoreCase = true) }
            file = "*.$extension"
            isVisible = true
        }
        val name = dialog.file ?: return null
        return File(dialog.directory, name)
    }
}

/**
 * Asks before something happens to files. Escape cancels. Enter confirms only when nothing is
 * deleted: deleting always takes a deliberate click.
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> if (!destructive) onConfirm()
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.palette.red else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/**
 * Picks an album: one of the folders Sortr knows, or a new one. A new album is a folder made
 * inside the photo's picked folder, so [onPick] gets either a folder path or a new name.
 */
@Composable
fun AlbumPickerDialog(
    albums: List<Album>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    body: String? = null,
) {
    var name by remember { mutableStateOf("") }
    val valid = MediaFiles.isValidAlbumName(name.trim())
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) onDismiss()
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title ?: stringResource(Res.string.album_picker_title)) },
        text = {
            Column(Modifier.width(420.dp)) {
                if (body != null) Footnote(body, Modifier.padding(bottom = 12.dp))
                if (albums.isEmpty()) {
                    Text(stringResource(Res.string.album_picker_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.heightIn(max = 300.dp).clip(RoundedCornerShape(10.dp))) {
                        items(albums, key = { it.path }) { album ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(album.path) }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                            ) {
                                IconBadge(Icons.Rounded.Folder, MaterialTheme.palette.blue, size = 26.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ltr(album.name), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        ltr(album.path),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(formatCount(album.count), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.palette.separator)
                        }
                    }
                }
                Spacer(Modifier.size(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(MediaFiles.MAX_NAME) },
                        singleLine = true,
                        label = { Text(stringResource(Res.string.album_new_hint)) },
                        isError = name.isNotBlank() && !valid,
                        supportingText = if (name.isNotBlank() && !valid) {
                            { Text(stringResource(Res.string.album_invalid_name)) }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f),
                    )
                    TintedButton(stringResource(Res.string.album_new), onClick = { onPick(name.trim()) }, enabled = valid, compact = true)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/** A thin grey line of text, like a footnote. */
@Composable
fun Footnote(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color, modifier = modifier)
}

/** Shows [text] in a small box while the mouse rests on [content]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HoverHint(text: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    TooltipArea(
        tooltip = {
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 4.dp) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        },
        modifier = modifier,
        delayMillis = 400,
        content = content,
    )
}
