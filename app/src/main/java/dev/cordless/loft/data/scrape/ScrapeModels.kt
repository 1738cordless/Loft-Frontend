package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.library.LibraryGame
import kotlinx.serialization.Serializable

/** [folder] is the name in Loft's own storage. [longestSide] is what a picture is made to fit, 0 when it is not a picture. */
@Serializable
enum class MediaKind(val folder: String, val longestSide: Int, val mostBytes: Int, val leastSide: Int = 0) {
    Cover("cover", 1024, MOST_PICTURE, 200),
    Icon("icon", 512, MOST_PICTURE, 32),
    BackCover("back", 1024, MOST_PICTURE, 200),
    Box3d("box3d", 1024, MOST_PICTURE, 200),
    Screenshot("screenshot", 3840, MOST_PICTURE),
    TitleScreen("title", 1024, MOST_PICTURE),
    Logo("logo", 1024, MOST_PICTURE),
    Hero("hero", 3840, MOST_PICTURE, 200),
    Video("video", 0, 32 * MB),
    Manual("manual", 0, 32 * MB),
    ;

    val isPicture get() = longestSide > 0
}

private const val MB = 1024 * 1024
private const val MOST_PICTURE = 20 * MB

@Serializable
enum class ArtSource { SteamGridDb, ScreenScraper, Folder, Player, Unknown, IiDb }

/** What is known about a game besides its pictures. */
@Serializable
data class GameFacts(
    val title: String? = null,
    val description: String? = null,
    val year: Int? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val genres: List<String> = emptyList(),
    val players: String? = null,
    /** ISO calendar date, absent for year-only records and older saved matches. */
    val releaseDate: String? = null,
    val subgenre: String? = null,
    /** A gamelist score from zero to one, not the certainty of the artwork match. */
    val rating: Double? = null,
) {
    val isEmpty get() = this == GameFacts()

    /** Keeps what is here and only fills the gaps. */
    fun filledFrom(other: GameFacts) = GameFacts(
        title ?: other.title, description ?: other.description, year ?: other.year, developer ?: other.developer,
        publisher ?: other.publisher, genres.ifEmpty { other.genres }, players ?: other.players,
        releaseDate ?: other.releaseDate?.takeIf { year == null || year == other.year },
        subgenre ?: other.subgenre, rating ?: other.rating,
    )

    companion object {
        const val LONGEST_TEXT = 4000
    }
}

/** A fingerprint of a game file. Only made and sent when the player allows both of [ScrapeSettings]' file switches. */
data class FileHash(val crc32: String, val md5: String, val sha1: String, val size: Long)

/**
 * What a provider is asked for. It is built from the cleaned name, so a file name, folder or address can't
 * get into a request by mistake. [name]'s regions and year stay on the device; they only help to compare.
 */
class GameQuery(val name: CleanName, val systemId: String, val hash: FileHash? = null) {
    constructor(game: LibraryGame, hash: FileHash? = null) : this(cleanName(game.title), game.systemId, hash)
}

/** A game as a provider knows it. */
data class Candidate(
    val source: ArtSource,
    val id: String,
    val titles: List<String>,
    /** Null when the provider does not say which system it is for. */
    val isSameSystem: Boolean?,
    val year: Int? = null,
    val regions: Set<Region> = emptySet(),
    val facts: GameFacts = GameFacts(),
    /** Null when it has to be asked for separately. */
    val media: List<MediaOption>? = null,
    /** Found by the file itself instead of its name. */
    val isByHash: Boolean = false,
)

/** One picture, video or manual a provider offers. [address] never holds an account or a key. */
data class MediaOption(
    val source: ArtSource,
    val kind: MediaKind,
    val address: String,
    /** Null when it is for every region. */
    val region: Region? = null,
    val width: Int = 0,
    val height: Int = 0,
    /** Lower is better, as the provider orders them. */
    val rank: Int = 0,
    val thumbnail: String? = null,
)

/**
 * What the player decides about looking for art. The player's own key is what turns it on: without one, no provider
 * is asked anything. [isOn] only stops it for a while without losing the key.
 */
@Serializable
data class ScrapeSettings(
    val isOn: Boolean = true,
    val mayUseMobileData: Boolean = false,
    val mayShareFileHash: Boolean = false,
    /** ScreenScraper wants the size with every fingerprint, so without this one the fingerprint is not used either. */
    val mayShareFileSize: Boolean = false,
    val kinds: Set<MediaKind> = setOf(MediaKind.Cover, MediaKind.Hero, MediaKind.Logo),
)

enum class ScrapeProblem {
    /** The player has stopped it. */
    Off,

    /** The player has not entered an account or key. */
    NeedsAccount,

    /** Loft itself has not been approved by this provider yet. The player can't fix that. */
    NotAvailable,
    AccountRefused,
    AppRefused,
    Offline,
    TimedOut,
    NotSecure,
    Busy,
    QuotaReached,

    /** The daily allowance for games the provider does not know is used up. */
    TooManyUnknown,
    ServiceClosed,
    NotFound,
    WrongAddress,
    TooLarge,
    BadAnswer,
    ServerTrouble,
    NoSpace,

    /** The library's art does not fit in the space the player gave it. */
    CacheFull,
    ;

    /** The next game would meet the same problem, so a run stops and keeps its place. */
    val stopsRun get() = this !in setOf(TimedOut, NotFound, WrongAddress, TooLarge, BadAnswer, ServerTrouble)
}

sealed interface Answer<out T> {
    data class Found<T>(val value: T) : Answer<T>
    data class Failed(val problem: ScrapeProblem) : Answer<Nothing>
}

internal inline fun <T, R> Answer<T>.then(change: (T) -> Answer<R>): Answer<R> = when (this) {
    is Answer.Found -> change(value)
    is Answer.Failed -> this
}

/** A place to look for art. Implementations never throw anything but cancellation. */
interface ArtProvider {
    val source: ArtSource
    val kinds: Set<MediaKind>

    /** Null when it can be used, otherwise why not. Makes no request. */
    suspend fun blocker(): ScrapeProblem?
    suspend fun search(query: GameQuery): Answer<List<Candidate>>
    /** [square] asks for covers that fit a tile, for a platform rather than a game. */
    suspend fun media(candidateId: String, kinds: Set<MediaKind>, square: Boolean = false): Answer<List<MediaOption>>
    suspend fun download(option: MediaOption): Answer<ByteArray>
}

/** A key or password. It can't end up in a log or an error by accident. */
class Secret(private val value: String) {
    fun reveal(): String = value
    val isBlank get() = value.isBlank()
    override fun toString() = "(hidden)"
}

class ScreenScraperAccount(val user: Secret, val password: Secret)

/** What ScreenScraper gives to a program it has approved. Loft has none yet. */
class ScreenScraperApp(val id: Secret, val password: Secret, val name: String)

/** The player's own accounts. Loft has none built in. */
interface ScrapeAccounts {
    suspend fun steamGridDbKey(): Secret?
    suspend fun iiDbKey(): Secret? = null
    suspend fun screenScraper(): ScreenScraperAccount?
}