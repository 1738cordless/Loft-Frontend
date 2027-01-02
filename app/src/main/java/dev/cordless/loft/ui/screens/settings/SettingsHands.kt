package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxBlock
import dev.cordless.loft.ui.components.BoxGrid
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.KeyCap
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.LocalGuidance
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Only the current level owns touch targets. The shell's cursor follows it across levels. */
@Composable
fun SettingsHands(model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val active = LocalHandsActive.current && !model.editingKey
    FocusArea(modifier, active) {
        val target = model.level to model.section.takeIf { model.level == Level.Rows }
        TakeTurns(target, Modifier.fillMaxSize()) { shown ->
            when (shown.first) {
                Level.Sections -> Categories(model, onResult)
                Level.Rows -> Controls(model, requireNotNull(shown.second), onResult)
                Level.Reading -> {
                    val page = model.page
                    Column(Modifier.fillMaxSize().padding(horizontal = Space.x2)) {
                        BackTitle(stringResource(page.title), Modifier.fillMaxWidth()) { onResult(model.goBack()) }
                        ReadingPane(model.readingOf(page), active && target == shown, Modifier.weight(1f).fillMaxWidth()) { ReaderText(page) }
                    }
                }
            }
            if (shown != target) Box(Modifier.fillMaxSize().onTap { })
        }
    }
}

/** Two shelves on either display. Keep the same physical neighbours when the panels swap. */
@Composable
private fun Categories(model: SettingsModel, onResult: (PadResult) -> Unit) {
    val columns = SettingsModel.CATEGORY_COLUMNS
    val focus = model.sections.focus
    val entries = model.categories
    val rows = (entries.size + columns - 1) / columns
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = pageFoot).padding(Size.marginHands), Alignment.Center) {
        val width = (maxWidth - Size.gap * (columns - 1)) / columns
        val height = (maxHeight - Size.gap * (rows - 1)) / rows
        val large = height >= Size.iconLg + Size.touch + Space.x6
        val stacked = large || (width < Size.feature * 2 && height >= Size.touch * 2)
        val plate = when {
            large && height >= Size.touch * 3 -> Size.iconLg + Space.x3
            large -> Size.iconLg
            else -> Space.x8
        }
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Size.gap)) {
            repeat(rows) { y ->
                Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(Size.gap)) {
                    repeat(columns) cell@{ x ->
                        val index = y * columns + x
                        if (index >= entries.size) return@cell
                        val section = Section.entries[index]
                        val summary = entries[index].value
                        BoxBlock(
                            index == focus, section.hue, { onResult(model.sections.activate(index)) },
                            Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            if (stacked) {
                                Column(
                                    Modifier.align(Alignment.Center).padding(horizontal = Space.x2),
                                    Arrangement.spacedBy(Space.x2), Alignment.CenterHorizontally,
                                ) {
                                    IconPlate(section.icon, section.hue, plate)
                                    CategoryName(section, summary, Alignment.CenterHorizontally)
                                }
                            } else {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = Space.x3),
                                    Arrangement.spacedBy(Space.x2, Alignment.CenterHorizontally), Alignment.CenterVertically,
                                ) {
                                    if (width >= Size.feature * 2) IconPlate(section.icon, section.hue, Space.x8)
                                    CategoryName(section, summary, Alignment.Start)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryName(section: Section, summary: UiText?, alignment: Alignment.Horizontal) {
    Column(horizontalAlignment = alignment) {
        LoftText(stringResource(section.label), Loft.type.headline)
        summary?.let { LoftText(it.get(), Loft.type.label, color = Loft.colors.textSecondary) }
    }
}

/** Keep Themes and Customize, and Buttons and Nintendo X/Y, together on either panel. */
@Composable
private fun Controls(model: SettingsModel, section: Section, onResult: (PadResult) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = pageFoot)) {
        val short = maxHeight < Size.touch * 5
        // On a shallow display, put Back beside the shelf so the picker still fits above the hints.
        val rail = if (short) Size.touch + Space.x2 else 0.dp
        val twoPairs = maxWidth - rail - Size.marginHands * 2 >= Size.feature * 8 + Size.gap * 3
        val columns = if (twoPairs && section == Section.Look) SettingsModel.COLUMNS * 2 else SettingsModel.COLUMNS
        val header = if (short) 0.dp else Size.touch + Space.x2
        if (short) {
            Column(
                Modifier.width(rail).fillMaxHeight().onTap { onResult(model.goBack()) },
                Arrangement.spacedBy(Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                IconPlate(section.icon, section.hue, Space.x8)
                LoftIcon(R.drawable.ic_caret_left, tint = Loft.colors.textSecondary, description = stringResource(R.string.hint_back))
            }
        } else {
            SectionStrip(section, onBack = { onResult(model.goBack()) }, onStep = { onResult(model.step(it)) })
        }
        // Remount only on a page change. The row model retains the selected id; the grid starts
        // at that row rather than inheriting the previous page's scroll offset.
        Box(Modifier.fillMaxSize().padding(start = rail, top = header), Alignment.Center) {
            BoxGrid(
                model.listOf(section), onResult, Modifier.fillMaxWidth(), model.level == Level.Rows && model.section == section,
                padding = PaddingValues(horizontal = Size.marginHands, vertical = Space.x3),
                hue = section.hue, columns = columns, fitTab = true,
            )
        }
    }
}

/** A quiet index, not another focus level. Touch and shoulders use the same page change. */
@Composable
private fun SectionStrip(section: Section, onBack: () -> Unit, onStep: (Int) -> Unit) {
    val here = section.ordinal
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Space.x3, vertical = Space.x1)) {
        val full = maxWidth >= Size.touch * Section.entries.size + Size.feature * 2 + Space.x8 * 2
        val hints = LocalGuidance.current
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BackTitle(stringResource(section.label), Modifier.weight(1f), onBack)
            if (hints && here > 0) KeyCap(PadButton.L1, Modifier.onTap { onStep(-1) })
            else if (hints) Spacer(Modifier.width(Space.x6))
            Section.entries.forEachIndexed { index, target ->
                if (!full && kotlin.math.abs(index - here) > 1) return@forEachIndexed
                val current = target == section
                val tap = if (current) Modifier else Modifier.onTap { onStep(index - here) }
                Box(Modifier.size(Size.touch).then(tap).semantics { selected = current }, Alignment.Center) {
                    if (current) IconPlate(target.icon, target.hue, Space.x8)
                    else LoftIcon(target.icon, tint = Loft.colors.textSecondary, description = stringResource(target.label))
                }
            }
            if (hints && here < Section.entries.lastIndex) KeyCap(PadButton.R1, Modifier.onTap { onStep(1) })
            else if (hints) Spacer(Modifier.width(Space.x6))
        }
    }
}

@Composable
private fun BackTitle(title: String, modifier: Modifier, onBack: () -> Unit) {
    Row(
        modifier.height(Size.touch).onTap { onBack() }.padding(horizontal = Space.x1),
        Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
    ) {
        LoftIcon(R.drawable.ic_caret_left, tint = Loft.colors.textSecondary, description = stringResource(R.string.hint_back))
        LoftText(title, Loft.type.headline)
    }
}
