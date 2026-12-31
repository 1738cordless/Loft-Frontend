package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.OnScene
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SCENE_LEAN
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.library.Measure
import dev.cordless.loft.ui.screens.library.MeasureBoard
import dev.cordless.loft.ui.shell.CaptionRoom
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.shell.StageCaption
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** A live drawing of the focused setting, and one line about it on the bar in the corner. */
@Composable
fun SettingsStage(model: SettingsModel, modifier: Modifier) = OnScene(model.hue, modifier) {
    val single = LocalSingleScreen.current
    if (!single) {
        Box(Modifier.fillMaxSize()) {
            TakeTurns(
                model.preview,
                Modifier.fillMaxSize().padding(top = Size.statusRow, bottom = CaptionRoom)
                    .padding(horizontal = Size.marginStage * 2, vertical = Space.x4),
                Alignment.Center, grow = 0.94f,
            ) { Drawing(it, model, compact = false) }
            model.focused?.let { row -> StageCaption(row) }
        }
        return@OnScene
    }
    Row(
        Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = Size.marginStage),
        Arrangement.spacedBy(Space.x6),
        Alignment.CenterVertically,
    ) {
        TakeTurns(model.focused?.id, Modifier.weight(WORDS), Alignment.CenterStart) { id ->
            // The leaving words belong to a row that may be on another level, so look it up by its own id.
            model.rowById(id)?.let { Words(it, compact = single) }
        }
        TakeTurns(
            model.preview,
            Modifier.weight(1f - WORDS).fillMaxHeight().padding(vertical = if (single) Space.x2 else Space.x6),
            Alignment.Center, grow = 0.94f,
        ) { Drawing(it, model, compact = single) }
    }
}

private const val WORDS = 0.44f

@Composable
private fun Words(row: RowItem, compact: Boolean) {
    val type = Loft.type
    val colors = Loft.colors
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) Space.x1 else Space.x2)) {
        LoftText(row.label.get(), if (compact) type.headline else type.title, maxLines = if (compact) 1 else 2)
        if (!compact) valueOf(row)?.let { LoftText(it.get(), type.headline, color = colors.textSecondary) }
        row.about?.let {
            LoftText(
                it.get(), if (compact) type.label else type.body,
                color = colors.textSecondary, maxLines = if (compact) 4 else 7,
            )
        }
    }
}

private fun valueOf(row: RowItem): UiText? = when (row) {
    is RowItem.Toggle -> text(if (row.isOn) R.string.value_on else R.string.value_off)
    is RowItem.Choice -> row.options.getOrNull(row.selected)
    is RowItem.Slider -> text(R.string.settings_of_steps, row.value, row.steps)
    is RowItem.Action -> row.value
    is RowItem.Cards -> row.options.getOrNull(row.selected)
    is RowItem.Header, is RowItem.Gap -> null
}

@Composable
private fun Drawing(preview: Preview, model: SettingsModel, compact: Boolean) {
    val saved = model.host.saved
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        when (preview) {
            Preview.Themes -> ThemePicture(saved.recipe, Modifier.fillMaxSize(), isWide = !compact)
            Preview.Buttons -> ButtonsPreview(saved.glyphs, maxWidth, maxHeight)
            Preview.Motion -> MotionPreview(saved.reduceMotion)
            Preview.Rest -> RestPreview(saved.restAfter, LocalContext.current.loft.status.time.substringBefore(' '))
            Preview.Level -> LevelPreview(saved.soundVolume, saved.soundsOn)
            Preview.Pulse -> PulsePreview(saved.haptics, model.host.canVibrate, model.pulse)
            Preview.Panels -> PanelsPreview(model, maxWidth, maxHeight)
            Preview.Folders -> Lines((model.host as? AppSettingsHost)?.folderLines.orEmpty(), R.drawable.ic_folder, compact)
            Preview.Pictures -> Lines((model.host as? AppSettingsHost)?.pictureLines.orEmpty(), R.drawable.ic_image, compact)
            Preview.Art -> Mark(R.drawable.ic_art)
            Preview.Home -> HomePreview(model.host.homeIsGrid != false, maxWidth, maxHeight)
            Preview.Hidden -> Mark(R.drawable.ic_eye_off)
            Preview.Version -> VersionPreview(model.host.version, model.host.lastChecked)
            Preview.Wordmark -> WordmarkPreview(model.host.version, compact)
            Preview.Privacy -> Mark(R.drawable.ic_shield)
            Preview.Debug -> Mark(R.drawable.ic_bug)
            Preview.Reset -> Mark(R.drawable.ic_reset)
        }
    }
}

/** What the library is made of, on a board. Without anything to measure the sign has to do. */
@Composable
private fun BoxWithConstraintsScope.Lines(lines: List<Measure>, icon: Int, compact: Boolean) {
    if (lines.isEmpty()) return Mark(icon)
    val wide = minOf(maxWidth, maxHeight * BOARD_SHAPE)
    val edge = if (compact) Space.x3 else Space.x6
    // As high as its lines ask for, so one folder does not float in an empty field.
    val high = minOf(wide / BOARD_SHAPE, (Size.iconLg + Space.x3) * lines.size - Space.x3 + edge * 2)
    Box(Modifier.size(wide, high).piece(Radius.lg, Lift.Float).padding(edge)) { MeasureBoard(lines, icon) }
}

private const val BOARD_SHAPE = 1.7f

@Composable
private fun Mark(icon: Int) = BoxWithConstraints(contentAlignment = Alignment.Center) {
    MarkTile(icon, Loft.colors.accent, minOf(maxHeight, MarkSize), Modifier.graphicsLayer { rotationZ = SCENE_LEAN / 2 })
}

private val MarkSize = 168.dp
