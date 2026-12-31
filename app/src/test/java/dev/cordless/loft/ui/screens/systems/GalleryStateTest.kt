package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.data.scrape.MediaKind
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryStateTest {
    private val tiles = List(10) { ArtTile("$it", "Cover", File("$it.webp"), 0.75f) }
    private val state = GalleryState()

    @Test fun emptyAndShellActionsStayWithParent() {
        assertNull(state.focused)
        assertFalse(state.move(PadAction.Right))
        state.update(tiles)
        PadAction.values().filterNot { it.isDirection }.forEach { assertFalse(state.move(it)) }
        assertEquals(tiles.first(), state.focused)
    }

    @Test fun noHorizontalWrapAndShortRowRemembersColumn() {
        state.update(tiles)
        assertFalse(state.move(PadAction.Left))
        assertFalse(state.move(PadAction.Up))
        repeat(3) { assertTrue(state.move(PadAction.Right)) }
        assertFalse(state.move(PadAction.Right))
        assertTrue(state.move(PadAction.Down))
        assertEquals(tiles[7], state.focused)
        assertTrue(state.move(PadAction.Down))
        assertEquals(tiles.last(), state.focused)
        assertFalse(state.move(PadAction.Down))
        assertFalse(state.move(PadAction.Right))
        assertTrue(state.move(PadAction.Up))
        assertEquals(tiles[7], state.focused)
    }

    @Test fun touchResetsColumnAndStaleTapsDoNothing() {
        state.update(tiles)
        state.focus("7")
        state.move(PadAction.Down)
        state.focus("9")
        state.focus("removed")
        state.move(PadAction.Up)
        assertEquals(tiles[5], state.focused)
        state.move(PadAction.Left)
        state.move(PadAction.Up)
        assertEquals(tiles.first(), state.focused)
    }

    @Test fun refreshUsesLatestFileByIdThenNearestRemainingSlot() {
        val pending = tiles.last().copy(file = null)
        state.update(listOf(tiles.first(), pending, pending))
        state.focus(pending.id)
        assertNull(state.focused?.file)
        assertFalse(state.move(PadAction.Right))
        state.update(tiles)
        assertEquals(tiles.last(), state.focused)
        state.update(tiles.take(3))
        assertEquals(tiles[2], state.focused)
        state.update(emptyList())
        assertNull(state.focused)
        state.update(tiles)
        assertEquals(tiles.first(), state.focused)
    }

    @Test fun widePicturesStandTwoInARow() {
        val wide = GalleryState(galleryColumns(MediaKind.Hero))
        wide.update(tiles)
        assertTrue(wide.move(PadAction.Right))
        assertFalse(wide.move(PadAction.Right))
        assertTrue(wide.move(PadAction.Down))
        assertEquals(tiles[3], wide.focused)
        assertEquals(4, galleryColumns(MediaKind.Cover))
    }

    @Test fun boxesTakeTheMostCommonCoverShapeAndNeverFallFlat() {
        assertEquals(0.7f, cellAspect(MediaKind.Cover, listOf(0.7f, 0.7f, 2.1f)), 0.001f)
        assertEquals(1f, cellAspect(MediaKind.Cover, List(5) { 2.1f }), 0.001f)
        assertEquals(2f / 3f, cellAspect(MediaKind.Cover, listOf(0f, Float.NaN)), 0.001f)
        assertEquals(1f, cellAspect(MediaKind.Icon, listOf(3f)), 0.001f)
    }
}
