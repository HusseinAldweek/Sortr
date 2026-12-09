package com.sortr.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sortr.desktop.data.FileEntity
import com.sortr.desktop.data.ImageReading
import com.sortr.desktop.data.VaultItemEntity
import com.sortr.desktop.data.VaultState
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.action_back
import com.sortr.desktop.resources.action_cancel
import com.sortr.desktop.resources.album_more
import com.sortr.desktop.resources.albums_select
import com.sortr.desktop.resources.albums_select_done
import com.sortr.desktop.resources.choice_delete
import com.sortr.desktop.resources.grid_count
import com.sortr.desktop.resources.page_private
import com.sortr.desktop.resources.private_empty_body
import com.sortr.desktop.resources.private_empty_title
import com.sortr.desktop.resources.private_take_out
import com.sortr.desktop.resources.vault_backup_damaged
import com.sortr.desktop.resources.vault_backup_not_a_backup
import com.sortr.desktop.resources.vault_backup_password
import com.sortr.desktop.resources.vault_backup_password_body
import com.sortr.desktop.resources.vault_backup_wrong_password
import com.sortr.desktop.resources.vault_change_password
import com.sortr.desktop.resources.vault_create
import com.sortr.desktop.resources.vault_create_body
import com.sortr.desktop.resources.vault_create_title
import com.sortr.desktop.resources.vault_current_password
import com.sortr.desktop.resources.vault_delete_body
import com.sortr.desktop.resources.vault_delete_title
import com.sortr.desktop.resources.vault_empty_body
import com.sortr.desktop.resources.vault_empty_title
import com.sortr.desktop.resources.vault_export
import com.sortr.desktop.resources.vault_exported
import com.sortr.desktop.resources.vault_failed
import com.sortr.desktop.resources.vault_import
import com.sortr.desktop.resources.vault_imported
import com.sortr.desktop.resources.vault_lock
import com.sortr.desktop.resources.vault_locked_body
import com.sortr.desktop.resources.vault_locked_title
import com.sortr.desktop.resources.vault_move_body
import com.sortr.desktop.resources.vault_move_confirm
import com.sortr.desktop.resources.vault_move_in
import com.sortr.desktop.resources.vault_move_in_body
import com.sortr.desktop.resources.vault_move_title
import com.sortr.desktop.resources.vault_moved
import com.sortr.desktop.resources.vault_new_password
import com.sortr.desktop.resources.vault_not_removed
import com.sortr.desktop.resources.vault_password
import com.sortr.desktop.resources.vault_password_changed
import com.sortr.desktop.resources.vault_password_mismatch
import com.sortr.desktop.resources.vault_password_short
import com.sortr.desktop.resources.vault_repeat_password
import com.sortr.desktop.resources.vault_select_hint
import com.sortr.desktop.resources.vault_setup_body
import com.sortr.desktop.resources.vault_setup_title
import com.sortr.desktop.resources.vault_taken_out
import com.sortr.desktop.resources.vault_unlock
import com.sortr.desktop.resources.vault_videos_stay
import com.sortr.desktop.resources.vault_waiting
import com.sortr.desktop.resources.vault_waiting_body
import com.sortr.desktop.resources.vault_waiting_setup
import com.sortr.desktop.resources.vault_waiting_short
import com.sortr.desktop.resources.vault_working
import com.sortr.desktop.resources.vault_wrong_password
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.model.VaultBackupException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.time.LocalDate
import androidx.compose.ui.input.pointer.isShiftPressed

/** Small pictures of vault photos, decrypted into memory; emptied whenever the vault locks. */
private object VaultPictures {
    private const val MAX = 300
    private val cache = object : LinkedHashMap<Long, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ImageBitmap>) = size > MAX
    }

    fun get(id: Long): ImageBitmap? = synchronized(cache) { cache[id] }

    fun put(id: Long, bitmap: ImageBitmap) = synchronized(cache) { cache[id] = bitmap }

    fun clear() = synchronized(cache) { cache.clear() }
}

/** Shortest vault password. */
private const val MIN_PASSWORD = 6

/** What the vault is busy with, for the progress line. */
private data class VaultWork(val done: Int, val total: Int)

/**
 * Private: photos swiped to Private wait here until they go into the vault, where they're
 * encrypted with the user's password. The vault locks as soon as this page is left.
 */
@Composable
fun PrivatePage() {
    val services = LocalServices.current
    val messages = LocalMessages.current
    val vault = services.vault
    val state by vault.state.collectAsState()
    val waiting by services.library.private().collectAsState(null)
    val items by remember { vault.items() }.collectAsState(emptyList())
    var creating by remember { mutableStateOf(false) }
    var confirmingMove by remember { mutableStateOf<List<FileEntity>?>(null) }
    var deleting by remember { mutableStateOf<List<VaultItemEntity>?>(null) }
    var changingPassword by remember { mutableStateOf(false) }
    var backup by remember { mutableStateOf<BackupJob?>(null) }
    var work by remember { mutableStateOf<VaultWork?>(null) }
    var menu by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(emptySet<Long>()) }
    var viewing by remember { mutableStateOf<Int?>(null) }
    val waitingSelection = remember { GridSelection() }
    val waitingList = waiting.orEmpty()
    val waitingPhotos = waitingList.filter { !it.isVideo }
    val unlocked = state == VaultState.UNLOCKED
    val chosenItems = items.filter { it.id in chosen }
    val chosenWaiting = waitingSelection.chosen(waitingList)
    val clearChoice = {
        chosen = emptySet()
        selecting = false
    }
    val exportTitle = stringResource(Res.string.vault_export)
    val importTitle = stringResource(Res.string.vault_import)

    // Leaving the page locks the vault and forgets every decrypted picture.
    DisposableEffect(Unit) {
        onDispose {
            vault.lock()
            VaultPictures.clear()
        }
    }
    KeyHandler(enabled = chosen.isNotEmpty() || selecting) { event ->
        if (event.type != KeyEventType.KeyDown || event.key != Key.Escape) return@KeyHandler false
        clearChoice()
        true
    }

    LargeTitleScaffold(
        title = stringResource(Res.string.page_private),
        subtitle = if (unlocked) pluralStringResource(Res.plurals.grid_count, items.size, formatCount(items.size)) else null,
        actions = {
            if (unlocked) {
                if (items.isNotEmpty()) {
                    TintedButton(
                        stringResource(if (selecting) Res.string.albums_select_done else Res.string.albums_select),
                        onClick = { if (selecting) clearChoice() else selecting = true },
                        compact = true,
                    )
                }
                TintedButton(stringResource(Res.string.vault_lock), onClick = {
                    clearChoice()
                    vault.lock()
                    VaultPictures.clear()
                }, icon = Icons.Rounded.Lock, compact = true)
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(Res.string.album_more), tint = MaterialTheme.colorScheme.primary)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.vault_change_password)) },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            onClick = {
                                menu = false
                                changingPassword = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(exportTitle) },
                            leadingIcon = { Icon(Icons.Rounded.Upload, contentDescription = null) },
                            enabled = items.isNotEmpty(),
                            onClick = {
                                menu = false
                                SystemFiles.chooseSaveFile(exportTitle, "sortr-vault-${LocalDate.now()}.$BACKUP_EXTENSION", BACKUP_EXTENSION)
                                    ?.let { backup = BackupJob(it, export = true) }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(importTitle) },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            onClick = {
                                menu = false
                                SystemFiles.chooseOpenFile(importTitle, BACKUP_EXTENSION)?.let { backup = BackupJob(it, export = false) }
                            },
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (chosenItems.isNotEmpty()) {
                SelectionBar(chosenItems.size, clearChoice) {
                    TintedButton(stringResource(Res.string.private_take_out), onClick = {
                        val picked = chosenItems
                        clearChoice()
                        services.scope.launch {
                            val fallback = services.library.folders.first().firstOrNull()?.let { File(it.path) }
                            val result = vault.takeOut(picked, fallback)
                            services.scanner.start()
                            if (result.restored > 0) messages.show { getPluralString(Res.plurals.vault_taken_out, result.restored, formatCount(result.restored)) }
                            if (result.failed > 0) messages.show { getPluralString(Res.plurals.vault_failed, result.failed, formatCount(result.failed)) }
                        }
                    }, icon = Icons.Rounded.LockOpen, compact = true)
                    TintedButton(stringResource(Res.string.choice_delete), onClick = { deleting = chosenItems }, icon = Icons.Rounded.Delete, color = SwipeColors.Delete, compact = true)
                }
            } else {
                SelectionBar(chosenWaiting.size, waitingSelection::clear) {
                    TintedButton(stringResource(Res.string.private_take_out), onClick = {
                        services.scope.launch { services.library.setStatus(chosenWaiting, PhotoStatus.KEPT) }
                        waitingSelection.clear()
                    }, icon = Icons.Rounded.LockOpen, compact = true)
                    TintedButton(stringResource(Res.string.choice_delete), onClick = {
                        trash(services, messages, chosenWaiting)
                        waitingSelection.clear()
                    }, icon = Icons.Rounded.Delete, color = SwipeColors.Delete, compact = true)
                }
            }
        },
    ) {
        if (waiting == null) return@LargeTitleScaffold
        val choosing = selecting || chosen.isNotEmpty()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp, top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            fullLine {
                Column(Modifier.widthIn(max = 720.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (state) {
                        VaultState.NONE -> SetupCard(onSetUp = { creating = true })
                        VaultState.LOCKED -> UnlockCard()
                        VaultState.UNLOCKED -> if (waitingPhotos.isNotEmpty()) {
                            WaitingCard(waitingPhotos.size, enabled = work == null, onMove = { confirmingMove = waitingPhotos })
                        }
                    }
                    work?.let { (done, total) ->
                        Footnote(stringResource(Res.string.vault_working, formatCount(done), formatCount(total)))
                        LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (unlocked) {
                if (items.isEmpty() && waitingList.isEmpty()) {
                    fullLine {
                        Column(Modifier.padding(vertical = 32.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            IconBadge(Icons.Rounded.Lock, MaterialTheme.palette.indigo, size = 56.dp)
                            Text(stringResource(Res.string.vault_empty_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                            Footnote(stringResource(Res.string.vault_empty_body), Modifier.padding(top = 6.dp))
                        }
                    }
                }
                if (selecting) fullLine { Footnote(stringResource(Res.string.vault_select_hint), Modifier.padding(bottom = 8.dp)) }
                items(items, key = { "vault-${it.id}" }) { item ->
                    VaultTile(item, item.id in chosen, choosing) { ctrl ->
                        if (choosing || ctrl) {
                            chosen = if (item.id in chosen) chosen - item.id else chosen + item.id
                        } else {
                            viewing = items.indexOf(item)
                        }
                    }
                }
            }
            if (waitingList.isNotEmpty()) {
                fullLine {
                    Column(Modifier.padding(top = 20.dp, bottom = 8.dp)) {
                        SectionTitle(pluralStringResource(Res.plurals.vault_waiting, waitingList.size, formatCount(waitingList.size)))
                        val note = when {
                            waitingList.any { it.isVideo } -> Res.string.vault_videos_stay
                            state == VaultState.NONE -> Res.string.vault_waiting_setup
                            state == VaultState.LOCKED -> Res.string.vault_waiting_body
                            else -> Res.string.vault_waiting_short
                        }
                        Footnote(stringResource(note))
                    }
                }
                items(waitingList, key = { "file-${it.id}" }) { file ->
                    val index = waitingList.indexOf(file)
                    WaitingTile(waitingList, index, waitingSelection)
                }
            } else if (state == VaultState.NONE) {
                fullLine { EmptyHint() }
            }
        }
    }

    viewing?.let { index ->
        VaultViewer(items, index, onIndex = { viewing = it }, onClose = { viewing = null })
    }
    if (creating) {
        NewPasswordDialog(
            title = stringResource(Res.string.vault_create_title),
            body = stringResource(Res.string.vault_create_body),
            confirm = stringResource(Res.string.vault_create),
            onDone = { password ->
                creating = false
                services.scope.launch {
                    vault.create(password)
                    password.fill(' ')
                }
            },
            onDismiss = { creating = false },
        )
    }
    if (changingPassword) {
        ChangePasswordDialog(onDismiss = { changingPassword = false })
    }
    confirmingMove?.let { photos ->
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.vault_move_title, photos.size, formatCount(photos.size)),
            text = stringResource(Res.string.vault_move_body),
            confirmLabel = stringResource(Res.string.vault_move_confirm),
            destructive = true,
            onConfirm = {
                confirmingMove = null
                work = VaultWork(0, photos.size)
                services.scope.launch {
                    val result = vault.add(photos) { done, total -> work = VaultWork(done, total) }
                    work = null
                    if (result.added > 0) messages.show { getPluralString(Res.plurals.vault_moved, result.added, formatCount(result.added)) }
                    if (result.failed > 0) messages.show { getPluralString(Res.plurals.vault_failed, result.failed, formatCount(result.failed)) }
                    if (result.notRemoved > 0) messages.show { getPluralString(Res.plurals.vault_not_removed, result.notRemoved, formatCount(result.notRemoved)) }
                }
            },
            onDismiss = { confirmingMove = null },
        )
    }
    deleting?.let { doomed ->
        ConfirmDialog(
            title = pluralStringResource(Res.plurals.vault_delete_title, doomed.size, formatCount(doomed.size)),
            text = stringResource(Res.string.vault_delete_body),
            confirmLabel = stringResource(Res.string.choice_delete),
            destructive = true,
            onConfirm = {
                deleting = null
                clearChoice()
                services.scope.launch { vault.delete(doomed) }
            },
            onDismiss = { deleting = null },
        )
    }
    backup?.let { job ->
        BackupPasswordDialog(
            export = job.export,
            onDone = { password ->
                backup = null
                work = VaultWork(0, 0)
                services.scope.launch {
                    try {
                        if (job.export) {
                            val count = vault.exportBackup(job.file, password) { done, total -> work = VaultWork(done, total) }
                            messages.show { getPluralString(Res.plurals.vault_exported, count, formatCount(count), ltr(job.file.name)) }
                        } else {
                            val result = vault.importBackup(job.file, password) { done, total -> work = VaultWork(done, total) }
                            messages.show { getPluralString(Res.plurals.vault_imported, result.imported, formatCount(result.imported), formatCount(result.alreadyInVault)) }
                        }
                    } catch (e: VaultBackupException) {
                        messages.show {
                            getString(
                                when (e.reason) {
                                    VaultBackupException.Reason.WRONG_PASSWORD -> Res.string.vault_backup_wrong_password
                                    VaultBackupException.Reason.DAMAGED -> Res.string.vault_backup_damaged
                                    else -> Res.string.vault_backup_not_a_backup
                                },
                            )
                        }
                    } catch (e: java.io.IOException) {
                        messages.show { getString(Res.string.vault_backup_damaged) }
                    } finally {
                        password.fill(' ')
                        work = null
                    }
                }
            },
            onDismiss = { backup = null },
        )
    }
}

private const val BACKUP_EXTENSION = "sortrvault"

private data class BackupJob(val file: File, val export: Boolean)

@Composable
private fun EmptyHint() {
    Column(Modifier.padding(vertical = 24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(Res.string.private_empty_title), style = MaterialTheme.typography.titleMedium)
        Footnote(stringResource(Res.string.private_empty_body), Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SetupCard(onSetUp: () -> Unit) {
    GroupedCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            IconBadge(Icons.Rounded.Lock, MaterialTheme.palette.indigo, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.vault_setup_title), style = MaterialTheme.typography.titleMedium)
                Footnote(stringResource(Res.string.vault_setup_body))
            }
            Spacer(Modifier.width(12.dp))
            TintedButton(stringResource(Res.string.vault_create), onClick = onSetUp, compact = true)
        }
    }
}

/** The password field that opens the vault. Enter unlocks. */
@Composable
private fun UnlockCard() {
    val services = LocalServices.current
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val unlock = {
        if (password.isNotEmpty() && !working) {
            working = true
            val attempt = password.toCharArray()
            services.scope.launch {
                wrong = !services.vault.unlock(attempt)
                attempt.fill(' ')
                working = false
                password = ""
            }
        }
    }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
            unlock()
            true
        } else {
            false
        }
    }
    GroupedCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Lock, MaterialTheme.palette.indigo, size = 40.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(stringResource(Res.string.vault_locked_title), style = MaterialTheme.typography.titleMedium)
                    Footnote(stringResource(Res.string.vault_locked_body))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        wrong = false
                    },
                    label = { Text(stringResource(Res.string.vault_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = wrong,
                    supportingText = if (wrong) ({ Text(stringResource(Res.string.vault_wrong_password)) }) else null,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                Spacer(Modifier.width(12.dp))
                TintedButton(stringResource(Res.string.vault_unlock), onClick = unlock, enabled = password.isNotEmpty() && !working, icon = Icons.Rounded.LockOpen, compact = true)
            }
        }
    }
}

@Composable
private fun WaitingCard(count: Int, enabled: Boolean, onMove: () -> Unit) {
    GroupedCard {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            IconBadge(Icons.Rounded.Lock, MaterialTheme.palette.indigo, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(Res.plurals.vault_waiting, count, formatCount(count)), style = MaterialTheme.typography.titleMedium)
                Footnote(stringResource(Res.string.vault_move_in_body))
            }
            Spacer(Modifier.width(12.dp))
            TintedButton(stringResource(Res.string.vault_move_in), onClick = onMove, enabled = enabled, compact = true)
        }
    }
}

/** A photo waiting to go into the vault; chosen like any photo. */
@Composable
private fun WaitingTile(files: List<FileEntity>, index: Int, selection: GridSelection) {
    val viewer = LocalViewer.current
    val clickOpens by LocalServices.current.settings.clickOpens.collectAsState()
    val file = files[index]
    val chosen = file.id in selection.ids
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)) else Modifier)
            .pointerInput(file.id, files, clickOpens) {
                awaitEachGesture {
                    awaitFirstDown()
                    val keys = currentEvent.keyboardModifiers
                    waitForUpOrCancellation() ?: return@awaitEachGesture
                    if (selection.click(files, index, ctrl = keys.isCtrlPressed || keys.isMetaPressed, shift = keys.isShiftPressed, clickOpens = clickOpens)) viewer.open(files, index)
                }
            },
    ) {
        Thumbnail(file, Modifier.fillMaxSize())
        if (selection.ids.isNotEmpty()) SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

/** A vault photo, decrypted into memory. */
@Composable
private fun VaultTile(item: VaultItemEntity, chosen: Boolean, choosing: Boolean, onClick: (ctrl: Boolean) -> Unit) {
    val vault = LocalServices.current.vault
    var bitmap by remember(item.id) { mutableStateOf(VaultPictures.get(item.id)) }
    LaunchedEffect(item.id) {
        if (bitmap == null) {
            bitmap = vault.thumbnail(item)?.let { bytes -> ImageReading.readScaled(bytes, TILE_SIDE)?.image?.toComposeImageBitmap() }
                ?.also { VaultPictures.put(item.id, it) }
        }
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.palette.fill)
            .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp)) else Modifier)
            .pointerInput(item.id, choosing) {
                awaitEachGesture {
                    awaitFirstDown()
                    val keys = currentEvent.keyboardModifiers
                    waitForUpOrCancellation() ?: return@awaitEachGesture
                    onClick(keys.isCtrlPressed || keys.isMetaPressed)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val picture = bitmap
        if (picture != null) {
            Image(picture, contentDescription = item.originalName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.Photo, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
        if (choosing) SelectionMark(chosen, Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

private const val TILE_SIDE = 320
private const val FULL_SIDE = 2560

/** A vault photo at full size, decrypted into memory. Arrow keys move, Escape closes. */
@Composable
private fun VaultViewer(items: List<VaultItemEntity>, index: Int, onIndex: (Int) -> Unit, onClose: () -> Unit) {
    val vault = LocalServices.current.vault
    val item = items.getOrNull(index) ?: return onClose()
    var bitmap by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.id) {
        bitmap = vault.photo(item)?.let { bytes -> ImageReading.readScaled(bytes, FULL_SIDE)?.image?.toComposeImageBitmap() }
    }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Escape -> onClose()
                Key.DirectionRight -> if (index < items.size - 1) onIndex(index + 1)
                Key.DirectionLeft -> if (index > 0) onIndex(index - 1)
            }
        }
        true
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } },
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.let { Image(it, contentDescription = item.originalName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(48.dp)) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(ltr(item.originalName), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.dateTaken > 0) Text(formatDate(item.dateTaken), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onClose) { Text(stringResource(Res.string.action_back), color = Color.White) }
        }
    }
}

/** Asks for a new password twice. */
@Composable
private fun NewPasswordDialog(title: String, body: String, confirm: String, onDone: (CharArray) -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val problem = when {
        first.isNotEmpty() && first.length < MIN_PASSWORD -> stringResource(Res.string.vault_password_short, MIN_PASSWORD)
        second.isNotEmpty() && second != first -> stringResource(Res.string.vault_password_mismatch)
        else -> null
    }
    val valid = first.length >= MIN_PASSWORD && first == second
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> if (valid) onDone(first.toCharArray())
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Footnote(body, Modifier.padding(bottom = 4.dp))
                PasswordField(first, { first = it }, stringResource(Res.string.vault_new_password), Modifier.focusRequester(focus))
                PasswordField(second, { second = it }, stringResource(Res.string.vault_repeat_password), error = problem)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(first.toCharArray()) }, enabled = valid) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/** The old password, then the new one twice. */
@Composable
private fun ChangePasswordDialog(onDismiss: () -> Unit) {
    val services = LocalServices.current
    val messages = LocalMessages.current
    var old by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    val problem = when {
        first.isNotEmpty() && first.length < MIN_PASSWORD -> stringResource(Res.string.vault_password_short, MIN_PASSWORD)
        second.isNotEmpty() && second != first -> stringResource(Res.string.vault_password_mismatch)
        else -> null
    }
    val valid = old.isNotEmpty() && first.length >= MIN_PASSWORD && first == second && !working
    val change = {
        if (valid) {
            working = true
            val (o, n) = old.toCharArray() to first.toCharArray()
            services.scope.launch {
                val ok = services.vault.changePassword(o, n)
                o.fill(' ')
                n.fill(' ')
                working = false
                if (ok) {
                    onDismiss()
                    messages.show { getString(Res.string.vault_password_changed) }
                } else {
                    wrong = true
                }
            }
        }
    }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> change()
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.vault_change_password)) },
        text = {
            Column(Modifier.width(420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(old, {
                    old = it
                    wrong = false
                }, stringResource(Res.string.vault_current_password), error = if (wrong) stringResource(Res.string.vault_wrong_password) else null)
                PasswordField(first, { first = it }, stringResource(Res.string.vault_new_password))
                PasswordField(second, { second = it }, stringResource(Res.string.vault_repeat_password), error = problem)
            }
        },
        confirmButton = { TextButton(onClick = change, enabled = valid) { Text(stringResource(Res.string.vault_change_password)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/** A backup's own password: asked twice when making one, once when reading one. */
@Composable
private fun BackupPasswordDialog(export: Boolean, onDone: (CharArray) -> Unit, onDismiss: () -> Unit) {
    if (export) {
        NewPasswordDialog(
            title = stringResource(Res.string.vault_export),
            body = stringResource(Res.string.vault_backup_password_body),
            confirm = stringResource(Res.string.vault_export),
            onDone = onDone,
            onDismiss = onDismiss,
        )
        return
    }
    var password by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    KeyHandler { event ->
        if (event.type == KeyEventType.KeyDown) {
            when (event.key) {
                Key.Enter, Key.NumPadEnter -> if (password.isNotEmpty()) onDone(password.toCharArray())
                Key.Escape -> onDismiss()
            }
        }
        true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.vault_import)) },
        text = {
            Column(Modifier.width(420.dp)) {
                PasswordField(password, { password = it }, stringResource(Res.string.vault_backup_password), Modifier.focusRequester(focus))
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(password.toCharArray()) }, enabled = password.isNotEmpty()) { Text(stringResource(Res.string.vault_import)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, error: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth(),
    )
}
