package dev.cordless.loft.data.scrape

import java.text.Normalizer
import java.util.Locale

enum class Region {
    World, Usa, Europe, Japan, Australia, Asia, Brazil, Canada, China, France, Germany, HongKong, Italy, Korea,
    Netherlands, Portugal, Russia, Scandinavia, Spain, Sweden, Taiwan, UnitedKingdom,
}

/** Things a file name can say about a dump that are not part of the title. */
enum class NameMark { Beta, Prototype, Demo, Unlicensed, Pirate, Hack, Translation, Homebrew, Bios, BadDump, Alternate }

/** A file name taken apart. [title] is all that may ever be sent to a provider. */
data class CleanName(
    val title: String,
    val regions: Set<Region> = emptySet(),
    val languages: Set<String> = emptySet(),
    val revision: String? = null,
    val disc: Int? = null,
    val discs: Int? = null,
    val year: Int? = null,
    val marks: Set<NameMark> = emptySet(),
)

/** For a name that still has its file ending, such as the ones in a gamelist.xml. */
fun cleanFileName(fileName: String): CleanName = cleanName(fileStem(fileName))

/** The name without its ending. "Dr. Mario" has no ending, because an ending has no space in it. */
fun fileStem(fileName: String): String = fileName.replace(Ending, "").ifEmpty { fileName }

/** Reads the tags of No-Intro, Redump, GoodTools and TOSEC names. [name] has no file ending. */
fun cleanName(name: String): CleanName {
    val facts = NameFacts()
    var text = Normalizer.normalize(name, Normalizer.Form.NFC).map { WideBrackets[it] ?: it }.joinToString("")
    text = text.replace(Serial, "").ifBlank { text }
    text = spaced(text)
    text = withoutListNumber(text)
    text = facts.takeTags(text)
    text = facts.takeLooseTags(text).squeezed()
    val title = text.split(SubtitleBreak).map { articleFirst(it.squeezed()) }.filter { it.isNotEmpty() }.let { parts ->
        if (parts.size < 2) parts.joinToString("") else "${parts[0]}: ${parts.drop(1).joinToString(" - ")}"
    }
    return facts.toName(title.ifEmpty { name.trim() })
}

internal val SubtitleBreak = Regex("""\s+[-\u2013\u2014]\s+|\s*:\s+|_\s+""")

private val Ending = Regex("""\.(?=(?:[A-Za-z0-9]{1,5}|(?i:nutshell))$)[0-9]{0,2}[A-Za-z][A-Za-z0-9]*$""")
private val WideBrackets = mapOf('\uFF08' to '(', '\uFF09' to ')', '\uFF3B' to '[', '\uFF3D' to ']', '\u3000' to ' ')
private val Serial = Regex(
    """^(?:S[CL][UEPKA][SMDXN]|PAPX|PBPX|U[CL][UEJAK][SMB]|NP[UEJH][A-Z])[-_ ]?\d{3}\.?\d{2}[-_. ]+""", RegexOption.IGNORE_CASE,
)
private val InnerGroup = Regex("""\(([^()]*)\)|\[([^\[\]]*)\]|\{([^\{\}]*)\}""")
private val Gap = Regex("""\s+""")

private fun String.squeezed() = replace(Gap, " ").trim(' ', '-', ',', '_')

/** Names from systems that could not store spaces use underscores or dots. */
private fun spaced(text: String): String {
    if (text.any { it.isWhitespace() }) return text
    if ('_' in text) return text.replace('_', ' ')
    val words = text.replace(InnerGroup, "").split('.').filter { it.isNotEmpty() }
    // "S.T.A.L.K.E.R." is a name with dots, "Super.Mario.World" is not.
    if (words.size < 3 || words.count { it.length > 1 } * 2 <= words.size) return text
    var depth = 0
    return text.map { c ->
        if (c in "([{") depth++ else if (c in ")]}") depth--
        if (c == '.' && depth == 0) ' ' else c
    }.joinToString("")
}

private val ZeroNumber = Regex("""^0\d{2,3} - (?=\S)""")
private val FourNumber = Regex("""^\d{4} - (?=\S)""")
private val ShortRegion = Regex("""\([UEJWKFGSI]\)""")

/** Handheld collections number their files: "0037 - Title (U)". "007 - Title" is a title. */
private fun withoutListNumber(text: String): String = when {
    text.startsWith("007 ") -> text
    ZeroNumber.containsMatchIn(text) -> text.replaceFirst(ZeroNumber, "")
    ShortRegion.containsMatchIn(text) -> text.replaceFirst(FourNumber, "")
    else -> text
}

private const val ARTICLES = "The|An|A|Les|Le|La|L'|L\u2019|Der|Die|Das|Den|Det|Eine|Ein|El|Los|Las|Il|Lo|Gli|Os|As|O|De|Het|Een"
private val TrailingArticle = Regex("""^(.+),\s*($ARTICLES)$""", RegexOption.IGNORE_CASE)

private fun articleFirst(text: String): String {
    val (rest, article) = TrailingArticle.matchEntire(text)?.destructured ?: return text
    return if (article.endsWith("'") || article.endsWith("\u2019")) "$article$rest" else "$article $rest"
}

private val DateTag = Regex("""((?:19|20)\d{2})(?:-[\dx]{2}){0,2}""", RegexOption.IGNORE_CASE)
private val VagueDate = Regex("""(?:19|20)[\dx]{2}(?:-[\dx]{2}){0,2}""", RegexOption.IGNORE_CASE)
private val DiscTag = Regex("""(?:disc|disk|diskette|cd|dvd|umd)[ _-]*(\d{1,2}|[a-h])(?:\s*(?:of|/)\s*(\d{1,2}|[a-h]))?(?:\s.*)?""", RegexOption.IGNORE_CASE)
private val PartTag = Regex("""(?:side|tape|file)[ _-]*(?:\d{1,2}|[a-h])(?:\s.*)?""", RegexOption.IGNORE_CASE)
private val RevisionTag = Regex("""(?:rev(?:ision)?[ ._]?|v(?:er(?:sion)?)?[ ._]?(?=\d)|prg ?(?=\d))([0-9]+[0-9.]*[a-z]?|[a-z]{1,2})""", RegexOption.IGNORE_CASE)
private val TitlePart = Regex("""(?:part|vol\.?|volume|episode|chapter)\s*(?:\d+|[ivx]+)""", RegexOption.IGNORE_CASE)
private val LooseVersion = Regex("""\s+(?:v(\d+(?:\.\d+)+[a-z]?)|rev[ .]?(\d+|[a-c]))$""", RegexOption.IGNORE_CASE)
private val LooseDisc = Regex("""[\s,-]+(?:disc|disk|cd)\s?(\d{1,2})(?:\s*of\s*(\d{1,2}))?$""", RegexOption.IGNORE_CASE)
private val ListBreak = Regex("""\s*[,+/]\s*""")
private val LanguageTag = Regex("""([A-Za-z]{2})(?:-[A-Za-z]{2,4})?""")
private val LanguageCount = Regex("""M\d{1,2}""", RegexOption.IGNORE_CASE)

private val RegionNames = mapOf(
    "world" to Region.World, "usa" to Region.Usa, "us" to Region.Usa, "united states" to Region.Usa, "america" to Region.Usa,
    "north america" to Region.Usa, "europe" to Region.Europe, "japan" to Region.Japan, "australia" to Region.Australia,
    "new zealand" to Region.Australia, "asia" to Region.Asia, "brazil" to Region.Brazil, "canada" to Region.Canada,
    "china" to Region.China, "france" to Region.France, "germany" to Region.Germany, "hong kong" to Region.HongKong,
    "italy" to Region.Italy, "korea" to Region.Korea, "south korea" to Region.Korea, "netherlands" to Region.Netherlands,
    "portugal" to Region.Portugal, "russia" to Region.Russia, "scandinavia" to Region.Scandinavia,
    "denmark" to Region.Scandinavia, "norway" to Region.Scandinavia, "finland" to Region.Scandinavia,
    "spain" to Region.Spain, "sweden" to Region.Sweden, "taiwan" to Region.Taiwan,
    "uk" to Region.UnitedKingdom, "united kingdom" to Region.UnitedKingdom,
)

/** TOSEC writes countries in capitals and languages in small letters: (DE) is a country, (de) and (De) a language. */
private val CountryCodes = mapOf(
    "US" to Region.Usa, "EU" to Region.Europe, "JP" to Region.Japan, "GB" to Region.UnitedKingdom, "UK" to Region.UnitedKingdom,
    "DE" to Region.Germany, "FR" to Region.France, "ES" to Region.Spain, "IT" to Region.Italy, "AU" to Region.Australia,
    "BR" to Region.Brazil, "CA" to Region.Canada, "CN" to Region.China, "HK" to Region.HongKong, "KR" to Region.Korea,
    "NL" to Region.Netherlands, "PT" to Region.Portugal, "RU" to Region.Russia, "SE" to Region.Sweden, "TW" to Region.Taiwan,
    "AS" to Region.Asia, "DK" to Region.Scandinavia, "NO" to Region.Scandinavia, "FI" to Region.Scandinavia,
)

private val GoodLetters = mapOf(
    'U' to Region.Usa, 'E' to Region.Europe, 'J' to Region.Japan, 'W' to Region.World, 'F' to Region.France,
    'G' to Region.Germany, 'S' to Region.Spain, 'I' to Region.Italy, 'K' to Region.Korea, 'B' to Region.Brazil,
    'A' to Region.Australia, 'C' to Region.China, 'H' to Region.Netherlands,
)

private val Languages = setOf(
    "ar", "bg", "ca", "cs", "da", "de", "el", "en", "es", "et", "fi", "fr", "he", "hr", "hu", "it", "ja", "ko", "lt", "lv",
    "nl", "no", "pl", "pt", "ro", "ru", "sk", "sl", "sr", "sv", "th", "tr", "uk", "zh",
)

private val MarkWords = listOf(
    "beta" to NameMark.Beta, "alpha" to NameMark.Beta, "preview" to NameMark.Beta,
    "prototype" to NameMark.Prototype, "proto" to NameMark.Prototype,
    "demo" to NameMark.Demo, "sample" to NameMark.Demo, "kiosk" to NameMark.Demo, "trial" to NameMark.Demo,
    "unl" to NameMark.Unlicensed, "unlicensed" to NameMark.Unlicensed, "pirate" to NameMark.Pirate, "hack" to NameMark.Hack,
    "translated" to NameMark.Translation, "aftermarket" to NameMark.Homebrew, "homebrew" to NameMark.Homebrew,
    "pd" to NameMark.Homebrew, "bios" to NameMark.Bios, "alt" to NameMark.Alternate,
).map { (word, mark) -> Regex("""$word(?:[ -].*|\d*)""", RegexOption.IGNORE_CASE) to mark }

private val DumpTags = listOf(
    Regex("""T[+-].*|tr(?:\s.*)?""") to NameMark.Translation, Regex("""h(?:\d.*|[A-Z]\w*|\s.*)?""") to NameMark.Hack,
    Regex("""b\d*""") to NameMark.BadDump, Regex("""a\d*""") to NameMark.Alternate, Regex("""p\d*""") to NameMark.Pirate,
)

private class NameFacts {
    private val regions = linkedSetOf<Region>()
    private val languages = linkedSetOf<String>()
    private val marks = linkedSetOf<NameMark>()
    private var revision: String? = null
    private var disc: Int? = null
    private var discs: Int? = null
    private var year: Int? = null

    fun toName(title: String) = CleanName(title, regions, languages, revision, disc, discs, year, marks)

    /** Groups inside groups are taken first, so "(Rev 1 (Beta))" goes completely. */
    fun takeTags(start: String): String {
        var text = start
        while (true) {
            val group = InnerGroup.find(text) ?: return text
            val round = group.value[0] == '('
            val content = group.value.substring(1, group.value.length - 1).trim()
            val after = text.substring(group.range.last + 1)
            val isTag = if (round) read(content) else readDump(content)
            // Words in brackets with more title behind them belong to the title.
            val stays = round && !isTag && (TitlePart.matches(content) || after.replace(InnerGroup, "").any { it.isLetterOrDigit() })
            text = text.substring(0, group.range.first) + (if (stays) " $content " else " ") + after
        }
    }

    fun takeLooseTags(start: String): String {
        var text = start.trimEnd()
        LooseVersion.find(text)?.let {
            revision = revision ?: it.groupValues[1].ifEmpty { it.groupValues[2] }
            text = text.removeRange(it.range).trimEnd()
        }
        LooseDisc.find(text)?.takeIf { it.range.first > 0 }?.let {
            disc = disc ?: it.groupValues[1].toInt()
            discs = discs ?: it.groupValues[2].toIntOrNull()
            text = text.removeRange(it.range)
        }
        return text
    }

    private fun readDump(content: String): Boolean {
        if (!read(content)) DumpTags.firstOrNull { it.first.matches(content) }?.let { marks += it.second }
        return true
    }

    private fun read(content: String): Boolean {
        DateTag.matchEntire(content)?.let { year = year ?: it.groupValues[1].toInt(); return true }
        if (VagueDate.matches(content) || PartTag.matches(content) || LanguageCount.matches(content)) return true
        DiscTag.matchEntire(content)?.let {
            disc = disc ?: numberOf(it.groupValues[1])
            discs = discs ?: numberOf(it.groupValues[2])
            return true
        }
        RevisionTag.matchEntire(content)?.let { revision = revision ?: it.groupValues[1].uppercase(Locale.ROOT); return true }
        MarkWords.firstOrNull { it.first.matches(content) }?.let { marks += it.second; return true }
        return readPlaces(content)
    }

    private fun readPlaces(content: String): Boolean {
        val items = content.split(ListBreak).flatMap { item ->
            // TOSEC joins with a dash: (US-EU), (en-fr). "Pt-BR" is one language.
            val halves = item.split('-')
            if (halves.size > 1 && (halves.all { it in CountryCodes } || halves.all { it in Languages })) halves else listOf(item)
        }
        val foundRegions = mutableListOf<Region>()
        val foundLanguages = mutableListOf<String>()
        for (item in items) {
            val place = RegionNames[item.lowercase(Locale.ROOT)]?.takeUnless { item == "Uk" } ?: CountryCodes[item]
            val language = LanguageTag.matchEntire(item)?.groupValues?.get(1)?.lowercase(Locale.ROOT)?.takeIf { it in Languages }
            when {
                place != null -> foundRegions += place
                language != null -> foundLanguages += language
                items.size == 1 && item.length in 1..3 && item.all { it in GoodLetters } -> item.mapTo(foundRegions) { GoodLetters.getValue(it) }
                else -> return false
            }
        }
        regions += foundRegions
        languages += foundLanguages
        return true
    }

    private fun numberOf(text: String): Int? = when {
        text.isEmpty() -> null
        text[0].isDigit() -> text.toInt()
        else -> text[0].lowercaseChar() - 'a' + 1
    }
}