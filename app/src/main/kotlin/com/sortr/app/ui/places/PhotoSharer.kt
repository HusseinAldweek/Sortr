package com.sortr.app.ui.places

import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.sortr.app.R
import com.sortr.app.media.LocationFreeCopies
import com.sortr.app.media.ShareItem
import com.sortr.app.media.Sharing
import com.sortr.app.ui.common.formatCount
import com.sortr.domain.model.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sharing that asks first when any of the photos saved where it was taken: leave the location
 * out (copies without it are shared) or include it. Photos without a location share at once.
 */
@Composable
fun rememberPhotoSharer(): (List<Photo>) -> Unit {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<List<Photo>?>(null) }
    var preparing by remember { mutableStateOf(false) }

    asking?.let { photos ->
        val located = photos.count { it.hasLocation }
        AlertDialog(
            onDismissRequest = { if (!preparing) asking = null },
            title = { Text(stringResource(R.string.share_location_title)) },
            text = {
                if (preparing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.share_preparing))
                    }
                } else {
                    val onlyVideo = located == 1 && photos.single { it.hasLocation }.isVideo
                    Text(
                        if (onlyVideo) {
                            stringResource(R.string.share_location_body_video)
                        } else {
                            pluralStringResource(R.plurals.share_location_body, located, formatCount(located))
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !preparing,
                    onClick = {
                        preparing = true
                        scope.launch {
                            val items = withContext(Dispatchers.IO) { LocationFreeCopies.prepare(context, photos) }
                            preparing = false
                            asking = null
                            if (items.size < photos.size) {
                                Toast.makeText(context, resources.getString(R.string.share_failed), Toast.LENGTH_LONG).show()
                            }
                            if (items.isNotEmpty()) Sharing.share(context, items)
                        }
                    },
                ) { Text(stringResource(R.string.share_without_location)) }
            },
            dismissButton = {
                TextButton(
                    enabled = !preparing,
                    onClick = {
                        asking = null
                        Sharing.share(context, photos.map { ShareItem(it.uri.toUri(), it.mimeType) })
                    },
                ) { Text(stringResource(R.string.share_with_location)) }
            },
        )
    }

    return remember {
        { photos: List<Photo> ->
            if (photos.none { it.hasLocation }) {
                Sharing.share(context, photos.map { ShareItem(it.uri.toUri(), it.mimeType) })
            } else {
                asking = photos
            }
        }
    }
}
