package dev.cordless.loft.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.asSolid
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loft's own model of a console: its black [card] and its [pale] one, the console alone for a small place, and turned and large for the stage, white and black like the cards. */
class Console(
    @param:DrawableRes val card: Int,
    @param:DrawableRes val pale: Int,
    @param:DrawableRes val tile: Int,
    @param:DrawableRes val hero: Int,
    @param:DrawableRes val heroPale: Int,
)

/** The model of a platform, by its id in the catalog. Null for the ones that have none yet; those show their mark. */
fun consoleOf(systemId: String): Console? = consoles[systemId]

private val nes = Console(R.drawable.card_nes, R.drawable.card_nes_pale, R.drawable.console_nes, R.drawable.hero_nes, R.drawable.hero_nes_pale)
private val megadrive = Console(R.drawable.card_megadrive, R.drawable.card_megadrive_pale, R.drawable.console_megadrive, R.drawable.hero_megadrive, R.drawable.hero_megadrive_pale)
private val arcade = Console(R.drawable.card_arcade, R.drawable.card_arcade_pale, R.drawable.console_arcade, R.drawable.hero_arcade, R.drawable.hero_arcade_pale)

private val consoles = mapOf(
    "nes" to nes,
    "fds" to nes,
    "snes" to Console(R.drawable.card_snes, R.drawable.card_snes_pale, R.drawable.console_snes, R.drawable.hero_snes, R.drawable.hero_snes_pale),
    "n64" to Console(R.drawable.card_n64, R.drawable.card_n64_pale, R.drawable.console_n64, R.drawable.hero_n64, R.drawable.hero_n64_pale),
    "gc" to Console(R.drawable.card_gc, R.drawable.card_gc_pale, R.drawable.console_gc, R.drawable.hero_gc, R.drawable.hero_gc_pale),
    "wii" to Console(R.drawable.card_wii, R.drawable.card_wii_pale, R.drawable.console_wii, R.drawable.hero_wii, R.drawable.hero_wii_pale),
    "wiiu" to Console(R.drawable.card_wiiu, R.drawable.card_wiiu_pale, R.drawable.console_wiiu, R.drawable.hero_wiiu, R.drawable.hero_wiiu_pale),
    "switch" to Console(R.drawable.card_switch, R.drawable.card_switch_pale, R.drawable.console_switch, R.drawable.hero_switch, R.drawable.hero_switch_pale),
    "switch2" to Console(R.drawable.card_switch2, R.drawable.card_switch2_pale, R.drawable.console_switch2, R.drawable.hero_switch2, R.drawable.hero_switch2_pale),
    "gb" to Console(R.drawable.card_gb, R.drawable.card_gb_pale, R.drawable.console_gb, R.drawable.hero_gb, R.drawable.hero_gb_pale),
    "gbc" to Console(R.drawable.card_gbc, R.drawable.card_gbc_pale, R.drawable.console_gbc, R.drawable.hero_gbc, R.drawable.hero_gbc_pale),
    "gba" to Console(R.drawable.card_gba, R.drawable.card_gba_pale, R.drawable.console_gba, R.drawable.hero_gba, R.drawable.hero_gba_pale),
    "nds" to Console(R.drawable.card_nds, R.drawable.card_nds_pale, R.drawable.console_nds, R.drawable.hero_nds, R.drawable.hero_nds_pale),
    "n3ds" to Console(R.drawable.card_n3ds, R.drawable.card_n3ds_pale, R.drawable.console_n3ds, R.drawable.hero_n3ds, R.drawable.hero_n3ds_pale),
    "psx" to Console(R.drawable.card_psx, R.drawable.card_psx_pale, R.drawable.console_psx, R.drawable.hero_psx, R.drawable.hero_psx_pale),
    "ps2" to Console(R.drawable.card_ps2, R.drawable.card_ps2_pale, R.drawable.console_ps2, R.drawable.hero_ps2, R.drawable.hero_ps2_pale),
    "ps3" to Console(R.drawable.card_ps3, R.drawable.card_ps3_pale, R.drawable.console_ps3, R.drawable.hero_ps3, R.drawable.hero_ps3_pale),
    "psp" to Console(R.drawable.card_psp, R.drawable.card_psp_pale, R.drawable.console_psp, R.drawable.hero_psp, R.drawable.hero_psp_pale),
    "psvita" to Console(R.drawable.card_psvita, R.drawable.card_psvita_pale, R.drawable.console_psvita, R.drawable.hero_psvita, R.drawable.hero_psvita_pale),
    "megadrive" to megadrive,
    "segacd" to megadrive,
    "sega32x" to megadrive,
    "saturn" to Console(R.drawable.card_saturn, R.drawable.card_saturn_pale, R.drawable.console_saturn, R.drawable.hero_saturn, R.drawable.hero_saturn_pale),
    "dreamcast" to Console(R.drawable.card_dreamcast, R.drawable.card_dreamcast_pale, R.drawable.console_dreamcast, R.drawable.hero_dreamcast, R.drawable.hero_dreamcast_pale),
    "xbox360" to Console(R.drawable.card_xbox360, R.drawable.card_xbox360_pale, R.drawable.console_xbox360, R.drawable.hero_xbox360, R.drawable.hero_xbox360_pale),
    "arcade" to arcade,
    "neogeo" to arcade,
    "steam" to Console(R.drawable.card_steam, R.drawable.card_steam_pale, R.drawable.console_steam, R.drawable.hero_steam, R.drawable.hero_steam_pale),
    "epic" to Console(R.drawable.card_epic, R.drawable.card_epic_pale, R.drawable.console_epic, R.drawable.hero_epic, R.drawable.hero_epic_pale),
    "gog" to Console(R.drawable.card_gog, R.drawable.card_gog_pale, R.drawable.console_gog, R.drawable.hero_gog, R.drawable.hero_gog_pale),
    "windows" to Console(R.drawable.card_windows, R.drawable.card_windows_pale, R.drawable.console_windows, R.drawable.hero_windows, R.drawable.hero_windows_pale),
    "pc" to Console(R.drawable.card_pc, R.drawable.card_pc_pale, R.drawable.console_pc, R.drawable.hero_pc, R.drawable.hero_pc_pale),
    "androidgames" to Console(R.drawable.card_androidgames, R.drawable.card_androidgames_pale, R.drawable.console_androidgames, R.drawable.hero_androidgames, R.drawable.hero_androidgames_pale),
    "androidapps" to Console(R.drawable.card_androidapps, R.drawable.card_androidapps_pale, R.drawable.console_androidapps, R.drawable.hero_androidapps, R.drawable.hero_androidapps_pale),
)

/** Pictures that come with Loft, read away from the main thread and kept, so a shelf never waits for one twice. */
internal object BundledArt {
    private val small = ConcurrentHashMap<Int, ImageBitmap>()

    /** A large one takes about 3 MB, so only the last few stay. */
    private val large = LruCache<Int, ImageBitmap>(5)

    fun known(@DrawableRes id: Int): ImageBitmap? = small[id] ?: large.get(id)

    suspend fun read(context: Context, @DrawableRes id: Int, isLarge: Boolean): ImageBitmap? = known(id) ?: withContext(Dispatchers.IO) {
        val options = BitmapFactory.Options().apply { inScaled = false }
        BitmapFactory.decodeResource(context.applicationContext.resources, id, options)?.let { bitmap ->
            // The same card is drawn at several sizes, and a much smaller one needs its in-between sizes to stay clean.
            bitmap.setHasMipMap(true)
            bitmap.prepareToDraw()
            bitmap.asImageBitmap().also { if (isLarge) large.put(id, it) else small[id] = it }
        }
    }

    /** Gives back the memory of everything that is not on the screen. */
    fun letGo() {
        small.clear()
        large.evictAll()
    }

    /** Reads the models of [systemIds] before anything asks for them. */
    suspend fun warm(context: Context, systemIds: Collection<String>, isPale: Boolean) =
        systemIds.mapNotNull(::consoleOf).distinct().forEach { read(context, if (isPale) it.pale else it.card, isLarge = false) }
}

/** One of those pictures. It fades in the first time it is read, and is simply there every time after. */
@Composable
fun Bundled(
    @DrawableRes id: Int, modifier: Modifier = Modifier, isLarge: Boolean = false, filter: ColorFilter? = null, description: String? = null,
) = key(id) {
    val context = LocalContext.current
    val known = remember { BundledArt.known(id) }
    val picture by produceState(known) { if (value == null) value = BundledArt.read(context, id, isLarge) }
    val shown = remember { Animatable(if (known == null) 0f else 1f) }
    LaunchedEffect(picture != null) { if (picture != null) shown.animateTo(1f, Motion.fast()) }
    Box(modifier) {
        picture?.let {
            Image(
                it, description, Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }, contentScale = ContentScale.Fit,
                colorFilter = filter, filterQuality = FilterQuality.Medium,
            )
        }
    }
}

/** The card of a platform without its frame. Its black turns into the colour of the theme. */
@Composable
internal fun PlatformCard(console: Console, hue: Color, modifier: Modifier = Modifier) {
    val ink = cardInk(hue)
    val filter = remember(ink) { duotone(ink) }
    // The card has round corners of its own. It is drawn a little larger, so that only the tile's corners count.
    val isPale = Loft.colors.paleCards
    val under = if (isPale) Color.White else ink
    // Leave breathing room at the antennas; match the shield's visual weight to the other marks.
    val zoom = when (console.card) {
        R.drawable.card_androidgames, R.drawable.card_androidapps -> 1.045f
        R.drawable.card_epic -> 1.14f
        else -> CARD_ZOOM
    }
    Box(modifier.background(under).clipToBounds()) {
        Bundled(if (isPale) console.pale else console.card, Modifier.larger(zoom), filter = filter)
    }
}

private const val CARD_ZOOM = 1.1f

/** Measured larger than there is room for, and centred: sharper than stretching it afterwards. */
private fun Modifier.larger(by: Float) = layout { item, room ->
    val (wide, high) = (room.maxWidth * by).roundToInt() to (room.maxHeight * by).roundToInt()
    val placed = item.measure(Constraints.fixed(wide, high))
    layout(room.maxWidth, room.maxHeight) { placed.place((room.maxWidth - wide) / 2, (room.maxHeight - high) / 2) }
}

/** The console of a card, turned and large on the stage: the same one in the same colour, so the two screens belong together. */
@Composable
internal fun StageConsole(console: Console, hue: Color, modifier: Modifier = Modifier) {
    val ink = cardInk(hue)
    val filter = remember(ink) { duotone(ink) }
    Bundled(if (Loft.colors.paleCards) console.heroPale else console.hero, modifier, isLarge = true, filter = filter)
}

/** The console alone, white on a cover: its dark parts are those of the cards. */
@Composable
internal fun SmallConsole(console: Console, modifier: Modifier = Modifier, isLarge: Boolean = false) {
    val ink = Loft.colors.cardInk
    Bundled(if (isLarge) console.hero else console.tile, modifier, isLarge = isLarge, filter = remember(ink) { duotone(ink) })
}

/** The mark that stands on the stage in place of a console. */
@Composable
internal fun StageMark(@DrawableRes icon: Int, hue: Color, size: Dp, modifier: Modifier = Modifier) =
    RaisedMark(icon, size, modifier, if (Loft.colors.paleCards) cardInk(hue) else Color.White)

/** What the black of a card becomes. */
@Composable
private fun cardInk(hue: Color): Color = when (Loft.colors.icons) {
    IconKind.Mono -> Loft.colors.cardInk
    IconKind.Accent -> Loft.colors.run { if (isGrey) cardInk else solidFar }
    IconKind.Colour -> hue.asSolid()
}

/** The frame of a platform's card. Around a black one it is a lighter shade of the card itself, so the white outline stands alone. */
@Composable
internal fun rimOf(): Color = Loft.colors.run { if (isGrey && !paleCards && icons != IconKind.Colour) lerp(cardInk, Color.White, 0.22f) else Color.White }

/** Black becomes [ink] and white stays white. */
internal fun duotone(ink: Color): ColorFilter {
    val black = 0.13f
    fun row(part: Float): FloatArray {
        val slope = (1f - part) / (1f - black)
        return floatArrayOf(slope * 0.3f, slope * 0.59f, slope * 0.11f, 0f, (part - slope * black) * 255f)
    }
    return ColorFilter.colorMatrix(ColorMatrix(row(ink.red) + row(ink.green) + row(ink.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** A mark of the icon family cut out of the same porcelain as the models, for a platform without one. */
@Composable
fun RaisedMark(@DrawableRes icon: Int, size: Dp, modifier: Modifier = Modifier, face: Color = Loft.colors.faceInk) {
    val shade = Loft.colors.scrim
    val side = if (face == Color.White) RAISED_SIDE else face
    Box(modifier, Alignment.Center) {
        LoftIcon(icon, Modifier.graphicsLayer { translationY = this.size.height * 0.1f; alpha = 0.2f }, size, shade)
        LoftIcon(icon, Modifier.graphicsLayer { translationY = this.size.height * 0.05f }, size, side)
        LoftIcon(icon, Modifier.graphicsLayer { translationY = this.size.height * 0.025f }, size, side)
        LoftIcon(icon, size = size, tint = face)
    }
}

private val RAISED_SIDE = Color(0xFFC6CAD4)
