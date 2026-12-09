package com.sortr.desktop.data

import com.sortr.domain.model.SwipeSetup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Properties

/** What a sorting session shows: photos and videos, only photos, or only videos. */
enum class SortMedia { ALL, PHOTOS, VIDEOS }

/** The order photos come in while sorting. */
enum class SortOrder { NEWEST, OLDEST, BIGGEST, RANDOM }

/** Light or dark, or as Windows is set. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Folders by date: one per year, or one per month inside each year. */
enum class DateLayout { YEAR, YEAR_MONTH }

/** The Organize page's tools, each remembering the folder last used. */
enum class OrganizeKind { SCREENSHOTS, NOT_CAMERA, NO_FACES, BY_DATE, MOVE_FOLDER }

/** Where the window was and how big, for next time. */
data class WindowBounds(val x: Int, val y: Int, val width: Int, val height: Int, val maximized: Boolean)

/** Sortr's own settings, in a small text file in the app-data folder. */
class Settings(private val file: File) {

    private val properties = Properties().apply {
        if (file.exists()) runCatching { file.reader(Charsets.UTF_8).use(::load) }
    }

    private val _setups = MutableStateFlow(SwipeSetup.decode(properties.getProperty(SETUPS)))
    val setups: StateFlow<List<SwipeSetup>> = _setups.asStateFlow()

    /** The swipe setup in use; null is Normal. */
    private val _activeSetup = MutableStateFlow(properties.getProperty(ACTIVE)?.toLongOrNull())
    val activeSetup: StateFlow<Long?> = _activeSetup.asStateFlow()

    /** Rapid mode: no card animation, a short drag sorts. */
    private val _rapidMode = MutableStateFlow(properties.getProperty(RAPID).toBoolean())
    val rapidMode: StateFlow<Boolean> = _rapidMode.asStateFlow()

    /** GF mode's section in Settings, revealed by clicking the version 7 times. */
    private val _gfUnlocked = MutableStateFlow(properties.getProperty(GF_UNLOCKED).toBoolean())
    val gfUnlocked: StateFlow<Boolean> = _gfUnlocked.asStateFlow()

    /** GF mode is on: GF shows with the setups above the photo. */
    private val _gfEnabled = MutableStateFlow(_gfUnlocked.value && properties.getProperty(GF_ENABLED).toBoolean())
    val gfEnabled: StateFlow<Boolean> = _gfEnabled.asStateFlow()

    /** How the Albums page is ordered: an AlbumSort name. */
    private val _albumSort = MutableStateFlow(properties.getProperty(ALBUM_SORT).orEmpty())
    val albumSort: StateFlow<String> = _albumSort.asStateFlow()

    fun setAlbumSort(name: String) {
        _albumSort.value = name
        properties.setProperty(ALBUM_SORT, name)
        save()
    }

    /** Face grouping's strictness: SFace similarity needed to join someone. */
    private val _faceThreshold = MutableStateFlow(
        properties.getProperty(FACE_THRESHOLD)?.toFloatOrNull()?.coerceIn(FaceEngine.MIN_THRESHOLD, FaceEngine.MAX_THRESHOLD)
            ?: FaceEngine.DEFAULT_THRESHOLD,
    )
    val faceThreshold: StateFlow<Float> = _faceThreshold.asStateFlow()

    /** "Include small faces": a closer look at group photos. */
    private val _smallFaces = MutableStateFlow(properties.getProperty(SMALL_FACES).toBoolean())
    val smallFaces: StateFlow<Boolean> = _smallFaces.asStateFlow()

    /** When everyone was last grouped again from scratch. */
    private val _lastRegroup = MutableStateFlow(properties.getProperty(LAST_REGROUP)?.toLongOrNull() ?: 0L)
    val lastRegroup: StateFlow<Long> = _lastRegroup.asStateFlow()

    fun setFaceThreshold(value: Float) {
        _faceThreshold.value = value.coerceIn(FaceEngine.MIN_THRESHOLD, FaceEngine.MAX_THRESHOLD)
        properties.setProperty(FACE_THRESHOLD, _faceThreshold.value.toString())
        save()
    }

    fun setSmallFaces(on: Boolean) {
        _smallFaces.value = on
        properties.setProperty(SMALL_FACES, on.toString())
        save()
    }

    fun setLastRegroup(at: Long) {
        _lastRegroup.value = at
        properties.setProperty(LAST_REGROUP, at.toString())
        save()
    }

    /** Photos to sort each day; 0 for no goal. */
    private val _dailyGoal = MutableStateFlow(properties.getProperty(DAILY_GOAL)?.toIntOrNull() ?: 0)
    val dailyGoal: StateFlow<Int> = _dailyGoal.asStateFlow()

    fun setDailyGoal(goal: Int) {
        _dailyGoal.value = goal.coerceAtLeast(0)
        properties.setProperty(DAILY_GOAL, _dailyGoal.value.toString())
        save()
    }

    private inline fun <reified E : Enum<E>> enumSetting(key: String, default: E): E =
        properties.getProperty(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    private fun put(key: String, value: String?) {
        if (value == null) properties.remove(key) else properties.setProperty(key, value)
        save()
    }

    private val _sortMedia = MutableStateFlow(enumSetting(SORT_MEDIA, SortMedia.ALL))
    val sortMedia: StateFlow<SortMedia> = _sortMedia.asStateFlow()

    fun setSortMedia(media: SortMedia) {
        _sortMedia.value = media
        put(SORT_MEDIA, media.name)
    }

    private val _sortOrder = MutableStateFlow(enumSetting(SORT_ORDER, SortOrder.NEWEST))
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    fun setSortOrder(order: SortOrder) {
        _sortOrder.value = order
        put(SORT_ORDER, order.name)
    }

    private val _theme = MutableStateFlow(enumSetting(THEME, ThemeMode.SYSTEM))
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        put(THEME, mode.name)
    }

    /** A single click opens a photo (true) or chooses it (false, the default; a double click opens). */
    private val _clickOpens = MutableStateFlow(properties.getProperty(CLICK_OPENS).toBoolean())
    val clickOpens: StateFlow<Boolean> = _clickOpens.asStateFlow()

    fun setClickOpens(on: Boolean) {
        _clickOpens.value = on
        put(CLICK_OPENS, on.toString())
    }

    /** How big photos are in the grids, in dp. */
    private val _tileSize = MutableStateFlow(properties.getProperty(TILE_SIZE)?.toIntOrNull()?.coerceIn(MIN_TILE, MAX_TILE) ?: DEFAULT_TILE)
    val tileSize: StateFlow<Int> = _tileSize.asStateFlow()

    fun setTileSize(size: Int) {
        _tileSize.value = size.coerceIn(MIN_TILE, MAX_TILE)
        put(TILE_SIZE, _tileSize.value.toString())
    }

    /** Screenshots aren't looked at for faces (on unless turned off). */
    private val _skipScreenshotFaces = MutableStateFlow(properties.getProperty(SKIP_SCREENSHOT_FACES)?.toBoolean() ?: true)
    val skipScreenshotFaces: StateFlow<Boolean> = _skipScreenshotFaces.asStateFlow()

    fun setSkipScreenshotFaces(on: Boolean) {
        _skipScreenshotFaces.value = on
        put(SKIP_SCREENSHOT_FACES, on.toString())
    }

    /** New photos in the folders are picked up while Sortr is open (on unless turned off). */
    private val _watchFolders = MutableStateFlow(properties.getProperty(WATCH_FOLDERS)?.toBoolean() ?: true)
    val watchFolders: StateFlow<Boolean> = _watchFolders.asStateFlow()

    fun setWatchFolders(on: Boolean) {
        _watchFolders.value = on
        put(WATCH_FOLDERS, on.toString())
    }

    private val _dateLayout = MutableStateFlow(enumSetting(DATE_LAYOUT, DateLayout.YEAR_MONTH))
    val dateLayout: StateFlow<DateLayout> = _dateLayout.asStateFlow()

    fun setDateLayout(layout: DateLayout) {
        _dateLayout.value = layout
        put(DATE_LAYOUT, layout.name)
    }

    /** The folder last picked for one of the Organize page's tools. */
    fun organizeFolder(kind: OrganizeKind): String? = properties.getProperty("folder.${kind.name}")

    fun setOrganizeFolder(kind: OrganizeKind, path: String) = put("folder.${kind.name}", path)

    val windowBounds: WindowBounds?
        get() {
            val parts = properties.getProperty(WINDOW)?.split(',') ?: return null
            if (parts.size != 5) return null
            val numbers = parts.take(4).map { it.toIntOrNull() ?: return null }
            return WindowBounds(numbers[0], numbers[1], numbers[2], numbers[3], parts[4].toBoolean())
        }

    fun setWindowBounds(bounds: WindowBounds) =
        put(WINDOW, listOf(bounds.x, bounds.y, bounds.width, bounds.height, bounds.maximized).joinToString(","))

    fun setRapidMode(on: Boolean) {
        _rapidMode.value = on
        properties.setProperty(RAPID, on.toString())
        save()
    }

    /** Reveals GF mode's section, or hides it again, which also turns GF mode off. Returns the new state. */
    fun toggleGfUnlocked(): Boolean {
        val now = !_gfUnlocked.value
        _gfUnlocked.value = now
        properties.setProperty(GF_UNLOCKED, now.toString())
        if (!now) setGfEnabled(false) else save()
        return now
    }

    fun setGfEnabled(on: Boolean) {
        _gfEnabled.value = on && _gfUnlocked.value
        properties.setProperty(GF_ENABLED, _gfEnabled.value.toString())
        if (!_gfEnabled.value && _activeSetup.value == GF_SETUP) setActiveSetup(null) else save()
    }

    fun saveSetups(setups: List<SwipeSetup>) {
        _setups.value = setups.take(SwipeSetup.MAX)
        // Only the user's own setups can disappear; Normal and GF (negative ids) always exist.
        val active = _activeSetup.value
        if (active != null && active > 0 && setups.none { it.id == active }) setActiveSetup(null)
        properties.setProperty(SETUPS, SwipeSetup.encode(_setups.value))
        save()
    }

    fun setActiveSetup(id: Long?) {
        _activeSetup.value = id
        if (id == null) properties.remove(ACTIVE) else properties.setProperty(ACTIVE, id.toString())
        save()
    }

    @Synchronized
    private fun save() {
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writer(Charsets.UTF_8).use { properties.store(it, "Sortr settings") }
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    companion object {
        const val MIN_TILE = 90
        const val MAX_TILE = 320
        const val DEFAULT_TILE = 150

        private const val SETUPS = "swipeSetups"
        private const val ACTIVE = "activeSetup"
        private const val RAPID = "rapidMode"
        private const val DAILY_GOAL = "dailyGoal"
        private const val GF_UNLOCKED = "gfUnlocked"
        private const val GF_ENABLED = "gfEnabled"
        private const val ALBUM_SORT = "albumSort"
        private const val FACE_THRESHOLD = "faceThreshold"
        private const val SMALL_FACES = "smallFaces"
        private const val LAST_REGROUP = "lastRegroup"
        private const val SORT_MEDIA = "sortMedia"
        private const val SORT_ORDER = "sortOrder"
        private const val THEME = "theme"
        private const val CLICK_OPENS = "clickOpens"
        private const val TILE_SIZE = "tileSize"
        private const val SKIP_SCREENSHOT_FACES = "skipScreenshotFaces"
        private const val WATCH_FOLDERS = "watchFolders"
        private const val DATE_LAYOUT = "dateLayout"
        private const val WINDOW = "window"

        /** GF's setup id; the same as BuiltInSetups.GF_ID. */
        private const val GF_SETUP = -2L
    }
}
