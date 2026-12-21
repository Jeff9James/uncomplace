# The equalizer in the music card

Row C12 of [FEATURES-CAPSULE.md](FEATURES-CAPSULE.md). This file is the engineering record.

## What it is

While music is playing, the capsule's music card draws the sound that is actually coming out of the
phone: 24 bands, each the peak of its slice of the captured waveform, in one of three shapes.

| File | What it owns |
|---|---|
| `capsule/eq/EqualizerLevels.kt` | waveform to bands, the loudness curve, smoothing. Pure |
| `capsule/eq/VisualizerFeed.kt` | the capture, and why it can fail |
| `capsule/eq/EqualizerDisplay.kt` | bars, wave and blocks, drawn from the live levels |
| `capsule/eq/EqualizerSettings.kt` | whether it shows, which shape, one store per process |

It is wired in one place: `CapsuleUi.MusicCard`, under the transport row. The settings live on the
capsule's own page, under **Equalizer**, with the switch, the three shapes and the audio grant.

## How the levels are made

- **Session 0**, the phone's whole output mix, because that is the only audio session a third-party
  app can attach to: another app's session id is not exposed to anyone. So the display shows the
  phone, not one player.
- **Peak per band, not average.** An average flattens music into a row of identical bars; a peak is
  what the eye reads as movement.
- **A square root curve**, because loudness is not linear. Without it quiet music draws as a flat
  line and everything loud draws at the ceiling.
- **Smoothing at 0.35**, so a capture twenty times a second reads as music rather than as noise.
- **Nothing animates without sound.** There is no idle animation and no fake waveform: an equalizer
  that moves while nothing is playing is a lie about the music.

## What it asks the person to grant

1. **RECORD_AUDIO** — a visualizer will not open without it. Asked for on the capsule's settings
   page, never at install.
2. **MODIFY_AUDIO_SETTINGS** — a normal permission, granted at install; it is what lets the
   visualizer attach to the global mix at all.

With the audio grant missing, the music card draws flat bars and a line saying which grant is
missing. With the visualizer refused by the phone, the same line says that instead.

## What has not been checked

- **Nothing has run on a phone.** The block was cut in a sandbox with one CPU and one gigabyte of
  RAM, where Gradle's configuration phase alone does not finish inside the per-command ceiling, so
  the composables and the capture have never been compiled here. CI compiles every branch.
- **Whether session 0 opens on a Samsung SM-M076B.** One UI sometimes refuses the global mix to a
  third-party app. The check is: play music, open the capsule, and see whether the bars move or the
  line names the grant. If they do not move with the grant held, the fallback is to read the media
  session's own volume as a single level rather than to invent motion.
- **Whether the capture survives the overlay being hidden.** The feed is opened when the music card
  is composed and released when it leaves, so a collapsed capsule holds no visualizer.
