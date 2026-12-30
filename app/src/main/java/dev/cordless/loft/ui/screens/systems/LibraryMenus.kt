package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.PictureProblem
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.theme.SystemHues

/** The pages of the Systems screen: one for a platform, with everything about it, and one for a game. */
internal class LibraryMenus(
    private val app: AppContainer,
    private val state: LibraryState,
    private val pictures: PictureStore,
    /** Asks Android for a picture for this system. False when nothing here can pick one. */
    private val choosePicture: (systemId: String) -> Boolean,
    private val pages: GamePages,
) {
    /** Drawn on the stage, so it keeps its own places and never disturbs the real covers. */
    private val preview = LibraryActions(app, state, CoverPlaces(), this) { }

    // Start never changes meaning just because a different cover is focused.
    fun subject(): SheetFace? {
        if (state.loading != Loading.Ready) return null
        val entry = state.system
        val all = state.collectionScope == CollectionScope.Platforms
        val hue = if (all || entry == null) SystemHues[0] else state.hueOf(entry.system.id)
        return SheetFace(
            text(if (all) R.string.place_systems else R.string.pin_games),
            if (all || entry == null) text(R.string.app_name) else text(entry.system.name), hue,
            art = { size -> IconPlate(if (all) R.drawable.ic_systems else R.drawable.ic_disc, hue, size) },
            poster = { WithCoverPictures(pictures) { PlatformPoster(if (all) ALL else it, state, preview) } },
        )
    }

    fun subjectRows(): List<RowItem> = buildList {
        if (state.loading != Loading.Ready) return@buildList
        val id = if (state.collectionScope == CollectionScope.Platforms) null else state.system?.system?.id
        if (state.system != null) {
            addAll(lookRows(id))
            if (id == null) {
                add(RowItem.Choice(
                    ALL + "sort", text(R.string.systems_sort), text(R.string.systems_sort_about), R.drawable.ic_list,
                    options = SystemSort.entries.map { text(it.label) }, selected = state.prefs.sort.ordinal,
                ) { index -> state.edit { it.copy(sort = SystemSort.entries[index]) } })
            } else {
                add(gameSort(id))
            }
        }
        if (state.system != null) {
            add(RowItem.Action("download", text(R.string.find_get), icon = R.drawable.ic_download, goesDeeper = true) {
                val parent = app.session.menu ?: return@Action PadResult.Edge
                if (id != null) {
                    val system = state.entry(id)?.system ?: return@Action PadResult.Edge
                    app.session.artwork.queue.system(id, system.name, state.prefs.of(id).artwork, { app.session.openMenu(parent) }) { choice ->
                        state.editSystem(id) { it.copy(artwork = choice) }
                    }
                } else app.session.artwork.queue.library { app.session.openMenu(parent) }
                PadResult.Opened
            })
            add(RowItem.Action("import", text(R.string.find_import), icon = R.drawable.ic_image, goesDeeper = true) {
                app.session.dismissPages()
                app.session.artwork.importFolder()
                PadResult.Opened
            })
        }
        add(RowItem.Action("storage", text(R.string.setup_storage), icon = R.drawable.ic_monitor, goesDeeper = true) {
            app.session.dismissPages()
            app.library.setup.open(true)
            PadResult.Opened
        })
        add(RowItem.Action("folder", text(R.string.setup_folder), icon = R.drawable.ic_folder, goesDeeper = true) {
            app.session.dismissPages()
            app.library.setup.open(false)
            PadResult.Opened
        })
    }

    private fun gameSort(id: String) = RowItem.Choice(
        "sort", text(R.string.systems_sort), text(R.string.systems_sort_about), R.drawable.ic_list,
        options = GameSort.entries.map { text(it.label) }, selected = state.prefs.of(id).sort.ordinal,
    ) { index -> state.editSystem(id) { it.copy(sort = GameSort.entries[index]) } }

    fun gamePage(): MenuSpec? {
        val game = state.game ?: return null
        val system = state.entry(game.systemId)?.system ?: return null
        val hue = state.hueOf(system.id)
        lateinit var page: MenuSpec
        fun back() { if (state.game?.id == game.id) app.session.openMenu(page) }
        page = MenuSpec({
            SheetFace(
                text(game.title), text(system.name), hue,
                art = { size -> LibraryPicture(game.id, listOf(MediaKind.Icon, MediaKind.Cover), Modifier.size(size)) {
                    GameThumb(hue, system.coverAspect, size)
                } },
                poster = { LargeGame(game, system, hue, state.isFavourite(game)) },
            )
        }) {
            buildList {
                add(RowItem.Action("play", text(R.string.systems_play), text(R.string.systems_play_about), R.drawable.ic_play, isFeature = true) {
                    app.session.dismissPages()
                    app.session.playGame(game.id)
                })
                add(RowItem.Action("emulator", text(R.string.gp_launch), text(R.string.control_game_emulator), R.drawable.ic_controller, goesDeeper = true) {
                    pages.launchWith(system, game.id, ::back)
                    PadResult.Opened
                })
                add(RowItem.Action("art", text(R.string.systems_artwork), icon = R.drawable.ic_art, goesDeeper = true) {
                    app.session.artwork.item(ArtworkTarget(system.id, game.title, game.id), ::back)
                    PadResult.Opened
                })
                add(RowItem.Action("facts", text(R.string.gp_details), icon = R.drawable.ic_info, goesDeeper = true) {
                    pages.details(game.id, ::back)
                    PadResult.Opened
                })
                add(RowItem.Toggle(
                    "favourite", text(R.string.systems_favourite), text(R.string.systems_favourite_about),
                    R.drawable.ic_star, isOn = state.isFavourite(game),
                ) { on -> app.library.marks.update { it.withFavourite(game.id, on) } })
                add(RowItem.Action("pin", text(R.string.pin_home), text(R.string.pin_about), R.drawable.ic_home) {
                    app.session.pinGame(game.id)
                })
                if (state.level != Level.Detail) {
                    add(RowItem.Action("about", text(R.string.systems_about_game), text(R.string.systems_about_game_about), R.drawable.ic_disc) {
                        if (state.game?.id == game.id) closing(state::openDetail) else PadResult.Edge
                    })
                }
                add(RowItem.Action("customize", text(R.string.systems_customize), text(R.string.systems_customize_about), R.drawable.ic_palette, goesDeeper = true) {
                    app.session.openMenu(platformPage(onClosed = ::back) ?: return@Action PadResult.Edge)
                    PadResult.Opened
                })
            }
        }
        return page
    }

    fun openGame(): PadResult {
        app.session.openMenu(gamePage() ?: return PadResult.Edge)
        return PadResult.Opened
    }

    fun openPlatform(): PadResult {
        app.session.openMenu(platformPage() ?: return PadResult.Edge)
        return PadResult.Opened
    }

    // Select: one platform and everything about it

    /** L1 and R1 go on to the next platform without leaving the page. */
    fun platformPage(onClosed: () -> Unit = {}): MenuSpec? {
        if (state.system == null) return null
        return MenuSpec(
            face = { platformFace() ?: SheetFace(text(R.string.place_systems)) },
            step = { by -> if (state.stepSystem(by)) PadResult.TabChanged else PadResult.Edge },
            onClosed = onClosed,
        ) { state.system?.system?.id?.let(::platformRows).orEmpty() }
    }

    private fun platformFace(): SheetFace? {
        val system = state.system?.system ?: return null
        val dress = state.dressOf(system)
        return SheetFace(
            text(system.name), text(R.string.systems_platform), dress.hue,
            art = { size -> LibraryPicture(platformArtId(system.id), listOf(MediaKind.Icon, MediaKind.Cover), Modifier.size(size)) {
                WithCoverPictures(pictures) { SystemThumb(dress, size) }
            } },
            poster = { row -> WithCoverPictures(pictures) { PlatformPoster(row, state, preview) } },
        )
    }

    private fun platformRows(id: String): List<RowItem> {
        val saved = state.prefs.of(id)
        val system = state.entry(id)?.system ?: return emptyList()
        val dress = state.dressOf(system)
        return buildList {
            add(RowItem.Action("emulator", text(R.string.gp_launch), text(R.string.control_system_emulator), R.drawable.ic_controller, goesDeeper = true) {
                val parent = app.session.menu ?: return@Action PadResult.Edge
                pages.launchWith(system, null) { app.session.openMenu(parent) }
                PadResult.Opened
            })
            add(RowItem.Action("art", text(R.string.find_platform), icon = R.drawable.ic_art, goesDeeper = true) {
                val parent = app.session.menu ?: return@Action PadResult.Edge
                app.session.artwork.item(ArtworkTarget(id, system.name)) { app.session.openMenu(parent) }
                PadResult.Opened
            })
            add(RowItem.Action("batch", text(R.string.find_system_games), text(R.string.find_system_help), R.drawable.ic_download, goesDeeper = true) {
                val parent = app.session.menu ?: return@Action PadResult.Edge
                app.session.artwork.queue.system(id, system.name, saved.artwork, { app.session.openMenu(parent) }) { choice ->
                    state.editSystem(id) { it.copy(artwork = choice) }
                }
                PadResult.Opened
            })
            add(
                RowItem.Action(
                    "picture", text(if (saved.cover == null) R.string.systems_cover_choose else R.string.systems_cover_change),
                    text(R.string.systems_cover_about), R.drawable.ic_image, value = pictureNote(id), isFeature = true,
                ) { if (choosePicture(id)) PadResult.Opened else noPicker(id) },
            )
            if (saved.cover != null) {
                add(
                    RowItem.Action("plain", text(R.string.systems_cover_plain), text(R.string.systems_cover_plain_about), R.drawable.ic_reset) {
                        state.editSystem(id) { it.copy(cover = null) }
                        PadResult.Selected
                    },
                )
            }
            add(
                RowItem.Choice(
                    "hue", text(R.string.systems_colour), text(R.string.systems_colour_about), R.drawable.ic_palette,
                    options = HueNames.map { text(it) }, marks = SystemHues.map { OptionMark.Dot(it) },
                    selected = SystemHues.indexOf(dress.hue),
                ) { index -> state.editSystem(id) { it.copy(hue = index) } },
            )
            add(
                RowItem.Choice(
                    "mark", text(R.string.systems_mark), text(R.string.systems_mark_about), dress.mark.icon,
                    options = SystemMark.entries.map { text(it.label) }, marks = SystemMark.entries.map { OptionMark.Icon(it.icon) },
                    selected = dress.mark.ordinal,
                ) { index -> state.editSystem(id) { it.copy(mark = SystemMark.entries[index]) } },
            )

            add(RowItem.Header("games", text(R.string.systems_its_games)))
            addAll(lookRows(id))
            add(gameSort(id))
            add(RowItem.Header("starting", text(R.string.systems_starting)))
            add(
                RowItem.Choice(
                    "screen", text(R.string.systems_play_on), text(R.string.systems_play_on_about), R.drawable.ic_monitor,
                    options = listOf(text(R.string.systems_play_default)) + PlatformScreen.entries.map { text(it.label) },
                    selected = saved.playOn?.let { it.ordinal + 1 } ?: 0,
                ) { index ->
                    state.editSystem(id) { it.copy(playOn = if (index == 0) null else PlatformScreen.entries[index - 1]) }
                },
            )

            add(RowItem.Gap("end"))
            add(
                RowItem.Action("reset", text(R.string.systems_reset), text(R.string.systems_reset_about), R.drawable.ic_reset, isDanger = true) {
                    state.editSystem(id) { SystemPrefs(favourites = it.favourites) }
                    PadResult.Selected
                },
            )
        }
    }

    private fun pictureNote(id: String) = when {
        pictures.isBusy(id) -> text(R.string.home_picture_copying)
        else -> when (pictures.problemOf(id)) {
            PictureProblem.TooBig -> text(R.string.home_picture_too_big)
            PictureProblem.Unreadable -> text(R.string.home_picture_unreadable)
            PictureProblem.NoPicker -> text(R.string.home_picture_no_picker)
            null -> text(R.string.systems_cover_note)
        }
    }

    private fun noPicker(id: String): PadResult {
        pictures.report(id, PictureProblem.NoPicker)
        return PadResult.Failed
    }

    /** How covers are laid out: a system's games or, with null, the systems themselves. */
    private fun lookRows(systemId: String?): List<RowItem> {
        val start = if (systemId == null) ALL else ""
        val look = if (systemId == null) state.prefs.shelf else state.prefs.of(systemId).look
        val view = if (systemId == null) state.shelfView else state.gamesView(systemId)
        fun change(edit: (ShelfLook) -> ShelfLook) =
            if (systemId == null) state.edit { it.copy(shelf = edit(it.shelf)) } else state.editSystem(systemId) { it.copy(look = edit(it.look)) }
        return listOf(
            RowItem.Choice(
                start + "view", text(R.string.systems_view), text(R.string.systems_view_about), view.icon,
                options = LibraryView.entries.map { text(it.label) }, marks = LibraryView.entries.map { OptionMark.Icon(it.icon) },
                selected = view.ordinal,
            ) { index -> state.chooseView(systemId, LibraryView.entries[index]) },
            RowItem.Slider(
                start + "size", text(R.string.systems_size), text(R.string.systems_size_about), R.drawable.ic_resize,
                steps = ShelfLook.SIZE_STEPS, value = look.size.coerceIn(0, ShelfLook.SIZE_STEPS),
            ) { size -> change { it.copy(size = size) } },
            RowItem.Choice(
                start + "gap", text(R.string.systems_gap), text(R.string.systems_gap_about), R.drawable.ic_move,
                options = CoverGap.entries.map { text(it.label) }, selected = look.gap.ordinal,
            ) { index -> change { it.copy(gap = CoverGap.entries[index]) } },
            RowItem.Toggle(
                start + "marquee", text(R.string.control_logo), text(R.string.control_logo_help), R.drawable.ic_art,
                isOn = look.marquee,
            ) { on -> change { it.copy(marquee = on) } },
            RowItem.Toggle(
                start + "background", text(R.string.control_background), text(R.string.control_background_help), R.drawable.ic_image,
                isOn = look.background,
            ) { on -> change { it.copy(background = on) } },
            RowItem.Toggle(
                start + "titles", text(R.string.systems_titles), text(R.string.systems_titles_about), R.drawable.ic_rename,
                enabled = view != LibraryView.Cross, isOn = look.titles,
            ) { on -> change { it.copy(titles = on) } },
        )
    }

    private fun closing(action: () -> Unit): PadResult {
        app.session.closeMenu()
        action()
        return PadResult.Opened
    }

    companion object {
        /** Starts the ids of rows about the shelf of all systems. */
        const val ALL = "all "
    }
}

/** In the order of [SystemHues]. */
private val HueNames = listOf(
    R.string.colour_blue, R.string.colour_red, R.string.colour_green, R.string.colour_violet,
    R.string.colour_orange, R.string.colour_teal, R.string.colour_pink, R.string.colour_slate,
)
