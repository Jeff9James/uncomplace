package app.uncomplace.json

/**
 * The prompt this app hands to a model.
 *
 * Five cases, one prompt each: a feature the phone does not have, a widget no app shipped, a
 * themeset, a modification of this install, and a whole app rewritten in JSON. Each prompt is
 * generated from the same constants the validator uses, so the vocabulary a model is told about
 * is the vocabulary that will be accepted. That is the only way a prompt and a parser stay in
 * step: neither is written twice.
 */
object PromptBook {

    val kinds = listOf(
        JsonKind.FEATURE,
        JsonKind.WIDGET,
        JsonKind.THEME,
        JsonKind.MOD,
        JsonKind.APP,
    )

    fun title(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE -> "A feature my phone does not have"
        JsonKind.WIDGET -> "A widget no app ships"
        JsonKind.THEME -> "A theme"
        JsonKind.MOD -> "A change to this install"
        JsonKind.APP -> "An app, remade in JSON"
    }

    fun blurb(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE -> "Tell a model what you wish the launcher or the phone did. It writes a tile that does it."
        JsonKind.WIDGET -> "A widget built from real readings on this phone, drawn by uncomplace."
        JsonKind.THEME -> "The whole look as one JSON object: mask, palette, type, grid, clock, wallpaper."
        JsonKind.MOD -> "Hide, rename, or re-set a launcher setting, for this install only."
        JsonKind.APP -> "A whole app, screen by screen, in the same vocabulary, with its own permissions."
    }

    /**
     * The whole prompt, with the user's own words in the slot the app leaves for them.
     *
     * [wish] is what the user typed into the box. It is placed last, under a heading, because a
     * model reads the rules and the schema first and the request second, and a request that
     * arrives before the vocabulary is a request the model answers from memory.
     */
    fun prompt(kind: JsonKind, wish: String): String {
        val asked = wish.trim().ifBlank { "<write what you want here>" }
        return buildString {
            appendLine("You are writing one JSON document for uncomplace, an Android launcher whose")
            appendLine("whole interface is data. It will be pasted into the app and applied to the")
            appendLine("copy installed on this one phone.")
            appendLine()
            appendLine("TASK")
            appendLine(task(kind))
            appendLine()
            appendLine("RULES")
            appendLine(SHARED_RULES)
            appendLine(kindRule(kind))
            appendLine()
            appendLine("VOCABULARY")
            appendLine(schema(kind))
            appendLine()
            appendLine("EXAMPLE")
            appendLine(example(kind))
            appendLine()
            appendLine("WHAT I WANT")
            appendLine(asked)
        }
    }

    private fun task(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE ->
            "Write a feature: a tile on the home screen with a name, an icon and a list of actions.\n" +
                "It is the feature the person asked for, built out of the actions below and nothing else."
        JsonKind.WIDGET ->
            "Write a widget: one content tree drawn on the home screen. It may only show values\n" +
                "from the bindings below, read from this phone at the moment it is drawn."
        JsonKind.THEME ->
            "Write a themeset: one object holding the whole look of the home screen."
        JsonKind.MOD ->
            "Write a modification: a list of operations that change this install of the launcher,\n" +
                "applied at draw time and reversible by turning the modification off."
        JsonKind.APP ->
            "Write an app: one or more screens of the vocabulary below, the capabilities it needs,\n" +
                "and its own starting state. It runs inside uncomplace, full screen, with its own data."
    }

    private val SHARED_RULES = listOf(
        "- Reply with one JSON object and nothing else. No prose, no code fence, no comments.",
        "- Use only the keys and values named in the vocabulary. Anything else is refused.",
        "- Every number or word that describes the phone must come from a binding. Never write a " +
            "literal that pretends to be data, and never write a placeholder like \"42%\" or " +
            "\"Example\".",
        "- Ids are lowercase letters, digits, dot, dash or underscore, at most 64 characters.",
        "- Keep it small: at most 120 nodes, 8 levels deep, 40 children in one container.",
    ).joinToString("\n")

    private fun kindRule(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE ->
            "- A feature is at most four actions, run in order, from one tap.\n" +
                "- \"icon\" is the package whose icon the tile shows; leave it out to use the launcher's mark."
        JsonKind.WIDGET ->
            "- A widget's root is one node. Put the clock and the reading in one column.\n" +
                "- Text may hold tokens like {battery.level}; every token must be a binding below.\n" +
                "- A tap goes on a column, a row or a box, never on text."
        JsonKind.THEME ->
            "- A theme is the same object the app exports: palette is required, everything else falls back."
        JsonKind.MOD ->
            "- A modification never edits the APK, the store listing or the repository: only this install."
        JsonKind.APP ->
            "- A tap goes on a column, a row or a box, never on text.\n" +
                "- Every action a screen uses must have its capability declared in \"capabilities\".\n" +
                "- \"start\" must name a screen. \"nav\" may only name a screen that exists.\n" +
                "- State keys are read in text as {state.key} and written with a state action." +
                "\n- Any node may carry \"when\":\"state.h1=done\" or \"whenNot\":\"...\" and draws only " +
                "when that holds, which is how a tick appears on a finished habit."
    }

    fun schema(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE -> """
            {
              "schemaVersion": 1,
              "kind": "feature",
              "id": "string, required",
              "name": "string, shown in the library",
              "label": "string, the tile's name",
              "icon": "package name whose icon the tile shows, optional",
              "actions": [ ACTION, ... ]
            }
            ACTION is one of:
              Only these verbs exist, and a document that uses any other is refused at paste:
              ${JsonRegistry.buildableIds.joinToString(", ")}
              {"type":"launch","package":"com.example.app"}
              {"type":"open","url":"https://example.com"}
              {"type":"settings","screen":${screenList()}}
              {"type":"theme","id":"themeset id"}
              {"type":"setting","key":${settingList()},"value":"..."}
              {"type":"toast","text":"..."}
              {"type":"notify","title":"...","body":"..."}
              {"type":"vibrate","ms":20-2000}
              {"type":"flashlight","on":"on|off"}
              {"type":"brightness","percent":0-100}
              {"type":"copy","text":"..."}
              {"type":"speak","text":"..."}
              {"type":"share","text":"..."}
              {"type":"alarm","hour":0-23,"minute":0-59,"label":"..."}
              {"type":"contact","key":"who"}
              {"type":"post","url":"https://...","body":"..."}
              {"type":"paste","key":"clipboard"}
              {"type":"clear"}
              {"type":"sms","number":"+...","text":"..."}
              {"type":"record","on":true|false}
              {"type":"listen","key":"heard"}
              {"type":"schedule","label":"...","minutes":1-10080}
              {"type":"media","do":"play|pause|play-pause|next|previous|stop"}
              {"type":"watch","on":true|false}
              {"type":"file","key":"read"}
              {"type":"biometric","key":"unlocked"}
              {"type":"preview","label":"Tap to see the camera","height":80-400}
        """.trimIndent()

        JsonKind.WIDGET -> """
            {
              "schemaVersion": 1,
              "kind": "widget",
              "id": "string, required",
              "name": "string",
              "content": NODE
            }
            NODE is one of:
            ${nodeBlock()}
            BINDINGS (the only values that may be shown):
              ${Bindings.ALL.joinToString(", ")}
        """.trimIndent()

        JsonKind.THEME -> """
            {
              "schemaVersion": 1,
              "kind": "theme",
              "id": "string, required",
              "name": "string",
              "icon": {"shape":"squircle|rounded|circle|square","roundness":1-12,
                       "cornerRadiusDp":0-48,"legacyInsetDp":0-16,"tint":true},
              "palette": {"mode":"static|dynamic","background":"#RRGGBB","surface":"#RRGGBB",
                          "onSurface":"#RRGGBB","primary":"#RRGGBB","onPrimary":"#RRGGBB",
                          "light":{ the same five fields, optional }},
              "type": {"roundness":0-100,"labelStyle":"normal|mono|upper|wide","family":"allo|pixel"},
              "grid": {"columns":0-6,"iconSizeDp":40-72,"labelLines":1-2,"tileCornerRadiusDp":0-48,
                       "spacingDp":0-16,"rowSpacingDp":0-24,"dots":true},
              "clock": {"style":"large|compact|mono|panel","showDate":true},
              "widgets": {"cornerRadiusDp":0-32,"showStackDots":true},
              "wallpaper": {"blur":true,"solid":true,"scrim":0.0-0.9}
            }
        """.trimIndent()

        JsonKind.MOD -> """
            {
              "schemaVersion": 1,
              "kind": "mod",
              "id": "string, required",
              "name": "string",
              "ops": [
                {"op":"hide","package":"com.example.app"},
                {"op":"rename","package":"com.example.app","label":"new name"},
                {"op":"setting","key":${settingList()},"value":"..."}
              ]
            }
        """.trimIndent()

        JsonKind.APP -> """
            {
              "schemaVersion": 1,
              "kind": "app",
              "id": "string, required",
              "name": "string, the app's name",
              "iconApp": "package name whose icon it uses, optional",
              "theme": {"background":"#RRGGBB","surface":"#RRGGBB","surfaceHigh":"#RRGGBB",
                        "onSurface":"#RRGGBB","muted":"#RRGGBB","accent":"#RRGGBB",
                        "onAccent":"#RRGGBB","corner":0-40},
               (the app's own colours: a card drawn with background "card" takes "surface",
                text colour "accent" takes "accent", and anything left out keeps the launcher's)
              "capabilities": [${Capability.ALL_IDS.joinToString(", ") { "\"" + it + "\"" }}],
              (values a screen can show: {clock.time} {clock.date} {clock.day} {apps.count}
               {device.android} {location.lat} {location.lon} {location.accuracy}
               {sensor.steps} {sensor.accel} {sensor.light} {calendar.next}
               {battery.level} {battery.charging}
               {storage.freeGb} {storage.usedPercent} {network.type} {device.model})
              "state": {"key":"starting value"},
              "start": "screen id",
              "screens": [
                {"id":"main","title":"string","content":NODE}
              ]
            }
            NODE is one of:
            ${nodeBlock()}
            (over its own state, where a prefix is what the keys have in common with the dot
             included - keys m.1 to m.4 are counted by {count.m.} - :
             {count.<prefix>} is how many keys start with that prefix,
             {done.<prefix>} how many of them read "done", {percent.<prefix>} their share as a
             number, {sum.<prefix>} the sum of their numbers)
            ACTION is one of the same verbs a widget uses:
              ${JsonRegistry.buildableIds.joinToString(", ")}
            plus these actions, which only an app has:
              {"type":"state","key":"...","value":"..."}
              {"type":"state","key":"...","toggle":["done",""]}
              {"type":"nav","screen":"screen id"}
              {"type":"close"}
            A screen's text may read its own data as {state.key}.
        """.trimIndent()
    }

    fun example(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE -> """
            {"schemaVersion":1,"kind":"feature","id":"wifi","name":"Wi-Fi","label":"Wi-Fi",
             "actions":[{"type":"settings","screen":"wifi"}]}
        """.trimIndent()

        JsonKind.WIDGET -> """
            {"schemaVersion":1,"kind":"widget","id":"phone-status","name":"Phone status",
             "content":{"type":"column","gap":6,"children":[
               {"type":"text","text":"{clock.time}","size":34,"bold":true},
               {"type":"text","text":"{clock.date}","size":12,"color":"muted"},
               {"type":"progress","bind":"battery.level","height":6},
               {"type":"text","text":"{battery.level}% · {battery.charging}","size":11,"color":"muted"}
             ]}}
        """.trimIndent()

        JsonKind.THEME -> """
            {"schemaVersion":1,"kind":"theme","id":"paper","name":"Paper",
             "palette":{"background":"#F4F1EA","surface":"#FFFFFF","onSurface":"#1A1A1A",
                        "primary":"#8A4B00","onPrimary":"#FFFFFF"},
             "type":{"labelStyle":"normal","family":"allo"},
             "grid":{"iconSizeDp":52,"labelLines":2},
             "wallpaper":{"solid":true,"scrim":0.0}}
        """.trimIndent()

        JsonKind.MOD -> """
            {"schemaVersion":1,"kind":"mod","id":"tidy","name":"Tidy",
             "ops":[{"op":"hide","package":"com.example.news"},
                    {"op":"rename","package":"com.example.bank","label":"Bank"},
                    {"op":"setting","key":"wallpaperBlur","value":"false"}]}
        """.trimIndent()

        JsonKind.APP -> """
            {"schemaVersion":1,"kind":"app","id":"power","name":"Power",
             "capabilities":["launcher.settings"],
             "start":"main",
             "screens":[{"id":"main","title":"Power","content":
               {"type":"column","gap":10,"children":[
                 {"type":"text","text":"{battery.level}% · {battery.charging}","size":28,"bold":true},
                 {"type":"progress","bind":"battery.level","height":6},
                 {"type":"column","tap":[{"type":"settings","screen":"battery"}],"children":[
                   {"type":"text","text":"Battery settings","size":16,"color":"primary"}
                 ]}
               ]}}]}
        """.trimIndent()
    }

    /**
     * The node vocabulary, written once and used by both the widget prompt and the app prompt.
     *
     * The app prompt used to say only that its nodes were "the same as a widget's" and never
     * showed them, so a model handed the app prompt had one example's worth of vocabulary and had
     * to guess the rest. One text, named by both, is what keeps them from drifting apart.
     */
    private fun nodeBlock(): String = """
              {"type":"text","text":"...","size":8-96,"bold":true,"mono":true,
               "color":${colorList()},"align":"start|center|end","maxLines":1-4,"weight":0-4}
              {"type":"web","url":"https://...","label":"shown until it loads","maxChars":20-400,
               "size":8-48,"color":${colorList()},"weight":0-4}
              {"type":"web","url":"https://api.example/v1/now","path":"main.temp","label":"--"}
               (path takes one value out of a JSON answer: main.temp, items.0.name)
              {"type":"photo","stateKey":"chosen","label":"Choose a photo","height":60-400,"corner":0-48}
              {"type":"camera","stateKey":"shot","label":"Take a photo","height":60-400,"corner":0-48}
              {"type":"icon","app":"package name","size":12-96}
              {"type":"progress","bind":${numericList()},"max":1-1000,"height":2-32}
              {"type":"header","title":"...","subtitle":"...","actionGlyph":"⇪","tap":[ACTION,...]}
              {"type":"badge","text":"...","tone":${colorList()}}
              {"type":"ring","bind":${numericList()},"size":24-160,"color":${colorList()}}
              {"type":"divider"}
              {"type":"spacer","size":0-64}
              {"type":"row","children":[NODE,...],"gap":0-32,"align":"start|center|end","tap":[ACTION,...]}
              {"type":"column","children":[NODE,...],"gap":0-32,"align":"start|center|end","tap":[ACTION,...]}
              {"type":"box","children":[NODE,...],"padding":0-32,"background":${backgroundList()},
               "corner":0-40,"border":true,"borderColor":${colorList()},"shadow":0-24,
               "tap":[ACTION,...]}
              {"type":"grid","children":[NODE,...],"columns":1-6,"gap":0-24}
    """.trimEnd()

    private fun screenList(): String =
        JsonDocs.SETTINGS_SCREENS.joinToString("|") { "\"" + it + "\"" }

    private fun settingList(): String =
        JsonDocs.SETTING_KEYS.joinToString("|") { "\"" + it + "\"" }

    private fun colorList(): String =
        JsonDocs.TEXT_COLORS.joinToString("|") { "\"" + it + "\"" }

    private fun backgroundList(): String =
        JsonDocs.BACKGROUNDS.joinToString("|") { "\"" + it + "\"" }

    private fun numericList(): String =
        Bindings.NUMERIC.joinToString("|") { "\"" + it + "\"" }

    /** What the paste dialog tells the user before they paste: what a document may do. */
    fun applyNote(kind: JsonKind): String = when (kind) {
        JsonKind.FEATURE -> "This tile runs these actions when tapped:"
        JsonKind.WIDGET -> "This widget draws only values read from this phone:"
        JsonKind.THEME -> "This theme replaces the whole look of the home screen."
        JsonKind.MOD -> "This changes this install only. Turning it off restores everything."
        JsonKind.APP -> "This app runs inside uncomplace and asks for these capabilities:"
    }
}
