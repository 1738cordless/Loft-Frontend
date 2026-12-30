package dev.cordless.loft.core.update

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    private val base = "https://github.com/1738cordless/Loft-Frontend/releases/download/v1/"
    private val rules = AddressRules("https://api.github.com/repos/1738cordless/Loft-Frontend/releases".toHttpUrl())
    private val apk = "Loft-Dev-0.1.1-1.apk"

    private fun fitting(manifest: String, vararg files: String = arrayOf(MANIFEST_NAME, apk), at: String = base): List<UpdateBuild> {
        val release = readReleases("[${releaseOf(at, *files)}]")!!.single()
        return fittingBuilds(release, readManifest(manifest)!!, ThisLoft, rules)
    }

    @Test fun `an empty feed is an empty list`() = assertEquals(emptyList<Release>(), readReleases("[]"))

    @Test fun `something that is not a list is not a feed`() {
        assertNull(readReleases("{\"message\":\"Not Found\"}"))
        assertNull(readReleases("<html>"))
        assertNull(readReleases(""))
    }

    @Test fun `drafts, broken releases and releases without a manifest are skipped`() {
        val feed = listOf(
            releaseOf(base, MANIFEST_NAME, draft = true),
            """{"assets":"nonsense"}""",
            "7",
            releaseOf(base, "Loft-Dev-0.0.9-1.apk"),
            releaseOf(base, MANIFEST_NAME, apk),
        )
        assertEquals(1, readReleases(feed.joinToString(prefix = "[", postfix = "]"))!!.size)
    }

    @Test fun `a build for this app is found with its address and notes`() {
        val build = fitting(manifestOf(manifestBuild(), notes = "\" Faster shelves \",\"\"")).single()
        assertEquals(base + apk, build.url)
        assertEquals(listOf("Faster shelves"), build.notes)
        assertEquals(10101L, build.versionCode)
    }

    @Test fun `builds for other apps, channels and newer Androids are left out`() {
        assertTrue(fitting(manifestOf(manifestBuild(packageName = "dev.cordless.loft"))).isEmpty())
        assertTrue(fitting(manifestOf(manifestBuild(channel = "stable"))).isEmpty())
        assertTrue(fitting(manifestOf(manifestBuild(minSdk = 34))).isEmpty())
        assertEquals(1, fitting(manifestOf(manifestBuild(minSdk = 33))).size)
    }

    @Test fun `a broken build does not hide the one next to it`() {
        assertEquals(1, fitting(manifestOf("""{"packageName":5}""", "[]", manifestBuild())).size)
    }

    @Test fun `a build must name a file of its own release`() {
        assertTrue(fitting(manifestOf(manifestBuild()), MANIFEST_NAME).isEmpty())
    }

    @Test fun `file names can never leave the updates folder`() {
        for (name in listOf("../settings.apk", "a/b.apk", "..apk", ".hidden.apk", "loft.zip", "C:\\\\x.apk", "x.apk ")) {
            assertTrue(name, fitting(manifestOf(manifestBuild(file = name)), MANIFEST_NAME, name).isEmpty())
        }
    }

    @Test fun `builds with impossible values are left out`() {
        assertTrue(fitting(manifestOf(manifestBuild(size = 0))).isEmpty())
        assertTrue(fitting(manifestOf(manifestBuild(sha = "abc"))).isEmpty())
        assertTrue(fitting(manifestOf(manifestBuild(code = 0))).isEmpty())
    }

    @Test fun `files elsewhere on the internet are left out`() {
        assertTrue(fitting(manifestOf(manifestBuild()), at = "https://example.com/").isEmpty())
        assertTrue(fitting(manifestOf(manifestBuild()), at = "http://github.com/").isEmpty())
    }

    @Test fun `an unreadable or unknown manifest is no manifest`() {
        assertNull(readManifest("{\"format\":1,"))
        assertNull(readManifest("[]"))
        assertNull(readManifest(manifestOf(manifestBuild(), format = 2)))
    }

    @Test fun `the highest version wins, whatever the order`() {
        val builds = listOf(buildOf(10101), buildOf(20001), buildOf(10102))
        assertEquals(20001L, newestFor(ThisLoft, builds)?.versionCode)
    }

    @Test fun `the same or an older version is not an update`() {
        assertNull(newestFor(ThisLoft, listOf(buildOf(10001), buildOf(9999))))
        assertNull(newestFor(ThisLoft, emptyList()))
    }
}

class AddressRulesTest {
    private val github = AddressRules("https://api.github.com/repos/x/y/releases".toHttpUrl())
    private val local = AddressRules("http://10.0.2.2:8000/releases".toHttpUrl())

    @Test fun `files come from GitHub over https`() {
        assertTrue(github.allowsFile("https://github.com/x/y/releases/download/v1/a.apk"))
        for (bad in listOf(
            "http://github.com/a.apk", "https://github.com.evil.org/a.apk", "https://evil.org/github.com/a.apk",
            "https://github.com@evil.org/a.apk", "https://user:pass@github.com/a.apk", "file:///sdcard/a.apk", "a.apk", "",
        )) assertTrue(bad, !github.allowsFile(bad))
    }

    @Test fun `redirects may only go to GitHub's download hosts`() {
        assertTrue(github.allowsRequest("https://release-assets.githubusercontent.com/x".toHttpUrl()))
        assertTrue(github.allowsRequest("https://objects.githubusercontent.com/x".toHttpUrl()))
        assertTrue(github.allowsRequest("https://api.github.com/x".toHttpUrl()))
        assertTrue(!github.allowsRequest("http://objects.githubusercontent.com/x".toHttpUrl()))
        assertTrue(!github.allowsRequest("https://githubusercontent.com.evil.org/x".toHttpUrl()))
        assertTrue(!github.allowsRequest("https://evil.org/x".toHttpUrl()))
    }

    @Test fun `a local test feed allows its own host and nothing else new`() {
        assertTrue(local.allowsFile("http://10.0.2.2:8000/a.apk"))
        assertTrue(local.allowsRequest("http://10.0.2.2:9000/a.apk".toHttpUrl()))
        assertTrue(!local.allowsFile("http://10.0.2.3/a.apk"))
        assertTrue(!github.allowsFile("http://10.0.2.2:8000/a.apk"))
    }
}
