package dev.cordless.loft.ui.screens.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupStateTest {
    private fun systems(vararg games: Pair<String, Int>) = games.map { (name, count) -> FoundSystem(name, name, name, games = count) }

    @Test fun firstRunHasOneExitAndNoSampleSystems() {
        val start = SetupState()
        assertEquals(listOf(Step.Storage, Step.Skip), start.steps())
        assertEquals(0, start.total)
        assertEquals(listOf("internal"), start.storage.map { it.id })
        assertEquals(listOf(Step.Start, Step.Skip), start.copy(phase = SetupPhase.Welcome).steps())
    }

    @Test fun removingCardCannotLeaveAnInvisibleChoice() {
        val card = StorageOption("sd", true)
        val options = SetupState(storage = listOf(StorageOption(), card), selectedId = card.id)
        assertEquals(listOf(listOf(Step.Storage, Step.Storage), listOf(Step.Skip)), options.rows())
        assertEquals(listOf(Step.Storage, Step.Skip), options.copy(storage = listOf(StorageOption())).steps())
    }

    @Test fun storageIsNamedByWhatItIs() {
        val card = StorageOption("1234-5678", true)
        assertEquals(listOf(StorageName.Internal), storageNames(listOf(StorageOption())))
        assertEquals(listOf(StorageName.Internal, StorageName.Card(null)), storageNames(listOf(StorageOption(), card)))
        assertEquals(
            listOf(StorageName.Internal, StorageName.Card(null), StorageName.Card(2)),
            storageNames(listOf(StorageOption(), card, card.copy(id = "9999-0000"))),
        )
    }

    @Test fun usedSpaceIsOnlyKnownWithATotal() {
        assertNull(StorageOption().used)
        assertEquals(0.75f, StorageOption(free = 25, total = 100).used!!, 0.001f)
    }

    @Test fun scanningNeverOffersSkipOrRetryEvenWithPreviousResults() {
        val busy = SetupState(SetupPhase.Scanning, systems = systems("Old" to 4), canRescan = true)
        assertEquals(listOf(Step.Cancel), busy.steps())
    }

    @Test fun noGrantRequiresPickerAndEmptyScanNeverCreatesPlatforms() {
        val empty = SetupState(SetupPhase.Complete, systems = systems("Unused" to 0))
        assertEquals(listOf(Step.Folder, Step.Skip), empty.steps())
        assertEquals(emptyList<FoundSystem>(), empty.found)
        assertEquals(listOf(Step.Retry, Step.Folder, Step.Skip), empty.copy(phase = SetupPhase.Cancelled, canRescan = true).steps())
        assertEquals(listOf(Step.Folder, Step.Retry, Step.Skip), empty.copy(canRescan = true).steps())
    }

    @Test fun failedReplacementDoesNotPresentOldGamesAsNew() {
        val failed = SetupState(SetupPhase.Failed, systems = systems("Old" to 2), problem = "Access lost")
        assertEquals(listOf(Step.Folder, Step.Skip), failed.steps())
        // A card that was out is worth another try first; lost access is not.
        assertEquals(Step.Folder, failed.copy(canRescan = true).steps().first())
        assertEquals(Step.Retry, failed.copy(canRescan = true, retryFirst = true).steps().first())
    }

    @Test fun resultsKeepCatalogOrderAndOfferReviewBeforeLeaving() {
        val done = SetupState(SetupPhase.Complete, systems = systems("Z" to 2, "A" to 3), issues = listOf(SetupIssue("disc.cue", "Missing track")))
        assertEquals(5, done.total)
        assertEquals(listOf("Z", "A"), done.found.map { it.name })
        assertEquals(listOf(Step.Continue, Step.Folder, Step.Issues), done.steps())
        assertEquals(listOf(Step.Continue, Step.Retry, Step.Folder), done.copy(issues = emptyList(), canRescan = true).steps())
    }

    @Test fun backWalksTheStepsTheFirstTimeAndLeavesLater() {
        fun from(phase: SetupPhase, first: Boolean = true) = SetupState(phase, isFirstRun = first).before()
        assertEquals(SetupPhase.Welcome, from(SetupPhase.Storage))
        assertEquals(SetupPhase.Storage, from(SetupPhase.Folder))
        listOf(SetupPhase.Complete, SetupPhase.Failed, SetupPhase.Cancelled).forEach { assertEquals(SetupPhase.Folder, from(it)) }
        SetupPhase.entries.forEach { assertNull(from(it, first = false)) }
    }
}
