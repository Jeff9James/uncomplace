# Interaction rules

Every interaction in this launcher is specified here before it is written, with the exact
duration, curve, spring, threshold or delay that ships, and the file that rule came from.

Two sources, and they do not overlap:

- **Material 3 Expressive** owns component structure, layout and design tokens. If a component
  exists in Material, the launcher uses it instead of assembling one.
- **Emil Kowalski's skills** own timing and feel: curves, durations, springs, press behaviour,
  gesture thresholds, choreography and what should not animate at all.

Where they disagree, Material keeps the structure and these rules win the timing.

Source: [github.com/emilkowalski/skills](https://github.com/emilkowalski/skills), MIT, commit
`82d613b20ae1ef6e8c1951232d8f8edabf784f95` (2026-12-17), vendored unmodified in
[`emil-skills/`](emil-skills/). Files read for this screen, and the ones every source below
points at: `docs/emil-skills/animate/SKILL.md`, `gestures/SKILL.md`, `choreograph/SKILL.md`,
`animation-performance/SKILL.md`, `mobile-native/SKILL.md`.

Tokens derived from those files live in `app/src/main/java/app/uncomplace/ui/theme/Motion.kt`.

## Tokens

| Token | Value | Why | Source |
| --- | --- | --- | --- |
| `Motion.EaseOut` | `cubic-bezier(0.23, 1, 0.32, 1)` | Built-in ease-out is too weak; this is the strong UI curve | `animate/SKILL.md` §5 Easing |
| `Motion.EaseInOut` | `cubic-bezier(0.77, 0, 0.175, 1)` | For something travelling across the screen | `animate/SKILL.md` §5 Easing |
| `Motion.EaseSheet` | `cubic-bezier(0.32, 0.72, 0, 1)` | iOS-like sheet curve, kept for the surfaces that slide in from an edge | `gestures/SKILL.md` "Sheets without springs" |
| `Motion.PRESS_MS` | `110 ms` | Button press feedback sits in the 100–160 ms band | `animate/SKILL.md` §5 Duration |
| `Motion.SMALL_MS` | `180 ms` | Small surfaces, 125–200 ms band | `animate/SKILL.md` §5 Duration |
| `Motion.MEDIUM_MS` | `240 ms` | Content arriving; UI stays under 300 ms | `animate/SKILL.md` §5 Duration |
| `Motion.STAGGER_MS` | `30 ms` | Product-UI stagger band is 30–80 ms | `choreograph/SKILL.md` "Overlap: the stagger" |
| `Motion.releaseSpec()` | spring, damping 0.62, stiffness 780 | The finger applied force, so the return is physical, not timed | `animate/SKILL.md` §5 "Reach for a spring instead"; `gestures/SKILL.md` Release phase |
| `Motion.enterSpec()` | 240 ms, strong ease-out | Content arriving never uses ease-in and never exceeds 300 ms | `animate/SKILL.md` §5 |

## Interactions on the home screen

| Interaction | Rule applied | Value | Source |
| --- | --- | --- | --- |
| App icon touch-down | Press feedback lands on touch-down, not release, and is visible immediately | scale to `0.94` over `110 ms`, strong ease-out | `animate/SKILL.md` §5 Duration + `mobile-native/SKILL.md` §5 "Feedback on release instead of press" |
| App icon release | Release is a spring, not a fixed duration, so it reads as physical | spring, damping `0.62`, stiffness `780` | `animate/SKILL.md` §5; `gestures/SKILL.md` Release phase |
| Press scale | Never `scale(0)`; nothing appears from nothing | pressed scale is `0.94`, not `0` | `animate/SKILL.md` §4 Properties |
| Press scale rendering | Transform on the layer, never a layout property | `Modifier.graphicsLayer` reading the animation state; no recomposition per frame | `animation-performance/SKILL.md` Hard Rule 1 (transform/opacity only) |
| Tap ripple | Material owns the component; the ripple keeps the M3 colour token and is not re-timed | M3 default | split rule: Material wins on component structure |
| App launch | Spatial consistency: the app grows out of the icon that was tapped | `ActivityOptions.makeScaleUpAnimation` seeded with the tile's bounds, plus `Intent.sourceBounds` | `animate/SKILL.md` §2 Purpose ("spatial consistency — showing where something came from") |
| First paint of the grid | One entrance per container. The container fades; its icons do not arrive one by one | single `240 ms` strong ease-out fade, no per-tile stagger | `choreograph/SKILL.md` Hard Rule 1 + Rule 2 ("never stagger on high-frequency UI"); `animate/SKILL.md` §5 |
| Long press on an icon | Platform threshold, deliberately unchanged; the response is haptic so the press is confirmed before the sheet | system long-press timeout, `HapticFeedbackType.LongPress` | `gestures/SKILL.md` "Hold gestures are asymmetric" (the deliberate phase is honest, the response immediate) |
| Long-press sheet | A surface that slides in from an edge keeps the sheet curve; Material supplies the sheet itself | M3 `ModalBottomSheet`, default motion scheme | `gestures/SKILL.md` "Sheets without springs"; split rule: Material wins on component structure |
| App bar collapse on scroll | A 100+/day surface gets no decorative motion added; the only motion is the scroll the finger produces | platform scroll + M3 scroll behaviour | `animate/SKILL.md` §1 frequency gate |
| Grid scrolling | Nothing animates that is not transform or opacity; no snap, no custom fling | platform fling and Android 12+ stretch overscroll | `animation-performance/SKILL.md` Hard Rule 1 |
| Clock ticking | A value that changes 1,440 times a day does not animate | text swap at the minute boundary, no transition | `animate/SKILL.md` §1 ("100+ times/day: no animation, ever") |
| List change (install/uninstall) | Siblings close the gap while the item leaves, not after | `Modifier.animateItem()` | `choreograph/SKILL.md` "An element that leaves must stop taking up space immediately" |
| Reduced motion | Fewer and gentler, never zero: movement is dropped, the fade stays | `Animatable.snapTo` instead of animate; `MotionScheme.standard()` instead of expressive | `animate/SKILL.md` §7 Reduced motion; `gestures/SKILL.md` "Reduced motion" |
| Edge-to-edge content | Content is padded out of the system bars, the wallpaper runs underneath them | `enableEdgeToEdge()` + Scaffold insets | `mobile-native/SKILL.md` §7 "Content stops at the notch" |
| Label legibility over wallpaper | Not a motion rule; recorded because it is the same class of decision — a scrim instead of a card behind every icon | vertical gradient, `0.46 → 0.14 → 0.34` black | no skill cited; design decision |
## Interactions on the drawer

The drawer is a full-width surface attached to the bottom edge, and it is the whole screen when
"Drawer is the home screen" is on. Same split as above: Material owns the rows, the field and the
strip; these rules own the timing.

| Interaction | Rule applied | Value | Source |
| --- | --- | --- | --- |
| Drawer opens (home bar, or the home screen's all-apps pill) | A surface that slides in from an edge keeps the sheet curve; content arriving stays inside the UI duration cap | slide up `240 ms`, `cubic-bezier(0.32, 0.72, 0, 1)`, plus a `180 ms` fade | `gestures/SKILL.md` "Sheets without springs: the iOS sheet curve"; `animate/SKILL.md` §5 Duration ("UI duration over 300 ms with no reason → 150–250 ms") |
| Drawer closes | Same surface, same curve, same duration; it is a tween on state, so it can be caught mid-flight and reversed | slide down `240 ms` EaseSheet + `180 ms` fade | `gestures/SKILL.md` "Never use a keyframe animation on anything a gesture can touch" |
| Sheet duration, deviation recorded | The skill's `500 ms` figure is written for the CSS/iOS sheet. This drawer is a Material surface on Android and the same skill caps UI at 300 ms, so the duration comes down and the curve is kept | `240 ms`, not `500 ms` | `gestures/SKILL.md` "Sheets without springs" read against `animate/SKILL.md` §5 Duration |
| The bar rides with the drawer | One entrance per container: the pill is inside the sheet, so it arrives with it instead of fading in on its own | no separate transition | `choreograph/SKILL.md` Hard Rule 1 |
| Alphabet strip drag | Track phase: the list is the finger, no easing, no duration, no spring | jump to the letter under the finger on every boundary, `scrollToItem`, unanimated | `gestures/SKILL.md` Track phase rules ("1:1 means 1:1 … No easing. No duration. No spring.") |
| Alphabet strip tap | A tap is the same gesture with no travel; it does not get an animation the drag does not have | immediate jump, unanimated | same |
| Drawer row press | Material owns the component; the ripple keeps the M3 colour token and is not re-timed | M3 `ListItem` default | split rule: Material wins on component structure |
| Search field | Material owns the component | M3 `TextField` default, no custom motion | same |
| Drawer scrolling | Nothing animates that is not transform or opacity; no snap, no custom fling | platform fling and Android 12+ stretch overscroll | `animation-performance/SKILL.md` Hard Rule 1 |
| Sticky letter headers | A header that changes while the finger is scrolling does not animate; it swaps at the boundary | no transition | `animate/SKILL.md` §1 frequency gate (a surface scrolled many times a day) |
| Flipping "Drawer is the home screen" | Two surfaces are replaced, not morphed: the drawer is already the thing on screen when it becomes home, so there is nothing to animate | none; the M3 switch carries its own motion | no skill cited; design decision |
## The notch menu and the charging ring

The panel is a surface that slides down from the pill, and the ring is a value that changes when
the battery reports rather than per frame. Same split as everywhere else: Material owns the tiles,
the field and the buttons; these rules own the timing.

| Interaction | Rule applied | Value | Source |
| --- | --- | --- | --- |
| Panel opens from the pill | A surface that slides in from an edge keeps the sheet curve, and content arriving stays inside the UI duration cap | slide down `240 ms` `cubic-bezier(0.32, 0.72, 0, 1)` plus a `180 ms` fade | `gestures/SKILL.md` "Sheets without springs"; `animate/SKILL.md` §5 Duration |
| Panel closes | Same surface, same curve, inside the cap; it is a tween on state, so it can be reversed mid-flight | shrink `180 ms` EaseSheet plus `180 ms` fade | `gestures/SKILL.md` "Never use a keyframe animation on anything a gesture can touch" |
| The pill while the panel is open | The panel is a mode, and the thing that opened it closes it | tap closes; every other gesture waits | no skill cited; design decision |
| A folder opens | One entrance per container: the panel redraws on the folder's contents instead of closing and reopening | the same panel, no second surface, no transition of its own | `choreograph/SKILL.md` Hard Rule 1 |
| Tile press | Material owns the component; the ripple keeps the M3 colour token and is not re-timed | M3 default | split rule: Material wins on component structure |
| The note field | The overlay only takes focus while the note page is open, so the rest of the panel never takes the keyboard | `requestWindowFocus(true)` on the note page, `false` on leaving it | the same rule the capsule's reply field already uses |
| The ring's fill | A value that changes when the battery reports, not per frame; nothing but opacity moves | sweep `480 ms` strong ease-out; the glow pulses `1.44 s` each way, opacity only | `animate/SKILL.md` §4 Properties (transform and opacity only) |
| The ring at 0% | A still ring at nothing is not animated | no arc drawn, no pulse on the fill | `animate/SKILL.md` §1 frequency gate |

## The one handed mode's second actions and its way back

| Interaction | Rule applied | Value | Source |
| --- | --- | --- | --- |
| A tap in the centre of a nested ring | The thing that took you in is the thing that takes you back; it must not close the ring | pops one level immediately, one haptic at level 2 | `gestures/SKILL.md` Release phase rules (the release does what the finger chose) |
| A tap in the centre of the ring the handle opened | There is nowhere to go back to, so the centre is "away" | closes the ring | `animate/SKILL.md` §1 frequency gate |
| A hold on the ring's centre | The deliberate phase is the point of a hold, and it is the same hold as a slice's | `500 ms`, the slice hold's own threshold, then the ring's second action; one haptic at level 3 | `gestures/SKILL.md` "Hold gestures are asymmetric" |
| A hold on a group slice | A group is a slice, so its hold is a slice hold | same `500 ms`; a ring target opens that ring and keeps the ring open, anything else runs and closes | same |
| The ring stepping aside | Nothing is drawn differently and nothing moves: the handle simply does not answer | no feedback at all | `animate/SKILL.md` §1 (a thing that does not happen gets no animation) |

## Insets and touch targets

Not motion, but the same class of decision, and recorded because it shipped wrong once: the
status bar band is owned by the system, so anything drawn there is both covered by the clock and
untappable. Every value below is applied on the real screens, not only in the render harness.

| Rule | Value | Where |
| --- | --- | --- |
| Insets are read once, from the window, and handed down | `WindowInsets.systemBars` and `WindowInsets.systemGestures`, provided in `MainActivity` through `LocalSystemBars` and `LocalSystemGestures` | `ui/Insets.kt` |
| The launcher's top bar starts below the status bar | top bar `windowInsets` = system bars, `Top + Horizontal`; the Scaffold's own content insets are zero so nothing is counted twice | `ui/HomeScreen.kt`, `ui/settings/SettingsScreen.kt` |
| The grid clears both bars | top padding = app bar height; bottom padding = `76dp` + navigation bar inset | `ui/HomeScreen.kt` |
| The all-apps / home pill clears the gesture bar | `28dp` + navigation bar inset from the bottom | `ui/HomeScreen.kt` |
| The drawer's search field and list clear the bars | container padded by system bars `Top + Horizontal`; list bottom = `28dp` + navigation bar inset + whatever the host reserves for the pill | `ui/drawer/DrawerScreen.kt` |
| The settings mark sits in the launcher's own band, not the system's | band height `56dp`, starting at the status bar inset | `ui/HomeScreen.kt`, `ui/drawer/DrawerScreen.kt` |
| The settings mark keeps clear of the back-gesture strip | `12dp` + the right `systemGestures` inset (24dp on gesture navigation, 0 on three-button), so the 48dp target spans 36dp to 84dp from the right edge | `ui/HomeScreen.kt` |
| The alphabet strip keeps clear of the same strip | `2dp` + the right `systemGestures` inset | `ui/drawer/DrawerScreen.kt` |
| Edge-to-edge stays on | the wallpaper still runs behind both bars; the fix is padding, never turning edge-to-edge off | `themes.xml`, `enableEdgeToEdge()` |

## Colour

One palette, named role by role in `ui/theme/Color.kt`, and no wallpaper-derived colour. The
launcher is on screen more than any other app, so it looks like itself on every phone.

| Rule | Value |
| --- | --- |
| The accent | `primary` `#FF9E64` orange, `onPrimary` `#2A1200`, `primaryContainer` `#5A2A00`, `onPrimaryContainer` `#FFDCC6` |
| Selected chips and other secondary containers | `secondaryContainer` `#3A2208` with `onSecondaryContainer` `#FFDCC6`, so a selection reads orange, not blue-grey |
| Surfaces | `background` `#08080B` through `surfaceContainerHighest` `#2A2730`, every one of them near-black (luminance under 0.04) |
| Slider | active track and handle `primary`, inactive track `secondaryContainer`; no component is coloured by hand |
| Sheet, dialog and ripple | drawn from `surfaceContainerLow`, `onSurface` and the local content colour, so they inherit the same palette |

The gate is `ThemeColorRoleTest`: it reads the roles out of the composed theme and fails if any
role a Material component draws from is still the Material baseline value.

## The drawer's wallpaper backdrop

| Rule | Value | Why |
| --- | --- | --- |
| The wallpaper is captured once, downscaled, blurred once and cached | `Bitmap` at screen width, cached in `WallpaperBackdrop`; dropped on `ACTION_WALLPAPER_CHANGED` | A live `RenderEffect` over a wallpaper redrawn on scroll re-runs the blur every frame |
| The blur is a real box blur, twice, at a sixth of the size | radius `8` at 1/6 scale (about 48px at full size), then scaled back up | Runs on a background thread, once; the drawer then draws one bitmap per frame |
| Both states come from one capture | the sharp cached bitmap is the unblurred state | Switching the toggle does not read the wallpaper again |
| The scrim | `DrawerScrim` = black at `0.58` alpha | Pins `onSurface` labels at 4.5:1 or better over a pure white wallpaper and a pure black one; `DrawerContrastTest` computes both |
| Rows are transparent | `ListItemDefaults.colors(containerColor = Color.Transparent)` | The wallpaper is the point; the scrim, not an opaque row, keeps the labels readable |
| Nothing dimmer than `onSurface` is drawn over the wallpaper | letter headers use `onSurface`, not `onSurfaceVariant` | `onSurfaceVariant` would need a scrim near `0.68`, which hides the wallpaper |
| The backdrop's build time is reported | `Drawer backdrop` row on the performance page | It is the one number that can only come from a phone |

## Widgets

| Rule | Value | Why |
| --- | --- | --- |
| The host listens only while the screen is started | `startListening()` on `ON_START`, `stopListening()` on `ON_STOP` | A host listening in the background keeps receiving updates for a screen nobody is looking at |
| One add places a widget on both surfaces | `add(widget)` creates one slot; there is no surface on a slot. `widgetsOnHome` (default on) and `widgetsOnDrawer` (default off) decide where the slot is drawn | One add, two placements, no second step: the widget is not a home widget or a drawer widget, it is a widget |
| Widgets are hidden per surface, never deleted | `widgetsOnHome` and `widgetsOnDrawer`, each defaulting to on and off respectively | Hiding is not the same as removing, and the user asked for the two surfaces separately |
| The drawer row needs a drawer | the "Widgets on the app drawer" switch is disabled, not hidden, while `drawerIsHome` is off, and its description says why | A row that vanishes leaves him wondering where it went; a disabled row that names the option that unlocks it does not |
| A widget moves by drag, and only by drag | no Move action in any menu: the slot header has Remove, Stack and Edit stack, and the stack editor's rows are dragged rather than nudged up and down | Two ways to move one thing is how a launcher starts to feel assembled |
| Hidden widgets come back on a hold | long press on empty space on that surface sets a peek for that surface; a tap clears it | The peek does not silently change the setting |
| Binding is the system's decision | `bindAppWidgetIdIfAllowed`, then `ACTION_APPWIDGET_BIND` when refused, and the answer is stored | A third-party launcher cannot bind on its own |
| A stack is swiped, not tapped | horizontal drag of `56dp` or more moves one widget along, wrapping at the ends | The widget keeps its own touches; only real travel changes what is showing |
| A stack remembers its order and what is showing | `activeIndex` and the widget order are persisted with the slot | A stack that resets on reboot is worse than no stack |
| A widget can leave a stack | `pullOut` gives it a slot of its own on the same surface | Stacking has to be undoable |
| A widget is repositioned by dragging its row | long press, then drag: `detectDragGesturesAfterLongPress`, translation written straight from the drag delta, drop at the furthest neighbour whose midpoint was passed | Track phase is the finger: no easing, no duration, no spring (`docs/emil-skills/gestures/SKILL.md`, "Track phase rules", "1:1 means 1:1") |
| The release finishes the motion | `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)` from where the finger left to the slot it lands in, then the list reorders | "Custom drags finish with a spring" and "Snap-back is fast" (`gestures/SKILL.md`, "Release phase rules"); reordering before the spring lands is the jump-on-release the skill names as a bug |
| A cancelled drag springs back fast | `StiffnessMedium` back to `0f` | Same release rules: a slow snap-back feels like the UI disagreeing in slow motion |
| The lift threshold is the platform's | whatever `detectDragGesturesAfterLongPress` uses (500ms), not a number of ours | Every other long press on the phone uses it, including the app icon's |
| Deviation: no velocity seed on release | the spring is seeded with position only; Compose's long-press drag detector reports no velocity | `gestures/SKILL.md` seeds the release spring with the gesture's velocity. Recorded as a deviation: the drop is distance-only, so a fast flick that crosses no midpoint is a cancel, not a move |
| An id is never invented or lost | ids come from `AppWidgetHost.allocateAppWidgetId()`, are stored with the slot, and are deleted from the host when removed | A lost id orphans the widget; an invented one asks the system to draw nothing |

## Adding a widget, the way his launcher does it

| Rule | Value | Why |
| --- | --- | --- |
| The only entry point is the icon | long press an app icon, then Widgets in its menu; there is no settings row and no flat list | That is where he looks for it, and one door is the whole point |
| The app's sheet is per app | header with the app's icon, its name and the count of its widgets, then one card per widget | A flat list of every widget on the device says nothing about which app it belongs to |
| A card shows the provider's own preview | `AppWidgetProviderInfo.previewImage` at the widget's aspect; a size-shaped box with the cells when the provider ships none | Android offers no live preview without binding the widget first |
| The size label is computed, not guessed | `ceil((dp + 30) / 70)` per axis, shown as `3x1` | The same arithmetic the platform documents, so it matches what other launchers show |
| The description comes from the provider | `loadDescription` on Android 12+, the app's name before that | Better an honest short line than a made-up one |

## One door per thing

| Rule | Value | Why |
| --- | --- | --- |
| A widget is added from the app's icon | long press the icon, then Widgets | The icon is where he looks; a settings row was a second door to the same room and it is gone |
| The drawer's icons open the same sheet | `onLongPressApp` on a drawer row, same `AppActionsSheet` as the grid | An app that is not on the home screen still has to reach its widgets |
| Empty space does one thing | a long press on empty space reveals hidden widgets, and nothing else | It used to open the flat picker as well, which made empty space a second door to adding |
| The flat picker is gone | `WidgetPickerSheet` is no longer reachable from empty space on either surface | One add path, as asked. The cost, accepted: a widget whose app has no launcher icon cannot be added at all |
| Adding to an existing stack is the one picker left | the Stack button in a slot's header opens the same list, and the widget joins that stack | Recorded as a deviation: it is an edit of a widget already on the screen, not a second way to add one. Say the word and it goes |

## The pie

A handle on the edge, a ring of slices, and one gesture from the handle to the slice. The whole
gesture belongs to the handle, because Compose gives a pointer to the node hit at touch-down: the
ring can appear mid-gesture and still be driven by the finger that opened it. See
[`ONE-HANDED.md`](ONE-HANDED.md) for what the ring holds.

| Interaction | Rule applied | Value | Source |
| --- | --- | --- | --- |
| Handle touch-down | Nothing appears on touch-down; the gesture is a hold, and a hold is honest about its deliberate phase | no feedback, nothing drawn | `gestures/SKILL.md` "Hold gestures are asymmetric" |
| Handle swipe inward | A gesture that does something irreversible needs a threshold before it commits | the ring opens after `24 dp` of inward travel | `gestures/SKILL.md` "Thresholds" |
| Ring opening | Content arriving, at the speed the user chose | `look.speedMs`, default `180 ms`, strong ease-out; `0` is instant | `animate/SKILL.md` §5 Duration |
| Reduced motion | Movement is dropped, comprehension stays | the ring is drawn at full size on the first frame, no fade, no growth | `animate/SKILL.md` §7 Reduced motion |
| Slice change under the finger | Feedback lands when the thing changes, not on every frame of movement | one haptic per slice change, gated by `look.haptic` | `mobile-native/SKILL.md` §5 "Feedback on release instead of press" (the inverse: feedback on the change) |
| A gap between two slices | A finger that stops between two apps has chosen neither; launching the nearest is a guess | selection is `-1` in a gap, and a release there runs nothing | `gestures/SKILL.md` Release phase rules |
| Release on a slice | The action happens on release, never on touch-down | the slice runs once, then the ring closes | `gestures/SKILL.md` Release phase rules |
| Hold on a slice | The deliberate phase is the point of a hold | `500 ms` on one slice runs its second action instead of its first | `gestures/SKILL.md` "Hold gestures are asymmetric" |
| Slider drag | Track phase is the finger: 1:1, no easing, no duration | the value is written while the finger moves, not on release | `gestures/SKILL.md` Track phase rules |
| A ring inside a ring | One entrance per container: the ring is not replaced by a second surface | the same ring redraws on the new ring's slices, no close and re-open | `choreograph/SKILL.md` Hard Rule 1 |
| Ring closing | The ring is gone the moment the finger lifts; an exit animation would animate something already off screen | none | `animate/SKILL.md` §1 frequency gate |
| Tap on the handle | Deviation: a tap opens the ring instead of passing through to what is underneath | `24 dp` threshold is bypassed; the ring opens | recorded in `ONE-HANDED.md`; there is no app underneath on the home screen |
| The ring never draws under the bars | Same rule as the rest of the launcher: the ring's centre is clamped inside the status bar and the gesture bar | `radius` + `12 dp` from each edge | `mobile-native/SKILL.md` §7 "Content stops at the notch" |
| The handle clears the back strip | The right edge is the back gesture on gesture navigation | `8 dp` + the right `systemGestures` inset | `INTERACTION-RULES.md` insets table |
