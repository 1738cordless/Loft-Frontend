package dev.cordless.loft.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import dev.cordless.loft.AppContainer
import dev.cordless.loft.BuildConfig
import dev.cordless.loft.R
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.assignRoles
import dev.cordless.loft.core.feedback.HapticCue
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.HomeScreenChoice
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.data.scrape.KeyState
import dev.cordless.loft.data.scrape.SteamGridDb
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The panels of this device and what each one shows now. [bottom] is null when there is only one. */
data class Panels(val top: PanelShape, val bottom: PanelShape?, val usesBoth: Boolean, val stageOnTop: Boolean)

/** Width over height, and how wide the glass is in inches (0 when Android does not know). */
data class PanelShape(val aspect: Float, val inchesWide: Float)

/** What is known about the library, in a word or two. */
data class LibraryFacts(val folders: UiText? = null, val pictures: UiText? = null)

/** Fixed destinations only. Neither a key nor library data belongs in a browser intent. */
enum class ArtLink(val url: String) {
    SteamGridDbKey(SteamGridDb.KEY_PAGE),
    IiDb("https://iidb.iisu.network"),
    IiDbKey("https://accounts.iisu.network"),
    IiDbLicense("https://creativecommons.org/licenses/by-sa/4.0/"),
}

/** What the settings rows can read and do. Kept apart from Android so the rows can be tested. */
interface SettingsHost {
    /** Snapshot state, so rows redraw when a value changes. */
    val saved: LoftSettings
    fun keyState(provider: KeyProvider): KeyState
    fun saveKey(provider: KeyProvider, input: String)
    fun checkKey(provider: KeyProvider)
    fun removeKey(provider: KeyProvider)
    fun openArtLink(link: ArtLink): PadResult
    val version: String
    val lastChecked: UiText
    val newVersion: String?
    val updateReady: Boolean get() = newVersion != null
    val showsDebug: Boolean
    val canVibrate: Boolean
    val panels: Panels
    val secondScreenRefused: Boolean
    val library: LibraryFacts get() = LibraryFacts()
    fun openFolders(): PadResult = PadResult.Edge
    fun openPictures(): PadResult = PadResult.Edge
    fun openHidden(): PadResult = PadResult.Edge
    fun scanAgain(): PadResult = PadResult.Edge

    /** Whether Android may offer Loft for the Home button. Only the player turns this on, and Android then asks them. */
    val offersHome: Boolean get() = false
    fun offerHome(on: Boolean): PadResult = PadResult.Edge

    /** Whether Home is one grid or a set of shelves. Null while it is not known. */
    val homeIsGrid: Boolean? get() = null
    fun switchHome() = Unit

    fun change(edit: (LoftSettings) -> LoftSettings)
    fun allowSecondScreen()
    fun swapScreens(): PadResult
    fun go(place: Place)

    /** Opens the theme in use where it can be changed. Back leads here again. */
    fun customizeTheme()
    fun openMenu(menu: MenuSpec)
    fun closeMenu()

    /** Two move ticks, spaced like a slow walk through a list. [onTick] runs with each. */
    fun playTicks(onTick: () -> Unit)
}

class AppSettingsHost(private val app: AppContainer) : SettingsHost {
    override var saved by mutableStateOf(app.settings.state.value)
        private set

    private var steamState by mutableStateOf(app.artAccount.state.value)
    private var iiDbState by mutableStateOf(app.iiDbAccount.state.value)

    override fun keyState(provider: KeyProvider) = when (provider) {
        KeyProvider.SteamGridDb -> steamState
        KeyProvider.IiDb -> iiDbState
    }

    private fun account(provider: KeyProvider) = when (provider) {
        KeyProvider.SteamGridDb -> app.artAccount
        KeyProvider.IiDb -> app.iiDbAccount
    }

    override fun saveKey(provider: KeyProvider, input: String) = account(provider).save(input)
    override fun checkKey(provider: KeyProvider) = account(provider).check()
    override fun removeKey(provider: KeyProvider) = account(provider).remove()

    override fun openArtLink(link: ArtLink): PadResult {
        val host = app.host ?: return PadResult.Failed
        return try {
            host.startActivity(Intent(Intent.ACTION_VIEW, link.url.toUri()))
            PadResult.Launched
        } catch (_: ActivityNotFoundException) {
            PadResult.Failed
        } catch (_: SecurityException) {
            PadResult.Failed
        }
    }

    private val homeScreen = HomeScreenChoice(app.context)
    override var offersHome by mutableStateOf(homeScreen.isOffered)
        private set

    override fun offerHome(on: Boolean): PadResult {
        if (!homeScreen.offer(on)) return PadResult.Failed
        offersHome = homeScreen.isOffered
        return if (on) PadResult.ToggledOn else PadResult.ToggledOff
    }

    private var ticks: Job? = null

    init {
        app.main.launch { app.settings.state.collect { saved = it } }
        app.main.launch { app.artAccount.state.collect { steamState = it } }
        app.main.launch { app.iiDbAccount.state.collect { iiDbState = it } }
    }

    override val version: String = BuildConfig.VERSION_NAME
    override val showsDebug = BuildConfig.DEV_TOOLS
    override val canVibrate get() = app.feedback.haptics.isSupported
    override val newVersion get() = app.updater.newVersion
    override val secondScreenRefused get() = app.secondScreenRefused

    override val library: LibraryFacts
        get() = LibraryFacts(
            folders = counted(R.plurals.folders, app.extras.folders.count),
            pictures = app.extras.pictures.run { if (use.total.files == 0) text(R.string.menu_hidden_zero) else sizeOf(use.total.bytes) },
        )
    override fun openFolders() = app.extras.folders.open()
    override fun openPictures() = app.extras.pictures.open()
    override fun openHidden(): PadResult {
        app.extras.hidden.open(null) { }
        return PadResult.Opened
    }
    override fun scanAgain(): PadResult {
        app.library.setup.open(false)
        app.library.setup.rescan()
        return PadResult.Opened
    }
    override val homeIsGrid get() = app.extras.homeIsGrid()
    override fun switchHome() = app.extras.switchHome()
    internal val folderLines get() = app.extras.folders.measures()
    internal val pictureLines get() = app.extras.pictures.measures()

    override val lastChecked: UiText
        get() {
            val at = saved.lastUpdateCheck
            if (at <= 0) return text(R.string.settings_never_checked)
            val now = System.currentTimeMillis()
            if (now - at < DateUtils.MINUTE_IN_MILLIS) return text(R.string.settings_last_checked_now)
            val ago = DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS)
            return text(R.string.settings_last_checked, ago.toString())
        }

    override val panels: Panels
        get() {
            val all = app.screens.all
            // Include external displays when discovering panel hardware so users are never locked
            // out of choosing "Always" if a handheld add-on reports a monitor-like EDID.
            val guess = assignRoles(all, app.mainDisplayId, allowSecond = true, swapped = false, includeExternal = true)
            return Panels(
                top = shapeOf(all.firstOrNull { it.id == guess.stageId }),
                bottom = guess.handsId?.let { id -> shapeOf(all.firstOrNull { it.id == id }) },
                usesBoth = app.roles.isDual,
                stageOnTop = !app.roles.isDual || app.roles.stageId == guess.stageId,
            )
        }

    override fun change(edit: (LoftSettings) -> LoftSettings) {
        app.settings.update(edit)
        saved = app.settings.state.value
    }

    override fun allowSecondScreen() {
        app.secondScreenRefused = false
    }

    override fun swapScreens() = app.session.swap()
    override fun go(place: Place) = app.session.go(place)
    override fun customizeTheme() = app.session.customizeTheme()
    override fun openMenu(menu: MenuSpec) = app.session.openMenu(menu)
    override fun closeMenu() = app.session.closeMenu()

    override fun playTicks(onTick: () -> Unit) {
        ticks?.cancel()
        ticks = app.main.launch {
            repeat(2) {
                delay(Motion.BASE.toLong())
                app.feedback.haptics.play(HapticCue.Move)
                onTick()
            }
        }
    }

    private fun shapeOf(screen: ScreenInfo?): PanelShape {
        if (screen == null || screen.heightPx == 0) return PanelShape(WIDE_ASPECT, 0f)
        return PanelShape(
            aspect = screen.widthPx.toFloat() / screen.heightPx,
            inchesWide = if (screen.xDpi > 0) screen.widthPx / screen.xDpi else 0f,
        )
    }

    private companion object {
        const val WIDE_ASPECT = 16f / 9
    }
}
