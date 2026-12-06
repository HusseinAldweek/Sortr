package com.sortr.data.media

import com.sortr.data.db.RememberedDecisionEntity

/**
 * Looks up remembered decisions for photos coming back into reach: by MediaStore id first, then
 * by album, file name and size (in case the id changed). Each one is used at most once.
 */
internal class RememberedDecisions(decisions: List<RememberedDecisionEntity>) {
    private val byId = decisions.associateByTo(HashMap()) { it.mediaStoreId }
    private val byKey = decisions.groupByTo(HashMap()) { Key(it.relativePath, it.displayName, it.size) }

    /** Ids of the decisions handed out, to delete afterwards. */
    val used = ArrayList<Long>()

    fun match(id: Long, relativePath: String?, displayName: String, size: Long): RememberedDecisionEntity? {
        if (byId.isEmpty()) return null
        val found = byId[id]
            ?: byKey[Key(relativePath, displayName, size)]?.firstOrNull { it.mediaStoreId in byId }
            ?: return null
        byId.remove(found.mediaStoreId)
        used += found.mediaStoreId
        return found
    }

    private data class Key(val relativePath: String?, val displayName: String, val size: Long)
}
