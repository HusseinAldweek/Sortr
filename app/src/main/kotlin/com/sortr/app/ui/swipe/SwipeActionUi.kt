package com.sortr.app.ui.swipe

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.sortr.app.R
import com.sortr.app.ui.theme.SwipeColors
import com.sortr.app.ui.theme.palette
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SetupStep
import com.sortr.domain.model.SwipeAction
import com.sortr.domain.model.SwipeSetup

/** What a swipe does: one of the four usual decisions, GF mode's, or a custom setup's. */
enum class SwipeChoice(val action: SwipeAction) {
    KEEP(SwipeAction.KEEP),
    DELETE(SwipeAction.DELETE),
    PRIVATE(SwipeAction.PRIVATE),
    SKIP(SwipeAction.SKIP),

    /** Keep, and move into the My GF album. */
    GF(SwipeAction.KEEP),

    /** Keep where it is, in the general gallery. */
    GENERAL(SwipeAction.KEEP),

    /** Keep, and move into an album the user picks. */
    WHERE_TO(SwipeAction.KEEP),

    /** Keep, and mark as a favorite in Android. */
    FAVORITE(SwipeAction.KEEP),

    // Keep, and move into the album a custom setup gave that direction.
    MOVE_RIGHT(SwipeAction.KEEP),
    MOVE_LEFT(SwipeAction.KEEP),
    MOVE_UP(SwipeAction.KEEP),
    MOVE_DOWN(SwipeAction.KEEP),
    ;

    val isMove: Boolean get() = this in MOVES

    companion object {
        private val MOVES = setOf(MOVE_RIGHT, MOVE_LEFT, MOVE_UP, MOVE_DOWN)

        fun moveFor(direction: SwipeDirection): SwipeChoice = when (direction) {
            SwipeDirection.RIGHT -> MOVE_RIGHT
            SwipeDirection.LEFT -> MOVE_LEFT
            SwipeDirection.UP -> MOVE_UP
            SwipeDirection.DOWN -> MOVE_DOWN
        }
    }
}

/**
 * Which choice each direction makes: the built-in [NORMAL] and [GF] modes, or one made from
 * the user's own [SwipeSetup] (then [setup] is it, and [albums] says where moves go).
 */
data class SwipeMode(
    private val right: SwipeChoice,
    private val left: SwipeChoice,
    private val up: SwipeChoice,
    private val down: SwipeChoice,
    val albums: Map<SwipeDirection, String> = emptyMap(),
    val setup: SwipeSetup? = null,
) {
    fun choiceFor(direction: SwipeDirection): SwipeChoice = when (direction) {
        SwipeDirection.RIGHT -> right
        SwipeDirection.LEFT -> left
        SwipeDirection.UP -> up
        SwipeDirection.DOWN -> down
    }

    fun directionOf(choice: SwipeChoice): SwipeDirection? = SwipeDirection.entries.firstOrNull { choiceFor(it) == choice }

    /** The album [choice] moves photos into, if it moves them anywhere fixed. */
    fun albumFor(choice: SwipeChoice): String? = when {
        choice == SwipeChoice.GF -> GF_ALBUM
        choice.isMove -> directionOf(choice)?.let { albums[it] }
        else -> null
    }

    /** Some swipe moves photos into an album, so the "Move now" bar belongs on screen. */
    val moves: Boolean get() = SwipeDirection.entries.any { val c = choiceFor(it); c == SwipeChoice.GF || c == SwipeChoice.WHERE_TO || c.isMove }

    companion object {
        /** Right keep, left delete, up private, down skip. */
        val NORMAL = SwipeMode(SwipeChoice.KEEP, SwipeChoice.DELETE, SwipeChoice.PRIVATE, SwipeChoice.SKIP)

        /** Right GF, left general, up delete, down where to. */
        val GF = SwipeMode(SwipeChoice.GF, SwipeChoice.GENERAL, SwipeChoice.DELETE, SwipeChoice.WHERE_TO)

        fun from(setup: SwipeSetup): SwipeMode {
            fun choice(direction: SwipeDirection, step: SetupStep) = when (step.action) {
                SetupAction.KEEP -> SwipeChoice.KEEP
                SetupAction.TRASH -> SwipeChoice.DELETE
                SetupAction.VAULT -> SwipeChoice.PRIVATE
                SetupAction.SKIP -> SwipeChoice.SKIP
                SetupAction.FAVORITE -> SwipeChoice.FAVORITE
                SetupAction.ASK -> SwipeChoice.WHERE_TO
                SetupAction.MOVE -> if (step.album.isNullOrBlank()) SwipeChoice.KEEP else SwipeChoice.moveFor(direction)
            }
            val steps = mapOf(
                SwipeDirection.RIGHT to setup.right,
                SwipeDirection.LEFT to setup.left,
                SwipeDirection.UP to setup.up,
                SwipeDirection.DOWN to setup.down,
            )
            return SwipeMode(
                right = choice(SwipeDirection.RIGHT, setup.right),
                left = choice(SwipeDirection.LEFT, setup.left),
                up = choice(SwipeDirection.UP, setup.up),
                down = choice(SwipeDirection.DOWN, setup.down),
                albums = steps.filterValues { it.action == SetupAction.MOVE && !it.album.isNullOrBlank() }.mapValues { it.value.album!! },
                setup = setup,
            )
        }
    }
}

/** What [choice] is called in this mode: a move is called by its album's name. */
@Composable
internal fun SwipeMode.labelOf(choice: SwipeChoice): String =
    albumFor(choice)?.takeIf { choice.isMove }?.let { AlbumPaths.displayName(it) } ?: stringResource(choice.labelRes)

/** The album GF mode's right swipe sorts photos into. */
val GF_ALBUM: String = AlbumPaths.newAlbum("My GF")

internal val SwipeChoice.color: Color
    get() = when (this) {
        SwipeChoice.KEEP -> SwipeColors.Keep
        SwipeChoice.DELETE -> SwipeColors.Delete
        SwipeChoice.PRIVATE -> SwipeColors.Private
        SwipeChoice.SKIP -> SwipeColors.Skip
        SwipeChoice.GF -> SwipeColors.Gf
        SwipeChoice.GENERAL -> SwipeColors.General
        SwipeChoice.WHERE_TO -> SwipeColors.WhereTo
        SwipeChoice.FAVORITE -> SwipeColors.Gf
        SwipeChoice.MOVE_RIGHT, SwipeChoice.MOVE_LEFT, SwipeChoice.MOVE_UP, SwipeChoice.MOVE_DOWN -> SwipeColors.General
    }

internal val SwipeChoice.icon: ImageVector
    get() = when (this) {
        SwipeChoice.KEEP -> Icons.Rounded.Check
        SwipeChoice.DELETE -> Icons.Rounded.Delete
        SwipeChoice.PRIVATE -> Icons.Rounded.Lock
        SwipeChoice.SKIP -> Icons.Rounded.ArrowDownward
        SwipeChoice.GF -> Icons.Rounded.Favorite
        SwipeChoice.GENERAL -> Icons.Rounded.PhotoLibrary
        SwipeChoice.WHERE_TO -> Icons.AutoMirrored.Rounded.DriveFileMove
        SwipeChoice.FAVORITE -> Icons.Rounded.Favorite
        SwipeChoice.MOVE_RIGHT, SwipeChoice.MOVE_LEFT, SwipeChoice.MOVE_UP, SwipeChoice.MOVE_DOWN -> Icons.Rounded.Folder
    }

@get:StringRes
internal val SwipeChoice.labelRes: Int
    get() = when (this) {
        SwipeChoice.KEEP -> R.string.action_keep
        SwipeChoice.DELETE -> R.string.action_delete
        SwipeChoice.PRIVATE -> R.string.action_private
        SwipeChoice.SKIP -> R.string.action_skip
        SwipeChoice.GF -> R.string.choice_gf
        SwipeChoice.GENERAL -> R.string.choice_general
        SwipeChoice.WHERE_TO -> R.string.choice_where_to
        SwipeChoice.FAVORITE -> R.string.choice_favorite
        SwipeChoice.MOVE_RIGHT, SwipeChoice.MOVE_LEFT, SwipeChoice.MOVE_UP, SwipeChoice.MOVE_DOWN -> R.string.choice_move
    }

/** How many colours a swipe setup can have. */
const val SETUP_COLOR_COUNT = 8

/** A swipe setup's colour, from the app palette. */
@Composable
fun setupColor(index: Int): Color {
    val p = MaterialTheme.palette
    return when (index.mod(SETUP_COLOR_COUNT)) {
        0 -> p.blue
        1 -> p.green
        2 -> p.orange
        3 -> p.purple
        4 -> p.pink
        5 -> p.teal
        6 -> p.indigo
        else -> p.red
    }
}

/** Buttons under the stack, left to right, matching the physical swipe directions. */
internal val ButtonOrder = listOf(SwipeDirection.LEFT, SwipeDirection.DOWN, SwipeDirection.UP, SwipeDirection.RIGHT)

/** The decision's colour, for screens that show decisions rather than swipes. */
internal val SwipeAction.color: Color
    get() = when (this) {
        SwipeAction.KEEP -> SwipeColors.Keep
        SwipeAction.DELETE -> SwipeColors.Delete
        SwipeAction.PRIVATE -> SwipeColors.Private
        SwipeAction.SKIP -> SwipeColors.Skip
    }

internal val SwipeAction.icon: ImageVector
    get() = when (this) {
        SwipeAction.KEEP -> Icons.Rounded.Check
        SwipeAction.DELETE -> Icons.Rounded.Delete
        SwipeAction.PRIVATE -> Icons.Rounded.Lock
        SwipeAction.SKIP -> Icons.Rounded.ArrowDownward
    }
