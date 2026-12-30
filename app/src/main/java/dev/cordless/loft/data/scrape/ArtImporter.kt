package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class ImportResult(val stored: Int, val skipped: Int, val failed: Int, val problem: ScrapeProblem? = null)

/**
 * Copies art the player already has into Loft's own storage, without any network. Only gaps are filled unless
 * [import] is told to replace, and pictures the player chose stay either way.
 */
class ArtImporter(private val tree: FolderTree, private val cache: MediaCache, private val memory: ScrapeMemory) {
    suspend fun import(found: FoundCollection, replace: Boolean = false, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): ImportResult {
        var stored = 0
        var skipped = 0
        var failed = 0
        var problem: ScrapeProblem? = null
        var since = Long.MAX_VALUE
        found.facts.forEach { (gameId, facts) -> memory.addFacts(gameId, facts) }
        try {
            for ((place, art) in found.art.withIndex()) {
                currentCoroutineContext().ensureActive()
                onProgress(place, found.art.size)
                val known = cache.find(art.gameId, art.kind)
                if (known != null && (!replace || known.isPlayers)) {
                    skipped++
                    continue
                }
                val content = try {
                    tree.read(art.file.id, art.kind.mostBytes)
                } catch (e: StorageException) {
                    if (e.problem == StorageProblem.AccessLost) throw e
                    failed++
                    continue
                }
                when (val result = cache.put(art.gameId, art.systemId, art.kind, content, ArtSource.Folder)) {
                    is PutResult.Stored -> {
                        stored++
                        since = minOf(since, result.media.addedAt)
                        // Pushing out what this import just brought means the rest will not fit either.
                        if (result.removed.any { it.addedAt >= since }) problem = ScrapeProblem.CacheFull
                    }
                    PutResult.KeptPlayers -> skipped++
                    PutResult.NotMedia, PutResult.TooSmall -> failed++
                    PutResult.NoSpace -> problem = ScrapeProblem.NoSpace
                }
                if (problem != null) break
            }
        } finally {
            cache.flush()
            memory.flush()
        }
        if (problem == null) onProgress(found.art.size, found.art.size)
        return ImportResult(stored, skipped, failed, problem)
    }
}
