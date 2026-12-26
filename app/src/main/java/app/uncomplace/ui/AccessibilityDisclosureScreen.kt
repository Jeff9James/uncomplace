package app.uncomplace.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.uncomplace.BuildInfo
import app.uncomplace.ui.components.TextureLayer
import app.uncomplace.ui.panel.InstrumentStatusLine
import app.uncomplace.ui.panel.PanelBlock
import app.uncomplace.ui.panel.PanelLabelStrong
import app.uncomplace.ui.theme.LocalThemeset

/**
 * The accessibility disclosure, shown as a screen in normal use of the launcher rather than buried
 * in settings.
 *
 * Play requires this: an app that asks for the accessibility API outside the categories Google
 * treats as accessibility tools must say, in its own interface, why it wants the API, what it
 * reaches through it, and how that data is used, and must get an affirmative answer that can be
 * refused. The launcher is such an app, so this screen is the condition of shipping it at all.
 *
 * Everything below is written to be true of this app's code and nothing more: the service reads no
 * screen content, sends nothing anywhere, and the launcher works with it off.
 */
/**
 * A feature that is about to need the service asks for the disclosure here, so the ask happens on
 * the first tap of that feature as well as on first launch. The root of the app watches [pending]
 * and shows the screen; a feature never enables the service before the question is answered.
 */
object AccessibilityDisclosureRequest {
    private val state = androidx.compose.runtime.mutableStateOf(false)

    val pending: Boolean
        get() = state.value

    fun request() {
        state.value = true
    }

    fun clear() {
        state.value = false
    }
}

@Composable
fun AccessibilityDisclosureScreen(
    onConsent: () -> Unit,
    onDecline: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val themeset = LocalThemeset.current
    val surface = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onSurface
    // The two answers are the point of this page, and the system's own navigation bar draws over
    // the bottom of the window: on a phone with gesture navigation the refusal sat half under the
    // gesture pill and the status line under it too. The band the system owns is given up here, so
    // both answers are above it whatever the phone does at the bottom of its screen.
    val bars = systemBarsInsets().asPaddingValues()
    Box(modifier = modifier.fillMaxSize().background(surface)) {
        TextureLayer(texture = themeset.texture, color = ink)
        Column(modifier = Modifier.fillMaxSize().padding(bottom = bars.calculateBottomPadding())) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .testTag("disclosure_body")
                    .verticalScroll(rememberScrollState())
                    // The status line is drawn over the bottom of the page, so the last lines of
                    // the disclosure have to be able to scroll clear of it.
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 34.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "ACCESSIBILITY //",
                    style = MaterialTheme.typography.displaySmall,
                    color = ink,
                    modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp),
                )
                Text(
                    text = "uncomplace is a home screen. Some of what it offers needs Android's " +
                        "accessibility service, and Google requires that this app ask you " +
                        "plainly before it is switched on. This page is that ask. Nothing is on " +
                        "until you turn it on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )

                Band("WHY IT IS NEEDED") {
                    Text(
                        // Short sentences, in the order a person would ask: what it is for, why
                        // it takes this permission, what needs it, what does not. The first
                        // version of this paragraph was one 65 word sentence with a three item
                        // list inside it, which read at grade 11: above the reading level the
                        // declaration is judged against.
                        "Android lets an accessibility service press Back, Home and Recents " +
                            "inside another app. It is the only way to draw a handle over " +
                            "another app. It is the only way to dim the notification shade. " +
                            "That is why uncomplace is in the accessibility list at all. Flow, " +
                            "the edge handle, the lock screen tab, one handed mode and the " +
                            "screen filter need it. The home screen itself does not.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                }

                Band("WHAT IT CAN SEE") {
                    Text(
                        "Which app came to the front. That text was selected in another app, " +
                            "which is the moment a copy probably happened. The size and position " +
                            "of windows, which is how the edge handle knows where the keyboard " +
                            "ends. It does not read what is on the screen: reading window " +
                            "content is switched off in the service's own configuration.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                }

                Band("THE CLIPBOARD") {
                    Text(
                        "After a copy, the clipboard is read once and the text is kept in a " +
                            "local history so you can paste it again later. That history stays " +
                            "on this phone: it is not uploaded, shared or sent anywhere, and " +
                            "there is no network call in this app. It is off by default. When it " +
                            "is off nothing is read and nothing is stored; you can turn it on " +
                            "and off, and clear it, on the Flow page in Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                }

                Band("WHAT IT DOES") {
                    Text(
                        "It presses Back, Home and Recents. It opens the shade, locks the " +
                            "screen, takes a screenshot and scrolls, when you ask for one of " +
                            "those. It draws over other apps: the edge handle, the lock screen " +
                            "tab, the one handed handle and the screen filter's shade layer. It " +
                            "runs the actions you set up yourself. Those are fixed steps you " +
                            "write: the service does not plan, decide or act on its own.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                }

                Band("WHERE IT GOES") {
                    Text(
                        "Nowhere. Nothing this service sees leaves the phone. There is no " +
                            "account, no analytics and no network call in this app, and the " +
                            "privacy policy says the same thing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                }

                Band("YOUR CHOICE") {
                    Text(
                        "If you would rather not, say not now. uncomplace still works as a home " +
                            "screen: the grid, the search, the settings and the themes are all " +
                            "there. What you lose is Flow, the lock tab, one handed mode over " +
                            "other apps and the shade dim, because those are the parts that " +
                            "cannot work without the service. You can come back to this page " +
                            // The row is called Action Center in this app. It said Flow, which is
                            // the name of the feature and not the name of the row a person has to
                            // tap, so the page promised a path that is not on the settings page.
                            "from Settings, Action Center whenever you want.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
            // The two answers are pinned under the text rather than sitting at the end of it: a
            // disclosure whose consent button is below the fold is a disclosure a reviewer has to
            // hunt for, and the footer can never cover either button.
            Button(
                onClick = onConsent,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .testTag("disclosure_consent"),
            ) {
                Text(
                    text = "I AGREE - TURN FLOW ON",
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
            TextButton(
                onClick = onDecline,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .testTag("disclosure_decline"),
            ) {
                Text(
                    text = "NOT NOW",
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
            if (onBack != null) {
                TextButton(
                    onClick = onBack,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("BACK", style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InstrumentStatusLine(
                    left = "ACCESSIBILITY",
                    right = "UNCOMPLACE " + BuildInfo.VERSION_LABEL,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
    }
}

/** One framed band on the disclosure: a label and what it says. */
@Composable
private fun Band(label: String, content: @Composable () -> Unit) {
    PanelBlock(modifier = Modifier.padding(horizontal = 4.dp)) {
        Column {
            PanelLabelStrong(label)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}
