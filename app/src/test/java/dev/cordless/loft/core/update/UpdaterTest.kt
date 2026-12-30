package dev.cordless.loft.core.update

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The whole updater against a local server, with only Android itself replaced. */
class UpdaterTest {
    @get:Rule val temp = TemporaryFolder()

    private val server = MockWebServer()
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + thread)
    private val store = FakeStore()
    private val platform = FakePlatform()
    private val apk = "Loft-Dev-0.1.1-1.apk"
    private var time = 1_000_000_000_000L

    /** Path to answer. Anything else is a 404. */
    private val pages = mutableMapOf<String, () -> MockResponse>()

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                pages[request.url.encodedPath]?.invoke() ?: MockResponse(code = 404)
        }
        server.start()
        publish("[${releaseOf(server.url("/").toString(), MANIFEST_NAME, apk)}]")
        pages["/$MANIFEST_NAME"] = { MockResponse(body = manifestOf(manifestBuild())) }
        pages["/$apk"] = { bytes(ApkBytes) }
    }

    @After fun stop() {
        scope.cancel()
        server.close()
        thread.close()
    }

    private fun publish(feed: String) { pages["/releases"] = { MockResponse(body = feed) } }
    private fun bytes(body: ByteArray) = MockResponse.Builder().body(body.buffer()).build()
    private fun slowly(body: ByteArray) =
        MockResponse.Builder().body(body.buffer()).throttleBody(20_000, 50, TimeUnit.MILLISECONDS).build()

    private val folder by lazy { UpdateFolder(temp.root.resolve("updates")) }

    private fun updater(app: InstalledApp = ThisLoft): Updater {
        val feed = server.url("/releases")
        val rules = AddressRules(feed)
        val requests = UpdateRequests(lazy { updateClient(rules) }, Dispatchers.IO)
        val parts = UpdaterParts(
            app, Dispatchers.IO, store, platform, folder, ReleaseFeed(feed, app, rules, requests), ApkDownloader(requests),
        )
        return Updater(scope, parts) { time }
    }

    private fun onMain(block: suspend CoroutineScope.() -> Unit) = runBlocking(thread) { block() }

    private suspend inline fun <reified T : UpdateState> Updater.reach(): T {
        try {
            withTimeout(10_000) { while (state !is T) delay(5) }
        } catch (e: Exception) {
            throw AssertionError("Expected ${T::class.simpleName} but it stayed at $state", e)
        }
        return state as T
    }

    private suspend fun Updater.reachReady() {
        check()
        reach<UpdateState.Available>()
        update()
        reach<UpdateState.Ready>()
    }

    private suspend fun Updater.failure(): UpdateState.Failed = reach()

    @Test fun `from check to a proven file`() = onMain {
        val updater = updater()
        val steps = mutableListOf<String>()
        updater.onStep = { steps += updater.state::class.simpleName!! }
        updater.reachReady()
        assertEquals(listOf("Checking", "Available", "Downloading", "Verifying", "Ready"), steps)
        assertTrue(updater.updateReady)
        assertEquals(listOf(apk), folder.dir.list()!!.toList())
        assertEquals(listOf("Faster shelves"), updater.state.build!!.notes)
        assertTrue(platform.opened.isEmpty())
    }

    @Test fun `an empty feed means up to date`() = onMain {
        publish("[]")
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.UpToDate>()
        assertFalse(updater.updateReady)
        assertEquals(time, store.lastCheck)
    }

    @Test fun `trouble with the list is explained`() = onMain {
        val updater = updater()
        for ((page, expected) in listOf(
            MockResponse(code = 403) to UpdateProblem.Busy, MockResponse(code = 429) to UpdateProblem.Busy,
            MockResponse(code = 404) to UpdateProblem.ListUnavailable, MockResponse(code = 500) to UpdateProblem.ListUnavailable,
            MockResponse(body = "<html>") to UpdateProblem.ListUnavailable,
        )) {
            pages["/releases"] = { page }
            updater.check()
            updater.reach<UpdateState.Checking>()
            assertEquals(UpdateState.Failed(expected, UpdateStep.Check, null), updater.failure())
        }
        assertEquals(0L, store.lastCheck)
    }

    @Test fun `no connection is explained`() = onMain {
        val updater = updater()
        server.close()
        updater.check()
        assertEquals(UpdateProblem.Offline, updater.failure().problem)
    }

    @Test fun `one broken release does not hide the update`() = onMain {
        val base = server.url("/").toString()
        publish("[${releaseOf(base + "bad-", MANIFEST_NAME)},${releaseOf(base + "gone-", MANIFEST_NAME)},${releaseOf(base, MANIFEST_NAME, apk)}]")
        pages["/bad-$MANIFEST_NAME"] = { MockResponse(body = "{oops") }
        val updater = updater()
        updater.check()
        assertEquals(10101L, updater.reach<UpdateState.Available>().build.versionCode)
    }

    @Test fun `an unreachable manifest is not mistaken for being up to date`() = onMain {
        pages["/$MANIFEST_NAME"] = { MockResponse(code = 429) }
        val updater = updater()
        updater.check()
        assertEquals(UpdateProblem.Busy, updater.failure().problem)
    }

    @Test fun `a file that was tampered with is removed and never offered to Android`() = onMain {
        pages["/$apk"] = { bytes(ApkBytes.copyOf().also { it[5] = 99 }) }
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        assertEquals(UpdateProblem.WrongHash, updater.failure().problem)
        assertEquals(UpdateStep.Verify, updater.failure().step)
        assertTrue(folder.dir.list()!!.isEmpty())
        pages["/$apk"] = { bytes(ApkBytes) }
        updater.retry()
        updater.reach<UpdateState.Ready>()
    }

    @Test fun `a truncated file is removed`() = onMain {
        pages["/$apk"] = { bytes(ApkBytes.copyOf(5_000)) }
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        assertEquals(UpdateProblem.WrongSize, updater.failure().problem)
        assertTrue(folder.dir.list()!!.isEmpty())
    }

    @Test fun `a file Android would refuse never reaches the installer`() = onMain {
        val good = platform.archive!!
        for ((archive, expected) in listOf(
            good.copy(signers = setOf("bb")) to UpdateProblem.DifferentKey,
            good.copy(packageName = "dev.cordless.loft") to UpdateProblem.WrongApp,
            good.copy(versionCode = 10001) to UpdateProblem.NotNewer,
            null to UpdateProblem.Unreadable,
        )) {
            platform.archive = archive
            val updater = updater()
            updater.check()
            updater.reach<UpdateState.Available>()
            updater.update()
            assertEquals(expected, updater.failure().problem)
            assertFalse(folder.dir.resolve(apk).exists())
        }
        assertTrue(platform.opened.isEmpty())
    }

    @Test fun `a file that changes after it was checked is caught before Android sees it`() = onMain {
        val updater = updater()
        updater.reachReady()
        folder.dir.resolve(apk).writeBytes(ByteArray(ApkBytes.size))
        updater.install()
        assertEquals(UpdateProblem.WrongHash, updater.failure().problem)
        assertTrue(platform.opened.isEmpty())
    }

    @Test fun `no room is said before downloading`() = onMain {
        platform.space = ApkBytes.size * 2L - 1
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        val before = server.requestCount
        updater.update()
        assertEquals(UpdateProblem.NoSpace, updater.failure().problem)
        assertEquals(before, server.requestCount)
        platform.space++
        updater.retry()
        updater.reach<UpdateState.Ready>()
    }

    @Test fun `a removed file sends the player back to checking`() = onMain {
        pages.remove("/$apk")
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        assertEquals(UpdateProblem.FileMissing, updater.failure().problem)
        updater.retry()
        updater.reach<UpdateState.Available>()
    }

    @Test fun `cancel keeps the part and update carries on from it`() = onMain {
        pages["/$apk"] = { slowly(ApkBytes) }
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        withTimeout(5_000) { while ((updater.state as? UpdateState.Downloading)?.done ?: 0 < 40_000) delay(5) }
        updater.cancel()
        assertTrue(updater.state is UpdateState.Available)
        delay(300)
        assertTrue(updater.state is UpdateState.Available)
        val kept = folder.dir.resolve("$apk.part").length()
        assertTrue(kept in 1 until ApkBytes.size)
        pages["/$apk"] = {
            MockResponse.Builder().code(206).addHeader("Content-Range", "bytes $kept-299999/300000")
                .body(ApkBytes.copyOfRange(kept.toInt(), ApkBytes.size).buffer()).build()
        }
        updater.update()
        updater.reach<UpdateState.Ready>()
    }

    @Test fun `a part of an older upload is replaced without bothering the player`() = onMain {
        folder.dir.mkdirs()
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        folder.dir.resolve("$apk.part").writeBytes(ByteArray(100_000))
        var asked = 0
        pages["/$apk"] = {
            if (asked++ == 0) {
                MockResponse.Builder().code(206).addHeader("Content-Range", "bytes 100000-299999/300000")
                    .body(ApkBytes.copyOfRange(100_000, 300_000).buffer()).build()
            } else {
                bytes(ApkBytes)
            }
        }
        updater.update()
        updater.reach<UpdateState.Ready>()
        assertEquals(2, asked)
    }

    @Test fun `pressing update twice still ends with one good file`() = onMain {
        pages["/$apk"] = { slowly(ApkBytes) }
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        repeat(4) {
            updater.update()
            delay(30)
        }
        updater.reach<UpdateState.Ready>()
        assertEquals(listOf(apk), folder.dir.list()!!.toList())
    }

    @Test fun `install opens Android's screen, and coming back means it was not installed`() = onMain {
        val updater = updater()
        updater.reachReady()
        val hands = Any()
        updater.install()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.opened.isEmpty()) delay(5) }
        assertEquals(listOf("installer $apk"), platform.opened)
        updater.onShown(hands)
        assertTrue("nothing covered Loft yet", updater.state is UpdateState.Installing)
        updater.onCovered(hands)
        updater.onShown(hands)
        assertTrue(updater.state is UpdateState.NotInstalled)
        assertEquals(1, platform.returns)
        updater.retry()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.opened.size < 2) delay(5) }
        assertEquals(2, platform.opened.size)
    }

    @Test fun `returning while Android is actively installing stays in Installing`() = onMain {
        val updater = updater()
        updater.reachReady()
        val hands = Any()
        updater.install()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.lastSessionId < 0) delay(5) }
        val sessionId = platform.lastSessionId
        platform.activeSessions += sessionId
        updater.onInstallResult(sessionId, InstallOutcome.PendingUserAction)
        updater.onCovered(hands)
        updater.onShown(hands)
        assertTrue("active session should not flash NotInstalled", updater.state is UpdateState.Installing)
        updater.onInstallResult(sessionId, InstallOutcome.Succeeded)
        val updated = updater.reach<UpdateState.Updated>()
        assertEquals("0.1.1 (1)", updated.versionName)
        assertEquals(listOf("Faster shelves"), updated.notes)
    }

    @Test fun `cancelling Android's install prompt moves to NotInstalled and retry restarts`() = onMain {
        val updater = updater()
        updater.reachReady()
        updater.install()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.lastSessionId < 0) delay(5) }
        val firstSession = platform.lastSessionId
        platform.activeSessions += firstSession
        updater.onInstallResult(firstSession, InstallOutcome.Cancelled)
        assertTrue(updater.state is UpdateState.NotInstalled)
        updater.retry()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.lastSessionId == firstSession) delay(5) }
        // A late callback from the superseded session must be ignored.
        updater.onInstallResult(firstSession, InstallOutcome.Failed(UpdateProblem.InstallFailed))
        assertTrue(updater.state is UpdateState.Installing)
    }

    @Test fun `install status failures report clear reasons and damaged APKs are removed`() = onMain {
        val updater = updater()
        updater.reachReady()
        for (problem in listOf(
            UpdateProblem.NoSpace,
            UpdateProblem.InstallBlocked,
            UpdateProblem.InstallConflict,
            UpdateProblem.InstallIncompatible,
            UpdateProblem.InstallFailed,
        )) {
            val countBefore = platform.opened.size
            updater.install()
            updater.reach<UpdateState.Installing>()
            withTimeout(5_000) { while (platform.opened.size == countBefore) delay(5) }
            val sessionId = platform.lastSessionId
            updater.onInstallResult(sessionId, InstallOutcome.Failed(problem))
            assertEquals(UpdateState.Failed(problem, UpdateStep.Install, updater.state.build), updater.failure())
            assertTrue("non-damage failure keeps verified APK", folder.dir.resolve(apk).exists())
        }

        // STATUS_FAILURE_INVALID -> Unreadable (isDamage) removes the file so retry downloads fresh.
        val countBefore = platform.opened.size
        updater.install()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.opened.size == countBefore) delay(5) }
        updater.onInstallResult(platform.lastSessionId, InstallOutcome.Failed(UpdateProblem.Unreadable))
        assertEquals(UpdateProblem.Unreadable, updater.failure().problem)
        assertFalse(folder.dir.resolve(apk).exists())
        updater.retry()
        updater.reach<UpdateState.Ready>()
    }

    @Test fun `abandoning a prior session while restarting does not cancel the new session`() = onMain {
        val updater = updater()
        updater.reachReady()
        updater.install()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.lastSessionId < 0) delay(5) }
        val firstSession = platform.lastSessionId
        platform.activeSessions += firstSession

        // Re-tapping Install abandons firstSession while staging the second session.
        platform.onStartInstall = {
            // Simulate Android delivering STATUS_FAILURE_ABORTED for the abandoned session mid-staging.
            scope.launch { updater.onInstallResult(firstSession, InstallOutcome.Cancelled) }
        }
        updater.install()
        withTimeout(5_000) { while (platform.lastSessionId == firstSession) delay(5) }
        delay(50)
        assertTrue("abandoned session callback must not clobber new session", updater.state is UpdateState.Installing)
    }

    @Test fun `staging failure reports install failure cleanly`() = onMain {
        platform.installStartFailure = UpdateProblem.NoSpace
        val updater = updater()
        updater.reachReady()
        updater.install()
        assertEquals(UpdateState.Failed(UpdateProblem.NoSpace, UpdateStep.Install, updater.state.build), updater.failure())
    }

    @Test fun `the other screen waking up is not coming back`() = onMain {
        val updater = updater()
        updater.reachReady()
        updater.install()
        updater.reach<UpdateState.Installing>()
        updater.onCovered("hands")
        updater.onCovered("stage")
        updater.onShown("stage")
        assertTrue(updater.state is UpdateState.Installing)
        updater.onShown("hands")
        assertTrue(updater.state is UpdateState.NotInstalled)
    }

    @Test fun `once Android gives permission the installer opens by itself`() = onMain {
        platform.allowed = false
        val updater = updater()
        updater.reachReady()
        updater.install()
        updater.reach<UpdateState.NeedsPermission>()
        updater.openInstallPermission()
        updater.onCovered(1)
        updater.onShown(1)
        delay(200)
        assertTrue(updater.state is UpdateState.NeedsPermission)
        platform.allowed = true
        updater.onCovered(1)
        updater.onShown(1)
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.opened.size < 2) delay(5) }
        assertEquals(listOf("permission", "installer $apk"), platform.opened)
    }

    @Test fun `one press on update goes all the way to Android's screen`() = onMain {
        val updater = updater()
        updater.onShown("hands")
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        updater.reach<UpdateState.Installing>()
        withTimeout(5_000) { while (platform.opened.isEmpty()) delay(5) }
        assertEquals(listOf("installer $apk"), platform.opened)
    }

    @Test fun `one press asks for permission first when Android needs it`() = onMain {
        platform.allowed = false
        val updater = updater()
        updater.onShown("hands")
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        updater.reach<UpdateState.NeedsPermission>()
        assertTrue(platform.opened.isEmpty())
    }

    @Test fun `Android's screen never appears once the player has left updates`() = onMain {
        val updater = updater()
        updater.onShown("hands")
        updater.forget("hands")
        updater.reachReady()
        delay(200)
        assertTrue(updater.state is UpdateState.Ready)
        assertTrue(platform.opened.isEmpty())
    }

    @Test fun `without an installer the file can still be shown in Files`() = onMain {
        platform.hasInstaller = false
        val updater = updater()
        updater.reachReady()
        updater.install()
        assertEquals(UpdateProblem.InstallerMissing, updater.failure().problem)
        updater.showInFiles()
        withTimeout(5_000) { while (updater.publicCopy != PublicCopy.Opened) delay(5) }
        assertEquals(listOf("installer $apk", "copy $apk", "downloads"), platform.opened)
        platform.copies = false
        updater.showInFiles()
        withTimeout(5_000) { while (updater.publicCopy != PublicCopy.Failed) delay(5) }
    }

    @Test fun `a known update survives a restart and is forgotten once installed`() = onMain {
        updater().reachReady()
        val again = updater()
        again.reach<UpdateState.Ready>()
        assertTrue(again.updateReady)

        folder.dir.resolve("old.apk").writeText("old")
        val updated = updater(ThisLoft.copy(versionCode = 10101, versionName = "0.1.1 (1)"))
        val news = updated.reach<UpdateState.Updated>()
        assertEquals("0.1.1 (1)", news.versionName)
        assertEquals(listOf("Faster shelves"), news.notes)
        assertFalse(updated.updateReady)
        assertTrue(folder.dir.list()!!.isEmpty())
        assertNull(store.memory.known)
        updated.onNewsSeen()
        assertEquals(UpdateState.Idle, updated.state)

        val later = updater(ThisLoft.copy(versionCode = 10101, versionName = "0.1.1 (1)"))
        delay(100)
        assertEquals(UpdateState.Idle, later.state)
    }

    @Test fun `a downloaded update that was taken back is not offered any more`() = onMain {
        updater().reachReady()
        publish("[]")
        time += 13 * 3_600_000L
        val again = updater()
        again.reach<UpdateState.Ready>()
        again.checkIfDue()
        again.reach<UpdateState.UpToDate>()
        assertFalse(again.updateReady)
    }

    @Test fun `checking again does not lose a proven file`() = onMain {
        val updater = updater()
        updater.reachReady()
        updater.check()
        updater.reach<UpdateState.Ready>()
    }

    @Test fun `a first run is not an update`() = onMain {
        val updater = updater()
        delay(100)
        assertEquals(UpdateState.Idle, updater.state)
        assertEquals(ThisLoft.versionCode, store.memory.lastRunCode)
    }

    @Test fun `the quiet check finds an update but never downloads it`() = onMain {
        val updater = updater()
        updater.checkIfDue()
        updater.reach<UpdateState.Available>()
        assertTrue(updater.updateReady)
        delay(100)
        assertFalse(folder.dir.exists())
        assertEquals(2, server.requestCount)
    }

    @Test fun `the quiet check waits twelve hours`() = onMain {
        publish("[]")
        store.lastCheck = time - 11 * 3_600_000L
        val updater = updater()
        updater.checkIfDue()
        delay(150)
        assertEquals(0, server.requestCount)
        time += 2 * 3_600_000L
        updater.checkIfDue()
        updater.reach<UpdateState.UpToDate>()
        assertEquals(1, server.requestCount)
    }

    @Test fun `a clock that was set back does not stop checks`() = onMain {
        store.lastCheck = time + 90 * 24 * 3_600_000L
        val updater = updater()
        updater.checkIfDue()
        updater.reach<UpdateState.Available>()
    }

    @Test fun `the quiet check respects the setting and fails in silence`() = onMain {
        store.checksByItself = false
        val updater = updater()
        updater.checkIfDue()
        delay(150)
        assertEquals(0, server.requestCount)
        store.checksByItself = true
        pages["/releases"] = { MockResponse(code = 403) }
        updater.checkIfDue()
        delay(300)
        assertEquals(UpdateState.Idle, updater.state)
        assertEquals(1, server.requestCount)
        updater.checkIfDue()
        delay(150)
        assertEquals("not again straight away", 1, server.requestCount)
    }

    @Test fun `the quiet check leaves a download alone`() = onMain {
        pages["/$apk"] = { slowly(ApkBytes) }
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        updater.update()
        time += 24 * 3_600_000L
        val before = server.requestCount
        updater.checkIfDue()
        updater.reach<UpdateState.Ready>()
        assertTrue(server.requestCount - before <= 1)
    }

    @Test fun `a release that was taken back is forgotten`() = onMain {
        val updater = updater()
        updater.check()
        updater.reach<UpdateState.Available>()
        publish("[]")
        updater.check()
        updater.reach<UpdateState.UpToDate>()
        assertFalse(updater.updateReady)
        assertNull(store.memory.known)
    }
}
