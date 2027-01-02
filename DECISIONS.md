# Decisions

One short entry per decision that would be expensive to change later.

### Separate cover focus from artwork loading
The cursor moves immediately. Give selection 200 ms to settle before opening large artwork, except when entering a shelf or reversing to its settled item. Cancel intermediate reads. Quick Apps uses the existing screen chooser only when both Loft windows are visible; recheck the destination after button release and never retry on a different panel.

### A second optional artwork source
Keep iiDB and SteamGridDB accounts, request gates and match IDs separate. Only send a title for a requested search. A missing-art pass can fill missing facts even without downloading pictures. Preserve local facts on automatic matches and never let an uncertain result supply details as fact.

### Check the second window after the launcher handoff
A started activity can be covered after its first frame. Watch only the initial launcher transition for a matching partner stop. The first input on either panel disarms recovery; a timeout never takes focus. Cancel on stop or superseding launches, respect display refusal, and skip recovery after Loft hands off to a game or app.

### Default to Android button positions on Nintendo handhelds
The upper button is labelled X (Game info) but reports Android Y; the left button is labelled Y (Swap) but reports Android X. Since 0.8.13 wrote its letter-mode default into every save, store the explicit letter-report override under a new key.

### Keep Home placement under player control
Do not populate a new grid on startup or on the first scan. Existing arrangements, including starter widgets and gaps, remain intact.

### Keep app history local and limited to Loft launches
Quick Apps records launcher components only after Android accepts a launch. Resolve labels and icons against the installed list, omit pinned apps from Recent and leave the Apps dock independent. No device-wide usage access.

### Separate controller reporting from face button labels
Nintendo keeps bottom B for Open and right A for Back. X/Y can arrive as letters or positions; default to letters with an explicit position fallback. Select keeps individual edits available when X shows a ROM's saved facts.

### Quick Apps follows visible Loft windows, not focus
The tray belongs to the lower physical panel unless only the other panel is showing Loft. Recheck that panel after button release and never retry a rejected launch on an unspecified display. The dock Apps page keeps its own selection and launch rules.

### Platform art searches use the catalog, not the typed query, for identity
SteamGridDB autocomplete includes games even for console names. Match whole primary titles against console aliases before ranking, including after an edit. No match is better than an unrelated game. Game searches keep their normal ranking.

### Outline colours belong to a theme
Custom colours take priority over sampled artwork without changing the global Dynamic outline preference. Default returns to the existing preference. Older theme codes still open without a custom override.

### The active surface owns the outline
The browsing cursor paints below the dock. A tile about to intersect the moving dock yields its complete outline to the selected dock destination. A sheet gets its own cursor until its exit finishes, without a second input model. Resolve a D-pad step against one set of rows, then discard that snapshot so new library data and settings take effect on the next read.

### Platform choices propagate, while game layouts stay independent
Changing the platform marquee screen sets that screen for every shelf, including future ones. Players can override it afterwards. A missing logo gets one name on the chosen display. Start edits a page; Select edits one item. Recenter saves when leaving and checks image identity under the cache lock. Display names never rename files.

### A marquee belongs to a physical display
Route the artwork and its shadow together, independently of the controls. Only one copy appears in combined mode. Preserve the old title setting for use with marquees off.

### Separate file preservation from resolution checks
An original file can still be too short for a full-screen crop. Track a completed higher-resolution search separately, verify the full picture against the saved one, and keep framing during replacement.

### Keep carousel geometry independent of media loading
Reserve the opposite band for a scraped logo even when it is missing. The cursor and covers must not jump when art arrives. Store placement with each shelf, not in the global stage theme.

### Hints are presentation, not remapping
Hiding prompts never disables controller actions. A separate preference keeps only face-button actions. On tabbed menus the gear is an explicit action, not a tab that opens Settings while passing over it.

### Removal belongs to Android
Only a currently installed launcher component can request the system uninstall dialog. A pin, a ROM path or a shortcut to another app is not permission to erase files. Loft keeps its read-only library grant.

### Home is an addressable grid, not a list of occupied pages
All 32 columns remain available. Each window shows four or eight at a time; swiping, stepping and
turning pages use the same limit, even if the last pin is removed or the two displays swap.

### Glass and Transparent are different finishes
Glass filters a bounded patch behind a control, not the whole wallpaper. Each window owns its layers.
Transparent skips the filter entirely. Keep a stronger tint under menu text on Android 11 and when
blur is disabled. Older theme codes stay valid; only new surface choices need the updated format.

### Loft itself has no color
Shiro and Kuro are white, gray and black, so the art of the games is the only color on screen. A recipe with no
vividness is worked out as true gray, and the outline gets its strength from contrast instead. Saved copies of the older
violet look are turned gray once; a color a player picked is never touched. The old pair stays in the list as Iris.

### Emulators with another package name are found by what they can do
Some emulators are renamed often. An entry that says `findsForks` also accepts an installed app that has the same exported
activity, which only the real emulator or a copy of it has. Nothing is guessed from an app's name.

### A cover of the wrong shape is no cover
On a platform with square boxes a tall cover counts as missing, so a square one is looked for. If there is none the old
one stays, and that answer is remembered for a month. Art a player picked or keeps in a folder is never replaced.

### A theme is a recipe, not a list of colours
A theme stores about twenty choices (`ThemeRecipe`): light or dark, two places on the colour wheel, amounts, shapes. Every
colour on screen is worked out from them, and tests check the contrast of nearly two hundred recipes. A player can
therefore not make a theme nobody can read, new parts of the app get their colours in every theme for free, and a theme
stays a few lines of text that a theme browser can share later. Unknown themes fall back to Shiro but are remembered.

### Platforms are a carousel by default, games a grid
One large square with its neighbours needs no words and leaves the top screen to the marquee. Hundreds of games are found
faster in a grid. The view of each is still the player's own choice, and a view saved before stays.

### The intro belongs to both screens and to one clock
Both activities draw the same moment of the same timeline, so the screens open together however late one of them starts.
It covers the start, never adds to a launch from Home that is already running, and any button ends it.

### Keep ROMs separate from the artwork cache
The player selects a read-only tree for scanning. Game pins refer to indexed IDs, not file positions or titles.
The storage choice is for Loft’s artwork, not the game folder, the app installation or private credentials.
Resetting preferences does not silently switch volumes or repeat completed setup.

### Separate the collection from the selected item
Start controls Platforms or Games according to the current level. Select operates on one item. A platform’s
own artwork and a batch for its games have separate targets; absent logos fall back to readable titles.

### Keep Home rows fixed when trading screens
The saved 4×3 sections form one 20-column grid. The display controls the window, never the coordinates.
A wide panel reveals ten columns and a compact panel four. A screen change never writes or migrates pins.

### Match navigation to the active panel and button profile
Home uses the shape of the panel displaying the grid, not the display ID. Reflow preserves each pin, page and focus.
Y on Home swaps displays, never a saved edit; Back cancels only a pending move. In the game library Y still marks a favourite.
The Nintendo preset changes face-button labels, not the Android key mapping. Open stays at the bottom, Back at the
right, Options at the left and Swap/Favourite at the top. The bottom dock holds Home, Platforms and Android.
Settings stays under Start. Home no longer draws a numbered rail.

### Keep Home grid positions separate from packed shelves
The grid stores absolute slots rather than a packed list. Twelve slots stay on the same page when the display changes.
Moving previews a swap without saving until drop. Only pinned apps defer controller Open until release, so holding A
can pick up an app without launching it. The existing shelf layout, photos and launch overrides stay in the same
document and are accessible through Start. Sample game IDs are not permanent library references.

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

### Pair two eligible displays before guessing their size
Android can describe a handheld panel as a large external monitor. With exactly two eligible displays,
Auto pairs them even on a dock. Size still chooses the stage, never whether to pair. With more displays,
Auto prefers handheld panels; Always allows external candidates too. Off and Android refusals take priority.

### Focus is Loft's own, not Compose's
Compose focus belongs to one window. Loft's focus has to move across two displays, so every screen is a plain state
object that receives `PadEvent`s and answers with a `PadResult`. The result picks the sound and the haptic.

### Held directions keep a steady pace
First repeat after 350 ms, then every 90 ms. Only long lists speed up to 45 ms, after 1.2 seconds. A slow frame delays
the next step instead of causing a burst.

### Blocks, not glass
Everything Loft draws is one material: a square block with small corners, a thin edge and a visible lower side. Bars grow
out of the edge of the screen. Each box wears one colour and words stand on paper or on a calm shade. There is no
real-time blur, because it drops frames on handheld GPUs.

### Two themes, Shiro and Kuro
Shiro (white) is the default and Kuro (black) is its dark twin. They share every shape and size, so a screen is designed
once. Tests check that text and icons have enough contrast in both.

### One typeface
Nunito for everything, from titles to small labels. Its rounded ends match the wordmark, and size and weight do the rest.

### Updates and optional game art use separate connections
The updater checks GitHub at most every 12 hours or when asked. SteamGridDB is the only online art source.
The player supplies a key, not a separate enable switch. Save and Check send a fixed search, never the library.
No key, no request. No automatic check on startup. Removing it cancels an active check. The encrypted account
file stays in no-backup storage, separate from settings, and the editor never shows the saved value.

### One cursor per screen
The outline is a single object above everything else on its screen. Items only tell it where to go, so there can never be
two, and it starts each trip from where it is on screen. Its four edges are separate springs, which is what stretches it.

### Pages take turns
The old page has faded out before the new one fades in. Nothing in Loft fades over something else.

### Left and right never change a setting by accident
Up and down move, Open acts. Left goes back. Only a slider that Open took hold of, and the row of tile sizes, use left and right.

### Select is about the thing, Start is the menu
Select opens everything that can be changed about the focused item. Start holds the general controls. Both are the same
page of boxes that rises from the lower edge, so there is one thing to learn. A page is never a list.

### An app opens only after the button is up
An app that takes the focus while a button is still down leaves Android waiting for the release, and it reports Loft as
not responding. Loft waits until no key is down, for two seconds at most, instead of a fixed pause.

### A platform keeps one colour
Its colour comes from its place in the catalog, not from its place on the screen, so it is the same in setup, on Home
and in the library, and does not change when another platform appears.

### Folders that are no platform are passed over in silence
BIOS, firmware, updates, installers and unknown folders are normal in a ROM folder. Only something the player can act on,
such as a folder Android refuses to open, is reported.

### Collections are shelves like any platform
Favourites, recent games and the player's own collections stand in front of the platforms and open the same way. A game
on one keeps the colour, the mark and the emulator of its own platform. An empty one is not shown, and the outline still
starts on the first platform.

### Loft has its own keyboard
Android's keyboard covers half of a small screen and does not listen to a controller. Search and names use one set of
keys, drawn like every other block.

### Loft scans again when it learned something
A saved scan remembers which systems, folders and file types it looked for. When an update knows others, Loft scans once
more in the background. If the folder cannot be read, the saved games stay as they are.

### Four tile sizes
Small, tall, wide and big, for every tile. The extra large size of 0.1.0 becomes big when a saved home is read.

### Target API 36
The newest Android version the build machine has installed. Library versions are pinned to match.

### In-app updates use PackageInstaller.Session
Implicit `ACTION_VIEW` intents for APK files are intercepted by OEM file managers on some handhelds. Streaming the verified APK into Android's `PackageInstaller.Session` invokes the system installer directly while keeping the same SHA-256, package and signer checks.

### Dual-screen launch screen defaults to Ask
On dual-screen handhelds, players switch between putting apps on the top or bottom screen depending on what they are doing. Loft defaults to asking which screen to open on, while letting players pick a fixed screen globally, per Home tile or per platform.

### Loft is made of porcelain
Everything you can press is a raised piece with a lit upper edge, a turned lower edge and a soft shadow. Pieces lie in a
shallow tray, and empty places are wells pressed into it. Colour is a glaze inside a frame, never a loose gradient.
All of it comes from `ui/components/Material.kt`, so no screen paints its own version.

### Every platform has a model, and games borrow it
A 3D model tells platforms apart faster than a name. When a game has no art, its cover and its poster show the console it
runs on, so an empty library still looks finished. The models carry no logos.

### The dock sits by the hinge
On two screens the dock is at the top of the lower one, closest to the picture it changes, and Up leads to it. On a
single screen it stays at the lower edge and Down leads to it.

### Models and sounds are made by scripts
The owner chose computer-made 3D icons and sounds for Loft. They are original work: rendered in Blender and synthesised,
without recordings, samples or anyone's artwork. The app ships only the finished pictures and sounds.

### Loft's own themes can always come back
Shiro, Kuro and the ten others stay in the code as they were made, so there is always a good one to go back to. New
fields of a theme get a default that looks like Loft did before, and lists of choices only ever grow at their end, because
theme codes store positions.

### A theme code holds no pictures
A code has to be short enough to type with a controller. It carries colors, shapes and layout, a version and a check, and
is refused as a whole when a letter is wrong. Nothing is uploaded. An online theme browser can build on the same recipes.

### Moving backgrounds and the idle screen follow the same clock
`Attention` knows when somebody last pressed something and whether Loft is in front. The print only moves within 40 seconds
of a press, the screens rest after the chosen time, and neither happens behind a game. The press that wakes the screens does
nothing else.

### The Home button belongs to the player
Loft can be the home screen, but only after a switch in Settings, and then Android's own page decides. The entry in the
manifest stays disabled until that switch. Android keeps a home screen in a task of its own, so a newer main window always
retires an older one: two of them would both look after the second screen.

### Start is about what has focus, Select is about all of it
Start opens with the thing in focus as a card and its three most useful actions, followed by Loft's own places as small
pills. Select has everything there is to change. Tabs and the sections of Settings stand down the side, because the lower
screen is nearly square and a strip of names above the boxes cost a whole row.

### Several folders are one library
Each folder is scanned and saved on its own and joined for reading. A folder that cannot be read keeps its last good
part, so pulling out a memory card never empties the library.

### A changed theme of Loft's is stored under its own id
The player's version of Shiro is a theme with the id of Shiro in the list of own themes. The original stays in the code,
so a reset is only leaving the version out, one row can go back by itself, and a version equal to the original is dropped.
An older Loft ignores the entry. Theme codes grew a second version for the new choices and the first one is still read.

### Living backgrounds are small pictures moved about, not gradients
Each one is a function of time alone, so two grounds on top of each other are always the same. Soft lights are painted
once into a small bitmap and drawn larger. With gradients stretched over the screen at every step the software graphics of
the test device kept crashing, and with bitmaps they did not. It is less work for a graphics chip too. They step about thirty times a second and rest when Loft
is not in front. Text is checked against the strongest color a background can have, so it can be read at every moment.

### Films play through the platform, without a player library
One short, silent, looping film needs a decoder and a surface, which Android has. A player library would have added
megabytes for that. Each frame becomes a picture, so films fade, blur and cross over like any other background.

### Nothing moves before it is ready
Compose starts the clock of an animation in the same frame that builds the new page. Building a page takes longer than one
frame, so the start of the movement was lost, and that looked like a jolt. `PageTurn` builds the new page first, almost
invisible, waits until it has been drawn, and only then moves. Everything that changes pages goes through it.

### The bar of places is not part of the cursor's way
L and R change the place, so the bar only has to say where you are. It comes with a press and leaves again, and Up and Down
belong to the page: Up on a platform goes into it.

### Covers keep their shape
A platform has one shape for its cards, by default that of its real box. Art that has another shape is shown whole on the
card with its own colors behind it. Platform cards are square everywhere, so the row stays even.
