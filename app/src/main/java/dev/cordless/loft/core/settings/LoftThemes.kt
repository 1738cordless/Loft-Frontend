package dev.cordless.loft.core.settings

/** A second shelf alongside the three neutrals. Older originals below keep their exact recipes. */
internal val CuratedThemes = listOf(
    // Sea glass: cool, translucent panels over a still blue-green print.
    ThemeRecipe(
        "loft-asagi", "Asagi", near = 191, far = 245, tint = 4, tintHue = 205, fill = GroundFill.Fade,
        pattern = GroundPattern.Waves, patternSize = PatternSize.Bold, surface = SurfaceKind.Glass,
        corners = CornerKind.Round, icons = IconKind.Accent, scene = SceneKind.Wave, shelf = ShelfKind.Arc,
    ),
    // Amber: fine, warm brackets against a dark grid.
    ThemeRecipe(
        "loft-kohaku", "Kohaku", dark = true, near = 80, far = 42, tintHue = 56, tint = 4,
        pattern = GroundPattern.Grid, surface = SurfaceKind.Flat, corners = CornerKind.Square, frame = FrameKind.Slim,
        cursor = CursorKind.Corners, icons = IconKind.Accent, dock = DockKind.Marks, scene = SceneKind.Disc,
    ),
    // Wisteria: a violet glow with deep, unprinted space around the artwork.
    ThemeRecipe(
        "loft-fuji", "Fuji", dark = true, near = 298, far = 334, tintHue = 290, tint = 5, fill = GroundFill.Deep,
        pattern = GroundPattern.None, surface = SurfaceKind.Transparent, glassTint = 6, cursor = CursorKind.Glow,
        scene = SceneKind.Plain, shelf = ShelfKind.Turn, icons = IconKind.Accent,
    ),
)


/**
 * More themes by Loft. Their names are Japanese words like Shiro and Kuro, and each has one thing it is about: a hue, a
 * shape and mostly something that lives in its background. What a player changes about one is kept apart from it.
 */
val MoreThemes = listOf(
    // The sky: light that wanders like clouds.
    ThemeRecipe(
        "sora", "Sora", near = 252, far = 228, tint = 2, tintHue = 240, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Glow, pace = 4, presence = 7, scene = SceneKind.Wave, corners = CornerKind.Round, icons = IconKind.Accent,
    ),
    // The sea at night.
    ThemeRecipe(
        "umi", "Umi", dark = true, near = 200, far = 258, tint = 6, tintHue = 235, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Waves, pace = 4, presence = 8, scene = SceneKind.Plain, surface = SurfaceKind.Glass, cursor = CursorKind.Glow, icons = IconKind.Accent,
    ),
    // Cherry blossom, coming down slowly.
    ThemeRecipe(
        "sakura", "Sakura", near = 2, far = 338, vivid = 8, tint = 3, tintHue = 350, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Confetti, pace = 3, presence = 5, scene = SceneKind.Disc, corners = CornerKind.Round, icons = IconKind.Accent, shelf = ShelfKind.Arc,
    ),
    // Green tea: flat, warm and still.
    ThemeRecipe(
        "matcha", "Matcha", near = 142, far = 118, vivid = 6, tint = 7, tintHue = 115, pattern = GroundPattern.Hive, patternSize = PatternSize.Bold,
        surface = SurfaceKind.Flat, scene = SceneKind.Disc, icons = IconKind.Accent, cards = CardKind.White,
    ),
    // The last light of the day.
    ThemeRecipe(
        "yuhi", "Yuhi", dark = true, near = 38, far = 350, tint = 5, tintHue = 10, fill = GroundFill.Deep, pattern = GroundPattern.None,
        living = LivingKind.Glow, pace = 3, presence = 8, scene = SceneKind.Disc, shelf = ShelfKind.Arc, icons = IconKind.Accent, corners = CornerKind.Round,
    ),
    // Grapes, and the night sky over them.
    ThemeRecipe(
        "budo", "Budo", dark = true, near = 312, far = 280, tint = 7, tintHue = 300, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Stars, pace = 5, presence = 10, shelf = ShelfKind.Turn, icons = IconKind.Accent, cursor = CursorKind.Glow,
    ),
    // Ink on paper, and nothing else.
    ThemeRecipe(
        "sumi", "Sumi", vivid = 0, tint = 3, tintHue = 85, pattern = GroundPattern.None, surface = SurfaceKind.Flat, corners = CornerKind.Square, frame = FrameKind.Slim,
        cursor = CursorKind.Plain, cursorWidth = 1, dock = DockKind.Marks, bars = BarKind.Bare, capitals = true, scene = SceneKind.Band, marquee = MarqueePlace.Left,
    ),
    // Gold on black, with light across it.
    ThemeRecipe(
        "kin", "Kin", dark = true, near = 84, far = 62, vivid = 8, tint = 1, tintHue = 80, pattern = GroundPattern.None,
        living = LivingKind.Beams, pace = 3, presence = 4, frame = FrameKind.Slim, corners = CornerKind.Square, cursor = CursorKind.Corners, cards = CardKind.Black,
        icons = IconKind.Accent,
    ),
    // Soda in a glass bottle.
    ThemeRecipe(
        "ramune", "Ramune", near = 180, far = 205, vivid = 8, tint = 3, tintHue = 190, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Bubbles, pace = 5, presence = 7, surface = SurfaceKind.Glass, corners = CornerKind.Round, scene = SceneKind.Plain, icons = IconKind.Accent,
    ),
    // Autumn leaves, as Loft's own boxes.
    ThemeRecipe(
        "momiji", "Momiji", near = 42, far = 24, vivid = 9, tint = 6, tintHue = 62, pattern = GroundPattern.None,
        living = LivingKind.Blocks, pace = 3, presence = 4, frame = FrameKind.Wide, shelf = ShelfKind.Turn, icons = IconKind.Accent,
    ),
) + CuratedThemes
