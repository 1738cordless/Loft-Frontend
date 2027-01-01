package dev.cordless.loft.data.emulators

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorCatalogParserTest {
    private val profile = """"id":"view","activity":"test.app.Play","action":"android.intent.action.VIEW","data":"{file.uri}",
        "flags":["NEW_TASK"],"handover":"contentUri","grantReadUri":true"""

    /** Leaves everything as it should be, except for the fields that are given. */
    private fun changed(json: String, vararg fields: Pair<String, String?>): String = fields.fold(json) { text, (key, value) ->
        val field = Regex(""""$key":("[^"]*"|\[[^]]*]|\w+),?\s*""")
        val without = field.replace(text, "").trimEnd().removeSuffix(",")
        if (value == null) without else "$without,\"$key\":$value"
    }

    private fun profileWith(vararg fields: Pair<String, String?>) = "{${changed(profile, *fields)}}"

    private fun entry(vararg fields: Pair<String, String?>, profiles: String = profileWith()) = "{" + changed(
        """"id":"one","name":"One","packages":["test.one"],"officialSource":"https://example.org","status":"sourceVerified",
        "systems":["alpha"],"extensions":["rom"],"notes":"Because."""", *fields,
    ) + ""","evidence":{"sources":["https://example.org/a"],"revision":"1","checkedOn":"2026-12-30"},"profiles":[$profiles]}"""

    private fun file(vararg entries: String, version: Int = 1) =
        """{"schemaVersion":$version,"catalogVersion":"1","emulators":[${entries.joinToString(",")}]}"""

    private fun reasons(text: String, isOverride: Boolean = false) =
        when (val result = EmulatorCatalogParser.parse(text, isOverride)) {
            is EmulatorCatalogResult.Rejected -> result.reasons
            is EmulatorCatalogResult.Valid -> emptyList()
        }

    private fun assertRefused(about: String, text: String) {
        val reasons = reasons(text)
        assertEquals("$about: $reasons", 1, reasons.size)
        assertTrue("$about: $reasons", about in reasons.single())
    }

    private fun assertProfileRefused(about: String, vararg fields: Pair<String, String?>) =
        assertRefused(about, file(entry(profiles = profileWith(*fields))))

    @Test
    fun `a good file is read, and new fields are passed over`() {
        assertEquals(emptyList<String>(), reasons(file(entry())))
        val result = EmulatorCatalogParser.parse(file(entry("year" to "1994")))
        assertEquals("one", (result as EmulatorCatalogResult.Valid).catalog.emulators.single().id)
    }

    @Test
    fun `one bad entry refuses the whole file, with every reason`() {
        val bad = entry("id" to "\"two\"", "packages" to "[]", "systems" to "[]")
        val reasons = reasons(file(entry(), bad))
        assertEquals(2, reasons.size)
        assertTrue(reasons.all { "two" in it })
    }

    @Test
    fun `broken text, another format and an empty list are refused`() {
        assertRefused("can't be read", "{ not json")
        assertRefused("can't be read", "")
        assertRefused("format 2", file(entry(), version = 2))
        assertRefused("no emulators", file())
        assertRefused("can't be read", file(entry("status" to "\"perfect\"")))
        assertProfileRefusedAsUnreadable("handover" to "\"carrierPigeon\"")
    }

    private fun assertProfileRefusedAsUnreadable(vararg fields: Pair<String, String?>) =
        assertRefused("can't be read", file(entry(profiles = profileWith(*fields))))

    @Test
    fun `ids and packages may not repeat`() {
        assertRefused("id \"one\"", file(entry(), entry("packages" to "[\"test.two\"]")))
        assertRefused("package \"test.one\"", file(entry(), entry("id" to "\"two\"")))
        assertRefused("profile \"view\" more than once", file(entry(profiles = profileWith() + "," + profileWith())))
    }

    @Test
    fun `names, packages, links, systems and endings have a shape`() {
        assertRefused("small letters", file(entry("id" to "\"One!\"")))
        assertRefused("no name", file(entry("name" to "\" \"")))
        assertRefused("not a package name", file(entry("packages" to "[\"noDots\"]")))
        assertRefused("not a package name", file(entry("packages" to "[\"a.b/../c\"]")))
        assertRefused("https", file(entry("officialSource" to "\"http://example.org\"")))
        assertRefused("https", file(entry("officialSource" to "\"https://\"")))
        assertRefused("https", file(entry("officialSource" to "\"market://details\"")))
        assertRefused("not a system id", file(entry("systems" to "[\"Alpha Beta\"]")))
        assertRefused("without a dot", file(entry("extensions" to "[\".rom\"]")))
        assertRefused("lists \"rom\" more than once", file(entry("extensions" to "[\"rom\",\"rom\"]")))
        assertRefused("no way to start", file(entry(profiles = "")))
    }

    @Test
    fun `an activity needs its full name`() {
        listOf(".Play", "Play", "test.app/.Play", "{package}.Play", "").forEach {
            assertProfileRefused("full name of its activity", "activity" to "\"$it\"")
        }
    }

    @Test
    fun `actions, categories and types have a shape`() {
        assertProfileRefused("not an action", "action" to "\"view it\"")
        assertProfileRefused("not an action", "action" to "null")
        assertProfileRefusedAsUnreadable("action" to null)
        assertProfileRefused("not a category", "categories" to "[\"\"]")
        assertProfileRefused("not a file type", "mimeType" to "\"rom\"")
        assertEquals(emptyList<String>(), reasons(file(entry(profiles = profileWith("action" to "\"{package}.LAUNCH\"")))))
    }

    @Test
    fun `permission flags and unknown flags are refused`() {
        listOf("GRANT_WRITE_URI_PERMISSION", "GRANT_READ_URI_PERMISSION", "GRANT_PERSISTABLE_URI_PERMISSION", "new_task", "0x3").forEach {
            assertProfileRefused("does not allow", "flags" to "[\"NEW_TASK\",\"$it\"]")
        }
        assertProfileRefused("more than once", "flags" to "[\"NEW_TASK\",\"NEW_TASK\"]")
        assertProfileRefused("CLEAR_TASK", "flags" to "[\"CLEAR_TASK\"]")
    }

    private fun extra(type: String, value: String) = profileWith().removeSuffix("}") + ""","extras":{"key":{"type":"$type","value":"$value"}}}"""

    @Test
    fun `unknown placeholders and loose braces are refused`() {
        assertRefused("{file.folder}", file(entry(profiles = extra("string", "{file.folder}/x"))))
        assertRefused("loose brace", file(entry(profiles = extra("string", "{file.uri"))))
        assertRefused("{}", file(entry(profiles = extra("string", "{}"))))
    }

    @Test
    fun `an extra fits its type`() {
        listOf("boolean" to "true", "int" to "3", "long" to "9999999999", "uri" to "{file.uri}", "string" to "{file.basename}").forEach { (type, value) ->
            assertEquals(type, emptyList<String>(), reasons(file(entry(profiles = extra(type, value)))))
        }
        listOf("boolean" to "yes", "int" to "9999999999", "long" to "x", "uri" to "https://example.org").forEach { (type, value) ->
            assertRefused("does not fit its type", file(entry(profiles = extra(type, value))))
        }
        assertRefused("can't be read", file(entry(profiles = extra("bundle", "x"))))
    }

    @Test
    fun `the data address can only be the game`() {
        assertRefused("as its data", file(entry(profiles = profileWith("data" to "\"file:///sdcard/{file.name}\"")
            .removeSuffix("}") + ""","extras":{"a":{"type":"uri","value":"{file.uri}"}}}""")))
        listOf("content:{file.id}", "file:{file.id}", "https:{file.id}", "intent:{file.id}", "made:x{file.id}", "{file.id}", "Made:{file.id}").forEach {
            assertRefused("as its data", file(entry(profiles = profileWith("data" to "\"$it\"", "handover" to "\"gameId\"", "grantReadUri" to "false"))))
        }
        assertTrue(reasons(file(entry(profiles = profileWith("data" to "\"made:{file.id}\"")))).any { "only goes with gameId" in it })
        val own = file(entry(profiles = profileWith("data" to "\"made:{file.id}\"", "handover" to "\"gameId\"", "grantReadUri" to "false")))
        assertTrue(EmulatorCatalogParser.parse(own) is EmulatorCatalogResult.Valid)
    }

    @Test
    fun `an address has to be handed over, with permission to read it`() {
        assertProfileRefused("never hands over", "data" to null)
        assertProfileRefused("without permission", "grantReadUri" to "false")
        assertRefused("can't use {file.path}", file(entry(profiles = extra("string", "{file.path}"))))
        assertEquals(emptyList<String>(), reasons(file(entry(profiles = profileWith("data" to null, "clip" to "\"discs\"")))))
    }

    @Test
    fun `a path has to be handed over, without an address`() {
        val path = arrayOf<Pair<String, String?>>("handover" to "\"filePath\"", "grantReadUri" to "false", "data" to null)
        assertProfileRefused("never hands over", *path)
        val good = profileWith(*path).removeSuffix("}") + ""","extras":{"ROM":{"type":"string","value":"{file.path}"}}"""
        assertEquals(emptyList<String>(), reasons(file(entry(profiles = "$good}"))))
        assertRefused("can't use {file.uri}", file(entry(profiles = """$good,"data":"{file.uri}"}""")))
        assertRefused("can't send discs", file(entry(profiles = """$good,"clip":"discs"}""")))
        assertRefused("no address to allow", file(entry(profiles = good.replace("\"grantReadUri\":false", "\"grantReadUri\":true") + "}")))
    }

    @Test
    fun `a profile may be for some endings, and every ending needs one`() {
        val two = entry("extensions" to "[\"rom\",\"\"]", profiles = profileWith("extensions" to "[\"rom\"]") + "," +
            profileWith("id" to "\"bare\"", "extensions" to "[\"\"]"))
        assertEquals(emptyList<String>(), reasons(file(two)))
        assertRefused("no profile is for it", file(entry("extensions" to "[\"rom\",\"iso\"]", profiles = profileWith("extensions" to "[\"rom\"]"))))
        assertRefused("does not open", file(entry(profiles = profileWith("extensions" to "[\"rom\",\"iso\"]"))))
        assertRefused("more than once", file(entry(profiles = profileWith("extensions" to "[\"rom\",\"rom\"]"))))
    }

    @Test
    fun `an id is handed over without anything of the file`() {
        val id = arrayOf<Pair<String, String?>>("handover" to "\"gameId\"", "grantReadUri" to null, "data" to null)
        fun with(type: String, value: String) =
            file(entry(profiles = profileWith(*id).removeSuffix("}") + ""","extras":{"key":{"type":"$type","value":"$value"}}}"""))
        listOf("string" to "{file.id}", "int" to "{file.id}", "stringArray" to "-r,{file.id}", "string" to "/data/{package}/{file.id}").forEach { (type, value) ->
            assertEquals("$type $value", emptyList<String>(), reasons(with(type, value)))
        }
        assertProfileRefused("never hands over", *id)
        assertRefused("can't use {file.name}", with("string", "{file.id}{file.name}"))
        assertRefused("only goes with filePath", with("string", "{file.id}{game.folder}"))
        assertRefused("does not fit its type", with("stringArray", "-r,,{file.id}"))
        assertRefused("does not fit its type", with("int", "1{file.id}"))
        assertRefused("only goes with gameId", file(entry(profiles = extra("string", "{file.id}"))))
        assertRefused("no address to allow", with("string", "{file.id}").replace("\"handover\":\"gameId\"", "\"handover\":\"gameId\",\"grantReadUri\":true"))
    }

    @Test
    fun `cores and the core placeholder belong together`() {
        assertRefused("has no cores", file(entry(profiles = extra("string", "{core}"))))
        val cores = "[{\"id\":\"c_1\",\"name\":\"C\",\"systems\":[\"alpha\"]}]"
        fun withCores(cores: String, profiles: String, vararg fields: Pair<String, String?>) =
            file(entry("systems" to null, "extensions" to null, *fields, profiles = profiles).removeSuffix("}") + ""","cores":$cores}""")
        assertEquals(emptyList<String>(), reasons(withCores(cores, extra("string", "{core}"))))
        assertRefused("never says which core", withCores(cores, profileWith()))
        assertRefused("belong to those", withCores(cores, extra("string", "{core}"), "systems" to "[\"alpha\"]"))
        assertRefused("underscores", withCores(cores.replace("c_1", "../c"), extra("string", "{core}")))
        assertRefused("core \"c_1\" more than once", withCores(cores.dropLast(1) + "," + cores.drop(1), extra("string", "{core}")))
    }

    @Test
    fun `a claim needs a source, a version and a date, and a guess needs a reason`() {
        fun evidence(json: String, vararg fields: Pair<String, String?>) =
            file(entry(*fields).replace(Regex(""""evidence":\{[^}]*}"""), "\"evidence\":$json"))
        assertRefused("names no source", evidence("""{"sources":[],"revision":"1","checkedOn":"2026-12-30"}"""))
        assertRefused("which version", evidence("""{"sources":["https://a.org"],"checkedOn":"2026-12-30"}"""))
        assertRefused("not when", evidence("""{"sources":["https://a.org"],"revision":"1","checkedOn":"yesterday"}"""))
        assertRefused("https link", evidence("""{"sources":["http://a.org"],"revision":"1","checkedOn":"2026-12-30"}"""))
        assertRefused("does not say why", evidence("{}", "status" to "\"unverified\"", "notes" to "\"\""))
        assertEquals(emptyList<String>(), reasons(evidence("{}", "status" to "\"unverified\"")))
    }

    @Test
    fun `the player's own file needs no evidence, but everything else`() {
        val own = file(entry().replace(Regex(""","evidence":\{[^}]*}"""), ""))
        assertEquals(emptyList<String>(), reasons(own, isOverride = true))
        assertEquals(3, reasons(own).size)
        assertEquals(1, reasons(file(entry("officialSource" to "\"http://a.org\"")), isOverride = true).size)
        assertEquals(emptyList<String>(), reasons(file(), isOverride = true))
    }
}
