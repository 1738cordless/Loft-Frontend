package dev.cordless.loft.ui.shell

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Whether somebody is using Loft right now. The ground only moves while they are, and after a while without
 * a touch the screens rest: they show the clock and the player's own pictures until the next press.
 */
class Attention(
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
    /** After how many milliseconds the screens rest. 0 is never. */
    private val restAfter: () -> Long,
    private val mayRest: () -> Boolean,
) {
    var isActive by mutableStateOf(true)
        private set
    var isResting by mutableStateOf(false)
        private set

    private var lastTouch = now()
    private val windows = HashSet<Any>()
    private var watch: Job? = null

    /** One of Loft's two windows got or lost the buttons. With neither of them Loft is behind something else. */
    fun window(id: Any, hasFocus: Boolean) {
        if (hasFocus) windows += id else windows -= id
        if (windows.isEmpty()) {
            watch?.cancel()
            watch = null
            isActive = false
            isResting = false
        } else if (watch == null) {
            lastTouch = now()
            isActive = true
            start()
        }
    }

    /** Any press or touch. True when it woke the screens, and then it should do nothing else. */
    fun touched(): Boolean {
        lastTouch = now()
        val wakes = isResting
        if (!isActive || wakes) {
            isActive = true
            isResting = false
            if (windows.isNotEmpty()) start()
        }
        return wakes
    }

    private fun start() {
        watch?.cancel()
        watch = scope.launch {
            while (true) {
                val idle = now() - lastTouch
                val limit = restAfter()
                isActive = idle < ACTIVE_FOR
                if (limit > 0 && idle >= limit && mayRest()) isResting = true
                delay(if (isActive) (ACTIVE_FOR - idle).coerceAtLeast(1) else LOOK_AGAIN)
            }
        }
    }

    private companion object {
        const val ACTIVE_FOR = 40_000L
        const val LOOK_AGAIN = 5_000L
    }
}
