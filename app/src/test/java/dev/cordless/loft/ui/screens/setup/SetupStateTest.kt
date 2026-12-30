package dev.cordless.loft.ui.screens.setup

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupStateTest {
    @Test fun firstRunHasOneExitAndNoSampleSystems() {
        val start = SetupState()
        assertEquals(listOf(Step.Storage, Step.Skip), start.steps())
        assertEquals(0, start.total)
        assertEquals(listOf("internal"), start.storage.map { it.id })
    }

    @Test fun removingCardCannotLeaveAnInvisibleChoice() {
        val card = StorageOption("sd", true)
        val options = SetupState(storage = listOf(StorageOption(), card), selectedId = card.id)
        assertEquals(listOf(Step.Storage, Step.Storage, Step.Skip), options.steps())
        assertEquals(listOf(Step.Storage, Step.Skip), options.copy(storage = listOf(StorageOption())).steps())
    }

    @Test fun scanningNeverOffersSkipOrRetryEvenWithPreviousResults() {
        val busy = SetupState(SetupPhase.Scanning, systems = mapOf("Old" to 4), canRescan = true)
        assertEquals(listOf(Step.Cancel), busy.steps())
    }

    @Test fun noGrantRequiresPickerAndEmptyScanNeverCreatesPlatforms() {
        val empty = SetupState(SetupPhase.Complete, systems = mapOf("Unused" to 0))
        assertEquals(listOf(Step.Folder, Step.Skip), empty.steps())
        assertEquals(emptyList<String>(), empty.found.keys.toList())
        assertEquals(listOf(Step.Retry, Step.Folder, Step.Skip), empty.copy(phase = SetupPhase.Cancelled, canRescan = true).steps())
    }

    @Test fun failedReplacementDoesNotPresentOldGamesAsNew() {
        val failed = SetupState(SetupPhase.Failed, systems = mapOf("Old" to 2), issues = listOf("Access lost"))
        assertEquals(listOf(Step.Folder, Step.Issues, Step.Skip), failed.steps())
    }

    @Test fun resultsKeepCatalogOrderAndOfferReviewBeforeLeaving() {
        val done = SetupState(SetupPhase.Complete, systems = linkedMapOf("Z" to 2, "A" to 3), issues = listOf("Missing track"))
        assertEquals(5, done.total)
        assertEquals(listOf("Z", "A"), done.found.keys.toList())
        assertEquals(listOf(Step.Continue, Step.Systems, Step.Issues, Step.Folder), done.steps())
    }
}
