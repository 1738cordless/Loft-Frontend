package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.RunProgress
import dev.cordless.loft.data.scrape.RunScope
import dev.cordless.loft.data.scrape.RunState
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** Control the one foreground artwork job; closing a progress page never starts a second one. */
internal class ArtworkQueue(private val app: AppContainer) {
    private val session get() = app.session
    private val art get() = app.library.artwork
    private var progress by mutableStateOf(RunProgress())
    private var busy by mutableStateOf(false)
    private var failed by mutableStateOf(false)
    var canScrape by mutableStateOf(app.canScrape)
        private set
    private var available by mutableStateOf(false)
    private var sharpening by mutableStateOf<Pair<Int, Int>?>(null)
    private val underway get() = progress.state == RunState.Running || progress.state == RunState.WaitingForNetwork ||
        progress.state == RunState.WaitingForWifi

    init {
        app.main.launch {
            merge(app.artAccount.state, app.iiDbAccount.state).collect { canScrape = app.canScrape }
        }
        app.main.launch { art.sharpening.collect { sharpening = it } }
        app.main.launch {
            art.volume.collectLatest { store ->
                available = store != null
                progress = store?.runner?.progress?.value ?: RunProgress()
                store?.runner?.progress?.collect { progress = it }
            }
        }
    }

    fun accountRow() = RowItem.Action(
        "account", text(R.string.find_account), text(if (canScrape) R.string.find_account_help else R.string.find_key),
        R.drawable.ic_shield, hue = BoxHues.Art, span = BoxSpan.Wide,
    ) { session.openArtSettings(); PadResult.Opened }

    fun game(target: ArtworkTarget, back: () -> Unit) {
        configure(RunScope.Game(requireNotNull(target.gameId)), target.title, ArtworkChoice(), back) { }
    }

    fun system(id: String, name: String, choice: ArtworkChoice, back: () -> Unit, save: (ArtworkChoice) -> Unit) {
        configure(RunScope.System(id), name, choice, back, save)
    }

    fun library(back: () -> Unit) = configure(RunScope.Everything, app.context.getString(R.string.find_all), ArtworkChoice(), back) { }

    private fun configure(scope: RunScope, name: String, initial: ArtworkChoice, back: () -> Unit, save: (ArtworkChoice) -> Unit) {
        var choice by mutableStateOf(initial)
        fun edit(next: ArtworkChoice) { choice = next; save(next) }
        lateinit var page: MenuSpec
        fun reopen() = session.openMenu(page)
        page = MenuSpec({ SheetFace(text(R.string.menu_get_art), text(name), BoxHues.Art) }, onClosed = back) {
            buildList {
                if (progress.state != RunState.Idle) add(RowItem.Action(
                    "progress", text(R.string.find_progress), icon = R.drawable.ic_download,
                    value = text(R.string.find_count, progress.done, progress.total), hue = BoxHues.Screen, span = BoxSpan.Wide,
                ) { status(::reopen); PadResult.Opened })
                val soft = if (canScrape && available) sharpening?.let { it.second - it.first } ?: art.toSharpen().size else 0
                if (soft > 0) add(RowItem.Action(
                    "sharpen", text(R.string.find_sharpen), text(R.string.find_sharpen_about), R.drawable.ic_image,
                    value = text(R.string.find_sharpen_left, soft), hue = BoxHues.Play, span = BoxSpan.Wide, enabled = sharpening == null,
                ) { art.sharpen(); PadResult.Selected })
                for (kind in listOf(ArtKind.Cover, ArtKind.Icon, ArtKind.Logo, ArtKind.Background)) {
                    add(RowItem.Toggle(kind.name, text(kind.label), text(kind.about), kind.icon, isOn = kind in choice.kinds) { on ->
                        edit(choice.copy(kinds = if (on) choice.kinds + kind else choice.kinds - kind))
                    })
                }
                add(RowItem.Choice(
                    "scope", text(R.string.find_replace), text(R.string.find_protection), R.drawable.ic_list,
                    options = listOf(text(R.string.systems_art_missing), text(R.string.systems_art_all)),
                    selected = if (choice.missingOnly) 0 else 1, span = BoxSpan.Wide,
                ) { edit(choice.copy(missingOnly = it == 0)) })
                when {
                    !canScrape -> add(accountRow())
                    !available -> add(RowItem.Action("storage", text(R.string.setup_storage), text(R.string.find_full), R.drawable.ic_folder, span = BoxSpan.Wide) {
                        session.dismissPages(); app.library.setup.open(true); PadResult.Opened
                    })
                    else -> add(RowItem.Action(
                        "begin", text(R.string.find_start), text(R.string.find_bulk_help), R.drawable.ic_download,
                        enabled = !underway && !busy && choice.media().isNotEmpty(), isFeature = true, hue = BoxHues.Play,
                    ) {
                        fun start() {
                            val current = choice
                            command { art.start(scope, current.media(), current.missingOnly) }
                            status(::reopen)
                        }
                        if (progress.state == RunState.Paused || progress.state == RunState.Stopped) {
                            confirm(R.string.find_new_run, R.string.menu_replace, ::reopen, ::start)
                        } else start()
                        PadResult.Opened
                    })
                }
            }
        }
        reopen()
    }

    private fun command(job: suspend () -> Boolean) {
        if (busy) return
        busy = true
        failed = false
        app.main.launch {
            try { failed = !job() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }

    private fun confirm(title: Int, action: Int, back: () -> Unit, yes: () -> Unit) {
        session.openMenu(MenuSpec(text(title), onClosed = back) {
            listOf(
                RowItem.Action("back", text(R.string.menu_keep), icon = R.drawable.ic_check, hue = BoxHues.Play) { session.closeMenu(); PadResult.WentBack },
                RowItem.Action("yes", text(action), text(R.string.find_kept), R.drawable.ic_warning, isDanger = true) {
                    yes(); PadResult.Selected
                },
            )
        })
    }

    fun status(back: () -> Unit = {}) {
        lateinit var page: MenuSpec
        fun reopen() = session.openMenu(page)
        page = MenuSpec({
            val label = when {
                failed -> R.string.find_failed
                busy -> R.string.find_saving
                else -> when (progress.state) {
                    RunState.Idle -> R.string.find_idle
                    RunState.Finished -> if (progress.total > 0) R.string.find_finished else R.string.find_nothing
                    RunState.Paused -> R.string.find_paused
                    RunState.WaitingForNetwork, RunState.WaitingForWifi -> R.string.find_offline
                    RunState.Stopped -> progress.problem?.messageId ?: R.string.find_failed
                    RunState.Running -> R.string.find_running
                }
            }
            SheetFace(text(label), text(R.string.find_count, progress.done, progress.total), BoxHues.Art)
        }, onClosed = back) {
            buildList {
                add(RowItem.Header("counts", text(R.string.find_summary, progress.stored, progress.needsReview, progress.failed)))
                if (progress.detailsUpdated > 0) add(RowItem.Header("details", text(R.string.find_details_updated, progress.detailsUpdated)))
                val pending = progress.state == RunState.Paused || progress.state == RunState.Stopped
                if (underway || pending) {
                    if (pending && !canScrape) add(accountRow())
                    else add(RowItem.Action("pause", text(if (underway) R.string.find_pause else R.string.find_resume),
                        icon = if (underway) R.drawable.ic_clock else R.drawable.ic_play, enabled = !busy) {
                        val pause = underway
                        command { if (pause) art.pause() else art.resume(); true }
                        PadResult.Selected
                    })
                    add(RowItem.Action("cancel", text(R.string.find_stop), text(R.string.find_kept), R.drawable.ic_close, enabled = !busy) {
                        confirm(R.string.menu_stop_ask, R.string.find_stop, ::reopen) { command { art.cancel(); true }; reopen() }
                        PadResult.Opened
                    })
                }
                add(RowItem.Action("back", text(R.string.hint_back), text(R.string.find_kept), R.drawable.ic_caret_left, hue = BoxHues.Quiet) { session.closeMenu(); PadResult.WentBack })
            }
        }
        reopen()
    }
}
