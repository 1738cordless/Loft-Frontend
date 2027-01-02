package dev.cordless.loft.ui.screens.androidapps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.screens.home.BlockGrid
import dev.cordless.loft.ui.screens.home.EdgeTab
import dev.cordless.loft.ui.screens.home.EdgeTabs
import dev.cordless.loft.ui.screens.home.StageLayers
import dev.cordless.loft.ui.screens.home.rested
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.home.widgets.Poster
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.hueOf
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

internal val InstalledApp.title get() = ref.label.ifBlank { ref.packageName }
internal val AppGroup.hue get() = SystemHues[ordinal]
internal val AppGroup.label get() = when (this) {
    AppGroup.Apps -> R.string.android_apps
    AppGroup.Games -> R.string.android_games
    AppGroup.Emulators -> R.string.android_emulators
}
private val AppGroup.icon get() = when (this) {
    AppGroup.Apps -> R.drawable.ic_app
    AppGroup.Games -> R.drawable.ic_controller
    AppGroup.Emulators -> R.drawable.ic_handheld
}

/** What the stage is about: one app, or a category while its tab has focus. */
internal sealed interface AndroidSubject {
    data class App(val item: InstalledApp, val failure: Int?) : AndroidSubject
    data class Category(val group: AppGroup, val isLoading: Boolean, val isEmpty: Boolean) : AndroidSubject
}

@Composable
internal fun AndroidStage(subject: AndroidSubject, apps: InstalledApps, launching: Boolean, modifier: Modifier) {
    StageLayers(
        rested(subject),
        key = { if (it is AndroidSubject.App) it.item.key else it }, modifier,
        ground = { shown ->
            when (shown) {
                is AndroidSubject.App -> Scene(apps.hueOf(shown.item.ref))
                is AndroidSubject.Category -> ConsoleScene(shown.group.hue, consoleOf(if (shown.group == AppGroup.Apps) "androidapps" else "androidgames").takeIf { shown.group != AppGroup.Emulators }, shown.group.icon)
            }
        },
        poster = { shown ->
            when (shown) {
                is AndroidSubject.App -> Poster(
                    shown.item.title, shown.failure?.let { stringResource(it) }, apps.hueOf(shown.item.ref), launching,
                ) { size -> AppIcon(apps, shown.item.ref, size) }
                is AndroidSubject.Category -> PosterWords(
                    stringResource(shown.group.label),
                    if (shown.isLoading) stringResource(R.string.android_loading) else if (shown.isEmpty) stringResource(R.string.android_empty) else null,
                )
            }
        },
    )
}

/** One screen: the categories along the top edge and their apps right below. */
@Composable
internal fun AndroidHands(
    apps: InstalledApps,
    group: AppGroup,
    groups: Map<AppGroup, List<InstalledApp>>?,
    focus: Int,
    onTabs: Boolean,
    modifier: Modifier,
    showCounts: Boolean,
    onGroup: (AppGroup) -> Unit,
    onFit: (columns: Int, rows: Int) -> Unit,
    onTouchRest: (Int) -> Unit,
    onItem: (InstalledApp, options: Boolean) -> Unit,
) {
    val hands = LocalHandsActive.current
    Column(modifier) {
        FocusArea(Modifier.fillMaxWidth(), hands) {
            EdgeTabs(
                AppGroup.entries.map { tab ->
                    val count = if (showCounts) groups?.let { it[tab].orEmpty().size } else null
                    EdgeTab(tab.name, stringResource(tab.label), tab.icon, tab.hue, count)
                },
                group.ordinal, focused = onTabs && hands, before = PadButton.L2, after = PadButton.R2,
            ) { onGroup(AppGroup.entries[it]) }
        }
        TakeTurns(group, Modifier.weight(1f).fillMaxWidth()) { shown ->
            val entries = groups?.get(shown).orEmpty()
            val isCurrent = shown == group
            if (groups != null && entries.isEmpty()) return@TakeTurns EmptyGroup(shown)
            BlockGrid(
                entries.size.takeIf { groups != null }, if (isCurrent) focus else -1, isCurrent,
                key = { entries[it].key }, onFit = { columns, rows -> if (isCurrent) onFit(columns, rows) }, onTouchRest = onTouchRest,
            ) { slot, side, _, place ->
                val item = entries.getOrNull(slot) ?: return@BlockGrid
                LoftTile(
                    focused = hands && isCurrent && slot == focus, onTap = { onItem(item, false) }, onLongPress = { onItem(item, true) },
                    modifier = place.size(side).semantics { contentDescription = item.title }, hue = apps.hueOf(item.ref),
                ) {
                    AppIcon(apps, item.ref, side - Size.frame * 2, 0.dp)
                }
            }
        }
    }
}

@Composable
private fun EmptyGroup(group: AppGroup) = Column(
    Modifier.fillMaxSize().padding(horizontal = Size.marginHands),
    Arrangement.spacedBy(Space.x4, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    MarkTile(group.icon, group.hue, Size.feature)
    LoftText(
        stringResource(R.string.android_empty_help), Loft.type.body, Modifier.widthIn(max = EmptyWidth), Loft.colors.textSecondary,
        maxLines = 3, align = TextAlign.Center,
    )
}

private val EmptyWidth = Size.feature * 4
