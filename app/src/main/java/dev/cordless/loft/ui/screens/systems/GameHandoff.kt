package dev.cordless.loft.ui.screens.systems

import android.os.SystemClock
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.AppTarget
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppLauncher
import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.launch.resolveLaunchDisplayId
import dev.cordless.loft.core.launch.shouldKeepSecondScreen
import dev.cordless.loft.core.play.PlayResult
import dev.cordless.loft.core.play.toGame
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.emulators.LaunchDiagnosis
import dev.cordless.loft.data.emulators.LaunchProblem
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.library.isInstalledAppId
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchChooser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The same launch, screen selection and recovery path for a pin, a search result or a game cover. */
internal class GameHandoff(
    private val app: AppContainer,
    private val state: LibraryState,
    private val choose: (SystemDef, String, () -> Unit) -> Unit,
) {
    private val library = app.library
    private val launcher = AppLauncher(app)
    private var inFlight = false

    fun play(gameId: String, override: LaunchPreference? = null): PadResult {
        if (inFlight) return PadResult.Quiet
        val index = library.index.value
        val game = index?.game(index.currentId(gameId))
        val system = library.systems.firstOrNull { it.id == game?.systemId }
        if (game == null || system == null) {
            if (!isInstalledAppId(gameId)) missing()
            else if (library.appsReady) appFailure(null, null, R.string.launch_app_gone)
            else return PadResult.Quiet
            return PadResult.Failed
        }
        // What the player chose for an app goes for it here as well.
        val own = library.appOf(game.id)?.let { library.appChoices.value["${it.packageName}/${it.activity}"].screen }
        val saved = when (override ?: own) {
            LaunchPreference.Ask -> PlatformScreen.Ask
            LaunchPreference.Top -> PlatformScreen.Top
            LaunchPreference.Bottom -> PlatformScreen.Bottom
            null -> state.prefs.screenOf(system.id, game.id)
        }
        return when (val target = decidePlatformLaunch(app.roles.isDual, app.settings.value.launchScreen, saved, system.playOn)) {
            is LaunchDecision.Direct -> handoff(game, system, target.screen)
            LaunchDecision.SystemDefault -> handoff(game, system, null)
            is LaunchDecision.Ask -> {
                val hue = state.hueOf(system.id)
                val face = SheetFace(
                    title = text(game.title), kicker = text(R.string.launch_ask_kicker), hue = hue,
                    art = { size -> LibraryPicture(game.id, listOf(MediaKind.Icon, MediaKind.Cover), Modifier.size(size)) {
                        GameThumb(hue, system.coverAspect, size)
                    } },
                    poster = { GameScene(game.id, game.title, system.name) }, fillsStage = true,
                )
                app.session.openMenu(LaunchChooser.menu(
                    face, target.defaultScreen, app.session::closeMenu, { handoff(game, system, it) },
                    scene = { BoxArt(game.id, system.mark.icon, listOf(MediaKind.Hero, MediaKind.Cover, MediaKind.Icon)) },
                ))
                PadResult.Opened
            }
        }
    }

    private fun handoff(game: LibraryGame, system: SystemDef, screen: LaunchScreen?, incomplete: Boolean = false): PadResult {
        if (inFlight) return PadResult.Quiet
        if (library.isApp(game.id)) return openApp(game, screen)
        val index = library.index.value
        val file = index?.launchReference(game.id) ?: run { missing(); return PadResult.Failed }
        val catalog = library.emulators ?: run { failure(game, system, screen, LaunchDiagnosis(LaunchProblem.NotInstalled, emptyList())); return PadResult.Failed }
        val roles = app.roles
        // An emulator for two screens decides itself what goes where, and begins on the upper one. Left to Android, it
        // would open on the screen with the cards, because that is where the press came from.
        val display = resolveLaunchDisplayId(roles, screen ?: LaunchScreen.Top.takeIf { roles.isDual }, app.settings.value.screensSwapped)
        val page = app.session.place
        fun mayLaunch() = app.session.place == page && !app.session.menuOpen && app.roles == roles &&
            library.index.value === index && app.host?.hasWindowFocus() == true
        inFlight = true
        app.main.launch {
            var tracking = false
            var started = false
            try {
                val result = library.player.play(file.toGame(game.id, system.id), catalog, system.emulators, display, incomplete) {
                    app.focus.buttonsReleased()
                    if (!mayLaunch()) return@play false
                    app.lastAppLaunchAt = SystemClock.uptimeMillis()
                    app.keepSecondScreen = shouldKeepSecondScreen(display, app.mainDisplayId)
                    library.plays.launched(game.id, system.id)
                    tracking = true
                    true
                }
                when (result) {
                    is PlayResult.Started -> {
                        started = true
                        app.session.finish(PadResult.Launched)
                    }
                    is PlayResult.AskFirst -> if (mayLaunch()) choose(system, game.id) { }
                    is PlayResult.Failed -> if (mayLaunch()) failure(game, system, screen, result.diagnosis)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (mayLaunch()) failure(game, system, screen, LaunchDiagnosis(LaunchProblem.Refused, emptyList()))
            } finally {
                if (tracking && !started) {
                    library.plays.launchFailed()
                    app.keepSecondScreen = false
                }
                inFlight = false
            }
        }
        return PadResult.Quiet
    }

    /** An app needs no emulator, but it counts as a game that is being played. */
    private fun openApp(game: LibraryGame, screen: LaunchScreen?): PadResult {
        val roles = app.roles
        val page = app.session.place
        inFlight = true
        app.main.launch {
            var tracking = false
            var started = false
            try {
                val target = library.appTarget(game)
                app.focus.buttonsReleased()
                if (app.session.place != page || app.session.menuOpen || app.roles != roles || app.host?.hasWindowFocus() != true) return@launch
                when (target) {
                    AppTarget.NotInstalled -> appFailure(game, screen, R.string.launch_app_gone)
                    AppTarget.Unreadable -> appFailure(game, screen, R.string.launch_app_unreadable)
                    is AppTarget.Ready -> {
                        library.plays.launched(game.id, game.systemId)
                        tracking = true
                        when (launcher.launch(target.ref, screen)) {
                            LaunchOutcome.Started -> {
                                started = true
                                app.session.finish(PadResult.Launched)
                            }
                            LaunchOutcome.Missing -> {
                                app.installedApps.refresh()
                                appFailure(game, screen, R.string.launch_app_gone)
                            }
                            LaunchOutcome.Refused -> appFailure(game, screen, R.string.launch_app_refused)
                        }
                    }
                }
            } finally {
                if (tracking && !started) library.plays.launchFailed()
                inFlight = false
            }
        }
        return PadResult.Quiet
    }

    /** [game] is null when the app was removed and only a pin is left of it. */
    private fun appFailure(game: LibraryGame?, screen: LaunchScreen?, label: Int) {
        app.session.openMenu(MenuSpec({ SheetFace(text(label), game?.let { text(it.title) }) }) {
            buildList {
                if (game != null && label == R.string.launch_app_refused && screen != null && app.roles.isDual) {
                    add(RowItem.Action("default", text(R.string.launch_app_other_screen), icon = R.drawable.ic_monitor) {
                        app.session.dismissPages()
                        openApp(game, null)
                    })
                }
                add(backRow())
            }
        })
    }

    private fun missing() {
        app.session.openMenu(MenuSpec(text(R.string.library_not_here)) { listOf(folderRow(), backRow()) })
    }

    private fun folderRow() = RowItem.Action("folder", text(R.string.setup_folder), text(R.string.library_check_folder), R.drawable.ic_folder) {
        app.session.dismissPages()
        library.setup.open(false)
        PadResult.Opened
    }

    private fun backRow() = RowItem.Action("return", text(R.string.hint_back), icon = R.drawable.ic_caret_left) {
        app.session.closeMenu()
        PadResult.WentBack
    }

    private fun failure(game: LibraryGame, system: SystemDef, screen: LaunchScreen?, diagnosis: LaunchDiagnosis) {
        val problem = diagnosis.problem
        val label = when (problem) {
            LaunchProblem.NotInstalled -> R.string.library_no_emulator
            LaunchProblem.ActivityMissing -> R.string.library_no_activity
            LaunchProblem.FileTypeUnsupported -> R.string.library_file_type
            LaunchProblem.NeedsFilePath -> R.string.library_file_path
            LaunchProblem.NoGameId -> R.string.launch_no_id
            LaunchProblem.NoAccess -> R.string.library_access
            LaunchProblem.FileMissing -> R.string.library_not_here
            LaunchProblem.IncompleteSet -> R.string.library_incomplete
            LaunchProblem.Refused -> R.string.library_refused
            LaunchProblem.ClosedAtOnce -> R.string.library_quick_exit
        }
        val title = diagnosis.emulatorName?.takeIf { problem == LaunchProblem.NotInstalled }?.let { text(R.string.launch_named_missing, it) } ?: text(label)
        app.session.openMenu(MenuSpec({ SheetFace(title, text(game.title)) }) {
            buildList {
                if (problem == LaunchProblem.NoAccess || problem == LaunchProblem.FileMissing) add(folderRow())
                if (problem == LaunchProblem.NoGameId) add(RowItem.Header("why", text(R.string.launch_no_id_help)))
                add(RowItem.Action("choose", text(R.string.library_choose_emulator), text(system.name), R.drawable.ic_controller, goesDeeper = true) {
                    choose(system, game.id) { failure(game, system, screen, diagnosis) }
                    PadResult.Opened
                })
                if (problem == LaunchProblem.IncompleteSet) {
                    add(RowItem.Action("try", text(R.string.library_anyway), text(R.string.library_parts_help), R.drawable.ic_warning) {
                        app.session.dismissPages()
                        handoff(game, system, screen, incomplete = true)
                    })
                }
                if (problem == LaunchProblem.Refused && screen != null && app.roles.isDual) {
                    add(RowItem.Action("default", text(R.string.library_emulator_screen), icon = R.drawable.ic_monitor) {
                        app.session.dismissPages()
                        handoff(game, system, null)
                    })
                }
                add(backRow())
            }
        })
    }
}
