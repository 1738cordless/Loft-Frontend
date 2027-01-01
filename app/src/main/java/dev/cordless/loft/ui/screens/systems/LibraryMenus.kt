package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.MarqueePlace
import dev.cordless.loft.core.settings.keeping
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.browse.collectionOf
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.PictureProblem
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.hueOf
import dev.cordless.loft.ui.screens.library.PlatformMark
import dev.cordless.loft.ui.screens.surprise.SurpriseShelf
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
    private val hidden get() = app.extras.hidden

    /** Drawn on the stage, so it keeps its own places and never disturbs the real covers. */
    private val preview = LibraryActions(app, state, CoverPlaces(), this) { }

    // Start: the platform or the game in focus on the card, with the art the player gave it.

    private val focusedGame get() = if (state.selectionScope == SelectionScope.Game) state.game else null

    fun subject(): SheetFace? {
        if (state.loading != Loading.Ready) return null
        val system = state.system?.system ?: return SheetFace(text(R.string.place_systems), text(R.string.app_name), SystemHues[0])
        val all = state.collectionScope == CollectionScope.Platforms
        val game = focusedGame
        val dress = state.dressOf(system)
        val games = state.system?.games.orEmpty().size
        if (all) return allFace()
        return SheetFace(
            if (game != null) text(game.title) else text(if (system.name.length > LONG_NAME) system.shortName else system.name),
            if (game != null) text(system.shortName) else text(app.context.resources.getQuantityString(R.plurals.systems_games, games, games)),
            dress.hue,
            art = { size ->
                CardArt(size) {
                    if (game != null) BoxArt(game.id, dress.mark.icon) else WithCoverPictures(pictures) { PlatformArt(system, dress) }
                }
            },
            // The first tab is about what has focus. The others show what their boxes change.
            poster = { row ->
                if (game != null && app.session.menu?.list?.tab == 0) GameScene(game.id, game.title, system.name)
                else WithCoverPictures(pictures) { PlatformPoster(row, state, preview) }
            },
            fillsStage = true,
            banner = (game?.id ?: platformArtId(system.id)).let { id -> { CardGround(id) } },
        )
    }

    /** Start on the row of platforms is about all of them. Select is about the one in front. */
    private fun allFace(): SheetFace {
        val platforms = state.platforms.size
        return SheetFace(
            text(R.string.place_systems), text(app.context.resources.getQuantityString(R.plurals.menu_platforms, platforms, platforms)), SystemHues[0],
            poster = { row ->
                // What is set for the games of every platform shows on the one in front.
                val shown = if (row?.startsWith(EVERY) == true) row.removePrefix(EVERY) else ALL + row
                WithCoverPictures(pictures) { PlatformPoster(shown, state, preview) }
            },
            fillsStage = true,
        )
    }

    /** What is wanted most of the platform or the game in focus. */
    private fun focusRows(): List<RowItem> = buildList {
        val customize = RowItem.Action("customize", text(R.string.hint_customize), text(R.string.start_customize_about), R.drawable.ic_rename, hue = BoxHues.Look) { app.session.openDetails() }
        val game = focusedGame
        if (game != null) {
            add(playRow(game))
            add(favouriteRow(game))
            add(pinRow(game))
            state.platformOf(state.openSystemId, game)?.let { add(launchRow(it, game.id)) }
            add(customize)
        }
    }

    private fun playRow(game: Game) = RowItem.Action("play", text(R.string.systems_play), icon = R.drawable.ic_play, isFeature = true, hue = BoxHues.Play) {
        app.session.dismissPages()
        app.session.playGame(game.id)
    }

    private fun favouriteRow(game: Game) = RowItem.Toggle(
        "favourite", text(R.string.systems_favourite), text(R.string.systems_favourite_about),
        R.drawable.ic_star, isOn = state.isFavourite(game), hue = BoxHues.Love,
    ) { on -> app.library.marks.update { it.withFavourite(game.id, on) } }

    private fun pinRow(game: Game) = RowItem.Action("pin", text(R.string.pin_home), text(R.string.pin_about), R.drawable.ic_pin, hue = BoxHues.Screen) {
        app.session.pinGame(game.id)
    }

    /** Which emulator opens a platform or, with a [gameId], this one game. */
    private fun launchRow(system: SystemDef, gameId: String?) = RowItem.Action(
        "emulator", text(R.string.gp_launch), text(if (gameId == null) R.string.control_system_emulator else R.string.control_game_emulator), R.drawable.ic_rocket,
        enabled = pages.hasLaunchOptions(system, gameId), value = pages.launchNote(system, gameId), hue = BoxHues.Play,
    ) { deeper { back -> pages.launchWith(system, gameId, back) } }

    /** Which screen a platform or, with a [gameId], this one game opens on. With one screen there is nothing to choose. */
    fun screenRow(system: SystemDef, gameId: String?): RowItem? {
        if (!app.roles.isDual || isGroup(system.id)) return null
        val saved = if (gameId == null) state.prefs.of(system.id).playOn else state.prefs.gameScreens[gameId]
        return RowItem.Choice(
            "screen", text(R.string.systems_play_on), text(if (gameId == null) R.string.systems_play_on_about else R.string.launch_screen_game_about), R.drawable.ic_monitor,
            options = listOf(text(if (gameId == null) R.string.systems_play_default else R.string.gp_inherit)) + PlatformScreen.entries.map { text(it.label) },
            selected = saved?.let { it.ordinal + 1 } ?: 0, hue = BoxHues.Screen, span = BoxSpan.Wide,
        ) { index ->
            val screen = if (index == 0) null else PlatformScreen.entries[index - 1]
            if (gameId == null) state.editSystem(system.id) { it.copy(playOn = screen) } else state.edit { it.withScreen(gameId, screen) }
        }
    }

    /** Every platform with the emulator it opens in, so that all of them can be set in one go. */
    private fun launchers(): List<RowItem> = state.platforms.map { it.system }.filter { pages.hasLaunchOptions(it, null) }.map { system ->
        val dress = state.dressOf(system)
        RowItem.Action(
            "launch " + system.id, text(system.shortName), text(R.string.control_system_emulator), R.drawable.ic_controller, value = pages.launchNote(system, null), hue = dress.hue,
            mark = { size -> PlatformMark(GameLook(dress.hue, dress.mark.icon, consoleOf(system.id)), size) },
        ) { deeper { back -> pages.launchWith(system, null, back) } }
    }

    fun subjectRows(): List<RowItem> = buildList {
        if (state.loading != Loading.Ready) return@buildList
        val id = if (state.collectionScope == CollectionScope.Platforms) null else state.system?.system?.id
        if (id == null && (state.system != null || state.hiddenPlatforms.isNotEmpty())) {
            add(RowItem.Header("tab platforms", text(R.string.place_systems), R.drawable.ic_systems, isTab = true))
            if (state.hiddenPlatforms.isNotEmpty()) add(hiddenPlatformsRow())
        }
        if (id == null && state.system != null) {
            addAll(lookRows(Looks.Shelf))
            add(RowItem.Header("tab every", text(R.string.more_tab_games), R.drawable.ic_shelf, isTab = true))
            addAll(lookRows(Looks.Every))
            val launchers = launchers()
            if (launchers.isNotEmpty()) {
                add(RowItem.Header("tab launch", text(R.string.launch_tab), R.drawable.ic_rocket, isTab = true))
                addAll(launchers)
            }
        } else addAll(focusRows())
        if (id != null) {
            add(RowItem.Header("tab games", text(R.string.more_tab_games), R.drawable.ic_controller, isTab = true))
            addAll(gameRows(id, state))
            add(app.extras.surpriseRow(SurpriseShelf(text(state.system?.system?.shortName.orEmpty()), R.drawable.ic_controller) { state.games(id).map { it.id } }))
        }
        add(RowItem.Header("tab library", text(R.string.menu_tab_library), R.drawable.ic_folder, isTab = true))
        if (app.library.folders.state.value.folder != null) {
            add(RowItem.Action(
                "scan", text(R.string.setup_again), text(R.string.menu_scan_about), R.drawable.ic_reset, hue = BoxHues.Play, span = BoxSpan.Wide,
            ) {
                leaving {
                    app.library.setup.open(false)
                    app.library.setup.rescan()
                }
            })
        }
        add(app.extras.foldersRow())
        add(RowItem.Action(
            "storage", text(R.string.menu_storage), text(R.string.menu_storage_about), R.drawable.ic_monitor, hue = BoxHues.Files,
        ) { leaving { app.library.setup.open(true) } })
        if (state.system == null) {
            // Hiding the last game empties the shelf, and this is then the only way back to it.
            if (hidden.of(null).isNotEmpty()) add(hiddenRow(null))
            return@buildList
        }
        add(RowItem.Action(
            "download", text(R.string.menu_get_art), text(R.string.menu_get_art_about), R.drawable.ic_download,
            hue = BoxHues.Art, span = BoxSpan.Wide,
        ) { deeper { back -> getArt(id?.takeUnless(::isGroup), back) } })
        add(RowItem.Action(
            "import", text(R.string.menu_import_art), text(R.string.menu_import_art_about), R.drawable.ic_image, hue = BoxHues.Art,
        ) { leaving(app.session.artwork::importFolder) })
        add(app.extras.groupsRow())
        add(app.extras.playTimeRow())
        add(hiddenRow(null))
        if (id == null) return@buildList
        add(RowItem.Header("tab covers", text(R.string.menu_tab_covers), R.drawable.ic_carousel, isTab = true))
        addAll(lookRows(Looks.One(id)))
    }

    /** Fetches art for one platform or, with null, for every game. */
    private fun getArt(id: String?, back: () -> Unit) {
        val queue = app.session.artwork.queue
        val system = state.entry(id ?: return queue.library(back))?.system ?: return
        queue.system(id, system.name, state.prefs.of(id).artwork, back) { choice -> state.editSystem(id) { it.copy(artwork = choice) } }
    }

    private fun hiddenPlatformsRow() = RowItem.Action(
        "hidden platforms", text(R.string.platforms_hidden_title), text(R.string.platforms_hidden_about),
        R.drawable.ic_eye_off, value = text(state.hiddenPlatforms.size.toString()), hue = BoxHues.Quiet,
    ) {
        deeper { back ->
            app.session.openMenu(MenuSpec(text(R.string.platforms_hidden_title), onClosed = back) {
                state.hiddenPlatforms.map { entry ->
                    val system = entry.system
                    RowItem.Action(
                        system.id, text(system.name), text(R.string.platforms_restore_about),
                        state.dressOf(system).mark.icon, hue = state.hueOf(system.id), span = BoxSpan.Wide,
                    ) { leaving { state.restorePlatform(system.id) } }
                }
            })
        }
    }

    private fun hiddenRow(systemId: String?) = RowItem.Action(
        "hidden", text(R.string.menu_hidden_short), text(R.string.menu_hidden_about), R.drawable.ic_eye_off,
        value = hidden.of(systemId).size.let { if (it == 0) text(R.string.menu_hidden_zero) else text(it.toString()) }, hue = BoxHues.Quiet,
    ) { deeper { back -> hidden.open(systemId, back) } }

    /** Opens a page over the one on show, which comes back when it closes. */
    private fun deeper(open: (back: () -> Unit) -> Unit): PadResult {
        val parent = app.session.menu ?: return PadResult.Edge
        open { app.session.openMenu(parent) }
        return PadResult.Opened
    }

    private fun leaving(action: () -> Unit): PadResult {
        app.session.dismissPages()
        action()
        return PadResult.Opened
    }

    private fun sortRow(): RowItem = RowItem.Choice(
        ALL + "sort", text(R.string.systems_sort), text(R.string.systems_sort_about), R.drawable.ic_list,
        options = SystemSort.entries.map { text(it.label) } + text(R.string.systems_sort_custom),
        selected = state.prefs.sort?.ordinal ?: SystemSort.entries.size, span = BoxSpan.Wide,
    ) { index -> state.choosePlatformSort(SystemSort.entries.getOrNull(index)) }

    // Both steps use scrolling pages: a large library has more positions than fit in a choice popup.
    private fun arrangePlatforms(back: () -> Unit, moving: SystemDef? = null) {
        val title = if (moving == null) text(R.string.platform_order_edit)
            else text(R.string.platform_order_move, moving.shortName)
        val page = MenuSpec(title, onClosed = back) {
            state.platforms.mapIndexed { index, entry ->
                val system = entry.system
                RowItem.Action(
                    system.id, text(R.string.platform_order_slot, index + 1, system.shortName),
                    text(if (moving == null) R.string.platform_order_about else R.string.platform_order_destination),
                    R.drawable.ic_move, hue = state.hueOf(system.id), span = BoxSpan.Wide,
                    isChosen = moving?.id == system.id,
                ) {
                    if (moving == null) deeper { returnToOrder -> arrangePlatforms(returnToOrder, system) }
                    else {
                        state.movePlatform(moving.id, state.platforms.indexOfFirst { it.system.id == system.id })
                        back()
                        PadResult.Selected
                    }
                }
            }
        }
        val focus = moving ?: state.system?.system
        if (focus != null && !isGroup(focus.id)) page.list.focusOn(focus.id)
        app.session.openMenu(page)
    }

    fun gamePage(): MenuSpec? {
        val game = state.game ?: return null
        val system = state.entry(game.systemId)?.system ?: return null
        val hue = state.hueOf(system.id)
        val dressed = state.dressOf(system)
        val kind = state.marksOf(game).words(app.context)?.let { app.context.getString(R.string.home_two_facts, system.name, it) } ?: system.name
        lateinit var page: MenuSpec
        fun back() { if (state.game?.id == game.id) app.session.openMenu(page) }
        fun open(id: String, label: Int, about: Int, icon: Int, hue: Color, run: () -> Unit) =
            RowItem.Action(id, text(label), text(about), icon, hue = hue) { run(); PadResult.Opened }
        page = MenuSpec({
            SheetFace(
                text(game.title), text(kind), hue,
                poster = { GameScene(game.id, game.title, kind) }, fillsStage = true,
            )
        }) {
            buildList {
                add(playRow(game).copy(art = { BoxArt(game.id, dressed.mark.icon) }))
                add(favouriteRow(game))
                add(pinRow(game))
                if (pages.hasLaunchOptions(system, game.id)) {
                    add(RowItem.Action(
                        "emulator", text(R.string.gp_launch), text(R.string.control_game_emulator), R.drawable.ic_rocket, span = BoxSpan.Wide,
                        value = pages.launchNote(system, game.id), hue = BoxHues.Play,
                    ) {
                        pages.launchWith(system, game.id, ::back)
                        PadResult.Opened
                    })
                }
                add(open("art", R.string.systems_artwork, R.string.menu_art_about, R.drawable.ic_art, BoxHues.Art) {
                    app.session.artwork.item(ArtworkTarget(system.id, game.title, game.id), ::back)
                })
                add(open("facts", R.string.gp_details, R.string.menu_details_about, R.drawable.ic_info, BoxHues.Facts) {
                    pages.details(game.id, ::back)
                })
                // In a collection its place goes to moving, and Select opens the same page.
                if (state.level != Level.Detail && !state.canLift) {
                    add(RowItem.Action("about", text(R.string.menu_about_game), text(R.string.systems_about_game_about), R.drawable.ic_list, hue = BoxHues.Facts) {
                        if (state.game?.id == game.id) closing(state::openDetail) else PadResult.Edge
                    })
                }
                add(open("hide", R.string.menu_hide, R.string.menu_hide_about, R.drawable.ic_eye_off, BoxHues.Quiet) { hidden.ask(game, ::back) })
                if (dev.cordless.loft.data.library.isInstalledAppId(game.id)) {
                    app.library.appOf(game.id)?.let { add(dev.cordless.loft.ui.components.uninstallRow(app, it)) }
                }
                if (state.canLift) {
                    add(RowItem.Action("move", text(R.string.home_move), text(R.string.more_move_about), R.drawable.ic_move, hue = BoxHues.Screen) {
                        app.session.dismissPages()
                        if (state.lift()) PadResult.EditOn else PadResult.Edge
                    })
                }
                add(RowItem.Action("groups", text(R.string.group_kinds), text(R.string.group_add_about), R.drawable.ic_shelf, hue = BoxHues.Look) {
                    app.session.groups.choose(game, ::back)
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

    /** ZL and ZR go on to the next platform without leaving the page. */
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
            text(system.shortName), text(if (isGroup(system.id)) R.string.group_kind else R.string.systems_platform), dress.hue,
            poster = { row -> WithCoverPictures(pictures) { PlatformPoster(row, state, preview) } }, fillsStage = true,
        )
    }

    private fun platformRows(id: String): List<RowItem> {
        val saved = state.prefs.of(id)
        val system = state.entry(id)?.system ?: return emptyList()
        val dress = state.dressOf(system)
        val marks = if (isGroup(id)) SystemMark.entries else SystemMark.ofPlatforms
        return buildList {
            add(RowItem.Header("tab platform", text(if (isGroup(id)) R.string.group_kind else R.string.menu_tab_platform), dress.mark.icon, isTab = true))
            add(RowItem.Action(
                "art", text(R.string.systems_artwork), text(R.string.menu_art_about), R.drawable.ic_art, isFeature = true, hue = BoxHues.Art,
                art = { WithCoverPictures(pictures) { PlatformArt(system, dress) } },
            ) { deeper { back -> app.session.artwork.item(ArtworkTarget(id, system.name), back) } })
            add(RowItem.Action("pin", text(R.string.pin_home), text(R.string.more_pin_shelf_about), R.drawable.ic_pin, hue = BoxHues.Screen) { app.extras.pinShelf(id) })
            if (pages.hasLaunchOptions(system, null)) add(launchRow(system, null))
            if (!isGroup(id)) add(RowItem.Action(
                "batch", text(R.string.menu_get_art), text(R.string.find_system_help), R.drawable.ic_download, hue = BoxHues.Art,
            ) { deeper { back -> getArt(id, back) } })
            if (!isGroup(id)) add(hiddenRow(id))
            if (!isGroup(id) && id !in state.prefs.hiddenPlatforms) add(RowItem.Action(
                "hide platform", text(R.string.platforms_hide_title), text(R.string.platforms_hide_about),
                R.drawable.ic_eye_off, hue = BoxHues.Quiet,
            ) { leaving { state.hidePlatform(id) } })
            // With everything in black and white, or in the accent, a colour of its own would change nothing.
            if (app.settings.state.value.recipe.icons == IconKind.Colour) add(
                RowItem.Choice(
                    "hue", text(R.string.systems_colour), text(R.string.systems_colour_about), R.drawable.ic_palette,
                    options = HueNames.map { text(it) }, marks = SystemHues.map { OptionMark.Dot(it) },
                    selected = SystemHues.indexOf(dress.hue), hue = dress.hue,
                ) { index -> state.editSystem(id) { it.copy(hue = index) } },
            )
            add(
                RowItem.Choice(
                    "mark", text(R.string.systems_mark), text(R.string.systems_mark_about), dress.mark.icon,
                    options = marks.map { text(it.label) }, marks = marks.map { OptionMark.Icon(it.icon) },
                    selected = marks.indexOf(dress.mark).coerceAtLeast(0), hue = dress.hue,
                ) { index -> state.editSystem(id) { it.copy(mark = marks[index]) } },
            )
            add(
                RowItem.Choice(
                    "picture", text(R.string.menu_cover), pictureNote(id), R.drawable.ic_image,
                    options = listOf(text(R.string.menu_cover_loft), text(R.string.menu_cover_own)),
                    marks = listOf(OptionMark.Icon(R.drawable.ic_versions), OptionMark.Icon(R.drawable.ic_image)),
                    selected = if (saved.cover == null) 0 else 1, hue = BoxHues.Art,
                    onSelect = { index ->
                        // Taking your own picture again is how it is changed for another one.
                        if (index == 0) state.editSystem(id) { it.copy(cover = null) } else if (!choosePicture(id)) pictures.report(id, PictureProblem.NoPicker)
                    },
                ),
            )
            collectionOf(id)?.let { own ->
                val page = app.session.menu
                addAll(app.session.groups.rows(own, here = { page?.let(app.session::openMenu) }, gone = { }))
            }
            add(
                RowItem.Action("reset", text(R.string.menu_reset), text(R.string.systems_reset_about), R.drawable.ic_reset, isDanger = true) {
                    state.editSystem(id) { SystemPrefs(favourites = it.favourites) }
                    PadResult.Selected
                },
            )
            add(RowItem.Header("tab games", text(R.string.more_tab_games), R.drawable.ic_sort_up, isTab = true))
            addAll(gameRows(id, state))
            add(RowItem.Header("tab covers", text(R.string.menu_tab_covers), R.drawable.ic_carousel, isTab = true))
            addAll(lookRows(Looks.One(id)))
        }
    }

    private fun pictureNote(id: String) = when {
        pictures.isBusy(id) -> text(R.string.home_picture_copying)
        else -> when (pictures.problemOf(id)) {
            PictureProblem.TooBig -> text(R.string.home_picture_too_big)
            PictureProblem.Unreadable -> text(R.string.home_picture_unreadable)
            PictureProblem.NoPicker -> text(R.string.home_picture_no_picker)
            null -> text(R.string.systems_cover_about)
        }
    }

    /** What a page about covers is about. */
    private sealed interface Looks {
        /** The row of platforms. */
        data object Shelf : Looks

        /** The games of every platform at once. */
        data object Every : Looks

        data class One(val systemId: String) : Looks
    }

    /** How covers are laid out. */
    private fun lookRows(of: Looks): List<RowItem> {
        val start = when (of) {
            Looks.Shelf -> ALL
            Looks.Every -> EVERY
            is Looks.One -> ""
        }
        val look = when (of) {
            Looks.Shelf -> state.prefs.shelf
            Looks.Every -> state.prefs.games
            is Looks.One -> state.prefs.of(of.systemId).look
        }
        val view = when (of) {
            Looks.Shelf -> state.shelfView
            Looks.Every -> state.prefs.viewOf("")
            is Looks.One -> state.gamesView(of.systemId)
        }
        val isShelf = of == Looks.Shelf
        fun change(edit: (ShelfLook) -> ShelfLook) = when (of) {
            Looks.Shelf -> state.edit { it.copy(shelf = edit(it.shelf)) }
            Looks.Every -> state.edit { it.withEvery(edit) }
            is Looks.One -> state.editSystem(of.systemId) { it.copy(look = edit(it.look)) }
        }
        fun choose(view: LibraryView) = when (of) {
            Looks.Shelf -> state.chooseView(null, view)
            Looks.Every -> change { it.copy(view = view) }
            is Looks.One -> state.chooseView(of.systemId, view)
        }
        return listOfNotNull(
            RowItem.Choice(
                start + "view", text(R.string.menu_layout), text(R.string.systems_view_about), view.icon,
                options = LibraryView.entries.map { text(it.label) },
                marks = LibraryView.entries.map { layoutMark(it, look.sizeFraction, look.gap) },
                selected = view.ordinal, hue = BoxHues.Look, span = BoxSpan.Big,
            ) { index -> choose(LibraryView.entries[index]) },
            if (view != LibraryView.Carousel) null else RowItem.Choice(
                start + "position", text(R.string.row_position), text(R.string.row_position_about), R.drawable.ic_move,
                options = listOf(text(R.string.row_top), text(R.string.marquee_middle), text(R.string.row_bottom)),
                selected = look.position.ordinal, hue = BoxHues.Look, span = BoxSpan.Wide,
            ) { index -> change { it.copy(position = RowPosition.entries[index]) } },
            if (view != LibraryView.Carousel || look.position == RowPosition.Middle) null else RowItem.Toggle(
                start + "rowLogo", text(if (look.position == RowPosition.Bottom) R.string.row_above else R.string.row_below),
                text(R.string.row_logo_about), R.drawable.ic_image, isOn = look.rowLogo, hue = BoxHues.Art,
            ) { on -> change { it.copy(rowLogo = on) } },
            if (isShelf) sortRow() else RowItem.Choice(
                start + "shape", text(R.string.shape_title), text(if (of == Looks.Every) R.string.shape_every_about else R.string.shape_about), R.drawable.ic_resize,
                options = CoverShape.entries.map { text(it.label) },
                marks = CoverShape.entries.map { shape ->
                    if (shape == CoverShape.Box) OptionMark.Icon(R.drawable.ic_disc) else shapeMark(shape.aspectFor(1f))
                },
                selected = look.shape.ordinal, hue = BoxHues.Art, span = BoxSpan.Wide,
            ) { index -> change { it.copy(shape = CoverShape.entries[index]) } },
            if (isShelf && state.prefs.sort == null) RowItem.Action(
                ALL + "order", text(R.string.platform_order_edit), text(R.string.platform_order_about), R.drawable.ic_move,
                enabled = state.platforms.size > 1, hue = BoxHues.Look, span = BoxSpan.Wide,
            ) { deeper { back -> arrangePlatforms(back) } } else null,
            RowItem.Slider(
                start + "size", text(R.string.systems_size), text(R.string.systems_size_about), R.drawable.ic_resize,
                steps = ShelfLook.SIZE_STEPS, value = look.size.coerceIn(0, ShelfLook.SIZE_STEPS), hue = BoxHues.Look,
            ) { size -> change { it.copy(size = size) } },
            RowItem.Choice(
                start + "gap", text(R.string.systems_gap), text(R.string.systems_gap_about), R.drawable.ic_move,
                options = CoverGap.entries.map { text(it.label) },
                marks = CoverGap.entries.map { OptionMark.Spacing(it.ordinal / CoverGap.entries.lastIndex.toFloat()) },
                selected = look.gap.ordinal, hue = BoxHues.Look,
            ) { index -> change { it.copy(gap = CoverGap.entries[index]) } },
            if (!isShelf) null else RowItem.Toggle(
                start + "logoCards", text(R.string.platform_logo_cards), text(R.string.platform_logo_cards_about), R.drawable.ic_image,
                isOn = look.logoCards, hue = BoxHues.Art,
            ) { on -> change { it.copy(logoCards = on) } },
            if (isShelf) null else RowItem.Toggle(
                start + "titles", text(R.string.systems_titles), text(R.string.systems_titles_about), R.drawable.ic_rename,
                enabled = view != LibraryView.Cross, isOn = look.titles, hue = BoxHues.Look,
            ) { on -> change { it.copy(titles = on) } },
            if (isShelf || view != LibraryView.Carousel) null else RowItem.Toggle(
                start + "playtime", text(R.string.carousel_playtime), text(R.string.carousel_playtime_about), R.drawable.ic_clock,
                isOn = look.showPlaytime, hue = BoxHues.Look,
            ) { on -> change { it.copy(showPlaytime = on) } },
            RowItem.Toggle(
                start + "marquee", text(R.string.stage_logo_label), text(R.string.control_logo_help), R.drawable.ic_monitor,
                isOn = look.marquee, hue = BoxHues.Screen,
            ) { on -> change { it.copy(marquee = on) } },
            if (of is Looks.One) null else placeRow(start, look.marquee),
            RowItem.Toggle(
                start + "background", text(R.string.menu_background), text(R.string.control_background_help), R.drawable.ic_image,
                isOn = look.background, hue = BoxHues.Screen,
            ) { on -> change { it.copy(background = on) } },
            if (!isShelf) null else RowItem.Toggle(
                start + "groups", text(R.string.group_show), text(R.string.group_show_about), R.drawable.ic_shelf,
                isOn = state.prefs.groups, hue = BoxHues.Look,
            ) { on -> state.edit { it.copy(groups = on) } },
        )
    }

    /** Where the marquee stands belongs to the theme in use, so the maker of themes and this box always agree. */
    private fun placeRow(start: String, isShown: Boolean) = RowItem.Choice(
        start + "place", text(R.string.menu_marquee_place), text(R.string.menu_marquee_place_about), R.drawable.ic_monitor,
        options = listOf(text(R.string.marquee_middle), text(R.string.marquee_left), text(R.string.marquee_right)),
        marks = MarqueePlace.entries.map { place -> OptionMark.Drawn { tone, quiet -> marqueeMark(place, tone, quiet) } },
        selected = app.settings.value.recipe.marquee.ordinal, enabled = isShown, hue = BoxHues.Screen,
    ) { index -> app.settings.update { it.keeping(it.recipe.copy(marquee = MarqueePlace.entries[index])) } }

    private fun closing(action: () -> Unit): PadResult {
        app.session.closeMenu()
        action()
        return PadResult.Opened
    }

    companion object {
        /** Starts the ids of rows about the shelf of all systems. */
        const val ALL = "all "

        /** Starts the ids of rows about the games of every platform. */
        const val EVERY = "every "

        /** A longer name does not fit on the card on top of a page. */
        const val LONG_NAME = 20
    }
}

/** A screen with the marquee as a bar on it. */
private fun DrawScope.marqueeMark(place: MarqueePlace, tone: Color, quiet: Color) {
    val high = size.height * 0.72f
    val top = (size.height - high) / 2
    drawRoundRect(quiet, Offset(0f, top), Size(size.width, high), CornerRadius(high * 0.2f))
    val bar = Size(size.width * 0.46f, high * 0.24f)
    val edge = high * 0.17f
    val at = when (place) {
        MarqueePlace.Middle -> Offset((size.width - bar.width) / 2, (size.height - bar.height) / 2)
        MarqueePlace.Left -> Offset(edge, top + high - edge - bar.height)
        MarqueePlace.Right -> Offset(size.width - edge - bar.width, top + high - edge - bar.height)
    }
    drawRoundRect(tone, at, bar, CornerRadius(bar.height * 0.36f))
}

/** In the order of [SystemHues]. */
private val HueNames = listOf(
    R.string.colour_blue, R.string.colour_red, R.string.colour_green, R.string.colour_violet,
    R.string.colour_orange, R.string.colour_teal, R.string.colour_pink, R.string.colour_slate,
)
