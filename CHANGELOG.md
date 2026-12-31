# Changelog

What changed for players, newest first.

## 0.4.0 — Loft Dev

Loft scans your games once by itself after this update, so the new platforms appear without you doing anything.

- **A completely new look.** Tiles, bars and menus are raised pieces with real edges and shadows, lying in a tray. A
  thick two-colour outline shows where you are. Shiro is white, Kuro is black, and both were redrawn from scratch.
- **Every platform has its own 3D model.** It stands on the platform's tile, and large on the top screen beside the
  name. A game without art shows the console it runs on.
- **The dock** has three 3D icons and sits next to the hinge on two-screen devices, with the name of the focused item
  beside it. Press Up at the top of a page to reach it. On one screen it stays at the bottom.
- **Clock, Wi-Fi, battery and button hints** are floating bars with clear, coloured icons.
- **Sounds.** Moving, choosing, going back, opening pages, switches, errors, launching and swapping screens each have
  their own short sound. Change the volume or turn them off under Settings → Sound.
- **Platforms.** The bottom screen shows only the platform tiles. The top screen shows the background and the marquee,
  or the name when there is no marquee yet.
- **Start and Select** open pages of boxes instead of lists. Settings and the update pages match them.
- **Setup.** One large page on the bottom screen, a new intro, and a loading bar that fills with blocks. Storage is
  called Internal Storage and SD Card.
- **Scanning** reads several folders at a time and looks inside subfolders. Firmware, BIOS files, updates, installers
  and folders that are no platform are passed over without a warning. Platforms without games stay hidden.
- **More platforms.** The list grows from 32 to 62, with Epic, Steam, Android games, Android apps, IBM PC, Xbox 360
  and Switch 2. Installed Android games are listed without a folder.
- **Search** the whole library from Start, with Loft's own keyboard for the controller. Before you type, it offers
  what you played last.
- **Collections.** Favourites, recently played games and shelves of your own stand in front of the platforms. Add a
  game from its Select page. Turn them off under Start, on the covers page.
- **Scan again** from Start whenever you add games.
- A game or platform you gave its own emulator says so on its Launch with box.
- **Hide a game** from its options and bring it back under Hidden games. The file is never touched.
- **ROM details** show the name, size, kind of file and folder of a game.
- **Artwork.** Found pictures are shown in their own shape and tried on the top screen before you choose.
- Loft waits until you let go of the button before it opens an app or game, so Android no longer reports it as
  not responding.

## 0.3.0 — Loft Dev

- Pick internal or available SD storage for artwork, then select a ROM root with Android’s folder picker.
  Setup can be skipped. Platforms starts empty and shows scanned games instead of samples.
- Pin games and installed apps in the same Home grid. The strip at the top is gone; triggers still jump across it.
- Open the Android tab for Apps, Games and Emulators. Nintendo labels now follow the physical Xbox button positions.
- Press Start to edit the Platforms or Games collection. Select opens the focused item. Choose an emulator for a
  platform or one game, inspect ROM details, and adjust square platform covers, logos and backgrounds.
- Choose individual pictures or request selected artwork types for a platform’s games. Online art uses only
  SteamGridDB with the player’s own key. Live matching and real emulator launches still need handheld testing.
- [What still needs work](BACKLOG.md)

## 0.2.8

- Open Settings → Game art → SteamGridDB to enter or paste your own key. Save checks it with a fixed test search on an unmetered connection.
- Check it again or remove it without revealing it. Keys are encrypted here and excluded from backups.
- This preview tests the connection only. It does not scan your games or download covers yet.

## 0.2.7

- Home keeps three rows on either display. Swapping screens reveals more columns without moving your apps between rows.
- Move sideways or swipe through all 60 spaces. Triggers and the numbered strip jump by section.
- Empty tiles show the backdrop and app icons fill their spaces. Saved positions and launch settings are unchanged.

## 0.2.6

- Home and Platforms now sit in a bottom dock. Open Settings from Start. A numbered strip above Home replaces the dots.
- Y swaps displays on Home instead of undoing edits. Back still cancels a move before placement. The same twelve slots reflow to six columns on a wide panel and four on the squarer one.
- Nintendo now uses B to open or place and A to go back. Xbox uses A to open and B to go back. Hints change with the profile. X remains Options and Y remains Swap on Home.
- Press Start on the platform covers to change the whole browser layout, cover size, spacing, titles and order. Select customizes one platform.

## 0.2.5

- Home starts with five blank pages. Choose any empty space to pin an installed Android app. Empty spaces stay where you left them.
- Hold A or touch and hold to pick up an app. Place it with A or a tap, including on another app to swap. B cancels and Y undoes. L2 and R2 change pages.
- Select opens tile options. Start switches between the grid and your saved shelves, including widgets and photos. Game library entries are still samples, not playable pins.

## 0.2.4

- Auto pairs both screens from either launch screen, even if Android labels the other panel as a monitor or it is still waking up. This also includes a single wired monitor on a dock. Choose Off in Settings → Screens to use just one display.

## 0.2.3

- Launching Loft from the internal (top) screen now opens dual-screen mode on USB-C and bridged handheld bottom panels just as reliably as launching from the bottom screen.
- Added a **Second screen → Always** option in Settings → Screens for handheld add-on panels that report unusual display info.
- Added a single clean retry on launch if iiSU briefly covers the bottom screen while Loft is opening.

## 0.2.2

- Opening Loft from iiSU now keeps both screens open reliably, fixing display tracking when Android moves a window between screens, brief stop transitions that used to close the bottom screen, and second-panel detection on dual-screen handhelds.
- Debug now records fuller screen and display diagnostics to make dual-screen troubleshooting easier.

## 0.2.1

- Dual screen works across both panels again instead of mirroring, and launching Loft from iiSU opens cleanly without stalling or pulling focus from an app on the other screen.
- In-app updates now hand off directly to Android's system installer instead of opening a file manager.
- Dual-screen devices now ask which screen to open an app on (Top or Bottom) by default, with a setting to always pick one screen or override individual tiles and platforms.

## 0.2.0

- The outline is a little thicker, stretches as it travels and has two slowly turning colours. There is only ever one of it, and pages no longer show through each other.
- Changing the theme opens a drop-down, and the new theme spreads across both screens from the hinge.
- Settings: left always goes back to the tabs. A opens a list of choices, or takes hold of a slider.
- Select opens a page about whatever has the outline. For a platform: its own cover picture, colour, icon, layout, sorting and the screen it plays on. L1 and R1 go to the next platform.
- Start opens a page in the middle of the screen with the picture of the game, platform or tile, what you can do with it, and Loft's own settings below.
- Adding an app: choose its size while the top screen shows the real tile, then watch it drop onto the shelf. X adds without the page.
- Tiles come in four sizes: small, tall, wide and big. A short shelf grows when a tile needs the height.

## 0.1.0

The first development preview.

- Two themes: Shiro is light, Kuro is dark. Change them in Settings → Look.
- Loft fills both screens and keeps them in step. L3 + R3 swaps them, and Loft remembers.
- Home is made of shelves you fill with apps and widgets, in the sizes you like.
- Systems can be browsed as a carousel, a cross or a grid. Each system has its own menu. The games are samples for now.
- D-pad and both sticks work everywhere, with a steady pace and an outline that glides from item to item.
- Settings for the theme, button style, sounds, vibration, screens and updates.
- Updates install from inside Loft, after Loft has checked the file.
- A Debug screen shows how your device reports its screens and controllers.
