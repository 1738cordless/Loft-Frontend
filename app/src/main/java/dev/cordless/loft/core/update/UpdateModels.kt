package dev.cordless.loft.core.update

import kotlinx.serialization.Serializable

/** The Loft that is running now. */
data class InstalledApp(
    val packageName: String,
    val channel: String,
    val versionCode: Long,
    val versionName: String,
    val androidLevel: Int,
)

/** One published APK that fits this app and this device. */
@Serializable
data class UpdateBuild(
    val versionCode: Long,
    val versionName: String,
    val file: String,
    val size: Long,
    val sha256: String,
    val url: String,
    val notes: List<String> = emptyList(),
)

/** What an APK, or an installed app, really is according to Android. */
data class ApkIdentity(
    val packageName: String,
    val versionCode: Long,
    val minSdk: Int,
    /** SHA-256 of each signing certificate, lower case hex. */
    val signers: Set<String>,
)

/** Which part of the update went wrong. Decides the headline and what "Try again" does. */
enum class UpdateStep { Check, Download, Verify, Install }

/** Every way an update can fail. The words for each one live in strings_update.xml. */
enum class UpdateProblem(
    /** The file itself is broken, so a fresh download can help. */
    val isDamage: Boolean = false,
    /** The published file will never fit this Loft, so only another version can help. */
    val isFinal: Boolean = false,
) {
    Offline,
    TimedOut,
    NotSecure,
    Busy,
    ListUnavailable,

    ConnectionLost,
    FileMissing(isFinal = true),
    ServerTrouble,
    WrongAddress(isFinal = true),
    NoSpace,

    WrongSize(isDamage = true),
    WrongHash(isDamage = true),
    Unreadable(isDamage = true),
    WrongApp(isFinal = true),
    NotNewer(isFinal = true),
    NeedsNewerAndroid(isFinal = true),
    DifferentKey(isFinal = true),

    InstallerMissing,
    InstallBlocked,
    InstallConflict(isFinal = true),
    InstallIncompatible(isFinal = true),
    InstallFailed,
}

/** Result of staging an APK into Android's package installer session. */
sealed interface InstallStart {
    data class Started(val sessionId: Int) : InstallStart
    data class Failed(val problem: UpdateProblem) : InstallStart
}

/** Outcome reported by Android's PackageInstaller for a committed session. */
sealed interface InstallOutcome {
    data object PendingUserAction : InstallOutcome
    data object Succeeded : InstallOutcome
    data object Cancelled : InstallOutcome
    data class Failed(val problem: UpdateProblem) : InstallOutcome
}

sealed interface UpdateState {
    val build: UpdateBuild? get() = null

    /** Nothing is known yet. */
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState

    /** This is the first run after an update. */
    data class Updated(val versionName: String, val notes: List<String>) : UpdateState
    data class Available(override val build: UpdateBuild) : UpdateState
    data class Downloading(override val build: UpdateBuild, val done: Long) : UpdateState
    data class Verifying(override val build: UpdateBuild) : UpdateState

    /** The file is on the device and Android will accept it. */
    data class Ready(override val build: UpdateBuild) : UpdateState
    data class NeedsPermission(override val build: UpdateBuild) : UpdateState

    /** Android's own update screen is open. */
    data class Installing(override val build: UpdateBuild) : UpdateState
    data class NotInstalled(override val build: UpdateBuild) : UpdateState
    data class Failed(
        val problem: UpdateProblem,
        val step: UpdateStep,
        override val build: UpdateBuild?,
    ) : UpdateState
}

/** The copy of the update in the public Download/Loft folder. */
enum class PublicCopy { None, Saving, Opened, SavedOnly, Failed }
