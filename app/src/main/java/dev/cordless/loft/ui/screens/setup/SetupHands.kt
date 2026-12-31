package dev.cordless.loft.ui.screens.setup

import android.text.format.Formatter
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.BlockBar
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import java.text.NumberFormat
import kotlin.math.roundToInt

private val Gap = Space.x3

/** The hands: one big page that changes what it asks. */
@Composable
internal fun SetupHands(screen: SetupScreen, active: Boolean, modifier: Modifier) {
    val compact = LocalSingleScreen.current
    FocusArea(modifier, active) {
        BigPanel(compact, rises = screen.isNew) {
            TakeTurns(screen.sight, Modifier.fillMaxSize(), contentKey = { it.page }) { sight ->
                val page = Page(screen, sight, screen.list.focused?.id, compact)
                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(if (compact) Space.x2 else Gap)) { page.Body(this) }
            }
        }
    }
}

private class Page(val screen: SetupScreen, val sight: SetupSight, val focused: String?, val compact: Boolean) {
    private val state = sight.state

    @Composable
    fun Body(column: ColumnScope) = with(column) {
        when (sight.page) {
            SetupPage.Welcome -> {
                Title(R.string.setup_welcome, null)
                if (compact) Box(Modifier.weight(1f)) else Parts(Modifier.weight(1f))
                Main()
                Others()
            }
            SetupPage.Storage -> {
                Title(R.string.setup_art, 0)
                Storages(Modifier.weight(1f))
                Others()
            }
            SetupPage.Folder -> {
                Title(R.string.setup_pick, 1)
                FolderBox(Modifier.weight(1f))
                Others()
            }
            SetupPage.Scan -> {
                Title(R.string.setup_scan, 2)
                Scanning()
                Others(sight.items)
            }
            SetupPage.Done -> {
                // A single screen has no room for both, and the number says more.
                if (compact) PanelTitle(summary(), 2.takeIf { state.isFirstRun }) else Title(R.string.setup_done, 2)
                if (compact) Box(Modifier.weight(1f)) else Summary(Modifier.weight(1f))
                Main()
                Others()
            }
            SetupPage.Empty -> Ended(R.string.setup_empty, stringResource(R.string.setup_empty_help), R.drawable.ic_folder, SystemHues[4])
            SetupPage.Stopped -> Ended(R.string.setup_stopped, stringResource(R.string.setup_stopped_help), R.drawable.ic_reset, SystemHues[5])
            SetupPage.Failed ->
                Ended(R.string.setup_failure, state.problem ?: stringResource(R.string.setup_failure_help), R.drawable.ic_warning, SystemHues[4])
            SetupPage.Issues -> Issues()
        }
    }

    @Composable
    private fun Title(@StringRes title: Int, step: Int?) = PanelTitle(stringResource(title), step.takeIf { state.isFirstRun })

    @Composable
    private fun ColumnScope.Ended(@StringRes title: Int, help: String, icon: Int, hue: Color) {
        Title(title, if (sight.page == SetupPage.Empty) 2 else 1)
        Notice(icon, hue, help, Modifier.weight(1f), compact)
        Main()
        Others()
    }

    @Composable
    private fun Main() {
        val item = sight.items.first()
        // The one that leads out of an empty hand says so in full.
        MainBox(item.icon ?: R.drawable.ic_check, item.label.get(), item.id == focused, compact, { screen.tap(item) })
    }

    /** Everything after the first row, side by side. */
    @Composable
    private fun Others(items: List<RowItem.Action> = sight.items.drop(sight.rows.first())) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
            items.forEach { item ->
                QuietBox(
                    item.icon.takeIf { items.size > 1 }, item.label.get(), item.id == focused, tall = items.size > 1 && !compact,
                    Modifier.weight(1f), hue = if (item.id == Step.Issues.name) hueOf(item.id) else null,
                ) { screen.tap(item) }
            }
        }
    }

    /** What is about to happen, in three pictures. */
    @Composable
    private fun Parts(modifier: Modifier) {
        val colors = Loft.colors
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
            Parts.forEach { (icon, label, hue) ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().paper(SystemHues[hue], colors, Radius.lg, flat = true),
                    Arrangement.spacedBy(Space.x3, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    LoftIcon(icon, size = Size.iconLg, tint = colors.ringFor(SystemHues[hue]))
                    LoftText(stringResource(label), Loft.type.body)
                }
            }
        }
    }

    @Composable
    private fun Storages(modifier: Modifier) {
        val names = storageNames(state.storage)
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Gap)) {
            state.storage.forEachIndexed { place, option ->
                val item = sight.items[place]
                // With only one place there is nothing to tell apart, so nothing needs a solid colour.
                val chosen = option.id == state.selectedId && state.storage.size > 1
                ChoiceBox(
                    item.id == focused, { screen.tap(item) }, hueOf(item.id), Modifier.weight(1f).fillMaxHeight(),
                    if (chosen) BoxLook.Solid else BoxLook.Paper,
                ) { StorageFace(option, names[place].label().get(), item.icon ?: R.drawable.ic_drive, hueOf(item.id), chosen) }
            }
        }
    }

    @Composable
    private fun StorageFace(option: StorageOption, name: String, icon: Int, hue: Color, chosen: Boolean) {
        val colors = Loft.colors
        val mark = if (chosen) Color.White else colors.ringFor(hue)
        val words = @Composable {
            LoftText(name, if (state.storage.size > 2) Loft.type.body else Loft.type.headline)
            option.used?.let { used ->
                Room(used, mark, if (chosen) Color.White.copy(alpha = 0.3f) else colors.line)
                LoftText(
                    stringResource(R.string.setup_free, Formatter.formatShortFileSize(LocalContext.current, option.free)),
                    Loft.type.label, color = colors.textSecondary,
                )
            }
        }
        if (compact) {
            Row(Modifier.fillMaxSize().padding(horizontal = Space.x4), Arrangement.spacedBy(Space.x4), Alignment.CenterVertically) {
                LoftIcon(icon, size = Size.iconLg, tint = mark)
                Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x2)) { words() }
                if (chosen) LoftIcon(R.drawable.ic_check, size = Size.iconMd, tint = Color.White)
            }
            return
        }
        Box(Modifier.fillMaxSize().padding(Space.x4)) {
            if (chosen) LoftIcon(R.drawable.ic_check, Modifier.align(Alignment.TopEnd), Size.iconMd, Color.White)
            LoftIcon(icon, Modifier.align(Alignment.TopCenter).padding(top = Space.x4), Size.feature, mark)
            Column(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter), Arrangement.spacedBy(Space.x2), Alignment.CenterHorizontally,
            ) { words() }
        }
    }

    @Composable
    private fun FolderBox(modifier: Modifier) {
        val colors = Loft.colors
        val item = sight.items.first()
        val hue = hueOf(item.id)
        ChoiceBox(item.id == focused, { screen.tap(item) }, hue, modifier.fillMaxWidth()) {
            Column(
                Modifier.align(Alignment.Center).padding(if (compact) Space.x2 else Space.x4),
                Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally,
            ) {
                LoftIcon(R.drawable.ic_folder, Modifier.padding(bottom = Space.x1), if (compact) Size.iconLg else BigIcon, colors.ringFor(hue))
                LoftText(item.label.get(), if (compact) Loft.type.headline else Loft.type.title)
                LoftText(stringResource(R.string.setup_folder_line), Loft.type.body, color = colors.textSecondary, maxLines = 2, align = TextAlign.Center)
            }
        }
    }

    /** The number runs up, the platform being read has a name, and the bar fills with blocks. */
    @Composable
    private fun ColumnScope.Scanning() {
        // Kept, so the numbers stay on the page while it leaves.
        val show = remember { screen.show } ?: return Box(Modifier.weight(1f))
        val colors = Loft.colors
        val isOne by remember(show) { derivedStateOf { show.games.roundToInt() == 1 } }
        val word = pluralStringResource(R.plurals.setup_games_found, if (isOne) 1 else 2)
        val name = show.reading ?: stringResource(R.string.setup_scan_first)
        if (compact) {
            Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
                LoftText(name, Loft.type.body, Modifier.weight(1f), colors.textSecondary)
                CountUp({ show.games }, Loft.type.title, colors.textPrimary, Modifier.weight(0.4f), TextAlign.End)
                LoftText(word, Loft.type.body, color = colors.textSecondary)
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                CountUp({ show.games }, Loft.type.display.copy(fontSize = Figure, lineHeight = Figure), colors.textPrimary, Modifier.fillMaxWidth())
                LoftText(word, Loft.type.headline, color = colors.textSecondary)
            }
            TakeTurns(name, Modifier.fillMaxWidth(), Alignment.Center) { LoftText(it, Loft.type.body, Modifier.fillMaxWidth(), align = TextAlign.Center) }
        }
        BlockBar(show.bar, height = if (compact) Space.x8 else Size.blockBar)
        if (!compact) Box(Modifier.height(Space.x1))
    }

    private val total get() = NumberFormat.getIntegerInstance().format(state.total)

    /** "games on 14 platforms", what the number counts. */
    @Composable
    private fun counted() = pluralStringResource(R.plurals.setup_games, state.total) + " " +
        pluralStringResource(R.plurals.setup_platforms, state.found.size, state.found.size)

    @Composable
    private fun summary() = "$total ${counted()}"

    @Composable
    private fun Summary(modifier: Modifier) {
        val colors = Loft.colors
        Column(
            modifier.fillMaxWidth().paper(SystemHues[0], colors, Radius.lg, flat = true),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            LoftText(total, Loft.type.display.copy(fontSize = Figure, lineHeight = Figure))
            LoftText(counted(), Loft.type.headline, color = colors.textSecondary)
        }
    }

    @Composable
    private fun ColumnScope.Issues() {
        val colors = Loft.colors
        val scroll = rememberLazyListState()
        val at = sight.items.indexOfFirst { it.id == focused }
        val reduced = Loft.reduceMotion
        val issues = sight.items.dropLast(1)
        LaunchedEffect(at) {
            if (at < 0) return@LaunchedEffect
            val to = (at - 1).coerceAtLeast(0)
            if (reduced) scroll.scrollToItem(to) else scroll.animateScrollToItem(to)
        }
        PanelTitle(pluralStringResource(R.plurals.setup_issues, state.issueCount, state.issueCount), null)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), scroll, PaddingValues(Space.x2), verticalArrangement = Arrangement.spacedBy(Space.x2),
        ) {
            itemsIndexed(issues, { _, item -> item.id }) { _, item ->
                val hue = hueOf(item.id)
                ChoiceBox(item.id == focused, { screen.tap(item) }, hue, Modifier.fillMaxWidth().heightIn(min = Size.touch), BoxLook.Quiet, Radius.md) {
                    Row(Modifier.padding(Space.x3), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
                        LoftIcon(R.drawable.ic_warning, size = Size.iconMd, tint = colors.ringFor(hue))
                        Column(Modifier.weight(1f)) {
                            LoftText(item.label.get(), Loft.type.body)
                            LoftText(item.about?.get().orEmpty(), Loft.type.label, color = colors.textSecondary, maxLines = 2)
                        }
                    }
                }
            }
        }
        Others(sight.items.takeLast(1))
    }

    private companion object {
        val Parts = listOf(
            Triple(R.drawable.ic_image, R.string.setup_part_art, 0),
            Triple(R.drawable.ic_folder, R.string.setup_part_folder, 4),
            Triple(R.drawable.ic_controller, R.string.setup_part_scan, 2),
        )
    }
}

/** The one large number on the page. */
private val Figure = 60.sp
private val BigIcon = 88.dp

/** How full a disk is: used on the left, free on the right. */
@Composable
private fun Room(used: Float, fill: Color, track: Color) = Box(
    Modifier.fillMaxWidth().height(Space.x2).drawBehind {
        val corner = CornerRadius(size.height * 0.4f)
        drawRoundRect(track, cornerRadius = corner)
        val wide = (size.width * used).coerceAtLeast(size.height)
        drawRoundRect(fill, Offset.Zero, androidx.compose.ui.geometry.Size(wide, size.height), corner)
    },
)

/** A number that is drawn, not laid out, so it can change on every frame without recomposing anything. */
@Composable
private fun CountUp(value: () -> Float, style: TextStyle, color: Color, modifier: Modifier, align: TextAlign = TextAlign.Center) {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val digits = remember { NumberFormat.getIntegerInstance() }
    val face = remember(style, color) { style.copy(color = color) }
    val high = with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.toDp() }
    Box(
        modifier.height(high).drawBehind {
            val layout = measurer.measure(digits.format(value().roundToInt()), face, maxLines = 1)
            val left = if (align == TextAlign.End) size.width - layout.size.width else (size.width - layout.size.width) / 2
            drawText(layout, topLeft = Offset(left, (size.height - layout.size.height) / 2))
        },
    )
}
