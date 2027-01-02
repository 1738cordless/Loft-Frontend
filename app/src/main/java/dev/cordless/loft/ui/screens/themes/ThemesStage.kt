package dev.cordless.loft.ui.screens.themes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import dev.cordless.loft.LibraryHub
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.GlassSample
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.OnScene
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SmallCard
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.drawSolid
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.titleNow
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.widgets.GameGround
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.GamePoster
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.StageArea
import dev.cordless.loft.ui.screens.home.widgets.StageName
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.systems.rememberMediaCache
import dev.cordless.loft.ui.shell.Dock
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.InTheme
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** The focused theme on both of its small screens; in the maker, what is being changed at full size. */
@Composable
internal fun ThemesStage(model: ThemesModel, sample: MarqueeSample?, modifier: Modifier) {
    val now: Preview = if (model.isMaking) {
        Editing(model.tab, model.rows[model.row].id, model.preview, sample, LocalSingleScreen.current)
    } else presented(model)
    // Keep the old preview intact through the handoff. Slider ticks update the same page in place.
    TakeTurns(now, modifier.fillMaxSize(), contentKey = { it.key }) { shown ->
        when (shown) {
            is Presented -> Shown(shown)
            is Editing -> InTheme(shown.recipe) { Making(shown, Modifier.fillMaxSize()) }
        }
    }
}

private sealed interface Preview { val key: Any }

private enum class View { Glass, Shape, Marquee, Ground, Layout, Console, Code }

private data class Editing(val tab: MakerTab, val row: String, val recipe: ThemeRecipe, val sample: MarqueeSample?, val single: Boolean) : Preview {
    override val key = when {
        row == "surface" || row == "glassBlur" || row == "glassTint" -> View.Glass
        tab == MakerTab.Shape -> View.Shape
        row in MarqueeRows && sample != null -> View.Marquee
        tab == MakerTab.Top && (row in MarqueeRows || row == "scene") -> View.Console
        tab == MakerTab.Bottom && (row == "dock" || row == "shelf" || row == "cards") -> View.Layout
        tab == MakerTab.Top || tab == MakerTab.Bottom || tab == MakerTab.Ground -> View.Ground
        tab == MakerTab.Layout && row != "scene" && !single -> View.Layout
        row == "code" -> View.Code
        else -> View.Console
    }
}

/** A game or platform of the player's that has a background and a marquee, to see where a theme puts them. */
internal class MarqueeSample(val id: String, val title: String, val look: GameLook)

@Composable
private fun Making(page: Editing, modifier: Modifier) {
    val recipe = page.recipe
    when (page.key) {
        View.Glass -> Box(modifier) {
            GlassSample(content = {
                StageArea {
                    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
                        SmallCard("switch2", recipe, minOf(maxWidth, maxHeight) * 0.84f, isHeld = false)
                    }
                }
            }) {
                StageArea {
                    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
                        Dock(Place.Systems, Modifier.edgeBar(ScreenEdge.BottomCenter))
                    }
                }
            }
        }
        View.Shape -> OnScene(Loft.colors.accent, modifier) { StageArea { Samples(recipe) } }
        View.Marquee -> Box(modifier) {
            val sample = requireNotNull(page.sample)
            GameGround(sample.id, sample.look)
            GamePoster(sample.id, sample.title)
        }
        // The ground is judged by itself, on both screens at once and at full size around them.
        View.Ground -> Box(modifier) {
            Ground(isTop = page.tab != MakerTab.Bottom && page.row != "bottom")
            StageArea { ThemePicture(recipe, Modifier.fillMaxSize(), isWide = true) }
        }
        // On one screen the lower half shows these itself.
        View.Layout -> OnScene(Loft.colors.accent, modifier) {
            StageArea { ThemePicture(recipe, Modifier.fillMaxSize(), isWide = true) }
        }
        View.Console, View.Code -> Box(modifier) {
            ConsoleScene(Loft.colors.accent, consoleOf("switch2"), R.drawable.ic_controller)
            PosterWords(recipe.titleNow(), if (page.key == View.Code) recipe.shareCode() else stringResource(page.tab.label))
        }
    }
}

private val MarqueeRows = setOf("marquee", "marqueeSize", "shade")

/** What the stage says about a card: its name, one line, and the picture or the mark on it. */
private data class Presented(override val key: String, val name: String, val line: String, val theme: ThemeRecipe?, val icon: Int, val hue: Color) : Preview

@Composable
private fun presented(model: ThemesModel): Presented {
    val slot = model.slot
    fun of(line: String, icon: Int = 0, hue: Color = BoxHues.Look) = Triple(line, icon, hue)
    val (line, icon, hue) = when (slot) {
        is Slot.Wear -> of(lineOf(slot.theme, model))
        Slot.New -> of(stringResource(R.string.start_current_about), R.drawable.ic_plus, BoxHues.Play)
        Slot.Customize -> of(stringResource(R.string.theme_customize_about, model.inUse.titleNow()), R.drawable.ic_palette)
        Slot.Code -> of(stringResource(R.string.start_code_about), R.drawable.ic_external)
    }
    return Presented(slot.id, slot.title(), line, (slot as? Slot.Wear)?.theme, icon, hue)
}

@Composable
private fun lineOf(theme: ThemeRecipe, model: ThemesModel): String = stringResource(
    when {
        theme.id == model.inUse.id -> R.string.theme_in_use
        theme.id == model.waiting -> if (model.isNight) R.string.theme_by_day else R.string.theme_by_night
        theme.isOwn -> R.string.theme_by_you
        model.isChanged(theme) -> R.string.theme_changed
        else -> PaletteNotes[theme.id] ?: R.string.theme_by_loft
    },
)

/** Only describe unedited palettes; saved edits can change every colour. */
private val PaletteNotes = mapOf(
    ThemeRecipe.SHIRO to R.string.starter_shiro, ThemeRecipe.KURO to R.string.starter_kuro,
    "sora" to R.string.starter_sora, "umi" to R.string.starter_umi, "sakura" to R.string.starter_sakura, "matcha" to R.string.starter_matcha,
    "yuhi" to R.string.starter_yuhi, "budo" to R.string.starter_budo, "sumi" to R.string.starter_sumi, "kin" to R.string.starter_kin,
    "ramune" to R.string.starter_ramune, "momiji" to R.string.starter_momiji,
    "loft-asagi" to R.string.starter_asagi, "loft-kohaku" to R.string.starter_kohaku, "loft-fuji" to R.string.starter_fuji,
)

/** The theme dresses the whole stage, so it can be judged before it is worn. */
@Composable
private fun Shown(shown: Presented) = InTheme(shown.theme ?: Loft.recipe) {
    val single = LocalSingleScreen.current
    Box(Modifier.fillMaxSize()) {
        Scene(Loft.colors.accent, band = false)
        StageArea {
            BoxWithConstraints(Modifier.fillMaxSize(), Alignment.CenterStart) {
                val room = maxWidth * 0.42f
                val pictureRoom = maxWidth * 0.5f
                Row(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x8), Alignment.CenterVertically) {
                    if (!single) Box(Modifier.width(pictureRoom).fillMaxHeight().padding(vertical = Space.x2), Alignment.Center) {
                        when {
                            shown.theme == null -> MarkTile(shown.icon, shown.hue, StartMark)
                            shown.theme.customOutline -> Samples(shown.theme)
                            else -> ThemePicture(shown.theme, Modifier.fillMaxSize())
                        }
                    }
                    // On one screen the preview is already below, on the card that has focus.
                    if (single) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.x4)) {
                        StageName(shown.name, room, largest = 36, lines = 1, align = TextAlign.Start)
                        LoftText(shown.line, Loft.type.body, Modifier.width(room), Loft.colors.textSecondary, maxLines = 2)
                    } else Column {
                        StageName(shown.name, room, largest = 48, align = TextAlign.Start)
                        LoftText(shown.line, Loft.type.headline, Modifier.padding(top = Space.x2).width(room), Loft.colors.textSecondary, maxLines = 3)
                    }
                }
            }
        }
    }
}

/** The code of someone else's theme while it is typed. */
@Composable
internal fun TypedCode(code: String) = Box(Modifier.fillMaxSize()) {
    ConsoleScene(Loft.colors.accent, null, R.drawable.ic_palette)
    PosterWords(if (code.isBlank()) stringResource(R.string.theme_code) else code.uppercase().chunked(CODE_GROUP).joinToString(" "), null)
}

private const val CODE_GROUP = 5
private val StartMark = 176.dp

/** One of everything a shape changes: a platform under the outline, a box that is on, and one that is off. */
@Composable
private fun Samples(recipe: ThemeRecipe) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
    val side = minOf(maxHeight * 0.72f, maxWidth * 0.3f)
    val small = ((side - Space.x4) / 2).coerceAtLeast(0.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.x8), verticalAlignment = Alignment.CenterVertically) {
        OutlinePreview(recipe, side)
        Column(verticalArrangement = Arrangement.spacedBy(Space.x4)) {
            val colors = Loft.colors
            Box(
                Modifier.size(small).piece(Radius.md).drawBehind { drawSolid(Radius.md.toPx().coerceAtMost(size.minDimension / 2), colors, colors.accent) },
                Alignment.Center,
            ) { LoftIcon(R.drawable.ic_speaker, size = small * 0.5f, tint = colors.onSolid) }
            Box(Modifier.size(small).piece(Radius.md), Alignment.Center) { IconPlate(R.drawable.ic_settings, BoxHues.Look, small * 0.56f) }
        }
        SmallCard("n64", recipe, side * 0.72f, isHeld = false)
    }
}

/** The first thing of the player's that has both a background and a marquee. Null while there is none. */
@Composable
internal fun rememberSample(library: LibraryHub): MarqueeSample? {
    val cache = rememberMediaCache() ?: return null
    val id by produceState<String?>(null, cache) {
        cache.state.collectLatest { all ->
            value = withContext(Dispatchers.Default) {
                all.keys.asSequence().filter { it.kind == MediaKind.Hero && MediaKey(it.gameId, MediaKind.Logo) in all }
                    .minOfOrNull { it.gameId }
            }
        }
    }
    val key = id ?: return null
    val index by library.index.collectAsState()
    val game = index?.game(key)
    val system = library.systems.firstOrNull { it.id == game?.systemId || platformArtId(it.id) == key } ?: return null
    return MarqueeSample(key, game?.title ?: system.name, library.lookOf(system.id))
}

/** A theme code in its groups, set large, on the theme it stands for. */
@Composable
internal fun CodePoster(theme: ThemeRecipe, code: String) = InTheme(theme) {
    Scene(Loft.colors.accent, band = false)
    StageArea {
        val single = LocalSingleScreen.current
        // The code keeps clear of the caption below it.
        Column(Modifier.padding(bottom = Space.x8), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.x4)) {
            if (!single) ThemePicture(theme, Modifier.weight(1f).fillMaxWidth(0.8f), isWide = true)
            LoftText(code, if (single) Loft.type.label else Loft.type.headline, color = Loft.colors.textPrimary, maxLines = 2, align = TextAlign.Center)
        }
    }
}
