package dev.cordless.loft.ui.screens.systems

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.play.toGame
import dev.cordless.loft.data.browse.EntryKind
import dev.cordless.loft.data.browse.GameFacts
import dev.cordless.loft.data.browse.RomDetails
import dev.cordless.loft.data.browse.romDetails
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.emulators.EmulatorOption
import dev.cordless.loft.data.emulators.EvidenceStatus
import dev.cordless.loft.data.emulators.LaunchOptions
import dev.cordless.loft.data.emulators.extensionOf
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.settings.ReadingState
import dev.cordless.loft.ui.theme.Radius
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Children of the platform and game menus. The caller owns the parent and its cursor. */
internal class GamePages(
    private val app: AppContainer,
    /** Which screen a platform or one game opens on. Null where there is nothing to choose. */
    private val screenRow: (SystemDef, gameId: String?) -> RowItem?,
) {
    private val library get() = app.library
    private val session get() = app.session
    private val context get() = app.context

    /** The emulator the player picked here, or null while the usual one is used. */
    fun pickedName(system: SystemDef, gameId: String?): UiText? {
        val saved = library.player.picks.value
        val ref = (if (gameId == null) saved.perSystem[system.id] else saved.perGame[gameId]) ?: return null
        return library.emulators?.optionsFor(system.id, system.emulators)?.firstOrNull { it.ref == ref }?.let { text(it.displayName()) }
    }

    /** What a box that leads to [launchWith] says under its name. */
    fun launchNote(system: SystemDef, gameId: String?): UiText? = when {
        system.emulators.isEmpty() || gameId?.let(library::isApp) == true -> null
        else -> pickedName(system, gameId) ?: text(if (gameId == null) R.string.gp_auto else R.string.gp_inherit)
    }

    /** True when there is anything about opening a platform or game that the player can choose. */
    fun hasLaunchOptions(system: SystemDef, gameId: String?) = launchNote(system, gameId) != null || screenRow(system, gameId) != null

    /** How a platform or, with a [gameId], this one game opens: in which emulator, and on which screen. */
    fun launchWith(system: SystemDef, gameId: String?, back: () -> Unit) {
        if (launchNote(system, gameId) == null) {
            val name = gameId?.let { library.index.value?.game(it)?.title } ?: system.name
            session.openMenu(MenuSpec({ SheetFace(text(R.string.gp_launch), text(name), BoxHues.Play) }, onClosed = back) { listOfNotNull(screenRow(system, gameId)) })
            return
        }
        val title = text(R.string.gp_launch)
        load(title, back, { launchWith(system, gameId, back) }) { index ->
            val game = gameId?.let { index?.game(it) }
            if (gameId != null && game?.systemId != system.id) return@load null
            val set = checkNotNull(library.emulators)
            val player = library.player
            val options = if (game == null) {
                player.launchOptions(set, system.id, system.emulators)
            } else {
                val file = checkNotNull(index?.launchReference(game.id))
                player.launchOptions(set, file.toGame(game.id, system.id), system.emulators)
            }
            val saved = player.picks.value
            val own = if (game == null) saved.ownPicks(index?.gamesOf(system.id).orEmpty().map { it.id }) else emptySet()
            val picked = if (game == null) saved.perSystem[system.id] else saved.perGame[game.id]
            val missing = set.optionsFor(system.id, system.emulators)
                .filter { game == null || it.opens(extensionOf(game.file.name)) }.distinctBy { it.emulator.id }
                .filter { one -> options.choices.none { it.build != null && it.option.emulator.id == one.emulator.id } }
            // With something to play on, only the best ones that could be added are named.
            val sources = if (options.choices.none { it.canUse }) missing else missing.filter { it.core == null }.take(MOST_MISSING)
            picker(system, game, index, options, picked, own, sources, back)
        }
    }

    private fun picker(
        system: SystemDef, game: LibraryGame?, index: GameIndex?, options: LaunchOptions,
        picked: String?, own: Set<String>, sources: List<EmulatorOption>, back: () -> Unit,
    ): MenuSpec {
        val face = SheetFace(text(R.string.gp_launch), text(game?.title ?: system.name), BoxHues.Play)
        lateinit var page: MenuSpec
        fun refresh() = launchWith(system, game?.id, back)
        fun save(ref: String?): PadResult {
            if (!active(page)) return PadResult.Quiet
            if (game != null && library.index.value !== index) {
                refresh()
                return PadResult.Opened
            }
            return change(back, ::refresh) {
                if (game == null) library.player.pickForSystem(system.id, ref)
                else library.player.pickForGame(game.id, ref)
            }
        }
        // A choice cannot switch single options off, so every emulator is an action of its own.
        val rows = buildList<RowItem> {
            val reset = if (game == null) R.string.gp_auto else R.string.gp_inherit
            add(RowItem.Action("default", text(reset), text(R.string.gp_saves), if (game == null) R.drawable.ic_bolt else system.mark.icon,
                value = options.otherwise?.let { text(it.displayName()) }, isChosen = picked == null, span = BoxSpan.Wide) { save(null) })
            if (picked != null && options.choices.none { it.option.ref == picked }) {
                add(disabled("unknown", text(R.string.gp_removed), selected = true))
            }
            if (options.choices.none { it.canUse }) {
                val message = if (options.choices.none { it.build != null }) R.string.gp_none else R.string.gp_no_match
                add(RowItem.Action("refresh", text(R.string.gp_retry), text(message), R.drawable.ic_update, span = BoxSpan.Wide) {
                    if (active(page)) refresh()
                    PadResult.Opened
                })
            }
            for (choice in options.choices) {
                val option = choice.option
                val selected = option.ref == picked
                val label = text(option.core?.name ?: option.emulator.name)
                val id = "option:${option.ref}"
                val icon = choice.build?.let { build -> appMark(build.packageName) }
                if (!choice.canUse) {
                    val why = if (choice.build == null) text(R.string.gp_missing) else text(R.string.gp_wrong_type)
                    add(disabled(id, label, why, selected, icon))
                } else {
                    val note = when {
                        option.emulator.notes.contains("experimental", ignoreCase = true) ->
                            if (option.emulator.notes.contains("Adreno")) R.string.gp_adreno else R.string.gp_experimental
                        option.emulator.status == EvidenceStatus.Unverified -> R.string.gp_unverified
                        option.core != null -> R.string.gp_core
                        option.emulator.status == EvidenceStatus.SourceVerified -> R.string.gp_untested
                        else -> R.string.gp_saves
                    }
                    add(RowItem.Action(id, label, text(note), R.drawable.ic_controller, isChosen = selected, mark = icon,
                        value = if (option.core != null) text(option.emulator.name) else null) { save(option.ref) })
                }
            }
            if (sources.isNotEmpty()) {
                add(RowItem.Header("sources", text(R.string.gp_sources)))
                for (source in sources) {
                    val emu = source.emulator
                    add(RowItem.Action("source:${emu.id}", text(emu.name), text(R.string.gp_missing), R.drawable.ic_external, hue = BoxHues.Screen) {
                        read(page, text(emu.name), emu.officialSource)
                    })
                }
            }
            if (own.isNotEmpty()) {
                val count = context.resources.getQuantityString(R.plurals.gp_games, own.size, own.size)
                add(RowItem.Action("reset", text(R.string.gp_reset), text(R.string.gp_reset_about), R.drawable.ic_reset,
                    value = text(count), hue = BoxHues.Quiet, span = BoxSpan.Wide) {
                    if (active(page)) confirmReset(page, count, back, ::refresh) {
                        check(library.index.value === index)
                        library.player.changePicks { it.withoutGames(own) }
                    }
                    PadResult.Opened
                })
            }
        }
        page = MenuSpec(face = { face }, onClosed = back) {
            val screen = screenRow(system, game?.id)
            if (screen == null) rows else listOf(RowItem.Header("with", text(R.string.launch_emulator))) + rows.takeWhile { it.id != "sources" } +
                listOf(RowItem.Header("where", text(R.string.systems_play_on)), screen) + rows.dropWhile { it.id != "sources" }
        }
        if (options.choices.any { it.canUse && it.option.ref == picked }) page.list.focusOn("option:$picked")
        return page
    }

    private fun confirmReset(parent: MenuSpec, count: String, back: () -> Unit, refresh: () -> Unit, edit: suspend () -> Unit) {
        lateinit var page: MenuSpec
        page = MenuSpec(text(R.string.gp_confirm, count), onClosed = { session.openMenu(parent) }) {
            listOf(
                RowItem.Action("keep", text(R.string.gp_keep), text(R.string.gp_reset_about), R.drawable.ic_check) { close(page) },
                RowItem.Action("reset", text(R.string.gp_reset), text(R.string.gp_reset_about), R.drawable.ic_reset, isDanger = true) {
                    if (active(page)) change(back, refresh, edit) else PadResult.Quiet
                },
            )
        }
        session.openMenu(page)
    }

    /** Saving is over before anyone could read a page about it, so there is one only when it takes long or fails. */
    private fun change(back: () -> Unit, retry: () -> Unit, edit: suspend () -> Unit): PadResult {
        val from = session.menu ?: return PadResult.Quiet
        // Committing a deliberate pick outlives the page. Only its navigation is conditional.
        app.main.launch {
            try {
                edit()
                if (active(from)) {
                    session.dismissPages()
                    back()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (active(from)) session.openMenu(errorPage(R.string.gp_save_failed, back, retry))
            }
        }
        return PadResult.Selected
    }

    fun details(gameId: String, back: () -> Unit) {
        load(text(R.string.gp_details), back, { details(gameId, back) }) { index ->
            if (index == null) return@load null
            val game = index.game(gameId) ?: return@load null
            library.marks.awaitLoaded()
            library.added.awaitLoaded()
            val facts = GameFacts(library.plays.history.value, library.marks.state.value, library.added.state.value)
            val rom = romDetails(index, facts, gameId, System.currentTimeMillis(), library.isApp(gameId)) ?: return@load null
            val system = library.systems.firstOrNull { it.id == rom.systemId }
            factsPage(rom, game, system?.name ?: rom.systemId, back)
        }
    }

    private fun factsPage(rom: RomDetails, game: LibraryGame, platform: String, back: () -> Unit): MenuSpec {
        fun word(id: Int) = context.getString(id)
        fun size(bytes: Long?) = bytes?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
        fun date(time: Long?) = time?.takeIf { it > 0 }?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
        val name = rom.name
        val fromPrism = rom.isShortcut && rom.format == "NUTSHELL"
        val large = listOfNotNull(
            (if (fromPrism) word(R.string.gp_managed) else size(rom.size))?.let {
                word(if (game.isComplete || fromPrism) R.string.gp_size else R.string.gp_found_size) to it
            },
            when (rom.kind) {
                EntryKind.File -> rom.format
                EntryKind.Shortcut -> word(if (fromPrism) R.string.gp_shortcut else R.string.launch_kind_shortcut)
                EntryKind.Folder -> word(R.string.launch_kind_folder)
                EntryKind.App -> word(R.string.launch_kind_app)
            }?.let { word(R.string.gp_type) to it },
            word(R.string.menu_sheet_played) to
                if (rom.played > 0) DateUtils.formatElapsedTime(rom.played / 1000) else word(R.string.menu_sheet_never),
        )
        val groups = listOf(
            FactGroup(
                word(R.string.menu_sheet_file),
                listOf(
                    word(R.string.gp_scan) to word(R.string.gp_unconfirmed).takeIf { game.isUnconfirmed },
                    word(R.string.menu_sheet_name) to rom.fileName,
                    word(R.string.gp_folder) to rom.folders.joinToString(" / "),
                    word(R.string.gp_modified) to date(rom.modified),
                    word(R.string.gp_title_id) to rom.titleId.takeIf { rom.systemId == "switch" },
                    word(R.string.gp_list) to word(R.string.gp_unreadable).takeIf { game.partsUnknown },
                    word(R.string.gp_missing_parts) to rom.missingParts.takeIf { it > 0 }?.toString(),
                ),
            ),
            FactGroup(
                word(R.string.gp_tags),
                listOf(
                    word(R.string.gp_region) to name.regions.joinToString { regionName(context, it) },
                    word(R.string.gp_languages) to name.languages.joinToString { Locale.forLanguageTag(it).displayLanguage },
                    word(R.string.gp_revision) to name.revision,
                    word(R.string.gp_year) to name.year?.toString(),
                    word(R.string.gp_disc) to name.disc?.let { disc -> name.discs?.let { context.getString(R.string.gp_of, disc, it) } ?: disc.toString() },
                ),
            ),
            FactGroup(
                word(R.string.gp_history),
                listOf(
                    word(R.string.gp_added) to date(rom.addedAt),
                    word(R.string.gp_times) to rom.timesPlayed.takeIf { it > 0 }?.toString(),
                    word(R.string.gp_last) to date(rom.lastPlayed),
                ),
            ),
            FactGroup(word(R.string.gp_parts), rom.parts.map { (size(it.size) ?: word(R.string.gp_found)) to it.name }),
        )
        return sheetPage(
            SheetFace(
                text(name.title.ifBlank { rom.title }), text(platform), BoxHues.Facts,
                poster = { GameScene(rom.gameId, rom.title, platform) }, fillsStage = true,
            ),
            large, groups, back,
        )
    }

    /** A page that is only read. The controller scrolls it and B closes it. */
    private fun sheetPage(face: SheetFace, large: List<Pair<String, String>>, groups: List<FactGroup>, back: () -> Unit): MenuSpec {
        val reading = ReadingState()
        return MenuSpec(
            face = { face }, onClosed = back, actsOnOpen = false,
            custom = { modifier, _ -> FactSheet(reading, large, groups, modifier) },
            onInput = { event -> reading.onPad(event).let { if (it == PadResult.Ignored && event.action.isDirection) PadResult.Edge else it } },
        ) { emptyList() }
    }

    /** An address large enough to copy down. Loft opens no web page by itself. */
    private fun read(parent: MenuSpec, label: UiText, value: String): PadResult {
        if (!active(parent)) return PadResult.Quiet
        lateinit var page: MenuSpec
        page = MenuSpec({ SheetFace(label, text(R.string.gp_sources), BoxHues.Screen) }, onClosed = { session.openMenu(parent) }) {
            listOf(RowItem.Action("site", text(value), icon = R.drawable.ic_external, value = text(R.string.gp_back)) { close(page) })
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    /** Works a page out while the one before it stays in sight, and says so only when that takes long. */
    private fun load(title: UiText, back: () -> Unit, retry: () -> Unit, build: suspend (GameIndex?) -> MenuSpec?) {
        val index = library.index.value
        val from = session.menu.takeIf { session.menuOpen }
        if (loading?.isActive == true && from != null) return
        var waiting: MenuSpec? = null
        fun stillHere() = waiting?.let(::active) ?: (session.menu.takeIf { session.menuOpen } === from)
        loading = app.main.launch {
            val patience = launch {
                delay(PATIENCE)
                if (!stillHere()) return@launch
                val page = MenuSpec({ SheetFace(title) }, onClosed = { loading?.cancel(); back() }) {
                    listOf(RowItem.Action("back", text(R.string.gp_back), text(R.string.gp_loading), R.drawable.ic_clock) {
                        session.closeMenu()
                        PadResult.Closed
                    })
                }
                waiting = page
                session.openMenu(page)
            }
            val result = try {
                withContext(Dispatchers.IO) { build(index) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                errorPage(R.string.gp_load_failed, back, retry)
            }
            patience.cancel()
            // The player may have gone somewhere else meanwhile. Never bring a displaced page back.
            if (!stillHere()) return@launch
            loading = null
            when {
                library.index.value !== index -> retry()
                result != null -> session.openMenu(result)
                waiting != null -> session.closeMenu()
            }
        }
    }

    private var loading: Job? = null

    private fun errorPage(message: Int, back: () -> Unit, retry: () -> Unit): MenuSpec {
        lateinit var page: MenuSpec
        page = MenuSpec(text(message), onClosed = back) {
            listOf(RowItem.Action("retry", text(R.string.gp_retry), icon = R.drawable.ic_update) {
                if (active(page)) retry()
                PadResult.Opened
            }, RowItem.Action("back", text(R.string.gp_back), icon = R.drawable.ic_close, hue = BoxHues.Quiet) { close(page) })
        }
        return page
    }

    private fun active(page: MenuSpec) = session.menuOpen && session.menu === page

    private fun close(page: MenuSpec): PadResult {
        if (!active(page)) return PadResult.Quiet
        session.closeMenu()
        return PadResult.Closed
    }

    private fun disabled(
        id: String, label: UiText, reason: UiText? = null, selected: Boolean = false, mark: (@Composable (Dp) -> Unit)? = null,
    ) = RowItem.Action(id, label, enabled = false, icon = R.drawable.ic_controller, value = reason, isChosen = selected, mark = mark) { PadResult.Edge }

    /** The emulator's own icon, when Android lets us see it. */
    private fun appMark(packageName: String): (@Composable (Dp) -> Unit)? {
        val ref = app.installedApps.all?.firstOrNull { it.ref.packageName == packageName }?.ref ?: return null
        return { size -> AppIcon(app.installedApps, ref, size, Radius.sm) }
    }

    private fun EmulatorOption.displayName() = core?.let { context.getString(R.string.gp_pair, emulator.name, it.name) } ?: emulator.name

    private companion object {
        /** Milliseconds before a page that is still being worked out says so. */
        const val PATIENCE = 400L
    }
}

/** How many emulators that are not installed are named below the ones that are. */
private const val MOST_MISSING = 2
