package dev.cordless.loft.core.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.settings.LoftSettings
import kotlinx.coroutines.CoroutineScope

class Updater(
    private val context: Context,
    private val main: CoroutineScope,
    private val io: CoroutineScope,
    private val settings: JsonStore<LoftSettings>,
) {
    /** True when a newer version is known, for the dot on the dock and the quick menu. */
    var updateReady by mutableStateOf(false)
        private set

    fun checkIfDue() = Unit
}
