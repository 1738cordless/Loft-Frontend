package dev.cordless.loft.data.play

import kotlinx.serialization.Serializable
import java.time.ZoneId

/**
 * One look at all the clocks of a device. The player can set [wall] to anything, so it only says when
 * something happened. How long it took always comes from the other two, which nobody can set.
 */
@Serializable
data class Moment(
    /** Milliseconds since 1970. */
    val wall: Long,
    /** Milliseconds since the device started, asleep or not. */
    val elapsed: Long,
    /** Milliseconds since the device started that it was awake. */
    val awake: Long,
    /** How often the device has started, or [NO_BOOT_COUNT]. The two clocks above only compare within one start. */
    val boot: Int = NO_BOOT_COUNT,
) {
    companion object {
        const val NO_BOOT_COUNT = -1
    }
}

interface PlayClock {
    fun now(): Moment

    /** Asked every time, since a player who travels takes the device along. */
    fun zone(): ZoneId
}
