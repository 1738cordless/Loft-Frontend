package dev.cordless.loft.ui.screens.update

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.update.InstalledApp
import dev.cordless.loft.core.update.PublicCopy
import dev.cordless.loft.core.update.UpdateBuild
import dev.cordless.loft.core.update.UpdateProblem
import dev.cordless.loft.core.update.UpdateState
import dev.cordless.loft.core.update.UpdateStep
import dev.cordless.loft.ui.components.RowListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRowsTest {
    private val app = InstalledApp("dev.cordless.loft.dev", "dev", 10001, "0.1.0 (1)", 33)
    private val build = UpdateBuild(10101, "0.1.1 (1)", "a.apk", 3_400_000, "", "")
    private val done = mutableListOf<String>()
    private val rows = UpdateRows(
        app,
        UpdateActions(
            { done += "check" }, { done += "update" }, { done += "cancel" }, { done += "install" }, { done += "allow" },
            { done += "files" }, { done += "retry" }, { done += "auto $it" },
        ),
    )

    private fun ids(state: UpdateState) = rows.rowsFor(state, PublicCopy.None, true).map { it.id }
    private fun failed(problem: UpdateProblem, step: UpdateStep, known: UpdateBuild? = build) =
        ids(UpdateState.Failed(problem, step, known))

    private val everyState = listOf(
        UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate, UpdateState.Updated("0.1.1 (1)", emptyList()),
        UpdateState.Available(build), UpdateState.Downloading(build, 5), UpdateState.Verifying(build), UpdateState.Ready(build),
        UpdateState.NeedsPermission(build), UpdateState.Installing(build), UpdateState.NotInstalled(build),
    ) + UpdateProblem.entries.flatMap { problem ->
        UpdateStep.entries.flatMap { step ->
            listOf(UpdateState.Failed(problem, step, build), UpdateState.Failed(problem, step, null))
        }
    }

    @Test fun `the most useful row comes first`() {
        assertEquals(listOf("check", "automatic"), ids(UpdateState.Idle))
        assertEquals(listOf("update", "check", "automatic"), ids(UpdateState.Available(build)))
        assertEquals(listOf("cancel", "automatic"), ids(UpdateState.Downloading(build, 5)))
        assertEquals(listOf("install", "files", "check", "automatic"), ids(UpdateState.Ready(build)))
        assertEquals(listOf("allow", "files", "automatic"), ids(UpdateState.NeedsPermission(build)))
        assertEquals(listOf("retry", "files", "check", "automatic"), ids(UpdateState.NotInstalled(build)))
    }

    @Test fun `a failure offers the thing that can help`() {
        assertEquals("retry", failed(UpdateProblem.WrongHash, UpdateStep.Verify).first())
        assertEquals("retry", failed(UpdateProblem.NoSpace, UpdateStep.Download).first())
        assertEquals("check", failed(UpdateProblem.DifferentKey, UpdateStep.Verify).first())
        assertEquals("files", failed(UpdateProblem.InstallerMissing, UpdateStep.Install).first())
        assertEquals(listOf("retry", "files", "automatic"), failed(UpdateProblem.InstallFailed, UpdateStep.Install))
        assertEquals(listOf("retry", "files", "automatic"), failed(UpdateProblem.InstallBlocked, UpdateStep.Install))
        assertEquals(listOf("check", "files", "automatic"), failed(UpdateProblem.InstallConflict, UpdateStep.Install))
        assertEquals(listOf("check", "files", "automatic"), failed(UpdateProblem.InstallIncompatible, UpdateStep.Install))
        assertEquals(listOf("retry", "update", "automatic"), failed(UpdateProblem.Offline, UpdateStep.Check))
        assertEquals(listOf("retry", "automatic"), failed(UpdateProblem.Offline, UpdateStep.Check, null))
    }

    @Test fun `every state has a usable first row, unique ids and words`() {
        for (state in everyState) {
            val list = rows.rowsFor(state, PublicCopy.None, true)
            assertTrue("$state", list.first().enabled)
            assertEquals("$state", list.size, list.map { it.id }.toSet().size)
            assertNotEquals("$state", wordsFor(state, app).headline, wordsFor(state, app).detail)
        }
    }

    @Test fun `every row has a place among the boxes`() {
        for (state in everyState) {
            val list = rows.rowsFor(state, PublicCopy.None, true)
            assertEquals("$state", list.size, updateRowsOf(list).sum())
            assertTrue("$state", updateRowsOf(list).all { it > 0 })
        }
    }

    @Test fun `every problem has its own words`() {
        assertEquals(UpdateProblem.entries.size, UpdateProblem.entries.map { reasonFor(it, build) }.toSet().size)
    }

    @Test fun `focus stays on a real row when the state changes under it`() {
        var state: UpdateState = UpdateState.Available(build)
        val list = RowListState { rows.rowsFor(state, PublicCopy.None, true) }
        repeat(2) { assertEquals(PadResult.Moved, list.onPad(PadEvent(PadAction.Down))) }
        for (next in everyState) {
            state = next
            assertTrue("$next", list.focused != null)
        }
    }

    @Test fun `pressing A does what the row says`() {
        fun press(state: UpdateState): PadResult =
            RowListState { rows.rowsFor(state, PublicCopy.None, true) }.onPad(PadEvent(PadAction.Open))
        assertEquals(PadResult.Selected, press(UpdateState.Idle))
        assertEquals(PadResult.Quiet, press(UpdateState.Checking))
        assertEquals(PadResult.Selected, press(UpdateState.Available(build)))
        assertEquals(PadResult.Closed, press(UpdateState.Downloading(build, 1)))
        assertEquals(PadResult.Opened, press(UpdateState.Ready(build)))
        assertEquals(PadResult.Opened, press(UpdateState.NeedsPermission(build)))
        assertEquals(listOf("check", "update", "cancel", "install", "allow"), done)
    }
}
