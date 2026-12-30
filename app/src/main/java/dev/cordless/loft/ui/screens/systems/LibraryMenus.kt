package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.ui.components.IconPlate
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
    private val playGame: () -> PadResult,
) {
    /** Drawn on the stage, so it keeps its own places and never disturbs the real covers. */
    private val preview = LibraryActions(app, state, CoverPlaces(), this) { }

    // Start: what has focus

    fun subject(): SheetFace? {
        if (state.level == Level.Systems) {
            if (state.loading != Loading.Ready || state.system == null) return null
            return SheetFace(
                text(R.string.place_systems), text(R.string.app_name), SystemHues[0],
                art = { size -> IconPlate(R.drawable.ic_systems, SystemHues[0], size) },
                poster = { WithCoverPictures(pictures) { PlatformPoster(ALL, state, preview) } },
            )
        }
        val system = state.system?.system ?: return null
        val game = state.game ?: return platformFace()
        val hue = state.hueOf(system.id)
        return SheetFace(
            text(game.title), text(system.name), hue,
            art = { size -> GameThumb(hue, system.coverAspect, size) },
            poster = { LargeGame(game, system, hue, state.isFavourite(game)) },
        )
    }

    fun subjectRows(): List<RowItem> = when (state.level) {
        Level.Systems -> if (state.loading != Loading.Ready) emptyList() else buildList {
            addAll(lookRows(null))
            add(
                RowItem.Choice(
                    ALL + "sort", text(R.string.systems_sort), text(R.string.systems_sort_about), R.drawable.ic_list,
                    options = SystemSort.entries.map { text(it.label) }, selected = state.prefs.sort.ordinal,
                ) { index -> state.edit { it.copy(sort = SystemSort.entries[index]) } },
            )
        }
        else -> gameRows()
    }

    private fun gameRows(): List<RowItem> {
        val game = state.game ?: return listOf(customize())
        return buildList {
            add(
                RowItem.Action(
                    "play", text(R.string.systems_play), text(R.string.systems_play_about), R.drawable.ic_play, isFeature = true,
                ) {
                    app.session.closeMenu()
                    playGame()
                },
            )
            if (state.level != Level.Detail) {
                add(
                    RowItem.Action(
                        "about", text(R.string.systems_about_game), text(R.string.systems_about_game_about), R.drawable.ic_info,
                    ) { closing(state::openDetail) },
                )
            }
            add(
                RowItem.Toggle(
                    "favourite", text(R.string.systems_favourite), text(R.string.systems_favourite_about),
                    R.drawable.ic_star, isOn = state.isFavourite(game),
                ) { state.toggleFavourite() },
            )
            add(customize())
        }
    }

    /** Leads on to the platform's page; closing that one comes back here. */
    private fun customize() = RowItem.Action(
        "customize", text(R.string.systems_customize), text(R.string.systems_customize_about), R.drawable.ic_palette, goesDeeper = true,
    ) {
        app.session.openMenu(platformPage(onClosed = app.session::openStartMenu) ?: return@Action PadResult.Edge)
        PadResult.Opened
    }

    fun openGame(): PadResult {
        if (state.game == null) return PadResult.Edge
        app.session.openMenu(MenuSpec({ subject() ?: SheetFace(text(R.string.place_systems)) }) { gameRows() })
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
            art = { size -> WithCoverPictures(pictures) { SystemThumb(dress, size) } },
            poster = { row -> WithCoverPictures(pictures) { PlatformPoster(row, state, preview) } },
        )
    }

    private fun platformRows(id: String): List<RowItem> {
        val saved = state.prefs.of(id)
        val system = state.entry(id)?.system ?: return emptyList()
        val dress = state.dressOf(system)
        return buildList {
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
            add(
                RowItem.Choice(
                    "sort", text(R.string.systems_sort), text(R.string.systems_sort_about), R.drawable.ic_list,
                    options = GameSort.entries.map { text(it.label) }, selected = saved.sort.ordinal,
                ) { index -> state.editSystem(id) { it.copy(sort = GameSort.entries[index]) } },
            )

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

            add(RowItem.Header("artwork", text(R.string.systems_artwork)))
            ArtKind.entries.forEach { kind ->
                add(
                    RowItem.Toggle("art ${kind.name}", text(kind.label), text(kind.about), kind.icon, isOn = kind in saved.artwork.kinds) { on ->
                        editArtwork(id) { it.copy(kinds = if (on) it.kinds + kind else it.kinds - kind) }
                    },
                )
            }
            add(
                RowItem.Choice(
                    "scope", text(R.string.systems_art_scope), text(R.string.systems_art_scope_about), R.drawable.ic_download,
                    options = listOf(text(R.string.systems_art_missing), text(R.string.systems_art_all)),
                    selected = if (saved.artwork.missingOnly) 0 else 1,
                ) { index -> editArtwork(id) { it.copy(missingOnly = index == 0) } },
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
                start + "titles", text(R.string.systems_titles), text(R.string.systems_titles_about), R.drawable.ic_rename,
                enabled = view != LibraryView.Cross, isOn = look.titles,
            ) { on -> change { it.copy(titles = on) } },
        )
    }

    private fun editArtwork(systemId: String, change: (ArtworkChoice) -> ArtworkChoice) =
        state.editSystem(systemId) { it.copy(artwork = change(it.artwork)) }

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
