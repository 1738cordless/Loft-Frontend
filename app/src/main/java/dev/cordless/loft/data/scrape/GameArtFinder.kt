package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.library.LibraryGame

/** What came of looking for one game. */
sealed interface GameOutcome {
    /** [stored] is 0 when nothing was missing or nothing was found. */
    data class Done(val stored: Int, val needsReview: Boolean) : GameOutcome
    data class Failed(val source: ArtSource?, val problem: ScrapeProblem) : GameOutcome
}

/** Finds, chooses and stores the art of one game. A run does this for many, the match picker for one. */
class GameArtFinder(
    private val providers: List<ArtProvider>,
    private val cache: MediaCache,
    private val memory: ScrapeMemory,
    private val settings: () -> ScrapeSettings,
    private val hasher: FileHasher? = null,
    private val now: () -> Long = System::currentTimeMillis,
    /** True for a platform whose cards are nearer to a square than to a poster. */
    private val isSquare: (systemId: String) -> Boolean = { false },
) {
    /** The providers that could work now, or why none can. */
    suspend fun ready(): Answer<List<ArtProvider>> {
        if (!settings().isOn) return Answer.Failed(ScrapeProblem.Off)
        val blockers = providers.associateWith { it.blocker() }
        val ready = providers.filter { blockers[it] == null }
        if (ready.isNotEmpty()) return Answer.Found(ready)
        // The one the player can do something about is the one worth telling.
        val problem = ScrapeProblem.NeedsAccount.takeIf { it in blockers.values } ?: blockers.values.firstOrNull()
        return Answer.Failed(problem ?: ScrapeProblem.NeedsAccount)
    }

    fun missing(game: LibraryGame, kinds: Set<MediaKind>): Set<MediaKind> = kinds.filter { cache.find(game.id, it).let { had -> had == null || isMisfit(game, had) } }.toSet()

    /**
     * True for a cover from an earlier search that is a poster on a platform with square cards, and for a background that
     * is too small for a screen. They count as missing, so the next search puts a better one in their place. The
     * player's own pictures and files always fit.
     */
    private fun isMisfit(game: LibraryGame, media: CachedMedia): Boolean {
        if (media.isPlayers || media.source == ArtSource.Folder || media.width <= 0 || media.height <= 0) return false
        if (media.kind == MediaKind.Hero) {
            return cropLines(media.width, media.height) < SHARP_BACKGROUND && now() - (memory.state.value.noSharp[game.id] ?: return true) > LOOK_AGAIN_AFTER
        }
        if (media.kind != MediaKind.Cover || !isSquare(game.systemId)) return false
        if (media.width >= media.height * LEAST_SQUARE) return false
        return now() - (memory.state.value.noSquare[game.id] ?: return true) > LOOK_AGAIN_AFTER
    }

    /**
     * [onlyMissing] leaves what is there alone. [isAsked] is for a single game the player asked about: it also
     * looks again where nothing was found recently. The player's own pictures stay in every case.
     */
    suspend fun find(
        game: LibraryGame,
        kinds: Set<MediaKind>,
        onlyMissing: Boolean = true,
        isAsked: Boolean = false,
        startedAt: Long = now(),
    ): GameOutcome {
        val ready = when (val answer = ready()) {
            is Answer.Found -> answer.value
            is Answer.Failed -> return GameOutcome.Failed(null, answer.problem)
        }
        val wanted = kinds.filter { kind -> cache.find(game.id, kind).let { it == null || (!onlyMissing && !it.isPlayers) || isMisfit(game, it) } }.toMutableSet()
        var stored = 0
        var failure: GameOutcome.Failed? = null
        for (provider in ready) {
            val here = wanted.intersect(provider.kinds)
            if (here.isEmpty()) continue
            when (val answer = offers(provider, game, here, isAsked)) {
                is Answer.Failed -> {
                    val failed = GameOutcome.Failed(provider.source, answer.problem)
                    if (answer.problem.stopsRun) return failed
                    failure = failure ?: failed
                }
                is Answer.Found -> for ((kind, option) in answer.value) {
                    if (kind == MediaKind.Hero) {
                        val detail = cropLines(option.width, option.height)
                        val existing = cache.find(game.id, kind)
                        // Saved matches may omit dimensions. The cache checks the actual file before writing.
                        if (onlyMissing && existing != null && detail > 0 && cropLines(existing.width, existing.height) >= detail) {
                            if (detail in 1 until SHARP_BACKGROUND) memory.rememberNoSharp(game.id, now())
                            continue
                        }
                    }
                    when (val result = fetch(provider, game, option, onlyMissing)) {
                        is Answer.Found -> {
                            if (kind == MediaKind.Hero && cropLines(result.value.media.width, result.value.media.height) < SHARP_BACKGROUND) {
                                memory.rememberNoSharp(game.id, now())
                            }
                            wanted -= kind
                            stored++
                            // Art of this very run had to go again: the rest of the library will not fit either.
                            if (result.value.removed.any { it.addedAt >= startedAt }) return GameOutcome.Failed(null, ScrapeProblem.CacheFull)
                        }
                        is Answer.Failed -> if (result.problem.stopsRun) return GameOutcome.Failed(provider.source, result.problem)
                    }
                }
            }
        }
        if (failure != null && stored == 0) return failure
        return GameOutcome.Done(stored, game.id in memory.state.value.needsReview)
    }

    private suspend fun offers(
        provider: ArtProvider,
        game: LibraryGame,
        kinds: Set<MediaKind>,
        isAsked: Boolean,
    ): Answer<Map<MediaKind, MediaOption>> {
        val known = memory.state.value.match(game.id, provider.source)
        val regions = cleanName(game.title).regions
        val isStale = known?.certainty == Certainty.Unmatched && (isAsked || now() - known.at > LOOK_AGAIN_AFTER)
        if (known != null && !isStale) {
            val id = known.candidateId?.takeIf { known.certainty != Certainty.Unmatched } ?: return Answer.Found(emptyMap())
            return media(provider, id, game, kinds).then { Answer.Found(bestMedia(it, kinds, regions)) }
        }
        val verdict = when (val answer = judged(provider, game)) {
            is Answer.Found -> answer.value
            is Answer.Failed -> return answer
        }
        val chosen = verdict.chosen
        memory.remember(game.id, SavedMatch(provider.source, chosen?.id, chosen?.titles?.firstOrNull(), verdict.certainty, now()))
        if (chosen == null) return Answer.Found(emptyMap())
        // What an uncertain match says about a game would be presented as fact, so it waits for the player.
        if (verdict.certainty == Certainty.Sure) memory.addFacts(game.id, chosen.facts)
        val media = chosen.media?.let { Answer.Found(it) } ?: media(provider, chosen.id, game, kinds)
        return media.then { Answer.Found(bestMedia(it, kinds, regions)) }
    }

    /** Covers in the shape of the platform's cards. Where there are none a poster is better than nothing. */
    private suspend fun media(provider: ArtProvider, id: String, game: LibraryGame, kinds: Set<MediaKind>): Answer<List<MediaOption>> {
        if (MediaKind.Cover !in kinds || !isSquare(game.systemId)) return provider.media(id, kinds)
        return provider.media(id, kinds, square = true).then { found ->
            if (found.any { it.kind == MediaKind.Cover }) return@then Answer.Found(found)
            memory.rememberNoSquare(game.id, now())
            // A poster that is there already is as good as another one.
            if (cache.find(game.id, MediaKind.Cover) != null) Answer.Found(found)
            else provider.media(id, setOf(MediaKind.Cover)).then { Answer.Found(found + it) }
        }
    }

    private suspend fun judged(provider: ArtProvider, game: LibraryGame): Answer<Verdict> {
        val allowed = settings()
        val mayHash = allowed.mayShareFileHash && allowed.mayShareFileSize && provider.source == ArtSource.ScreenScraper
        val query = GameQuery(game, if (mayHash) hasher?.hash(game) else null)
        return provider.search(query).then { Answer.Found(judge(query, it)) }
    }

    private suspend fun fetch(provider: ArtProvider, game: LibraryGame, option: MediaOption, onlyMissing: Boolean): Answer<PutResult.Stored> =
        provider.download(option).then { content ->
            when (val result = cache.put(game.id, game.systemId, option.kind, content, provider.source, upgradeOnly = onlyMissing)) {
                is PutResult.Stored -> Answer.Found(result)
                PutResult.NoSpace -> Answer.Failed(ScrapeProblem.NoSpace)
                else -> Answer.Failed(ScrapeProblem.BadAnswer)
            }
        }

    /** For the match picker: everything each provider offers, best first. */
    suspend fun candidates(game: LibraryGame): Answer<List<Scored>> = ready().then { ready ->
        val answers = ready.map { judged(it, game) }
        val found = answers.filterIsInstance<Answer.Found<Verdict>>().flatMap { it.value.ranked }.sortedByDescending { it.score }
        answers.firstNotNullOfOrNull { it as? Answer.Failed }?.takeIf { found.isEmpty() } ?: Answer.Found(found)
    }

    /** The player's pick. It is remembered first, so it holds even when fetching its art fails. */
    suspend fun choose(game: LibraryGame, candidate: Candidate, kinds: Set<MediaKind>): GameOutcome {
        memory.addFacts(game.id, candidate.facts, first = true)
        memory.rememberPlayers(game.id, SavedMatch(candidate.source, candidate.id, candidate.titles.firstOrNull(), Certainty.Player, now()))
        return find(game, kinds, onlyMissing = false, isAsked = true)
    }

    /** The player says none of a provider's games is this one. */
    suspend fun chooseNone(game: LibraryGame, source: ArtSource) =
        memory.rememberPlayers(game.id, SavedMatch(source, null, null, Certainty.Player, now()))

    private companion object {
        /** Asking again and again for games a provider does not know uses up a separate, small allowance. */
        private const val LEAST_SQUARE = 0.85f

        const val LOOK_AGAIN_AFTER = 30L * 24 * 60 * 60 * 1000
    }
}
