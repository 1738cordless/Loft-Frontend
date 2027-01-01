package dev.cordless.loft.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import dev.cordless.loft.core.settings.PictureFit
import dev.cordless.loft.loft
import dev.cordless.loft.ui.screens.home.widgets.Playing
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion

/** A picture or film of the player's own behind everything, read at the size of the screen. It moves only while somebody is there. */
@Composable
internal fun OwnGround(name: String, fit: PictureFit = PictureFit.Fill, blur: Int = 0, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val shared = LocalContext.current.loft.themePictures.shared.remember(name, constraints.maxWidth, constraints.maxHeight, blur)
    Playing(shared, LocalDrift.current && !Loft.reduceMotion)
    val isReady = shared.picture?.isReady == true
    // One that is there already is there at once. Only the first time it comes in softly.
    val shown = remember(shared) { Animatable(if (isReady) 1f else 0f) }
    LaunchedEffect(shared, isReady) { if (isReady) shown.animateTo(1f, Motion.base()) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.drawBehind { shared.picture?.run { draw(whole = fit == PictureFit.Whole) } },
    )
}
