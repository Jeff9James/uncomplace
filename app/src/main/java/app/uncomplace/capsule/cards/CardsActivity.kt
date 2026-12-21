package app.uncomplace.capsule.cards

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.uncomplace.ui.theme.UncomplaceTheme

/**
 * The card creator, as a real activity rather than a window of the capsule's service: it gets the
 * app's theme, the system's back gesture and a lifecycle, none of which a window drawn by a
 * service has.
 *
 * It is not exported and has no launcher entry of its own. The capsule opens it, which is the only
 * place a card is used.
 */
class CardsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = CardRuntime.store(this)
        setContent {
            UncomplaceTheme {
                CardsScreen(
                    store = store,
                    onBack = { finish() },
                )
            }
        }
    }
}
