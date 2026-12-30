package dev.cordless.loft.ui.screens.update

import android.text.format.DateUtils
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.update.UpdateBuild
import dev.cordless.loft.core.update.UpdateState
import dev.cordless.loft.core.update.Updater
import dev.cordless.loft.core.update.megabytes
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private const val MOST_NOTES = 12
private val WordmarkSize = 160.dp

/**
 * On the left where the update stands, on the right what is new. [about] explains the focused row;
 * with little height it takes the place of the detail unless the first row has focus.
 */
@Composable
fun UpdateStage(updater: Updater, time: String, about: UiText?, onFirstRow: Boolean, modifier: Modifier) {
    val state = updater.state
    val words = wordsFor(state, updater.app)
    val notes = (state as? UpdateState.Updated)?.notes ?: state.build?.notes.orEmpty()
    val checked = lastChecked(updater.lastCheck, time)
    val single = LocalSingleScreen.current
    val margin = if (single) Size.marginHands else Size.marginStage
    Row(
        modifier.padding(LocalStageInsets.current).padding(horizontal = margin, vertical = Space.x2),
        Arrangement.spacedBy(Space.x8),
    ) {
        val left = Modifier.weight(0.55f).fillMaxHeight()
        if (single) {
            Column(left, Arrangement.spacedBy(Space.x1, Alignment.CenterVertically)) {
                val detail = if (onFirstRow) words.detail else about ?: words.detail
                Words(UpdateWords(words.headline, detail), Loft.type.headline, Loft.type.label, headlineLines = 1, detailLines = 2)
                Foot(state, checked, oneLine = true)
            }
        } else {
            Column(left) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x3, Alignment.CenterVertically)) {
                    Versions(updater, state.build)
                    Words(words, Loft.type.title, Loft.type.body, headlineLines = 2, detailLines = 3)
                    Foot(state, checked, oneLine = false)
                }
                Crossfade(about, Modifier.heightIn(min = Space.x8 + Space.x1), Motion.fast(), "about") {
                    LoftText(it?.get().orEmpty(), Loft.type.label, color = Loft.colors.textMuted, maxLines = 2)
                }
            }
        }
        Crossfade(notes.take(MOST_NOTES), Modifier.weight(0.45f).fillMaxHeight(), Motion.base(), "notes") {
            if (it.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    LoftIcon(R.drawable.loft_wordmark, size = WordmarkSize, tint = Loft.colors.textPrimary)
                }
            } else {
                Notes(it, single)
            }
        }
    }
}

@Composable
private fun Versions(updater: Updater, build: UpdateBuild?) {
    val colors = Loft.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Space.x3), verticalAlignment = Alignment.CenterVertically) {
        LoftText(
            updater.app.label(build), if (build == null) Loft.type.display else Loft.type.title,
            color = if (build == null) colors.textPrimary else colors.textMuted,
        )
        if (build != null) {
            LoftIcon(R.drawable.ic_caret_right, tint = colors.textMuted)
            LoftText(build.label(updater.app), Loft.type.display)
        }
    }
}

@Composable
private fun Words(
    words: UpdateWords,
    headline: TextStyle,
    detail: TextStyle,
    headlineLines: Int,
    detailLines: Int,
) {
    val room = with(LocalDensity.current) { (detail.lineHeight * detailLines).toDp() }
    Crossfade(words, animationSpec = Motion.fast(), label = "words") {
        Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
            LoftText(it.headline.get(), headline, maxLines = headlineLines)
            // The room for every line is always there, so nothing below moves when the words change.
            LoftText(it.detail.get(), detail, Modifier.heightIn(min = room), Loft.colors.textSecondary, detailLines)
        }
    }
}

/** Progress while there is some, otherwise when Loft last looked. */
@Composable
private fun Foot(state: UpdateState, checked: String, oneLine: Boolean) {
    val done = when (state) {
        is UpdateState.Downloading -> state.done
        is UpdateState.Verifying -> state.build.size
        else -> null
    }
    val build = state.build
    val room = if (oneLine) Space.x6 - Space.x1 else Space.x8 + Space.x2
    if (done == null || build == null) {
        val isResting = state == UpdateState.Idle || state == UpdateState.UpToDate
        LoftText(if (isResting) checked else "", Loft.type.caption, Modifier.height(room), Loft.colors.textMuted)
        return
    }
    val amount = stringResource(
        R.string.update_progress, megabytes(done, build.size), megabytes(build.size),
    )
    val fraction = (done.toFloat() / build.size).coerceIn(0f, 1f)
    if (oneLine) {
        Row(Modifier.height(room), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
            ProgressBar(fraction, Modifier.weight(1f))
            LoftText(amount, Loft.type.label, color = Loft.colors.textSecondary)
        }
    } else {
        Column(Modifier.height(room), Arrangement.spacedBy(Space.x2)) {
            ProgressBar(fraction, Modifier.fillMaxWidth())
            LoftText(amount, Loft.type.label, color = Loft.colors.textSecondary)
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier) {
    val shown = animateFloatAsState(fraction, Motion.base(), label = "progress")
    val track = Loft.colors.line
    val fill = Loft.colors.focusRing
    Box(
        modifier.progressSemantics(fraction).height(Space.x3).drawBehind {
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = corner)
            val width = size.width * shown.value
            // Never narrower than its own round ends.
            if (width > 0f) {
                drawRoundRect(
                    fill, Offset.Zero,
                    androidx.compose.ui.geometry.Size(width.coerceAtLeast(size.height), size.height), corner,
                )
            }
        },
    )
}

@Composable
private fun Notes(notes: List<String>, single: Boolean) {
    val line = Loft.colors.line
    val dot = Loft.colors.textMuted
    val style = if (single) Loft.type.label else Loft.type.body
    WholeItems(
        Modifier
            .fillMaxSize()
            .drawBehind { drawLine(line, Offset.Zero, Offset(0f, size.height), Size.hairline.toPx()) }
            .padding(start = if (single) Space.x4 else Space.x6, top = Space.x1, bottom = Space.x1),
        gap = if (single) Space.x1 else Space.x2,
    ) {
        LoftText(stringResource(R.string.update_notes), Loft.type.label, color = Loft.colors.textSecondary)
        notes.forEach { note ->
            LoftText(
                note, style,
                Modifier
                    .drawBehind {
                        val radius = Space.x1.toPx() / 2
                        drawCircle(dot, radius, Offset(radius, style.lineHeight.toPx() / 2))
                    }
                    .padding(start = Space.x3),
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
