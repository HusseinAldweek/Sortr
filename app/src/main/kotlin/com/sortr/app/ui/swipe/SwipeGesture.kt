package com.sortr.app.ui.swipe

import kotlin.math.abs

/** Which way a card is swiped. What that does depends on the [SwipeMode]. */
enum class SwipeDirection { RIGHT, LEFT, UP, DOWN }

/** How far a card must be dragged, as a fraction of its size, before letting go commits. */
internal const val HORIZONTAL_COMMIT_FRACTION = 0.28f
internal const val VERTICAL_COMMIT_FRACTION = 0.18f

/** A quick flick commits early, but only once the card has moved at least this far. */
internal const val FLING_MIN_FRACTION = 0.05f

/** The direction a card is being dragged in, by whichever axis dominates. Null at rest. */
internal fun dragDirection(dx: Float, dy: Float): SwipeDirection? = when {
    dx == 0f && dy == 0f -> null
    abs(dx) >= abs(dy) -> if (dx > 0f) SwipeDirection.RIGHT else SwipeDirection.LEFT
    else -> if (dy < 0f) SwipeDirection.UP else SwipeDirection.DOWN
}

/** 0 at rest, 1 once the drag is far enough to commit on release. Drives the overlay. */
internal fun dragProgress(dx: Float, dy: Float, width: Float, height: Float): Float {
    if (width <= 0f || height <= 0f) return 0f
    val progress = when (dragDirection(dx, dy)) {
        SwipeDirection.RIGHT, SwipeDirection.LEFT -> abs(dx) / (width * HORIZONTAL_COMMIT_FRACTION)
        SwipeDirection.UP, SwipeDirection.DOWN -> abs(dy) / (height * VERTICAL_COMMIT_FRACTION)
        null -> 0f
    }
    return progress.coerceIn(0f, 1f)
}

/** How far the finger moves along the dominant axis, in pixels. */
private fun axisDistance(dx: Float, dy: Float): Float = if (abs(dx) >= abs(dy)) abs(dx) else abs(dy)

/**
 * Rapid mode: the card doesn't move, and a short flick of at least [minDistance] pixels in any
 * direction commits on release. Null means nothing happens.
 */
internal fun resolveRapidSwipe(dx: Float, dy: Float, minDistance: Float, enabled: Set<SwipeDirection>): SwipeDirection? {
    if (minDistance <= 0f) return null
    val direction = dragDirection(dx, dy) ?: return null
    if (direction !in enabled) return null
    return direction.takeIf { axisDistance(dx, dy) >= minDistance }
}

/** Rapid mode's overlay: 0 at rest, 1 once the flick is long enough to commit. */
internal fun rapidProgress(dx: Float, dy: Float, minDistance: Float): Float {
    if (minDistance <= 0f || dragDirection(dx, dy) == null) return 0f
    return (axisDistance(dx, dy) / minDistance).coerceIn(0f, 1f)
}

/**
 * The direction a released drag commits to, or null if the card should spring back.
 * Velocities are in pixels per second, positive right and down.
 */
internal fun resolveSwipe(
    dx: Float,
    dy: Float,
    velocityX: Float,
    velocityY: Float,
    width: Float,
    height: Float,
    flingVelocity: Float,
    enabled: Set<SwipeDirection>,
): SwipeDirection? {
    if (width <= 0f || height <= 0f) return null
    val direction = dragDirection(dx, dy) ?: return null
    if (direction !in enabled) return null

    // Distance and speed along the chosen direction, positive when moving that way.
    val distance: Float
    val speed: Float
    val commitDistance: Float
    val size: Float
    when (direction) {
        SwipeDirection.RIGHT -> { distance = dx; speed = velocityX; size = width; commitDistance = width * HORIZONTAL_COMMIT_FRACTION }
        SwipeDirection.LEFT -> { distance = -dx; speed = -velocityX; size = width; commitDistance = width * HORIZONTAL_COMMIT_FRACTION }
        SwipeDirection.UP -> { distance = -dy; speed = -velocityY; size = height; commitDistance = height * VERTICAL_COMMIT_FRACTION }
        SwipeDirection.DOWN -> { distance = dy; speed = velocityY; size = height; commitDistance = height * VERTICAL_COMMIT_FRACTION }
    }
    val farEnough = distance >= commitDistance
    val flung = speed >= flingVelocity && distance >= size * FLING_MIN_FRACTION
    return direction.takeIf { farEnough || flung }
}
