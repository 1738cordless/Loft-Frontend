package dev.cordless.loft.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import dev.cordless.loft.core.settings.PictureFit
import dev.cordless.loft.loft
import dev.cordless.loft.ui.screens.home.widgets.Playing
import dev.cordless.loft.ui.screens.home.widgets.SharedPictures
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.delay

/** A picture or film of the player's own behind everything, read at the size of the screen. It moves only while somebody is there. */
@Composable
internal fun OwnGround(name: String, fit: PictureFit = PictureFit.Fill, blur: Int = 0, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    // A film is set up anew for each blur, so that waits until the player has stopped turning it up or down.
    var settled by remember(name) { mutableIntStateOf(blur) }
    LaunchedEffect(name, blur) {
        if (settled != blur) delay(SETTLES)
        settled = blur
    }
    val shared = LocalContext.current.loft.themePictures.shared.remember(name, constraints.maxWidth, constraints.maxHeight, settled)
    Playing(shared, LocalDrift.current && !Loft.reduceMotion)
    val isReady = shared.picture?.isReady == true
    // One that is there already is there at once. Only the first time it comes in softly.
    val shown = remember(shared) { Animatable(if (isReady) 1f else 0f) }
    // The one before stays until this one is there, so the ground is never empty in between.
    var before by remember(name) { mutableStateOf<SharedPictures.Shared?>(null) }
    LaunchedEffect(shared, isReady) {
        if (!isReady) return@LaunchedEffect
        shown.animateTo(1f, Motion.base())
        before = shared
    }
    Box(
        Modifier.fillMaxSize().drawBehind { before?.takeIf { it !== shared }?.picture?.run { draw(whole = fit == PictureFit.Whole) } }.graphicsLayer { alpha = shown.value }.drawBehind { shared.picture?.run { draw(whole = fit == PictureFit.Whole) } },
    )
}

private const val SETTLES = 350L
