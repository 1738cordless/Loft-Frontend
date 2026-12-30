package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The time, the day and the battery. A opens its options, because there is nothing else to open. */
class ClockWidget(private val status: DeviceStatus, private val openOptions: (Tile) -> PadResult) : LoftWidget {
    override val id = "clock"
    override val title = R.string.home_clock
    override val about = R.string.home_clock_about
    override val icon = R.drawable.ic_clock
    override val firstSize = TileSize.Wide
    override val hue = SystemHues[3]

    override fun face(tile: Tile): Color? = null

    override fun state(tile: Tile) = WidgetState.Ready
    override fun verb(tile: Tile): UiText? = null
    override fun open(tile: Tile) = openOptions(tile)

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val type = Loft.type
        val muted = Loft.colors.textSecondary
        val large = if (box.isCompact) type.headline else type.title
        if (box.size == TileSize.Small) {
            // The battery bar is the first to give up its line when the tile gets small.
            val hasBar = box.height >= 72.dp * LocalDensity.current.fontScale
            Column(
                Modifier.fillMaxSize().padding(horizontal = Space.x1, vertical = if (hasBar) Space.x3 else Space.x1),
                if (hasBar) Arrangement.SpaceBetween else Arrangement.Center,
                Alignment.CenterHorizontally,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LoftText(digits, if (hasBar) large else type.headline)
                    LoftText(shortDay(), type.caption, color = muted)
                }
                if (hasBar) BatteryBar(Modifier.padding(horizontal = Space.x3))
            }
            return
        }
        if (box.size.rows == 2) return TallFace(box)
        Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
            Column {
                Row(Modifier.fillMaxWidth()) {
                    LoftText(digits, large, Modifier.alignByBaseline())
                    LoftText(half.takeIf { box.width >= RoomForHalf }.orEmpty(), type.label, Modifier.alignByBaseline().padding(start = Space.x1).weight(1f), muted)
                    if (status.isCharging) {
                        LoftIcon(R.drawable.ic_bolt, Modifier.align(Alignment.CenterVertically), Size.iconXs, muted)
                    }
                    LoftText(
                        stringResource(R.string.home_percent, status.batteryPercent), type.label,
                        Modifier.alignByBaseline(), muted,
                    )
                }
                LoftText(status.date, type.label, color = muted)
            }
            BatteryBar()
        }
    }

    /** Two rows of height: the hours stand over the minutes, or side by side when there is width as well. */
    @Composable
    private fun TallFace(box: TileBox) {
        val type = Loft.type
        val muted = Loft.colors.textSecondary
        val isTall = box.size == TileSize.Tall
        val figures = with(LocalDensity.current) { (box.width * if (isTall) 0.46f else 0.3f).toSp() }
        val face = type.display.copy(fontSize = figures, lineHeight = figures)
        Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
            Column {
                if (isTall) {
                    LoftText(digits.substringBefore(':'), face)
                    LoftText(digits.substringAfter(':'), face, color = hue)
                } else {
                    LoftText(digits, face)
                }
                LoftText(if (isTall) shortDay() else status.date, type.label, Modifier.padding(top = Space.x1), muted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                LoftText(stringResource(R.string.home_percent, status.batteryPercent), type.label, color = muted)
                BatteryBar()
            }
        }
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val single = LocalSingleScreen.current
        val type = Loft.type
        val muted = Loft.colors.textSecondary
        // Sized in dp so a larger system font cannot push the clock off a stage it already fills.
        val figures = with(LocalDensity.current) { (if (single) 72.dp else 136.dp).toSp() }
        val face = type.display.copy(fontSize = figures, lineHeight = figures)
        val battery = stringResource(
            if (status.isCharging) R.string.home_battery_charging else R.string.home_battery, status.batteryPercent,
        )
        StageArea {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    LoftText(digits, face, Modifier.alignByBaseline())
                    if (half.isNotEmpty()) {
                        LoftText(half, type.title, Modifier.alignByBaseline().padding(start = Space.x3), muted)
                    }
                }
                if (single) {
                    LoftText(stringResource(R.string.home_two_facts, status.date, battery), type.body, color = muted)
                } else {
                    LoftText(status.date, type.title, Modifier.padding(top = Space.x3))
                    LoftText(battery, type.body, Modifier.padding(top = Space.x1), muted)
                }
            }
        }
    }

    private val digits get() = status.time.substringBefore(' ')

    /** AM or PM, when the device uses them. */
    private val half get() = status.time.substringAfter(' ', "")

    private companion object {
        /** Below this width the battery needs the room more than AM or PM does. */
        val RoomForHalf = 200.dp
    }

    /** "Tue 29", short enough for the smallest tile. */
    @Composable
    private fun shortDay(): String = remember(status.date) {
        val locale = Locale.getDefault()
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d", locale))
    }

    @Composable
    private fun BatteryBar(modifier: Modifier = Modifier) {
        val colors = Loft.colors
        val level = status.batteryPercent
        val fill = when {
            status.isCharging -> colors.success
            level <= 10 -> colors.danger
            level <= 20 -> colors.warning
            else -> hue
        }
        Box(
            modifier.fillMaxWidth().height(Space.x1).drawBehind {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(colors.line, cornerRadius = round)
                drawRoundRect(
                    fill,
                    size = androidx.compose.ui.geometry.Size((size.width * level / 100f).coerceAtLeast(size.height), size.height),
                    cornerRadius = round,
                )
            },
        )
    }
}
