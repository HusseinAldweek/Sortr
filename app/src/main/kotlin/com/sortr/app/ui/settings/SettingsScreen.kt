package com.sortr.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FaceRetouchingOff
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sortr.app.R
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.goal.GoalSettingsSection
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.common.formatDate
import com.sortr.app.ui.design.GroupedSection
import com.sortr.app.ui.design.IconBadge
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.design.ScreenPadding
import com.sortr.app.ui.design.ValueSlider
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.vault.VaultAuthDialog
import com.sortr.app.ui.whatsapp.WhatsAppSettingsSection
import com.sortr.domain.model.FaceModelState
import com.sortr.domain.model.VaultBackupException
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Vault actions that need the PIN or fingerprint first. */
private enum class VaultAction { EXPORT, IMPORT }

@Composable
fun SettingsScreen(
    startBackup: Boolean,
    onBack: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenSwipeSetups: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    gfViewModel: GfModeViewModel = hiltViewModel(),
    rapidViewModel: RapidModeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val pinFeedback by viewModel.pinFeedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmRescan by rememberSaveable { mutableStateOf(false) }
    var authFor by rememberSaveable { mutableStateOf<VaultAction?>(null) }
    var askExportPassword by rememberSaveable { mutableStateOf(false) }
    var importUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var changingPin by rememberSaveable { mutableStateOf(false) }
    var pinBusy by remember { mutableStateOf(false) }
    var startBackupHandled by rememberSaveable { mutableStateOf(false) }
    // Tapping the version 7 times in a row reveals (or hides) GF mode.
    var versionTaps by remember { mutableIntStateOf(0) }
    var lastVersionTap by remember { mutableLongStateOf(0L) }
    fun onVersionTapped() {
        val now = System.currentTimeMillis()
        versionTaps = if (now - lastVersionTap < SECRET_TAP_GAP_MS) versionTaps + 1 else 1
        lastVersionTap = now
        if (versionTaps >= SECRET_TAPS) {
            versionTaps = 0
            val revealed = gfViewModel.toggleUnlocked()
            scope.launch {
                snackbarHostState.showSnackbar(resources.getString(if (revealed) R.string.gf_unlocked else R.string.gf_hidden))
            }
        }
    }

    // Read when Settings opens and after deleting; they only change when something goes wrong.
    var problemReports by remember { mutableStateOf(ProblemLog.reports(context)) }
    var showProblems by remember { mutableStateOf(false) }
    var showWhatsNew by remember { mutableStateOf(false) }

    // "0.9.0 (2)": the name, then the build number, which goes up with every build.
    val versionName = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrNull().orEmpty()
    }

    val createBackupFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri -> if (uri != null) viewModel.export(uri) else viewModel.cancelExport() }

    val openBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri = uri
    }

    fun proceed(action: VaultAction) {
        when (action) {
            VaultAction.EXPORT -> askExportPassword = true
            VaultAction.IMPORT -> {
                viewModel.expectPickerTrip()
                openBackupFile.launch(arrayOf("*/*"))
            }
        }
    }

    fun begin(action: VaultAction) {
        scope.launch {
            if (action == VaultAction.EXPORT && viewModel.isVaultEmpty()) {
                viewModel.onVaultEmpty()
            } else if (viewModel.isVaultUnlocked) {
                proceed(action)
            } else {
                authFor = action
            }
        }
    }

    LaunchedEffect(startBackup, state.vaultSetUp) {
        if (startBackup && state.vaultSetUp && !startBackupHandled) {
            startBackupHandled = true
            begin(VaultAction.EXPORT)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                SettingsEvent.ResetDone -> resources.getString(R.string.settings_reset_done)
                SettingsEvent.VaultEmpty -> resources.getString(R.string.backup_vault_empty)
                is SettingsEvent.ExportDone ->
                    resources.getQuantityString(R.plurals.backup_export_done, event.count, formatCount(event.count))
                SettingsEvent.ExportFailed -> resources.getString(R.string.backup_export_failed)
                is SettingsEvent.ImportDone -> {
                    val imported = resources.getQuantityString(R.plurals.backup_import_done, event.imported, formatCount(event.imported))
                    if (event.skipped == 0) {
                        imported
                    } else {
                        val skipped = resources.getQuantityString(R.plurals.backup_import_skipped, event.skipped, formatCount(event.skipped))
                        resources.getString(R.string.backup_import_summary, imported, skipped)
                    }
                }
                is SettingsEvent.ImportFailed -> resources.getString(
                    when (event.reason) {
                        VaultBackupException.Reason.WRONG_PASSWORD -> R.string.backup_wrong_password
                        VaultBackupException.Reason.NOT_A_BACKUP -> R.string.backup_not_a_backup
                        VaultBackupException.Reason.DAMAGED -> R.string.backup_damaged
                        VaultBackupException.Reason.UNSUPPORTED_VERSION -> R.string.backup_unsupported
                        null -> R.string.backup_import_failed
                    },
                )
                SettingsEvent.PinChanged -> resources.getString(R.string.change_pin_done)
                SettingsEvent.Regrouped -> resources.getString(R.string.settings_people_regrouped)
                SettingsEvent.RescanStarted -> resources.getString(R.string.settings_rescan_started)
            }
            scope.launch { snackbarHostState.showSnackbar(message) }
        }
    }

    LargeTitleScaffold(
        title = stringResource(R.string.settings_title),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val palette = MaterialTheme.palette
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = ScreenPadding, end = ScreenPadding, bottom = 32.dp),
        ) {
            GroupedSection(
                header = stringResource(R.string.settings_section_sorting),
                footer = stringResource(R.string.settings_reset_reviewed_body),
            ) {
                row { RapidModeRow(rapidViewModel) }
                row {
                    ListRow(
                        title = stringResource(R.string.setups_title),
                        subtitle = stringResource(R.string.setups_row_body),
                        icon = Icons.Rounded.Tune,
                        iconColor = palette.purple,
                        onClick = onOpenSwipeSetups,
                    )
                }
                row {
                    ListRow(
                        title = stringResource(R.string.settings_reset_reviewed),
                        icon = Icons.Rounded.RestartAlt,
                        iconColor = palette.blue,
                        onClick = { confirmReset = true },
                    )
                }
            }

            ProgressBackupSection(snackbarHostState = snackbarHostState)

            GoalSettingsSection(snackbarHostState = snackbarHostState)

            WhatsAppSettingsSection(snackbarHostState = snackbarHostState)

            PeopleSettings(
                state = state,
                onThresholdChosen = viewModel::setFaceThreshold,
                onChargingChanged = viewModel::setScanOnlyWhileCharging,
                onSmallFacesChanged = viewModel::setIncludeSmallFaces,
                onRescan = { confirmRescan = true },
            )

            GroupedSection(header = stringResource(R.string.settings_section_vault)) {
                if (!state.vaultSetUp) {
                    row {
                        ListRow(
                            title = stringResource(R.string.settings_vault_set_up),
                            subtitle = stringResource(R.string.settings_vault_set_up_body),
                            icon = Icons.Rounded.Lock,
                            iconColor = palette.indigo,
                            onClick = onOpenVault,
                        )
                    }
                } else {
                    row {
                        ListRow(
                            title = stringResource(R.string.settings_change_pin),
                            icon = Icons.Rounded.Password,
                            iconColor = palette.gray,
                            onClick = {
                                viewModel.clearPinFeedback()
                                changingPin = true
                            },
                        )
                    }
                    row {
                        ListRow(
                            title = stringResource(R.string.settings_export_backup),
                            subtitle = state.lastBackupAt?.let { stringResource(R.string.settings_last_backup, formatDate(it)) }
                                ?: stringResource(R.string.settings_never_backed_up),
                            icon = Icons.Rounded.Backup,
                            iconColor = palette.blue,
                            onClick = { begin(VaultAction.EXPORT) },
                        )
                    }
                    row {
                        ListRow(
                            title = stringResource(R.string.settings_import_backup),
                            subtitle = stringResource(R.string.settings_import_backup_body),
                            icon = Icons.Rounded.Download,
                            iconColor = palette.green,
                            onClick = { begin(VaultAction.IMPORT) },
                        )
                    }
                }
            }

            GfModeSection(gfViewModel)

            GroupedSection(header = stringResource(R.string.settings_section_about)) {
                row {
                    ListRow(
                        title = stringResource(R.string.settings_privacy_title),
                        subtitle = stringResource(R.string.settings_privacy_body),
                        icon = Icons.Rounded.CloudOff,
                        iconColor = palette.teal,
                    )
                }
                row {
                    ListRow(
                        title = stringResource(R.string.app_name),
                        icon = Icons.Rounded.Info,
                        iconColor = palette.gray,
                        value = stringResource(R.string.settings_version, versionName),
                        showChevron = false,
                        onClick = ::onVersionTapped,
                    )
                }
                row {
                    WhatsNewRow(onClick = { showWhatsNew = true })
                }
                row {
                    ListRow(
                        title = stringResource(R.string.places_credit_title),
                        subtitle = stringResource(R.string.places_credit_body),
                        icon = Icons.Rounded.Place,
                        iconColor = palette.green,
                    )
                }
                row {
                    ProblemReportsRow(count = problemReports.size, onClick = {
                        problemReports = ProblemLog.reports(context)
                        showProblems = true
                    })
                }
            }
        }
    }

    if (showWhatsNew) {
        WhatsNewDialog(onDismiss = { showWhatsNew = false })
    }

    if (showProblems) {
        ProblemReportsDialog(
            reports = problemReports,
            onCleared = { problemReports = emptyList() },
            onDismiss = { showProblems = false },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.settings_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_reset_reviewed_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        viewModel.resetReviewed()
                    },
                ) { Text(stringResource(R.string.settings_reset_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (confirmRescan) {
        AlertDialog(
            onDismissRequest = { confirmRescan = false },
            title = { Text(stringResource(R.string.settings_rescan_confirm_title)) },
            text = { Text(stringResource(R.string.settings_rescan_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRescan = false
                        viewModel.rescanFaces()
                    },
                ) { Text(stringResource(R.string.settings_rescan_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRescan = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    authFor?.let { action ->
        VaultAuthDialog(
            onAuthenticated = {
                authFor = null
                proceed(action)
            },
            onDismiss = { authFor = null },
        )
    }

    if (askExportPassword) {
        BackupPasswordDialog(
            confirm = true,
            onSubmit = { password ->
                askExportPassword = false
                viewModel.setExportPassword(password)
                viewModel.expectPickerTrip()
                createBackupFile.launch("sortr-vault-${LocalDate.now()}.sortrvault")
            },
            onDismiss = { askExportPassword = false },
        )
    }

    importUri?.let { uri ->
        BackupPasswordDialog(
            confirm = false,
            onSubmit = { password ->
                importUri = null
                viewModel.import(uri, password)
            },
            onDismiss = { importUri = null },
        )
    }

    if (changingPin) {
        ChangePinDialog(
            feedback = pinFeedback,
            busy = pinBusy,
            onSubmit = { current, new ->
                pinBusy = true
                viewModel.changePin(current, new) { changed ->
                    pinBusy = false
                    if (changed) changingPin = false
                }
            },
            onDismiss = { changingPin = false },
        )
    }

    progress?.let { BackupProgressDialog(it) }
}

@Composable
private fun PeopleSettings(
    state: SettingsUiState,
    onThresholdChosen: (Float) -> Unit,
    onChargingChanged: (Boolean) -> Unit,
    onSmallFacesChanged: (Boolean) -> Unit,
    onRescan: () -> Unit,
) {
    val palette = MaterialTheme.palette
    val header = stringResource(R.string.settings_section_people)
    when (state.faceModelState) {
        FaceModelState.MISSING, FaceModelState.UNSUPPORTED -> {
            GroupedSection(header = header) {
                row {
                    ListRow(
                        title = stringResource(R.string.settings_faces_off),
                        subtitle = stringResource(
                            if (state.faceModelState == FaceModelState.MISSING) R.string.face_model_missing else R.string.face_model_unsupported,
                        ),
                        icon = Icons.Rounded.FaceRetouchingOff,
                        iconColor = palette.gray,
                    )
                }
            }
            return
        }
        FaceModelState.READY -> Unit
    }

    // Moves freely while dragging; people are regrouped once the finger lifts.
    var threshold by remember(state.faceThreshold) { mutableFloatStateOf(state.faceThreshold) }
    GroupedSection(header = header) {
        row {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Tune, palette.purple)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(R.string.settings_face_strictness), style = MaterialTheme.typography.bodyLarge)
                }
                Text(
                    stringResource(R.string.settings_face_strictness_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                ValueSlider(
                    value = threshold,
                    onValueChange = { threshold = it },
                    onValueChangeFinished = { if (threshold != state.faceThreshold) onThresholdChosen(threshold) },
                    valueRange = STRICTNESS_MIN..STRICTNESS_MAX,
                    steps = STRICTNESS_STEPS,
                    enabled = !state.regrouping,
                    // At the ends the handle sits near the screen edge, where a drag would
                    // otherwise trigger the system back gesture.
                    modifier = Modifier.systemGestureExclusion(),
                )
                Row {
                    Text(
                        stringResource(R.string.settings_face_strictness_looser),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.settings_face_strictness_stricter),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        row {
            ListRow(
                title = stringResource(R.string.settings_scan_charging),
                subtitle = stringResource(R.string.settings_scan_charging_body),
                icon = Icons.Rounded.BatteryChargingFull,
                iconColor = palette.green,
                onClick = { onChargingChanged(!state.scanOnlyWhileCharging) },
                showChevron = false,
                trailing = {
                    Switch(
                        checked = state.scanOnlyWhileCharging,
                        onCheckedChange = onChargingChanged,
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.green, checkedBorderColor = palette.green),
                    )
                },
            )
        }
        row {
            ListRow(
                title = stringResource(R.string.settings_small_faces),
                subtitle = stringResource(R.string.settings_small_faces_body),
                icon = Icons.Rounded.Groups,
                iconColor = palette.indigo,
                onClick = { onSmallFacesChanged(!state.includeSmallFaces) },
                showChevron = false,
                trailing = {
                    Switch(
                        checked = state.includeSmallFaces,
                        onCheckedChange = onSmallFacesChanged,
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.green, checkedBorderColor = palette.green),
                    )
                },
            )
        }
        row {
            ListRow(
                title = stringResource(R.string.settings_rescan),
                subtitle = stringResource(R.string.settings_rescan_body),
                icon = Icons.Rounded.Refresh,
                iconColor = palette.orange,
                onClick = onRescan,
            )
        }
    }
}

private const val SECRET_TAPS = 7
private const val SECRET_TAP_GAP_MS = 800L

private const val STRICTNESS_MIN = 0.45f
private const val STRICTNESS_MAX = 0.8f
/** 0.05 apart: 0.45, 0.50, … 0.80. */
private const val STRICTNESS_STEPS = 6
