package com.sortr.data.util

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transform

/**
 * Passes the first value on at once, then at most one value per [periodMs]. Room only re-runs a
 * query when the next value is wanted, so while the background scan writes to the database
 * every second or so, big lists are read again at this pace instead of after every write.
 */
internal fun <T> Flow<T>.throttleLatest(periodMs: Long): Flow<T> = transform {
    emit(it)
    delay(periodMs)
}
