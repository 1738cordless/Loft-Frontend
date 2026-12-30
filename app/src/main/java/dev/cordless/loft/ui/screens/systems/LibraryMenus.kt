package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.geometry.Rect
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text

/** The pop-up menus of the Systems screen. Closing a follow-up menu always leads back to its parent. */
internal class LibraryMenus(
    private val app: AppContainer,
    private val state: LibraryState,
    private val places: CoverPlaces,
) {
    fun openSystemMenu(systemId: String): PadResult {
        val system = state.entry(systemId)?.system ?: return PadResult.Edge
        systemMenu(systemId, system.name, places.boundsOf(SHELF + systemId, CROSS + systemId))
        return PadResult.Opened
    }

    private fun systemMenu(systemId: String, name: String, anchor: Rect?, focus: String? = null) {
        fun returningTo(row: String) = { systemMenu(systemId, name, anchor, row) }
        open(MenuSpec(text(name), anchor) {
            listOf(
                deeper("artwork", R.string.systems_artwork, R.string.systems_artwork_about, R.drawable.ic_art) {
                    artworkMenu(systemId, anchor, returningTo("artwork"))
                },
                deeper("look", R.string.systems_look, R.string.systems_look_about, R.drawable.ic_palette) {
                    lookMenu(systemId, returningTo("look"))
                },
                deeper("starting", R.string.systems_starting, R.string.systems_starting_about, R.drawable.ic_play) {
                    startingMenu(systemId, anchor, returningTo("starting"))
                },
                deeper("quick", R.string.quick_menu, R.string.systems_quick_about, R.drawable.ic_list) {
                    app.session.closeMenu()
                    app.session.openQuickMenu()
                },
            )
        }, focus)
    }

    private fun artworkMenu(systemId: String, anchor: Rect?, back: () -> Unit) {
        open(MenuSpec(text(R.string.systems_artwork), anchor, back) {
            val choice = state.prefs.of(systemId).artwork
            buildList {
                ArtKind.entries.forEach { kind ->
                    add(
                        RowItem.Toggle(
                            kind.name, text(kind.label), text(kind.about), isOn = kind in choice.kinds,
                        ) { on ->
                            editArtwork(systemId) { it.copy(kinds = if (on) it.kinds + kind else it.kinds - kind) }
                        },
                    )
                }
                add(
                    RowItem.Choice(
                        "scope", text(R.string.systems_art_scope), text(R.string.systems_art_scope_about),
                        options = listOf(text(R.string.systems_art_missing), text(R.string.systems_art_all)),
                        selected = if (choice.missingOnly) 0 else 1,
                    ) { index -> editArtwork(systemId) { it.copy(missingOnly = index == 0) } },
                )
                add(RowItem.Header("later", text(R.string.systems_art_later)))
                add(
                    RowItem.Action(
                        "start", text(R.string.systems_art_start), text(R.string.systems_art_start_about),
                        value = text(R.string.systems_later),
                    ) { PadResult.Edge },
                )
            }
        })
    }

    private fun startingMenu(systemId: String, anchor: Rect?, back: () -> Unit) {
        open(MenuSpec(text(R.string.systems_starting), anchor, back) {
            val suggested = state.entry(systemId)?.system?.playOn ?: PlayOn.Top
            listOf(
                RowItem.Choice(
                    "screen", text(R.string.systems_play_on), text(R.string.systems_play_on_about),
                    options = PlayOn.entries.map { text(it.label) },
                    selected = (state.prefs.of(systemId).playOn ?: suggested).ordinal,
                ) { index -> state.editSystem(systemId) { it.copy(playOn = PlayOn.entries[index]) } },
                RowItem.Action(
                    "emulator", text(R.string.systems_emulator), text(R.string.systems_emulator_about),
                    value = text(R.string.systems_later),
                ) { PadResult.Edge },
            )
        })
    }

    /**
     * How covers look, for one system or, with null, for the row of systems. A system's own covers
     * are inside it, so from the row it opens first and every change shows at once behind the menu.
     */
    private fun lookMenu(systemId: String?, back: () -> Unit) {
        val opensForPreview = systemId != null && state.level == Level.Systems
        if (opensForPreview) state.openSystem()
        val closed = {
            if (opensForPreview) state.back()
            back()
        }
        open(MenuSpec(text(R.string.systems_look), places.sideAnchor, closed) {
            val look = lookOf(systemId)
            val view = viewOf(systemId)
            listOf(
                viewRow(systemId),
                RowItem.Slider(
                    "size", text(R.string.systems_size), text(R.string.systems_size_about),
                    steps = ShelfLook.SIZE_STEPS, value = look.size.coerceIn(0, ShelfLook.SIZE_STEPS),
                ) { size -> editLook(systemId) { it.copy(size = size) } },
                RowItem.Choice(
                    "gap", text(R.string.systems_gap), text(R.string.systems_gap_about),
                    options = CoverGap.entries.map { text(it.label) }, selected = look.gap.ordinal,
                ) { index -> editLook(systemId) { it.copy(gap = CoverGap.entries[index]) } },
                RowItem.Toggle(
                    "titles", text(R.string.systems_titles), text(R.string.systems_titles_about),
                    enabled = view != LibraryView.Cross, isOn = look.titles,
                ) { on -> editLook(systemId) { it.copy(titles = on) } },
            )
        })
    }

    /** View and order for whichever level is open. */
    fun openViewMenu(focus: String? = null): PadResult {
        val systemId = if (state.level == Level.Systems) null else state.openSystemId
        open(MenuSpec(text(R.string.systems_view_order), places.sideAnchor) {
            listOf(
                viewRow(systemId),
                if (systemId == null) systemSortRow() else gameSortRow(systemId),
                deeper("look", R.string.systems_look, R.string.systems_look_about, null) {
                    lookMenu(systemId) { openViewMenu("look") }
                },
            )
        }, focus)
        return PadResult.Opened
    }

    fun openGameMenu(game: Game): PadResult {
        val anchor = places.boundsOf(GAMES + game.id, CROSS + game.id)
        open(MenuSpec(text(game.title), anchor) {
            buildList {
                add(
                    RowItem.Toggle(
                        "favourite", text(R.string.systems_favourite), text(R.string.systems_favourite_about),
                        R.drawable.ic_star, isOn = state.isFavourite(game),
                    ) { state.toggleFavourite() },
                )
                if (state.level != Level.Detail) {
                    add(
                        deeper("about", R.string.systems_about_game, R.string.systems_about_game_about, R.drawable.ic_info) {
                            app.session.closeMenu()
                            state.openDetail()
                        },
                    )
                }
                add(
                    deeper("quick", R.string.quick_menu, R.string.systems_quick_about, R.drawable.ic_list) {
                        app.session.closeMenu()
                        app.session.openQuickMenu()
                    },
                )
            }
        })
        return PadResult.Opened
    }

    private fun viewRow(systemId: String?) = RowItem.Choice(
        "view", text(R.string.systems_view), text(R.string.systems_view_about),
        options = LibraryView.entries.map { text(it.label) }, selected = viewOf(systemId).ordinal,
    ) { index -> state.chooseView(systemId, LibraryView.entries[index]) }

    private fun systemSortRow() = RowItem.Choice(
        "sort", text(R.string.systems_sort), text(R.string.systems_sort_about),
        options = SystemSort.entries.map { text(it.label) }, selected = state.prefs.sort.ordinal,
    ) { index -> state.edit { it.copy(sort = SystemSort.entries[index]) } }

    private fun gameSortRow(systemId: String) = RowItem.Choice(
        "sort", text(R.string.systems_sort), text(R.string.systems_sort_about),
        options = GameSort.entries.map { text(it.label) }, selected = state.prefs.of(systemId).sort.ordinal,
    ) { index -> state.editSystem(systemId) { it.copy(sort = GameSort.entries[index]) } }

    private fun viewOf(systemId: String?) = if (systemId == null) state.shelfView else state.gamesView(systemId)
    private fun lookOf(systemId: String?) = if (systemId == null) state.prefs.shelf else state.prefs.of(systemId).look

    private fun editLook(systemId: String?, change: (ShelfLook) -> ShelfLook) {
        if (systemId == null) {
            state.edit { it.copy(shelf = change(it.shelf)) }
        } else {
            state.editSystem(systemId) { it.copy(look = change(it.look)) }
        }
    }

    private fun editArtwork(systemId: String, change: (ArtworkChoice) -> ArtworkChoice) =
        state.editSystem(systemId) { it.copy(artwork = change(it.artwork)) }

    private fun open(spec: MenuSpec, focus: String? = null) {
        focus?.let(spec.list::focusOn)
        app.session.openMenu(spec)
    }

    private fun deeper(id: String, label: Int, about: Int, icon: Int?, onOpen: () -> Unit) =
        RowItem.Action(id, text(label), text(about), icon, goesDeeper = true) {
            onOpen()
            PadResult.Opened
        }
}
