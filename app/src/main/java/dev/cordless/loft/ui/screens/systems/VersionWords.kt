package dev.cordless.loft.ui.screens.systems

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.LibraryHub
import dev.cordless.loft.R
import dev.cordless.loft.data.browse.VersionMark
import dev.cordless.loft.data.scrape.NameMark
import dev.cordless.loft.data.scrape.Region
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.util.Locale

/** "Disc 2, Japan": what tells a game apart from the others with its title. Null for the only one of its kind. */
internal fun List<VersionMark>.words(context: Context): String? = joinToString { mark ->
    when (mark) {
        is VersionMark.Disc -> context.getString(R.string.more_disc, mark.number)
        is VersionMark.Place -> regionName(context, mark.region)
        is VersionMark.Language -> Locale.forLanguageTag(mark.code).displayLanguage
        is VersionMark.Revision -> context.getString(R.string.more_revision, mark.name)
        is VersionMark.Kind -> context.getString(mark.mark.label)
        is VersionMark.Folder -> mark.name
        is VersionMark.Format -> mark.ending
    }
}.ifEmpty { null }

internal fun LibraryHub.versionWords(gameId: String, context: Context): String? = versions.value.of(gameId).words(context)

internal fun regionName(context: Context, region: Region): String = when (region) {
    Region.Usa -> context.getString(R.string.gp_usa)
    Region.UnitedKingdom -> context.getString(R.string.gp_uk)
    Region.HongKong -> context.getString(R.string.gp_hk)
    else -> region.name
}

@get:StringRes
private val NameMark.label: Int
    get() = when (this) {
        NameMark.Beta -> R.string.more_kind_beta
        NameMark.Prototype -> R.string.more_kind_prototype
        NameMark.Demo -> R.string.more_kind_demo
        NameMark.Unlicensed -> R.string.more_kind_unlicensed
        NameMark.Pirate -> R.string.more_kind_copy
        NameMark.Hack -> R.string.more_kind_hack
        NameMark.Translation -> R.string.more_kind_translated
        NameMark.Homebrew -> R.string.more_kind_homebrew
        NameMark.Bios -> R.string.more_kind_bios
        NameMark.BadDump -> R.string.more_kind_bad
        NameMark.Alternate -> R.string.more_kind_other
    }

/** A small plate in the corner of a cover, for games that would look the same without it. */
@Composable
internal fun BoxScope.VersionPlate(words: String, wide: Dp) = Box(
    Modifier.align(Alignment.BottomStart).padding(Space.x1).widthIn(max = wide - Space.x2 - Size.frame * 2).piece(Radius.sm, Lift.Low).padding(horizontal = Space.x2),
) { LoftText(words, Loft.type.label) }
