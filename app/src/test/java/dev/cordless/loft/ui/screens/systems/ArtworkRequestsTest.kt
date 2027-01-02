package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.R
import dev.cordless.loft.data.scrape.ArtSource
import dev.cordless.loft.data.scrape.Candidate
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.MediaOption
import dev.cordless.loft.data.scrape.ScrapeProblem
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkRequestsTest {
    private val grid = Candidate(ArtSource.SteamGridDb, "42", listOf("Same title"), null, year = 2001)
    private val iiDb = grid.copy(source = ArtSource.IiDb)

    @Test fun aRefusedKeyIsNotTheSameAsHavingNoKey() {
        assertEquals(R.string.find_key, ScrapeProblem.NeedsAccount.messageId)
        assertNotEquals(ScrapeProblem.NeedsAccount.messageId, ScrapeProblem.AccountRefused.messageId)
    }

    @Test fun mixedOrAmbiguousResultsWaitForThePlayerBeforeRequestingPictures() {
        assertNull(listOf(grid, iiDb).initialGalleryMatch(automatic = true))
        assertNull(listOf(iiDb.copy(isSameSystem = false)).initialGalleryMatch(automatic = true))
        assertNull(listOf(grid).initialGalleryMatch(automatic = false))
        assertEquals(grid, listOf(grid).initialGalleryMatch(automatic = true))
        assertEquals(iiDb, listOf(iiDb).initialGalleryMatch(automatic = true))
    }

    @Test fun matchingIdsKeepTheirOwnProviderAndFocusAfterReordering() {
        var picked: Candidate? = null
        var matches = listOf(grid, iiDb)
        val list = RowListState { matches.map { it.matchRow("Fallback") { game -> picked = game } } }
        val rows = list.items.filterIsInstance<RowItem.Action>()
        assertNotEquals(rows.first().value, rows.last().value)
        list.activate(1)
        assertEquals(iiDb, picked)
        assertEquals(rows.last().id, list.focused?.id)
        matches = matches.reversed()
        assertEquals(0, list.focus)
    }

    @Test fun staleTapCannotFocusTheSamePositionFromAnotherSource() {
        val gallery = GalleryState()
        gallery.update(List(2) { ArtTile(iiDb.galleryTileId(it), "Cover", null, 1f) })
        gallery.focus(iiDb.galleryTileId(1))
        gallery.focus(grid.galleryTileId(0))
        assertEquals(1, gallery.index)
    }

    @Test fun onlyPicturesForTheSelectedProviderAndSlotCanBeSaved() {
        val cover = MediaOption(ArtSource.IiDb, MediaKind.Cover, "shared")
        val options = listOf(cover.copy(source = grid.source), cover.copy(kind = MediaKind.Icon), cover, cover)
        assertEquals(listOf(cover), iiDb.galleryChoices(MediaKind.Cover, options))
    }
}