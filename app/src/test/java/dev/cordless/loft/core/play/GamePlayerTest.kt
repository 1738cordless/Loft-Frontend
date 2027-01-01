package dev.cordless.loft.core.play

import android.content.Intent
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.data.emulators.EmulatorChoices
import dev.cordless.loft.data.emulators.EmulatorSet
import dev.cordless.loft.data.emulators.EvidenceStatus
import dev.cordless.loft.data.emulators.ExtraValue
import dev.cordless.loft.data.emulators.IntentPlan
import dev.cordless.loft.data.emulators.LaunchFix
import dev.cordless.loft.data.emulators.LaunchFlag
import dev.cordless.loft.data.emulators.LaunchLog
import dev.cordless.loft.data.emulators.LaunchProblem
import dev.cordless.loft.data.emulators.SavedDocument
import dev.cordless.loft.data.emulators.addressProfile
import dev.cordless.loft.data.emulators.emulator
import dev.cordless.loft.data.emulators.game
import dev.cordless.loft.data.emulators.idProfile
import dev.cordless.loft.data.emulators.installed
import dev.cordless.loft.data.emulators.pathProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileNotFoundException
import java.io.IOException

class GamePlayerTest {
    @get:Rule val folder = TemporaryFolder()

    private class Memory<T>(first: T) : SavedDocument<T> {
        override val state = MutableStateFlow(first)
        override suspend fun awaitLoaded() = Unit
        override fun update(change: (T) -> T) { state.value = change(state.value) }
    }

    private val set = EmulatorSet(listOf(
        emulator("one", profiles = listOf(addressProfile("first"), addressProfile("second"))),
        emulator("two"),
        emulator("paths", systems = listOf("beta"), profiles = listOf(pathProfile())),
        emulator("guess", systems = listOf("gamma"), status = EvidenceStatus.Unverified),
        emulator("ids", systems = listOf("delta"), profiles = listOf(idProfile())),
    ))
    private val choices = Memory(EmulatorChoices())
    private val log = Memory(LaunchLog())
    private val started = mutableListOf<Pair<IntentPlan, Int?>>()
    private var outcomes = listOf(StartOutcome.Started)
    private var fileProblem: LaunchProblem? = null
    private var fileId: String? = "PCSF00007"
    private var idsRead = 0
    private var packages = installed("test.one", "test.two", "test.paths", "test.guess", "test.ids")
    private var time = 1_000L

    private val player = GamePlayer(
        finder = { asked -> packages.filterKeys { it in asked } },
        files = object : GameFiles {
            override suspend fun problemWith(uri: String) = fileProblem
            override suspend fun idOf(uri: String, fileName: String): String? = fileId.also { idsRead++ }
        },
        starter = { plan, display ->
            started += plan to display
            outcomes[(started.size - 1).coerceAtMost(outcomes.lastIndex)]
        },
        choices = choices,
        log = log,
        now = { time },
        work = Dispatchers.Unconfined,
    )

    private suspend fun play(system: String = "alpha", display: Int? = 4, name: String = "Secret name.rom") =
        player.play(game(name, listOf("content://p/secret"), system), set, emptyList(), display)

    private fun problem(result: PlayResult) = (result as PlayResult.Failed).diagnosis.problem

    @Test
    fun `leaving Loft while checking a file cancels the handoff before starting any activity`() = runTest {
        val result = player.play(game("One.rom", emptyList(), "alpha"), set, emptyList(), 4, beforeStart = { false })
        assertEquals(LaunchProblem.Refused, problem(result))
        assertTrue(started.isEmpty())
    }

    @Test
    fun `a game opens on the display it was given and is written down`() = runTest {
        val result = play() as PlayResult.Started
        assertEquals("one" to "test.one", result.option.ref to result.packageName)
        assertEquals(listOf<Int?>(4), started.map { it.second })
        val entry = log.state.value.entries.single()
        assertEquals(listOf("one", "test.one", "1.0", "first", 4, null, "rom"), with(entry) {
            listOf(emulator, packageName, packageVersion, profileId, displayId, this.problem, extension)
        })
    }

    @Test
    fun `the next way is only tried when Android finds no match`() = runTest {
        outcomes = listOf(StartOutcome.Missing, StartOutcome.Started)
        assertTrue(play() is PlayResult.Started)
        assertEquals(listOf("first", "second"), started.map { it.first.profileId })
        started.clear()
        outcomes = listOf(StartOutcome.Refused)
        assertEquals(LaunchProblem.Refused, problem(play()))
        assertEquals(1, started.size)
        started.clear()
        outcomes = listOf(StartOutcome.Missing)
        val missing = play() as PlayResult.Failed
        assertEquals(LaunchProblem.ActivityMissing, missing.diagnosis.problem)
        assertEquals(listOf("two"), missing.others.map { it.ref })
        assertTrue(LaunchFix.PickEmulator in missing.diagnosis.fixes)
    }

    @Test
    fun `nothing is opened when the file is out of reach, needs a path or has no emulator`() = runTest {
        fileProblem = LaunchProblem.NoAccess
        assertEquals(LaunchProblem.NoAccess, problem(play()))
        fileProblem = null
        assertEquals(LaunchProblem.NeedsFilePath, problem(play("beta")))
        packages = emptyMap()
        val missing = (play() as PlayResult.Failed).diagnosis
        assertEquals(LaunchProblem.NotInstalled, missing.problem)
        assertEquals("Name of one" to "https://example.org/one", missing.emulatorName to missing.officialSource)
        assertEquals(emptyList<Any>(), started)
        assertEquals(3, log.state.value.entries.size)
    }

    @Test
    fun `an id is read only for an emulator that asks for one, and only from a file that opens`() = runTest {
        play()
        assertEquals(0, idsRead)
        assertTrue(play("delta") is PlayResult.Started)
        assertEquals(ExtraValue.Text("PCSF00007"), started.last().first.extras["id"])
        assertEquals("the file itself stays with Loft", emptyList<String>(), started.last().first.readableUris)
        fileId = null
        assertEquals(LaunchProblem.NoGameId, problem(play("delta")))
        fileProblem = LaunchProblem.FileMissing
        assertEquals(LaunchProblem.FileMissing, problem(play("delta")))
        assertEquals(2, idsRead)
        assertEquals(2, started.size)
        assertFalse("PCSF" in log.state.value.toString() + DebugLog.lines.joinToString { it.message })
    }

    @Test
    fun `a guess waits for the player's word`() = runTest {
        assertEquals(listOf("guess"), (play("gamma") as PlayResult.AskFirst).options.map { it.ref })
        choices.update { it.withSystem("gamma", "guess") }
        assertTrue(play("gamma") is PlayResult.Started)
        assertEquals(1, started.size)
    }

    @Test
    fun `coming back at once is noticed one time`() = runTest {
        play()
        time += 800
        assertEquals(LaunchProblem.ClosedAtOnce, player.returned())
        assertNull(player.returned())
        play()
        time += 60_000
        assertNull(player.returned())
    }

    @Test
    fun `neither log holds a name or an address`() = runTest {
        play()
        play(name = "Dr. secret name")
        fileProblem = LaunchProblem.FileMissing
        play()
        val written = log.state.value.toString() + DebugLog.lines.joinToString { it.message }
        assertFalse(written, "secret" in written.lowercase() || "content:" in written)
    }

    @Test
    fun `reading is the only permission that is ever passed on`() = runTest {
        play()
        val plan = started.single().first
        val all = intentFlags(plan.copy(flags = LaunchFlag.entries.toSet()))
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
            all,
        )
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intentFlags(plan.copy(flags = emptySet(), readableUris = emptyList())))
        assertEquals(listOf(game().uri, "content://p/secret"), plan.readableUris)
    }

    @Test
    fun `errors from another app become a reason without its words`() {
        assertEquals(LaunchProblem.NoAccess, accessProblem(SecurityException("content://secret")))
        assertEquals(LaunchProblem.FileMissing, accessProblem(FileNotFoundException("secret")))
        assertEquals(LaunchProblem.FileMissing, accessProblem(IllegalArgumentException()))
        assertEquals(LaunchProblem.NoAccess, accessProblem(IOException()))
    }

    @Test
    fun `the player's own file is optional and never too large`() {
        val file = folder.root.resolve("overrides.json")
        assertNull(readOwn(file))
        file.writeText("{}")
        assertEquals("{}", readOwn(file))
        file.writeText("x".repeat(1024 * 1024 + 1))
        assertEquals("", readOwn(file))
    }
}
