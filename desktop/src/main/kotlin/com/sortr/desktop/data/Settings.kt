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

    fun saveSetups(setups: List<SwipeSetup>) {
        _setups.value = setups.take(SwipeSetup.MAX)
        if (_activeSetup.value != null && setups.none { it.id == _activeSetup.value }) setActiveSetup(null)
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
    }
}
