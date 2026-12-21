# Serial 11 working notes (not part of the shipped docs)

Branch: `lock/11-lock-widgets`. Scope: any widget on the lock screen, plus Sillby parity.

## Environment facts found the hard way

- Toolchain is built by hand under `/workspace/tools` (JDK 17 at `jdk-17.0.21.1+2`,
  Android SDK at `/workspace/tools/sdk`, `local.properties` points at it).
- `sdkmanager` cannot finish a large package inside one bash call, and **no background
  process survives a bash call** (the sandbox kills the process group, `setsid` included),
  so every Gradle invocation has to fit in ~110 s. Gradle's up-to-date checks and build
  cache persist on disk, so repeated calls do make progress.
- Platform 37.1 had to be fetched by hand:
  `curl -o /tmp/p.zip https://dl.google.com/android/repository/platform-37.1_r01.zip`
  then unzip into `/workspace/tools/sdk/platforms/android-37.1`. AGP refuses the platform
  unless `package.xml` is inside it, and installs a second copy (`android-37.1-2`) when it
  thinks the first is broken.
- Build command that fits the time limit:
  `JAVA_HOME=/workspace/tools/jdk-17.0.21.1+2 ANDROID_HOME=/workspace/tools/sdk ./gradlew
  --no-daemon -Dorg.gradle.jvmargs="-Xmx900m -XX:MaxMetaspaceSize=400m"
  -Dkotlin.compiler.execution.strategy=in-process :app:compileDebugKotlin`
  (1 CPU, ~1 GB RAM: the repo's own `-Xmx3g` cannot be honoured.)

## Design landed on

Part 1, widgets on the lock screen, two hosts, one panel:

- `LockPanelService` (accessibility service, `canRetrieveWindowContent="false"`) draws the
  tab and the panel as a `TYPE_ACCESSIBILITY_OVERLAY` window. This is the only non-root way
  to draw over the keyguard that survives Android 10+ background-activity limits.
- `LockPanelActivity` (`showWhenLocked`, `turnScreenOn`) draws the same panel: it is the
  in-app preview, and the full-screen-intent entry point for the cases where the
  accessibility route is not wanted.
- Both render `LockPanel`, and both use one `AppWidgetHost` owned by `LockPanelController`,
  so the widget ids are the same ones the home screen already holds.

Part 2, Sillby parity, is the panel's own pages: Widgets, Notifications, Controls, Notes,
Calendar, Status, plus its privacy rules, grouping, pin/keep, history, retention, export.

## State

- Code written: widget surfaces, lock settings, tab service, panel activity + panel composable,
  notifications listener/history, controls, notes, calendar, status, settings section, manifest,
  strings, accessibility XML, docs/LOCK-SCREEN.md, three new store tests.
- `:app:compileDebugKotlin` passes; manifest and resources compile. Unit tests not run to
  completion (time limit).
- Two commits on `lock/11-lock-widgets`, authored as Jeff9James <jeffrinjames99@gmail.com>.
- **Push failed**: this sandbox has no GitHub credentials (https asks for a username, ssh has no
  key, `tools github` exposes no push). The branch exists only in /workspace/uncomplace, and
  `git format-patch -2` output is at /downloads/serial11-lock-widgets.patch for whoever can push.

## Remaining

- push the branch (needs credentials) and open the PR
- run the unit tests to completion
- the gaps listed at the end of docs/LOCK-SCREEN.md: reply from the panel, grouping by person,
  drawing avatars and media, wiring the full-screen-intent route
