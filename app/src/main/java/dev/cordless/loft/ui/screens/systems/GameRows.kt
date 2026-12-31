package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.R
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.browse.collectionOf
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.OptionMark
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text

/** The orders a shelf can have. Null is the one it comes in, which is worth offering only where it is one of its own. */
internal fun sortsOf(systemId: String): List<GameSort?> = when {
    systemId == RECENT_GROUP -> listOf(null) + (GameSort.entries - GameSort.RecentlyPlayed)
    collectionOf(systemId) != null -> listOf(null) + GameSort.entries
    systemId == FAVOURITES_GROUP -> GameSort.entries - GameSort.FavouritesFirst
    else -> GameSort.entries
}

/** A shelf that only holds favorites, or only games that were played, has nothing left to choose there. */
internal fun showsOf(systemId: String): List<GameShow> = when (systemId) {
    FAVOURITES_GROUP -> GameShow.entries - GameShow.Favourites
    RECENT_GROUP -> GameShow.entries - GameShow.NeverPlayed
    else -> GameShow.entries
}

/** Which games of a shelf are on show, and in what order. Each shelf remembers its own. */
internal fun gameRows(systemId: String, state: LibraryState): List<RowItem> {
    val sorts = sortsOf(systemId)
    val shows = showsOf(systemId)
    val own = if (systemId == RECENT_GROUP) GameSort.RecentlyPlayed.label else R.string.more_sort_own
    val show = state.prefs.of(systemId).show
    val some = if (show == GameShow.All) text(R.string.more_show_about) else {
        text(R.string.more_show_some, state.games(systemId).size, state.entry(systemId)?.games.orEmpty().size)
    }
    return listOf(
        RowItem.Choice(
            "sort", text(R.string.systems_sort), text(R.string.more_sort_about), R.drawable.ic_sort_up,
            options = sorts.map { text(it?.label ?: own) },
            marks = sorts.map { OptionMark.Icon(it?.icon ?: if (systemId == RECENT_GROUP) R.drawable.ic_clock else R.drawable.ic_move) },
            selected = sorts.indexOf(state.prefs.sortOf(systemId)).coerceAtLeast(0), hue = BoxHues.Look, span = BoxSpan.Wide,
        ) { index -> state.edit { it.withSort(systemId, sorts[index]) } },
        RowItem.Choice(
            "show", text(R.string.more_show), some, R.drawable.ic_filter,
            options = shows.map { text(it.label) }, marks = shows.map { OptionMark.Icon(it.icon) },
            selected = shows.indexOf(show).coerceAtLeast(0), hue = BoxHues.Screen, span = BoxSpan.Wide,
        ) { index -> state.editSystem(systemId) { it.copy(show = shows[index]) } },
    )
}
