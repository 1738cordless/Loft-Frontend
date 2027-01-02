package dev.cordless.loft.data.scrape

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Gamelists often write YYYYMMDDT000000. Preserve the day without applying a device time zone. */
internal fun releaseDayOf(value: String): LocalDate? {
    val day = value.substringBefore('T')
    val format = when (day.length) {
        8 -> DateTimeFormatter.BASIC_ISO_DATE
        10 -> DateTimeFormatter.ISO_LOCAL_DATE
        else -> return null
    }
    return try {
        LocalDate.parse(day, format).takeIf { it.year in 1950..2100 }
    } catch (_: DateTimeParseException) {
        null
    }
}

internal val GameFacts.releaseDay: LocalDate?
    get() = releaseDate?.let(::releaseDayOf)?.takeIf { year == null || it.year == year }