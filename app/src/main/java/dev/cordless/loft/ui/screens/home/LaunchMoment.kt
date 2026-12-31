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
