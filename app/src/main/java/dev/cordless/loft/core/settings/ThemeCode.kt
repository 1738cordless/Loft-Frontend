package dev.cordless.loft.core.settings

import dev.cordless.loft.ui.components.get
import kotlin.enums.EnumEntries

/**
 * A theme as a few letters and figures, short enough to read out or type with a controller. It holds
 * everything but the name and the pictures, which never leave the device.
 */
object ThemeCode {
    /** Without the letters and figures that look alike. */
    private const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val BITS_EACH = 5

    /** The first version knows nothing that moves. Codes that need no more than it are still written in it. */
    private const val FIRST = 1
    private const val VERSION = 4
    private const val GROUP = 5

    fun of(theme: ThemeRecipe): String {
        val bits = Writer()
        val whole = theme.clean()
        val portable = whole.copy(name = "", topPicture = null, bottomPicture = null, bottomStyle = null, from = null)
        val earliest = if (whole.surface == SurfaceKind.Transparent) 3 else FIRST
        val version = (earliest..VERSION).first { Fields(it) { value, _ -> value }.run(whole) == portable }
        bits.put(version, 4)
        Fields(version, bits::through).run(whole)
        val body = bits.values
        return (body + checkOf(body)).map { ALPHABET[it] }.joinToString("").chunked(GROUP).joinToString("-")
    }

    /** The theme behind [text], however it was typed. Null for anything that is not a code this Loft understands. */
    fun read(text: String): ThemeRecipe? {
        val values = text.uppercase().filter { it.isLetterOrDigit() }.map { ALPHABET.indexOf(it) }
        if (values.size <= CHECKS || -1 in values) return null
        val body = values.dropLast(CHECKS)
        if (values.takeLast(CHECKS) != checkOf(body)) return null
        val bits = Reader(body)
        val version = bits.take(4)
        if (version !in FIRST..VERSION) return null
        val theme = try {
            Fields(version) { _, width -> bits.take(width) }.run(ThemeRecipe(""))
        } catch (_: NewerCode) {
            return null
        }
        return theme.takeIf { !bits.isBroken && bits.isDone }?.clean()
    }

    private const val CHECKS = 2

    /** Catches any one wrong letter and two that changed places. */
    private fun checkOf(body: List<Int>): List<Int> {
        var sum = 7
        for ((i, value) in body.withIndex()) sum = (sum * 33 + value * (i + 3) + 1).mod(1021)
        return listOf(sum / 32, sum % 32)
    }

    /**
     * Every choice of a theme in a fixed order. [through] gets each value with its room in bits and gives back the
     * one to use: the same one while writing, and the one that was read while reading. What a newer [version] added
     * comes last and is left as it is by default in an older one.
     */
    private class Fields(private val version: Int, private val through: (value: Int, width: Int) -> Int) {
        fun run(t: ThemeRecipe) = ThemeRecipe(
            id = t.id,
            dark = flag(t.dark), near = through(t.near, 9), far = through(t.far, 9), vivid = through(t.vivid, 4),
            tintHue = through(t.tintHue, 9), tint = through(t.tint, 4),
            fill = one(t.fill, GroundFill.entries), pattern = one(t.pattern, GroundPattern.entries, 5), patternSize = one(t.patternSize, PatternSize.entries),
            drifts = flag(t.drifts), dim = through(t.dim, 4),
            surface = one(t.surface, SurfaceKind.entries), corners = one(t.corners, CornerKind.entries), frame = one(t.frame, FrameKind.entries),
            cursor = one(t.cursor, CursorKind.entries), cursorWidth = through(t.cursorWidth, 3),
            icons = one(t.icons, IconKind.entries), cards = one(t.cards, CardKind.entries),
            scene = one(t.scene, SceneKind.entries), shelf = one(t.shelf, ShelfKind.entries),
            marquee = one(t.marquee, MarqueePlace.entries), marqueeSize = one(t.marqueeSize, MarqueeSize.entries), shade = through(t.shade, 4),
            capitals = flag(t.capitals), bars = one(t.bars, BarKind.entries, 2), dock = one(t.dock, DockKind.entries, 2),
            showsDate = flag(t.showsDate), showsPercent = flag(t.showsPercent),
        ).let { if (version == FIRST) it else it.moving(t) }
            .let { if (version < 3) it else it.copy(glassBlur = through(t.glassBlur, 4), glassTint = through(t.glassTint, 4)) }
            .let { if (version < 4) it else it.copy(customOutline = flag(t.customOutline), outlineNear = through(t.outlineNear, 9), outlineFar = through(t.outlineFar, 9)) }

        private fun ThemeRecipe.moving(t: ThemeRecipe) = copy(
            living = one(t.living, LivingKind.entries, 5), livingPlace = one(t.livingPlace, LivingPlace.entries, 2),
            pace = through(t.pace, 4), presence = through(t.presence, 4),
            pictureFit = one(t.pictureFit, PictureFit.entries, 2), blur = through(t.blur, 4),
        )

        private fun flag(value: Boolean) = through(if (value) 1 else 0, 1) == 1

        /** With room for a few more choices than there are now. */
        private fun <E : Enum<E>> one(value: E, all: EnumEntries<E>, width: Int = 3): E {
            val at = through(value.ordinal, width)
            return all.getOrNull(at) ?: throw NewerCode()
        }
    }

    private class NewerCode : RuntimeException()

    private class Writer {
        val values = ArrayList<Int>()
        private var used = 0

        fun put(value: Int, width: Int) {
            for (bit in width - 1 downTo 0) {
                if (used % BITS_EACH == 0) values += 0
                val shift = BITS_EACH - 1 - used % BITS_EACH
                values[values.lastIndex] = values.last() or ((value shr bit and 1) shl shift)
                used++
            }
        }

        fun through(value: Int, width: Int): Int {
            put(value, width)
            return value
        }
    }

    private class Reader(private val values: List<Int>) {
        private var at = 0
        var isBroken = false
            private set

        /** All that is left is the unused end of the last letter. */
        val isDone get() = values.size * BITS_EACH - at < BITS_EACH

        fun take(width: Int): Int {
            var value = 0
            repeat(width) {
                val letter = values.getOrNull(at / BITS_EACH)
                if (letter == null) isBroken = true
                value = value * 2 + ((letter ?: 0) shr (BITS_EACH - 1 - at % BITS_EACH) and 1)
                at++
            }
            return value
        }
    }
}
