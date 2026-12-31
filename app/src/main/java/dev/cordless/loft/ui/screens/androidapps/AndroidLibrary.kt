package dev.cordless.loft.ui.screens.androidapps

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.data.catalog.InstalledKind
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.library.AppGame
import kotlinx.serialization.Serializable

@Serializable
internal enum class AppGroup { Apps, Games, Emulators }

@Serializable
internal data class AppChoice(val group: AppGroup? = null, val screen: LaunchPreference? = null)

/** Launcher components, not translated labels: a package may have multiple front doors. */
@Serializable
internal data class AppChoices(private val entries: Map<String, AppChoice> = emptyMap()) {
    operator fun get(key: String) = entries[key] ?: AppChoice()

    fun edit(key: String, change: (AppChoice) -> AppChoice): AppChoices {
        val next = change(get(key))
        return AppChoices(if (next == AppChoice()) entries - key else entries + (key to next))
    }

    fun group(apps: List<InstalledApp>, emulatorPackages: Set<String>) = apps.groupBy {
        get(it.key).group ?: it.detectedGroup(emulatorPackages)
    }
}

internal fun InstalledApp.detectedGroup(emulatorPackages: Set<String>) = when {
    ref.packageName in emulatorPackages -> AppGroup.Emulators
    isGame -> AppGroup.Games
    else -> AppGroup.Apps
}

/**
 * Which installed apps are listed as games, and under which system. What the player chose for an app wins. Emulators
 * and Loft itself are never games. A store's own system goes before the one for all games, so no game is listed twice.
 */
internal fun appGames(
    systems: List<SystemDef>, apps: List<InstalledApp>, choices: AppChoices, emulatorPackages: Set<String>, own: String,
): List<AppGame> {
    val loft = own.removeSuffix(DEV)
    val forGames = systems.firstOrNull { it.installedApps == InstalledKind.Games }
    return apps.mapNotNull { app ->
        val name = app.ref.packageName
        if (name in emulatorPackages || name.removeSuffix(DEV) == loft) return@mapNotNull null
        val chosen = choices[app.key].group
        val store = systems.firstOrNull { app.installer in it.appInstallers && name !in it.appInstallers }
        when {
            chosen != null && chosen != AppGroup.Games -> null
            store != null -> store
            chosen == AppGroup.Games || app.isGame -> forGames
            else -> null
        }?.let { AppGame(it.id, app.ref) }
    }
}

private const val DEV = ".dev"

internal data class AppCursor(val key: String? = null, val slot: Int = 0) {
    fun index(items: List<InstalledApp>): Int {
        if (items.isEmpty()) return -1
        val match = if (key == null) -1 else items.indexOfFirst { it.key == key }
        return if (match >= 0) match else slot.coerceIn(items.indices)
    }
}

/** Null means a real edge. LoftSession handles Down there, including in an empty group. */
internal fun gridStep(index: Int, count: Int, columns: Int, action: PadAction): Int? {
    if (index !in 0 until count || columns < 1) return null
    val column = index % columns
    return when (action) {
        PadAction.Left -> if (column > 0) index - 1 else null
        PadAction.Right -> if (column + 1 < columns && index + 1 < count) index + 1 else null
        PadAction.Up -> if (index >= columns) index - columns else null
        PadAction.Down -> if (index - column + columns < count) minOf(index + columns, count - 1) else null
        else -> null
    }
}
