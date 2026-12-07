package com.sortr.app.ui.videos

import android.app.Activity
import android.content.Context
import android.os.BatteryManager
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.sortr.app.R
import com.sortr.app.image.MediaThumbnail
import com.sortr.app.media.DeleteRequestFactory
import com.sortr.app.ui.common.formatBytes
import com.sortr.app.ui.common.formatCount
import com.sortr.app.ui.design.CheckRow
import com.sortr.app.ui.design.EmptyState
import com.sortr.app.ui.design.GroupedCard
import com.sortr.app.ui.design.LargeTitleScaffold
import com.sortr.app.ui.design.ListRow
import com.sortr.app.ui.design.PillButton
import com.sortr.app.ui.design.ScreenPadding
import com.sortr.app.ui.theme.palette
import com.sortr.app.ui.viewer.FullScreenViewer
import com.sortr.app.videos.ShrinkResults
import com.sortr.app.videos.ShrinkScheduler
import com.sortr.app.videos.ShrunkVideo
import com.sortr.domain.media.ShrinkQuality
import com.sortr.domain.media.VideoShrink
import com.sortr.domain.model.Photo
import com.sortr.domain.repository.PhotoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ShrinkViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scheduler: ShrinkScheduler,
) : ViewModel() {

    val running: StateFlow<Boolean> = scheduler.running.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun start(videos: List<Photo>, quality: ShrinkQuality) = scheduler.start(videos.map { it.id }, quality)

    val charging: Boolean
        get() = context.getSystemService(BatteryManager::class.java)?.isCharging ?: true
}

/** Videos in [photos] that Sortr can shrink (gallery videos, not WhatsApp's hidden ones). */
fun shrinkable(photos: List<Photo>): List<Photo> =
    photos.filter { it.isVideo && !it.fromHiddenFolder && it.uri.toUri().authority == MediaStore.AUTHORITY }

/** "Shrink 3 videos": pick a quality, see roughly what it saves, then start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShrinkSheet(
    videos: List<Photo>,
    onStarted: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: ShrinkViewModel = hiltViewModel(),
) {
    var quality by remember { mutableStateOf(ShrinkQuality.HD_1080) }
    val context = LocalContext.current
    fun savingOf(q: ShrinkQuality) = videos.sumOf { VideoShrink.saving(it.sizeBytes, it.durationMs, q) }
    val worth = videos.filter { VideoShrink.worthIt(it.sizeBytes, it.durationMs, quality) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.padding(horizontal = ScreenPadding).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                pluralStringResource(R.plurals.shrink_title, videos.size, formatCount(videos.size)),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                stringResource(R.string.shrink_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(12.dp))
            GroupedCard {
                ShrinkQuality.entries.forEach { option ->
                    val saving = savingOf(option)
                    CheckRow(
                        title = stringResource(if (option == ShrinkQuality.HD_1080) R.string.shrink_quality_1080 else R.string.shrink_quality_720),
                        subtitle = if (saving > 0) stringResource(R.string.shrink_saves, formatBytes(context, saving)) else stringResource(R.string.shrink_saves_nothing),
                        checked = quality == option,
                        onClick = { quality = option },
                    )
                }
            }
            if (!viewModel.charging) {
                ListRow(
                    title = stringResource(R.string.shrink_battery),
                    icon = Icons.Rounded.BatteryAlert,
                    iconColor = MaterialTheme.palette.orange,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (worth.size < videos.size) {
                Text(
                    pluralStringResource(R.plurals.shrink_some_small, videos.size - worth.size, formatCount(videos.size - worth.size)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            PillButton(
                text = stringResource(R.string.shrink_start),
                onClick = {
                    viewModel.start(worth, quality)
                    onStarted()
                },
                enabled = worth.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** One shrunk video with both its gallery entries, when they're still there. */
data class ShrunkPair(val item: ShrunkVideo, val original: Photo, val copy: Photo?)

@HiltViewModel
class ShrunkVideosViewModel @Inject constructor(
    private val results: ShrinkResults,
    private val photos: PhotoRepository,
    private val deleteRequests: DeleteRequestFactory,
) : ViewModel() {

    /** Null while loading. Originals that are already gone drop out of the list by themselves. */
    val pairs: StateFlow<List<ShrunkPair>?> = results.items.map { items ->
        val found = photos.photosByIds(items.flatMap { listOf(it.originalId, it.copyId) }).associateBy { it.id }
        val gone = items.filter { found[it.originalId] == null }
        if (gone.isNotEmpty()) results.remove(gone.map { it.originalId })
        items.mapNotNull { item -> found[item.originalId]?.let { ShrunkPair(item, it, found[item.copyId]) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Android's dialog moving the originals to its Trash (30 days to change your mind). */
    fun trashRequest(pairs: List<ShrunkPair>) = deleteRequests.trash(pairs.map { it.original })

    fun forget(pairs: List<ShrunkPair>) = results.remove(pairs.map { it.item.originalId })
}

/** Home row: how many smaller copies are ready and what removing the originals frees. */
@HiltViewModel
class ShrinkSummaryViewModel @Inject constructor(results: ShrinkResults) : ViewModel() {
    val summary: StateFlow<Pair<Int, Long>> = results.items
        .map { items -> items.size to items.sumOf { it.saved } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0 to 0L)
}

/** "Smaller copies": check the new videos play, then move the originals to the phone's Trash. */
@Composable
fun ShrunkVideosScreen(onBack: () -> Unit, viewModel: ShrunkVideosViewModel = hiltViewModel()) {
    val pairs by viewModel.pairs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var viewing by remember { mutableStateOf<Photo?>(null) }
    val list = pairs.orEmpty()
    val trashLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.forget(list)
    }
    LargeTitleScaffold(
        title = stringResource(R.string.shrunk_title),
        onBack = onBack,
        bottomBar = {
            if (list.isNotEmpty()) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = ScreenPadding, vertical = 8.dp)) {
                    PillButton(
                        text = stringResource(R.string.shrunk_trash_originals, formatBytes(context, list.sumOf { it.item.saved })),
                        onClick = {
                            viewModel.trashRequest(list)?.let { trashLauncher.launch(IntentSenderRequest.Builder(it).build()) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { viewModel.forget(list) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.shrunk_keep_originals))
                    }
                }
            }
        },
    ) { padding ->
        when {
            pairs == null -> CircularProgressIndicator(Modifier.padding(padding).padding(32.dp))
            list.isEmpty() -> Column(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.Compress,
                    iconColor = MaterialTheme.palette.teal,
                    title = stringResource(R.string.shrunk_empty_title),
                    body = stringResource(R.string.shrunk_empty_body),
                )
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, bottom = 24.dp),
                modifier = Modifier.padding(padding),
            ) {
                item {
                    Text(
                        stringResource(R.string.shrunk_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(list, key = { it.item.originalId }) { pair ->
                    GroupedCard(modifier = Modifier.padding(vertical = 4.dp)) {
                        ListRow(
                            title = pair.original.displayName,
                            subtitle = stringResource(
                                R.string.shrunk_sizes,
                                formatBytes(context, pair.item.bytesBefore),
                                formatBytes(context, pair.item.bytesAfter),
                            ),
                            leading = {
                                AsyncImage(
                                    model = MediaThumbnail((pair.copy ?: pair.original).uri.toUri()),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            },
                            value = stringResource(R.string.shrunk_play),
                            onClick = { viewing = pair.copy ?: pair.original },
                        )
                    }
                }
            }
        }
    }
    viewing?.let { photo -> FullScreenViewer(listOf(photo), 0, onDismiss = { viewing = null }) }
}

/** The Home to-do row for [ShrunkVideosScreen]. */
@Composable
fun ShrunkVideosRow(count: Int, saved: Long, onOpen: () -> Unit) {
    val context = LocalContext.current
    ListRow(
        title = pluralStringResource(R.plurals.home_shrunk, count, formatCount(count)),
        subtitle = stringResource(R.string.home_shrunk_body, formatBytes(context, saved)),
        icon = Icons.Rounded.Compress,
        iconColor = MaterialTheme.palette.teal,
        onClick = onOpen,
    )
}

