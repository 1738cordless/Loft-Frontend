package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** How much of the hands the bar takes. */
internal val HandsHeader = 36.dp
private val LongestName = 244.dp
private val LongestTitle = 204.dp

/**
 * The name of what has focus and where it is in the list, since the stage may only show a marquee. It
 * hangs from the top edge of the bottom screen, or from the top corner when there is one screen.
 */
@Composable
internal fun NameBar(state: LibraryState, edge: ScreenEdge, onPress: (PadAction) -> Unit, modifier: Modifier = Modifier) {
    val entry = state.system ?: return
    val onShelf = state.level == Level.Systems
    val game = if (onShelf) null else state.game
    val colors = Loft.colors
    val margin = if (edge == ScreenEdge.TopCenter) Space.x4 else Size.marginHands
    val sized = if (Loft.reduceMotion) Modifier else Modifier.animateContentSize(Motion.fast())
    Row(
        modifier.edgeBar(edge).then(if (onShelf) Modifier else Modifier.onTap { onPress(PadAction.Back) })
            .then(sized).height(if (LocalSingleScreen.current) Size.statusRow else HandsHeader)
            .padding(start = if (onShelf) margin else Space.x3, end = Space.x4),
        Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
    ) {
        if (!onShelf) LoftIcon(R.drawable.ic_caret_left, size = Size.iconXs, tint = colors.textMuted)
        LoftText(game?.title ?: entry.system.name, Loft.type.body, Modifier.widthIn(max = if (game == null) LongestName else LongestTitle))
        val place = if (game == null) {
            pluralStringResource(R.plurals.systems_games, entry.games.size, entry.games.size)
        } else {
            val id = entry.system.id
            stringResource(R.string.platforms_place, entry.system.shortName, state.gameIndex(id) + 1, state.games(id).size)
        }
        LoftText(place, Loft.type.label, color = colors.textSecondary)
    }
}
