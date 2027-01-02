package dev.cordless.loft.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pressScale
import dev.cordless.loft.ui.screens.settings.SettingsModel.Rows
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.LocalGuidance
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Group by identity rather than position: removing a conditional row never orphans a heading. */
@StringRes
internal fun groupOf(id: String): Int? = when (id) {
    Section.Library.name, Section.Art.name -> R.string.more_library
    Section.About.name -> R.string.settings_about
    Rows.BUTTONS, Rows.NINTENDO_LETTERS, "ui hints", "face hints" -> R.string.settings_group_controls
    Rows.HOME, Rows.EMPTY_CELLS, Rows.REST -> R.string.settings_group_home
    Rows.OUTLINE, Rows.WEIGHT, Rows.MOTION, Rows.INTRO -> R.string.settings_group_motion
    Rows.STRENGTH, Rows.TEST -> R.string.settings_vibration
    Rows.DATE, Rows.PERCENT -> R.string.settings_group_status
    Rows.PICTURES, Rows.HIDDEN -> R.string.settings_group_library
    Rows.KEY, Rows.GET_KEY, Rows.CHECK_KEY, Rows.REMOVE_KEY -> R.string.art_key
    Rows.CREDITS, Rows.PRIVACY -> R.string.settings_group_info
    Rows.RESET, Rows.DEBUG -> R.string.settings_group_manage
    else -> null
}

@Composable
internal fun GroupBreak(@StringRes group: Int?, named: Boolean, compact: Boolean) {
    if (named && group != null) {
        LoftText(
            stringResource(group), Loft.type.label,
            Modifier.padding(start = Space.x4, top = Space.x4, bottom = Space.x2).semantics { heading() },
            Loft.colors.textSecondary,
        )
    } else Spacer(Modifier.height(if (compact) Space.x2 else Space.x3))
}

/** The outline follows the preview. Only a checkmark indicates a confirmed option. */
@Composable
internal fun SettingLine(
    row: RowItem,
    option: Int?,
    first: Boolean,
    last: Boolean,
    compact: Boolean,
    valueWidth: Dp,
    category: Boolean,
    focused: Boolean,
    held: Boolean,
    tap: (() -> Unit)?,
    adjust: (PadEvent) -> Unit,
) {
    val colors = Loft.colors
    val choice = row as? RowItem.Choice
    val action = row as? RowItem.Action
    val name = if (option == null) row.label else requireNotNull(choice).options[option]
    val checked = option != null && option == choice?.selected
    val danger = action?.isDanger == true || row.id == Rows.RESET
    val hue = if (danger) colors.danger else row.hue
    val top = if (first) Radius.md else 0.dp
    val bottom = if (last) Radius.md else 0.dp
    val press = pressScale(focused)
    val lit = focused && LocalPadInUse.current
    val description = if (option == null && LocalSingleScreen.current && LocalGuidance.current) row.about else null
    val reading = if (option != null) null else when (row) {
        is RowItem.Toggle -> stringResource(if (row.isOn) R.string.value_on else R.string.value_off)
        is RowItem.Choice -> row.options.getOrNull(row.selected)?.get()
        is RowItem.Action -> row.value?.get()
        is RowItem.Slider -> stringResource(R.string.settings_of_steps, row.value, row.steps)
        else -> null
    }
    Row(
        Modifier.fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(top, top, bottom, bottom))
            .drawBehind {
                if (!first && !lit) drawLine(
                    colors.line, Offset(Space.x4.toPx(), 0f), Offset(size.width - Space.x4.toPx(), 0f), Size.hairline.toPx(),
                )
            }
            .focusTarget(focused && !held, Radius.md, scale = 1f, hue = hue, snug = true)
            .then(if (lit && !held) Modifier.background(colors.surfaceFocused, Shapes.md) else Modifier)
            .then(if (tap == null) Modifier else Modifier.onTap { tap() })
            .semantics {
                if (option != null) selected = checked
                if (!row.enabled) disabled()
            }
            .heightIn(min = if (compact) Size.touch else Size.row + Space.x2)
            .graphicsLayer {
                alpha = if (row.enabled) 1f else Motion.DISABLED_ALPHA
                scaleX = press()
                scaleY = scaleX
            }
            .padding(horizontal = Space.x4),
        Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        if (category) row.icon?.let { LoftIcon(it, size = Size.iconMd, tint = colors.ringFor(hue)) }
        Column(Modifier.weight(1f).padding(vertical = Space.x2), Arrangement.spacedBy(Space.x1)) {
            LoftText(
                name.get(), if (category) Loft.type.headline else Loft.type.body,
                color = if (danger) colors.danger else colors.textPrimary, maxLines = 2,
            )
            if (description != null) LoftText(description.get(), Loft.type.label, color = colors.textSecondary, maxLines = 3)
        }
        when {
            checked -> LoftIcon(R.drawable.ic_check, size = Size.iconMd, tint = colors.textPrimary)
            held && reading != null -> VolumeControl(reading, focused, adjust)
            reading != null -> LoftText(
                reading, Loft.type.label, Modifier.widthIn(max = valueWidth), colors.textSecondary,
                maxLines = 2, align = TextAlign.End,
            )
        }
        if (action?.icon == R.drawable.ic_external && !category) {
            LoftIcon(R.drawable.ic_external, size = Size.iconXs, tint = colors.textSecondary)
        } else if (category || action?.goesDeeper == true || (choice != null && option == null)) {
            LoftIcon(R.drawable.ic_caret_right, size = Size.iconXs, tint = colors.textSecondary)
        }
    }
}

@Composable
private fun VolumeControl(value: String, focused: Boolean, adjust: (PadEvent) -> Unit) {
    Row(
        Modifier.focusTarget(focused, Radius.sm, scale = 1f, snug = true),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Size.touch).onTap { adjust(PadEvent(PadAction.Left)) }, Alignment.Center) {
            LoftIcon(R.drawable.ic_caret_left, description = stringResource(R.string.settings_quieter))
        }
        LoftText(value, Loft.type.label)
        Box(Modifier.size(Size.touch).onTap { adjust(PadEvent(PadAction.Right)) }, Alignment.Center) {
            LoftIcon(R.drawable.ic_caret_right, description = stringResource(R.string.settings_louder))
        }
    }
}
