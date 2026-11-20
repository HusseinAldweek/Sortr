package com.sortr.app.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sortr.app.R
import com.sortr.app.ui.design.GroupedSection
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.theme.SwipeColors
import com.sortr.app.ui.theme.palette
import com.sortr.domain.repository.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GfModeViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {

    /** The section is only in Settings after the version has been tapped 7 times. */
    val unlocked: StateFlow<Boolean> = settings.gfModeUnlocked.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val enabled: StateFlow<Boolean> = settings.gfModeEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Reveals the section, or hides it again (which also turns GF mode off). Returns the new state. */
    fun toggleUnlocked(): Boolean {
        val now = !unlocked.value
        viewModelScope.launch { settings.setGfModeUnlocked(now) }
        return now
    }

    fun setEnabled(value: Boolean) {
        viewModelScope.launch { settings.setGfModeEnabled(value) }
    }
}

/** GF mode's switch, shown only once revealed. */
@Composable
fun GfModeSection(viewModel: GfModeViewModel) {
    val unlocked by viewModel.unlocked.collectAsStateWithLifecycle()
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    if (!unlocked) return
    val palette = MaterialTheme.palette
    GroupedSection(header = stringResource(R.string.settings_section_gf), footer = stringResource(R.string.settings_gf_footer)) {
        row {
            ListRow(
                title = stringResource(R.string.settings_gf_title),
                subtitle = stringResource(R.string.settings_gf_body),
                icon = Icons.Rounded.Favorite,
                iconColor = SwipeColors.Gf,
                showChevron = false,
                onClick = { viewModel.setEnabled(!enabled) },
                trailing = {
                    Switch(
                        checked = enabled,
                        onCheckedChange = viewModel::setEnabled,
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.green, checkedBorderColor = palette.green),
                    )
                },
            )
        }
    }
}
