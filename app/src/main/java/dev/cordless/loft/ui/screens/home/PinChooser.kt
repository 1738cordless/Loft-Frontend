package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.widgets.HomeWidgets
import dev.cordless.loft.ui.shell.Place

/** Placement from Home uses exactly the selected slot. Elsewhere an existing pin is revealed, never duplicated. */
internal class PinChooser(
    private val app: AppContainer,
    private val widgets: HomeWidgets,
    private val grid: HomeGrid,
    private val apps: () -> Unit,
) {
    private val session get() = app.session

    fun open() {
        val entries = app.library.snapshot.value?.entries.orEmpty()
        if (entries.isEmpty()) return apps()
        lateinit var page: MenuSpec
        page = MenuSpec(text(R.string.home_grid_add)) {
            listOf(
                RowItem.Action("apps", text(R.string.pin_apps), icon = R.drawable.ic_app, goesDeeper = true) {
                    session.dismissPages()
                    apps()
                    PadResult.Opened
                },
                RowItem.Action("games", text(R.string.pin_games), icon = R.drawable.ic_controller, goesDeeper = true) {
                    platforms(entries, page)
                    PadResult.Opened
                },
            )
        }
        session.openMenu(page)
    }

    private fun platforms(entries: List<SystemEntry>, parent: MenuSpec) {
        lateinit var page: MenuSpec
        page = MenuSpec(text(R.string.place_systems), onClosed = { session.openMenu(parent) }) {
            entries.map { entry ->
                RowItem.Action(entry.system.id, text(entry.system.name), value = text(entry.games.size.toString()), goesDeeper = true) {
                    games(entry, 0, page)
                    PadResult.Opened
                }
            }
        }
        session.openMenu(page)
    }

    private fun games(entry: SystemEntry, start: Int, parent: MenuSpec) {
        val items = entry.games
        val end = minOf(items.size, start + GROUP_SIZE)
        fun jump(to: Int): PadResult {
            if (to !in items.indices) return PadResult.Edge
            games(entry, to, parent)
            return PadResult.TabChanged
        }
        session.openMenu(MenuSpec(
            face = { SheetFace(text(entry.system.name), text(R.string.pin_range, start + 1, end, items.size)) },
            step = { jump(start + it * GROUP_SIZE) }, onClosed = { session.openMenu(parent) },
        ) {
            buildList {
                for (i in start until end) {
                    val game = items[i]
                    val duplicate = items.getOrNull(i - 1)?.title == game.title || items.getOrNull(i + 1)?.title == game.title
                    val note = if (duplicate) app.library.index.value?.game(game.id)?.file?.name?.let { text(it) } else null
                    add(RowItem.Action(game.id, text(game.title), note, R.drawable.ic_disc) { pinGame(game.id, true) })
                }
                if (end < items.size) add(RowItem.Action("more", text(R.string.pin_next), icon = R.drawable.ic_caret_right) { jump(end) })
                if (start > 0) add(RowItem.Action("earlier", text(R.string.pin_previous), icon = R.drawable.ic_caret_left) { jump(start - GROUP_SIZE) })
            }
        })
    }

    fun pinGame(id: String, here: Boolean): PadResult {
        val index = app.library.index.value ?: return PadResult.Edge
        val game = index.game(index.currentId(id)) ?: return PadResult.Edge
        if (game.id in app.library.marks.state.value.hidden) return PadResult.Edge
        val pin = widgets.newTile(GamePin(game.id, game.systemId, game.title))
        if (!here) return pinFromLibrary(pin)
        if (!grid.enabled || grid.moving || grid.focused != null) return PadResult.Edge
        grid.pin(pin)
        session.dismissPages()
        return PadResult.Selected
    }

    fun pinFromLibrary(tile: Tile): PadResult {
        if (!grid.pinAvailable(tile)) {
            session.openMenu(MenuSpec(text(R.string.pin_full)) {
                listOf(RowItem.Action("back", text(R.string.hint_back), text(R.string.pin_full_help)) {
                    session.closeMenu()
                    PadResult.WentBack
                })
            })
            return PadResult.Failed
        }
        session.dismissPages()
        session.go(Place.Home)
        session.focusContent()
        return PadResult.Selected
    }

    private companion object { const val GROUP_SIZE = 40 }
}
