package dev.cordless.loft.core.device

import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import dev.cordless.loft.BuildConfig
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** The last 200 things worth knowing when something behaves oddly on a device. Never leaves it. */
object DebugLog {
    data class Line(val time: String, val area: String, val message: String)

    private const val LIMIT = 200
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val entries = mutableStateListOf<Line>()
    val lines: List<Line> get() = entries

    @Synchronized
    fun add(area: String, message: String) {
        if (BuildConfig.DEV_TOOLS) Log.i("Loft", "$area: $message")
        entries.add(0, Line(LocalTime.now().format(clock), area, message))
        if (entries.size > LIMIT) entries.removeAt(entries.lastIndex)
    }
}
