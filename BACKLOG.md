# Before Loft 1.0

This is a testing checklist, not a promise that a particular emulator or artwork match works. The Dev build and the eventual stable release share the same app code. Keep the Dev install and its saved data while testing.

## First handheld pass — highest priority

- [ ] **0.8.15 browsing.** Try rapid reversals across Switch covers, check the final logo and backdrop, then Back from Home and Platforms. Open a recent app on each display and cancel the picker once. Check that an occupied panel stays untouched.
- [ ] **0.8.15 artwork.** Try iiDB alone and with SteamGridDB. Compare one known game, one ambiguous title and one with custom art. Check the provider label and Game info after a restart, then remove the key and confirm the art stays.

- [ ] **0.8.14 launch and controls.** Alternate ten cold and warm launches from each display. Verify both panels stay in Loft after the launcher settles. Launch a game immediately and check focus stays with it. Verify physical Nintendo X opens Game info and Y swaps screens without changing settings.
- [ ] **0.8.14 layout and motion.** Check six pins, Recent and the last row in Quick Apps. Reverse direction at the viewport edge in Apps and scraping. Check Settings and Customize without confirming changes. Compare independent wallpaper adjustments before and after swapping. Profile cover switching on handheld hardware before signing off on 60 fps.

- [ ] **0.8.13 on a paired handheld.** Try Quick Apps pin, cancel, launch and restart. Verify Recent excludes pins. Check Nintendo X on a ROM, Y swap and Select options. Browse settings and back out without changing them. Reverse through logos on both panels, then check the same transitions with Reduce Motion.

- [ ] **Upgrade and setup.** Upgrade from 0.3.0 without uninstalling. Check existing Home gaps, app pins, shelves, theme and button labels. Try a fresh install separately: skip setup, then select the parent of the platform folders. Check internal and removable artwork storage, low space, card removal, permission loss and a cancelled rescan. Confirm no ROM or other frontend files change.
- [ ] **Duo relaunch.** From Android and from iiSU, open on each panel, go Home and reopen ten times. Check that only one Loft session remains in Recents and both panels return. Repeat after sleep, swapping displays and an emulator exit. A second rendering window is expected; duplicate launcher tasks are not.
- [ ] **Controllers.** On both button presets the physical bottom button opens and the right button backs out. Check Options and Swap labels, held directions, Bluetooth disconnect, long press, swipe from a pin, swap while moving, cancel and restart. A hold must never launch. Check single-screen use on Pocket 5 and dual-screen use on Thor.
- [ ] **Real launches.** Verify Prism Native with prepared `.nsp`, `.nup` and `.nutshell` entries, not `.xci`; both Eden Duo variants; Azahar RF on supported hardware; and platform default → single-game override → clear override. Check the chosen display, file access, return focus, time tracking and missing emulator recovery. No games or emulators are bundled.
- [ ] **Live artwork.** On an unmetered network, connect a personal SteamGridDB key in Settings → Artwork. Try an individual platform and one game, each with a cover, icon, logo and background. Run a covers-only batch for one platform and check that other art is unchanged. Check wrong/no matches, offline and metered transitions, cancellation, restart, key removal and SD availability. Some platforms have no matching record; use local artwork instead.

## Still to build or finish

### Library and emulator compatibility

- [x] Hide a game and bring it back from Hidden games.
- [x] Search the whole library, and show favourites, recent games and collections in front of the platforms.
- [x] Sort and filter shelves, an order of your own inside a collection, collections as Home tiles, and labels for versions of the same game.
- [x] Read more than one ROM folder, and pick the platform of a folder by hand.
- [x] Launch options and an emulator for every platform and every game, and at least one way to launch for every platform. None of the new ones has been tried on a handheld yet.
- [ ] Safe rescan recovery and backup/restore for settings, artwork choices and pins. Verify moved-game links across all stores. Measure large-library indexing and memory; evaluate a database migration against the current index.
- [ ] Check the remaining emulator and core mappings against published launch contracts. Test at least one owned game per combination before marking it verified. Add missing variants, including the requested PS2 options where supported, local overrides and validated catalog updates with rollback.
- [ ] Check whether players still need to map Prism’s standalone `Frontend` folder. Distinguish an installed RetroArch package from an available core. Recheck all discs and tracks at launch.
- [ ] Improve launch diagnostics, especially emulator-specific permissions and emulator-controlled displays. Validate playtime through sleep and interrupted launches. Test rapid external relaunches and companion recovery during a game; the free screen must not take focus.

### Artwork, Home and presentation

- [x] Ask SteamGridDB for square covers for platforms.
- [ ] Review console-name matches; hardware has no dedicated search endpoint. Finish manual search corrections, result paging, uncertain-match review and useful metadata.
- [ ] Count partial download failures accurately, preserve cached player selections across storage errors, and improve queue recovery after interruption. Storage usage, a limit and cleanup are in Settings; moving the pictures to other storage is not. Confirm provider terms before unattended bulk downloads.
- [ ] Tune the square platform layout, marquee placement, backdrop contrast, true-aspect game covers and transitions with real art on both panels. Check long and non-Latin titles, reduced motion, single-screen proportions and fast reversals.
- [ ] Refine Settings, sheets, the Android category browser and touch scrolling. Check that manual category changes and resets survive relaunch. Improve the Home game picker, folders, widget previews and layout customization without adding an Undo button or a permanent Add tile.
- [x] Themes made in the app, with own backgrounds, layouts and a glass surface, and codes to share them.
- [x] Customize every theme in place and put back what it came with, living backgrounds, own short films and GIFs, and picture tiles that take turns.
- [x] Cover shapes for every platform, never cut off, with cards of platforms always square.
- [x] Whole pages for Home, Platforms and Apps with one screen and with two, and a bar that comes up with L or R.
- [ ] Judge living backgrounds and own films on a real handheld: smoothness, warmth and battery.
- [ ] A theme browser: look through themes other players made, online, and put them on with one press.
- [ ] Optional video previews with motion and power limits. Keep the existing Loft app icon. Judge the new sounds and haptics on real speakers.

### Setup and release quality

- [ ] Round out the setup walkthrough, resume and rerun options, explicit read-only imports and check the Home button setting on both handhelds. Never enable Home by default.
- [ ] Judge scrolling on a real handheld. On the test emulator about a quarter of the frames are late, but a profile shows most of that time goes to its software graphics, so the number says little about a device.
- [ ] Measure a 1,000-file scan, fast scrolling and a busy widget layout on actual hardware. Target 60 fps on Pocket 5. Check memory, battery, readable contrast, larger type, touch targets, gamepad-only operation and focus after dismissing every sheet.
- [ ] Expand automated interaction coverage and CI. Recheck upgrade cancellation, offline and invalid updates, data migration, privacy-safe diagnostic export and recovery on a physical device.
- [ ] Review full-size device screenshots and collect creator approval before merging visual changes. Finish the public guide, compatibility list, screenshots, licensing and credits review. Stable distribution needs a separate sign-off.
