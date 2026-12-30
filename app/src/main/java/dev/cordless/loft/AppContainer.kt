package dev.cordless.loft

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.display.Screens
import dev.cordless.loft.core.display.assignRoles
import dev.cordless.loft.core.feedback.Feedback
import dev.cordless.loft.core.feedback.Haptics
import dev.cordless.loft.core.feedback.SoundPlayer
import dev.cordless.loft.core.input.FocusController
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.SecondScreen
import dev.cordless.loft.core.update.Updater
import dev.cordless.loft.data.scrape.ArtAccount
import dev.cordless.loft.ui.shell.LoftSession
import dev.cordless.loft.ui.shell.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/** Everything that lives as long as the process does. Built once, on the main thread. */
class AppContainer(val context: Context) {
    val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settings = JsonStore(context.filesDir.resolve("settings.json"), LoftSettings.serializer(), LoftSettings(), io)
    val screens = Screens(context) {
        if (secondScreenRefused) {
            secondScreenRefused = false
            DebugLog.add("Screens", "display topology changed; cleared refused flag")
        }
    }
    val status = DeviceStatus(context)
    val feedback = Feedback(
        SoundPlayer(context, io) { settings.state.value },
        Haptics(context) { settings.state.value },
    )
    val updater = Updater(context, main, io, settings)
    internal val library by lazy { LibraryHub(this) }
    val installedApps by lazy { InstalledApps(context, main) }
    val artAccount by lazy { ArtAccount.on(context, main) }

    /** False for the few milliseconds it takes to read the saved settings. */
    var isReady by mutableStateOf(false)
        private set

    /** The display Loft was opened on. */
    var mainDisplayId by mutableStateOf(0)

    /** Set when Android refuses to put Loft on the second display, so one screen shows everything. */
    var secondScreenRefused by mutableStateOf(false)

    /**
     * Set just before Loft opens another app, so the other screen stays while it runs. It expires by
     * itself: an app opened on the other display never covers the main one, and nothing would clear it.
     */
    var keepSecondScreen: Boolean
        get() = SystemClock.uptimeMillis() < keepUntil
        set(value) { keepUntil = if (value) SystemClock.uptimeMillis() + KEEP_FOR else 0L }
    private var keepUntil = 0L

    /** Uptime timestamp of the last app/game launch from Loft, on either screen. */
    var lastAppLaunchAt: Long = 0L

    var roles by mutableStateOf(ScreenRoles(0, null))
        private set

    private var hostRef = WeakReference<Activity>(null)

    /** The Loft activity in front, for opening system screens and other apps. */
    var host: Activity?
        get() = hostRef.get()
        set(value) { hostRef = WeakReference(value) }

    val session: LoftSession by lazy { LoftSession(this) }
    val focus: FocusController by lazy {
        FocusController(
            main,
            mayGoFast = { session.screen.mayGoFast && !session.menuOpen },
            holdTarget = { if (session.menuOpen || session.dockFocused) null else session.screen.openHoldTarget },
            profile = { settings.value.glyphs },
            onEvent = session::onPad,
        )
    }

    init {
        main.launch {
            settings.awaitLoaded()
            if (!settings.value.setupDone) session.go(Place.Setup)
            combine(
                settings.state,
                snapshotFlow { Triple(screens.all, mainDisplayId, secondScreenRefused) },
            ) { saved, (all, mainId, refused) ->
                assignRoles(
                    screens = all,
                    mainId = mainId,
                    allowSecond = saved.secondScreen != SecondScreen.Off && !refused,
                    swapped = saved.screensSwapped,
                    includeExternal = saved.secondScreen == SecondScreen.Always,
                )
            }.distinctUntilChanged().collect {
                roles = it
                isReady = true
                DebugLog.add(
                    "Screens",
                    "stage on ${it.stageId}, hands on ${it.handsId ?: it.stageId} (main=$mainDisplayId, refused=$secondScreenRefused, displays=${screens.all.size})",
                )
            }
        }
    }

    private companion object {
        const val KEEP_FOR = 3000L
    }
}
