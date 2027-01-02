# Changelog

What changed for players, newest first.

## 0.8.15 — Loft Dev

- Back on the Home grid opens Quick Apps too. Recent and All apps have larger icons. Pick Top or Bottom when both panels are available, or press Back to return to the same spot.
- Cover focus moves at once. Backgrounds and marquees wait for a short pause before changing, so you can skim past several games without flashing their artwork.
- Tall Switch covers sit closer together in Real box layouts. Wide spacing and custom cover shapes are unchanged.
- Add your own iiDB key in Settings to find covers, backgrounds and logos alongside SteamGridDB. Start a search to fill missing details such as year, developer and publisher on confident matches, even for games that already have pictures. Scanning folders and browsing stay offline.

## 0.8.14 — Loft Dev

- When a launcher takes the other display back during startup, Loft checks again after drawing its first frame. It retries once, not while a game or app is launching.
- Nintendo uses the handheld's physical buttons by default: X opens Game info on a ROM, Y swaps screens, B confirms and A goes back. Pads reporting literal X/Y letters can opt in under Settings → Look → Nintendo X/Y.
- New Home grids stay blank until you pin something, including after the first library scan. Existing layouts stay in place.
- Quick Apps uses the available width with six pin slots and Recent directly below. Lists and artwork grids reveal the next row instead of jumping a page. Large, equal-width cover shelves need less memory to lay out.
- Settings uses grouped lists with a page for each category. In Customize, moving through choices previews them; confirm to apply or go back to cancel.
- Top and Bottom can share a wallpaper or have separate media, fit, dim and blur. Transparent keeps the image sharp behind the controls. Vellum, Atrium, Desk Lamp, Blue Hour and the accent pairs have new finishes; Kuro, Shiro and saved edits stay intact.

## 0.8.13 — Loft Dev

- Back from Platforms opens four Quick Apps slots, Recent and a scrollable grid of all apps. Choose an empty slot to pin an app, or hold a pinned icon to unpin it.
- On Nintendo, B confirms and A goes back. X opens Game info on ROMs, Y swaps paired screens and Select keeps the game menu. For controllers that report X/Y by position, change the mapping in Settings.
- Game info brings together play history, title correction and saved metadata. A gamelist can provide more details than an artwork match.
- Browsing Settings previews choices without applying them. Look → Customize opens the current theme at Media. Custom backgrounds hide the stock animation choices until removed.
- Refined Atrium and Blue Hour, widened the glass opacity range and matched the play statistics bar to the theme. Hinge light follows selected app icons on visible paired screens only.
- Smoothed platform focus changes, bounded the shade behind fading titles and softened repeated navigation sounds.

## 0.8.12 — Loft Dev

- Press Back on the Platforms shelf for an Apps tray. It prefers the lower panel even after a swap, and stays on Loft when another app covers a display. Back closes it without leaving the shelf.
- Start, Select and artwork sheets now open and reverse with one motion. Settings changes as a page instead of lifting each icon separately.
- Shortened the wait on platform exits and quick reversals. Rapid browsing keeps fewer fading pictures alive.
- Artwork previews show the focused original instead of enlarging a thumbnail. SteamGridDB platform searches filter for console titles, including when editing the search.
- Refined Home navigation and previews. The theme gallery takes its colours from Loft spaces including Atrium, Desk Lamp and Blue Hour.

## 0.8.11 — Loft Dev

- Kept page outlines behind the dock and separate from popup focus. Reduced repeated menu construction on D-pad steps.
- Gave the Home and Apps quick menu a shelf of shortcuts and separated the battery level from the charge gauge.
- Browse six built-in themes, including Asagi, Kohaku and Fuji. Preview Two colour, Plain, Corners or Glow and choose default or saved custom colours.
- Settings opens on a category grid and remembers focus per section. Short menus fit the available actions.
- Preview folders, recent games and widgets on Home, choose custom app artwork and see which pins a move will affect.
- Both screens share artwork reads. Fast scrolling skips intermediate backgrounds without changing the final image size.
- Space has its own keyboard row. Xbox X / Switch Y deletes; Xbox Y / Switch X submits.

## 0.8.10 — Loft Dev

- Platforms passes the selected marquee screen to games. If a logo is missing, its name appears there instead. Recent games can be hidden and restored separately.
- Start is for the page. Select a game for Artwork, Recenter and a Loft-only name. Back saves framing. Artwork opens the closest match, with a way to choose another, and prioritizes the focused original on both screens.
- Revised status, focus, outline editing, menu navigation and expanded Home app tiles. Added a Vita3K+ launch definition for installed titles; handheld checks are pending.

## 0.8.9 — Loft Dev

- Background searches rank detail left after cropping, flag short banners, and retain original screenshot fallbacks up to 3840 pixels.

- Choose Top, Bottom, Both or Off under Marquee screen for platforms and games. The logo and shadow stay together on the chosen display when controls swap. Enabled marquees no longer add text titles or substitute a name for a missing logo.

## 0.8.8 — Loft Dev

- The artwork gallery loads the original background after focus settles. The stage keeps standard SteamGridDB banners at native resolution. Sharpen backgrounds rechecks short older downloads even if they were marked complete.
- Includes the carousel, Cross, visibility and theme changes below.

## 0.8.7 — Loft Dev candidate

- Choose Top, Middle or Bottom separately for platform and game carousels. Bottom puts scraped logos above the covers; Top puts them below. The stage marquee stays independent.
- Cross keeps the vertical list on the left without a second platform strip. Game browsing no longer needs a separate title banner.
- Hide and restore platforms without removing games. Refined theme controls, cover loading and focus motion.

## 0.8.6 — Loft Dev

- Cross browses platforms vertically. Right opens the game list under the system strip; Left returns. Choose a SteamGridDB backdrop to check the original rather than the small gallery preview before saving.

- The Home cursor carries its highlight and plus together. Look now has empty squares, outline width, and a choice of full hints, face buttons only, or none.
- Themes starts with New, From code and Customize. Make a theme from a picture inside Colors. Kuro, Shiro and Sumi remain in the gallery alongside saved themes.
- Platforms opens without the extra paper overlay. Start includes a centered Settings shortcut on the tab rail and a custom platform order.
- Imported wallpapers can display without a tint at zero dim. Resized app pins use the icon’s color; set their artwork from Home.
- Select an installed Android app to request uninstall through Android. Removing a Home shortcut stays separate. ROM folders remain read-only.

## 0.8.5 — Loft Dev

- Home now lets you reach every empty cell in Continuous and Pages, including after swapping screens.
- Choose Glass or Transparent under Themes → Shape. Tune tint independently of the wallpaper and adjust Glass blur with a live dock preview.
- Platform cards have tighter corners and no extra frame or caption. Logo cards use saved logos or icons where there is no cover.
- Cross uses vertical games with the selected title or marquee beside them. See minutes and launches, with optional stats for the game carousel.
- Backgrounds preserve more detail. Scrolling reuses image metadata and waits less after fast directional input.

## 0.8.4 — Loft Dev

### Sharper backgrounds

- **Backgrounds are stored as they come**, without being packed a second time. Ones that are lower than your screen are
  enlarged with care instead of being stretched soft.
- **The whole picture is no longer darkened.** Only a soft shade right behind a game's name stays, so it can be read.
- **Sharpen backgrounds** gets the same pictures again in full quality for art from older versions. It is on the Get game
  art page, and your own pictures stay as they are.

### Home

- **The top screen has more pages of 24 tiles**, and up to four of them. On the bottom screen that makes eight.
- **Endless scroll**, which was called Continuous, lets a tile stand anywhere. Going back to Pages moves tiles off the page
  edges without losing any, and Home no longer drifts to the middle.
- **Hold to move works on shelves too.** What you hold rises off the page, on the grid as well.
- **A size changes only when you pick it.** Left and right just show what it would look like.

### Covers and icons

- **A cover is a cover.** Platforms and games show their cover, and icons are for Home and for apps.
- **Android apps and games keep their own icon** on their platform, until you give them a cover.
- The square platform cards have tighter corners.

### Look

- **A new bar** for time, date, Wi-Fi and battery, with the percentage inside the battery.
- **Lighter menus**: icons rest on quiet plates, and the box you are on rises and lights up.
- **Dynamic outline**, under Settings, Look: it takes the colors of what it stands on, and light runs around it.

### Screens

- **Swap is on the left face button**: Y with the Nintendo layout, X with the Xbox layout. In menus the same button opens
  Settings. What that button did before, like Options and deleting a letter, is on the upper face button.
- **Swapping is steady**: the clock and the button hints stay where they are, and nothing changes its size on the way.
- **With swapped screens the intro starts on the top screen**, and the light falls in from between the screens.

## 0.8.3 — Loft Dev

### Smoother and lighter

- **Loft rests sooner.** After a button press it kept drawing for more than six seconds because of the slow colors in the
  outline. Now it is still after about one and a half, which leaves more battery and a cooler device.
- **A moving background stops while a picture hides it**, and is there again the moment the picture leaves.
- **Games get more memory.** Loft lets go of pictures nobody sees shortly after a game or another app opens, and only loads
  the cards of platforms you have games for.
- Loft's cover has an icon of its own in the platform menu.

## 0.8.2 — Loft Dev

- **SeedlessDS and WatermelonDS are the launch options for DS.** melonDS is gone. Add your DS folder in SeedlessDS or
  WatermelonDS once, then start games from Loft.
- **Launch options has an icon of its own**, a rocket. The controller only stands for the controller.

## 0.8.1 — Loft Dev

### Games open on the right screen

- **Top is always the top screen now**, also after a swap. DS and 3DS games, which choose their own screens, begin there too.
- **WatermelonDS and melonDS are the launch options for DS.** DeSmuME is gone. Emulators you could still add are listed
  below the ones you have.

### Sharper art

- **Backgrounds are up to four times as sharp.** Loft asks for the large version first and keeps every line of it. Getting
  art again replaces the small ones Loft chose itself.
- **Move and zoom**: pick which part of a background, cover or icon shows. Open Artwork, choose the picture, then Move and zoom.
- **Only square covers** are offered for platforms with square cards, like DS and 3DS. Tall ones show only when there is
  no square one.

### Home

- **Pages or Continuous**: turn whole pages, or slide along with the outline. It is under Settings, Look, Home.
- The page dots and the empty boxes are gone. The empty places only show while you move something.
- After a swap Home begins at the left edge, and the outline stops after your last tile.
- **Pictures, GIFs and live wallpapers are picked in the file manager**, which opens in your own storage. Picking one after a
  swap works now too.
- The clock tile no longer cuts off the day.

## 0.8.0 — Loft Dev

### White, gray and black

- **Loft's own look has no color of its own anymore.** Shiro is white and gray with graphite, Kuro is black with silver, on
  every page, in every menu and in the intro. The blue and violet from before is still there under Themes, as the color
  pair Iris.
- **The console on the top screen matches its card** in every theme: the same colors, above and below.
- Sumi is printed on warm paper now.

### Your backgrounds, on both screens

- **The background of a platform or game fills both screens**, behind the cards too, and goes along when you swap. Without
  one, the theme's own background shows.
- **With one screen it is a single picture** from edge to edge, behind the marquee and the cards.
- **The marquee goes where you want it**: in the middle, bottom left or bottom right. Press Start on Platforms and choose Marquee place.
- **Square covers for platforms with square boxes**, like DS and 3DS. Getting covers again replaces tall ones from
  SteamGridDB when there is a square one. Covers you picked yourself are kept.

### Getting around

- **Lists run to the edge of the screen.** Nothing is cut off where the bar was, and the bar only comes up with L or R.
- **The top face button swaps the screens on every page**, not only on Home. Favorites are in the menu of a game.

### Cleaner bars

- **The clock and the button hints stay on the top screen** when you swap, just like with one screen.
- **The clock bar is new**: the time on a light bar, closed by a plate with Wi-Fi and battery.
- **The button hints are only icons and words now**, without a bar behind them.
- The L and R marks are gone from the side of Settings. The buttons still switch sections.

### Emulators

- **melonDS and its copies are found by themselves**, also WatermelonDS and other versions with a name of their own. The
  same goes for copies of Eden, Azahar, PPSSPP and Dolphin.
- WatermelonDS only opens games it knows: add your DS folder in WatermelonDS once, then start games from Loft.

## 0.7.0 — Loft Dev

### Themes are yours to change

- **Customize any theme**, also Shiro, Kuro and the rest of Loft's. What you change stays with that theme, and a small
  mark shows it is changed. One button puts a single setting back to how it came, and "Reset to original" puts back all.
- **Save as a new theme** keeps a look under a name of your own.
- **Backgrounds that move.** Glow, Waves, Bubbles, Confetti, Stars, Light beams, Blocks and Rain, in the colors of your
  theme, on both screens or one, with a speed and a strength. They rest with Reduce motion.
- **Your own moving background**: a picture, a GIF or a short video without sound, for each screen. Fill the screen or
  show all of it, dim it and blur it.
- Most of Loft's themes have a background that fits them now: Umi has its sea, Budo its stars, Ramune its bubbles.

### Pictures on Home

- **Several pictures in one tile** that take turns, as fast as you like, GIFs too.
- Choose which part stays in sight, add a photo border or a caption, and show it on the whole top screen.

### Getting around

- **Every place fills the lower screen.** Home, Platforms and Apps are whole pages now, not a panel in front of something,
  and the top screen keeps to the picture and the name.
- **With one screen, Home and Apps are whole pages too**, with tiles a third larger. Two pages of Home stand side by side.
- **The bar with Home, Platforms and Apps is at the bottom** and only shows when you press L or R. A small grip marks
  where it is, and a finger can bring it up too.
- **Up goes into a platform.** Down, in a line of games, comes back out.
- **Settings is one press away.** Start has a large Settings box, and every menu has a cog in its corner: press the button
  beside it from anywhere on the page.

### Platforms

- **Start on a platform is about all of them.** The page is called Platforms. It has the look of the row, the look of the
  games on every platform at once, and a list of all platforms with the emulator each one opens in.
- **Select stays with the one platform**: its artwork, launch options, games and covers.
- **Cover shapes.** Each platform starts with the shape of its real box: square for DS, a poster for Steam, and so on. Pick
  square, poster, portrait, landscape or wide instead, for one platform or for all. Covers are never cut off: one that
  has another shape is shown whole. Cards of platforms are always square.
- **Artwork is looked for in the shape that fits**, so a DS game gets a square cover when there is one.
- **Launch options for every platform and every game.** The emulator and, with two screens, the screen it opens on.
- **More emulators and cores**, so every platform has at least one way to launch. New are WatermelonDS, MAME4droid, ScummVM,
  Bannerlator, Amiberry, C64.emu, MSX.emu and fourteen RetroArch cores. When none is installed, Loft names the one to get.
- A platform with only a few games shows them large, in the middle.
- New cards for Epic Games, Android Games and Switch 2.

### Smoother

- **Pages are put together before they move.** Opening Settings, a menu or a platform, and swapping the screens, used to
  lose the first part of their movement.
- The name or marquee on the top screen travels in the direction you move, and backgrounds flow into each other.
- Loft's own screens are prepared by Android after an update, so a page opens as quickly the first time as later.

## 0.6.1 — Loft Dev

- The Updates page shows both versions in full. They were cut off when an update was waiting.

## 0.6.0 — Loft Dev

### Menus

- **Start is new.** What you were on stands on top as a large card with its picture, ready to play or open. Under it are
  the things you can do with it, and then Loft itself: Search, Settings, Themes, Sounds, Swap and Surprise me.
- **Tabs stand down the side** of a page instead of above it. L and R turn them, and Left leads to them.
- **Select** has fuller pages without holes, and the top screen stays as it is while a page opens.

### Settings

- **The sections are always in sight** down the left side, with their boxes beside them. L and R go from one to the next
  from anywhere. There are six now: Look, Feel, Screens, Library, Artwork and About.
- **Better pictures on the top screen**: a controller with your button labels, Home as a grid or as shelves, your theme on
  both of its screens.
- **Home button.** Under Screens you can let the Home button open Loft. It is off until you turn it on, Android asks you
  which app you want, and turning it off gives Home back.
- Scanning again and Hidden games can be reached from Settings too, and so can Home as a grid or as shelves.

### Home

- **Tiles come in four sizes**: small, tall, wide and big. Their neighbors make room, and dots show which page you are on.
- A new Home starts with a clock, your play time and room for a picture, and fills up with your platforms and a few games
  as soon as Loft knows them. One you have already changed is left alone.

### Smaller things

- All three ways to make a theme can be seen with their names at once, and every tab of the theme maker fits.
- Covers for a platform are now looked for as squares, like the platforms themselves.
- Platforms on Home show their picture right after Loft starts. They could stay blank until you visited another tab.
- Some words in setup were cut off or ran over the corner of the picture.

## 0.5.0 — Loft Dev

### Themes and looks

- **Twelve themes.** Next to Shiro and Kuro there are Sora, Umi, Sakura, Matcha, Yuhi, Budo, Sumi, Kin, Ramune and
  Momiji. Open Themes from Start or from Settings → Look. Moving over a theme dresses the top screen in it, and one press
  puts it on.
- **Make your own theme.** Start from any theme, from the colors of a picture of yours, or from a code. Everything
  changes while you turn it: light or dark, two accent colors, background, print and its size, your own picture on each
  screen, surface, corners, frames, outline, icons, platform cards and what the status bar shows. Undo takes everything back.
  Loft's own themes are never changed; you always work on a copy.
- **Layouts.** A theme can also set how the platform carousel stands (straight, in an arc or turned), the shape on the top
  screen, 3D or flat dock icons, bars with or without a panel, and where the marquee goes, how large it is and how dark
  the picture behind it gets.
- **Moving backgrounds.** The print can drift slowly. It rests when nobody presses anything, and with Reduce motion.
- **Theme codes.** Every theme has a short code. Share it, and someone else can type or paste it. Pictures are not part
  of a code.
- **Day and night.** Press Select on a theme to use it only at night, from 7 PM to 7 AM.
- **Platforms are a carousel of large squares.** The one in front is twice the size of its neighbors. The top screen
  shows the background and the marquee, or the console and the name until there are any. The other views are still under
  Start.
- **All 30 platform cards were built again from scratch**, each closer to the real hardware, in a complete white set and
  a complete black one. A theme takes the set that matches it, or the one you choose.
- **Games without art have covers of their own.** Seven designs in the colors of your theme, chosen by the title, so a
  game always keeps its cover.
- **The intro.** Four letters drop in, the bar snaps to them, and both screens open. Any button skips it, and Settings →
  Look turns it off.
- **The idle screen.** After five minutes without a press, the top screen shows the clock over your own art and the lower
  one goes dark. The next press only wakes them. Change the time or turn it off under Settings → Look.
- **New Wi-Fi and battery icons.** Wi-Fi shows how strong the signal is. The battery shows its level and its bolt.
- **Settings** draw what they change on the top screen, and Home, menus, setup and the pages for one screen were gone
  over again. Names, small icons and boxes that were cut off now fit.

### Your games

- **Order and selection.** Sort any shelf by name, last played, most played or recently added, and show only favorites,
  games you never played or games with more than one version. L2 and R2 jump from letter to letter.
- **Your play time.** This week day by day, your most played games and your platforms. Open it from the Playtime tile.
- **Surprise me** picks a game you may have forgotten about.
- **Collections** can stand on Home, and the games inside them can have your own order.
- **More than one game folder.** Add a memory card or a second folder, and tell Loft which platform a folder with an
  unknown name belongs to. Loft only reads them.
- **Stored pictures.** See how much room covers and other art take for each platform, set a limit and clear them.
- **Versions of the same game** say which one they are: region, disc, revision, demo and so on.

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
