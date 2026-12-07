package com.sortr.app.ui.viewer

import android.content.Context
import android.graphics.Color as AndroidColor
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sortr.app.R
import com.sortr.app.ui.design.ValueSlider
import kotlinx.coroutines.delay

/**
 * Plays a video with Media3 (local files only; Sortr has no network access). Tap to show or
 * hide the controls: play/pause, a seek bar you can drag, the time, and mute.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    mediaItem: MediaItem,
    modifier: Modifier = Modifier,
    buildPlayer: (Context) -> ExoPlayer = { ExoPlayer.Builder(it).build() },
) {
    val context = LocalContext.current
    val player = remember(mediaItem) {
        buildPlayer(context).apply {
            setMediaItem(mediaItem)
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    var playing by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    var showControls by remember { mutableStateOf(true) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(state: Int) {
                ended = state == Player.STATE_ENDED
                if (ended) showControls = true
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player) {
        while (true) {
            if (scrub == null) position = player.currentPosition
            duration = player.duration.takeIf { it > 0 } ?: 0L
            delay(PROGRESS_TICK_MS)
        }
    }
    // Controls fade away while the video plays, like the phone's own player.
    LaunchedEffect(showControls, playing, scrub) {
        if (showControls && playing && scrub == null) {
            delay(HIDE_CONTROLS_MS)
            showControls = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }

    fun togglePlay() {
        when {
            ended -> {
                player.seekTo(0)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
    }

    Box(modifier.pointerInput(player) { detectTapGestures { showControls = !showControls } }) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                    setKeepContentOnPlayerReset(true)
                    this.player = player
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (failed) {
            Text(
                text = stringResource(R.string.viewer_video_error),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
            )
            return@Box
        }
        AnimatedVisibility(
            visible = showControls || !playing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                onClick = ::togglePlay,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier.size(72.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            ended -> Icons.Rounded.Replay
                            playing -> Icons.Rounded.Pause
                            else -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = stringResource(
                            when {
                                ended -> R.string.viewer_video_replay
                                playing -> R.string.viewer_video_pause
                                else -> R.string.viewer_video_play
                            },
                        ),
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showControls || !playing,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .safeDrawingPadding()
                .padding(start = 12.dp, end = 4.dp, bottom = 64.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                    .padding(start = 12.dp),
            ) {
                // The player can report a little past the end; never show more than the length.
                val shown = (scrub?.let { (it * duration).toLong() } ?: position).let { if (duration > 0) it.coerceAtMost(duration) else it }
                Text(formatClock(shown), color = Color.White, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(8.dp))
                ValueSlider(
                    value = if (duration > 0) (shown.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                    onValueChange = { scrub = it },
                    onValueChangeFinished = {
                        scrub?.let { player.seekTo((it * duration).toLong()) }
                        scrub = null
                    },
                    enabled = duration > 0,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(formatClock(duration), color = Color.White, style = MaterialTheme.typography.labelMedium)
                IconButton(onClick = {
                    muted = !muted
                    player.volume = if (muted) 0f else 1f
                }) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(if (muted) R.string.viewer_video_unmute else R.string.viewer_video_mute),
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

/** 0:07, 12:34 or 1:02:03. */
internal fun formatClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private const val PROGRESS_TICK_MS = 200L
private const val HIDE_CONTROLS_MS = 3_000L
