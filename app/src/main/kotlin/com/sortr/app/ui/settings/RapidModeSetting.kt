package com.sortr.app.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.theme.SwipeColors
import com.sortr.domain.repository.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RapidModeViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {

    val enabled: StateFlow<Boolean> = settings.rapidMode.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setEnabled(value: Boolean) {
        viewModelScope.launch { settings.setRapidMode(value) }
    }
}

/** Settings → Sorting → Rapid mode: no card animation, the next photo appears at once. */
@Composable
fun RapidModeRow(viewModel: RapidModeViewModel) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    ListRow(
        title = stringResource(R.string.settings_rapid_mode),
        subtitle = stringResource(R.string.settings_rapid_mode_body),
        icon = Icons.Rounded.Bolt,
        iconColor = SwipeColors.Rapid,
        onClick = { viewModel.setEnabled(!enabled) },
        showChevron = false,
        trailing = {
            Switch(
                checked = enabled,
                onCheckedChange = viewModel::setEnabled,
                colors = SwitchDefaults.colors(checkedTrackColor = SwipeColors.Rapid, checkedBorderColor = SwipeColors.Rapid),
            )
        },
    )
}
