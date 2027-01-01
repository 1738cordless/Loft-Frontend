# Loft

Loft is a home for your games on Android handhelds. It is made for a controller first, and for devices with two
screens: the top one shows the game you are looking at, the bottom one is where your hands are.

This is a development preview. Choose the folder that contains your platform folders, for example
`ROMs/gba` and `ROMs/psp`, by selecting `ROMs`. Loft reads the files in place. You can also skip setup and
use Home with Android apps alone. See the [testing and feature checklist](BACKLOG.md) for known gaps.

## What works today

- **Two screens, one app.** Loft fills both displays and keeps them in step. Swap them from any page with the top
  face button, L3 + R3 or the menu. On a single screen, both halves share it.
- **Home.** A grid of tiles in four sizes: apps, games, platforms, collections and widgets. Choose a blank space to add
  one. Hold Open or touch and hold to move it, and its neighbors make room. Settings → Look switches to shelves.
- **Search, order and collections.** Find any game by name from Start. Sort and filter every shelf. Favourites, recent games and your own collections
  stand in front of the platforms.
- **Platforms.** Only platforms with games appear. Start changes the current collection: Platforms on the covers,
  Games inside one platform. Choose Carousel, Cross (XMB) or Grid. Select opens the highlighted item.
- **Launch with.** Choose a platform default or a game override. The catalog includes 62 platform definitions and
  42 emulator definitions. Compatibility depends on the emulator version, file type and device permissions.
- **Android.** Browse launchable apps, games and emulators from the third dock tab.
- **Artwork.** Choose local pictures or connect your own SteamGridDB key under Settings → Artwork.
  Online art is optional and requires an unmetered connection. Pick covers, icons, logos or backgrounds.
- **Twelve themes**, from white and gray Shiro and black Kuro to Sora, Yuhi and Kin, each with one bright outline to follow.
- **Themes of your own.** Change colors, background, shapes, outline, platform cards and the layout of the pages, with
  the result on both screens while you turn it. Start from a theme, a picture or a code, share yours as a code, and use
  another theme at night. Start → Themes.
- **An idle screen** with the clock over your own art, and a short intro. Both can be turned off.
- **Your play time** by day, game and platform, kept on the device, and **Surprise me** for a game you forgot about.
- **A card for every platform**, in the colors of your theme. The same model stands large on the top screen until there is a
  background, and a background you add fills both screens. The marquee goes in the middle, bottom left or bottom right.
- **Sounds** for moving, choosing, launching and more, with a volume of their own.
- **Controller first.** D-pad and both sticks everywhere, a steady scroll speed, and an outline that always shows where you are.
- **Updates inside the app.** Loft checks each new version before Android installs it.

Loft does not include games, BIOS files, keys or emulators. It has no analytics, no tracking and no ads.

## Install

1. Download the APK from [Releases](https://github.com/1738cordless/Loft-Frontend/releases) on your device and open it.
2. Android asks once whether your browser or file manager may install apps. Allow it, then install.
3. Open **Loft Dev**. Later versions arrive through **Start → Settings → About**.

Loft needs Android 11 or newer. It installs beside your other apps and never becomes your home screen unless you turn
that on under Settings → Screens and choose it in Android.

## Controls

| Button | What it does |
| --- | --- |
| D-pad, sticks | Move |
| Bottom face button (Xbox A / Nintendo B) | Open, add or place. Hold to move a Home pin. |
| Right face button (Xbox B / Nintendo A) | Back or cancel a pending move |
| Left face button (Xbox X / Nintendo Y) | Options |
| Top face button (Xbox Y / Nintendo X) | Swap the screens, on every page. With one screen, mark a game as a favorite. |
| L1 / R1 | Previous / next tab, or platform on its page |
| L2 / R2 | Previous / next system or Home section |
| Start | The item in focus with what you can do with it, and Search, Settings, Themes and more |
| Select | The highlighted platform or game, including artwork, Launch with and game file details |
| L3 + R3 | Swap screens |

## Build it yourself

You need JDK 17 or newer and the Android SDK (API 36).

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

A local debug build has a different signer from the published Dev build. Test local builds on a separate
emulator or device rather than removing an existing installation and losing its data.

## Credits

Fonts, icons and libraries are listed in [CREDITS.md](CREDITS.md).
