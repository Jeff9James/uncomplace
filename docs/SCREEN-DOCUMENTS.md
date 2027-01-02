# Screen documents

A screen is data. What a page contains, in what order, and in whose words is a document the app
reads, not code the app was built with. That means a model can change one screen by rewriting one
document, with no build and no release.

This is not the themeset system. A themeset says what the whole app looks like. A screen document
says what one page contains. They are separate files, read by separate code, and editing one never
touches the other.

## Where the files live

| What | Where | Who writes it |
| --- | --- | --- |
| The document that ships | `app/src/main/assets/screens/<id>.json` | us, in the repo |
| A document written over it | `<filesDir>/screens/<id>.json` | anything that can write app storage |
| The last copy that parsed | `<filesDir>/screens/last-good/<id>.json` | the app, every time a document is read or written |

A stored document wins over the bundled one. A stored document that does not parse loses to the
last good copy, and that is what the page draws. A page never comes up empty because someone wrote
a bad document: it goes back to what it last was and the log says why.

## The shape

```json
{
  "id": "themeset-picker",
  "version": 1,
  "blocks": [
    { "type": "strip", "text": "Current" },
    { "type": "note", "text_key": "theme_current_note" },
    { "type": "value", "source": "current.name" },
    { "type": "strip", "text": "Theme JSON" },
    { "type": "actions", "actions": ["paste", "export", "schema"] },
    { "type": "strip", "text": "Themes" },
    { "type": "themes", "preview": true }
  ]
}
```

`id` names the screen. `version` is the document's own, for a later migration. `blocks` is the page,
in order.

## Block types

| `type` | Draws | Fields |
| --- | --- | --- |
| `strip` | A section header | `text` |
| `note` | A row of explanatory words | `text` or `text_key` |
| `value` | A row showing a value, not words | `source` (`current.name`), or `text` |
| `actions` | A row of buttons | `actions` - one or more of `paste`, `export`, `schema` |
| `themes` | One row per themeset, with its preview | `preview` (false drops the preview) |

Every block may carry `colour` and `size`. `colour` is a theme token (`primary`, `onSurface`,
`onSurfaceVariant`) or a `#RRGGBB` literal. `size` is a text size in sp.

`text_key` is for a word the app already says, so a translated page stays translated when its
document is rewritten. `text` is literal words, for anything not translated anywhere else yet.

## What is refused, and why

A document that asks for something this build cannot draw is refused, with the reason naming what
was wrong. It is never drawn as a gap: a page with a hole in it looks finished and is not.

- a `type` that is not in the table above
- an `action` nothing behind it performs
- an `actions` block naming no actions at all
- a `text_key` the app has no words for
- a `colour` that is neither a token nor a `#RRGGBB`
- no `id`, no `blocks`, or an empty `blocks` array

The reasons come back from `ScreenDocuments.parse` and are logged. `ScreenDocuments.write` refuses
the same things and changes nothing on disk when it does.

## Adding a screen

1. Add `app/src/main/assets/screens/<id>.json`.
2. Give the screen a composable that reads it with `ScreenDocuments.load(context, "<id>")` and draws
   each block type it names. The themeset picker
   (`app/src/main/java/app/uncomplace/ui/settings/ThemePickerScreen.kt`) is the worked example.
3. If the document names a block type, action, word or colour that is new, add it to
   `ScreenDocuments.BLOCK_TYPES`, `ACTIONS`, `TEXT_KEYS` or `COLOURS` **and** to the renderer in the
   same change. A name in one without the other is the failure this design is meant to prevent.
4. Add a case to `ScreenDocumentTest` for the new name, and a frame to the screenshot test if the
   screen is one a person sees.

## The proof

`screens-picker-bundled.png` and `screens-picker-edited.png` in `docs/screenshots/` are the same
picker drawn by the same code: first from the document that ships, then from an edited copy of it
written at test time (a different order, the export button dropped, its own header words, no
previews). `ScreenDocumentShotTest` writes both.
