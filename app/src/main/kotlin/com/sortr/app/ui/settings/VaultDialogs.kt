package com.sortr.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.sortr.app.R
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.vault.PinFeedback
import com.sortr.app.ui.vault.PinInput
import com.sortr.app.ui.vault.pinFeedbackText
import com.sortr.domain.vault.PinPolicy

const val MIN_BACKUP_PASSWORD = 8

/**
 * Asks for the backup password. With [confirm] (when exporting) it must be typed twice and be
 * at least [MIN_BACKUP_PASSWORD] characters.
 */
@Composable
fun BackupPasswordDialog(
    confirm: Boolean,
    onSubmit: (CharArray) -> Unit,
    onDismiss: () -> Unit,
) {
    val password = rememberTextFieldState()
    val repeat = rememberTextFieldState()
    var visible by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }

    val tooShort = confirm && password.text.length < MIN_BACKUP_PASSWORD
    val mismatch = confirm && !password.text.contentEquals(repeat.text)
    val error = when {
        !showErrors -> null
        tooShort -> pluralStringResource(R.plurals.backup_password_too_short, MIN_BACKUP_PASSWORD, formatCount(MIN_BACKUP_PASSWORD))
        mismatch -> stringResource(R.string.backup_password_mismatch)
        else -> null
    }
    val obfuscation = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden
    val toggle: @Composable () -> Unit = {
        IconButton(onClick = { visible = !visible }) {
            Icon(
                imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = stringResource(if (visible) R.string.backup_hide_password else R.string.backup_show_password),
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (confirm) R.string.backup_password_title else R.string.backup_password_enter_title)) },
        text = {
            Column {
                if (confirm) {
                    Text(stringResource(R.string.backup_password_body), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                }
                OutlinedSecureTextField(
                    state = password,
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    textObfuscationMode = obfuscation,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = toggle,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (confirm) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedSecureTextField(
                        state = repeat,
                        label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                        isError = error != null,
                        textObfuscationMode = obfuscation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (tooShort || mismatch) {
                        showErrors = true
                    } else {
                        onSubmit(password.text.toString().toCharArray())
                    }
                },
                enabled = password.text.isNotEmpty(),
            ) { Text(stringResource(R.string.action_continue)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
fun ChangePinDialog(
    feedback: PinFeedback?,
    busy: Boolean,
    onSubmit: (current: String, new: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val current = rememberTextFieldState()
    val new = rememberTextFieldState()
    val repeat = rememberTextFieldState()
    var showErrors by remember { mutableStateOf(false) }

    val newInvalid = !PinPolicy.isValid(new.text.toString())
    val mismatch = !new.text.contentEquals(repeat.text)
    val localError = when {
        !showErrors -> null
        newInvalid -> stringResource(R.string.vault_pin_invalid)
        mismatch -> stringResource(R.string.vault_pin_mismatch)
        else -> null
    }
    val error = localError ?: pinFeedbackText(feedback)

    @Composable
    fun pinField(state: TextFieldState, label: Int) = OutlinedSecureTextField(
        state = state,
        label = { Text(stringResource(label)) },
        inputTransformation = PinInput,
        textObfuscationMode = TextObfuscationMode.Hidden,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_pin_title)) },
        text = {
            Column {
                pinField(current, R.string.change_pin_current)
                Spacer(Modifier.height(8.dp))
                pinField(new, R.string.change_pin_new)
                Spacer(Modifier.height(8.dp))
                pinField(repeat, R.string.change_pin_confirm)
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (newInvalid || mismatch) showErrors = true else onSubmit(current.text.toString(), new.text.toString())
                },
                enabled = !busy && current.text.isNotEmpty() && new.text.isNotEmpty(),
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/** Blocking progress while a backup is written or read; it can't be dismissed. */
@Composable
fun BackupProgressDialog(progress: BackupProgress) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(if (progress.exporting) R.string.backup_export_title else R.string.backup_import_title)) },
        text = {
            Column {
                val label = when {
                    progress.total == 0 -> stringResource(R.string.backup_preparing)
                    progress.exporting -> stringResource(R.string.backup_exporting, formatCount(progress.done), formatCount(progress.total))
                    else -> stringResource(R.string.backup_importing, formatCount(progress.done), formatCount(progress.total))
                }
                Text(label)
                Spacer(Modifier.height(16.dp))
                if (progress.total == 0) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { progress.done.toFloat() / progress.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {},
    )
}
