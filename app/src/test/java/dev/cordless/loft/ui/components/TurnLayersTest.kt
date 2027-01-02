package dev.cordless.loft.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TurnLayersTest {
    @Test fun quickScrollKeepsAContinuousBackdropAndTheVisibleBlend() {
        assertEquals(listOf(0, 2), turnLayers(listOf(1f, .2f, .7f, 0f)))
        assertEquals(listOf(2), turnLayers(listOf(.8f, .2f, 1f, 0f)))
    }

    @Test fun interruptionKeepsStrongestAndLastVisiblePageInDrawOrder() {
        assertEquals(listOf(0, 3), turnLayers(listOf(.8f, .1f, .05f, .2f)))
        assertEquals(listOf(0, 2), turnLayers(listOf(.4f, .1f, .6f)))
        assertEquals(emptyList<Int>(), turnLayers(listOf(0f, 0f, 0f)))
    }
}
