package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Knows whether something solid lies over the whole ground of a screen. Then nobody can see that ground, so it is
 * neither drawn nor moved. It is there again the moment whatever hides it begins to leave.
 */
internal class Cover {
    private val over = mutableStateListOf<() -> Boolean>()

    fun hides(): Boolean = over.any { it() }
    fun add(lies: () -> Boolean) { over += lies }
    fun remove(lies: () -> Boolean) { over -= lies }
}

internal val LocalCover = staticCompositionLocalOf<Cover?> { null }

/** True while a page stands still and nothing of what is behind it shines through. To be read while drawing. */
internal val LocalSettled = staticCompositionLocalOf { { false } }

/** Whether a scene here is the lowest thing on its page, from edge to edge. */
internal val LocalIsLowest = staticCompositionLocalOf { false }

/** Says that what it is put next to hides the ground, for as long as the page around it stands still. */
@Composable
internal fun HidesGround() {
    val cover = LocalCover.current ?: return
    val settled = LocalSettled.current
    val window = LocalWindowInfo.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    DisposableEffect(cover, settled) {
        val lies = { settled() && size.covers(window.containerSize) }
        cover.add(lies)
        onDispose { cover.remove(lies) }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it })
}

internal fun IntSize.covers(screen: IntSize) = screen.width > 0 && screen.height > 0 && width >= screen.width && height >= screen.height

/** A ground that is left out once [cover] has hidden it for a while, and is back at once when it no longer does. */
@Composable
internal fun Uncovered(cover: Cover, content: @Composable () -> Unit) {
    var hasRested by remember(cover) { mutableStateOf(false) }
    LaunchedEffect(cover) {
        snapshotFlow { cover.hides() }.collectLatest { hides ->
            if (hides) delay(Motion.GROUND_RESTS)
            hasRested = hides
        }
    }
    val isHidden by remember(cover) { derivedStateOf { hasRested && cover.hides() } }
    CompositionLocalProvider(LocalDrift provides (LocalDrift.current && !isHidden)) {
        Box(Modifier.fillMaxSize().drawWithContent { if (!isHidden) drawContent() }) { content() }
    }
}
