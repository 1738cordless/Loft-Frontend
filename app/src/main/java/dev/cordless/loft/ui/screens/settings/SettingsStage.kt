package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.HapticLevel
import dev.cordless.loft.core.settings.HomeMoves
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.OnScene
import dev.cordless.loft.ui.components.SCENE_LEAN
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.library.Measure
import dev.cordless.loft.ui.screens.library.MeasureBoard
import dev.cordless.loft.ui.screens.settings.SettingsModel.Rows
import dev.cordless.loft.ui.shell.CaptionRoom
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.shell.StageCaption
import dev.cordless.loft.ui.theme.LocalGuidance
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftTheme
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** A live drawing of the focused setting, and one line about it on the bar in the corner. */
@Composable
fun SettingsStage(model: SettingsModel, modifier: Modifier) = OnScene(model.hue, modifier) {
    val insets = LocalStageInsets.current
    val bottom = if (LocalGuidance.current) CaptionRoom else insets.calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
        TakeTurns(
            model.preview,
            Modifier.fillMaxSize().padding(top = insets.calculateTopPadding(), bottom = bottom)
                .padding(horizontal = Size.marginStage * 2, vertical = Space.x4),
            Alignment.Center, grow = Motion.DOMINO_FROM,
        ) { Drawing(it, model) }
        model.stageRow?.let { row -> StageCaption(row) }
    }
}

@Composable
private fun Drawing(preview: Preview, model: SettingsModel) {
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        when (preview) {
            Preview.Themes -> ThemePicture(model.host.saved.recipe, Modifier.fillMaxSize(), isWide = true)
            Preview.Buttons -> ButtonsPreview(
                model.previewOption(Rows.BUTTONS)?.let { GlyphStyle.entries[it] } ?: model.host.saved.glyphs, maxWidth, maxHeight,
            )
            Preview.Motion -> MotionPreview(model.host.saved.reduceMotion, model.previewOption(Rows.WEIGHT) ?: model.host.saved.outlineWeight)
            Preview.Rest -> RestPreview(model.previewRestMinutes, LocalContext.current.loft.status.time.substringBefore(' '))
            Preview.Level -> LevelPreview(model.host.saved.soundVolume, model.host.saved.soundsOn)
            Preview.Pulse -> PulsePreview(
                model.previewOption(Rows.STRENGTH)?.let { HapticLevel.entries[it] } ?: model.host.saved.haptics,
                model.host.canVibrate, model.pulse,
            )
            Preview.Panels -> PanelsPreview(model, maxWidth, maxHeight)
            Preview.Folders -> Lines((model.host as? AppSettingsHost)?.folderLines.orEmpty(), R.drawable.ic_folder)
            Preview.Pictures -> Lines((model.host as? AppSettingsHost)?.pictureLines.orEmpty(), R.drawable.ic_image)
            Preview.Art -> Mark(R.drawable.ic_art)
            Preview.Home -> HomePreview(
                model.previewOption(Rows.HOME)?.let { it in HomeMoves.entries.indices } ?: (model.host.homeIsGrid != false),
                maxWidth, maxHeight,
            )
            Preview.Hidden -> Mark(R.drawable.ic_eye_off)
            Preview.Version -> VersionPreview(model.host.version, model.host.lastChecked)
            Preview.Wordmark -> WordmarkPreview(model.host.version, compact = false)
            Preview.Privacy -> Mark(R.drawable.ic_shield)
            Preview.Debug -> Mark(R.drawable.ic_bug)
            Preview.Reset -> Mark(R.drawable.ic_reset)
        }
    }
}

/** What the library is made of, on a board. Without anything to measure the sign has to do. */
@Composable
private fun BoxWithConstraintsScope.Lines(lines: List<Measure>, icon: Int) {
    if (lines.isEmpty()) return Mark(icon)
    val wide = minOf(maxWidth, maxHeight * BOARD_SHAPE)
    val edge = Space.x6
    // As high as its lines ask for, so one folder does not float in an empty field.
    val high = minOf(maxHeight, wide / BOARD_SHAPE, (Size.iconLg + Space.x3) * lines.size - Space.x3 + edge * 2)
    Box(Modifier.size(wide, high).piece(Radius.lg, Lift.Float).padding(edge)) {
        // The stage already fades in. Keep the measured ROM totals at rest rather than replaying
        // the board's zero-to-full spring every time focus crosses Library.
        LoftTheme(reduceMotion = true, recipe = Loft.recipe) { MeasureBoard(lines, icon) }
    }
}

private const val BOARD_SHAPE = 1.7f

@Composable
private fun Mark(icon: Int) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    MarkTile(icon, Loft.colors.accent, minOf(maxHeight, MarkSize), Modifier.graphicsLayer { rotationZ = SCENE_LEAN / 2 })
}

private val MarkSize = 168.dp
