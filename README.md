# Loft

Loft is a home for your games on Android handhelds. It is made for a controller first, and for devices with two
screens: the top one shows the game you are looking at, the bottom one is where your hands are.

It is early. This is a development preview for testing the feel of the app: moving around, the home screen, both
displays, and updates. Finding your games and starting them in your emulators comes next.

## What works today

- **Two screens, one app.** Loft fills both displays and keeps them in step. Swap them at any time with L3 + R3 or from
  the menu. On a single screen, both halves share it.
- **Home.** Three rows scroll sideways. The wide display shows seven columns and the compact one four.
  Choose any blank space to pin an installed app. Hold Open or touch and hold to move it. Tap a space or press Open
  to place, including on another pin to swap. Back cancels the move before placement. Start lets you switch to shelves.
- **Platforms.** Press Start on the covers to choose Carousel, Cross (XMB) or Grid. Select changes one platform’s cover,
  colour and icon. The games shown for now are samples.
- **Shiro and Kuro.** A light and a dark theme, soft and clean, with one bright outline to follow.
- **Controller first.** D-pad and both sticks everywhere, a steady scroll speed, and an outline that always shows where you are.
- **Updates inside the app.** Loft checks each new version before Android installs it.

Loft does not include games, BIOS files, keys or emulators. It has no analytics, no tracking and no ads.

## Install

1. Download the APK from [Releases](https://github.com/1738cordless/Loft-Frontend/releases) on your device and open it.
2. Android asks once whether your browser or file manager may install apps. Allow it, then install.
3. Open **Loft Dev**. Later versions arrive through **Start → Settings → Updates**.

Loft needs Android 11 or newer. It installs beside your other apps and never changes your home screen.

## Controls

| Button | What it does |
| --- | --- |
| D-pad, sticks | Move |
| Nintendo B / Xbox A | Open, add or place. Hold to move a Home pin. |
| Nintendo A / Xbox B | Back or cancel a pending move |
| X | Same as Select; adds straight away in the list of apps |
| Y | Swap displays on Home; favourite a game in Platforms |
| L1 / R1 | Previous / next tab, or platform on its page |
| L2 / R2 | Previous / next system or Home section |
| Start | Settings and contextual controls, including the platform browser layout |
| Select | Customize the selected item |
| L3 + R3 | Swap screens |

## Build it yourself

You need JDK 17 or newer and the Android SDK (API 36).

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

A build you make is signed with your own key, so Android treats it as a different app from the published one:
uninstall one before installing the other.

## Credits

Fonts, icons and libraries are listed in [CREDITS.md](CREDITS.md).
