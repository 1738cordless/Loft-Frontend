package dev.cordless.loft.core.settings

/** The light in the loft, from the roof windows down to the workbench. IDs also identify saved edits. */
internal val CuratedThemes = listOf(
    // Daylight through green glass. Fine mullions behind the round panes.
    ThemeRecipe(
        "loft-asagi", "Atrium", near = 166, far = 208, vivid = 7, tint = 4, tintHue = 186, fill = GroundFill.Fade,
        pattern = GroundPattern.Grid, patternSize = PatternSize.Bold, surface = SurfaceKind.Glass,
        corners = CornerKind.Round, icons = IconKind.Accent, scene = SceneKind.Plain, shelf = ShelfKind.Arc,
    ),
    // A pool of brass light with a copper edge on a walnut desk.
    ThemeRecipe(
        "loft-kohaku", "Desk Lamp", dark = true, near = 82, far = 45, vivid = 7, tintHue = 58, tint = 3,
        pattern = GroundPattern.None, surface = SurfaceKind.Flat, corners = CornerKind.Square, frame = FrameKind.Slim,
        cursor = CursorKind.Corners, icons = IconKind.Accent, dock = DockKind.Marks, scene = SceneKind.Disc,
    ),
    // The last blue in the roof window shades into violet indoors.
    ThemeRecipe(
        "loft-fuji", "Blue Hour", dark = true, near = 248, far = 287, vivid = 6, tintHue = 267, tint = 5, fill = GroundFill.Deep,
        pattern = GroundPattern.None, surface = SurfaceKind.Transparent, glassTint = 6, cursor = CursorKind.Glow,
        scene = SceneKind.Plain, shelf = ShelfKind.Turn, icons = IconKind.Accent,
    ),
)


/** Other than Vellum, these earlier starters only surface when saved or scheduled. Keep their colours. */
val MoreThemes = listOf(
    ThemeRecipe(
        "sora", "North Light", near = 252, far = 228, tint = 2, tintHue = 240, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Glow, pace = 4, presence = 7, scene = SceneKind.Wave, corners = CornerKind.Round, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "umi", "Night Pool", dark = true, near = 200, far = 258, tint = 6, tintHue = 235, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Waves, pace = 4, presence = 8, scene = SceneKind.Plain, surface = SurfaceKind.Glass, cursor = CursorKind.Glow, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "sakura", "Rose Glass", near = 2, far = 338, vivid = 8, tint = 3, tintHue = 350, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Confetti, pace = 3, presence = 5, scene = SceneKind.Disc, corners = CornerKind.Round, icons = IconKind.Accent, shelf = ShelfKind.Arc,
    ),
    ThemeRecipe(
        "matcha", "Fern Room", near = 142, far = 118, vivid = 6, tint = 7, tintHue = 115, pattern = GroundPattern.Hive, patternSize = PatternSize.Bold,
        surface = SurfaceKind.Flat, scene = SceneKind.Disc, icons = IconKind.Accent, cards = CardKind.White,
    ),
    ThemeRecipe(
        "yuhi", "West Wall", dark = true, near = 38, far = 350, tint = 5, tintHue = 10, fill = GroundFill.Deep, pattern = GroundPattern.None,
        living = LivingKind.Glow, pace = 3, presence = 8, scene = SceneKind.Disc, shelf = ShelfKind.Arc, icons = IconKind.Accent, corners = CornerKind.Round,
    ),
    ThemeRecipe(
        "budo", "Roof Deck", dark = true, near = 312, far = 280, tint = 7, tintHue = 300, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Stars, pace = 5, presence = 10, shelf = ShelfKind.Turn, icons = IconKind.Accent, cursor = CursorKind.Glow,
    ),
    // The drafting table: warm paper, graphite lines, square edges.
    ThemeRecipe(
        "sumi", "Vellum", vivid = 0, tint = 5, tintHue = 84, pattern = GroundPattern.None, surface = SurfaceKind.Flat, corners = CornerKind.Square, frame = FrameKind.Slim,
        cursor = CursorKind.Plain, cursorWidth = 1, dock = DockKind.Marks, bars = BarKind.Bare, capitals = true, scene = SceneKind.Band, marquee = MarqueePlace.Left,
    ),
    ThemeRecipe(
        "kin", "Footlights", dark = true, near = 84, far = 62, vivid = 8, tint = 1, tintHue = 80, pattern = GroundPattern.None,
        living = LivingKind.Beams, pace = 3, presence = 4, frame = FrameKind.Slim, corners = CornerKind.Square, cursor = CursorKind.Corners, cards = CardKind.Black,
        icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "ramune", "Pool Tile", near = 180, far = 205, vivid = 8, tint = 3, tintHue = 190, fill = GroundFill.Fade, pattern = GroundPattern.None,
        living = LivingKind.Bubbles, pace = 5, presence = 7, surface = SurfaceKind.Glass, corners = CornerKind.Round, scene = SceneKind.Plain, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "momiji", "Woodshop", near = 42, far = 24, vivid = 9, tint = 6, tintHue = 62, pattern = GroundPattern.None,
        living = LivingKind.Blocks, pace = 3, presence = 4, frame = FrameKind.Wide, shelf = ShelfKind.Turn, icons = IconKind.Accent,
    ),
) + CuratedThemes
