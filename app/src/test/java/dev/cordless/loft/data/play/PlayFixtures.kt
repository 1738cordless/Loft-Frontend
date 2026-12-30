package dev.cordless.loft.data.play

import kotlinx.coroutines.CoroutineScope
import java.time.LocalDateTime
import java.time.ZoneId

internal const val SECOND = 1000L
internal const val MINUTE = 60 * SECOND
internal const val HOUR = 60 * MINUTE
internal const val DAY = 24 * HOUR

internal val BERLIN: ZoneId = ZoneId.of("Europe/Berlin")

internal fun at(text: String, zone: ZoneId = BERLIN): Long =
    LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

/** A device whose clocks only move when a test says so. */
internal class FakeClock(var wall: Long = at("2026-03-10T20:00"), var zone: ZoneId = BERLIN) : PlayClock {
    var elapsed = 5 * HOUR
    var awake = 3 * HOUR
    var boot = 7

    override fun now() = Moment(wall, elapsed, awake, boot)
    override fun zone() = zone

    fun pass(millis: Long) {
        wall += millis
        elapsed += millis
        awake += millis
    }

    fun sleep(millis: Long) {
        wall += millis
        elapsed += millis
    }

    fun reboot(downFor: Long = MINUTE) {
        wall += downFor
        elapsed = 20 * SECOND
        awake = 20 * SECOND
        boot++
    }
}

internal class MemoryStore<T>(var saved: T? = null) : DocumentStore<T> {
    var writes = 0
    var failWrites = false
    var problem: StoreProblem? = null

    override fun read(): Loaded<T> = Loaded(saved, problem)
    override fun write(value: T) {
        if (failWrites) throw java.io.IOException("full")
        writes++
        saved = value
    }
}

internal class Device(val scope: CoroutineScope, val clock: FakeClock = FakeClock(), val store: MemoryStore<PlayHistory> = MemoryStore()) {
    val tracker = PlayTracker(Kept(store, PlayHistory(), scope), clock, scope)
    val history get() = tracker.history.value

    /** A new process: memory is gone, the file and the device's clocks are not. */
    fun restartLoft() = Device(scope, clock, store)
}

/** A history made by really playing, so tests never lean on how it is stored. */
internal fun played(vararg plays: Triple<String, Long, Long>, zone: ZoneId = BERLIN, system: (String) -> String = { "psx" }): PlayHistory =
    plays.fold(PlayHistory()) { history, (game, startedAt, length) ->
        val start = Moment(startedAt, 1_000, 1_000, 1)
        val end = Moment(startedAt + length, 1_000 + length, 1_000 + length, 1)
        history.started(game, system(game), start).settled(end, zone, PlayRules(), afterRestart = false).first
    }
