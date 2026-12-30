package dev.cordless.loft.ui.screens.home

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * Loft's centred prompt for picking Top screen or Bottom screen when launching on a dual-screen
 * device. Rendered inside [dev.cordless.loft.ui.components.Sheet], so it shares Shiro/Kuro
 * cushions, the single travelling focus outline, and D-pad/A/B controls.
 */
object LaunchChooser {
    const val TOP = "launch_top"
    const val BOTTOM = "launch_bottom"

    fun menu(
        face: SheetFace,
        defaultScreen: LaunchScreen = LaunchScreen.Top,
        close: () -> Unit,
        onPick: (LaunchScreen) -> PadResult,
        onCancel: () -> Unit = {},
    ): MenuSpec {
        var picked = false
        val spec = MenuSpec(
            face = { face },
            onClosed = { if (!picked) onCancel() },
        ) {
            listOf(
                RowItem.Action(
                    id = TOP,
                    label = text(R.string.home_screen_top),
                    about = text(R.string.launch_pick_top_about),
                    icon = R.drawable.ic_caret_up,
                ) {
                    picked = true
                    close()
                    onPick(LaunchScreen.Top)
                },
                RowItem.Action(
                    id = BOTTOM,
                    label = text(R.string.home_screen_bottom),
                    about = text(R.string.launch_pick_bottom_about),
                    icon = R.drawable.ic_caret_down,
                ) {
                    picked = true
                    close()
                    onPick(LaunchScreen.Bottom)
                },
            )
        }
        if (defaultScreen == LaunchScreen.Bottom) spec.list.focusOn(BOTTOM)
        return spec
    }
}

@get:StringRes
val LaunchPreference.label: Int
    get() = when (this) {
        LaunchPreference.Ask -> R.string.launch_screen_ask
        LaunchPreference.Top -> R.string.home_screen_top
        LaunchPreference.Bottom -> R.string.home_screen_bottom
    }

/**
 * Stage visual while the screen chooser is open: the item's own artwork beside a calm two-panel
 * silhouette whose lit panel follows the focused choice.
 */
@Composable
fun LaunchScreenPoster(focusedRowId: String?, hue: Color?, art: @Composable (Dp) -> Unit) {
    val topLit by animateFloatAsState(
        if (focusedRowId != LaunchChooser.BOTTOM) 1f else 0f,
        Motion.focus(Loft.reduceMotion),
        label = "top panel",
    )
    val colors = Loft.colors
    val ring = colors.ringFor(hue)
    Row(
        Modifier.fillMaxSize(),
        Arrangement.spacedBy(Space.x8, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) { art(PosterMark) }
        Canvas(Modifier.size(Size.feature + Space.x4, PosterMark)) {
            val hinge = Space.x2.toPx()
            val stroke = Size.focusStroke.toPx()
            val border = Size.hairline.toPx() * 1.5f
            val corner = CornerRadius(Radius.sm.toPx())
            val inset = stroke / 2
            val topWidth = size.width - inset * 2
            val panelHeight = (size.height - hinge - inset * 2) / 2
            val topRect = Offset(inset, inset) to DrawSize(topWidth, panelHeight)
            val bottomWidth = topWidth * BOTTOM_WIDTH_RATIO
            val bottomRect = Offset((size.width - bottomWidth) / 2, inset + panelHeight + hinge) to DrawSize(bottomWidth, panelHeight)

            fun drawPanel(at: Offset, rectSize: DrawSize, lit: Float) {
                drawRoundRect(colors.surface, at, rectSize, corner)
                if (lit > 0f) drawRoundRect(ring, at, rectSize, corner, alpha = PANEL_FILL * lit)
                drawRoundRect(colors.textMuted, at, rectSize, corner, Stroke(border))
                if (lit > 0f) drawRoundRect(ring, at, rectSize, corner, Stroke(stroke), alpha = lit)
            }

            drawPanel(topRect.first, topRect.second, topLit)
            drawPanel(bottomRect.first, bottomRect.second, 1f - topLit)
        }
    }
}

private const val BOTTOM_WIDTH_RATIO = 0.84f
private const val PANEL_FILL = 0.18f
