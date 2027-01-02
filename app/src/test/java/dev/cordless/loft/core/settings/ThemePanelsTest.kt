package dev.cordless.loft.core.settings

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePanelsTest {
    @Test fun `old recipes retain both pictures and use shared effects until edited`() {
        val old = Json.decodeFromString(ThemeRecipe.serializer(), """{"id":"own","topPicture":"t.gif","bottomPicture":"b.mp4","blur":7,"dim":3,"pictureFit":"Whole"}""")
        assertFalse(old.screensLinked)
        assertEquals("t.gif" to "b.mp4", old.pictureOn(true) to old.pictureOn(false))
        for (top in listOf(true, false)) {
            assertEquals(7, old.blurOn(top))
            assertEquals(3, old.dimOn(top))
            assertEquals(PictureFit.Whole, old.pictureFitOn(top))
        }
        assertTrue(ShiroRecipe.screensLinked)
        assertTrue(KuroRecipe.screensLinked)
        assertTrue(old.copy(bottomPicture = old.topPicture).screensLinked)
    }

    @Test fun `a split survives a save even with identical pictures and never goes into portable codes`() {
        val split = KuroRecipe.copy(topPicture = "a.webp", bottomPicture = "a.webp", bottomStyle = PictureStyle(99, -1, PictureFit.Whole)).clean()
        val saved = Json.encodeToString(ThemeRecipe.serializer(), split)
        val restored = Json.decodeFromString(ThemeRecipe.serializer(), saved)
        assertEquals(split, restored)
        assertFalse(restored.screensLinked)
        assertEquals(ThemeRecipe.STEPS, restored.dimOn(false))
        assertEquals(0, restored.blurOn(false))
        assertEquals(PictureFit.Whole, restored.pictureFitOn(false))
        assertEquals(KuroRecipe.dim, restored.dimOn(true))
        assertEquals(ThemeCode.of(KuroRecipe), restored.shareCode())
        assertEquals(restored.shareCode(), ThemeCode.of(restored))
        assertEquals(KuroRecipe.copy(id = ""), ThemeCode.read(restored.shareCode()))
    }
}
