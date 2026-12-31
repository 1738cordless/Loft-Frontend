package dev.cordless.loft.ui.screens.update

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.update.InstalledApp
import dev.cordless.loft.core.update.UpdateBuild
import dev.cordless.loft.core.update.UpdateState
import dev.cordless.loft.core.update.megabytes
import dev.cordless.loft.ui.components.BlockBar
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.rememberBlockProgress
import dev.cordless.loft.ui.screens.setup.BigPanel
import dev.cordless.loft.ui.screens.setup.BoxLook
import dev.cordless.loft.ui.screens.setup.ChoiceBox
import dev.cordless.loft.ui.screens.setup.MainBox
import dev.cordless.loft.ui.screens.setup.QuietBox
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** How the boxes stand: the main one, whatever else can be done side by side, and the switch below. */
internal fun updateRowsOf(items: List<RowItem>): List<Int> = listOfNotNull(1, (items.size - 2).takeIf { it > 0 }, 1)

/** The version and what can be done about it, as boxes. While something is on its way, the bar takes the room. */
@Composable
internal fun UpdateHands(
    app: InstalledApp, state: UpdateState, items: List<RowItem>, focused: String?, compact: Boolean, onTap: (Int) -> Unit,
) = BigPanel(compact) {
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(if (compact) Space.x2 else Space.x3)) {
        if (state.isUnderWay) UnderWay(state, compact) else if (compact) Box(Modifier.weight(1f)) else Versions(app, state)
        val main = items.first()
        // Stopping is never the main thing to do, so it does not look like it.
        if (state.isUnderWay) {
            QuietBox(main.icon, main.words(), main.id == focused, tall = false, Modifier) { onTap(0) }
        } else MainBox(
            main.icon ?: R.drawable.ic_update, main.label.get(), main.id == focused, compact, { onTap(0) },
            value = (main as? RowItem.Action)?.value?.get(),
        )
        val others = items.drop(1).dropLast(1)
        if (others.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
                others.forEachIndexed { place, item ->
                    QuietBox(item.icon, item.words(), item.id == focused, tall = !compact && others.size > 1, Modifier.weight(1f)) { onTap(place + 1) }
                }
            }
        }
        (items.last() as? RowItem.Toggle)?.let { Automatic(it, it.id == focused) { onTap(items.lastIndex) } }
    }
}

private val UpdateState.isUnderWay get() = this is UpdateState.Downloading || this is UpdateState.Verifying || this == UpdateState.Checking

@Composable
private fun RowItem.words(): String {
    val value: UiText = (this as? RowItem.Action)?.value ?: return label.get()
    return stringResource(R.string.update_label_value, label.get(), value.get())
}

/** Loft's name over its version, or beside it where the boxes below leave little height. */
@Composable
private fun ColumnScope.Versions(app: InstalledApp, state: UpdateState) =
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().piece(Radius.md), Alignment.Center) {
        if (maxHeight < RoomForBoth) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x6), verticalAlignment = Alignment.CenterVertically) {
                Wordmark(Space.x8)
                Numbers(app, state.build)
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.x3), horizontalAlignment = Alignment.CenterHorizontally) {
                Wordmark(Space.x12)
                Numbers(app, state.build)
            }
        }
    }

private val RoomForBoth = 116.dp

@Composable
private fun Wordmark(height: Dp) = Image(
    painterResource(R.drawable.loft_wordmark), stringResource(R.string.app_name), Modifier.height(height),
    colorFilter = ColorFilter.tint(Loft.colors.textPrimary),
)

/** The version that is here, and the one it can become. */
@Composable
private fun Numbers(app: InstalledApp, build: UpdateBuild?) {
    val colors = Loft.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Space.x3), verticalAlignment = Alignment.CenterVertically) {
        LoftText(app.label(build), Loft.type.title, color = if (build == null) colors.textPrimary else colors.textSecondary)
        if (build != null) {
            LoftIcon(R.drawable.ic_caret_right, size = Size.iconMd, tint = colors.ringFor(colors.accent))
            LoftText(build.label(app), Loft.type.title)
        }
    }
}

@Composable
private fun ColumnScope.UnderWay(state: UpdateState, compact: Boolean) {
    val build = state.build
    val done = when (state) {
        is UpdateState.Downloading -> state.done
        is UpdateState.Verifying -> state.build.size
        else -> null
    }
    val share = if (done == null || build == null || build.size <= 0) null else (done.toFloat() / build.size).coerceIn(0f, 1f)
    // Another file, or a new check, starts with an empty bar.
    key(build?.versionCode) {
        val progress = rememberBlockProgress(share)
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(Space.x3, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (!compact && done != null && build != null) {
                LoftText(stringResource(R.string.update_progress, megabytes(done, build.size), megabytes(build.size)), Loft.type.title)
            }
            BlockBar(progress, height = if (compact) Space.x8 else Size.blockBar)
        }
    }
}

/** On or off, said in a word at the end of the row. */
@Composable
private fun Automatic(row: RowItem.Toggle, focused: Boolean, onTap: () -> Unit) {
    val colors = Loft.colors
    ChoiceBox(focused, onTap, colors.accent, Modifier.fillMaxWidth().height(Size.touch), BoxLook.Quiet, Radius.md) {
        Row(Modifier.fillMaxSize().padding(horizontal = Space.x4), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
            row.icon?.let { LoftIcon(it, size = Size.iconSm, tint = colors.textSecondary) }
            LoftText(row.label.get(), Loft.type.body, Modifier.weight(1f))
            LoftText(
                stringResource(if (row.isOn) R.string.update_on else R.string.update_off), Loft.type.body,
                color = if (row.isOn) colors.focusRing else colors.textMuted,
            )
        }
    }
}
