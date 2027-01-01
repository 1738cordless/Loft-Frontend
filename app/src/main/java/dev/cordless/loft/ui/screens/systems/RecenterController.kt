package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.Framing
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.theme.Motion

internal val recenterKinds = listOf(MediaKind.Cover, MediaKind.Hero)
internal val CachedMedia.canRecenter get() = kind in recenterKinds && aspect != null

internal fun Framing.gesture(across: Float, down: Float, scale: Float, picture: Float, window: Float) =
    zoomed(zoom * (scale - 1f)).pushed(across, down, picture, window)

/** One draft for both panels. Only the browsing panel advances it; the other is a spectator. */
internal class RecenterController(val image: CachedMedia, val window: () -> Float) {
    private val picture = requireNotNull(image.aspect)
    var now by mutableStateOf(image.framing)
        private set
    var direction by mutableStateOf<PadAction?>(null)
        private set

    fun touch(next: Framing) {
        direction = null
        now = next
    }

    /** Back commits once, in order. A replacement made while the page was open owns its own crop. */
    suspend fun save(cache: MediaCache) {
        direction = null
        val draft = now
        if (draft == image.framing) return
        cache.frame(image.gameId, image.kind, draft, expected = image)
        cache.flush()
    }

    fun input(event: PadEvent): PadResult {
        val action = event.action
        if (event.isRepeat) return PadResult.Quiet
        val next = when (action) {
            PadAction.PrevTab -> now.zoomed(-ZOOM)
            PadAction.NextTab -> now.zoomed(ZOOM)
            PadAction.Favourite -> Framing()
            else -> if (action.isDirection) moved(action, TAP) else return PadResult.Ignored
        }
        direction = action.takeIf { it.isDirection && next != now }
        if (next == now) return PadResult.Edge
        now = next
        return PadResult.Moved
    }

    /** Use time, not the system's list-repeat cadence. Never catch up a whole pause in one jump. */
    fun advance(held: PadAction?, millis: Long) {
        val way = direction ?: return
        if (held != way) {
            direction = null
            return
        }
        if (millis <= 0L) return
        val next = moved(way, WINDOWS_PER_SECOND * millis.coerceAtMost(Motion.PRESS.toLong()) / 1000f)
        if (next == now) direction = null else now = next
    }

    private fun moved(way: PadAction, by: Float): Framing = when (way) {
        PadAction.Left -> now.pushed(-by, 0f, picture, window())
        PadAction.Right -> now.pushed(by, 0f, picture, window())
        PadAction.Up -> now.pushed(0f, -by, picture, window())
        PadAction.Down -> now.pushed(0f, by, picture, window())
        else -> now
    }

    private companion object {
        const val TAP = 0.01f
        const val WINDOWS_PER_SECOND = 0.4f
        const val ZOOM = 0.1f
    }
}