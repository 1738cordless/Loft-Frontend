package dev.cordless.loft.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogParserTest {
    private fun entry(
        id: String = "psx",
        folders: String = "[\"$id\"]",
        extensions: String = "[\"chd\"]",
        aspect: String = "0.98",
        extra: String = "",
    ) = """{"id":"$id","name":"Name","shortName":"N","folders":$folders,"extensions":$extensions,"coverAspect":$aspect$extra}"""

    private fun file(vararg entries: String, version: Int = 1) =
        """{"schemaVersion":$version,"systems":[${entries.joinToString(",")}]}"""

    private fun reasonsFor(text: String) = (CatalogParser.parse(text) as CatalogResult.Rejected).reasons

    @Test
    fun `the bundled file is valid`() {
        val result = CatalogParser.parse(File("src/main/assets/catalog/systems.json").readText())
        val catalog = (result as? CatalogResult.Valid ?: error("Rejected: $result")).catalog
        assertEquals(32, catalog.systems.size)
        assertEquals(PlayOn.Emulator, catalog.systems.single { it.id == "nds" }.playOn)
        assertTrue(catalog.systems.all { it.emulators.isNotEmpty() })
        assertEquals(listOf("eden", "eden-duo", "prism-native"), catalog.systems.single { it.id == "switch" }.emulators)
        assertEquals("azahar-rf", catalog.systems.single { it.id == "n3ds" }.emulators.first())
        assertTrue("short names must fit small covers", catalog.systems.all { it.shortName.length <= 4 })
    }

    @Test
    fun `fields that are left out get their usual value, and new fields are passed over`() {
        val result = CatalogParser.parse(file(entry(extra = ""","year":1994""")))
        val system = (result as CatalogResult.Valid).catalog.systems.single()
        assertEquals(PlayOn.Top, system.playOn)
        assertEquals(emptyList<String>(), system.emulators)
    }

    @Test
    fun `one bad entry refuses the whole file, with every reason`() {
        val reasons = reasonsFor(file(entry("nes"), entry("snes", folders = "[]", extensions = "[]")))
        assertEquals(2, reasons.size)
        assertTrue(reasons.all { "snes" in it })
    }

    @Test
    fun `ids and folders may not repeat`() {
        val reasons = reasonsFor(file(entry("nes"), entry("nes")))
        assertTrue(reasons.any { "id \"nes\"" in it })
        assertTrue(reasons.any { "folder \"nes\"" in it })
    }

    @Test
    fun `cover shapes must be believable`() {
        listOf("0", "-1", "0.1", "9").forEach { assertEquals(it, 1, reasonsFor(file(entry(aspect = it))).size) }
    }

    @Test
    fun `extensions have no dots and folders are names, not paths`() {
        assertEquals(1, reasonsFor(file(entry(extensions = "[\".chd\"]"))).size)
        assertEquals(1, reasonsFor(file(entry(folders = "[\"../psx\"]"))).size)
    }

    @Test
    fun `an unknown screen, another format, no systems and broken text are all refused`() {
        assertEquals(1, reasonsFor(file(entry(extra = ""","playOn":"sideways""""))).size)
        assertEquals(1, reasonsFor(file(entry(), version = 2)).size)
        assertEquals(1, reasonsFor(file()).size)
        assertEquals(1, reasonsFor("{ not json").size)
        assertEquals(1, reasonsFor("").size)
    }
}
