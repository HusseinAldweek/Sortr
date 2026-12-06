package com.sortr.data.repository

import android.util.JsonReader
import android.util.JsonWriter
import androidx.room.withTransaction
import com.sortr.data.db.SQL_CHUNK
import com.sortr.data.db.SortrDatabase
import com.sortr.domain.model.PhotoStatus
import com.sortr.domain.repository.AppSettings
import com.sortr.domain.repository.ProgressFileException
import com.sortr.domain.repository.ProgressImportResult
import com.sortr.domain.repository.SortingProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The progress file is plain JSON:
 * `{"format":"sortr-progress","version":2,"exportedAt":…,"items":[{"path":…,"name":…,"size":…,"status":…}],
 * "people":[…],"settings":{…}}`. It holds file names, decisions, people's names and where their
 * faces are, never photos. Version 1 files (no people or settings) still import.
 */
@Singleton
class SortingProgressImpl @Inject constructor(
    private val db: SortrDatabase,
    private val peopleBackup: PeopleBackup,
    private val settings: AppSettings,
) : SortingProgress {

    private val photoDao = db.photoDao()

    override suspend fun export(output: OutputStream): Int = withContext(Dispatchers.IO) {
        val rows = photoDao.progressRows().filter { it.status in SAVED }
        JsonWriter(output.bufferedWriter()).use { json ->
            json.beginObject()
            json.name("format").value(FORMAT)
            json.name("version").value(VERSION)
            json.name("exportedAt").value(System.currentTimeMillis())
            json.name("items").beginArray()
            rows.forEach { row ->
                json.beginObject()
                json.name("path").value(row.relativePath.orEmpty())
                json.name("name").value(row.displayName)
                json.name("size").value(row.size)
                json.name("status").value(row.status.name)
                json.endObject()
            }
            json.endArray()
            peopleBackup.write(json)
            json.name("settings").beginObject()
            json.name("dailyGoal").value(settings.dailyGoal.first())
            settings.goalReminderMinutes.first()?.let { json.name("reminderMinutes").value(it) }
            json.name("rapidMode").value(settings.rapidMode.first())
            json.endObject()
            json.endObject()
        }
        rows.size
    }

    override suspend fun import(input: InputStream): ProgressImportResult = withContext(Dispatchers.IO) {
        val file = try {
            read(input)
        } catch (e: ProgressFileException) {
            throw e
        } catch (e: Exception) {
            throw ProgressFileException("Couldn't read the progress file", e)
        }
        val saved = file.items
        val rows = photoDao.progressRows()
        val byPath = rows.associateBy { key(it.relativePath.orEmpty(), it.displayName, it.size) }
        // Albums can be renamed or moved between phones; a unique name and size still matches.
        val byName = rows.groupBy { it.displayName to it.size }.filterValues { it.size == 1 }.mapValues { it.value.single() }

        var alreadySorted = 0
        var notFound = 0
        val updates = HashMap<PhotoStatus, MutableList<Long>>()
        for (item in saved) {
            val row = byPath[key(item.path, item.name, item.size)] ?: byName[item.name to item.size]
            if (row == null) {
                notFound++
                continue
            }
            // Decisions made on this phone win; a skip here can still become a keep or a delete.
            val open = row.status == PhotoStatus.UNREVIEWED || (row.status == PhotoStatus.SKIPPED && item.status != PhotoStatus.SKIPPED)
            if (open) updates.getOrPut(item.status) { mutableListOf() } += row.mediaStoreId else alreadySorted++
        }
        val now = System.currentTimeMillis()
        db.withTransaction {
            updates.forEach { (status, ids) -> ids.chunked(SQL_CHUNK).forEach { photoDao.updateStatuses(it, status, now) } }
        }
        restoreSettings(file.settings)
        val people = peopleBackup.restore(file.people)
        ProgressImportResult(
            restored = updates.values.sumOf { it.size },
            alreadySorted = alreadySorted,
            notFound = notFound,
            people = people,
            peopleWaiting = file.people.size - people,
        )
    }

    /** Only fills in what's unset here, so restoring on the same phone changes nothing. */
    private suspend fun restoreSettings(saved: SavedSettings) {
        if (saved.dailyGoal != null && settings.dailyGoal.first() == 0) settings.setDailyGoal(saved.dailyGoal)
        if (saved.reminderMinutes != null && settings.goalReminderMinutes.first() == null) settings.setGoalReminderMinutes(saved.reminderMinutes)
        if (saved.rapidMode == true && !settings.rapidMode.first()) settings.setRapidMode(true)
    }

    private class SavedSettings(val dailyGoal: Int? = null, val reminderMinutes: Int? = null, val rapidMode: Boolean? = null)

    private class SavedFile(val items: List<SavedItem>, val people: List<SavedPerson>, val settings: SavedSettings)

    private class SavedItem(val path: String, val name: String, val size: Long, val status: PhotoStatus)

    private fun read(input: InputStream): SavedFile {
        val items = mutableListOf<SavedItem>()
        var people = emptyList<SavedPerson>()
        var savedSettings = SavedSettings()
        var format: String? = null
        JsonReader(input.bufferedReader()).use { json ->
            json.beginObject()
            while (json.hasNext()) {
                when (json.nextName()) {
                    "format" -> format = json.nextString()
                    "version" -> if (json.nextInt() > VERSION) throw ProgressFileException("Made by a newer Sortr")
                    "items" -> {
                        json.beginArray()
                        while (json.hasNext()) readItem(json)?.let(items::add)
                        json.endArray()
                    }
                    "people" -> people = peopleBackup.read(json)
                    "settings" -> savedSettings = readSettings(json)
                    else -> json.skipValue()
                }
            }
            json.endObject()
        }
        if (format != FORMAT) throw ProgressFileException("Not a Sortr progress file")
        return SavedFile(items, people, savedSettings)
    }

    private fun readSettings(json: JsonReader): SavedSettings {
        var goal: Int? = null
        var reminder: Int? = null
        var rapid: Boolean? = null
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                "dailyGoal" -> goal = json.nextInt()
                "reminderMinutes" -> reminder = json.nextInt()
                "rapidMode" -> rapid = json.nextBoolean()
                else -> json.skipValue()
            }
        }
        json.endObject()
        return SavedSettings(goal, reminder, rapid)
    }

    private fun readItem(json: JsonReader): SavedItem? {
        var path = ""
        var name: String? = null
        var size = -1L
        var status: PhotoStatus? = null
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                "path" -> path = json.nextString()
                "name" -> name = json.nextString()
                "size" -> size = json.nextLong()
                "status" -> status = runCatching { PhotoStatus.valueOf(json.nextString()) }.getOrNull()
                else -> json.skipValue()
            }
        }
        json.endObject()
        return if (name != null && size >= 0 && status in SAVED) SavedItem(path, name, size, status!!) else null
    }

    private fun key(path: String, name: String, size: Long) = "$path\u0000$name\u0000$size"

    private companion object {
        const val FORMAT = "sortr-progress"
        const val VERSION = 2

        /** The vault isn't included: its photos are encrypted with keys that stay on the phone. */
        val SAVED = setOf(PhotoStatus.KEPT, PhotoStatus.SKIPPED, PhotoStatus.TRASHED)
    }
}
