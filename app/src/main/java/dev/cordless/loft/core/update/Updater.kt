package dev.cordless.loft.core.update

import android.content.Context
import android.content.pm.PackageInstaller
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.settings.LoftSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Finds, downloads, proves and hands over new versions of Loft. It lives as long as the process, so a
 * download keeps going wherever the player is. All state changes happen on the main thread.
 */
class Updater internal constructor(private val main: CoroutineScope, parts: UpdaterParts, private val now: () -> Long) {
    constructor(context: Context, main: CoroutineScope, io: CoroutineScope, settings: JsonStore<LoftSettings>) :
        this(main, updaterParts(context, io, settings), System::currentTimeMillis)

    val app = parts.app
    private val io = parts.io
    private val store = parts.store
    private val platform = parts.platform
    private val folder = parts.folder
    private val feed = parts.feed
    private val downloader = parts.downloader

    var state: UpdateState by mutableStateOf(UpdateState.Idle)
        private set

    /** True when a newer version is known, for the dot on the dock and the quick menu. */
    var updateReady by mutableStateOf(false)
        private set

    /** The newer version that is known, if any. */
    val newVersion: String? get() = if (updateReady) store.memory.known?.versionName else null

    var publicCopy by mutableStateOf(PublicCopy.None)
        private set

    val lastCheck: Long get() = store.lastCheck

    /** Called when the state becomes a different kind of state, not for every bit of progress. */
    var onStep: () -> Unit = {}

    private var job: Job? = null
    private var quietCheck: Job? = null
    private var lastQuietTry = 0L
    private var activeSessionId: Int? = null
    private val staleSessionIds = mutableSetOf<Int>()

    /** Views of the update screen that another app covers now, and whether that happened since the last return. */
    private val covered = mutableSetOf<Any>()
    private val inFront = mutableSetOf<Any>()
    private var wentAway = false

    private val start = main.launch {
        store.awaitLoaded()
        val memory = store.memory
        val known = memory.known?.takeIf { it.versionCode > app.versionCode }
        val wasUpdated = memory.lastRunCode in 1 until app.versionCode
        val notes = memory.known?.takeIf { it.versionCode == app.versionCode }?.notes.orEmpty()
        store.memory = UpdateMemory(known, app.versionCode)
        updateReady = known != null
        onIo { folder.keepOnly(known) }
        val next = if (wasUpdated) UpdateState.Updated(app.versionName, notes) else known?.let { offer(it) }
        if (next != null && state == UpdateState.Idle) moveTo(next)
    }

    /** The quiet check: at most twice a day, never a word when it fails, never a download. */
    fun checkIfDue() {
        if (quietCheck?.isActive == true) return
        quietCheck = main.launch {
            start.join()
            val time = now()
            val isDue = time - store.lastCheck !in 0 until CHECK_EVERY && time - lastQuietTry !in 0 until RETRY_AFTER
            if (!store.checksByItself || !isDue || !state.isResting) return@launch
            lastQuietTry = time
            val found = try {
                feed.newest()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                DebugLog.add("Update", "quiet check failed: ${e.message}")
                return@launch
            }
            remember(found)
            if (!state.isResting) return@launch
            when {
                found != null -> if (found != state.build) moveTo(offer(found))
                state !is UpdateState.Updated -> moveTo(UpdateState.UpToDate)
            }
        }
    }

    fun check() = work(UpdateState.Checking) {
        val found = try {
            feed.newest()
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            fail(e.toProblem(UpdateProblem.ConnectionLost), UpdateStep.Check, store.memory.known)
            return@work
        }
        remember(found)
        moveTo(found?.let { offer(it) } ?: UpdateState.UpToDate)
    }

    /** Downloads the known version, or carries on where the last download stopped, and proves the file. */
    fun update() {
        val build = state.build ?: return
        publicCopy = PublicCopy.None
        work(UpdateState.Downloading(build, 0)) {
            try {
                onIo { folder.keepOnly(build) }
                val problem = obtain(build)
                if (problem != null) {
                    fail(problem, UpdateStep.Verify, build)
                    return@work
                }
                moveTo(UpdateState.Ready(build))
                // One press is enough while the player is watching. Elsewhere in Loft, Android's screen
                // would come out of nowhere, so Install waits for them.
                if (inFront.isNotEmpty()) offerToAndroid(build)
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                val problem = e.toProblem(UpdateProblem.ConnectionLost)
                if (problem.isDamage) onIo { folder.delete(build) }
                fail(problem, if (problem.isDamage) UpdateStep.Verify else UpdateStep.Download, build)
            }
        }
    }

    /** Stops the download. What has arrived is kept, so Update carries on from there. */
    fun cancel() {
        val build = state.build ?: return
        job?.cancel()
        moveTo(UpdateState.Available(build))
    }

    /** Opens Android's update screen, or first asks for the permission it needs. */
    fun install() {
        val build = state.build ?: return
        work {
            if (!stillGood(build)) return@work
            offerToAndroid(build)
        }
    }

    private suspend fun offerToAndroid(build: UpdateBuild) {
        if (onIo { platform.mayInstall() }) handOver(build) else moveTo(UpdateState.NeedsPermission(build))
    }

    fun openInstallPermission() {
        val build = state.build ?: return
        if (!platform.openInstallPermission()) work { fail(UpdateProblem.InstallerMissing, UpdateStep.Install, build) }
    }

    /** The second way: a copy in Download/Loft, opened in the device's own file manager. */
    fun showInFiles() {
        val build = state.build ?: return
        work {
            if (!stillGood(build)) return@work
            publicCopy = PublicCopy.Saving
            try {
                publicCopy = when {
                    !onIo { platform.copyToDownloads(folder.apk(build)) } -> PublicCopy.Failed
                    platform.openDownloads() -> PublicCopy.Opened
                    else -> PublicCopy.SavedOnly
                }
            } finally {
                if (publicCopy == PublicCopy.Saving) publicCopy = PublicCopy.None
            }
        }
    }

    /** What "Try again" means after a failure. */
    fun retry() {
        val failed = state as? UpdateState.Failed ?: return install()
        when {
            failed.build == null || failed.step == UpdateStep.Check || failed.problem.isFinal -> check()
            failed.problem.isDamage -> update()
            failed.step == UpdateStep.Install -> install()
            else -> update()
        }
    }

    /** Handles a status callback from Android's system PackageInstaller on the main thread. */
    fun onInstallResult(sessionId: Int, outcome: InstallOutcome) {
        val current = state as? UpdateState.Installing ?: return
        val validSession = sessionId != PackageInstaller.SessionInfo.INVALID_ID
        if (validSession && sessionId in staleSessionIds) return
        val expected = activeSessionId
        if (expected != null && validSession && sessionId != expected) return
        when (outcome) {
            InstallOutcome.PendingUserAction -> {
                if (activeSessionId == null && validSession) activeSessionId = sessionId
            }
            InstallOutcome.Succeeded -> {
                if (validSession) staleSessionIds += sessionId
                moveTo(UpdateState.Updated(current.build.versionName, current.build.notes))
            }
            InstallOutcome.Cancelled -> {
                if (validSession) staleSessionIds += sessionId
                moveTo(UpdateState.NotInstalled(current.build))
            }
            is InstallOutcome.Failed -> {
                if (validSession) staleSessionIds += sessionId
                if (outcome.problem.isDamage) {
                    work {
                        onIo { folder.delete(current.build) }
                        fail(outcome.problem, UpdateStep.Install, current.build)
                    }
                } else {
                    fail(outcome.problem, UpdateStep.Install, current.build)
                }
            }
        }
    }

    /** Another app, perhaps Android's installer, now covers one [view] of the update screen. */
    fun onCovered(view: Any) {
        covered += view
        inFront -= view
        wentAway = true
    }

    /** ... and it is in front again. If no install session is still active, Android did not replace it. */
    fun onShown(view: Any) {
        covered -= view
        inFront += view
        if (!wentAway || covered.isNotEmpty()) return
        wentAway = false
        platform.onReturned()
        val build = state.build ?: return
        when (state) {
            is UpdateState.Installing -> {
                val sessionId = activeSessionId
                if (sessionId == null || !platform.hasActiveInstallSession(sessionId)) {
                    moveTo(UpdateState.NotInstalled(build))
                }
            }
            is UpdateState.NeedsPermission -> work {
                if (onIo { platform.mayInstall() } && stillGood(build)) handOver(build)
            }
            else -> Unit
        }
    }

    fun forget(view: Any) {
        covered -= view
        inFront -= view
    }

    /** "Loft is now 0.1.1" is said once. */
    fun onNewsSeen() {
        if (state is UpdateState.Updated) moveTo(UpdateState.Idle)
    }

    /** An update that was downloaded and proven before does not need downloading again. */
    private suspend fun offer(build: UpdateBuild): UpdateState {
        val isHere = onIo { folder.apk(build).exists() && inspect(build) == null }
        return if (isHere) UpdateState.Ready(build) else UpdateState.Available(build)
    }

    private suspend fun obtain(build: UpdateBuild): UpdateProblem? {
        val continued = download(build)
        val problem = verify(build)
        // An old part can belong to a file that was since published again. Then a clean start fixes it.
        if (problem == null || !continued || !problem.isDamage) return problem
        moveTo(UpdateState.Downloading(build, 0))
        download(build)
        return verify(build)
    }

    /** True when any of the file was already on the device. */
    private suspend fun download(build: UpdateBuild): Boolean {
        if (onIo { folder.apk(build).length() } == build.size) return true
        onIo {
            // Room for the file, and for Android's own copy while it installs.
            val needed = build.size * 2 - folder.bytesOf(build)
            if (platform.freeSpace(folder.dir) < needed) throw UpdateException(UpdateProblem.NoSpace)
        }
        val progress = MutableStateFlow(0L)
        val continued = coroutineScope {
            val report = launch { progress.collect { if (it > 0) moveTo(UpdateState.Downloading(build, it)) } }
            try {
                downloader.download(build, folder.part(build)) { progress.value = it }
            } finally {
                report.cancel()
            }
        }
        onIo { folder.complete(build) }
        return continued
    }

    private suspend fun verify(build: UpdateBuild): UpdateProblem? {
        moveTo(UpdateState.Verifying(build))
        return onIo { inspect(build).also { if (it != null) folder.delete(build) } }
    }

    /** Checked again right before the file leaves Loft's hands. */
    private suspend fun stillGood(build: UpdateBuild): Boolean {
        val problem = onIo { inspect(build).also { if (it != null) folder.delete(build) } } ?: return true
        fail(problem, UpdateStep.Verify, build)
        return false
    }

    private fun inspect(build: UpdateBuild): UpdateProblem? {
        val apk = folder.apk(build)
        return try {
            checkFile(apk, build) ?: checkIdentity(platform.inspect(apk), platform.installed(), app.androidLevel)
        } catch (_: IOException) {
            UpdateProblem.Unreadable
        }
    }

    private suspend fun handOver(build: UpdateBuild) {
        activeSessionId?.let { staleSessionIds += it }
        activeSessionId = null
        moveTo(UpdateState.Installing(build))
        when (val started = onIo { platform.startInstallSession(folder.apk(build)) }) {
            is InstallStart.Started -> {
                if (state is UpdateState.Installing && started.sessionId !in staleSessionIds) {
                    activeSessionId = started.sessionId
                }
            }
            is InstallStart.Failed -> {
                if (state is UpdateState.Installing) {
                    fail(started.problem, UpdateStep.Install, build)
                }
            }
        }
    }

    private fun remember(found: UpdateBuild?) {
        store.lastCheck = now()
        store.memory = store.memory.copy(known = found)
        updateReady = found != null
    }

    private fun fail(problem: UpdateProblem, step: UpdateStep, build: UpdateBuild?) {
        DebugLog.add("Update", "$step failed: $problem")
        moveTo(UpdateState.Failed(problem, step, build))
    }

    private fun moveTo(next: UpdateState) {
        val isNewStep = next::class != state::class
        if (next !is UpdateState.Installing) {
            activeSessionId?.let { staleSessionIds += it }
            activeSessionId = null
        }
        state = next
        if (isNewStep) onStep()
    }

    /**
     * One thing at a time: [first] shows at once, but the step before has really ended before [block]
     * starts, so two downloads can never write to one file.
     */
    private fun work(first: UpdateState? = null, block: suspend () -> Unit) {
        val before = job
        before?.cancel()
        quietCheck?.cancel()
        first?.let(::moveTo)
        job = main.launch {
            before?.join()
            start.join()
            block()
        }
    }

    private suspend fun <T> onIo(block: () -> T): T = withContext(io) { block() }

    private val UpdateState.isResting
        get() = this is UpdateState.Idle || this is UpdateState.UpToDate || this is UpdateState.Updated ||
            this is UpdateState.Available || this is UpdateState.Ready || this is UpdateState.NotInstalled ||
            this is UpdateState.Failed

    private companion object {
        const val CHECK_EVERY = 12 * 60 * 60 * 1000L
        const val RETRY_AFTER = 15 * 60 * 1000L
    }
}
