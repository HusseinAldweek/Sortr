package com.sortr.desktop.data

import com.sortr.domain.model.SwipeSetup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Properties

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

    private companion object {
        const val SETUPS = "swipeSetups"
        const val ACTIVE = "activeSetup"
        const val RAPID = "rapidMode"
        const val GF_UNLOCKED = "gfUnlocked"
        const val GF_ENABLED = "gfEnabled"
        const val ALBUM_SORT = "albumSort"

        /** GF's setup id; the same as BuiltInSetups.GF_ID. */
        const val GF_SETUP = -2L
    }
}
