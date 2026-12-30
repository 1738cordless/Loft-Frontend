package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Words on the left, a live drawing of the focused setting on the right. */
@Composable
fun SettingsStage(model: SettingsModel, modifier: Modifier) {
    val single = LocalSingleScreen.current
    Row(
        modifier.padding(LocalStageInsets.current).padding(horizontal = if (single) Size.marginHands else Size.marginStage),
        Arrangement.spacedBy(Space.x6),
        Alignment.CenterVertically,
    ) {
        AnimatedContent(
            model.focused?.id, Modifier.weight(WORDS),
            transitionSpec = { ContentTransform(fadeIn(tween(Motion.FAST)), fadeOut(tween(Motion.FAST)), sizeTransform = null) },
            contentAlignment = Alignment.CenterStart,
            label = "setting words",
        ) { id ->
            // The leaving words belong to a row that may be on another level, so look it up by its own id.
            model.rowById(id)?.let { Words(it, compact = single) }
        }
        AnimatedContent(
            model.preview,
            Modifier.weight(1f - WORDS).fillMaxHeight().padding(vertical = if (single) Space.x2 else Space.x6),
            transitionSpec = { ContentTransform(fadeIn(tween(Motion.FAST)), fadeOut(tween(Motion.FAST)), sizeTransform = null) },
            contentAlignment = Alignment.Center,
            label = "setting preview",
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
    is RowItem.Header -> null
}

@Composable
private fun Drawing(preview: Preview, model: SettingsModel, compact: Boolean) {
    val saved = model.host.saved
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        when (preview) {
            Preview.Themes -> ThemesPreview(saved.theme, maxHeight)
            Preview.Buttons -> ButtonsPreview(saved.glyphs, maxWidth, maxHeight)
            Preview.Motion -> MotionPreview(saved.reduceMotion)
            Preview.Level -> LevelPreview(saved.soundVolume, saved.soundsOn)
            Preview.Pulse -> PulsePreview(saved.haptics, model.host.canVibrate, model.pulse)
            Preview.Panels -> PanelsPreview(model, maxWidth, maxHeight)
            Preview.Version -> VersionPreview(model.host.version, model.host.lastChecked)
            Preview.Wordmark -> WordmarkPreview(model.host.version, compact)
            Preview.Privacy -> Mark(R.drawable.ic_shield)
            Preview.Debug -> Mark(R.drawable.ic_bug)
            Preview.Reset -> Mark(R.drawable.ic_reset)
        }
    }
}

@Composable
private fun Mark(icon: Int) = IconPlate(icon, Loft.colors.accent, MarkSize)

private val MarkSize = 96.dp
