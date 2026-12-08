package com.sortr.desktop.data

import com.sortr.domain.model.PhotoStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** One saved decision: the photo's folder, name and size, and what was decided. */
data class SavedDecision(val path: String, val name: String, val size: Long, val status: PhotoStatus)

data class ImportResult(val restored: Int, val alreadySorted: Int, val notFound: Int)

class ProgressFileException(message: String) : Exception(message)

/**
 * The same progress file as the phone's: `{"format":"sortr-progress","version":2,"items":[…]}`,
 * so decisions move between Sortr on the phone and on the PC. Photos are matched by folder, name
 * and size, or by a name and size that only one photo has. People and phone settings in a file
 * from the phone are ignored here.
 */
object ProgressFile {

    private const val FORMAT = "sortr-progress"
    private const val VERSION = 2
    private val SAVED = setOf(PhotoStatus.KEPT, PhotoStatus.SKIPPED, PhotoStatus.TRASHED)

    fun write(files: List<FileEntity>, now: Long = System.currentTimeMillis()): String {
        val json = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", now)
            put(
                "items",
                buildJsonArray {
                    files.filter { PhotoStatus.valueOf(it.status) in SAVED }.forEach { file ->
                        add(
                            buildJsonObject {
                                put("path", file.folder)
                                put("name", file.name)
                                put("size", file.size)
                                put("status", file.status)
                            },
                        )
                    }
                },
            )
        }
        return json.toString()
    }

    fun read(text: String): List<SavedDecision> {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: throw ProgressFileException("Not a Sortr progress file")
        if ((root["format"] as? JsonPrimitive)?.contentOrNull != FORMAT) throw ProgressFileException("Not a Sortr progress file")
        val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: 0
        if (version > VERSION) throw ProgressFileException("Made by a newer Sortr")
        val items = root["items"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val name = item["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val size = item["size"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val status = item["status"]?.jsonPrimitive?.contentOrNull?.let { runCatching { PhotoStatus.valueOf(it) }.getOrNull() }
            if (status !in SAVED || size < 0) return@mapNotNull null
            SavedDecision(item["path"]?.jsonPrimitive?.contentOrNull.orEmpty(), name, size, status!!)
        }
    }

    /**
     * Which files get which status. Decisions made here win; a skip here can still become a keep
     * or a delete, like on the phone.
     */
    fun match(saved: List<SavedDecision>, files: List<FileEntity>): Pair<Map<PhotoStatus, List<Long>>, ImportResult> {
        val byPath = files.associateBy { Triple(it.folder, it.name, it.size) }
        val byName = files.groupBy { it.name to it.size }.filterValues { it.size == 1 }.mapValues { it.value.single() }
        val updates = HashMap<PhotoStatus, MutableList<Long>>()
        var alreadySorted = 0
        var notFound = 0
        for (item in saved) {
            val file = byPath[Triple(item.path, item.name, item.size)] ?: byName[item.name to item.size]
            if (file == null) {
                notFound++
                continue
            }
            val open = file.status == "UNREVIEWED" || (file.status == "SKIPPED" && item.status != PhotoStatus.SKIPPED)
            if (open) updates.getOrPut(item.status) { mutableListOf() } += file.id else alreadySorted++
        }
        return updates to ImportResult(updates.values.sumOf { it.size }, alreadySorted, notFound)
    }
}
