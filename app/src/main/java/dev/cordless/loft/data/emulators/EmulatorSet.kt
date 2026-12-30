package dev.cordless.loft.data.emulators

/** An emulator, or one core of an emulator that has them. [ref] is what gets saved and what systems.json lists. */
data class EmulatorOption(val emulator: EmulatorDef, val core: CoreDef? = null, val isTrusted: Boolean = true) {
    val ref: String get() = if (core == null) emulator.id else "${emulator.id}:${core.id}"
    val systems: List<String> get() = core?.systems ?: emulator.systems
    val extensions: List<String> get() = core?.extensions ?: emulator.extensions

    fun supports(systemId: String) = systemId in systems

    /** When the endings are not known the emulator has to find out by itself. */
    fun opens(extension: String) = extensions.isEmpty() || extension in extensions
}

/** The bundled emulators with the player's own on top. */
class EmulatorSet(bundled: List<EmulatorDef>, own: List<EmulatorDef> = emptyList()) {
    private val ownById = own.associateBy { it.id }

    /** An own entry takes the place of the bundled one with the same id. New ones come last. */
    val emulators: List<EmulatorDef> =
        bundled.map { ownById[it.id] ?: it } + own.filter { entry -> bundled.none { it.id == entry.id } }

    /** Every option, in catalog order. What the player wrote down is as good as checked: they chose it. */
    val options: List<EmulatorOption> = emulators.flatMap { emulator ->
        val isTrusted = emulator.status != EvidenceStatus.Unverified || emulator.id in ownById
        if (emulator.cores.isEmpty()) {
            listOf(EmulatorOption(emulator, isTrusted = isTrusted))
        } else {
            emulator.cores.map { EmulatorOption(emulator, it, isTrusted) }
        }
    }

    val packages: List<String> = emulators.flatMap { it.packages }.distinct()

    private val byRef = options.associateBy { it.ref }

    /** Null when the catalog no longer has it. */
    fun option(ref: String): EmulatorOption? = byRef[ref]

    /** [preferred] is the order systems.json asks for. The rest follow, so a missing entry there hides nothing. */
    fun optionsFor(systemId: String, preferred: List<String> = emptyList()): List<EmulatorOption> {
        val all = options.filter { it.supports(systemId) }
        val first = preferred.mapNotNull(::option).filter { it.supports(systemId) }
        return (first + all).distinctBy { it.ref }
    }
}

/** [problems] are about the player's own file or the fetched one, which is then left out as a whole. They are for the debug screen. */
data class LoadedEmulators(val set: EmulatorSet, val catalogVersion: String?, val problems: List<String> = emptyList())

/** True when [version] is later than [than], number by number. Anything that is not a version is never newer. */
fun isNewerList(version: String, than: String): Boolean {
    fun numbers(text: String): List<Int>? = text.split('.').map { it.toIntOrNull() ?: return null }
    val new = numbers(version) ?: return false
    val old = numbers(than) ?: return true
    val place = (0 until maxOf(new.size, old.size)).firstOrNull { (new.getOrNull(it) ?: 0) != (old.getOrNull(it) ?: 0) } ?: return false
    return (new.getOrNull(place) ?: 0) > (old.getOrNull(place) ?: 0)
}

/**
 * [own] is the player's file and [fetched] the last list from Loft's project, or null when there is none. The
 * fetched one is only used while it is newer than the bundled one, so an update of Loft can overtake it.
 */
fun loadEmulators(bundled: String, own: String?, fetched: String? = null): LoadedEmulators {
    val problems = mutableListOf<String>()
    fun read(text: String, isOverride: Boolean): EmulatorCatalog? =
        when (val result = EmulatorCatalogParser.parse(text, isOverride)) {
            is EmulatorCatalogResult.Valid -> result.catalog
            is EmulatorCatalogResult.Rejected -> {
                problems += result.reasons
                null
            }
        }

    val shipped = read(bundled, isOverride = false)
    val newer = fetched?.let { read(it, isOverride = false) }
        ?.takeIf { shipped == null || isNewerList(it.catalogVersion, shipped.catalogVersion) }
    val base = newer ?: shipped
    val extra = own?.let { read(it, isOverride = true) }
    return LoadedEmulators(
        EmulatorSet(base?.emulators.orEmpty(), extra?.emulators.orEmpty()), base?.catalogVersion, problems,
    )
}
