package com.sortr.domain.model

/** What one swipe direction does in a [SwipeSetup]. */
enum class SetupAction {
    KEEP,
    TRASH,
    VAULT,
    SKIP,

    /** Keep, and mark as a favorite in Android. */
    FAVORITE,

    /** Keep, and move into [SetupStep.album]. */
    MOVE,

    /** Keep, and ask which album it goes to. */
    ASK,
}

data class SetupStep(val action: SetupAction, val album: String? = null) {
    /** A move needs an album; everything else ignores it. */
    val isComplete: Boolean get() = action != SetupAction.MOVE || !album.isNullOrBlank()
}

/**
 * A user-made set of swipes: what right, left, up and down do. The built-in Normal and GF
 * setups aren't stored; these are the user's own, at most [MAX].
 */
data class SwipeSetup(
    val id: Long,
    val name: String,
    /** Index into the app's palette of setup colours. */
    val color: Int,
    val right: SetupStep,
    val left: SetupStep,
    val up: SetupStep,
    val down: SetupStep,
) {
    val steps: List<SetupStep> get() = listOf(right, left, up, down)

    val isComplete: Boolean get() = name.isNotBlank() && steps.all { it.isComplete }

    companion object {
        const val MAX = 8
        const val MAX_NAME = 30

        /** A new setup starts like Normal. */
        fun blank(id: Long, color: Int = 0) = SwipeSetup(
            id = id,
            name = "",
            color = color,
            right = SetupStep(SetupAction.KEEP),
            left = SetupStep(SetupAction.TRASH),
            up = SetupStep(SetupAction.VAULT),
            down = SetupStep(SetupAction.SKIP),
        )

        // Saved as plain text: one setup per record, fields split by control characters that
        // can't be typed into a name or appear in a folder path.
        private const val RECORD = '\u001E'
        private const val FIELD = '\u001F'

        fun encode(setups: List<SwipeSetup>): String = setups.joinToString(RECORD.toString()) { setup ->
            (listOf(setup.id.toString(), clean(setup.name), setup.color.toString()) +
                setup.steps.flatMap { listOf(it.action.name, clean(it.album.orEmpty())) })
                .joinToString(FIELD.toString())
        }

        /** Setups that can't be read (from a newer version, say) are left out. */
        fun decode(text: String?): List<SwipeSetup> {
            if (text.isNullOrEmpty()) return emptyList()
            return text.split(RECORD).mapNotNull { record ->
                runCatching {
                    val f = record.split(FIELD)
                    fun step(at: Int) = SetupStep(SetupAction.valueOf(f[at]), f[at + 1].ifEmpty { null })
                    SwipeSetup(f[0].toLong(), f[1], f[2].toInt(), step(3), step(5), step(7), step(9))
                }.getOrNull()
            }.take(MAX)
        }

        private fun clean(text: String) = text.filterNot { it == RECORD || it == FIELD }
    }
}
