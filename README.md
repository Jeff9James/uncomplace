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

## What is not here yet

Themesets, widgets, hidden widgets, the drawer and JSON apps. Those are later steps and none of
them exist in this build.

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

Download the debug APK from the latest release and open it on the phone, then set uncomplace as
the home app; the app asks you itself on first launch.

## Signing

`keystore/uncomplace-test.jks` is a **public test key**, committed so that every build, local or
CI, upgrades over the last one without an uninstall. It is not a release key: anything that goes
to Play must be signed with a private upload key that is never committed.

## Licence

Apache 2.0. See [LICENSE](LICENSE).

The interaction rules in `docs/INTERACTION-RULES.md` quote from Emil Kowalski's skills, MIT
licensed, Copyright (c) 2026 Emil Kowalski.
