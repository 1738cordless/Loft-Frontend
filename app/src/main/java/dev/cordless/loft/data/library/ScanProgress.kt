package dev.cordless.loft.data.library

/** How far a scan has come. */
data class ScanProgress(
    val folders: Int = 0,
    val files: Int = 0,
    val games: Int = 0,
    val systemId: String? = null,
    /** System folders that are read to the end, and how many have something in them. The total is 0 until that is known. */
    val systemsDone: Int = 0,
    val systemsTotal: Int = 0,
    /** Moves more evenly than the count of systems, because one system can be larger than all others together. */
    val measured: Float? = null,
    /** Which of several chosen folders is being read, from 0, and how many platforms were in the ones before. */
    val part: Int = 0,
    val parts: Int = 1,
    val systemsBefore: Int = 0,
) {
    /** 0 to 1 and never less than before, or null while it is still finding out how much there is. */
    val share: Float?
        get() {
            val here = measured ?: if (systemsTotal > 0) systemsDone.toFloat() / systemsTotal else null
            return if (parts == 1) here else ((here ?: 0f) + part) / parts
        }
}

/** How much of one system folder is known to be there, and how much of that is read. Counts folders and lists. */
internal class WorkCount {
    var known = 0
    var done = 0
    var isFinished = false

    /** How large it looked when all systems were found. */
    var weight = 1
    val share get() = if (isFinished) 1f else if (known == 0) 0f else done.toFloat() / known
}

/** Passes progress on, but not more often than an eye can follow. */
internal class ScanMeter(private val everyMillis: Long, private val clock: () -> Long, private val onProgress: (ScanProgress) -> Unit) {
    private var progress = ScanProgress()
    private var systems: List<WorkCount>? = null
    private var isShown = false
    private var shownAt = 0L

    /** All systems are found, so from here on there is a total. */
    fun begin(work: List<WorkCount>) {
        work.forEach { it.weight = maxOf(1, it.known) }
        systems = work
        update()
    }

    fun update(change: ScanProgress.() -> ScanProgress = { this }) {
        progress = progress.change()
        val now = clock()
        if (!isShown || now - shownAt >= everyMillis) show(now)
    }

    /** The last word, whatever the time. */
    fun end(games: Int) {
        progress = progress.copy(games = games, systemId = null)
        show(clock())
    }

    private fun show(now: Long) {
        systems?.takeIf { it.isNotEmpty() }?.let { work ->
            val measured = work.sumOf { (it.weight * it.share).toDouble() } / work.sumOf { it.weight }
            progress = progress.copy(
                systemsDone = work.count { it.isFinished }, systemsTotal = work.size,
                // More work can turn up inside a system. The bar waits then, and does not go back.
                measured = maxOf(progress.measured ?: 0f, measured.toFloat().coerceIn(0f, 1f)),
            )
        }
        isShown = true
        shownAt = now
        onProgress(progress)
    }
}
