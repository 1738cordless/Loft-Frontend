package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowList
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** One game, quietly: its cover, what Loft knows, and what can be done with it today. */
@Composable
internal fun GameDetailHands(
    state: LibraryState,
    rows: RowListState,
    launchNote: UiText?,
    active: Boolean,
    onResult: (PadResult) -> Unit,
) {
    val entry = state.system ?: return
    val game = state.game ?: return
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Size.marginHands, vertical = Space.x3)) {
        val cover = detailCover(maxWidth, maxHeight, entry.system.coverAspect)
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x6), Alignment.CenterVertically) {
            Box {
                GameCover(game.title, entry.system.shortName, state.hueOf(entry.system.id), cover)
                if (state.isFavourite(game)) FavouriteBadge()
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x2)) {
                LoftText(game.title, Loft.type.headline, maxLines = 2)
                LoftText(entry.system.name, Loft.type.label, color = Loft.colors.textSecondary)
                LoftText(
                    launchNote?.get() ?: stringResource(R.string.systems_start_note),
                    Loft.type.label, color = Loft.colors.textSecondary, maxLines = 3,
                )
                RowList(
                    rows, onResult, Modifier.fillMaxWidth(), active,
                    PaddingValues(vertical = Space.x2),
                )
            }
        }
    }
}

/** As large as the height allows while the words beside it keep more than half the width. */
internal fun detailCover(width: Dp, height: Dp, aspect: Float): DpSize {
    val tall = min(height * 0.86f, width * 0.42f / aspect)
    return DpSize(tall * aspect, tall)
}
