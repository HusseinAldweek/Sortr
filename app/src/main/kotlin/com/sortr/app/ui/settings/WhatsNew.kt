package com.sortr.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sortr.app.R
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.theme.palette

/** What changed in this version, newest work first. */
private val WHATS_NEW = listOf(
    R.string.whats_new_1,
    R.string.whats_new_2,
    R.string.whats_new_3,
    R.string.whats_new_4,
    R.string.whats_new_5,
    R.string.whats_new_6,
    R.string.whats_new_7,
    R.string.whats_new_8,
)

/** Settings → About → What's new. */
@Composable
fun WhatsNewRow(onClick: () -> Unit) {
    ListRow(
        title = stringResource(R.string.whats_new_title),
        subtitle = stringResource(R.string.whats_new_body),
        icon = Icons.Rounded.NewReleases,
        iconColor = MaterialTheme.palette.pink,
        onClick = onClick,
    )
}

@Composable
fun WhatsNewDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.whats_new_dialog_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                WHATS_NEW.forEach { item ->
                    Row {
                        Text("•", color = MaterialTheme.palette.pink)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(item), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        },
    )
}
