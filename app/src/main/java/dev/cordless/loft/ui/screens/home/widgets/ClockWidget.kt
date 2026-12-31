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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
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

    override fun state(tile: Tile) = WidgetState.Ready
    override fun verb(tile: Tile): UiText? = null
    override fun open(tile: Tile) = openOptions(tile)

    /** The figures fill the tile, and the battery is a band along its whole lower edge. */
    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        val type = Loft.type
        val muted = Loft.colors.textSecondary
        val mark = Loft.colors.ringFor(hue)
        PaperBlock(icon, hue, min(box.width, box.height) * 1.05f) {
            Box(Modifier.fillMaxSize().padding(bottom = Band)) {
                when (box.size) {
                    TileSize.Small -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Figures(digits, box.width * 0.33f)
                        LoftText(shortDay(), type.label, color = muted)
                    }
                    TileSize.Wide -> Row(
                        Modifier.fillMaxSize().padding(horizontal = Space.x3), Arrangement.SpaceBetween, Alignment.CenterVertically,
                    ) {
                        Figures(digits, min(box.width * 0.27f, box.height * 0.5f))
                        Column(horizontalAlignment = Alignment.End) {
                            LoftText(shortDay(), type.label)
                            BatteryWord()
                        }
                    }
                    // The hours stand over the minutes.
                    TileSize.Tall -> Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
                        Column {
                            Figures(digits.substringBefore(':'), box.width * 0.56f)
                            Figures(digits.substringAfter(':'), box.width * 0.56f, mark)
                        }
                        Column {
                            LoftText(shortDay(), type.label)
                            BatteryWord()
                        }
                    }
                    TileSize.Large -> Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
                        LoftIcon(icon, size = Space.x8, tint = mark)
                        Column {
                            Figures(digits, box.width * 0.33f)
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                                LoftText(status.date, type.label, Modifier.weight(1f))
                                BatteryWord()
                            }
                        }
                    }
                }
            }
            BatteryBand(Modifier.align(Alignment.BottomStart))
        }
    }

    /** Sized by the tile, so a larger system font cannot push the time out of it. */
    @Composable
    private fun Figures(text: String, height: Dp, color: Color = Loft.colors.textPrimary) {
        val size = with(LocalDensity.current) { height.toSp() }
        LoftText(text, Loft.type.display.copy(fontSize = size, lineHeight = size), color = color)
    }

    @Composable
    private fun BatteryWord() = Row(verticalAlignment = Alignment.CenterVertically) {
        if (status.isCharging) LoftIcon(R.drawable.ic_bolt, size = Size.iconXs, tint = Loft.colors.textSecondary)
        LoftText(stringResource(R.string.home_percent, status.batteryPercent), Loft.type.label, color = Loft.colors.textSecondary)
    }

    @Composable
    override fun Poster(tile: Tile, live: Boolean) = ClockPoster(
        status,
        stringResource(if (status.isCharging) R.string.home_battery_charging else R.string.home_battery, status.batteryPercent),
    )

    private val digits get() = status.time.substringBefore(' ')

    /** "Tue 29", short enough for the smallest tile. */
    @Composable
    private fun shortDay(): String = remember(status.date) {
        val locale = Locale.getDefault()
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d", locale))
    }

    @Composable
    private fun BatteryBand(modifier: Modifier) {
        val colors = Loft.colors
        val level = status.batteryPercent.coerceIn(0, 100)
        val fill = when {
            status.isCharging -> colors.success
            level <= 10 -> colors.danger
            level <= 20 -> colors.warning
            else -> colors.ringFor(hue)
        }
        val track = colors.paperEdge(hue)
        Box(
            modifier.fillMaxWidth().height(Band).drawBehind {
                drawRect(track, alpha = 0.5f)
                drawRect(fill, size = androidx.compose.ui.geometry.Size(size.width * level / 100f, size.height))
            },
        )
    }

    private companion object {
        val Band = Size.dot
    }
}
