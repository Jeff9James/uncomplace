# Notification rules

uncomplace runs notification rules the way BuzzKill (com.samruston.buzzkill) does: a rule is a set
of conditions on a notification and a set of actions to take on it. This file is the feature list,
what each part needs from Android, and what is not done.

Sources for the feature list: buzzkillapp.com (features, "Here's what BuzzKill can do", the help
index, the changelog to 40.0.0, "How to setup filters", "Muting notifications is not working").

## What is built

Code: `app/src/main/java/app/uncomplace/rules/` (model, matcher, engine, JSON, store) and
`app/src/main/java/app/uncomplace/notify/` (the listener, the executor, the alarm screen, boot
restore). UI: `app/src/main/java/app/uncomplace/ui/rules/RulesScreen.kt`, reached from Settings →
Notification rules.

### Conditions

| Condition | Field in JSON | Notes |
| --- | --- | --- |
| App, or every app | `packages`, `excludePackages` | Package names |
| Phrases and phrase groups | `filter`, `fields` | Four group types: `allOf`, `anyOf`, `notAllOf`, `noneOf`, nestable; matched against `title`, `text`, `subtext`, `app`, `people` |
| Per contact | `contacts` | Reads the notification's person extras and its title |
| Quiet hours and schedules | `schedule` | `22:00-06:00`; a window that ends before it starts runs past midnight |
| Day of week | `days` | 1 = Monday |
| Screen on | `screenOn` | |
| Do Not Disturb | `dnd` | |
| Ringer mode | `ringer` | |
| Charging, battery | `charging`, `batteryBelow` | |
| Headphones, media playing | `headphones`, `mediaPlaying` | |
| Orientation | `orientation` | |
| Notification category | `category` | Android's own category string, e.g. `msg` |
| Ongoing, clearable, group summary | `ongoing`, `clearable`, `groupSummary` | |
| Has a quick reply | `hasReply` | |
| Only on an update | `onlyOnUpdate` | True when the notification replaced one with the same key |

### Actions

Every action BuzzKill lists, with what actually happens here.

| Action | `type` | What it does | Works? |
| --- | --- | --- | --- |
| Mute | `mute` | Cancels the notification and reposts it as a quiet copy on our low-importance channel | Yes, with the caveat below |
| Cooldown | `cooldown` | Lets the first one through, then mutes (or `dismissToo` dismisses) for `seconds`, per conversation or per `sameDescription` | Yes |
| Alarm | `alarm` | Full-screen alarm notification on the alarm channel plus an alarm screen that rings through silent mode | Yes |
| Pocket check | `pocketCheck` | Vibration on the power button | **No.** A listener cannot see the power button |
| Remind me | `remindMe` | Re-posts and re-alerts every `repeatSeconds`, up to five times | Yes |
| Speak | `speak` | Reads `text`, or the title and text, through text to speech | Yes |
| Unsilence | `unsilence` | Puts the phone on sound for 20 s and reposts loudly | Yes |
| Batch | `batch` | Holds matching notifications during `window` and restores them when it ends | Yes |
| Add snooze button | `snoozeButton` | Holds the notification and brings it back after `seconds` | Yes (the button is on our copy) |
| Custom alert | `customAlert` | Reposts with its own sound, vibration and pattern | Yes |
| Flashlight | `flashlight` | Blinks the torch in `pattern` | Yes |
| Secret | `secret` | Replaces the notification with a generic one titled `text` | Yes |
| Sticky | `sticky` | Reposts it so it cannot be swiped away | Yes, on our copy |
| Summarize | `summarize` | Collects matching notifications into one | **Partial.** Holds them; the summary notification itself is not drawn yet |
| Add share button | `shareButton` | Adds a Share button that sends the text elsewhere | Yes |
| Dismiss | `dismiss` | Removes the notification, now or after `seconds` | Yes |
| Undo dismiss | `undoDismiss` | When the user swipes it away, posts a restore prompt for 20 s | Yes |
| Open notification | `openNotification` | Taps the notification's content intent | Yes |
| Press button | `pressButton` | Presses button `buttonIndex` | Yes |
| Reply | `reply` | Fills the quick reply with `text`, now or after `seconds` | Yes |
| Copy verification code | `copyCode` | Finds a 4-8 digit code, copies it, optionally dismisses | Yes |
| Restore after reboot | `restoreAfterReboot` | Keeps a snapshot and posts it back after a restart | Yes |
| Set ringer | `setRinger` | Sets ringer `ringer` and optionally Do Not Disturb `dnd` | Ringer yes; DND needs its own permission |
| Trigger Tasker | `triggerTasker` | Broadcasts title, text, app and package | Yes, if Tasker is installed |
| Trigger MacroDroid | `triggerMacroDroid` | Same, for MacroDroid | Yes, if MacroDroid is installed |
| Keep latest | `keepLatest` | Dismisses the previous notification the rule handled | Yes |
| Toggle rule | `toggleRule` | Switches rule `ruleId` on or off | Yes |
| Reject call | `rejectCall` | Ends an incoming call | **No.** Needs the call-screening or telecom role |
| Multi-tool | (several actions in one rule) | Every action in `actions` runs | Yes |

Rule priorities resolve conflicts: a mute at the same or a higher priority as an alarm, reminder,
unsilence, custom alert, flashlight or speak cancels that attention action.

## What each part needs from Android

- **Notification access** (`BIND_NOTIFICATION_LISTENER_SERVICE`): the whole engine. It is not a
  runtime permission; the user grants it on Android's own page, Settings → Notification access.
  The rules screen shows whether it is on and opens that page. Until it is on, the service is
  never bound and no rule runs.
- **Post notifications** (`POST_NOTIFICATIONS`, Android 13+): every action that reposts a
  notification as our own copy: mute, secret, sticky, custom alert, batch restore, snooze,
  summarize, undo dismiss, restore after reboot. Denied, the original is still cancelled.
- **Do Not Disturb access** (`ACCESS_NOTIFICATION_POLICY`): only the `dnd` half of `setRinger`.
  Without it the ringer still changes.
- **Receive boot completed** (`RECEIVE_BOOT_COMPLETED`): restore after reboot.
- **Flashlight** (`FLASHLIGHT`): the flashlight action.
- **Location, usage access, microphone, camera:** not requested, because no condition here reads
  them. BuzzKill's location, "app is open", microphone-state and orientation-via-sensor conditions
  would each need one; only orientation is built, from the configuration, which needs nothing.

## What a mute can and cannot do

Android gives no API to silence another app's notification. What this does is cancel the
notification and post its own copy on a low-importance channel: no sound, no vibration, no heads-up,
still in the shade. That is what BuzzKill does too, and its own help page says so.

The cost of a copy, said plainly: the app's own buttons are gone unless the copy rebuilds them, and
tapping the copy opens the app rather than that conversation. Notifications that are group
summaries are skipped, because cancelling a summary can take its children with it.

## What is not tested

Nothing here has run on a phone. The engine, the matcher, the JSON and the store are covered by 33
JVM tests (`MatcherTest`, `EngineTest`, `RuleJsonTest`); the listener, the executor, the alarm
screen and the permission flow are compiled but unexercised. Specifically unverified on a device:
whether the quiet copy really stops sound on a given OEM, the full-screen alarm over the lock
screen, torch blinking, quick-reply filling, and Tasker/MacroDroid broadcasts.

## Not built

- Summarize's summary notification (holding works, the single summary does not).
- BuzzKill's "batch every", which restores at fixed times of day rather than at the window's end.
- Folders in the UI (the `folder` field exists and is written, the screen does not group by it).
- Activity view in history (which rules did and did not fire and why is computed by the engine as
  `skipped`, but the screen shows only what fired).
- Notification-timer extras ("timer below or above"), "is urgent", and the wording-based category.
- Backups: BuzzKill auto-exports; here the JSON export is manual.
