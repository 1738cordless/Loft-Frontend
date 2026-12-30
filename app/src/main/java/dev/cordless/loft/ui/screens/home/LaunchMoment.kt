package dev.cordless.loft.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The app being opened right now. Its icon swells on both screens, then settles by itself. */
class LaunchMoment {
    var tileId by mutableStateOf<String?>(null)

    /** The tile whose app Android would not open, until focus moves on. */
    var refused by mutableStateOf<String?>(null)

    companion object {
        const val GROWTH = 1.08f
    }
}
