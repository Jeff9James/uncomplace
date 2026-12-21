# uncomplace

An Android home screen for people who are not complacent with what the launcher market already
offers. Free, no ads, no paid tier, open source, built in public.

This repository is at **step 1**: it is a working launcher. Install it, set it as your home app,
and it lists every app on the device with its real icon and label, opens it from the icon, and
gives a long press the two system actions a launcher is allowed to offer.

## What it does today

- Registers as a home app (`MAIN` / `HOME`), so Android can set it as the default launcher
- Lists every launchable activity through `LauncherApps`, alphabetically, with badged icons
- Reflows the grid by window size class (4 / 5 / 6 columns) via `material3-adaptive`
- Launches an app out of the icon that was tapped, with the icon's bounds as the animation origin
- Long press: haptic, then a sheet with **App info** and **Uninstall**
- Live updates: installing, removing or updating an app refreshes the grid without a restart
- Offers to take the home role when it is not the default yet
- An app drawer: every app alphabetical with sticky letter headers, a search field at the top and
  an alphabet strip on the right edge that follows the finger
- A setting that makes the drawer the home screen, so there is no wallpaper page behind it
- A pie: an edge handle that opens a ring of apps, actions and curved sliders

## Themes

A theme is the whole look of the home screen, as raw JSON: the icon mask, the palette, the type's
family, roundness and label treatment, the grid's density and lattice, the clock and the scrim. Nine
ship with the app, one of them with a light and a dark ground that follow the phone, the theme screen applies, pastes, copies and shows the schema, and the picker draws each
theme's own home screen beside its name so a theme can be judged without applying it. See
[`docs/THEMES.md`](docs/THEMES.md) for what each one is and what makes the square ones square.

The JSON is the whole API: any model can write a theme, delete one with
`{"action":"delete","id":"the-id"}`, or edit a copy of one that ships, with no MCP, no CLI and no
key. A paste is read, validated with the exact reason for anything it could not use, previewed as a
home screen, applied only when accepted, and undoable. See
[`docs/JSON-THEMES.md`](docs/JSON-THEMES.md).

## Widgets

A widget picker in a bottom sheet, grouped by widget name, with the provider's preview at the
shape it asks for and its size in cells underneath. A widget that is added is drawn on the home
screen, and widgets can be stacked.

## The pie

A handle on the edge of the home screen. Swipe inward and a ring of slices opens beside it: apps,
actions (flashlight, auto-rotate, Do Not Disturb, Wi-Fi, Settings) and sliders (media, ring and
alarm volume, brightness) that bend round the ring and are written while the finger moves. Hold a
slice for its second action, point a slice at another ring for rings inside rings, and the whole
setup is JSON: copy it out, paste one in.

It is the launcher's answer to [Pie](https://play.google.com/store/apps/details?id=com.piyush.pie),
which draws the same ring over every app through an accessibility service. A home screen has no
such service, so the ring lives on the home screen and holds what a launcher can honestly do.
[`docs/ONE-HANDED.md`](docs/ONE-HANDED.md) is the full list of what is reproduced, approximated and not built.

## What is not here yet

Live widget renderings in the picker (the previews are the pictures the providers ship), every
size a provider offers rather than the smallest, hidden widgets per surface, and JSON apps.

## Design rules

Two sources, and they do not overlap:

- **Compose Material 3 with M3 Expressive** owns components, layout and design tokens. Where a
  Material component exists, it is used rather than assembled.
- **Emil Kowalski's skills** ([github.com/emilkowalski/skills](https://github.com/emilkowalski/skills),
  MIT) own timing and feel: curves, durations, springs, press behaviour, gesture thresholds and
  choreography.

Every interaction on the home screen is recorded with the exact value that ships and the skill
file it came from: [`docs/INTERACTION-RULES.md`](docs/INTERACTION-RULES.md).

## Build

```bash
./gradlew assembleDebug      # APK
./gradlew bundleRelease      # AAB
```

Requires JDK 17 and Android SDK platform 37.1 (`compileSdk = 37`, `compileSdkMinor = 1`,
`minSdk = 26`, `targetSdk = 36`).

GitHub Actions builds both artefacts on every push and pull request: see
[`.github/workflows/build.yml`](.github/workflows/build.yml).

## Install

Download the APK and open it on the phone, then set uncomplace as the home app; the app asks you
itself on first launch.

- **Release APK**, R8-shrunk, about 2.8 MB:
  [`latest/download/app-release.apk`](https://github.com/Jeff9James/uncomplace/releases/latest/download/app-release.apk)
- **Debug APK**, about 14 MB, for a stack trace that reads:
  [`latest/download/app-debug.apk`](https://github.com/Jeff9James/uncomplace/releases/latest/download/app-debug.apk)

Both are built by GitHub Actions on every push to `main`, signed with the test key below, and
published under those two fixed names, so the links never change.

One exception, once: the v0.1.0 debug APK was signed with the runner's throwaway key rather than
the committed one. Installing a build over that one needs a single uninstall first. Every build
from v0.2.0 on installs over the last without one.

## Signing

`keystore/uncomplace-test.jks` is a **public test key**, committed so that every build, local or
CI, upgrades over the last one without an uninstall. It is not a release key: anything that goes
to Play must be signed with a private upload key that is never committed.

## Licence

Apache 2.0. See [LICENSE](LICENSE).

The interaction rules in `docs/INTERACTION-RULES.md` quote from Emil Kowalski's skills, MIT
licensed, Copyright (c) 2026 Emil Kowalski.
