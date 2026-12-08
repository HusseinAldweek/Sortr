package com.sortr.desktop.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.sortr.desktop.resources.Res
import com.sortr.desktop.resources.choice_delete
import com.sortr.desktop.resources.choice_favorite
import com.sortr.desktop.resources.choice_general
import com.sortr.desktop.resources.choice_gf
import com.sortr.desktop.resources.choice_keep
import com.sortr.desktop.resources.choice_move
import com.sortr.desktop.resources.choice_private
import com.sortr.desktop.resources.choice_skip
import com.sortr.desktop.resources.choice_where_to
import com.sortr.domain.model.SetupAction
import com.sortr.domain.model.SetupStep
import com.sortr.domain.model.SwipeSetup
import org.jetbrains.compose.resources.stringResource
import java.io.File

/** Which way a card goes. Arrow keys and mouse drags use the physical direction, even in Arabic. */
enum class Direction { LEFT, DOWN, UP, RIGHT }

fun SwipeSetup.step(direction: Direction): SetupStep = when (direction) {
    Direction.RIGHT -> right
    Direction.LEFT -> left
    Direction.UP -> up
    Direction.DOWN -> down
}

/** The phone's built-in setups: Normal, and GF (right into My GF, left keep, up delete, down where to). */
object BuiltInSetups {
    const val NORMAL_ID = -1L
    const val GF_ID = -2L
    const val GF_ALBUM = "My GF"

    val NORMAL = SwipeSetup(
        id = NORMAL_ID,
        name = "",
        color = 0,
        right = SetupStep(SetupAction.KEEP),
        left = SetupStep(SetupAction.TRASH),
        up = SetupStep(SetupAction.VAULT),
        down = SetupStep(SetupAction.SKIP),
    )

    val GF = SwipeSetup(
        id = GF_ID,
        name = "GF",
        color = 4,
        right = SetupStep(SetupAction.MOVE, GF_ALBUM),
        left = SetupStep(SetupAction.KEEP),
        up = SetupStep(SetupAction.TRASH),
        down = SetupStep(SetupAction.ASK),
    )

    /** The setup in use. GF only counts while GF mode is on. */
    fun find(id: Long?, own: List<SwipeSetup>, gfEnabled: Boolean): SwipeSetup = when (id) {
        null, NORMAL_ID -> NORMAL
        GF_ID -> if (gfEnabled) GF else NORMAL
        else -> own.firstOrNull { it.id == id && it.isComplete } ?: NORMAL
    }
}

/**
 * What one direction of [setup] is called, in its colour and with its icon. GF mode's right and
 * left are called "GF" and "General", like on the phone; everything else comes from the step.
 */
@Composable
fun choiceLabel(setup: SwipeSetup, direction: Direction): String = when {
    setup.id == BuiltInSetups.GF_ID && direction == Direction.RIGHT -> stringResource(Res.string.choice_gf)
    setup.id == BuiltInSetups.GF_ID && direction == Direction.LEFT -> stringResource(Res.string.choice_general)
    else -> stepLabel(setup.step(direction))
}

fun choiceColor(setup: SwipeSetup, direction: Direction): Color = when {
    setup.id == BuiltInSetups.GF_ID && direction == Direction.RIGHT -> SwipeColors.Gf
    setup.id == BuiltInSetups.GF_ID && direction == Direction.LEFT -> SwipeColors.General
    else -> setup.step(direction).action.color
}

fun choiceIcon(setup: SwipeSetup, direction: Direction): ImageVector = when {
    setup.id == BuiltInSetups.GF_ID && direction == Direction.RIGHT -> Icons.Rounded.Favorite
    setup.id == BuiltInSetups.GF_ID && direction == Direction.LEFT -> Icons.Rounded.PhotoLibrary
    else -> setup.step(direction).action.icon
}

/** What a step is called on its button: a move is called by its album's name. */
@Composable
fun stepLabel(step: SetupStep): String = when (step.action) {
    SetupAction.KEEP -> stringResource(Res.string.choice_keep)
    SetupAction.TRASH -> stringResource(Res.string.choice_delete)
    SetupAction.VAULT -> stringResource(Res.string.choice_private)
    SetupAction.SKIP -> stringResource(Res.string.choice_skip)
    SetupAction.FAVORITE -> stringResource(Res.string.choice_favorite)
    SetupAction.MOVE -> step.album?.let { File(it).name }?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.choice_move)
    SetupAction.ASK -> stringResource(Res.string.choice_where_to)
}

/** What an action is called in the setup editor's list. */
@Composable
fun actionLabel(action: SetupAction): String = when (action) {
    SetupAction.KEEP -> stringResource(Res.string.choice_keep)
    SetupAction.TRASH -> stringResource(Res.string.choice_delete)
    SetupAction.VAULT -> stringResource(Res.string.choice_private)
    SetupAction.SKIP -> stringResource(Res.string.choice_skip)
    SetupAction.FAVORITE -> stringResource(Res.string.choice_favorite)
    SetupAction.MOVE -> stringResource(Res.string.choice_move)
    SetupAction.ASK -> stringResource(Res.string.choice_where_to)
}

val SetupAction.color: Color
    get() = when (this) {
        SetupAction.KEEP -> SwipeColors.Keep
        SetupAction.TRASH -> SwipeColors.Delete
        SetupAction.VAULT -> SwipeColors.Private
        SetupAction.SKIP -> SwipeColors.Skip
        SetupAction.FAVORITE -> SwipeColors.Gf
        SetupAction.MOVE -> SwipeColors.General
        SetupAction.ASK -> SwipeColors.WhereTo
    }

val SetupAction.icon: ImageVector
    get() = when (this) {
        SetupAction.KEEP -> Icons.Rounded.Check
        SetupAction.TRASH -> Icons.Rounded.Delete
        SetupAction.VAULT -> Icons.Rounded.Lock
        SetupAction.SKIP -> Icons.Rounded.SkipNext
        SetupAction.FAVORITE -> Icons.Rounded.Favorite
        SetupAction.MOVE -> Icons.AutoMirrored.Rounded.DriveFileMove
        SetupAction.ASK -> Icons.Rounded.Folder
    }

/** How many colours a swipe setup can have. */
const val SETUP_COLOR_COUNT = 8

/** A swipe setup's colour, from the app palette (the same order as on the phone). */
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
