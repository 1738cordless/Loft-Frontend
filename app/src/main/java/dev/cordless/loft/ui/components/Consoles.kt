package dev.cordless.loft.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loft's own model of a console: [tile] from the front for a small square, [hero] turned and large for the stage. */
class Console(@param:DrawableRes val tile: Int, @param:DrawableRes val hero: Int)

/** The model of a platform, by its id in the catalog. Null for the ones that have none yet; those show their mark. */
fun consoleOf(systemId: String): Console? = consoles[systemId]

private val nes = Console(R.drawable.console_nes, R.drawable.hero_nes)
private val megadrive = Console(R.drawable.console_megadrive, R.drawable.hero_megadrive)
private val arcade = Console(R.drawable.console_arcade, R.drawable.hero_arcade)

private val consoles = mapOf(
    "nes" to nes,
    "fds" to nes,
    "snes" to Console(R.drawable.console_snes, R.drawable.hero_snes),
    "n64" to Console(R.drawable.console_n64, R.drawable.hero_n64),
    "gc" to Console(R.drawable.console_gc, R.drawable.hero_gc),
    "wii" to Console(R.drawable.console_wii, R.drawable.hero_wii),
    "wiiu" to Console(R.drawable.console_wiiu, R.drawable.hero_wiiu),
    "switch" to Console(R.drawable.console_switch, R.drawable.hero_switch),
    "switch2" to Console(R.drawable.console_switch2, R.drawable.hero_switch2),
    "gb" to Console(R.drawable.console_gb, R.drawable.hero_gb),
    "gbc" to Console(R.drawable.console_gbc, R.drawable.hero_gbc),
    "gba" to Console(R.drawable.console_gba, R.drawable.hero_gba),
    "nds" to Console(R.drawable.console_nds, R.drawable.hero_nds),
    "n3ds" to Console(R.drawable.console_n3ds, R.drawable.hero_n3ds),
    "psx" to Console(R.drawable.console_psx, R.drawable.hero_psx),
    "ps2" to Console(R.drawable.console_ps2, R.drawable.hero_ps2),
    "ps3" to Console(R.drawable.console_ps3, R.drawable.hero_ps3),
    "psp" to Console(R.drawable.console_psp, R.drawable.hero_psp),
    "psvita" to Console(R.drawable.console_psvita, R.drawable.hero_psvita),
    "megadrive" to megadrive,
    "segacd" to megadrive,
    "sega32x" to megadrive,
    "saturn" to Console(R.drawable.console_saturn, R.drawable.hero_saturn),
    "dreamcast" to Console(R.drawable.console_dreamcast, R.drawable.hero_dreamcast),
    "xbox360" to Console(R.drawable.console_xbox360, R.drawable.hero_xbox360),
    "arcade" to arcade,
    "neogeo" to arcade,
    "steam" to Console(R.drawable.console_steam, R.drawable.hero_steam),
    "epic" to Console(R.drawable.console_epic, R.drawable.hero_epic),
    "gog" to Console(R.drawable.console_gog, R.drawable.hero_gog),
    "windows" to Console(R.drawable.console_windows, R.drawable.hero_windows),
    "pc" to Console(R.drawable.console_pc, R.drawable.hero_pc),
    "androidgames" to Console(R.drawable.console_androidgames, R.drawable.hero_androidgames),
    "androidapps" to Console(R.drawable.console_androidapps, R.drawable.hero_androidapps),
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
            bitmap.prepareToDraw()
            bitmap.asImageBitmap().also { if (isLarge) large.put(id, it) else small[id] = it }
        }
    }

    /** Reads the models of [systemIds] before anything asks for them. */
    suspend fun warm(context: Context, systemIds: Collection<String>) =
        systemIds.mapNotNull(::consoleOf).distinct().forEach { read(context, it.tile, isLarge = false) }
}

/** One of those pictures. It fades in the first time it is read, and is simply there every time after. */
@Composable
fun Bundled(
    @DrawableRes id: Int, modifier: Modifier = Modifier, isLarge: Boolean = false, tint: Color? = null, description: String? = null,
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
                colorFilter = tint?.let { ink -> ColorFilter.tint(ink) },
            )
        }
    }
}

/** A mark of the icon family cut out of the same porcelain as the models, for a platform without one. */
@Composable
fun RaisedMark(@DrawableRes icon: Int, size: Dp, modifier: Modifier = Modifier) {
    val shade = Loft.colors.scrim
    val side = RAISED_SIDE
    Box(modifier, Alignment.Center) {
        LoftIcon(icon, Modifier.graphicsLayer { translationY = this.size.height * 0.1f; alpha = 0.2f }, size, shade)
        LoftIcon(icon, Modifier.graphicsLayer { translationY = this.size.height * 0.05f }, size, side)
        LoftIcon(icon, Modifier.graphicsLayer { translationY = this.size.height * 0.025f }, size, side)
        LoftIcon(icon, size = size, tint = Color.White)
    }
}

private val RAISED_SIDE = Color(0xFFC3CDE8)
