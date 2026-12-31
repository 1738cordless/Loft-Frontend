package dev.cordless.loft.core.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppFilesTest {
    @Test
    fun `a file names a package, or an activity in it`() {
        assertEquals(NamedApp("com.test.game"), namedAppIn("com.test.game"))
        assertEquals(NamedApp("com.test.game", "com.other.Main"), namedAppIn("\uFEFFcom.test.game/com.other.Main\r\n"))
        assertEquals(NamedApp("com.test.game", "com.test.game.ui.Main"), namedAppIn(" com.test.game/.ui.Main "))
        assertEquals(NamedApp("com.test.game", "com.test.game.Main"), namedAppIn("com.test.game/Main\nsecond line"))
    }

    @Test
    fun `anything else is refused`() {
        listOf("", "game", "com.test.game/", "com.test.game/a/b", "com.test game", "intent://x#Intent;end", "content://a.b/c",
            "com.test.game/.Main --es x y", "../com.test.game", "com..test", "com.test.game/..Main").forEach { assertNull(it, namedAppIn(it)) }
    }

    @Test
    fun `an entry that was renamed still finds its app`() {
        val old = InstalledApp(AppRef("com.test.game", "com.test.game.Old", "Game"), null)
        val new = InstalledApp(AppRef("com.test.game", "com.test.game.New", "Game"), null)
        assertEquals(new.ref, NamedApp("com.test.game", "com.test.game.New").refIn(listOf(old, new)))
        assertEquals(old.ref, NamedApp("com.test.game", "com.test.game.Gone").refIn(listOf(old, new)))
        assertEquals(old.ref, NamedApp("com.test.game").refIn(listOf(old, new)))
        assertNull(NamedApp("com.test").refIn(listOf(old, new)))
    }
}
