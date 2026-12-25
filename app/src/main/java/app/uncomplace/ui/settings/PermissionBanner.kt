package app.uncomplace.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.view.View
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.data.Control
import app.uncomplace.permissions.Access
import app.uncomplace.ui.components.ControlSurface
import app.uncomplace.ui.components.ControlText

/**
 * The banner a feature's settings page carries while the permission that feature needs is missing.
 *
 * He asked for this on the pie page in his own words: name the permission the feature cannot work
 * without, and carry the grant action, every time the page opens, until it is granted. One
 * component for every page, driven by the feature's own [Access] and its own sentence, so a page
 * cannot show a feature as working while the system has refused it the thing it needs.
 *
 * It renders nothing at all when the permission is granted.
 */
/**
 * Whether a permission is granted right now, re-read whenever the page can have changed.
 *
 * Reading it once in composition is what left "Appear on top is off" on his screen after he had
 * granted it: the grant happens in the system settings app, so nothing in this composition is
 * invalidated by it. This re-queries on every resume, on window focus gain, and once more a beat
 * after both, because some OEM builds deliver the grant a little late.
 */
@Composable
fun rememberAccessGranted(access: Access): Boolean {
    val context = LocalContext.current
    var granted by remember(access) { mutableStateOf(access.isGranted(context)) }
    var checks by remember(access) { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, access) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = access.isGranted(context)
                checks++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val view = LocalView.current
    DisposableEffect(view, access) {
        val listener = View.OnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                granted = access.isGranted(context)
                checks++
            }
        }
        view.onFocusChangeListener = listener
        onDispose { view.onFocusChangeListener = null }
    }

    // The grant can land a moment after the app is back in front.
    LaunchedEffect(checks, access) {
        delay(GRANT_SETTLE_MS)
        granted = access.isGranted(context)
    }

    return granted
}

@Composable
fun PermissionBanner(
    access: Access,
    feature: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (rememberAccessGranted(access)) return

    // The banner is a control, not a Material Surface: under the glass theme it is a piece of the
    // material, under the terminal theme a boxed line, under the pixel theme a printed block.
    ControlSurface(
        control = Control.BANNER,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ControlText(
                    control = Control.BANNER,
                    text = stringResource(access.titleRes()),
                )
                ControlText(
                    control = Control.BANNER,
                    text = stringResource(R.string.permission_banner_body, feature),
                )
            }
            Button(shape = MaterialTheme.shapes.small, onClick = { runCatching { context.startActivity(access.grantIntent(context)) } }) {
                Text(stringResource(R.string.permission_banner_action))
            }
        }
    }
}

private fun Access.titleRes(): Int = when (this) {
    Access.OVERLAY -> R.string.permission_overlay_title
    Access.NOTIFICATIONS -> R.string.permission_notifications_title
    Access.ACCESSIBILITY -> R.string.permission_accessibility_title
    Access.MODIFY_SETTINGS -> R.string.permission_write_settings_title
    Access.USAGE -> R.string.permission_usage_title
}

/** How long after a resume the grant is expected to have landed. */
private const val GRANT_SETTLE_MS = 700L
