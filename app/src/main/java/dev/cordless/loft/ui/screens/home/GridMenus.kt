package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.screenRow

internal class GridMenus(
    private val app: AppContainer,
    private val grid: HomeGrid,
    private val widgets: HomeWidgets,
    private val openPicker: () -> PadResult,
) {
    fun face(): SheetFace {
        val tile = grid.focused ?: return SheetFace(text(R.string.home_grid))
        val widget = widgets.of(tile)
        return SheetFace(
            widget.name(tile), text(R.string.home_grid), widget.tint(tile),
            art = { size -> widget.Art(tile, size) },
            poster = { TilePoster(widget, tile, tile.size, showsTile = false) }, fillsStage = true,
        )
    }

    private fun close() {
        app.session.closeMenu()
        app.session.focusContent()
    }

    fun layoutRow() = RowItem.Action(
        "home-layout", text(if (grid.enabled) R.string.home_show_shelves else R.string.home_show_grid),
        text(R.string.home_switch_about), if (grid.enabled) R.drawable.ic_shelf else R.drawable.ic_grid, hue = BoxHues.Look,
    ) {
        close()
        grid.toggleLayout()
        PadResult.Selected
    }

    fun rows(): List<RowItem> = buildList {
        val tile = grid.focused
        if (tile == null) {
            add(RowItem.Action("add", text(R.string.home_grid_add), icon = R.drawable.ic_plus, isFeature = true, hue = BoxHues.Play) {
                close()
                openPicker()
            })
        } else {
            val widget = widgets.of(tile)
            widget.verb(tile)?.let { verb ->
                add(RowItem.Action(
                    "open", verb, widget.verbAbout(tile), R.drawable.ic_external, isFeature = true, hue = widget.tint(tile) ?: BoxHues.Play,
                    art = { widget.BoxArt(tile) },
                ) {
                    close()
                    widget.open(tile)
                })
            }
            add(RowItem.Action("move", text(R.string.home_move), text(R.string.home_grid_move), R.drawable.ic_move, hue = BoxHues.Screen) {
                close()
                grid.lift()
                PadResult.EditOn
            })
            if (app.roles.isDual && tile.shelf == null) add(screenRow(tile.opensOn, grid::setScreen))
            add(RowItem.Action(
                "remove", text(R.string.home_remove), text(R.string.home_grid_remove_about), R.drawable.ic_trash, isDanger = true,
            ) {
                close()
                grid.remove()
                PadResult.ToggledOff
            })
        }
        add(layoutRow())
    }
}
