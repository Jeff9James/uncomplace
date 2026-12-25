# The 15 points, subpoint by subpoint

State at 0.9.67. A row is either BUILT with the version that shipped it (or the file that proves
it, for rows that shipped before the version numbers in this repo begin at 0.9.25) or OPEN with the
reason. Nothing here is scored and nothing is estimated.

## 1. A toggle that removes the homescreen, so the app drawer is the home
- DROPPED as moot, his ruling 25 Dec. There is no app drawer to toggle: uncomplace has one surface
  and it is already the full app list (`ui/HomeScreen.kt`, the grid over `state.apps`).

## 2. Blur or no blur of the wallpaper on that surface
- BUILT. `SettingsStore.wallpaperBlur`, read at `ui/HomeScreen.kt`, switch on the Appearance page.

## 3. Widgets on that surface
- BUILT. `settings.widgetsOnHome`, `ui/HomeScreen.kt`; switch on the Appearance page.

## 4. Hide widgets, and holding the surface brings the invisible ones back
- BUILT. Slots draw only when on or peeking; a long press sets `homePeek`; one-time hint flag
  `widgetHintSeen`.

## 5. Stacked widgets, the way One UI does them
- BUILT. `data/WidgetStore.kt` keeps a stack per slot with its order and which one shows;
  `ui/widgets/StackEditorDialog.kt` is the editor.

## 6. Themes: a themeset with icon pack style and the GUI theme
- BUILT. `data/Themeset.kt` (`IconStyle`, shape, roundness, corner, inset, style), eleven shipped
  themes in `app/src/main/assets/themes/`, `docs/THEMES.md`.

## 7. Themes are raw JSON, any model can CRUD them, library built in
- BUILT. `docs/JSON-THEMES.md`, `Themeset.SCHEMA_DOC`, paste/validate/preview/apply/undo in
  `ui/settings/ThemePickerScreen.kt`.

## 8. Every feature of Sensu (Pie), including Pro. 33 rows, full audit in `docs/PIE-AUDIT.md`
- BUILT, 31 rows, with the file named for each in that document.
- BUILT in 0.9.55: stepping aside on the lock screen and in landscape.
- DROPPED, his ruling 25 Dec, and not to be chased or mentioned again: force stop of the current
  app (needs root, Shizuku or accessibility screen reading), and the four secure-settings rows
  (Night Light as a toggle, grayscale, animation speed, show taps).

## 9. Every feature of Screen Dimmer and ScreenVeil, including Pro
- BUILT. `docs/FILTER.md` lists the parity rows; the only limits named there are platform ones (a
  warm filter is an additive wash, and the veil lifts through the device credential prompt).
- BUILT 0.9.62: drawer opacity, as part of the drawer's own ground (darkness, blur, dim).
- BUILT: contacts as a launch target. `capsule/cards/CardKinds.kt` contact card and the contact
  picker in `ui/settings/CapsuleTargetPicker.kt`, from v0.9.13.
- BUILT 0.9.67: quick settings as a capsule card. `TogglesKind` in `capsule/cards/CardKinds.kt`,
  six switches running the one-handed actions.

## 10. Every feature of Material Capsule and Smart Action Notch, including Pro
- BUILT. `docs/ISLAND-NOTCH-PARITY.md` lists every buildable pro feature as shipped unlocked and
  names the accessibility-only actions.
- Same three rows as 9, closed by the same versions: drawer ground 0.9.62, contact target v0.9.13,
  toggles card 0.9.67.

## 11. Any widget on the lock screen, plus every feature of Sillby, including Pro
- BUILT: widgets on the lock screen. `LockPage.WIDGETS`, `data/WidgetStore.kt` lock slots.
- Sillby, 30 rows: 24 built, 1 partial, 5 not built at 0.9.56. All six closed in 0.9.57:
  - BUILT 0.9.57: calendar shows time only, or time and title, as a setting.
  - BUILT 0.9.57: group conversations by person. The switch now drives the panel instead of lying.
  - BUILT 0.9.57: hide the avatar, app by app. `HiddenPart.AVATAR` is honoured.
  - BUILT 0.9.57: hide the media preview, app by app. The preview is drawn and can be hidden.
  - BUILT 0.9.57: accent from a photo, which he ordered back after 0.9.49 removed it.
  - BUILT 0.9.57: themes with custom artwork, as free JSON themesets with no store and no payment.
- The other 24 Sillby rows were built before 0.9.57 and are listed with their files in the audit of
  24 Dec; reply (0.9.42), calendar page (0.9.44), status page (0.9.45), history filters (0.9.43),
  wallpaper accent (0.9.46) are the ones with version numbers.

## 12. Every feature of BuzzKill
- BUILT 0.9.58: folders in the rules UI.
- BUILT 0.9.59: "is urgent", and the timer extras (above or below the notification).
- BUILT 0.9.60: automatic backups, and putting the newest one back.
- BUILT 0.9.61: batch every, aligned to the clock rather than the epoch.
- BUILT 0.9.61: the wording-based category.
- The rest of BuzzKill shipped before 0.9.58; `docs/NOTIFICATIONS.md` carries the row list and the
  versions that closed the last five.

## 13. Every feature of Flow Actions, including Pro
- BUILT 0.9.62: the drawer's own ground, as three settings instead of a fixed 45% scrim.
- BUILT 0.9.63: hold and swipe as gesture triggers, with a pad that tells a swipe from a scroll.
- BUILT 0.9.63: the recorder's link, scroll, rotate, copy and wait steps.
- BUILT 0.9.63: sharing media from the drawer.
- DROPPED, his ruling 25 Dec: `shell` steps. The stub reports Shizuku is not installed.
- The rest of Flow Actions shipped before 0.9.62; `docs/FLOW.md` carries the row list.

## 14. The whole app is raw JSON
- a) A model writes JSON that adds a feature: BUILT. `json/JsonRunner.kt`, `JsonKind.FEATURE`.
- b) Any widget, including one that fetches data: BUILT 0.9.64. A widget can read a line of text
  over https with a GET (`UiNode.WebText`), no body, no headers, no cookies.
- c) A themeset by JSON: BUILT, same as point 7.
- d) Modifications that touch only the installed copy: BUILT. `JsonKind.MOD`, `json/JsonStore.kt`.
- The Bluetooth toggle verb is dropped from the registry by his ruling of 25 Dec; the Bluetooth
  panel verb stays, so the registry is 48 verbs, all built.
- e) Any app remade in JSON, with the Android permissions it needs: BUILT 0.9.65 for the device
  capabilities (vibrate, flashlight, brightness, clipboard, notifications), each behind its own
  per-app grant and the Android permission behind it. By 0.9.76 that covers the camera and its
  preview, live location, a file read, the biometric prompt, media transport, POST to a URL the
  person confirms, and a message written into their own messaging app: 48 verbs, each behind the
  app's own grant and, where it reaches a person or leaves the phone, a first-use confirm that
  names the action and its target.
- f) The prompt the app hands him for his model: BUILT. `json/PromptBook.kt`, per kind.

## 15. The tastelikeme canon eval
- OPEN, and the reason is precise. The canon repo is reachable but does not contain the ruler:
  `theo-canon` holds `README.md` and `.tastelikeme/*.jsonl` and nothing else at any commit, and the
  public `tastelikeme` repo holds the audit but not `canon-spec/measure.py`.
- The ruler is rebuilt as far as it can be: `tools/canon_measure.py` reproduces the 21 Dec
  `max_void_band` table exactly on the same ten renders. `texture_energy_flat` is not reproducible
  from anything the audit records, so no number is quoted for it. `docs/CANON-MEASURE.md`.
- What is left is a re-run and closing the gaps the validated half reports. Dead space is measured
  and still over the floor on eight themes, pending the 40-app fixture measurement.
