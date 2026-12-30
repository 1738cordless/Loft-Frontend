package dev.cordless.loft.ui.screens.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Room for the three figures, the note and ten rows of results. */
private val FullTable = 288.dp

@Composable
fun TimingDetail(timing: TimingTest) = DetailPanel {
    val samples = timing.samples
    val stats = latencyStats(samples)
    val showTable = maxHeight >= FullTable
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x3)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
            TimingFigure(R.string.debug_press_to_loft, stats.pressToLoft, Modifier.weight(1f))
            TimingFigure(R.string.debug_loft_to_sound, stats.loftToSound, Modifier.weight(1f))
            TimingFigure(R.string.debug_press_to_frame, stats.pressToFrame, Modifier.weight(1f))
        }
        LoftText(
            stringResource(if (timing.noTone) R.string.debug_no_tone else R.string.debug_speaker_note),
            Loft.type.label, color = Loft.colors.textSecondary, maxLines = if (showTable) 1 else 3,
        )
        if (showTable) {
            Column {
                samples.forEach { sample ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
                        listOf(sample.pressToLoft, sample.loftToSound, sample.pressToFrame).forEach { value ->
                            LoftText(
                                value?.let { stringResource(R.string.debug_ms, one(it)) } ?: stringResource(R.string.debug_dash),
                                Loft.type.caption, Modifier.weight(1f), Loft.colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimingFigure(label: Int, spread: Spread?, modifier: Modifier) = Figure(
    stringResource(label),
    spread?.let { stringResource(R.string.debug_ms, one(it.median)) } ?: stringResource(R.string.debug_dash),
    modifier,
    note = stringResource(R.string.debug_worst, spread?.let { one(it.worst) } ?: stringResource(R.string.debug_dash)),
)

@Composable
fun FramesDetail(app: AppContainer, tools: DebugTools) {
    val view = LocalView.current
    val refreshRate by rememberUpdatedState(
        app.screens.all.firstOrNull { it.id == view.display?.displayId }?.refreshRate ?: 0f,
    )
    // Compose's frame clock is the display's, and it stops by itself while Loft is not visible.
    LaunchedEffect(tools) {
        tools.frames.restartClock()
        while (isActive) withFrameNanos { tools.frames.onFrame(it, refreshRate) }
    }
    LaunchedEffect(tools) {
        while (isActive) {
            tools.memory = withContext(Dispatchers.IO) { readMemory() }
            delay(MEMORY_EVERY)
        }
    }
    DetailPanel {
        val stats = tools.frames.stats
        val none = stringResource(R.string.debug_dash)
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x2)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                Figure(stringResource(R.string.debug_fps), stats?.let { one(it.fps) } ?: none, Modifier.weight(1f))
                Figure(stringResource(R.string.debug_worst_frame), stats?.let { stringResource(R.string.debug_ms, one(it.worst)) } ?: none, Modifier.weight(1f))
                Figure(stringResource(R.string.debug_over_16), stats?.over16?.toString() ?: none, Modifier.weight(1f))
                Figure(stringResource(R.string.debug_over_32), stats?.over32?.toString() ?: none, Modifier.weight(1f))
            }
            FrameGraph(tools.frames, Modifier.weight(1f).fillMaxWidth())
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
                LoftText(
                    stats?.let { stringResource(R.string.debug_refresh_missed, one(it.refreshRate), it.missed) }.orEmpty(),
                    Loft.type.label, Modifier.weight(1f), Loft.colors.textSecondary,
                )
                LoftText(tools.memory?.let(::memoryText)?.get().orEmpty(), Loft.type.label, color = Loft.colors.textSecondary)
            }
        }
    }
}

private const val MEMORY_EVERY = 5000L

/** The top of the graph. Anything slower is cut off there; the worst frame is written out above. */
private const val GRAPH_MS = 40f
private const val GRAPH_FRAMES = 120

@Composable
private fun FrameGraph(frames: FrameTimes, modifier: Modifier) {
    val colors = Loft.colors
    BoxWithConstraints(
        modifier.drawBehind {
            // Reading the version here redraws the graph on each frame without recomposing anything.
            if (frames.version < 0) return@drawBehind
            val slot = size.width / GRAPH_FRAMES
            val first = GRAPH_FRAMES - frames.size
            for (i in 0 until frames.size) {
                val ms = frames[i]
                val height = size.height * (ms / GRAPH_MS).coerceAtMost(1f)
                val color = when {
                    ms > FRAME_30 + CLOCK_SLACK -> colors.danger
                    ms > FRAME_60 + CLOCK_SLACK -> colors.warning
                    else -> colors.textSecondary
                }
                drawRect(color, Offset((first + i) * slot, size.height - height), DrawSize(slot * 0.7f, height))
            }
            for (limit in floatArrayOf(FRAME_60, FRAME_30)) {
                val y = size.height * (1 - limit / GRAPH_MS)
                drawLine(colors.textMuted, Offset(0f, y), Offset(size.width, y), Size.hairline.toPx())
            }
        },
    ) {
        for (limit in floatArrayOf(FRAME_60, FRAME_30)) {
            LoftText(
                stringResource(R.string.debug_ms, one(limit)), Loft.type.label,
                Modifier.offset(y = maxHeight * (1 - limit / GRAPH_MS) - LabelRise), colors.textMuted,
            )
        }
    }
}

/** Sets a limit's label just above its line. */
private val LabelRise = 18.dp
