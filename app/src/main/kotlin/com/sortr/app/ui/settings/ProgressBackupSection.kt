package com.sortr.app.ui.settings

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.backup.AutoBackup
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.faces.FaceScanScheduler
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.GroupedSection
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.theme.palette
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.ProgressFileException
import com.sortr.domain.repository.ProgressImportResult
import com.sortr.domain.repository.SortingProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

sealed interface ProgressEvent {
    data class Saved(val count: Int) : ProgressEvent
    data class Restored(val result: ProgressImportResult) : ProgressEvent
    data object NotAProgressFile : ProgressEvent
    data object Failed : ProgressEvent
    data object AutoBackupOff : ProgressEvent
}

/** The weekly automatic backup, for its Settings rows. */
data class AutoBackupState(
    val on: Boolean = false,
    /** Null when the folder can't be reached any more. */
    val folderName: String? = null,
    val lastAt: Long? = null,
)

@HiltViewModel
class ProgressBackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val progress: SortingProgress,
    private val autoBackup: AutoBackup,
    private val faceScan: FaceScanScheduler,
    settings: AppSettings,
) : ViewModel() {

    val auto: StateFlow<AutoBackupState> = combine(settings.autoBackupFolder, settings.lastAutoBackupAt) { folder, last ->
        if (folder == null) AutoBackupState() else AutoBackupState(on = true, folderName = autoBackup.folderName(folder.toUri()), lastAt = last)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoBackupState())

    /** Turns automatic backup on with the folder just picked, and writes the first copy. */
    fun chooseAutoFolder(folder: Uri) = run {
        autoBackup.setFolder(folder)
        ProgressEvent.Saved(autoBackup.backUpNow() ?: 0)
    }

    fun turnOffAuto() = run {
        autoBackup.setFolder(null)
        ProgressEvent.AutoBackupOff
    }

    fun backUpNow() = run { ProgressEvent.Saved(autoBackup.backUpNow() ?: 0) }

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = Channel<ProgressEvent>(Channel.BUFFERED)
    val events: Flow<ProgressEvent> = _events.receiveAsFlow()

    fun save(uri: Uri) = run {
        val count = withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { progress.export(it) } ?: throw IOException("Couldn't write $uri")
        }
        ProgressEvent.Saved(count)
    }

    fun restore(uri: Uri) = run {
        val result = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { progress.import(it) } ?: throw IOException("Couldn't read $uri")
        }
        // People whose photos aren't scanned yet are named once the scan reaches them.
        if (result.peopleWaiting > 0) faceScan.schedule()
        ProgressEvent.Restored(result)
    }

    private fun run(block: suspend () -> ProgressEvent) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val event = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProgressFileException) {
                Log.w(TAG, "Not a progress file", e)
                ProgressEvent.NotAProgressFile
            } catch (e: Exception) {
                ProblemLog.warn(TAG, "Saving or restoring progress failed", e)
                ProgressEvent.Failed
            } finally {
                _busy.value = false
            }
            _events.send(event)
        }
    }

    private companion object {
        const val TAG = "SortingProgress"
    }
}

/** Settings rows to save sorting progress to a file and bring it back after reinstalling. */
@Composable
fun ProgressBackupSection(snackbarHostState: SnackbarHostState, viewModel: ProgressBackupViewModel = hiltViewModel()) {
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val auto by viewModel.auto.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val palette = MaterialTheme.palette

    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.save(uri)
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.restore(uri)
    }
    val pickAutoFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.chooseAutoFolder(uri)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is ProgressEvent.Saved -> resources.getQuantityString(R.plurals.progress_saved, event.count, formatCount(event.count))
                is ProgressEvent.Restored -> buildString {
                    val result = event.result
                    append(resources.getQuantityString(R.plurals.progress_restored, result.restored, formatCount(result.restored)))
                    if (result.notFound > 0) {
                        append(' ')
                        append(resources.getQuantityString(R.plurals.progress_not_found, result.notFound, formatCount(result.notFound)))
                    }
                    if (result.people > 0) {
                        append(' ')
                        append(resources.getQuantityString(R.plurals.progress_people_restored, result.people, formatCount(result.people)))
                    }
                    if (result.peopleWaiting > 0) {
                        append(' ')
                        append(resources.getQuantityString(R.plurals.progress_people_waiting, result.peopleWaiting, formatCount(result.peopleWaiting)))
                    }
                }
                ProgressEvent.NotAProgressFile -> resources.getString(R.string.progress_not_a_file)
                ProgressEvent.Failed -> resources.getString(R.string.progress_failed)
                ProgressEvent.AutoBackupOff -> resources.getString(R.string.progress_auto_turned_off)
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    GroupedSection(header = stringResource(R.string.progress_section), footer = stringResource(R.string.progress_footer)) {
        row {
            ListRow(
                title = stringResource(R.string.progress_save),
                icon = Icons.Rounded.SaveAlt,
                iconColor = palette.blue,
                onClick = if (busy) null else ({ createFile.launch("sortr-progress-${LocalDate.now()}.json") }),
                trailing = if (busy) {
                    { CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
        row {
            ListRow(
                title = stringResource(R.string.progress_restore),
                icon = Icons.Rounded.Restore,
                iconColor = palette.green,
                onClick = if (busy) null else ({ openFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }),
            )
        }
        row {
            ListRow(
                title = stringResource(R.string.progress_auto),
                subtitle = when {
                    !auto.on -> stringResource(R.string.progress_auto_off)
                    auto.folderName == null -> stringResource(R.string.progress_auto_lost)
                    auto.lastAt != null -> stringResource(
                        R.string.progress_auto_last,
                        auto.folderName!!,
                        if (System.currentTimeMillis() - auto.lastAt!! < DateUtils.MINUTE_IN_MILLIS) {
                            stringResource(R.string.time_just_now)
                        } else {
                            DateUtils.getRelativeTimeSpanString(auto.lastAt!!, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
                        },
                    )
                    else -> stringResource(R.string.progress_auto_on, auto.folderName!!)
                },
                icon = Icons.Rounded.EventRepeat,
                iconColor = palette.teal,
                onClick = when {
                    busy -> null
                    !auto.on || auto.folderName == null -> ({ pickAutoFolder.launch(null) })
                    else -> viewModel::turnOffAuto
                },
                showChevron = false,
                trailing = {
                    Switch(
                        checked = auto.on && auto.folderName != null,
                        enabled = !busy,
                        onCheckedChange = { on -> if (on) pickAutoFolder.launch(null) else viewModel.turnOffAuto() },
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.teal, checkedBorderColor = palette.teal),
                    )
                },
            )
        }
        if (auto.on && auto.folderName != null) {
            row {
                ListRow(
                    title = stringResource(R.string.progress_auto_now),
                    icon = Icons.Rounded.Backup,
                    iconColor = palette.blue,
                    onClick = if (busy) null else viewModel::backUpNow,
                )
            }
        }
    }
}
