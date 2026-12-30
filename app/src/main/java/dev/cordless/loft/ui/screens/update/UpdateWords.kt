package dev.cordless.loft.ui.screens.update

import androidx.annotation.StringRes
import dev.cordless.loft.R
import dev.cordless.loft.core.update.InstalledApp
import dev.cordless.loft.core.update.UpdateBuild
import dev.cordless.loft.core.update.UpdateProblem
import dev.cordless.loft.core.update.UpdateState
import dev.cordless.loft.core.update.UpdateStep
import dev.cordless.loft.core.update.megabytes
import dev.cordless.loft.core.update.versionLabel
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text

/** What the stage says about the update: what is going on, and one or two plain lines about it. */
data class UpdateWords(val headline: UiText, val detail: UiText)

fun InstalledApp.label(other: UpdateBuild? = null) = versionLabel(versionName, other?.versionName)
fun UpdateBuild.label(app: InstalledApp) = versionLabel(versionName, app.versionName)

fun wordsFor(state: UpdateState, app: InstalledApp): UpdateWords {
    fun words(@StringRes headline: Int, @StringRes detail: Int) = UpdateWords(text(headline), text(detail))
    return when (state) {
        UpdateState.Idle -> UpdateWords(text(R.string.update_idle, app.label()), text(R.string.update_idle_detail))
        UpdateState.Checking -> words(R.string.update_checking, R.string.update_checking_detail)
        UpdateState.UpToDate ->
            UpdateWords(text(R.string.update_current), text(R.string.update_current_detail, app.label()))
        is UpdateState.Updated -> UpdateWords(
            text(R.string.update_updated, versionLabel(state.versionName, null)), text(R.string.update_updated_detail),
        )
        is UpdateState.Available -> UpdateWords(
            text(R.string.update_available, state.build.label(app)),
            text(R.string.update_available_detail, app.label(state.build), megabytes(state.build.size)),
        )
        is UpdateState.Downloading -> UpdateWords(
            text(R.string.update_downloading, state.build.label(app)), text(R.string.update_downloading_detail),
        )
        is UpdateState.Verifying -> words(R.string.update_verifying, R.string.update_verifying_detail)
        is UpdateState.Ready ->
            UpdateWords(text(R.string.update_ready, state.build.label(app)), text(R.string.update_ready_detail))
        is UpdateState.NeedsPermission -> words(R.string.update_permission, R.string.update_permission_detail)
        is UpdateState.Installing -> words(R.string.update_installing, R.string.update_installing_detail)
        is UpdateState.NotInstalled -> UpdateWords(
            text(R.string.update_not_installed), text(R.string.update_not_installed_detail, app.label(state.build)),
        )
        is UpdateState.Failed -> UpdateWords(text(headlineFor(state.step)), reasonFor(state.problem, state.build))
    }
}

@StringRes
private fun headlineFor(step: UpdateStep) = when (step) {
    UpdateStep.Check -> R.string.update_failed_check
    UpdateStep.Download -> R.string.update_failed_download
    UpdateStep.Verify -> R.string.update_failed_verify
    UpdateStep.Install -> R.string.update_failed_install
}

fun reasonFor(problem: UpdateProblem, build: UpdateBuild?): UiText = when (problem) {
    UpdateProblem.Offline -> text(R.string.update_problem_offline)
    UpdateProblem.TimedOut -> text(R.string.update_problem_timed_out)
    UpdateProblem.NotSecure -> text(R.string.update_problem_not_secure)
    UpdateProblem.Busy -> text(R.string.update_problem_busy)
    UpdateProblem.ListUnavailable -> text(R.string.update_problem_list)
    UpdateProblem.ConnectionLost -> text(R.string.update_problem_connection_lost)
    UpdateProblem.FileMissing -> text(R.string.update_problem_missing)
    UpdateProblem.ServerTrouble -> text(R.string.update_problem_server)
    UpdateProblem.WrongAddress -> text(R.string.update_problem_address)
    UpdateProblem.NoSpace -> text(R.string.update_problem_space, megabytes((build?.size ?: 0) * 2))
    UpdateProblem.WrongSize -> text(R.string.update_problem_size)
    UpdateProblem.WrongHash -> text(R.string.update_problem_hash)
    UpdateProblem.Unreadable -> text(R.string.update_problem_unreadable)
    UpdateProblem.WrongApp -> text(R.string.update_problem_wrong_app)
    UpdateProblem.NotNewer -> text(R.string.update_problem_not_newer)
    UpdateProblem.NeedsNewerAndroid -> text(R.string.update_problem_android)
    UpdateProblem.DifferentKey -> text(R.string.update_problem_key)
    UpdateProblem.InstallerMissing -> text(R.string.update_problem_installer)
    UpdateProblem.InstallBlocked -> text(R.string.update_problem_install_blocked)
    UpdateProblem.InstallConflict -> text(R.string.update_problem_install_conflict)
    UpdateProblem.InstallIncompatible -> text(R.string.update_problem_install_incompatible)
    UpdateProblem.InstallFailed -> text(R.string.update_problem_install_failed)
}
