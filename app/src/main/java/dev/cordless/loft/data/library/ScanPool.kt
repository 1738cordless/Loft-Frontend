package dev.cordless.loft.data.library

import java.util.PriorityQueue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Waits for storage in several places at once and decides in one. A piece of work reads something and
 * returns what to do with it. That last part always runs alone, so a scan can keep its state in plain fields.
 */
internal class ScanPool(private val atOnce: Int) {
    private class Work(val rank: Int, val number: Int, val read: suspend () -> (() -> Unit))

    private val waiting = PriorityQueue(compareBy<Work> { it.rank }.thenBy { it.number })
    private var count = 0

    /** The lowest [rank] goes first, and within a rank what was added first. */
    fun add(rank: Int, read: suspend () -> (() -> Unit)) {
        waiting += Work(rank, count++, read)
    }

    /** Returns when all work is done, also what was added on the way. The first failure ends everything. */
    suspend fun finish() = coroutineScope {
        val answers = Channel<() -> Unit>(Channel.UNLIMITED)
        var busy = 0
        while (true) {
            while (busy < atOnce) {
                val work = waiting.poll() ?: break
                busy++
                launch { answers.send(work.read()) }
            }
            if (busy == 0) break
            answers.receive()()
            busy--
        }
    }
}
