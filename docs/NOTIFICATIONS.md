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
| Wi-Fi network | `wifi`, `wifiConnected` | `wifi` matches the connected network's name containing the text; `wifiConnected` is true or false for being on Wi-Fi at all |
| Bluetooth device | `bluetooth`, `bluetoothConnected` | The same shape over the names of the connected devices |
| Place | `place` | `name`, `latitude`, `longitude`, `radiusMetres`; matches when the last known fix is inside the circle |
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
| Summarize | `summarize` | Holds matching notifications during `window`, then posts one summary that stands for them, grouped by the app's own grouping key | Yes |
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

### The mute path, step by step

1. The listener is handed the notification, after the app has posted it.
2. The engine decides `mute`.
3. `NotificationManager.cancel` removes the app's notification.
4. A copy is posted on `uncomplace.quiet`, importance low: no sound, no vibration, no heads-up.
5. On `high`, Do Not Disturb is switched on for 30 seconds and then put back.

### Mute modes

| Mode | What it adds | Needs |
| --- | --- | --- |
| `default` | The quiet copy | Post notifications |
| `high` | Do Not Disturb for 30 seconds around the mute | Post notifications + Do Not Disturb access |

BuzzKill lists three modes (`low`, `default`, `high`). `low` there means "ask the system to mute
it"; Android has no such call, so here `low` and `default` do the same thing and the setting offers
the two that differ. Saying otherwise would be inventing a difference.

### What to check on the first device pass

Expectations, not results: none of this has run on a phone.

- **The sound may already have played.** The listener is handed the notification after it is
  posted, so on a fast device the alert can land before the cancel. If it does, the honest fix is
  the `high` mode, which quietens the phone around the mute.
- **Some OEMs re-alert on a repost.** If the copy buzzes, the channel's importance is being
  overridden by the skin. Check Settings → Apps → uncomplace → Notifications → Quiet rules.
- **Group summaries.** Summaries are skipped on purpose (cancelling one can take its children), so
  muting a child may not stop the summary's own alert.
- **Conversations.** On Android 11+ a messaging app's conversation notification may be re-posted
  by the app when cancelled; the rule will mute the repost too, but it can flicker.
- **Do Not Disturb.** `high` needs Do Not Disturb access; on MIUI and One UI the restore to the
  previous filter is the part to watch, since a skin can keep DND on.
- **Clear all.** A quiet copy is swipeable and goes with "Clear all", which is intended: the rule
  mutes, it does not keep.

The first rule to try is the built-in one: Settings → Notification rules → Mute an app for 10
minutes. It is one app, one mute, and it switches itself off, so a wrong result is easy to undo.

## Summarize

A summarize rule holds its notifications the way a batch rule does, and when the window closes it
posts one notification instead of restoring them one by one: the app's label, the count of what was
held, and the held notifications' own titles, capped at five lines with "N more" under them. The
held copies are posted in the app's own group, and the summary carries that group, so the whole
window can be swiped away in one go.

Android groups notifications per package, so the group is our own key built from the app's own
grouping key: two conversations the app keeps apart stay apart. Nothing is counted that was not
held.

## Activity

The engine already works out, for every notification, which rules were looked at and did not fire
and why (conditions did not match, outside the window, a cooldown already running, no actions).
Those are kept newest first, 200 deep, clearable, and shown under Notification rules → Activity with
the time, the rule's name and the reason. A rule that is simply switched off is not recorded: that
is not news about a notification.

## What is not tested

Wi-Fi, Bluetooth and place are read when the notification arrives, not tracked in the background. Each
can be unreadable rather than absent (no permission, a radio that is off, no fix), and an unreadable
state never satisfies a condition: a rule that asks to mute only on the office Wi-Fi does not fire
everywhere because the name could not be read.

Nothing here has run on a phone. The engine, the matcher, the JSON and the store are covered by 33
JVM tests (`MatcherTest`, `EngineTest`, `RuleJsonTest`); the listener, the executor, the alarm
screen and the permission flow are compiled but unexercised. Specifically unverified on a device:
whether the quiet copy really stops sound on a given OEM, the full-screen alarm over the lock
screen, torch blinking, quick-reply filling, Tasker/MacroDroid broadcasts, and the three network and
place conditions, which have JVM tests for their logic but have not been read from a real radio or a
real fix.

## Built since this page was written

All four rows that used to sit here are closed, and each is in a shipped version:

- **"Batch every"** (0.9.61): a batch action can carry `everyMinutes`. The held notifications come
  back on the next multiple of that interval rather than at the window's end, and never later than
  the window's own end. `EngineTest` holds the arithmetic: a notification held at 12:07 with a 30
  minute interval comes back at 12:30, is not due a minute before, and is due at the mark.
- **Folders in the UI** (0.9.58): the rules list groups by the rule's `folder`, in the order each
  folder first appears, and rules with no folder follow under their own heading.
- **Timer extras and "is urgent"** (0.9.59): conditions `timerBelowMs`, `timerAboveMs` and `urgent`.
  A countdown is read from Android's own chronometer extras, and a notification without one does
  not match either timer condition, which is not the same as a timer at zero. "Is urgent" is the
  app's own claim, read from the notification's priority.
- **Backups** (0.9.60): every rule change writes a JSON backup, three are kept, and the rules page
  shows the newest and can put it back. A restore backs up what it replaces first.

## The wording-based category

BuzzKill classifies a notification's wording into a fixed set of categories. Here the phrase
filters do the same job and say what they mean: a rule can match any words in the title, the text,
the subtext, the app name or the people, combined with all-of, any-of, not-all-of and none-of, and
read them case-sensitively when the rule says so. A fixed category is a guess about someone else's
words; a phrase is their own. So this row is met by a better tool rather than copied.
