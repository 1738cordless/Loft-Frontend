package dev.cordless.loft.ui.screens.update

import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.update.InstalledApp
import dev.cordless.loft.core.update.PublicCopy
import dev.cordless.loft.core.update.UpdateBuild
import dev.cordless.loft.core.update.UpdateProblem
import dev.cordless.loft.core.update.UpdateState
import dev.cordless.loft.core.update.UpdateStep
import dev.cordless.loft.core.update.megabytes
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text

/** What the rows can do. */
class UpdateActions(
    val check: () -> Unit,
    val update: () -> Unit,
    val cancel: () -> Unit,
    val install: () -> Unit,
    val allow: () -> Unit,
    val showInFiles: () -> Unit,
    val retry: () -> Unit,
    val setAutomatic: (Boolean) -> Unit,
)

/** The rows for each state. The first one is always the most useful thing to do next. */
class UpdateRows(private val app: InstalledApp, private val actions: UpdateActions) {
    fun rowsFor(state: UpdateState, copy: PublicCopy, isAutomatic: Boolean): List<RowItem> = when (state) {
        UpdateState.Idle, UpdateState.UpToDate, is UpdateState.Updated -> listOf(check())
        UpdateState.Checking -> listOf(checking())
        is UpdateState.Available -> listOf(update(state.build), check())
        is UpdateState.Downloading, is UpdateState.Verifying -> listOf(cancel())
        is UpdateState.Ready -> listOf(install(), files(copy), check())
        is UpdateState.Installing -> listOf(install(), files(copy))
        is UpdateState.NeedsPermission -> listOf(allow(), files(copy))
        is UpdateState.NotInstalled -> listOf(retry(), files(copy), check())
        is UpdateState.Failed -> afterFailure(state, copy)
    } + automatic(isAutomatic)

    private fun afterFailure(state: UpdateState.Failed, copy: PublicCopy): List<RowItem> {
        val build = state.build
        return when {
            state.step == UpdateStep.Install && state.problem == UpdateProblem.InstallerMissing ->
                listOf(files(copy), retry())
            state.step == UpdateStep.Install && state.problem.isFinal -> listOf(check(), files(copy))
            state.step == UpdateStep.Install -> listOf(retry(), files(copy))
            state.step == UpdateStep.Check && build != null -> listOf(retry(), update(build))
            state.problem.isFinal -> listOf(check())
            else -> listOf(retry())
        }
    }

    private fun check() = RowItem.Action(
        "check", text(R.string.update_row_check), text(R.string.update_row_check_about), R.drawable.ic_update,
    ) { actions.check(); PadResult.Selected }

    private fun checking() = RowItem.Action(
        "check", text(R.string.update_row_check), text(R.string.update_row_check_about), R.drawable.ic_update,
        value = text(R.string.update_row_check_busy),
    ) { PadResult.Quiet }

    private fun update(build: UpdateBuild) = RowItem.Action(
        "update", text(R.string.update_row_update, build.label(app)), text(R.string.update_row_update_about),
        R.drawable.ic_download, value = text(R.string.update_size, megabytes(build.size)),
    ) { actions.update(); PadResult.Selected }

    private fun cancel() = RowItem.Action(
        "cancel", text(R.string.update_row_cancel), text(R.string.update_row_cancel_about), R.drawable.ic_close,
    ) { actions.cancel(); PadResult.Closed }

    private fun install() = RowItem.Action(
        "install", text(R.string.update_row_install), text(R.string.update_row_install_about), R.drawable.ic_external,
    ) { actions.install(); PadResult.Opened }

    private fun allow() = RowItem.Action(
        "allow", text(R.string.update_row_allow), text(R.string.update_row_allow_about), R.drawable.ic_shield,
    ) { actions.allow(); PadResult.Opened }

    private fun retry() = RowItem.Action(
        "retry", text(R.string.update_row_retry), icon = R.drawable.ic_reset,
    ) { actions.retry(); PadResult.Selected }

    private fun files(copy: PublicCopy): RowItem {
        val about = when (copy) {
            PublicCopy.None, PublicCopy.Saving -> R.string.update_row_files_about
            PublicCopy.Opened -> R.string.update_row_files_opened
            PublicCopy.SavedOnly -> R.string.update_row_files_saved
            PublicCopy.Failed -> R.string.update_row_files_failed
        }
        val value = when (copy) {
            PublicCopy.None, PublicCopy.Failed -> null
            PublicCopy.Saving -> R.string.update_row_files_busy
            PublicCopy.Opened, PublicCopy.SavedOnly -> R.string.update_row_files_done
        }
        return RowItem.Action(
            "files", text(R.string.update_row_files), text(about), R.drawable.ic_folder, value = value?.let { text(it) },
        ) {
            if (copy == PublicCopy.Saving) return@Action PadResult.Quiet
            actions.showInFiles()
            PadResult.Opened
        }
    }

    private fun automatic(isOn: Boolean) = RowItem.Toggle(
        "automatic", text(R.string.update_row_auto), text(R.string.update_row_auto_about), R.drawable.ic_clock,
        isOn = isOn, onChange = actions.setAutomatic,
    )
}
