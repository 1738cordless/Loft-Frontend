package dev.cordless.loft.data.emulators

import kotlinx.coroutines.flow.StateFlow

/** A small document that is kept between runs. Behind it can be a file, or nothing at all in a test. */
interface SavedDocument<T> {
    val state: StateFlow<T>
    suspend fun awaitLoaded()
    fun update(change: (T) -> T)
}
