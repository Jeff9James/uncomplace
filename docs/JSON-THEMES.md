# Themes are JSON, and any model can write them

A theme is one JSON object. There is no editor, no MCP server, no CLI and no key: a model writes
the object from the schema, the object is pasted into the theme screen, and the launcher reads it,
shows what it found, draws it as a home screen, and applies it when the user says so. Undo puts the
last theme back.

The schema is in the app (**Theme → Schema → Copy the schema**) and in `Themeset.SCHEMA_DOC` in
`app/src/main/java/app/uncomplace/data/Themeset.kt`. Copying the schema is the whole setup step for
a chat model, a terminal agent or a raw API call.

## The four things a block can do

| What you want | What to paste |
| --- | --- |
| Create a theme | a themeset with an `id` nothing else uses |
| Update a theme | the same themeset with an `id` that already exists; it replaces it |
| Read a theme | nothing: copy any row on the theme screen, or "Copy this themeset" for the one in force |
| Delete a theme | `{"action":"delete","id":"the-id"}` |

A theme that ships with the app can be updated by pasting it under a new id, but it cannot be
created over and cannot be deleted, because it is how the launcher gets back to a look it knows.

## What happens to a paste

1. **Read.** One JSON object, parsed with `org.json`. Anything else is refused with the reason.
2. **Validated.** A field with the wrong type, a value out of range, an unknown enum, a colour that
   is not a colour, an unknown field: each one is listed with its path and what the app did
   instead. Errors stop the paste; notes do not, and they are shown before anything is applied.
3. **Previewed.** The parsed theme is drawn by the same code that draws the real home screen, so it
   is judged by looking at it.
4. **Applied.** Only after the preview. The theme, its grid, its label lines and its wallpaper blur
   become the launcher's own settings.
5. **Undone.** The snackbar after a change carries Undo, which puts back the theme and the grid that
   were in force before, and removes a theme the paste created.

Nothing about a paste can crash the launcher: an unreadable block comes back as an error, and the
theme in force stays in force.

## Why it is shaped like this

A theme is a material, a type ramp and a control language. `controls` names every component the
app has and says what each is made of; `type.ramp` gives a size in sp for each role the app sets
text in. A theme that omits either still applies — the controls fall back to `controls.default` and
the ramp falls back to the launcher's own scale — but the three built-in themes state all of it, and
`ControlContractTest` is what keeps them honest.

Every field has a default, so `{"id":"mine"}` is a valid theme and a model that only wants to
change the accent colour can say so in two lines. Unknown fields are reported and ignored rather
than refused, so a theme written for a later schema still applies today, and the note says which
field was dropped. Numbers are clamped rather than thrown out, and the note says which way.

## The library

Nine themes ship inside the app as the same JSON in `app/src/main/assets/themes/`: default,
material-you, cyberpunk, pixelated, hacker-terminal, tui-retro, windows-xp, liquid-glass and
instrument. Each one is a complete, copyable example of the format: copy it out, change a number,
paste it back under a new id. `docs/THEMES.md` says what each of them is.
