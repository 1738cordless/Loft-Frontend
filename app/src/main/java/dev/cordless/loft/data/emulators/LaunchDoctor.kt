package dev.cordless.loft.data.emulators

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Why a game did not start. [id] is what the interface looks its words up by. */
@Serializable
enum class LaunchProblem(val id: String) {
    @SerialName("not_installed") NotInstalled("not_installed"),

    /** The emulator is there, but Android finds nothing in it that takes this launch. It was probably updated. */
    @SerialName("activity_missing") ActivityMissing("activity_missing"),
    @SerialName("file_type_unsupported") FileTypeUnsupported("file_type_unsupported"),

    /** It can only open files by their path, and Loft only has an address. */
    @SerialName("needs_file_path") NeedsFilePath("needs_file_path"),

    /** The emulator wants to be told which game it is, and the file does not say. */
    @SerialName("no_game_id") NoGameId("no_game_id"),

    /** Loft may no longer read the folder. */
    @SerialName("no_access") NoAccess("no_access"),
    @SerialName("file_missing") FileMissing("file_missing"),

    /** A disc or track of the game is missing. */
    @SerialName("incomplete_set") IncompleteSet("incomplete_set"),

    /** Android would not open it, or not on that screen. */
    @SerialName("refused") Refused("refused"),
    @SerialName("closed_at_once") ClosedAtOnce("closed_at_once"),
}

/** Something to offer the player. [id] is what the interface looks its words up by. */
enum class LaunchFix(val id: String) {
    GetEmulator("get_emulator"),
    PickEmulator("pick_emulator"),
    CheckForUpdates("check_for_updates"),
    ShowFileTypes("show_file_types"),
    PickFolderAgain("pick_folder_again"),
    ScanAgain("scan_again"),
    TryAnyway("try_anyway"),
    TryOtherScreen("try_other_screen"),
    OpenLaunchLog("open_launch_log"),
}

/** An emulator that would open the game once it is installed. [officialSource] is only ever an official page. */
data class MissingEmulator(val id: String, val name: String, val officialSource: String)

/** What to tell the player. The file name is left to the caller, who has the game. */
data class LaunchDiagnosis(
    val problem: LaunchProblem,
    val fixes: List<LaunchFix>,
    /** The emulator this is about. When none is installed it is the one to get first. */
    val emulatorName: String? = null,
    /** Only an official page. */
    val officialSource: String? = null,
    /** The endings the emulator does open, for "Show file types". */
    val supportedExtensions: List<String> = emptyList(),
    /** What could be installed for this game, the best one first. */
    val missing: List<MissingEmulator> = emptyList(),
)

/** [option] is the emulator that was tried or picked. Without one, the first of [missing] is named. */
fun diagnose(
    problem: LaunchProblem,
    option: EmulatorOption? = null,
    hasOthers: Boolean = false,
    missing: List<EmulatorOption> = emptyList(),
): LaunchDiagnosis {
    val pick = if (hasOthers) listOf(LaunchFix.PickEmulator) else emptyList()
    val fixes = when (problem) {
        LaunchProblem.NotInstalled -> listOf(LaunchFix.GetEmulator) + pick
        LaunchProblem.ActivityMissing -> listOf(LaunchFix.CheckForUpdates) + pick
        LaunchProblem.FileTypeUnsupported -> when {
            option != null -> listOf(LaunchFix.ShowFileTypes) + pick
            missing.isNotEmpty() -> listOf(LaunchFix.GetEmulator)
            else -> emptyList()
        }
        LaunchProblem.NeedsFilePath, LaunchProblem.NoGameId -> pick
        LaunchProblem.NoAccess -> listOf(LaunchFix.PickFolderAgain)
        LaunchProblem.FileMissing -> listOf(LaunchFix.ScanAgain, LaunchFix.PickFolderAgain)
        LaunchProblem.IncompleteSet -> listOf(LaunchFix.ScanAgain, LaunchFix.TryAnyway)
        LaunchProblem.Refused -> listOf(LaunchFix.TryOtherScreen) + pick + LaunchFix.OpenLaunchLog
        LaunchProblem.ClosedAtOnce -> listOf(LaunchFix.OpenLaunchLog) + pick
    }
    val about = option?.emulator ?: missing.firstOrNull()?.emulator?.takeIf { problem == LaunchProblem.NotInstalled }
    return LaunchDiagnosis(
        problem, fixes, about?.name, about?.officialSource, option?.extensions.orEmpty().filter(String::isNotEmpty),
        missing.map { MissingEmulator(it.emulator.id, it.emulator.name, it.emulator.officialSource) }.distinctBy { it.id },
    )
}
