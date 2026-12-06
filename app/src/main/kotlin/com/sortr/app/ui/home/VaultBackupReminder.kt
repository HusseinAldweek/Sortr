package com.sortr.app.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.theme.palette
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.VaultAuth
import com.sortr.domain.repository.VaultRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Whether Home should remind the user to back up the vault. */
enum class VaultReminder { NONE, NEVER_BACKED_UP, OUT_OF_DATE }

/**
 * Uninstalling Sortr deletes the vault, and only an exported backup survives that. So Home
 * reminds once a month when the vault has photos and no backup from the last month.
 */
@HiltViewModel
class VaultBackupReminderViewModel @Inject constructor(
    vault: VaultRepository,
    auth: VaultAuth,
    private val settings: AppSettings,
) : ViewModel() {

    val reminder: StateFlow<VaultReminder> = combine(
        vault.observeItems().map { it.isNotEmpty() },
        auth.lastBackupAt,
        settings.vaultReminderDismissedAt,
    ) { hasItems, lastBackup, dismissed ->
        val now = System.currentTimeMillis()
        when {
            !hasItems -> VaultReminder.NONE
            dismissed != null && now - dismissed < MONTH_MS -> VaultReminder.NONE
            lastBackup == null -> VaultReminder.NEVER_BACKED_UP
            now - lastBackup > MONTH_MS -> VaultReminder.OUT_OF_DATE
            else -> VaultReminder.NONE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultReminder.NONE)

    /** Hides the reminder for a month. */
    fun dismiss() {
        viewModelScope.launch { settings.setVaultReminderDismissedAt(System.currentTimeMillis()) }
    }

    private companion object {
        val MONTH_MS = TimeUnit.DAYS.toMillis(30)
    }
}

@Composable
fun VaultBackupReminderRow(reminder: VaultReminder, onBackUp: () -> Unit, onDismiss: () -> Unit) {
    ListRow(
        title = stringResource(R.string.vault_reminder_title),
        subtitle = stringResource(
            if (reminder == VaultReminder.NEVER_BACKED_UP) R.string.vault_reminder_never else R.string.vault_reminder_old,
        ),
        icon = Icons.Rounded.Shield,
        iconColor = MaterialTheme.palette.indigo,
        onClick = onBackUp,
        showChevron = false,
        trailing = {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, stringResource(R.string.action_not_now), tint = MaterialTheme.colorScheme.outline)
            }
        },
    )
}
