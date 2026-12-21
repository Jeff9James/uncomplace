package app.uncomplace.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier

/**
 * The one transient message line in the app.
 *
 * The platform Toast was the last control the theme could not reach: it is a system window, drawn
 * by the OS, in the OS's own type and shape. A theme that covers 22 of 23 controls is the same
 * failure as one that covers the home screen, so the message goes through the theme's toast rule
 * instead.
 *
 * A runner that has no composition - a JSON action, a pie command - calls [show]; the host at the
 * root of the app draws it.
 */
object Messages {
    private val state = mutableStateOf<String?>(null)

    val text: String?
        get() = state.value

    fun show(message: String) {
        state.value = message
    }

    fun clear() {
        state.value = null
    }
}

/**
 * Draws whatever [Messages] is holding, in the theme's own toast.
 *
 * It sits once, at the root, so every caller anywhere in the app gets the same line in the same
 * material.
 */
@Composable
fun ControlMessageHost(modifier: Modifier = Modifier) {
    ControlSnackbar(
        message = Messages.text,
        onDismiss = { Messages.clear() },
        modifier = modifier,
    )
}
