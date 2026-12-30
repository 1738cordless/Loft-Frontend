package dev.cordless.loft.ui.screens.androidapps

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.Skeleton
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.asAccent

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

@Composable
internal fun AndroidStage(
    modifier: Modifier,
    apps: InstalledApps,
    group: AppGroup,
    preview: List<InstalledApp>?,
    selected: InstalledApp?,
    failure: Int?,
    loading: Boolean,
) {
    BoxWithConstraints(modifier.padding(LocalStageInsets.current).padding(horizontal = Size.marginStage), Alignment.Center) {
        val compact = LocalSingleScreen.current || maxHeight < Size.feature * 3
        val size = if (compact) minOf(maxHeight, Size.feature) else minOf(maxHeight / 2, Size.feature * 2)
        val art: @Composable () -> Unit = {
            when {
                loading -> Skeleton(Radius.lg, Modifier.size(size))
                selected != null -> AppIcon(apps, selected.ref, size, Radius.lg)
                preview.isNullOrEmpty() -> IconPlate(group.icon, group.hue, size)
                else -> Row(horizontalArrangement = Arrangement.spacedBy(Space.x3)) {
                    val edge = minOf(size, if (compact) Size.iconLg else Size.feature)
                    preview.take(if (compact) 1 else 3).forEach { AppIcon(apps, it.ref, edge) }
                }
            }
        }
        val copy: @Composable () -> Unit = {
            val align = if (compact) TextAlign.Start else TextAlign.Center
            Column(horizontalAlignment = if (compact) Alignment.Start else Alignment.CenterHorizontally) {
                LoftText(selected?.title ?: stringResource(group.label), if (compact) Loft.type.title else Loft.type.display,
                    maxLines = if (compact) 1 else 2, align = align)
                val subtitle = when {
                    failure != null -> stringResource(failure)
                    loading -> stringResource(R.string.android_loading)
                    selected != null -> selected.ref.packageName
                    preview.isNullOrEmpty() -> stringResource(R.string.android_empty)
                    else -> preview.take(if (compact) 1 else 3).joinToString(stringResource(R.string.android_separator)) { it.title }
                }
                LoftText(subtitle, Loft.type.body, color = Loft.colors.textSecondary, maxLines = if (compact) 1 else 2, align = align)
            }
        }
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.x4)) {
                if (size >= Size.iconMd) art()
                copy()
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.x4)) {
                art()
                copy()
            }
        }
    }
}

@Composable
internal fun GroupStrip(
    modifier: Modifier,
    current: AppGroup,
    groups: Map<AppGroup, List<InstalledApp>>?,
    open: (AppGroup) -> Unit,
) {
    val active = LocalHandsActive.current
    FocusArea(modifier, active) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(Size.marginHands), Alignment.Center) {
            val short = maxHeight < Size.feature + Size.touch
            val height = minOf(maxHeight, Size.feature * 2)
            Row(Modifier.widthIn(max = Size.sheetWidth * 2).fillMaxWidth(), Arrangement.spacedBy(Space.x4)) {
                AppGroup.entries.forEach { group ->
                    LoftTile(active && current == group, { open(group) }, Modifier.weight(1f).height(height), hue = group.hue) {
                        Column(
                            Modifier.fillMaxSize(),
                            Arrangement.spacedBy(if (short) Space.x1 else Space.x2, Alignment.CenterVertically),
                            Alignment.CenterHorizontally,
                        ) {
                            if (height >= Size.feature) IconPlate(group.icon, group.hue, if (short) Space.x8 else Size.iconLg)
                            LoftText(stringResource(group.label), if (short) Loft.type.body else Loft.type.headline)
                            if (groups == null) Skeleton(Radius.sm, Modifier.size(Space.x6, Space.x4))
                            else LoftText(stringResource(R.string.android_count, groups[group].orEmpty().size), Loft.type.label,
                                color = Loft.colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AppGrid(
    modifier: Modifier,
    apps: InstalledApps,
    group: AppGroup,
    entries: List<InstalledApp>,
    loading: Boolean,
    index: Int,
    onColumns: (Int) -> Unit,
    onBack: () -> Unit,
    onScrollFocus: (Int) -> Unit,
    onItem: (InstalledApp, Boolean) -> Unit,
) {
    val active = LocalHandsActive.current
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Size.marginHands).height(Size.touch).onTap(onTap = onBack),
            Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
            LoftIcon(R.drawable.ic_caret_left, description = stringResource(R.string.hint_back))
            LoftText(stringResource(group.label), Loft.type.headline, Modifier.weight(1f))
            if (!loading) LoftText(stringResource(R.string.android_count, entries.size), Loft.type.label, color = Loft.colors.textSecondary)
        }
        if (!loading && entries.isEmpty()) {
            FocusArea(Modifier.fillMaxSize().padding(horizontal = Size.marginHands), active) {
                Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(Space.x3), Alignment.CenterHorizontally) {
                    LoftText(stringResource(R.string.android_empty_help), Loft.type.body, color = Loft.colors.textSecondary,
                        maxLines = 2, align = TextAlign.Center)
                    LoftTile(active, onBack, Modifier.height(Size.touch), hue = group.hue) {
                        LoftText(stringResource(R.string.android_categories), Loft.type.body,
                            Modifier.align(Alignment.Center).padding(horizontal = Space.x4))
                    }
                }
            }
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val room = maxWidth - Size.marginHands * 2 + Space.x3
            val columns = (room / (Size.feature + Space.x6 + Space.x3)).toInt().coerceAtLeast(1)
            SideEffect { onColumns(columns) }
            val height = (maxHeight - Space.x6).coerceIn(Size.touch, Size.feature + Space.x4)
            val small = height < Size.feature
            val pad = LocalPadInUse.current
            val reduced = Loft.reduceMotion
            key(group) {
                val grid = rememberLazyGridState(initialFirstVisibleItemIndex = index.coerceAtLeast(0))
                LaunchedEffect(index, columns, entries.size, active, pad, height) {
                    if (index >= 0 && active && pad) grid.reveal(index, reduced)
                }
                // A flick can leave the old launch target offscreen. Adopt a visible slot
                // when touch settles; never fight the finger or pad-driven scrolling.
                LaunchedEffect(grid, active, pad, index, entries.size) {
                    if (active && !pad && index >= 0) {
                        snapshotFlow { grid.isScrollInProgress }.collect { moving ->
                            if (!moving) {
                                val layout = grid.layoutInfo
                                val visible = layout.visibleItemsInfo.filter {
                                    it.offset.y >= layout.viewportStartOffset &&
                                        it.offset.y + it.size.height <= layout.viewportEndOffset
                                }
                                if (visible.none { it.index == index }) {
                                    visible.minByOrNull { kotlin.math.abs(it.index - index) }?.let { onScrollFocus(it.index) }
                                }
                            }
                        }
                    }
                }
                FocusArea(Modifier.fillMaxSize().clipToBounds(), active) {
                    LazyVerticalGrid(
                        GridCells.Fixed(columns), Modifier.fillMaxSize(), grid,
                        PaddingValues(horizontal = Size.marginHands, vertical = Space.x3),
                        horizontalArrangement = Arrangement.spacedBy(Space.x3),
                        verticalArrangement = Arrangement.spacedBy(Space.x3),
                    ) {
                        if (loading) items(columns * 2) { Skeleton(Radius.md, Modifier.fillMaxWidth().height(height)) }
                        else itemsIndexed(entries, key = { _, item -> item.key }) { slot, item ->
                            LoftTile(
                                focused = active && slot == index,
                                onTap = { onItem(item, false) },
                                modifier = Modifier.fillMaxWidth().height(height),
                                onLongPress = { onItem(item, true) },
                                hue = apps.tintOf(item.ref)?.asAccent() ?: group.hue,
                            ) {
                                Column(Modifier.fillMaxSize().padding(horizontal = Space.x2),
                                    Arrangement.spacedBy(Space.x1, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                                    AppIcon(apps, item.ref, if (small) Size.iconMd else Size.iconLg, Radius.sm)
                                    LoftText(item.title, Loft.type.label, align = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun LazyGridState.reveal(index: Int, reduced: Boolean) {
    val layout = layoutInfo
    val item = layout.visibleItemsInfo.firstOrNull { it.index == index } ?: return scrollToItem(index)
    val top = layout.viewportStartOffset + layout.beforeContentPadding
    val bottom = layout.viewportEndOffset - layout.afterContentPadding
    val delta = when {
        item.offset.y < top -> item.offset.y - top
        item.offset.y + item.size.height > bottom -> item.offset.y + item.size.height - bottom
        else -> return
    }
    if (reduced) scroll { scrollBy(delta.toFloat()) } else animateScrollBy(delta.toFloat(), Motion.focus())
}
