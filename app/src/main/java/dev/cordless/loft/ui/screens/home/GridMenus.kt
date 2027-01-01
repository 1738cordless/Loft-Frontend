package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.screens.home.widgets.screenRow
import dev.cordless.loft.ui.screens.systems.BoxArt

internal class GridMenus(
    private val app: AppContainer,
    private val grid: HomeGrid,
    private val widgets: HomeWidgets,
    private val openPicker: () -> PadResult,
) {
    fun face(): SheetFace {
        val tile = grid.focused ?: return SheetFace(text(R.string.home_grid_free), text(R.string.home_grid), art = { size -> IconPlate(R.drawable.ic_plus, BoxHues.Play, size) })
        val widget = widgets.of(tile)
        return SheetFace(
            widget.name(tile), text(R.string.home_grid), widget.tint(tile),
            art = { size -> widget.Art(tile, size) },
            poster = { row ->
                val now = grid.focused?.takeIf { it.id == tile.id } ?: tile
                trial.EndsAway(row)
                TilePoster(widget, now, trial.sizeOf(now, now.size), showsTile = row == "size")
            },
            fillsStage = true,
        )
    }

    private val trial = SizeTrial()

    private fun close() = app.session.closeMenu()

    fun layoutRow() = RowItem.Action(
        "home-layout", text(if (grid.enabled) R.string.home_show_shelves else R.string.home_show_grid),
        text(R.string.home_switch_about), if (grid.enabled) R.drawable.ic_shelf else R.drawable.ic_grid, hue = BoxHues.Look,
    ) {
        close()
        grid.toggleLayout()
        PadResult.Selected
    }

    private fun addRow() = RowItem.Action("add", text(R.string.home_grid_add), icon = R.drawable.ic_plus, isFeature = true, hue = BoxHues.Play) {
        close()
        openPicker()
    }

    private fun openRow(tile: Tile): RowItem? {
        val widget = widgets.of(tile)
        return RowItem.Action(
            "open", widget.verb(tile) ?: return null, widget.verbAbout(tile), R.drawable.ic_external, isFeature = true, hue = widget.tint(tile) ?: BoxHues.Play,
            art = { widget.BoxArt(tile) },
        ) {
            close()
            widget.open(tile)
        }
    }

    private fun moveRow() = RowItem.Action("move", text(R.string.home_move), text(R.string.home_grid_move), R.drawable.ic_move, hue = BoxHues.Screen) {
        close()
        grid.lift()
        PadResult.EditOn
    }

    /** Start: the tile to open and what is done most often with it. Everything else about it is on the page of Select. */
    fun startRows(customize: () -> PadResult): List<RowItem> {
        val tile = grid.focused ?: return listOf(addRow(), layoutRow())
        return listOfNotNull(
            openRow(tile),
            RowItem.Action("customize", text(R.string.hint_customize), text(R.string.home_customize_about), R.drawable.ic_rename, hue = BoxHues.Look, onOpen = customize),
            moveRow(),
            layoutRow(),
        )
    }

    fun rows(): List<RowItem> = buildList {
        val tile = grid.focused
        if (tile == null) {
            add(addRow())
        } else {
            val widget = widgets.of(tile)
            openRow(tile)?.let(::add)
            val wanted = trial.sizeOf(tile, tile.size)
            add(sizeCards(wanted, {
                trial.end()
                if (wanted == tile.size) PadResult.Quiet else if (grid.resize(wanted)) PadResult.Selected else PadResult.Edge
            }, inUse = tile.size) { size -> trial.look(tile, size) })
            // A photo picker covers Loft, so the page steps aside for it. Anything else stays on the page.
            if (widgets.isWidget(tile.widget)) {
                addAll(widget.options(tile).map { row -> if (row is RowItem.Action) row.copy(onOpen = { close(); row.onOpen() }) else row })
            }
            tile.app?.let { add(dev.cordless.loft.ui.components.appArtworkRow(app, it)) }
            add(moveRow())
            if (app.roles.isDual && (tile.app != null || tile.game != null)) add(screenRow(tile.opensOn, grid::setScreen))
            add(RowItem.Action(
                "remove", text(R.string.home_remove), text(R.string.home_grid_remove_about), R.drawable.ic_trash, isDanger = true,
            ) {
                close()
                grid.remove()
                PadResult.ToggledOff
            })
            tile.app?.let { add(dev.cordless.loft.ui.components.uninstallRow(app, it)) }
        }
        add(layoutRow())
    }
}
