# Decisions

One short entry per decision that would be expensive to change later.

### One permanent signing key for every build
Android only updates an app when the new file has the same package name, the same signing key and a higher version
number. All builds, debug and published, use one key that lives outside the repository. `version.properties` holds the
version and a build number that rises with every APK that is handed out. Losing the key means no installed copy can be updated.

### The published preview is a fast build of "Loft Dev"
Debug builds of Compose apps are noticeably slower, which would make the feel impossible to judge. The `preview` build
type has the same package as debug (`dev.cordless.loft.dev`) but is optimised like a release.

### Both activities draw the session; neither is "top" or "bottom"
`MainActivity` opens on whichever display Android chose and `SecondScreenActivity` opens on the other. Which part each
one draws comes from `ScreenRoles`, so swapping screens is a state change and nothing restarts.

### Focus is Loft's own, not Compose's
Compose focus belongs to one window. Loft's focus has to move across two displays, so every screen is a plain state
object that receives `PadEvent`s and answers with a `PadResult`. The result picks the sound and the haptic.

### Held directions keep a steady pace
First repeat after 350 ms, then every 90 ms. Only long lists speed up to 45 ms, after 1.2 seconds. A slow frame delays
the next step instead of causing a burst.

### Glass without live blur
Tiles and menus are translucent, with a fine light edge, over a drawn backdrop. Real-time blur drops frames on handheld GPUs.

### Muted text is slightly lighter than first proposed
`#7C828B` misses 4.5:1 contrast on card surfaces, so `text.muted` is `#8D939C`.

### The updater is the only thing that uses the network
It asks GitHub for the list of releases, at most every 12 hours or when asked, and sends nothing about the player or device.

### Target API 36
The newest Android version the build machine has installed. Library versions are pinned to match.
