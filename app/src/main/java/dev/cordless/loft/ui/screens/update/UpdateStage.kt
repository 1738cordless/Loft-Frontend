package dev.cordless.loft.ui.screens.update

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.update.UpdateState
import dev.cordless.loft.core.update.Updater
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.setup.paper
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

private const val MOST_NOTES = 12

/**
 * Where the update stands, large and in the middle; with news to tell, the news stand beside it.
 * [about] explains the focused box, and takes the place of the detail where there is little height.
 */
@Composable
fun UpdateStage(updater: Updater, time: String, about: UiText?, onFirstRow: Boolean, modifier: Modifier) {
    val state = updater.state
    val words = wordsFor(state, updater.app)
    val notes = ((state as? UpdateState.Updated)?.notes ?: state.build?.notes.orEmpty()).take(MOST_NOTES)
    val isResting = state == UpdateState.Idle || state == UpdateState.UpToDate
    val checked = if (isResting) lastChecked(updater.lastCheck, time) else ""
    val single = LocalSingleScreen.current
    val margin = if (single) Size.marginHands else Size.marginStage
    val sight = Sight(iconFor(state), hueFor(state), words.headline, if (single && !onFirstRow) about ?: words.detail else words.detail)
    Row(
        modifier.padding(LocalStageInsets.current).padding(horizontal = margin, vertical = if (single) Space.x2 else Space.x4),
        Arrangement.spacedBy(Space.x6),
    ) {
        Column(Modifier.weight(0.5f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            TakeTurns(sight, Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Standing(it, single, beside = notes.isNotEmpty()) }
            if (!single) {
                TakeTurns(if (onFirstRow) null else about, Modifier.height(Space.x8), Alignment.Center) {
                    LoftText(it?.get() ?: checked, Loft.type.label, color = Loft.colors.textMuted, maxLines = 2, align = TextAlign.Center)
                }
            }
        }
        if (notes.isNotEmpty()) TakeTurns(notes, Modifier.weight(0.5f).fillMaxHeight()) { Notes(it, single) }
    }
}

private data class Sight(val icon: Int, val hue: Color, val headline: UiText, val detail: UiText)

private fun iconFor(state: UpdateState) = when (state) {
    UpdateState.UpToDate, is UpdateState.Updated, is UpdateState.Ready -> R.drawable.ic_check
    is UpdateState.Available, is UpdateState.Downloading -> R.drawable.ic_download
    is UpdateState.NeedsPermission, is UpdateState.Verifying -> R.drawable.ic_shield
    is UpdateState.Failed, is UpdateState.NotInstalled -> R.drawable.ic_warning
    else -> R.drawable.ic_update
}

private fun hueFor(state: UpdateState) = SystemHues[
    when (state) {
        UpdateState.UpToDate, is UpdateState.Updated, is UpdateState.Ready -> 2
        is UpdateState.Failed, is UpdateState.NotInstalled -> 4
        else -> 0
    },
]

@Composable
private fun Standing(sight: Sight, single: Boolean, beside: Boolean) {
    val colors = Loft.colors
    Column(
        Modifier.fillMaxSize(), Arrangement.spacedBy(if (single) Space.x1 else Space.x2, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        if (!single) {
            val side = if (beside) SmallPicture else Picture
            Box(Modifier.padding(bottom = Space.x3).size(side).paper(sight.hue, colors, Radius.lg), Alignment.Center) {
                LoftIcon(sight.icon, size = side * 0.5f, tint = colors.ringFor(sight.hue))
            }
        }
        LoftText(
            sight.headline.get(), if (single) Loft.type.headline else if (beside) Loft.type.title else Loft.type.display,
            maxLines = 2, align = TextAlign.Center,
        )
        LoftText(
            sight.detail.get(), if (single) Loft.type.label else if (beside) Loft.type.body else Loft.type.headline, Modifier.widthIn(max = 560.dp),
            colors.textSecondary, maxLines = if (single) 2 else 3, align = TextAlign.Center,
        )
    }
}

private val Picture = 132.dp
private val SmallPicture = 88.dp

/** What is new, on a sheet of its own. */
@Composable
private fun Notes(notes: List<String>, single: Boolean) {
    val colors = Loft.colors
    val dot = colors.ringFor(colors.accent)
    val style = if (single) Loft.type.label else Loft.type.body
    WholeItems(
        Modifier.fillMaxSize().paper(colors.accent, colors, Radius.lg).padding(if (single) Space.x3 else Space.x4),
        gap = if (single) Space.x1 else Space.x2,
    ) {
        LoftText(stringResource(R.string.update_notes), if (single) Loft.type.body else Loft.type.headline)
        notes.forEach { note ->
            LoftText(
                note, style,
                Modifier
                    .drawBehind {
                        // Small blocks instead of dots, like everything else here.
                        val side = Space.x2.toPx()
                        val top = (style.lineHeight.toPx() - side) / 2
                        drawRoundRect(dot, Offset(0f, top), androidx.compose.ui.geometry.Size(side, side), CornerRadius(side * 0.3f))
                    }
                    .padding(start = Space.x4),
                maxLines = if (single) 2 else 3,
            )
        }
    }
}

/** A column that shows only what fits completely, so a note is never cut through the middle. */
@Composable
private fun WholeItems(modifier: Modifier, gap: Dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { items, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val placed = items.map { it.measure(loose) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = 0
            for (item in placed) {
                if (y + item.height > constraints.maxHeight) break
                item.placeRelative(0, y)
                y += item.height + gap.roundToPx()
            }
        }
    }
}

/** [time] is the clock in the status row: reading it keeps this line fresh while it is on screen. */
@Composable
private fun lastChecked(at: Long, time: String): String {
    val now = remember(at, time) { System.currentTimeMillis() }
    if (at !in 1..now) return ""
    if (now - at < DateUtils.MINUTE_IN_MILLIS) return stringResource(R.string.update_checked_now)
    val ago = DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    // It follows other words, so "Yesterday" has to become "yesterday".
    return stringResource(R.string.update_checked, ago.replaceFirstChar { it.lowercase() })
}
