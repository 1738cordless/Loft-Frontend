package dev.cordless.loft.ui.screens.debug

import android.os.Debug

/** Megabytes. [total] is what Android charges Loft for, including its share of system code. */
data class MemoryUse(val total: Int, val java: Int, val native: Int)

/** Takes tens of milliseconds, so never call this on the main thread. */
fun readMemory(): MemoryUse {
    val runtime = Runtime.getRuntime()
    return MemoryUse(
        total = (Debug.getPss() / KB).toInt(),
        java = ((runtime.totalMemory() - runtime.freeMemory()) / KB / KB).toInt(),
        native = (Debug.getNativeHeapAllocatedSize() / KB / KB).toInt(),
    )
}

private const val KB = 1024L
