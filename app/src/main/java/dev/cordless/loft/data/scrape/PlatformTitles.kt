package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.catalog.SystemDef

// SteamGridDB autocomplete supplies a title, not a console ID. Keep every word and generation number:
// game-name cleanup would discard qualifiers such as "(Tetris)" or rank a subtitle as a match.
internal fun String.platformKey() = lowercase().filter(Char::isLetterOrDigit)

internal fun SystemDef.artworkNames(): Set<String> {
    val maker = when (id) {
        "psx", "ps2", "ps3", "psp", "psvita" -> "Sony"
        "gc", "gb", "gba", "gbc", "wii", "wiiu", "virtualboy", "fds" -> "Nintendo"
        "megadrive", "mastersystem", "gamegear", "segacd", "sega32x", "saturn", "dreamcast" -> "Sega"
        "xbox360" -> "Microsoft"
        else -> ""
    }
    val names = buildSet {
        add(name)
        add("$name ($shortName)")
        if (shortName.any(Char::isLetter)) add(shortName)
        if (maker.isNotEmpty()) {
            add("$maker $name")
            add("$maker $name ($shortName)")
            add("$maker $shortName")
        }
        when (id) {
            "snes" -> addAll(listOf("Super Nintendo Entertainment System", "Super Famicom"))
            "nes" -> addAll(listOf("Famicom", "Nintendo Family Computer"))
            "megadrive" -> add("Sega Genesis")
            "segacd" -> add("Sega CD")
            "psx" -> addAll(listOf("PSX", "PlayStation 1", "Sony PlayStation 1"))
            "psvita" -> addAll(listOf("PS Vita", "Sony PS Vita"))
        }
    }
    return names.flatMapTo(mutableSetOf()) { label ->
        val key = label.platformKey()
        listOf(key, key + "console", key + "platform", key + "system")
    }
}