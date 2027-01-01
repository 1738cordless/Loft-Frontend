package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.cordless.loft.R
import dev.cordless.loft.data.scrape.Framing
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.alignment
import dev.cordless.loft.ui.components.fill
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Shapes
import java.io.File

/** Show only the resulting crop, not a crop box over a dimmed copy of the original. */
@Composable
internal fun FramingView(
    file: File, picture: Float, window: Float, now: Framing, onChange: (Framing) -> Unit,
    modifier: Modifier = Modifier, version: Long = 0L, fitWhole: Boolean = false,
) {
    val latest by rememberUpdatedState(now)
    val change by rememberUpdatedState(onChange)
    val context = LocalContext.current
    val request = remember(context, file, version) {
        ImageRequest.Builder(context).data(file).memoryCacheKey("${file.path}:$version").build()
    }
    var failed by remember(request) { mutableStateOf(false) }
    Box(modifier.fillMaxSize(), Alignment.Center) {
        if (failed) LoftText(stringResource(R.string.home_picture_unreadable), Loft.type.body, maxLines = 2)
        else AsyncImage(
            request, contentDescription = null,
            modifier = Modifier.aspectRatio(window).clip(Shapes.sm).background(Loft.colors.bgBase)
                .pointerInput(request, picture, window) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (size.width > 0 && size.height > 0) {
                            change(latest.gesture(pan.x / size.width, pan.y / size.height, zoom, picture, window))
                        }
                    }
                },
            contentScale = if (fitWhole && now.isPlain && !fills(picture, window)) ContentScale.Fit else now.fill,
            alignment = now.alignment,
            onError = { failed = true },
        )
    }
}
