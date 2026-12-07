package com.sortr.app.ui.swipe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import com.sortr.app.R
import com.sortr.app.image.cardImageRequest
import com.sortr.app.ui.common.formatBytes
import com.sortr.app.ui.common.formatDate
import com.sortr.app.ui.common.formatDuration
import com.sortr.domain.analysis.CleanCandidate
import com.sortr.domain.analysis.CleanReason
import com.sortr.domain.model.Photo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

private val CardShape = RoundedCornerShape(24.dp)
private val CardBackground = Color(0xFF111111)
private val FlingVelocity = 1200.dp // per second

/** Rapid mode: a flick this long sorts the photo. */
private val RapidFlickDistance = 40.dp
private const val MAX_ROTATION_DEGREES = 12f

/** Lets screen tests find the photo on top, to swipe it. */
const val SWIPE_CARD_TAG = "swipe_card"

/** Position of the top card. One instance per card, so a new card always starts centred. */
@Stable
internal class SwipeCardState {
    val offset = Animatable(Offset.Zero, Offset.VectorConverter)

    /** True once the card is flying off screen. Further input is ignored. */
    var isCommitting by mutableStateOf(false)
        private set

    suspend fun dragTo(position: Offset) {
        if (!isCommitting) offset.snapTo(position)
    }

    suspend fun settle() {
        if (!isCommitting) {
            offset.animateTo(
                targetValue = Offset.Zero,
                animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
            )
        }
    }

    /** Animates the card off screen. Returns false if it was already leaving. */
    suspend fun flyOut(direction: SwipeDirection, cardSize: IntSize): Boolean {
        if (isCommitting) return false
        isCommitting = true
        val start = offset.value
        val farX = cardSize.width * 1.5f
        val farY = cardSize.height * 1.5f
        val target = when (direction) {
            SwipeDirection.RIGHT -> Offset(farX, start.y)
            SwipeDirection.LEFT -> Offset(-farX, start.y)
            SwipeDirection.UP -> Offset(start.x, -farY)
            SwipeDirection.DOWN -> Offset(start.x, farY)
        }
        offset.animateTo(target, tween(durationMillis = 220, easing = FastOutLinearInEasing))
        return true
    }

    /** Rapid mode: the card leaves at once, with no animation. Returns false if it was already leaving. */
    fun leaveNow(): Boolean {
        if (isCommitting) return false
        isCommitting = true
        return true
    }

    /** Rapid mode: back to rest at once, with no spring. */
    suspend fun reset() {
        if (!isCommitting) offset.snapTo(Offset.Zero)
    }

    /** Takes the card off in [direction]: animated normally, instantly in rapid mode. */
    suspend fun leave(direction: SwipeDirection, cardSize: IntSize, rapid: Boolean): Boolean =
        if (rapid) leaveNow() else flyOut(direction, cardSize)
}

/**
 * The top card plus the next one peeking from behind it. Also preloads the [upcoming] photos
 * at card size so swiping never waits on decoding.
 */
@Composable
internal fun SwipeStack(
    current: Photo,
    upcoming: List<Photo>,
    cardState: SwipeCardState,
    cardSize: IntSize,
    mode: SwipeMode,
    rapid: Boolean,
    canCommit: (SwipeChoice) -> Boolean,
    onBlocked: (SwipeChoice) -> Unit,
    onCommit: (Photo, SwipeChoice) -> Unit,
    onOpen: (Photo) -> Unit,
    modifier: Modifier = Modifier,
    /** Quick clean: why a photo is suggested, shown as a chip on its card. */
    reasonOf: (Photo) -> CleanCandidate? = { null },
) {
    val context = LocalPlatformContext.current
    LaunchedEffect(upcoming.map { it.id }, cardSize) {
        if (cardSize == IntSize.Zero) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        upcoming.forEach { loader.enqueue(cardImageRequest(context, it, cardSize)) }
    }
    // Rapid mode has no card movement, so the next card waits at full size, ready to show.
    val restingScale = if (rapid) 1f else 0.92f

    Box(modifier) {
        if (cardSize == IntSize.Zero) return@Box

        upcoming.firstOrNull()?.let { next ->
            key(next.id) {
                PhotoCardContent(
                    photo = next,
                    cardSize = cardSize,
                    instant = rapid,
                    reason = reasonOf(next),
                    modifier = Modifier.graphicsLayer {
                        val o = cardState.offset.value
                        val progress = max(
                            abs(o.x) / (cardSize.width * HORIZONTAL_COMMIT_FRACTION),
                            abs(o.y) / (cardSize.height * VERTICAL_COMMIT_FRACTION),
                        ).coerceIn(0f, 1f)
                        val scale = restingScale + (1f - restingScale) * progress
                        scaleX = scale
                        scaleY = scale
                    },
                )
            }
        }
        key(current.id) {
            SwipeCard(
                photo = current,
                state = cardState,
                cardSize = cardSize,
                mode = mode,
                rapid = rapid,
                canCommit = canCommit,
                onBlocked = onBlocked,
                onCommit = onCommit,
                onOpen = { onOpen(current) },
                reason = reasonOf(current),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(SWIPE_CARD_TAG),
            )
        }
    }
}

@Composable
private fun SwipeCard(
    photo: Photo,
    state: SwipeCardState,
    cardSize: IntSize,
    mode: SwipeMode,
    rapid: Boolean,
    canCommit: (SwipeChoice) -> Boolean,
    onBlocked: (SwipeChoice) -> Unit,
    onCommit: (Photo, SwipeChoice) -> Unit,
    onOpen: () -> Unit,
    reason: CleanCandidate?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val flingVelocity = with(density) { FlingVelocity.toPx() }
    val rapidDistance = with(density) { RapidFlickDistance.toPx() }
    val currentOnCommit by rememberUpdatedState(onCommit)
    val currentCanCommit by rememberUpdatedState(canCommit)
    val currentOnBlocked by rememberUpdatedState(onBlocked)
    val currentMode by rememberUpdatedState(mode)
    val currentRapid by rememberUpdatedState(rapid)
    val directions = SwipeDirection.entries.toSet()
    val width = cardSize.width.toFloat()
    val height = cardSize.height.toFloat()

    val offset = state.offset.value
    val direction = dragDirection(offset.x, offset.y)
    val progress = when {
        direction == null -> 0f
        rapid -> rapidProgress(offset.x, offset.y, rapidDistance)
        else -> dragProgress(offset.x, offset.y, width, height)
    }

    val backToRest: () -> Unit = { scope.launch { if (currentRapid) state.reset() else state.settle() } }
    val commit: (SwipeDirection) -> Unit = { swiped ->
        val choice = currentMode.choiceFor(swiped)
        if (currentCanCommit(choice)) {
            if (currentRapid) {
                // No animation to wait for: sorted the moment the finger lifts.
                if (state.leaveNow()) currentOnCommit(photo, choice)
            } else {
                scope.launch {
                    if (state.flyOut(swiped, cardSize)) currentOnCommit(photo, choice)
                }
            }
        } else {
            backToRest()
            currentOnBlocked(choice)
        }
    }
    val accessibilityActions = ButtonOrder.map { swiped ->
        CustomAccessibilityAction(mode.labelOf(mode.choiceFor(swiped))) {
            commit(swiped)
            true
        }
    }

    Box(
        modifier
            // Before graphicsLayer, so drag positions aren't affected by the card's own movement.
            .pointerInput(photo.id, cardSize) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    // Initial pass: the card sees touches before the tap handler inside it, so a
                    // drag claims them and can never also count as a tap.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    val origin = state.offset.value
                    var dragging = false
                    var moved = Offset.Zero
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // Measured from the press rather than summed from deltas: when the phone
                            // is busy, Android can fold the last moves into the release event.
                            moved = change.position - down.position
                            change.historical.forEach { tracker.addPosition(it.uptimeMillis, it.position) }
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!dragging && moved.getDistance() > touchSlop) dragging = true
                            if (dragging) {
                                change.consume()
                                val target = origin + moved
                                scope.launch { state.dragTo(target) }
                            }
                            if (!change.pressed) break
                        }
                    } catch (e: CancellationException) {
                        backToRest()
                        throw e
                    }
                    // No drag means a tap, which the card's click handler takes care of.
                    if (!dragging) return@awaitEachGesture

                    val end = origin + moved
                    if (currentRapid) {
                        val swiped = resolveRapidSwipe(end.x, end.y, rapidDistance, directions)
                        if (swiped != null) commit(swiped) else backToRest()
                        return@awaitEachGesture
                    }
                    val velocity = tracker.calculateVelocity()
                    val swiped = resolveSwipe(
                        dx = end.x,
                        dy = end.y,
                        velocityX = velocity.x,
                        velocityY = velocity.y,
                        width = width,
                        height = height,
                        flingVelocity = flingVelocity,
                        enabled = directions,
                    )
                    if (swiped != null) commit(swiped) else scope.launch { state.settle() }
                }
            }
            .graphicsLayer {
                // Rapid mode: the card stays put; only the colour hint shows the direction.
                if (!rapid) {
                    translationX = offset.x
                    translationY = offset.y
                    rotationZ = if (width > 0f) offset.x / width * MAX_ROTATION_DEGREES else 0f
                }
            }
            .semantics { customActions = accessibilityActions },
    ) {
        PhotoCardContent(photo = photo, cardSize = cardSize, instant = rapid, onClick = onOpen, reason = reason)
        if (direction != null && progress > 0f) {
            val choice = mode.choiceFor(direction)
            SwipeOverlay(choice, mode.labelOf(choice), progress)
        }
    }
}

@Composable
private fun BoxScope.SwipeOverlay(action: SwipeChoice, label: String, progress: Float) {
    Box(
        Modifier
            .matchParentSize()
            .clip(CardShape)
            .background(action.color.copy(alpha = 0.5f * progress)),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                alpha = progress
                val scale = 0.8f + 0.2f * progress
                scaleX = scale
                scaleY = scale
            }
            .border(3.dp, Color.White, RoundedCornerShape(12.dp))
            .background(action.color, RoundedCornerShape(12.dp))
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        Icon(action.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = label.uppercase(LocalConfiguration.current.locales[0]),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = Color.White,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** The photo itself with its date and size. Used for both the top card and the one behind it. */
@Composable
internal fun PhotoCardContent(
    photo: Photo,
    cardSize: IntSize,
    modifier: Modifier = Modifier,
    instant: Boolean = false,
    onClick: (() -> Unit)? = null,
    reason: CleanCandidate? = null,
) {
    val context = LocalPlatformContext.current
    val request = remember(photo.id, cardSize, instant) { cardImageRequest(context, photo, cardSize, crossfade = !instant) }
    var loadState by remember(photo.id) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClickLabel = stringResource(R.string.swipe_open_full_screen), onClick = onClick)
    } else {
        Modifier
    }

    Card(
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(CardBackground)
                .then(clickModifier),
        ) {
            AsyncImage(
                model = request,
                contentDescription = if (photo.isVideo) {
                    stringResource(R.string.swipe_video_description, formatDate(photo.dateTaken), formatDuration(photo.durationMs ?: 0))
                } else {
                    stringResource(R.string.swipe_card_description, formatDate(photo.dateTaken))
                },
                contentScale = ContentScale.Fit,
                onState = { loadState = it },
                modifier = Modifier.fillMaxSize(),
            )
            when (loadState) {
                is AsyncImagePainter.State.Loading -> CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
                is AsyncImagePainter.State.Error -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.swipe_image_error), color = Color.White)
                }
                is AsyncImagePainter.State.Success -> if (photo.isVideo) {
                    // Tapping the card plays the video full screen.
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(76.dp)
                            .background(Color.Black.copy(alpha = 0.4f), CircleShape)
                            .padding(14.dp),
                    )
                }
                else -> Unit
            }
            CardDetails(photo, Modifier.align(Alignment.BottomCenter))
            if (reason != null) ReasonChip(reason, Modifier.align(Alignment.TopStart).padding(14.dp))
        }
    }
}

/** Why Quick clean suggests this photo: "Blurry", "Exact copy", "1.2 GB video"… */
@Composable
private fun ReasonChip(reason: CleanCandidate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val text = when (reason.reason) {
        CleanReason.EXACT_COPY -> stringResource(R.string.clean_reason_copy)
        CleanReason.BLURRY -> stringResource(R.string.clean_reason_blurry)
        CleanReason.OLD_SCREENSHOT -> stringResource(R.string.clean_reason_screenshot)
        CleanReason.BIG_VIDEO -> stringResource(R.string.clean_reason_video, formatBytes(context, reason.sizeBytes))
        CleanReason.SIMILAR -> stringResource(R.string.clean_reason_similar)
        CleanReason.OLD_WHATSAPP -> stringResource(R.string.clean_reason_whatsapp)
    }
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun CardDetails(photo: Photo, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
            .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 16.dp),
    ) {
        val details = stringResource(
            R.string.swipe_card_details,
            formatDate(photo.dateTaken),
            formatBytes(context, photo.sizeBytes),
        )
        Text(
            text = photo.durationMs?.let { stringResource(R.string.count_with_review, details, formatDuration(it)) } ?: details,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
