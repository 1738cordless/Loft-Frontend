package dev.cordless.loft.data.emulators

import kotlinx.serialization.Serializable

/** One try to start a game. Names, addresses and paths are left out, so it can go into a bug report as it is. */
@Serializable
data class LaunchLogEntry(
    val startedAt: Long,
    /** The library's own id. It says nothing about the file. */
    val gameId: String,
    val systemId: String,
    val extension: String,
    val emulator: String? = null,
    val packageName: String? = null,
    val packageVersion: String? = null,
    val profileId: String? = null,
    /** The display that was asked for. Null when it was left to Android. */
    val displayId: Int? = null,
    /** Null means that Android opened the emulator. Whether the game loaded is not known. */
    val problem: LaunchProblem? = null,
)

/** Newest first. */
@Serializable
data class LaunchLog(val entries: List<LaunchLogEntry> = emptyList()) {
    fun plus(entry: LaunchLogEntry) = LaunchLog((listOf(entry) + entries).take(LIMIT))

    /** Marks the newest launch when the player is back sooner than any game could start. */
    fun returned(at: Long): LaunchLog {
        val last = entries.firstOrNull() ?: return this
        if (last.problem != null || at - last.startedAt !in 0 until CLOSED_AT_ONCE_MS) return this
        return LaunchLog(listOf(last.copy(problem = LaunchProblem.ClosedAtOnce)) + entries.drop(1))
    }

    companion object {
        const val LIMIT = 50
        const val CLOSED_AT_ONCE_MS = 5_000L
    }
}
