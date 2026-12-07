package com.sortr.app.ui.settings

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sortr.app.R
import com.sortr.app.diagnostics.ProblemLog
import com.sortr.app.diagnostics.ProblemReport
import com.sortr.app.media.Sharing
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.theme.palette

/** Settings → About → Problem reports, with how many are recorded. */
@Composable
fun ProblemReportsRow(count: Int, onClick: () -> Unit) {
    ListRow(
        title = stringResource(R.string.problems_title),
        icon = Icons.Rounded.BugReport,
        iconColor = MaterialTheme.palette.orange,
        value = if (count == 0) stringResource(R.string.problems_none) else formatCount(count),
        onClick = onClick,
    )
}

/** What's recorded, with Share and Delete. Reports never leave the phone unless shared here. */
@Composable
fun ProblemReportsDialog(reports: List<ProblemReport>, onCleared: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val newest = reports.firstOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.problems_title)) },
        text = {
            Column {
                if (newest == null) {
                    Text(stringResource(R.string.problems_empty))
                } else {
                    Text(pluralStringResource(R.plurals.problems_count, reports.size, formatCount(reports.size)))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(
                            if (newest.crash) R.string.problems_newest_crash else R.string.problems_newest_error,
                            DateUtils.formatDateTime(
                                context,
                                newest.time,
                                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                            ),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(newest.summary, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.problems_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Row {
                if (newest != null) {
                    TextButton(
                        onClick = {
                            ProblemLog.clear(context)
                            onCleared()
                        },
                    ) { Text(stringResource(R.string.problems_delete), color = MaterialTheme.palette.red) }
                    TextButton(
                        onClick = {
                            Sharing.shareText(context, resources.getString(R.string.problems_share_subject), ProblemLog.shareText(context))
                        },
                    ) { Text(stringResource(R.string.action_share)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
            }
        },
    )
}
