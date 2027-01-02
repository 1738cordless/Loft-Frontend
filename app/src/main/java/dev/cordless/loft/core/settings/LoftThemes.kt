package dev.cordless.loft.core.settings

/** The light in the loft, from the roof windows down to the workbench. IDs also identify saved edits. */
internal val CuratedThemes = listOf(
    // Frosted skylight. Keep the cyan on the rim, not across the whole pane.
    ThemeRecipe(
        "loft-asagi", "Atrium", near = 192, far = 242, vivid = 6, tint = 2, tintHue = 209,
        pattern = GroundPattern.Grid, patternSize = PatternSize.Fine, surface = SurfaceKind.Glass, glassBlur = 5, glassTint = 3,
        corners = CornerKind.Soft, frame = FrameKind.Slim, icons = IconKind.Mono, scene = SceneKind.Plain, dock = DockKind.Marks,
    ),
    // A pool of brass light with a copper edge on a walnut desk.
    ThemeRecipe(
        "loft-kohaku", "Desk Lamp", dark = true, near = 91, far = 38, vivid = 6, tintHue = 50, tint = 2,
        pattern = GroundPattern.None, surface = SurfaceKind.Transparent, glassTint = 5, corners = CornerKind.Soft, frame = FrameKind.Slim,
        cursor = CursorKind.Glow, cursorWidth = 1, icons = IconKind.Accent, dock = DockKind.Marks, scene = SceneKind.Plain,
    ),
    // Charcoal after sunset. The last blue and lilac light catches only the corners.
    ThemeRecipe(
        "loft-fuji", "Blue Hour", dark = true, near = 249, far = 293, vivid = 7, tintHue = 273, tint = 2,
        pattern = GroundPattern.None, surface = SurfaceKind.Glass, glassBlur = 5, glassTint = 3,
        cursor = CursorKind.Corners, icons = IconKind.Accent, frame = FrameKind.Slim, scene = SceneKind.Plain, dock = DockKind.Marks,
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
    // Warm tracing paper, graphite lines, open margins.
    ThemeRecipe(
        "sumi", "Vellum", vivid = 0, tint = 3, tintHue = 88, pattern = GroundPattern.None, surface = SurfaceKind.Flat, corners = CornerKind.Soft, frame = FrameKind.Slim,
        cursor = CursorKind.Plain, cursorWidth = 1, dock = DockKind.Marks, bars = BarKind.Bare, icons = IconKind.Mono, scene = SceneKind.Plain, marquee = MarqueePlace.Left,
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
