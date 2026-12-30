package dev.cordless.loft.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

@Composable
internal fun HomeGridView(
    grid: HomeGrid,
    widgets: HomeWidgets,
    columns: Int,
    onCell: (slot: Int, hold: Boolean) -> Unit,
    onPage: (Int) -> Unit,
) {
    val colors = Loft.colors
    val rows = HomeGrid.PER_PAGE / columns
    val gap = if (LocalSingleScreen.current) Space.x3 else Space.x4
    val active = LocalHandsActive.current
    val empty = lerp(colors.surface, colors.shade, if (colors.isLight) 0.1f else 0.22f)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val edge = minOf(
            (maxWidth - Size.marginHands * 2 - gap * (columns - 1)) / columns,
            (maxHeight - Space.x3 - Size.touch - gap * (rows - 1)) / rows,
        ).coerceAtLeast(Size.rim * 2)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = Space.x3)) {
            PageStrip(grid.page, onPage)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                repeat(rows) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(columns) { column ->
                            val slot = grid.page * HomeGrid.PER_PAGE + row * columns + column
                            val tile = grid.at(slot)
                            val focused = active && grid.cursor == slot
                            val label = tile?.app?.label ?: stringResource(R.string.home_grid_cell, slot + 1)
                            LoftTile(
                                focused = focused,
                                onTap = { onCell(slot, false) },
                                modifier = Modifier.size(edge).semantics { contentDescription = label },
                                onLongPress = if (tile != null && !grid.moving) { { onCell(slot, true) } } else null,
                                radius = Radius.lg,
                                hue = tile?.let { widgets.of(it).tint(it) },
                                solid = tile != null,
                            ) {
                                if (tile == null) {
                                    val lit = focused && LocalPadInUse.current
                                    Box(
                                        Modifier.fillMaxSize().background(if (lit) colors.surfaceFocused else empty)
                                            .border(Size.hairline, colors.line, Shapes.lg),
                                        Alignment.Center,
                                    ) {
                                        if (lit) LoftIcon(R.drawable.ic_plus, size = Size.iconMd, tint = colors.focusRing)
                                    }
                                } else {
                                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                                        widgets.of(tile).Art(tile, edge - Size.rim * 2)
                                    }
                                    if (focused && grid.moving) {
                                        Box(
                                            Modifier.align(Alignment.BottomEnd).padding(Space.x1)
                                                .size(Space.x8).background(colors.surfaceFocused, CircleShape),
                                            Alignment.Center,
                                        ) {
                                            LoftIcon(if (grid.swapping) R.drawable.ic_swap else R.drawable.ic_move, tint = colors.focusRing)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Full touch targets stay in place as the selected segment expands around the page number. */
@Composable
private fun PageStrip(current: Int, onPage: (Int) -> Unit) {
    val colors = Loft.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Size.touch).onTap { onPage(current - 1) }, Alignment.Center) {
            Glyph(PadButton.L2, color = if (current == 0) colors.line else colors.textSecondary)
        }
        repeat(HomeGrid.PAGES) { page ->
            val here = current == page
            val label = stringResource(R.string.home_grid_page, page + 1, HomeGrid.PAGES)
            Box(
                Modifier.size(Size.touch).semantics { contentDescription = label; selected = here }.onTap { onPage(page) },
                Alignment.Center,
            ) {
                if (here) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.x1)) {
                        Box(Modifier.size(Space.x3, Size.pill).background(colors.focusRing, CircleShape))
                        LoftText((page + 1).toString(), Loft.type.label)
                        Box(Modifier.size(Space.x3, Size.pill).background(colors.focusRing, CircleShape))
                    }
                } else {
                    Box(Modifier.size(Space.x8, Size.pill).background(colors.line, CircleShape))
                }
            }
        }
        Box(Modifier.size(Size.touch).onTap { onPage(current + 1) }, Alignment.Center) {
            Glyph(PadButton.R2, color = if (current == HomeGrid.PAGES - 1) colors.line else colors.textSecondary)
        }
    }
}
