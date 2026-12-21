# The card creator: cards the person makes, and the templates they start from

Serial item 10, rows **C3** (card creator: custom shortcuts, sliders, barcodes) and **C11**
(ready-made card templates) in [FEATURES-CAPSULE.md](FEATURES-CAPSULE.md). A card is something the
person put in the capsule themselves, as opposed to the live activities the capsule reads from
notifications. When nothing is live, the expanded card is their cards.

## What it does

- **A shortcut card** opens one app, or one website, in a tap. The creator asks for a name, an
  optional line under it, and what it opens. A website address typed without a scheme gets
  `https://` put in front of it; anything without a host and a dot in that host is refused with a
  reason instead of saved.
- **Six ready-made templates** are card designs - their width, their style and the words on them -
  so a card is two taps instead of five. A template drops into the same editor with its fields
  already filled, and nothing is saved until the person points it at something.
- **Width and look** are part of the card: compact or wide, tonal, filled or outlined. That is the
  whole difference between most templates.
- **Order** is the person's: the strip draws the cards in the order the page lists them.

## Files

| File | What it owns |
|---|---|
| `capsule/cards/CardModel.kt` | the card, the draft, the address rules, the ordering - pure Kotlin, no Android |
| `capsule/cards/CardKinds.kt` | the kind registry and the shortcut kind |
| `capsule/cards/CardTemplates.kt` | the ready-made templates, as data |
| `capsule/cards/CardStore.kt` | the cards as JSON in the app's own preferences, and `CardRuntime`, one store per process |
| `capsule/cards/CardRunner.kt` | what a tap runs |
| `capsule/cards/CardStrip.kt` | the strip inside the capsule's expanded card |
| `capsule/cards/CardsScreen.kt` | the creator page: templates, the cards, the editor |
| `capsule/cards/CardEditorDialog.kt` | the editor, and the app picker |
| `capsule/cards/CardsActivity.kt` | the creator as a real activity |

## The one extension point

A card kind that arrives later registers itself and edits nothing here. A barcode card, for
instance, needs a number typed into a field of its own and a tile tall enough to scan:

```kotlin
object BarcodeKind : CardKind {
    override val id = "barcode"
    override val label = "Barcode"
    override val blurb = "A loyalty card the scanner reads off the screen."
    override val needsTarget = true
    override val cardHeightDp = 88                      // taller than the 64 a shortcut gets
    override val targetEntry = CardTargetEntry.Field(
        label = "Barcode number",
        hint = "The number under the bars",
        input = CardTargetInput.Number,                 // the editor turns this into a number pad
    )
    override val run: ((Context, CapsuleCard) -> Boolean)? = null   // read, not tapped
    override val face: (@Composable (CapsuleCard, Modifier) -> Unit)? = { card, modifier ->
        Barcode(card.target, modifier)                  // its own drawing, inside the tile
    }
    override fun targetProblem(draft: CardDraft): CardProblem? =
        if (draft.target.all { it.isDigit() }) null
        else CardProblem.Custom("A barcode is digits only.")
}
```

What the kind decides, and what the strip keeps:

| The kind decides | The strip keeps |
|---|---|
| `targetEntry`: one field with its own label, hint and keyboard, or the app/website pair | the surface, the style colours and the width |
| `cardHeightDp`: how tall the tile is | the tap action, when `run` is not null |
| `face`: what is drawn inside the tile | the plain name and line, when `face` is null |
| `targetProblem`: its own rule, in its own words | that a card with no name cannot be saved |

Every member past `needsTarget` has a default, so a kind states only what it has an opinion about:
`targetEntry` defaults to one field called "Target", `cardHeightDp` to 64, `face` and `run` to
null, and `targetProblem` to refusing an empty target. The editor asks the kind how to collect a
target and never asks which kind it is; the strip asks the kind what to draw and never names one.

Two kinds are expected through that door and are **not built here**: a barcode card (row C4, its
own builder) and a slider card (rows C7-C9, another builder). Until they register, the creator
offers the shortcut kind and the templates that use it.

## Where it is reached from

Tap the capsule's pill, then **New card** in the strip. The creator is an activity, not a window of
the capsule's service, because it needs the app's theme, the system back gesture and a lifecycle.
It is not exported and has no launcher entry of its own.

The overlay holds the draw-over permission, which is what lets it start an activity while another
app is in front.

## Two seams in files this feature does not own

1. `capsule/CapsuleUi.kt`: the empty state of the expanded card is now `CardStrip()` instead of the
   "Nothing is live right now." placeholder, and that placeholder's composable is gone. One call
   site, one import.
2. `AndroidManifest.xml`: one `<activity>` entry for `CardsActivity`, at the end of `<application>`.

Everything else is in `capsule/cards/`.

## Storage

`uncomplace.capsule.cards` in the app's own preferences, one JSON array of cards. A field this build
does not recognise falls back to its default rather than dropping the card, so a card written by a
newer build survives a downgrade with its width and style reset and its title, target and order
intact.

## What has not been checked

Nothing here has been compiled or run on a phone yet: this sandbox has one CPU and the Gradle
configuration phase alone does not finish inside the command ceiling, so the first compile is CI's
on the pushed branch. What that leaves unknown:

- whether `Card(onClick = ...)` and `OutlinedCard(onClick = ...)` are the stable overloads in the
  Material 3 version this BOM resolves to (the opt-ins are already there, which costs a warning at
  worst);
- the strip's height inside the expanded card: the tiles are fixed at 64 dp, the card is 344 dp
  wide, and a wide card is 300 dp, so one wide card plus the new-card tile needs a scroll;
- whether starting the creator from the overlay works on One UI without a prompt;
- the app picker on a phone with many apps.

## Order to check it in, once it builds

1. Capsule on, nothing live, tap the pill: the strip and **New card** are there.
2. New card, pick an app, save: the card is in the strip and opens the app.
3. A website card: `example.com` saves as `https://example.com`; `not a website` is refused with the
   reason under the fields.
4. A template: two taps to a saved card, and its width and style are the template's.
5. Move a card up, restart the app: the order held.
6. Delete the last card: the strip says what cards are for instead of showing an empty row.
