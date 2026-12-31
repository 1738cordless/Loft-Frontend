package dev.cordless.loft.core.settings



/**
 * More themes by Loft. Their names are Japanese words like Shiro and Kuro, and like those two they never change:
 * whoever customizes one gets a copy.
 */
val MoreThemes = listOf(
    ThemeRecipe(
        "sora", "Sora", near = 252, far = 228, tint = 2, tintHue = 240, fill = GroundFill.Fade, pattern = GroundPattern.Waves, patternSize = PatternSize.Bold,
        drifts = true, scene = SceneKind.Wave, corners = CornerKind.Round, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "umi", "Umi", dark = true, near = 200, far = 258, tint = 6, tintHue = 235, fill = GroundFill.Fade, pattern = GroundPattern.Waves, patternSize = PatternSize.Bold,
        drifts = true, scene = SceneKind.Wave, surface = SurfaceKind.Glass, cursor = CursorKind.Glow, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "sakura", "Sakura", near = 2, far = 338, vivid = 8, tint = 3, tintHue = 350, fill = GroundFill.Fade, pattern = GroundPattern.Rings, drifts = true,
        scene = SceneKind.Disc, corners = CornerKind.Round, icons = IconKind.Accent, shelf = ShelfKind.Arc,
    ),
    ThemeRecipe(
        "matcha", "Matcha", near = 142, far = 118, vivid = 6, tint = 6, tintHue = 115, pattern = GroundPattern.Hive, patternSize = PatternSize.Bold,
        surface = SurfaceKind.Flat, scene = SceneKind.Disc, icons = IconKind.Accent, cards = CardKind.White,
    ),
    ThemeRecipe(
        "yuhi", "Yuhi", dark = true, near = 38, far = 350, tint = 5, tintHue = 10, fill = GroundFill.Deep, pattern = GroundPattern.Stripes, patternSize = PatternSize.Bold,
        scene = SceneKind.Disc, shelf = ShelfKind.Arc, icons = IconKind.Accent, corners = CornerKind.Round,
    ),
    ThemeRecipe(
        "budo", "Budo", dark = true, near = 312, far = 272, tint = 6, tintHue = 295, fill = GroundFill.Fade, pattern = GroundPattern.Pads, drifts = true,
        shelf = ShelfKind.Turn, icons = IconKind.Accent, cursor = CursorKind.Glow,
    ),
    ThemeRecipe(
        "sumi", "Sumi", vivid = 0, pattern = GroundPattern.None, surface = SurfaceKind.Flat, corners = CornerKind.Square, frame = FrameKind.Slim,
        cursor = CursorKind.Plain, cursorWidth = 1, dock = DockKind.Marks, bars = BarKind.Bare, capitals = true, scene = SceneKind.Band, marquee = MarqueePlace.Corner,
    ),
    ThemeRecipe(
        "kin", "Kin", dark = true, near = 84, far = 62, vivid = 8, tint = 1, tintHue = 80, pattern = GroundPattern.Peaks, frame = FrameKind.Slim,
        cursor = CursorKind.Corners, cards = CardKind.Black, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "ramune", "Ramune", near = 192, far = 222, vivid = 8, tint = 2, tintHue = 200, fill = GroundFill.Deep, pattern = GroundPattern.Rings, patternSize = PatternSize.Bold,
        drifts = true, surface = SurfaceKind.Glass, corners = CornerKind.Round, scene = SceneKind.Plain, icons = IconKind.Accent,
    ),
    ThemeRecipe(
        "momiji", "Momiji", near = 42, far = 24, vivid = 9, tint = 5, tintHue = 62, pattern = GroundPattern.Crates, frame = FrameKind.Wide,
        shelf = ShelfKind.Turn, icons = IconKind.Accent,
    ),
)
