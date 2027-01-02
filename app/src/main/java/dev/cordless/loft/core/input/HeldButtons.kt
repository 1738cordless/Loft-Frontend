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
    private var resets = 0L

    fun down(key: Int) = held.update { it + key }
    fun up(key: Int) = held.update { it - key }
    fun clear() {
        // Clearing the flow can resume a waiter immediately on the main thread.
        resets++
        held.value = emptySet()
    }

    /** False if focus was lost or the wait expired, rather than the player releasing the buttons. */
    suspend fun released(): Boolean {
        val before = resets
        val released = withTimeoutOrNull(AT_MOST) { held.first { it.isEmpty() } }
        return released != null && before == resets
    }

    companion object {
        const val AT_MOST = 2_000L
    }
}
