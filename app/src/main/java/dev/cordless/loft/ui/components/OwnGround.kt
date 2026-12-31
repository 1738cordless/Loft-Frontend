package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.cordless.loft.loft
import dev.cordless.loft.ui.screens.home.widgets.PictureView
import dev.cordless.loft.ui.screens.home.widgets.rememberPicture
import dev.cordless.loft.ui.theme.Loft

/** A picture of the player's own behind everything, read at the size of the screen. */
@Composable
internal fun OwnGround(name: String, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val pictures = LocalContext.current.loft.themePictures
    val picture = rememberPicture(pictures, name, constraints.maxWidth, constraints.maxHeight, fill = true) { }
    PictureView(picture, playing = !Loft.reduceMotion, Modifier.fillMaxSize())
}
