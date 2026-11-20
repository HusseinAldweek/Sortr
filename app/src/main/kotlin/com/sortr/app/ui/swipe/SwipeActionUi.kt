package com.sortr.app.ui.swipe

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.sortr.app.R
import com.sortr.app.ui.theme.SwipeColors
import com.sortr.domain.model.AlbumPaths
import com.sortr.domain.model.SwipeAction

/** What a swipe does: one of the four usual decisions, or one of GF mode's. */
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
}

/** Which choice each direction makes. */
enum class SwipeMode(
    private val right: SwipeChoice,
    private val left: SwipeChoice,
    private val up: SwipeChoice,
    private val down: SwipeChoice,
) {
    /** Right keep, left delete, up private, down skip. */
    NORMAL(SwipeChoice.KEEP, SwipeChoice.DELETE, SwipeChoice.PRIVATE, SwipeChoice.SKIP),

    /** Right GF, left general, up delete, down where to. */
    GF(SwipeChoice.GF, SwipeChoice.GENERAL, SwipeChoice.DELETE, SwipeChoice.WHERE_TO),
    ;

    fun choiceFor(direction: SwipeDirection): SwipeChoice = when (direction) {
        SwipeDirection.RIGHT -> right
        SwipeDirection.LEFT -> left
        SwipeDirection.UP -> up
        SwipeDirection.DOWN -> down
    }

    fun directionOf(choice: SwipeChoice): SwipeDirection? = SwipeDirection.entries.firstOrNull { choiceFor(it) == choice }
}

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
