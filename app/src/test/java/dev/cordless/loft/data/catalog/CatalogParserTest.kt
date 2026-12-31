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
        assertEquals(62, catalog.systems.size)
        assertEquals(PlayOn.Emulator, catalog.systems.single { it.id == "nds" }.playOn)
        assertTrue("Android apps need no emulator", catalog.systems.all { it.emulators.isNotEmpty() || it.appFiles })
        assertEquals(listOf("eden", "eden-duo", "prism-native"), catalog.systems.single { it.id == "switch" }.emulators)
        assertEquals("azahar-rf", catalog.systems.single { it.id == "n3ds" }.emulators.first())
        assertTrue("short names must fit small covers", catalog.systems.all { it.shortName.length <= 7 })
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
    fun `folders that only differ in spaces, dashes or case are the same folder`() {
        val reasons = reasonsFor(file(entry("segacd"), entry("other", folders = "[\"Sega-CD\"]")))
        assertEquals(1, reasons.size)
        assertTrue("segacd" in reasons.single())
        assertEquals("an id is a folder name too", 1, reasonsFor(file(entry("psp"), entry("other", folders = "[\"p.s p\"]"))).size)
        assertTrue("within one system they may", CatalogParser.parse(file(entry(folders = "[\"psx\",\"p-s-x\"]"))) is CatalogResult.Valid)
    }

    @Test
    fun `a folder game is a file inside the game's folder`() {
        listOf("PS3_GAME/PARAM.SFO", "default.xex").forEach {
            assertTrue(it, CatalogParser.parse(file(entry(extra = ""","folderGame":"$it""""))) is CatalogResult.Valid)
        }
        listOf("", "/PARAM.SFO", "a/../b", "a//b", "a/", "a/b/c/d", "C:/x", "a\\\\b").forEach {
            assertEquals(it, 1, reasonsFor(file(entry(extra = ""","folderGame":"$it""""))).size)
        }
    }

    @Test
    fun `app files, stores and system files are checked`() {
        assertEquals(1, reasonsFor(file(entry(extra = ""","appFiles":true"""))).size)
        assertTrue(CatalogParser.parse(file(entry(extensions = "[\"app\"]", extra = ""","appFiles":true"""))) is CatalogResult.Valid)
        assertEquals(1, reasonsFor(file(entry(extra = ""","appInstallers":["not a package"]"""))).size)
        assertEquals(2, reasonsFor(file(entry(extra = ""","biosFiles":["Upper","","fine"]"""))).size)
        assertEquals(1, reasonsFor(file(entry(extra = ""","bareFiles":"yes""""))).size)
    }

    @Test
    fun `folders people have lead to the right system`() {
        val catalog = (CatalogParser.parse(File("src/main/assets/catalog/systems.json").readText()) as CatalogResult.Valid).catalog
        val folders = SystemFolders(catalog.systems)
        val expected = mapOf(
            "psv" to "psvita", "PS Vita" to "psvita", "ps3" to "ps3", "pc" to "pc", "dos" to "pc", "windows" to "windows", "epic" to "epic",
            "steam" to "steam", "xbox360" to "xbox360", "Xbox 360" to "xbox360", "switch2" to "switch2", "Nintendo Switch" to "switch",
            "androidgames" to "androidgames", "Android Apps" to "androidapps", "snesj" to "snes", "gbau" to "gba", "Mega-CD" to "segacd",
            "Pokémon Mini" to "pokemini", "SG-1000" to "sg-1000", "sg1000" to "sg-1000", "PC_Engine" to "pcengine", "3DS" to "n3ds", "Game Boy" to "gb",
        )
        assertEquals(expected, expected.mapValues { (name, _) -> folders.systemFor(name)?.id })
        listOf("nds firmware", "emulators", "games", "nintendo", "sega", "sony", "psx old", "my snes", "vita saves").forEach {
            assertEquals(it, null, folders.systemFor(it))
        }
        assertEquals("only where the system says so is an app file an Android app", listOf("epic", "androidgames", "androidapps"), catalog.systems.filter { it.appFiles }.map { it.id })
        catalog.systems.forEach { system -> assertEquals("${system.id} finds itself", system.id, folders.systemFor(system.id)?.id) }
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
