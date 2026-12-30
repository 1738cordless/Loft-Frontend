package dev.cordless.loft.core.play

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFilePathsTest {
    private val name = "Star Game (Europe) [v1.0].chd"

    @Test
    fun `a file on the device's storage or a card has the path other apps use`() {
        val phone = "/storage/emulated/0/ROMs/psx/$name"
        val card = "/storage/1A2B-3C4D/ROMs/psx/$name"
        mapOf(
            phone to phone,
            card to card,
            "/data/media/0/ROMs/psx/$name" to phone,
            "/mnt/user/0/emulated/0/ROMs/psx/$name" to phone,
            "/mnt/pass_through/0/emulated/0/ROMs/psx/$name" to phone,
            "/mnt/media_rw/1A2B-3C4D/ROMs/psx/$name" to card,
            "/mnt/user/0/1A2B-3C4D/ROMs/psx/$name" to card,
        ).forEach { (link, path) -> assertEquals(link, path, pathOfOpenFile(link, name)) }
    }

    @Test
    fun `anything that is not certain has no path`() {
        listOf(
            "pipe:[12345]", "socket:[1]", "/dev/fuse", "", "/", name,
            "/data/user/0/some.provider/cache/$name",
            "/storage/emulated/0/ROMs/Another.chd",
            "/storage/emulated/0/ROMs/$name (deleted)",
            "/storage/emulated/0/../../data/$name",
            "/storage/emulated/0/./$name",
            "/storage/emulated/0//$name",
            "/storage/self/primary/$name\u0000",
            "/storage/$name",
            "/mnt/media_rw/$name",
        ).forEach { assertNull(it, pathOfOpenFile(it, name)) }
        assertNull(pathOfOpenFile("/storage/emulated/0/ROMs/", ""))
        assertNull(pathOfOpenFile("/storage/emulated/0/a/b.chd", "a/b.chd"))
    }

    @Test
    fun `the log learns if it worked and nothing about the file`() {
        val lines = mutableListOf<String>()
        val answers = mapOf("a" to OpenFile("/storage/emulated/0/$name", name), "b" to OpenFile("/data/secret/$name", name))
        val paths = OpenFilePaths(answers::get, lines::add)
        assertEquals("/storage/emulated/0/$name", paths.pathOf("a"))
        assertNull(paths.pathOf("b"))
        assertNull(paths.pathOf("c"))
        assertEquals(2, lines.size)
        assertTrue(lines.none { "Star" in it || "secret" in it || "chd" in it })
    }
}
