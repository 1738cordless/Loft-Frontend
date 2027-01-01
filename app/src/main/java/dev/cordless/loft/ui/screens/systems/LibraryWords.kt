package dev.cordless.loft.ui.screens.systems

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.SystemMark

/** The words for every choice, kept apart so the choices themselves stay free of Android. */
@get:StringRes
internal val LibraryView.label: Int
    get() = when (this) {
        LibraryView.Carousel -> R.string.systems_view_carousel
        LibraryView.Cross -> R.string.systems_view_cross
        LibraryView.Grid -> R.string.systems_view_grid
    }

internal val LibraryView.icon: Int
    get() = when (this) {
        LibraryView.Carousel -> R.drawable.ic_carousel
        LibraryView.Cross -> R.drawable.ic_xmb
        LibraryView.Grid -> R.drawable.ic_grid
    }

@get:StringRes
internal val CoverGap.label: Int
    get() = when (this) {
        CoverGap.Close -> R.string.systems_gap_close
        CoverGap.Normal -> R.string.systems_gap_normal
        CoverGap.Wide -> R.string.systems_gap_wide
    }

@get:StringRes
internal val SystemSort.label: Int
    get() = when (this) {
        SystemSort.Maker -> R.string.systems_sort_maker
        SystemSort.Name -> R.string.systems_sort_name
        SystemSort.MostGames -> R.string.systems_sort_most
    }

@get:StringRes
internal val GameSort.label: Int
    get() = when (this) {
        GameSort.Name -> R.string.systems_sort_name
        GameSort.NameReversed -> R.string.systems_sort_name_reversed
        GameSort.FavouritesFirst -> R.string.systems_sort_favourites
        GameSort.RecentlyPlayed -> R.string.more_sort_played
        GameSort.MostPlayed -> R.string.more_sort_most_played
        GameSort.RecentlyAdded -> R.string.more_sort_added
    }

internal val GameSort.icon: Int
    @DrawableRes get() = when (this) {
        GameSort.Name -> R.drawable.ic_sort_up
        GameSort.NameReversed -> R.drawable.ic_sort_down
        GameSort.FavouritesFirst -> R.drawable.ic_star
        GameSort.RecentlyPlayed -> R.drawable.ic_clock
        GameSort.MostPlayed -> R.drawable.ic_gauge
        GameSort.RecentlyAdded -> R.drawable.ic_plus
    }

@get:StringRes
internal val GameShow.label: Int
    get() = when (this) {
        GameShow.All -> R.string.more_show_all
        GameShow.Favourites -> R.string.group_favourites
        GameShow.NeverPlayed -> R.string.more_show_unplayed
        GameShow.Versions -> R.string.more_show_versions
    }

/** One line for a shelf on which nothing is left to show. */
@get:StringRes
internal val GameShow.emptyLine: Int
    get() = when (this) {
        GameShow.All -> R.string.systems_no_games
        GameShow.Favourites -> R.string.more_none_favourite
        GameShow.NeverPlayed -> R.string.more_none_unplayed
        GameShow.Versions -> R.string.more_none_versions
    }

internal val GameShow.icon: Int
    @DrawableRes get() = when (this) {
        GameShow.All -> R.drawable.ic_filter
        GameShow.Favourites -> R.drawable.ic_star
        GameShow.NeverPlayed -> R.drawable.ic_disc
        GameShow.Versions -> R.drawable.ic_versions
    }

@get:StringRes
internal val ArtKind.label: Int
    get() = when (this) {
        ArtKind.Cover -> R.string.systems_art_cover
        ArtKind.Background -> R.string.systems_art_background
        ArtKind.Logo -> R.string.systems_art_logo
        ArtKind.Screenshot -> R.string.systems_art_screenshot
        ArtKind.Icon -> R.string.find_icons
    }

@get:StringRes
internal val ArtKind.about: Int
    get() = when (this) {
        ArtKind.Cover -> R.string.systems_art_cover_about
        ArtKind.Background -> R.string.systems_art_background_about
        ArtKind.Logo -> R.string.systems_art_logo_about
        ArtKind.Icon -> R.string.find_icons_help
        ArtKind.Screenshot -> R.string.systems_art_screenshot_about
    }

@get:StringRes
internal val PlatformScreen.label: Int
    get() = when (this) {
        PlatformScreen.Ask -> R.string.systems_play_ask
        PlatformScreen.Top -> R.string.systems_play_top
        PlatformScreen.Bottom -> R.string.systems_play_bottom
        PlatformScreen.Emulator -> R.string.systems_play_emulator
    }

/** The same choice as a fact, for the stage. */
@get:StringRes
internal val PlatformScreen.fact: Int
    get() = when (this) {
        PlatformScreen.Ask -> R.string.systems_fact_ask
        PlatformScreen.Top -> R.string.systems_fact_top
        PlatformScreen.Bottom -> R.string.systems_fact_bottom
        PlatformScreen.Emulator -> R.string.systems_fact_emulator
    }

internal val SystemMark.label: Int
    @StringRes get() = when (this) {
        SystemMark.Controller -> R.string.systems_mark_controller
        SystemMark.Disc -> R.string.systems_mark_disc
        SystemMark.Handheld -> R.string.systems_mark_handheld
        SystemMark.Star -> R.string.systems_favourite
        SystemMark.Clock -> R.string.group_recent
        SystemMark.Shelf -> R.string.group_kind
    }

internal val ArtKind.icon: Int
    @DrawableRes get() = when (this) {
        ArtKind.Cover -> R.drawable.ic_art
        ArtKind.Background -> R.drawable.ic_image
        ArtKind.Logo -> R.drawable.ic_rename
        ArtKind.Icon -> R.drawable.ic_app
        ArtKind.Screenshot -> R.drawable.ic_monitor
    }

internal val CoverShape.label: Int
    @StringRes get() = when (this) {
        CoverShape.Box -> R.string.shape_box
        CoverShape.Square -> R.string.shape_square
        CoverShape.Poster -> R.string.shape_poster
        CoverShape.Portrait -> R.string.shape_portrait
        CoverShape.Landscape -> R.string.shape_landscape
        CoverShape.Wide -> R.string.shape_wide
    }
