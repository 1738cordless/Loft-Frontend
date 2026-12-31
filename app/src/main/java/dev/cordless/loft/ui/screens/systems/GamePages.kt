package dev.cordless.loft.ui.screens.systems

import android.icu.text.BreakIterator
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
import dev.cordless.loft.data.scrape.Region
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Children of the platform and game menus. The caller owns the parent and its cursor. */
internal class GamePages(private val app: AppContainer) {
    private val library get() = app.library
    private val session get() = app.session
    private val context get() = app.context

    fun launchWith(system: SystemDef, gameId: String?, back: () -> Unit) {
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
            val sources = if (options.choices.none { it.canUse }) {
                set.optionsFor(system.id, system.emulators)
                    .filter { game == null || it.opens(extensionOf(game.file.name)) }
                    .distinctBy { it.emulator.id }
            } else emptyList()
            picker(system, game, index, options, picked, own, sources, back)
        }
    }

    private fun picker(
        system: SystemDef, game: LibraryGame?, index: GameIndex?, options: LaunchOptions,
        picked: String?, own: Set<String>, sources: List<EmulatorOption>, back: () -> Unit,
    ): MenuSpec {
        val face = SheetFace(text(R.string.gp_launch), text(game?.title ?: system.name))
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
        // A Choice drop-down cannot disable individual entries. Actions keep pad and touch in sync.
        val rows = buildList<RowItem> {
            val reset = if (game == null) R.string.gp_auto else R.string.gp_inherit
            add(RowItem.Action("default", text(reset), text(R.string.gp_saves),
                icon = checkIcon(picked == null), value = options.otherwise?.let { text(it.displayName()) }) { save(null) })
            if (picked != null && options.choices.none { it.option.ref == picked }) {
                add(disabled("unknown", text(R.string.gp_removed), selected = true))
            }
            if (options.choices.none { it.canUse }) {
                val message = if (options.choices.none { it.build != null }) R.string.gp_none else R.string.gp_no_match
                add(RowItem.Action("refresh", text(R.string.gp_retry), text(message)) {
                    if (active(page)) refresh()
                    PadResult.Opened
                })
                add(RowItem.Header("reason", text(message)))
            }
            for (choice in options.choices) {
                val option = choice.option
                val selected = option.ref == picked
                val label = text(option.displayName())
                val id = "option:${option.ref}"
                if (!choice.canUse) {
                    val why = if (choice.build == null) text(R.string.gp_missing) else text(R.string.gp_wrong_type)
                    add(disabled(id, label, why, selected))
                } else {
                    val note = when {
                        option.emulator.notes.contains("experimental", ignoreCase = true) ->
                            if (option.emulator.notes.contains("Adreno")) R.string.gp_adreno else R.string.gp_experimental
                        option.emulator.status == EvidenceStatus.Unverified -> R.string.gp_unverified
                        option.core != null -> R.string.gp_core
                        option.emulator.status == EvidenceStatus.SourceVerified -> R.string.gp_untested
                        else -> R.string.gp_saves
                    }
                    add(RowItem.Action(id, label, text(note), icon = checkIcon(selected),
                        value = if (option.core != null) text(R.string.gp_core_label) else null) { save(option.ref) })
                }
            }
            if (sources.isNotEmpty()) {
                add(RowItem.Header("sources", text(R.string.gp_sources)))
                for (source in sources) {
                    val emu = source.emulator
                    add(RowItem.Action("source:${emu.id}", text(emu.name), text(emu.officialSource), goesDeeper = true) {
                        read(page, text(emu.name), emu.officialSource)
                    })
                }
            }
            if (own.isNotEmpty()) {
                add(RowItem.Header("games", text(R.string.gp_overrides)))
                val count = context.resources.getQuantityString(R.plurals.gp_games, own.size, own.size)
                add(RowItem.Action("reset", text(R.string.gp_reset), text(R.string.gp_reset_about),
                    value = text(count), goesDeeper = true) {
                    if (active(page)) confirmReset(page, count, back, ::refresh) {
                        check(library.index.value === index)
                        library.player.changePicks { it.withoutGames(own) }
                    }
                    PadResult.Opened
                })
            }
            add(backRow { page })
        }
        page = MenuSpec(face = { face }, onClosed = back) { rows }
        if (options.choices.any { it.canUse && it.option.ref == picked }) page.list.focusOn("option:$picked")
        return page
    }

    private fun confirmReset(parent: MenuSpec, count: String, back: () -> Unit, refresh: () -> Unit, edit: suspend () -> Unit) {
        lateinit var page: MenuSpec
        page = MenuSpec(text(R.string.gp_confirm, count), onClosed = { session.openMenu(parent) }) {
            listOf(
                RowItem.Action("keep", text(R.string.gp_keep), text(R.string.gp_reset_about)) { close(page) },
                RowItem.Action("reset", text(R.string.gp_reset), text(R.string.gp_reset_about), isDanger = true) {
                    if (active(page)) change(back, refresh, edit) else PadResult.Quiet
                },
            )
        }
        session.openMenu(page)
    }

    // Committing a deliberate pick outlives the sheet. Only its navigation is conditional.
    private fun change(back: () -> Unit, retry: () -> Unit, edit: suspend () -> Unit): PadResult {
        lateinit var saving: MenuSpec
        saving = MenuSpec(text(R.string.gp_saving), onClosed = back) { listOf(backRow { saving }) }
        session.openMenu(saving)
        app.main.launch {
            try {
                edit()
                if (active(saving)) session.closeMenu()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (active(saving)) session.openMenu(errorPage(R.string.gp_save_failed, back, retry))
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
            val face = SheetFace(text(rom.name.title.ifBlank { rom.title }), text(R.string.gp_details))
            lateinit var page: MenuSpec
            val rows = buildList<RowItem> {
                fun field(label: Int, value: String?) {
                    if (value.isNullOrBlank()) return
                    add(RowItem.Action("field:$label", text(label), text(value), value = text(value.takeIf { it.length <= 18 }
                        ?: context.getString(R.string.gp_read)), goesDeeper = true) { read(page, text(label), value) })
                }
                fun date(label: Int, time: Long?) {
                    if (time != null && time > 0) field(label, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time)))
                }
                fun size(bytes: Long?) = bytes?.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
                fun word(id: Int) = context.getString(id)
                if (game.isUnconfirmed) field(R.string.gp_scan, word(R.string.gp_unconfirmed))
                field(R.string.gp_name, rom.title)
                field(R.string.gp_platform, system?.name ?: rom.systemId)
                field(R.string.gp_file, rom.fileName)
                val fromPrism = rom.isShortcut && rom.format == "NUTSHELL"
                field(R.string.gp_type, when (rom.kind) {
                    EntryKind.File -> rom.format
                    EntryKind.Shortcut -> word(if (fromPrism) R.string.gp_shortcut else R.string.launch_kind_shortcut)
                    EntryKind.Folder -> word(R.string.launch_kind_folder)
                    EntryKind.App -> word(R.string.launch_kind_app)
                })
                if (fromPrism) field(R.string.gp_size, word(R.string.gp_managed))
                else field(if (game.isComplete) R.string.gp_size else R.string.gp_found_size, size(rom.size))
                field(R.string.gp_folder, rom.folders.joinToString(" / "))
                date(R.string.gp_modified, rom.modified)
                if (rom.systemId == "switch") field(R.string.gp_title_id, rom.titleId)
                if (rom.parts.isNotEmpty() || !game.isComplete) {
                    add(RowItem.Header("parts", text(R.string.gp_parts)))
                    if (game.partsUnknown) field(R.string.gp_list, word(R.string.gp_unreadable))
                    if (rom.missingParts > 0) field(R.string.gp_missing_parts, rom.missingParts.toString())
                    if (rom.parts.isNotEmpty()) {
                        val count = context.resources.getQuantityString(R.plurals.gp_files, rom.parts.size, rom.parts.size)
                        add(RowItem.Action("files", text(R.string.gp_found), text(count), value = text(count), goesDeeper = true) {
                            if (active(page)) parts(page, rom)
                            PadResult.Opened
                        })
                    }
                }
                val name = rom.name
                if (name.regions.isNotEmpty() || name.languages.isNotEmpty() || name.revision != null || name.disc != null || name.year != null) {
                    add(RowItem.Header("tags", text(R.string.gp_tags)))
                    field(R.string.gp_region, name.regions.joinToString { region ->
                        when (region) {
                            Region.Usa -> word(R.string.gp_usa)
                            Region.UnitedKingdom -> word(R.string.gp_uk)
                            Region.HongKong -> word(R.string.gp_hk)
                            else -> region.name
                        }
                    })
                    field(R.string.gp_languages, name.languages.joinToString { Locale.forLanguageTag(it).displayLanguage })
                    field(R.string.gp_revision, name.revision)
                    field(R.string.gp_year, name.year?.toString())
                    name.disc?.let { disc -> field(R.string.gp_disc, name.discs?.let { context.getString(R.string.gp_of, disc, it) } ?: disc.toString()) }
                }
                if (rom.addedAt != null || rom.timesPlayed > 0 || rom.played > 0 || rom.lastPlayed != null) {
                    add(RowItem.Header("history", text(R.string.gp_history)))
                    date(R.string.gp_added, rom.addedAt)
                    if (rom.timesPlayed > 0) field(R.string.gp_times, rom.timesPlayed.toString())
                    if (rom.played > 0) field(R.string.gp_time, DateUtils.formatElapsedTime(rom.played / 1000))
                    date(R.string.gp_last, rom.lastPlayed)
                }
                add(backRow { page })
            }
            page = MenuSpec(face = { face }, onClosed = back) { rows }
            page
        }
    }

    private fun parts(parent: MenuSpec, rom: RomDetails) {
        lateinit var page: MenuSpec
        val rows = rom.parts.mapIndexed { index, file ->
            val bytes = file.size.takeIf { it > 0 }?.let { text(Formatter.formatShortFileSize(context, it)) }
            RowItem.Action("part:$index", text(file.name), text(file.name), value = bytes, goesDeeper = true) {
                read(page, text(R.string.gp_of, index + 1, rom.parts.size), file.name)
            }
        } + backRow { page }
        page = MenuSpec(text(R.string.gp_parts), onClosed = { session.openMenu(parent) }) { rows }
        session.openMenu(page)
    }

    /** Sheet rows are single-line. Give long names a two-line reader with pad and touch paging.
     * ICU keeps combining marks and surrogate pairs together. No file paths or URIs are fetched. */
    private fun read(parent: MenuSpec, label: UiText, value: String): PadResult {
        if (!active(parent)) return PadResult.Quiet
        val breaks = BreakIterator.getCharacterInstance().apply { setText(value) }
        val pages = buildList {
            var start = 0
            var end = 0
            while (end < value.length) {
                var units = 0
                while (end < value.length && units < PAGE_UNITS) {
                    units += if (value[end].code < 128) 1 else 2
                    end = breaks.next()
                }
                add(value.substring(start, end))
                start = end
            }
        }
        if (pages.isEmpty()) return PadResult.Edge
        var at by mutableIntStateOf(0)
        lateinit var page: MenuSpec
        fun step(by: Int): PadResult {
            if (!active(page) || at + by !in pages.indices) return PadResult.Edge
            at += by
            return PadResult.TabChanged
        }
        page = MenuSpec(
            face = { SheetFace(text(pages[at]), label) },
            step = if (pages.size > 1) ::step else null,
            onClosed = { session.openMenu(parent) },
        ) {
            buildList {
                if (pages.size > 1) {
                    add(RowItem.Action("next", text(R.string.gp_next), text(value), enabled = at < pages.lastIndex,
                        value = text(R.string.gp_of, at + 1, pages.size)) { step(1) })
                    add(RowItem.Action("previous", text(R.string.gp_previous), text(value), enabled = at > 0) { step(-1) })
                }
                add(backRow { page })
            }
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    private fun load(title: UiText, back: () -> Unit, retry: () -> Unit, build: suspend (GameIndex?) -> MenuSpec?) {
        val index = library.index.value
        var job: Job? = null
        lateinit var waiting: MenuSpec
        waiting = MenuSpec(title, onClosed = { job?.cancel(); back() }) {
            listOf(disabled("loading", text(R.string.gp_loading)), backRow { waiting })
        }
        session.openMenu(waiting)
        job = app.main.launch {
            val result = try {
                withContext(Dispatchers.IO) { build(index) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                errorPage(R.string.gp_load_failed, back, retry)
            }
            // Replacing a sheet does not call its onClosed. Never bring a displaced page back.
            if (active(waiting)) {
                when {
                    library.index.value !== index -> retry()
                    result == null -> session.closeMenu()
                    else -> session.openMenu(result)
                }
            }
        }
    }

    private fun errorPage(message: Int, back: () -> Unit, retry: () -> Unit): MenuSpec {
        lateinit var page: MenuSpec
        page = MenuSpec(text(message), onClosed = back) {
            listOf(RowItem.Action("retry", text(R.string.gp_retry)) {
                if (active(page)) retry()
                PadResult.Opened
            }, backRow { page })
        }
        return page
    }

    private fun active(page: MenuSpec) = session.menuOpen && session.menu === page

    private fun close(page: MenuSpec): PadResult {
        if (!active(page)) return PadResult.Quiet
        session.closeMenu()
        return PadResult.Closed
    }

    private fun backRow(page: () -> MenuSpec) = RowItem.Action("back", text(R.string.gp_back)) { close(page()) }

    private fun checkIcon(selected: Boolean) = if (selected) R.drawable.ic_check else null

    private fun disabled(id: String, label: UiText, reason: UiText? = null, selected: Boolean = false) =
        RowItem.Action(id, label, enabled = false, icon = checkIcon(selected), value = reason) { PadResult.Edge }

    private fun EmulatorOption.displayName() = core?.let { context.getString(R.string.gp_pair, emulator.name, it.name) } ?: emulator.name

    private companion object {
        const val PAGE_UNITS = 28
    }
}
