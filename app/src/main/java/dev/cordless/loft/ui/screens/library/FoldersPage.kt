package dev.cordless.loft.ui.screens.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.library.GameLibraryState
import dev.cordless.loft.data.library.LibraryFolder
import dev.cordless.loft.data.library.LibraryProblem
import dev.cordless.loft.data.library.OtherFolder
import dev.cordless.loft.data.library.ScanEnd
import dev.cordless.loft.data.library.partOf
import dev.cordless.loft.dual.LoftActivity
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.ConsoleGroup
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.IconPoster
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.setup.message
import dev.cordless.loft.ui.screens.systems.ShelfPaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Which folders the games come from: adding one, taking one away, and saying what an unknown one is for. */
internal class FoldersPage(private val app: AppContainer) {
    private val session get() = app.session
    private val folders = app.library.folders
    private var state by mutableStateOf(folders.state.value)

    /** How many games of which platforms are in a folder, the platform with the most first. By the folder's address. */
    private var contents by mutableStateOf(emptyMap<String, List<Pair<String, Int>>>())

    init {
        app.main.launch { folders.state.collect { state = it } }
        app.main.launch {
            folders.state.map { it.index }.distinctUntilChanged().map { index ->
                index?.let { all -> folders.state.value.all.associate { folder ->
                    folder.treeUri to all.partOf(folder.treeUri)?.counts.orEmpty().toList().sortedByDescending { it.second }
                } }.orEmpty()
            }.flowOn(Dispatchers.Default).collect { contents = it }
        }
    }

    val count get() = state.all.size
    val games get() = contents.values.sumOf { found -> found.sumOf { it.second } }

    /** For the picture in Settings. */
    fun measures(): List<Measure> {
        val most = contents.values.maxOfOrNull { found -> found.sumOf { it.second } } ?: 0
        return state.all.map { folder ->
            val games = gamesIn(folder)
            val trouble = state.troubles[folder.treeUri]
            Measure(folder.treeUri, nameOf(folder), trouble?.short() ?: counted(R.plurals.systems_games, games), if (most == 0) 0f else games.toFloat() / most, isOut = trouble != null)
        }
    }

    fun open(back: () -> Unit = {}): PadResult {
        lateinit var page: MenuSpec
        page = MenuSpec(
            face = { SheetFace(text(R.string.folders_title), hue = BoxHues.Files, poster = { row -> Poster(row) }, fillsStage = true) }, onClosed = back,
        ) { rows(state) { session.openMenu(page) } }
        session.openMenu(page)
        return PadResult.Opened
    }

    private fun gamesIn(folder: LibraryFolder) = contents[folder.treeUri].orEmpty().sumOf { it.second }
    private fun nameOf(folder: LibraryFolder) = if (folder.name.isBlank()) text(R.string.menu_folder) else text(folder.name)

    private fun rows(now: GameLibraryState, here: () -> Unit): List<RowItem> = buildList {
        now.all.forEach { folder ->
            val trouble = now.troubles[folder.treeUri] ?: (now.last as? ScanEnd.Failed)?.problem?.takeIf { now.all.size == 1 && now.pending == null }
            add(RowItem.Action(
                FOLDER + folder.treeUri, nameOf(folder), trouble?.let { text(it.message()) } ?: text(R.string.folders_one_about),
                if (trouble == null) R.drawable.ic_folder else R.drawable.ic_warning,
                value = trouble?.short() ?: counted(R.plurals.systems_games, gamesIn(folder)), hue = BoxHues.Files, span = BoxSpan.Wide,
            ) { one(folder.treeUri, here) })
        }
        if (now.scan == null && now.pending != null) {
            add(RowItem.Action(
                "pending", text(R.string.folders_new), text(R.string.folders_new_about), R.drawable.ic_folder, value = text(R.string.folders_unread),
                hue = BoxHues.Files, span = BoxSpan.Wide,
            ) { pending(here) })
        }
        add(RowItem.Action("add", text(R.string.folders_add), text(R.string.folders_add_about), R.drawable.ic_plus, hue = BoxHues.Play, span = BoxSpan.Wide) { pick() })
        // One box for both, so the outline stays where it is when a scan starts or ends.
        val scan = now.scan
        if (scan != null || now.all.isNotEmpty()) {
            add(RowItem.Action(
                "again", text(if (scan == null) R.string.setup_again else R.string.folders_reading),
                text(if (scan == null) R.string.menu_scan_about else R.string.folders_stop_about), R.drawable.ic_reset,
                value = scan?.let { counted(R.plurals.systems_games, it.games) }, hue = BoxHues.Play, span = BoxSpan.Wide,
            ) {
                if (state.scan == null) folders.refresh() else folders.cancel()
                PadResult.Selected
            })
        }
        val others = othersOf(now)
        if (others.isNotEmpty()) {
            add(RowItem.Action(
                "others", text(R.string.folders_others), text(R.string.folders_others_about), R.drawable.ic_question,
                value = counted(R.plurals.folders, others.size), hue = BoxHues.Look, span = BoxSpan.Wide,
            ) { others(here) })
        }
    }

    /** Android's own page for folders. Loft gets to read what is picked there and nothing else. */
    private fun pick(): PadResult =
        if ((app.host as? LoftActivity)?.chooseRomFolder(adds = true) == true) PadResult.Opened else PadResult.Failed

    private fun one(treeUri: String, back: () -> Unit): PadResult {
        fun folder() = state.all.firstOrNull { it.treeUri == treeUri }
        lateinit var page: MenuSpec
        page = MenuSpec({
            SheetFace(folder()?.let(::nameOf) ?: text(R.string.menu_folder), text(R.string.menu_folder), BoxHues.Files, poster = { Poster(FOLDER + treeUri) }, fillsStage = true)
        }, onClosed = back) {
            buildList {
                if (state.troubles[treeUri] == LibraryProblem.AccessLost) {
                    add(RowItem.Action("access", text(R.string.folders_access), text(R.string.folders_access_about), R.drawable.ic_shield, hue = BoxHues.Play, span = BoxSpan.Wide) { pick() })
                }
                if (state.all.size > 1) {
                    add(RowItem.Action("remove", text(R.string.folders_remove), text(R.string.folders_remove_about), R.drawable.ic_trash, isDanger = true, span = BoxSpan.Wide) {
                        askRemove(treeUri, { session.openMenu(page) }, back)
                    })
                } else {
                    add(RowItem.Action("other", text(R.string.setup_folder_other), text(R.string.setup_folder_other_about), R.drawable.ic_folder, hue = BoxHues.Files, span = BoxSpan.Wide) {
                        session.dismissPages()
                        app.library.setup.open(false)
                        PadResult.Opened
                    })
                    add(RowItem.Action("add", text(R.string.folders_add), text(R.string.folders_add_about), R.drawable.ic_plus, hue = BoxHues.Play, span = BoxSpan.Wide) { pick() })
                }
            }
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    private fun askRemove(treeUri: String, back: () -> Unit, gone: () -> Unit): PadResult {
        session.openMenu(MenuSpec({
            SheetFace(text(R.string.folders_remove_ask), hue = BoxHues.Files, poster = { Poster(FOLDER + treeUri) }, fillsStage = true)
        }, onClosed = back) {
            listOf(
                RowItem.Action("keep", text(R.string.folders_keep), text(R.string.folders_keep_about), R.drawable.ic_check, hue = BoxHues.Files, span = BoxSpan.Wide) {
                    session.closeMenu()
                    PadResult.WentBack
                },
                RowItem.Action("remove", text(R.string.folders_remove), text(R.string.folders_remove_about), R.drawable.ic_trash, isDanger = true, span = BoxSpan.Wide) {
                    folders.remove(treeUri)
                    gone()
                    PadResult.ToggledOff
                },
            )
        })
        return PadResult.Opened
    }

    private fun pending(back: () -> Unit): PadResult {
        session.openMenu(MenuSpec({ SheetFace(text(R.string.folders_new), text(R.string.menu_folder), BoxHues.Files, poster = { Poster("pending") }, fillsStage = true) }, onClosed = back) {
            listOf(
                RowItem.Action("retry", text(R.string.folders_retry), text(R.string.folders_retry_about), R.drawable.ic_reset, hue = BoxHues.Play, span = BoxSpan.Wide) {
                    folders.refresh()
                    back()
                    PadResult.Selected
                },
                RowItem.Action("drop", text(R.string.folders_drop), text(R.string.folders_drop_about), R.drawable.ic_trash, isDanger = true, span = BoxSpan.Wide) {
                    folders.keepCurrentFolder()
                    back()
                    PadResult.ToggledOff
                },
            )
        })
        return PadResult.Opened
    }

    // Folders without a platform

    /** The ones that have a platform by now come first, so a wrong pick is easy to find again. */
    private fun othersOf(now: GameLibraryState): List<OtherFolder> {
        val named = now.rules.map { OtherFolder(it.documentId, it.name, it.treeUri) }
        val ids = named.mapTo(mutableSetOf()) { it.documentId }
        return named + now.index?.others.orEmpty().filter { it.documentId !in ids }
    }

    private fun platformOf(folder: OtherFolder) =
        state.rules.firstOrNull { it.documentId == folder.documentId }?.let { rule -> app.library.systems.firstOrNull { it.id == rule.systemId } }

    private fun others(back: () -> Unit): PadResult {
        lateinit var page: MenuSpec
        page = MenuSpec({
            SheetFace(text(R.string.folders_others), hue = BoxHues.Look, poster = { row -> OtherPoster(row) }, fillsStage = true)
        }, onClosed = back) {
            val list = othersOf(state)
            if (list.isEmpty()) {
                listOf(RowItem.Action("none", text(R.string.folders_none), text(R.string.folders_none_about), R.drawable.ic_check, hue = BoxHues.Look, isFeature = true) {
                    session.closeMenu()
                    PadResult.WentBack
                })
            } else list.map { folder ->
                val system = platformOf(folder)
                RowItem.Action(
                    folder.documentId, text(folder.name), text(R.string.folders_other_about), R.drawable.ic_folder,
                    value = system?.let { text(it.shortName) } ?: text(R.string.folders_no_platform), hue = BoxHues.Look, span = BoxSpan.Wide,
                    mark = system?.let { { size -> PlatformMark(app.library.lookOf(it.id), size) } },
                ) { platform(folder) { session.openMenu(page) } }
            }
        }
        session.openMenu(page)
        return PadResult.Opened
    }

    private fun platform(folder: OtherFolder, back: () -> Unit): PadResult {
        fun take(systemId: String?): PadResult {
            folders.name(folder, systemId)
            back()
            return if (systemId == null) PadResult.ToggledOff else PadResult.ToggledOn
        }
        val chosen = platformOf(folder)
        val page = MenuSpec({
            SheetFace(text(folder.name), text(R.string.folders_pick), BoxHues.Look, poster = { row ->
                val system = app.library.systems.firstOrNull { it.id == row }
                if (system == null) OtherPoster(folder.documentId)
                else {
                    ShelfPaper(system.id)
                    PosterWords(system.name, text(R.string.folders_for, folder.name).get())
                }
            }, fillsStage = true)
        }, onClosed = back) {
            buildList {
                if (chosen != null) add(RowItem.Action("none", text(R.string.folders_clear), text(R.string.folders_clear_about), R.drawable.ic_eye_off, hue = BoxHues.Quiet) { take(null) })
                app.library.systems.filter { it.extensions.isNotEmpty() }.forEach { system ->
                    add(RowItem.Action(
                        system.id, text(system.shortName), text(R.string.folders_pick_about), isChosen = system == chosen, hue = app.library.lookOf(system.id).hue,
                        mark = { size -> PlatformMark(app.library.lookOf(system.id), size) },
                    ) { take(system.id) })
                }
            }
        }
        chosen?.let { page.list.focusOn(it.id) }
        session.openMenu(page)
        return PadResult.Opened
    }

    // The stage

    @Composable
    private fun Poster(row: String?) = TakeTurns(row?.takeIf { it.startsWith(FOLDER) || it == "pending" } ?: ALL, Modifier.fillMaxSize(), Alignment.Center) { shown ->
        val folder = state.all.firstOrNull { FOLDER + it.treeUri == shown }
        val found = if (folder != null) contents[folder.treeUri].orEmpty() else contents.values.flatten()
        val only = found.map { it.first }.distinct().singleOrNull()
        when {
            only != null -> ShelfPaper(only)
            found.isEmpty() -> ConsoleScene(BoxHues.Files, null, R.drawable.ic_folder)
            else -> ConsoleGroup(BoxHues.Files, found.mapNotNull { consoleOf(it.first) }.distinct())
        }
        val trouble = folder?.let { state.troubles[it.treeUri] }
        PosterWords(
            when {
                folder != null -> nameOf(folder)
                shown == "pending" -> text(R.string.folders_new)
                else -> text(R.string.folders_title)
            }.get(),
            when {
                shown == "pending" -> text(R.string.folders_unread)
                trouble != null -> text(trouble.message())
                else -> text(
                    R.string.home_two_facts, counted(R.plurals.systems_games, found.sumOf { it.second }).get(),
                    counted(R.plurals.menu_platforms, found.map { it.first }.distinct().size).get(),
                )
            }.get(),
        )
    }

    @Composable
    private fun OtherPoster(row: String?) = TakeTurns(row, Modifier.fillMaxSize(), Alignment.Center) { shown ->
        val folder = othersOf(state).firstOrNull { it.documentId == shown }
        val system = folder?.let(::platformOf)
        if (system != null) {
            ShelfPaper(system.id)
            PosterWords(folder.name, system.name)
        } else {
            Scene(BoxHues.Look)
            IconPoster(
                R.drawable.ic_folder, folder?.name ?: text(R.string.folders_none).get(),
                text(if (folder == null) R.string.folders_none_about else R.string.folders_no_platform_about).get(), BoxHues.Look,
            )
        }
    }

    private fun LibraryProblem.short(): UiText = text(if (this == LibraryProblem.AccessLost) R.string.folders_locked else R.string.folders_away)

    private companion object {
        const val FOLDER = "folder "
        const val ALL = "all"
    }
}
