# Item 8: every Sensu (Pie) feature, against this app

Sensu is `com.piyush.pie`, "Sensu: One-Hand Controls". Item 8 of his list asks for all of its
features, including the Pro ones. This is the row-by-row audit of the current build against the
listing's own feature text, with the file that proves each row. Counted at the bottom.

Read on 2026-12-24 against the listing at
`play.google.com/store/apps/details?id=com.piyush.pie`, and against the code at 0.9.65.

Two rules shape the "not built" rows. Shizuku and adb are out by his standing decision, so the
four advanced actions Sensu sells that need them are not faked here. Accessibility is not out:
this app already runs its own accessibility service for the capsule, and Sensu's global actions
run through the same one.

## The pie

| # | Sensu's words | Status | Proof |
| --- | --- | --- | --- |
| 1 | A pie at the screen edge; swipe in from a handle, slide onto a slice, let go | Built | `onehanded/OneHandedOverlay.kt`, `OneHandedGeometry.kt` |
| 2 | Over 70 actions | Built | `onehanded/OneHandedActions.kt`: 84 actions in `OneHandedCatalog` |
| 3 | Back, home, recent apps | Built | `capsule/CapsuleSystem.kt` (the app's own accessibility service) |
| 4 | Notifications | Built | `OneHandedAction.NOTIFICATIONS` in `OneHandedActions.kt` |
| 5 | Quick settings | Built | `OneHandedAction.QUICK_SETTINGS`, same file |
| 6 | Lock | Built | `OneHandedAction.LOCK_SCREEN`, same file |
| 7 | Screenshot | Built | `OneHandedAction.SCREENSHOT` → `flow/FlowRunner.kt` global action |
| 8 | Flashlight | Built | `OneHandedAction.FLASHLIGHT` |
| 9 | Auto-rotate | Built | `OneHandedAction.AUTO_ROTATE` |
| 10 | Do Not Disturb | Built | `OneHandedAction.DO_NOT_DISTURB`, needs policy access |
| 11 | Media controls | Built | play/pause, next, previous, stop, forward, rewind in `OneHandedActions.kt` |
| 12 | Your apps and their shortcuts | Built | app slices in `data/OneHanded.kt`; shortcuts in `onehanded/OneHandedLive.kt` |
| 13 | Ready-made rings, plus one ring of your own | Built | `defaultRings()` in `data/OneHanded.kt`; any number of rings, not one |
| 14 | Sliders that bend round the pie, up to three at once: brightness, media, ring and alarm volume, flashlight strength, song position | Built | `OneHandedSlider` in `data/OneHanded.kt`: all six, written by `OneHandedRuntime.setSlider` |
| 15 | Recent apps, to switch back in a swipe | Built | `OneHandedLive.recentPackages`, needs usage access |

## Handles

| # | Sensu's words | Status | Proof |
| --- | --- | --- | --- |
| 16 | Left or right edge, size and position up to you | Built | `side`, `handleLengthDp`, `handlePosition` in `data/OneHanded.kt` |
| 17 | Handles move up above the keyboard | Built | `keyboardTop` and the window listener in `OneHandedOverlay.kt` |
| 18 | A tap or swipe on a handle that does not open the pie goes through to the app underneath | Built | pass-through drawing in `OneHandedOverlay.kt` |
| 19 | Steps aside in games, full-screen video, landscape, on the lock screen | Built | `onehanded/OneHandedAside.kt`, in that order of precedence |
| 20 | Pause it from a Quick Settings tile | Built | `onehanded/OneHandedTileService.kt` |

## Make it yours

| # | Sensu's words | Status | Proof |
| --- | --- | --- | --- |
| 21 | Colour styles from soft tonal to AMOLED black, in your wallpaper's colours or a palette | Built | `OneHandedTheme` in `data/OneHanded.kt`: tonal, AMOLED, wallpaper, and a custom colour that is the palette |
| 22 | The pie's size and how fast it moves, all the way to instant | Built | `sizeDp`, `speedMs` (0 is instant) in `data/OneHanded.kt` |
| 23 | Soft sounds, and haptics as strong as you like | Built | `OneHandedSounds.kt`, `hapticAmplitude` in `data/OneHanded.kt` |

## Sensu Pro

| # | Sensu's words | Status | Proof |
| --- | --- | --- | --- |
| 24 | Now playing in the pie, with a seek bar | Built | `NOW_PLAYING` module in `onehanded/OneHandedModules.kt`, `SONG_POSITION` slider |
| 25 | Calendar: what's left of your day | Built | `CALENDAR` module, same file |
| 26 | Current app: force stop or app info | Partial | app info and the app's notification page are built (`APP_INFO_CURRENT`, `APP_NOTIFICATIONS_CURRENT`). Force stop is not: Android gives no public way to force stop another app, and the Settings button for it cannot be pressed without the accessibility screen reading he ruled out. The slice opens the app's own page instead. |
| 27 | Hold a slice for a second action | Built | `hold` on `OneHandedSlice` in `data/OneHanded.kt`, run in `OneHandedOverlay.kt` |
| 28 | As many rings of your own as you like, and rings inside rings | Built | `rings` list plus the `RING` slice kind in `data/OneHanded.kt`; `openRing` in `OneHandedOverlay.kt` |
| 29 | Advanced actions through Shizuku or adb: Night Light, grayscale, animation speed, show taps | Not built | Out by his rule that nothing needing Shizuku or adb is faked. `OneHandedActions.kt` says so in its header, and the picker does not offer them. |
| 30 | Steps aside in the apps you pick | Built | `OneHandedAside.ChosenApp`, `OneHandedStepAside.blocks` |
| 31 | Every sound set, all eight handle shapes, a custom colour | Built | three sound sets (`OneHandedSound`), nine handle shapes (`OneHandedShape`), custom ARGB (`color`) |
| 32 | Backup and restore of the whole setup, by hand or on a schedule | Built | `onehanded/OneHandedBackup.kt` and `OneHandedBackupReceiver.kt` |

## Themes

| # | Sensu's words | Status | Proof |
| --- | --- | --- | --- |
| 33 | Expressive, and Glass, Retro, Monolith, Noir and Dot | Built, free | `app/src/main/assets/themes/`: `liquid-glass`, `tui-retro`, `noir`, `dot`, `instrument` (the closest to Monolith), plus `default` as Expressive. Nothing is sold; every theme is a JSON themeset he can edit or paste over. |

## Count

33 rows: 31 built, 1 partial (force stop), 1 not built (the Shizuku/ADB advanced actions, the one
row Sensu sells under Pro that cannot be done without a privilege path he has ruled out).

Nothing in this audit is a guess: each row names the file that does the work. The two rows that are
not built are not oversights, they are his own rules about privilege paths.
