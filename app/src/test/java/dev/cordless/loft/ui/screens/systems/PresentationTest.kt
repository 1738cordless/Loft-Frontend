package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.dp
import dev.cordless.loft.data.scrape.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresentationTest {
    @Test fun `platforms are square and centered with clearance for the enlarged selected cover`() {
        assertEquals(1f, SYSTEM_ASPECT, 0f)
        for ((w, h) in listOf(472 to 300, 731 to 300, 731 to 152, 400 to 185)) {
            for (step in 0..ShelfLook.SIZE_STEPS) for (titles in listOf(true, false)) {
                val m = carouselMetrics(w.dp, h.dp, SYSTEM_ASPECT, ShelfLook(size = step, titles = titles), 18.dp)
                assertEquals(w / 2f, m.anchor.value, 0.5f)
                assertTrue(m.top - m.coverHeight * (FOCUS_GAIN - 1f) / 2 >= OutlineRoom)
                assertTrue(m.top + m.coverHeight * (1f + FOCUS_GAIN) / 2 + OutlineRoom <= h.dp)
            }
        }
    }

    @Test fun `art selection maps to exactly the requested assets never unsupported screenshot requests`() {
        assertEquals(setOf(MediaKind.Icon), ArtworkChoice(setOf(ArtKind.Icon)).media())
        assertEquals(setOf(MediaKind.Logo, MediaKind.Hero), ArtworkChoice(setOf(ArtKind.Background, ArtKind.Logo, ArtKind.Screenshot)).media())
        assertTrue(ArtworkChoice(emptySet()).media().isEmpty())
        assertEquals(setOf(MediaKind.Cover, MediaKind.Logo, MediaKind.Hero), ArtworkChoice().media())
    }
}
