package dev.cordless.loft.core.input

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The buttons that are down right now. Another app must not open before they are let go: it takes the focus,
 * Loft never hears of the release, and Android then says that Loft is not responding.
 */
internal class HeldButtons {
    private val held = MutableStateFlow(emptySet<Int>())

    fun down(key: Int) = held.update { it + key }
    fun up(key: Int) = held.update { it - key }
    fun clear() { held.value = emptySet() }

    /** Returns at once when nothing is held, as after a touch. A stuck button only holds things up for a while. */
    suspend fun released() {
        withTimeoutOrNull(AT_MOST) { held.first { it.isEmpty() } }
    }

    companion object {
        const val AT_MOST = 2_000L
    }
}
