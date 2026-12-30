package dev.cordless.loft.data.catalog

data class Game(val id: String, val systemId: String, val title: String)

data class SystemEntry(val system: SystemDef, val games: List<Game>, val isSample: Boolean)
