package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.scrape.GameFacts
import dev.cordless.loft.data.scrape.releaseDay
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.playtime.timeText
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Never promote file tags, tentative art matches or the player's display name to catalog facts. */
internal class RomInfo(facts: GameFacts, locale: Locale) {
    val description = facts.description?.trim()?.ifEmpty { null }
    val release = facts.releaseDay?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        ?: facts.year?.takeIf { it in 1950..2100 }?.toString()
    val genre = facts.genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString().ifEmpty { null }
    private val rating = facts.rating?.takeIf { it in 0.0..1.0 }?.let {
        NumberFormat.getPercentInstance(locale).apply { maximumFractionDigits = 1 }.format(it)
    }
    val details = listOf(
        R.string.rom_info_developer to facts.developer,
        R.string.rom_info_publisher to facts.publisher,
        R.string.rom_info_subgenre to facts.subgenre,
        R.string.rom_info_players to facts.players,
        R.string.rom_info_rating to rating,
    ).mapNotNull { (label, value) -> value?.trim()?.takeIf { it.isNotEmpty() }?.let { label to it } }

    // One quiet line for gaps, rather than a grid full of identical placeholders.
    val missing = buildList {
        if (release == null) add(R.string.rom_info_release)
        if (facts.developer.isNullOrBlank()) add(R.string.rom_info_developer)
        if (genre == null) add(R.string.rom_info_genre)
        if (facts.subgenre.isNullOrBlank()) add(R.string.rom_info_subgenre)
        if (rating == null) add(R.string.rom_info_rating)
    }
}

/** A session interrupted by a reboot may count as a play without a measurable duration. */
internal fun romPlaytime(play: GamePlay) = when {
    play.played > 0 -> timeText(play.played)
    play.times > 0 -> text(R.string.rom_info_unknown_time)
    else -> null
}

internal fun romInfoInput(event: PadEvent, scroll: (PadEvent) -> PadResult, edit: () -> PadResult): PadResult {
    if (event.action == PadAction.Open) return if (event.isRepeat) PadResult.Quiet else edit()
    val result = scroll(event)
    val edge = result == PadResult.Edge || (result == PadResult.Ignored && event.action.isDirection)
    return if (!edge) result else if (event.isRepeat) PadResult.Quiet else PadResult.Edge
}