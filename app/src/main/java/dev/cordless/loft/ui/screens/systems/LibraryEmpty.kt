package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.BoxBlock
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.domino
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.home.widgets.Skeleton
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.delay

/** The grid before its art is known: the same squares in the same places. */
@Composable
internal fun LibrarySkeleton(modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds()) {
    // The list is usually read in a few milliseconds, and then this would only flash.
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(Motion.BACK.toLong())
        isSlow = true
    }
    if (!isSlow) return@BoxWithConstraints
    val top = Space.x4
    val metrics = gridMetrics(maxWidth, maxHeight - top + Space.x4, SYSTEM_ASPECT, ShelfLook(), Space.x4)
    Column(Modifier.padding(start = Size.marginHands, top = top), Arrangement.spacedBy(Space.x4)) {
        repeat(SKELETON_ROWS) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x4)) {
                repeat(metrics.columns) { Skeleton(Radius.md, Modifier.domino(row + it).size(metrics.coverWidth)) }
            }
        }
    }
}

private const val SKELETON_ROWS = 2

@Composable
internal fun NoGames(modifier: Modifier, onChoose: () -> Unit) = OneThingToDo(
    R.drawable.ic_folder, stringResource(R.string.platforms_none), stringResource(R.string.platforms_none_about),
    stringResource(R.string.platforms_choose), modifier, onChoose,
)

/** A shelf that has games, only none of the kind the player asked for. */
@Composable
internal fun NoneToShow(show: GameShow, modifier: Modifier, onShowAll: () -> Unit) = OneThingToDo(
    show.icon, stringResource(show.label), stringResource(show.emptyLine), stringResource(R.string.more_show_everything), modifier, onShowAll, R.drawable.ic_grid,
)

/** One thing to do, and one button that does it. */
@Composable
internal fun OneThingToDo(
    icon: Int, title: String, line: String, button: String, modifier: Modifier, onChoose: () -> Unit, buttonIcon: Int = icon,
) = Column(
    modifier.padding(horizontal = Size.marginStage),
    Arrangement.spacedBy(Space.x3, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    if (LocalSingleScreen.current.not()) {
        MarkTile(icon, Loft.colors.accent, Size.feature * 1.4f)
    }
    LoftText(title, Loft.type.title)
    LoftText(
        line, Loft.type.body, color = Loft.colors.textSecondary,
        maxLines = 2, align = TextAlign.Center,
    )
    FocusArea(active = LocalHandsActive.current) {
        BoxBlock(focused = true, hue = Loft.colors.accent, onTap = onChoose, modifier = Modifier.height(Size.row), solid = true) {
            Row(
                Modifier.fillMaxHeight().padding(horizontal = Space.x6),
                Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
            ) {
                LoftIcon(buttonIcon)
                LoftText(button, Loft.type.body)
            }
        }
    }
}
