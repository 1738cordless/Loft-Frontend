package dev.cordless.loft.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What is being opened right now. It swells on both screens and fills the stage, then settles by itself. */
class LaunchMoment {
    var tileId by mutableStateOf<String?>(null)

    /** The tile whose app Android would not open, until focus moves on. */
    var refused by mutableStateOf<String?>(null)

    companion object {
        const val GROWTH = 1.08f
    }
}

/**
 * Between the press and Android opening the app. The new app takes the focus away from Loft, and a button
 * let go of after that has nowhere to go: Android then says that Loft is not responding. The picture on
 * the stage is already growing meanwhile.
 */
internal const val LAUNCH_WAIT = 200L
