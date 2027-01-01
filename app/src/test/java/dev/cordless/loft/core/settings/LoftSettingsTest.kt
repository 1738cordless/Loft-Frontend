package dev.cordless.loft.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class LoftSettingsTest {
    private fun read(json: String) = LoftJson.decodeFromString(LoftSettings.serializer(), json)
    private fun write(settings: LoftSettings) = LoftJson.encodeToString(LoftSettings.serializer(), settings)

    @Test
    fun `every field survives being saved and read back`() {
        val changed = LoftSettings(
            uiHints = false, faceHints = true, showEmptyCells = true, outlineWeight = 2,
            soundsOn = false, soundVolume = 3, haptics = HapticLevel.Full, glyphs = GlyphStyle.Xbox, reduceMotion = true,
            secondScreen = SecondScreen.Off, screensSwapped = true, checkForUpdates = false, lastUpdateCheck = 1234567890123,
        )
        assertEquals(changed, read(write(changed)))
        assertEquals(LoftSettings(secondScreen = SecondScreen.Always), read(write(LoftSettings(secondScreen = SecondScreen.Always))))
        assertEquals(LoftSettings(), read(write(LoftSettings())))
    }

    @Test
    fun `missing fields take their defaults`() {
        assertEquals(LoftSettings(), read("{}"))
        assertEquals(LoftSettings(soundVolume = 2), read("""{"soundVolume":2}"""))
    }

    @Test
    fun `fields from a newer version are ignored`() {
        val read = read("""{"reduceMotion":true,"theme":"dusk","nested":{"a":[1]}}""")
        assertEquals("the theme is remembered for when it is back", LoftSettings(reduceMotion = true, theme = "dusk"), read)
        assertEquals(ShiroRecipe, read.recipe)
    }

    @Test
    fun `unknown choices and nulls fall back to the default`() {
        assertEquals(LoftSettings(), read("""{"haptics":"Enormous","glyphs":null,"secondScreen":"Both"}"""))
    }
}
