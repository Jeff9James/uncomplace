# Refactor against Product Design Psychology

Audit of this launcher's interface against all 41 chapters of *Product Design Psychology* by
Wouter de Bres (productdesignpsychology.com), done 2026-12-21 against main at `9607b02`.

Line numbers are as measured at `9607b02`. Main has moved on since (0.9.17), so a row cited here
may have moved by the time you read it; the finding, the measurement and the patch are unaffected.

The method is the `product-design-psychology` skill (Jeff9James/skills,
`product-design-psychology/SKILL.md`). It converts each chapter into two things: what to look for
on a running product, and the change to make. Nothing in this list is a matter of taste: each item
carries a count, a measurement, a string or a file line.

**What was not measured.** This environment has no Android SDK (JDK 11, no `ANDROID_HOME`), so
nothing here comes from a fresh build or a running emulator. Every number below was measured from
the source, from `res/values/strings.xml`, or from the repo's own docs. The PNGs in
`docs/screenshots/` are from an older build (they still show the single-page settings and the JSON
screen), so they were read for context and not used as evidence. Items that need a render or a
device are marked **needs a device**.

## Patches, in this order

Each patch is one finding, applies on main at `9607b02`, and is meant to be applied in the order
below. Every one keeps its finding number in the file name and should keep it in the commit message.

| Patch | Finding | Status | What it does |
| --- | --- | --- | --- |
| 001 | 1 | with the build agent | Closes the Apps block where its only row ends, so the Performance header and its eight rows belong to the Performance page |
| 002 | 1b | with the build agent | Puts the Screen filter row behind the Appearance guard |
| 003 | 3 | with the build agent | Removes the Apps page and its enum entry, so the hub has seven rows |
| 004 | 8 | with the build agent | The lock tab's window is at least 48dp on its thin axis; the tab is drawn at the thickness it was set to |
| 005 | 9 | with the build agent | The long-press hint renders once on the home screen and removes itself when the gesture is used |
| 006 | 2 | with the build agent | Drops the five section headers that repeat the page's own title |
| 007 | 13 | with the build agent | Performance rows in a person's words; the insets and the backdrop behind one Numbers row |
| 008 | 4 | with the build agent | One Handed Mode for the feature, Action Center for Flow, theme and themeset kept apart |
| 009 | 10 | with the build agent | Both bare empty states get one action each |
| 010 | 5 | in `fix/pdp-refactor` | The ring editor's six behaviour rows and its backup rows go behind two disclosures |
| 011 | 6 | in `fix/pdp-refactor` | The filter page becomes a five-row hub, with brightness, shake and pocket behind one More row |
| 012 | 14 | with the build agent | The seven hub descriptions state what the person gets instead of the mechanism |
| 013 | 10 | in `fix/pdp-refactor` | The missing `stringResource` import that 009 needed in `WidgetPickerSheet.kt` |
| 014 | 6 | with the build agent | `FilterHubTest`: the hub opens a section and Back returns to the hub, which nothing tested |


010 and 011 are in the branch already: every file they touch is byte-identical to this series
applied to `9607b02`, and the branch's log has no commit of its own for them, so they were most
likely swept into the 001 to 009 commits. Re-cutting them would duplicate the change.

009 was the one patch that did not compile on its own: it called `stringResource` in
`WidgetPickerSheet.kt`, which had only ever used it fully qualified inside a helper, so the import
was missing. 013 adds it. Any later patch that touches that sheet starts from 013's state.

Both of the findings that were waiting on a render now have one, and both images are current:
`docs/screenshots/settings-hub.png` and `docs/screenshots/settings-appearance.png` come from
`SettingsHubScreenshotTest`, and `docs/screenshots/lock-settings.png` (360dp) and
`docs/screenshots/lock-settings-320.png` (320dp) come from `LockSettingsScreenshotTest`. The
lock renders are drawn inside plain Material 3, which is how settings is actually drawn; the
older images were taken before that was true, so they showed outline boxes the phone does not
have.

Status of the two: 11 is shipped, 12 is open. Withdrawn: 7, with its reason recorded above.

## Findings, in the order a person would feel them

### 1. The performance readouts are on the Apps page, and the Performance page is empty
- Where: `ui/settings/SettingsScreen.kt:380-442` (the `if (page == SettingsPage.APPS)` block),
  `:403-410` (the Performance header), `:411-441` (eight `ValueRow`s)
- Breaks: chapter 20, layout speaks before you do (https://productdesignpsychology.com/20-layout-speaks-before-you-do/)
  and chapter 15, your UI is exhausting (https://productdesignpsychology.com/15-your-ui-is-exhausting/)
- Measured: the Apps block opens at `:380` and does not close until `:442`, so everything between
  belongs to it. On the Apps page a person sees "Behaviour", one disabled Search row, then a second
  header reading "PERFORMANCE · <version>" and eight readouts (cold start, average frame, 95th
  percentile frame, janky frames, display refresh, both insets, drawer backdrop). The Performance
  page shows its own header and nothing under it: `:403` is the only row the page gets, and it is
  rendered inside the Apps block.
- Change: close the Apps block at `:399`, where its single row ends, and let `:442` go. One brace
  moved, no row edited.

### 1b. The Screen filter row is on all eight pages
- Where: `ui/settings/SettingsScreen.kt:225-240`, between the Appearance block (closes at `:224`)
  and the Widgets block (opens at `:242`)
- Breaks: chapter 20 and chapter 15
- Measured: the row sits at the same nesting depth as the page guards, not inside one, so it
  renders on Appearance, Widgets, One Handed Mode, Lock screen, Action Center, Notifications, Apps
  and Performance. Screen filter is a row that belongs to Appearance, and it is the only filter
  entry point in settings.
- Change: wrap the row in `if (page == SettingsPage.APPEARANCE)`. Two lines, same position on the
  page.

### 2. Five of the eight pages say their own title twice
- Where: `ui/settings/SettingsScreen.kt:116-121` (top bar title) against `:154`, `:243`, `:267`,
  `:297`, `:330` (first section header)
- Breaks: chapter 15 (above) and chapter 20
- Measured: the top bar shows `labelRes` and the first row is a section header with the same
  resource on Appearance, Widgets, One Handed Mode, Lock screen and Action Center. Five of the eight
  pages open with the same words twice, 24dp apart.
- Change: where the header equals the page title, drop the header. Where a page needs a group
  label, make it name the group of rows under it, not the page.

### 3. The Apps page is a dead end
- Where: `ui/settings/SettingsScreen.kt:380-399`; strings `page_apps_desc`, `setting_search_note`
- Breaks: chapter 30, your design made them quit (https://productdesignpsychology.com/30-your-design-made-them-quit/)
  and chapter 22, users want now not later (https://productdesignpsychology.com/22-users-want-now-not-later/)
- Measured: once item 1 is fixed the page contains one row, one disabled `Switch`, and the
  supporting line "Arrives with search in step 2." The hub row that leads there is described as "Search on the home screen (not
  built yet)". Two taps to a page whose only content is an admission, with no action on it.
- Change: remove `APPS` from `SettingsPage` until search ships. A feature that does not exist is
  not a settings page.

### 4. One concept, three names (and two for Flow, three for the theme)
- Where: `res/values/strings.xml`
- Breaks: chapter 16, stop breaking the pattern (https://productdesignpsychology.com/16-stop-breaking-the-pattern/)
- Measured, the ring: `pie_title` "One Handed Mode", `pie_row` "The pie", `pie_row_note` "A ring of
  apps and actions, opened from a handle on the edge". Flow: `section_flow` and `flow_title` "Action
  Center", `flow_row` / `flow_master` / `flow_accessibility_label` "Flow". Theme: `theme_row`
  "Theme", `theme_paste` and `theme_current_note` "themeset", `theme_row_note` "The whole look, as
  JSON". That is 3 + 2 + 3 names for three concepts, and the hub uses one of each pair while the
  page it opens uses the other.
- Change: one word per concept, everywhere, including the hub row, the page title, the notes and
  the accessibility labels. Keep "JSON" for the format only.

### 5. The ring editor is 22 rows long before it asks you anything
- Where: `ui/settings/PieEditorScreen.kt` (22 rows in the page's own list, counted as 28 `item`
  blocks less 4 section headers and 2 spacers, 8 of the rows sliders)
- Breaks: chapter 28, more options make users quit (https://productdesignpsychology.com/28-more-options-make-users-quit/)
- Measured: 22 rows in four sections (Handle, The ring, Rings, Backup), including eight
  handle shapes (`pie_shape_capsule`, `line`, `dot`, `notch`, `tab`, `chevron`, `wedge`, `pill`) as
  first-class chips, a 12-slice cap per ring, and rings inside rings.
- Change: the default ring already opens with eight real slices, so the first visit does not need
  any of this. Collapse the Handle section to side plus shape, and put length, position, opacity,
  haptics, sound and look behind one "More" disclosure. Same fields, same JSON, one third of the
  rows on the first read.

### 6. The screen filter is 22 rows and 5 sliders on one scroll, before its sub-sections
- Where: `ui/settings/FilterScreen.kt` (5 `Slider`s, 47 `filter_*` string references) with
  `FilterSections.kt`, `FilterRules.kt`, `FilterSchedules.kt`
- Breaks: chapter 28 and chapter 15
- Measured: 22 rows in the page's own list (`FilterScreen.kt`, counted as `item` blocks) and 5
  sliders, before the veil, schedule and per-app rule sections that `FilterSections.kt`,
  `FilterSchedules.kt` and `FilterRules.kt` add on top: dim, colour temperature, brightness value, sleep timer and a schedule offset. Dim,
  colour temperature, red light, a brightness toggle, shake, pocket mode, five permission rows,
  schedules, per-app rules and the veil's controls all sit in one column.
- Change: split into "Filter" (dim, temperature, red light) and "Extras" (veil, schedules, rules).
  A person who wants a dimmer screen never needs the veil, and a person setting up the veil never
  needs the schedule list.

### 7. WITHDRAWN: a pasted theme can make the handle unhittable
- Withdrawn 2026-12-21, the same day it was written, after re-reading the parse it accuses.
- What I claimed: `handleLengthDp` was read with `optInt(...) ?: fallback` and never clamped.
- What the source says: `data/Pie.kt:356-357` is one expression over two lines, and it does clamp.
  `(handle?.optInt("lengthDp") ?: fallback.handleLengthDp).coerceIn(64, 240)`. A 64dp floor is above
  the 48dp target, so the handle cannot be configured below a fingertip. The opacity floor of 0.15
  (`:360-361`) is real, but whether 15% is invisible depends on the wallpaper and there is no render
  here to measure it against, so it is not a finding I can defend either.
- Status: no change to the app. The lesson is the one chapter 4 makes: I read the line and not the
  statement, which is exactly the fluency error the skill tells you to check for.

### 8. The lock tab can be set narrower than a fingertip
- Where: `lock/LockSettings.kt:233` `MIN_TAB_THICKNESS = 24`
- Breaks: chapter 13
- Measured: the tab's thickness slider runs 24dp to 72dp with a 40dp default. At the minimum the
  target is half a fingertip in one axis, and it is the only way to open the panel.
- Change: raise the floor to 48dp, or keep 24dp as the visual thickness and pad the touch area to
  48dp inside `LockPanel`. The second keeps the design and fixes the target.

### 9. A gesture whose only teacher is a string nobody renders
- Where: `ui/HomeScreen.kt:430-431` (gesture on empty space), `res/values/strings.xml`
  `widget_reveal` = "Long press empty space to show widgets"
- Breaks: chapter 17, nobody remembers your UI (https://productdesignpsychology.com/17-nobody-remembers-your-ui/)
- Measured: `widget_reveal` is defined and referenced nowhere in Kotlin. The long press that
  reveals hidden widgets therefore has no signifier at all: the setting that turns widgets off
  (`setting_widgets_home_note`, "Holding empty space brings them back") is the only place it is
  written, and it is on a different page from the gesture. The pie does better: `pie_hint` is
  rendered at `ui/pie/PieMenu.kt:333`.
- Change: render the hint the first time widgets are hidden, or put the gesture in the home
  screen's own empty space as a line of text that fades after first use. Delete the unused string
  if the gesture gets a better signifier.

### 10. Two empty states state a fact and offer no move
- Where: `ui/HomeScreen.kt:944-952` (`EmptyRow`, the `apps_empty` string) and
  `ui/widgets/WidgetPickerSheet.kt:74-82` (`widget_picker_empty`)
- Breaks: chapter 30, your design made them quit (https://productdesignpsychology.com/30-your-design-made-them-quit/)
- Measured: two empty states, both a bare `Text` with padding and no control. The apps one is what
  a person sees if the app list comes back empty; the widget one is the whole body of the picker
  sheet, and the composable returns straight after it. The other empty strings I first listed here
  (`rules_history_empty`, `rules_activity_empty`) are counters inside a row rather than empty
  states, and `pie_slices_empty` sits above an "Add a slice" control, so those three are not
  findings.
- Change: one action each. Apps: a rescan. Widget picker: a line that says where widgets come from
  and a way to refresh the provider list.

### 11. Two red alarms stacked, and the same five permissions stated twice
- Where: `ui/settings/LockSettingsSection.kt:67-68` (two `PermissionBanner`s in a row),
  `ui/settings/FilterScreen.kt:107` (banner) with five `PermissionRow`s below it
- Breaks: chapter 24, users react then rationalize (https://productdesignpsychology.com/24-users-react-then-rationalize/)
  and chapter 29, users will ignore you (https://productdesignpsychology.com/29-users-will-ignore-you/)
- Measured: `PermissionBanner` draws `errorContainer` (red) with a title, a body and an Allow
  button, one per missing permission. The lock page can show two at once before the first control.
  The filter page shows one banner plus five permission rows, so the same grant is described twice
  in two visual languages.
- Change: one banner at most per page, in a neutral container unless the feature is actually
  broken, and let the permission rows be the only place a grant is stated. On the lock page, the
  two grants belong in one banner that names both.
- Shipped, and what the render shows: the banners are gone from the lock page and from the filter
  page, so the permission rows are the only place a grant is stated. `lock-settings.png` is taken
  from a fresh `LockSettingsStore`, which is both grants missing, and it opens on the feature's
  own switch, then two plain rows: "Accessibility service, Not granted, Allow" and "Notification
  access, Not granted, Allow", each with one line saying what the grant is for. No red, no second
  description of the same grant, and nothing on the page competes with the switch for the first
  look. The 320dp render says the same thing in the same order at the narrow width.

### 12. 45 spacing values, and one of them does two jobs
- Where: `ui/` (all files)
- Breaks: chapter 20
- Measured: 45 distinct `dp` values. 19 of them are gaps (2, 3, 4, 5, 6, 7, 8, 10, 12, 14, 16, 18,
  20, 24, 28, 30, 32, 40, 46). `8.dp` appears 54 times and is used both between a label and its
  control (`ChoiceRow`, `ui/settings/SettingsScreen.kt:547`) and between a section header and the
  rows under it (`SectionHeader`, `:534`). Proximity therefore says "these belong together" about
  two different kinds of relationship.
- Change: one scale for gaps (4, 8, 12, 16, 24, 32), with section gaps at least one step above
  inside-row gaps. Component sizes can stay off-scale.
- Counted again against the current tree: `ui/` holds 49 distinct `dp` values, up from 45 when
  this was first written. `16.dp` appears 103 times, `8.dp` 89, `4.dp` 52, `12.dp` 45, `24.dp` 19,
  and the rest tail off through 2, 3, 5, 6, 7, 9, 10, 14, 18, 20, 28, 30, 32, 40 and 46. The
  double duty is unchanged: `SectionHeader` sets `top = 24.dp, bottom = 8.dp` and `ChoiceRow`
  sets `vertical = 8.dp`, so the gap that says "a new section starts here" is the same 8dp as the
  gap between a label and the chips it labels.
- Shipped: a section boundary has its own step. Every section header in settings now sets
  `top = 32.dp, bottom = 8.dp` (the six headers: the hub's `SectionHeader`, the one handed
  editor's, the capsule page's `Header`, the filter's `FilterSectionHeader`, the capsule look
  sections' `LookHeader` and the action centre's), while `ChoiceRow` keeps `vertical = 8.dp` and
  the row rhythm stays at 16dp. Nothing else moved: the 4dp and 12dp call sites are untouched, and
  no page was redesigned. After it, `ui/` still holds 49 distinct dp values, `16.dp` 103 times,
  `8.dp` 89, `24.dp` 13 and `32.dp` 12. So "a new section starts here" is now 32dp against 8dp
  inside a control group, and proximity says two different things for two different
  relationships.
- What the render showed before the change: `settings-appearance.png` is the page where this is easiest to see,
  because it has two kinds of grouping on one screen. Under APPEARANCE the Theme row, the Blur
  row and the Icon size label with its slider are separated by the same 8dp that separates the
  LAYOUT header from Grid columns, so the eye gets one rhythm for two different relationships.
  The page reads cleanly and no single gap looks wrong; the cost is that proximity stops being
  information, which is exactly the chapter 20 point. Open.

### 13. The Performance page is written for the person who built it
- Where: `res/values/strings.xml` `perf_*`, rendered at `SettingsScreen.kt:411-441` (on the
  wrong page today, item 1)
- Breaks: chapter 9, your knowledge is the problem (https://productdesignpsychology.com/9-your-knowledge-is-the-problem/)
- Measured: "Cold start", "Average frame", "95th percentile frame", "Janky frames", "Display
  refresh", "Status bar inset", "Drawer backdrop", "Navigation bar inset". All eight rows are named
  in instrumentation vocabulary, and two of them ("Status bar inset", "Navigation bar inset") are
  the same fact in two directions.
- Change: name the rows in a person's terms ("Startup time", "Smoothness", "Screen refresh") and
  move the raw numbers, including both insets, under one "Numbers" disclosure. The page can stay;
  it just stops reading like a debug build.

### 14. The hub names subsystems; its descriptions restate the mechanism
- Where: `ui/settings/SettingsScreen.kt:450-459` (`SettingsPage`) and the `page_*_desc` strings
- Breaks: chapter 21, users don't think in tasks (https://productdesignpsychology.com/21-users-dont-think-in-tasks/)
- Measured: eight hub rows at `SettingsScreen.kt:456-463`, three of which name an internal part
  (One Handed Mode, Action Center, Performance). The descriptions restate the
  mechanism rather than the outcome: "The drag handle, the ring and its shape", "The lock panel, its
  tab, accent and history", "Swipe-down actions and their settings". None of the eight says what
  the person gets.
- Change: keep the names, rewrite the descriptions as outcomes ("Open any app without moving your
  hand", "Read your notifications without unlocking"). One line each, same layout.

## Checked and satisfied (not findings)

- Chapter 13, targets and signifiers: `PermissionRow` (`ui/settings/PermissionRow.kt:38-42`) has a
  56dp minimum height, makes the whole row the target, and shows a visible Allow button when not
  granted. The rule this item protects is already implemented here.
- Chapter 13, legibility over a photo: the drawer scrim is black at 0.58 and `DrawerContrastTest`
  computes both a white and a black wallpaper. Recorded in `docs/INTERACTION-RULES.md`.
- Chapter 25, loss aversion: applying a theme offers `theme_undo`, so a replacement keeps an undo.
- Chapter 19, progress: the ring opens with eight real slices before anything is configured
  (`data/Pie.kt`, "the ring the handle opens before anything is changed"), so the first use does
  not start at zero.
- Chapter 11, first read: the home screen shows clock, grid, pill and settings mark, and the
  five-second question ("what is this") answers itself. Needs a device to confirm on a real
  wallpaper.
- Chapter 16, primary action: the top bar's back arrow is in the same place on every page, and the
  top bar is shared.

## Process notes (not interface items)

- Chapter 34, the metric is not the user: the smoke gate compared two screenshots, which passed
  when an unrelated page changed and failed when nothing moved. The build agent has already
  replaced it with an instrumented assertion plus a picture written by the same test. Nothing here
  touches the release gate; this note exists so the next person does not re-introduce a picture
  comparison.
- Chapter 37, you design the same mistakes: there is no decision log. The reasoning behind the
  single-page settings, the JSON screen's deletion and the nine themes lives in commit messages and
  in chat. `docs/` records behaviour well and decisions not at all.
- Chapter 33, a redesign won't save you: the order below is deliberately one item at a time. The
  first four are moves and deletions, not redesigns.

## Order of work

1. Item 1 and 1b (the misplaced rows) and item 3 (dead page): deletions and moves, no design
   decisions.
2. Item 8 (the lock tab target): correctness, testable with a unit test on the window size.
3. Item 2 and item 4 (duplicate headers, terminology): copy and structure, one pass.
4. Items 5, 6, 13 (option counts and vocabulary): the bigger edits, each behind its own check.
5. Items 9, 10, 11 (signifiers, empty states, banners): needs a device to verify the result.
6. Item 12 and item 14 last, because both touch every screen and both are easy to get wrong in a
   hurry.
