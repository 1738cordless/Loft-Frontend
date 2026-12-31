package dev.cordless.loft.ui.screens.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.ui.components.BoxBlock
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.NameTab
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Asks on which screen to play. The question is drawn as the device itself: two screens, one above the other. */
object LaunchChooser {
    const val TOP = "launch_top"
    const val BOTTOM = "launch_bottom"

    fun menu(
        face: SheetFace,
        defaultScreen: LaunchScreen = LaunchScreen.Top,
        close: () -> Unit,
        onPick: (LaunchScreen) -> PadResult,
        onCancel: () -> Unit = {},
        /** What fills the chosen screen. Without it the picture of [face] stands in its middle. */
        scene: (@Composable () -> Unit)? = null,
    ): MenuSpec {
        var picked = false
        lateinit var chooser: RowListState
        val spec = MenuSpec(
            face = { face },
            onClosed = { if (!picked) onCancel() },
            custom = { modifier, finish -> DeviceScreens(chooser, face, scene, finish, modifier) },
            columns = 0,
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
        chooser = spec.list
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

/** The device with its two screens. What is about to open already stands on the one that has focus. */
@Composable
private fun DeviceScreens(list: RowListState, face: SheetFace, scene: (@Composable () -> Unit)?, onResult: (PadResult) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
        val hinge = Space.x3
        val colors = Loft.colors
        val high = min((maxHeight - hinge) / 2, maxWidth / TOP_ASPECT)
        FocusArea(active = true) {
            Column(Modifier.padding(Space.x2), Arrangement.spacedBy(hinge), Alignment.CenterHorizontally) {
                list.items.forEachIndexed { index, row ->
                    val focused = index == list.focus
                    val aspect = if (index == 0) TOP_ASPECT else BOTTOM_ASPECT
                    BoxBlock(
                        focused, face.hue ?: Loft.colors.accent, { onResult(list.activate(index)) },
                        Modifier.size(high * aspect, high), solid = focused && scene != null, crate = false,
                    ) {
                        if (scene != null) {
                            FilledScreen(focused, row.label.get(), face.hue ?: colors.accent, colors, scene)
                            return@BoxBlock
                        }
                        TakeTurns(focused, Modifier.fillMaxSize().padding(bottom = Size.iconLg), Alignment.Center, grow = 0.8f) { here ->
                            val art = face.art
                            if (here && art != null) art(min(high * 0.5f, PlayMark)) else if (here) LoftIcon(R.drawable.ic_play, size = Size.iconLg)
                        }
                        LoftText(
                            row.label.get(), Loft.type.body,
                            Modifier.align(if (focused) Alignment.BottomCenter else Alignment.Center).padding(bottom = if (focused) Space.x2 else 0.dp),
                            if (focused) Loft.colors.textPrimary else Loft.colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/** A small screen: filled with the game when it is the chosen one, quiet with only its name when it is not. */
@Composable
private fun BoxScope.FilledScreen(chosen: Boolean, name: String, hue: Color, paper: LoftColors, scene: @Composable () -> Unit) {
    if (!chosen) return LoftText(name, Loft.type.body, Modifier.align(Alignment.Center), paper.textSecondary)
    Box(Modifier.fillMaxSize().padding(Size.rim).clip(RoundedCornerShape(Radius.md - Size.rim))) { scene() }
    NameTab(name, R.drawable.ic_play, hue, paper, isBig = false)
}

private val PlayMark = 88.dp
private const val TOP_ASPECT = 16f / 9
private const val BOTTOM_ASPECT = 1.15f

/** What is about to open, large, on the stage. */
@Composable
fun LaunchScreenPoster(art: @Composable (Dp) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    art(min(maxWidth, maxHeight) * 0.8f)
}
