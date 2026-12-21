# Flow

Flow is uncomplace's action center: one rule is a trigger, the conditions that have to hold, and
the actions that run in order. A rule is JSON, so a model can write one and it can be pasted in.

This page records two things: what the app this is measured against actually does, and what of
that is in this build.

## The app this is measured against

**Flow: Action Center – Gestures**, by Ahmet Can Arslan, package `com.arslan.flowactions`.
Play listing last updated 12 December 2026, 4.8 stars over 90 reviews, 1,000+ installs, flagged
*In-app purchases*, and its data-safety section says no data collected and no data shared.

Sources:

- Play listing: <https://play.google.com/store/apps/details?id=com.arslan.flowactions>
- Privacy policy, effective 16 August 2026: <https://ahmet.ninja/FlowActions/privacy-policy>
- A review that describes the shipped feature set: <https://mondary.design/2026/10/flowactions-vos-gestes-android-dans-un-tiroir-de-bord/>

### Complete feature list, as shipped

Edge drawer

- Opens by swiping from the edge of the screen, over any app
- Left or right edge
- Handle position, handle size, and how reactive the handle is before it opens
- Drawer size, height, opacity, blur and dim of the screen behind it
- Light and dark Material themes
- Overlay can be switched off without uninstalling

Quick actions

- Shortcuts for apps
- Shortcuts for websites
- The person's own actions, organised around their habits

Custom gestures

- Draw a pattern and bind it to an action
- Strokes, swipes and hold gestures

Built-in Android actions

- Navigation: Back, Home, Recents
- Notifications, Quick settings, power menu, lock screen
- Screenshot
- Scroll and swipe on the person's behalf
- Rotation
- App management
- The catalogue depends on the permissions granted and on the device

Clipboard

- Local clipboard history, captured by the accessibility service
- Optional, and can be switched off at any time

Media

- Recent images, videos and files from the drawer
- Open them, or share them to another app

Shizuku

- Optional advanced actions: shell commands and system-level functions
- Shizuku is a separate app, must be installed, running and authorised; Flow does not include it

Privacy

- No account, no ads, no analytics, no backend
- Gestures, quick actions, clipboard history and preferences stored locally
- Data safety: no data collected, no data shared

Permissions it asks for, per its own policy: draw over other apps, foreground service for the
overlay, notifications, media access, vibration, boot completion, battery-optimisation status, and
the accessibility service.

### The paid tier

The Play listing carries the *In-app purchases* flag, but neither the listing, the privacy policy
nor the developer's site publishes what the paid tier contains or what it costs. **So the free and
paid feature lists cannot be separated from evidence.** Everything above is what the app advertises
as its feature set; this build implements all of it except where noted below, and there is nothing
to gate, because uncomplace is free with no paid tier by its own rules.

## What a rule is

```json
{
  "id": "shot",
  "name": "Screenshot",
  "enabled": true,
  "trigger": { "type": "drawer" },
  "conditions": [{ "type": "app", "package": "com.example.chat", "negate": true }],
  "vars": { "who": "jeff" },
  "actions": [
    { "type": "global", "name": "screenshot" },
    { "type": "wait", "ms": 300 },
    { "type": "copy", "text": "sent by ${who}" }
  ]
}
```

Triggers: `drawer` (the edge handle opened the drawer), `stroke` (a drawn shape, compared by shape
not by path), `app` (an app came to the front), `screen` (`on`, `off`, `unlock`), `boot`.

Conditions: `app` (with `negate`), `var` (with `negate`), `time` (a window, which may wrap past
midnight).

Actions: `launch`, `url`, `global`, `scroll`, `rotate`, `appInfo`, `uninstall`, `copy`, `shell`,
`wait`, `set`, `flow` (runs another rule, which is how chaining works; a chain stops at five deep).

Variables are `${name}`, plus `${foreground}` for the app in front, in any string field. A rule's
`vars` are in scope for its own actions; a `set` action sets one for the rest of the run, including
any rule it chains to.

The schema, in the same words the app shows on its schema screen, is `FlowRule.SCHEMA_DOC` in
`app/src/main/java/app/uncomplace/flow/FlowModel.kt`.

## What needs what

| Action | Needs |
| --- | --- |
| `launch`, `url`, `appInfo`, `uninstall` | Nothing beyond a launcher's normal visibility |
| `global`, `scroll` | The accessibility service |
| `rotate` | Modify system settings (`WRITE_SETTINGS`) |
| `shell` | Shizuku, a separate app. **Not wired in this build** |
| `copy`, `wait`, `set`, `flow` | Nothing |

| Trigger or feature | Needs |
| --- | --- |
| `drawer`, the edge handle | Draw over other apps, and a foreground service |
| `stroke` | The drawer, so the same two |
| `app`, `screen` | The accessibility service |
| `boot` | Boot completed broadcast |
| Clipboard history | The accessibility service |
| Recent media | Read media images |

## What is in this build

Built, compiled, and unit-tested on the JVM:

- The rule model, its JSON, and the schema doc
- The planner: triggers, conditions, time windows, variable substitution, chaining
- The stroke matcher (shape comparison: resampled, scaled into its own bounding box, compared by
  average distance)
- The store: persistence, import of one rule or a `{"rules": [...]}` document, export, enable and
  disable, and the three starter rules the drawer opens with
- The runner: launch, URL, global actions, scroll gesture, rotation, app info, uninstall, copy,
  wait, set, chained rules, and per-step results so a failure is reported rather than swallowed
- The accessibility service: window changes, screen on/off/unlock, clipboard capture, global
  actions, scroll gestures
- The edge handle service: overlay window, drag or tap to open, foreground notification with a stop
  action, edge/height/width/position settings
- The drawer: quick actions, the stroke pad, clipboard history, recent media
- The settings page: master switch, live permission state, handle shape, rule list with switches
  and delete, paste/export/schema of the JSON
- The gesture recorder: draw a stroke on a pad, name it, pick a system action or an installed app,
  and it saves a normal stroke rule with the points normalised to the pad

Stubbed, and says so when it runs:

- `shell` reports "Shizuku is not installed", or that it is installed but this build has no Shizuku
  client. No command is executed.

Not built:

- Holds and swipes as gesture types (only drawn strokes are matched)
- A gesture whose action is anything other than a system action or opening an app: those two are
  what the recorder offers, and anything else is written as JSON
- Media *sharing* from the drawer (opening works; sharing is a chooser away but not wired)
- The drawer's own opacity, blur and dim as settings (the scrim is fixed at 45%)

## What has not been tested

Nothing in this build has run on a device or an emulator. The unit tests cover the model, the
planner, the stroke matcher and the store; they cannot cover an overlay window, an accessibility
service, a foreground notification or the drawer activity. Those are compile-checked only, and
every one of them is a place Android is entitled to behave differently from the way the code
expects.
