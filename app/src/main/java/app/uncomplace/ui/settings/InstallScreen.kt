package app.uncomplace.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.uncomplace.R
import app.uncomplace.install.AppInstaller
import app.uncomplace.install.InstallResultReceiver
import app.uncomplace.ui.components.ControlButton
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlTopBar
import kotlinx.coroutines.launch

/**
 * Installing the app an agent built.
 *
 * A launcher that can only show the apps that shipped with the phone is a shelf; this is the door.
 * An agent hands over a built APK, either inside a ZIP or at a URL, and this gets it out and gives
 * it to Android. Every install is confirmed by the person holding the phone, on Android's own
 * sheet, and the result comes back here in words.
 *
 * It does not build. A ZIP of source is refused with a sentence that says so, because the phone is
 * not a build machine and a spinner that never ends is not an answer.
 */
@Composable
fun InstallScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var canInstall by remember { mutableStateOf(AppInstaller.canInstall(context)) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }

    // The grant is given on a system screen, so the answer arrives while this page is behind it.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canInstall = AppInstaller.canInstall(context)
        InstallResultReceiver.lastStatus?.let { status = it }
    }

    val pickZip = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        status = "Reading the archive…"
        scope.launch {
            when (val result = AppInstaller.fromZip(context, uri)) {
                is AppInstaller.Result.Refused -> status = result.message
                is AppInstaller.Result.Apk -> {
                    status = "Found " + (result.fromArchive ?: "an APK") + ". " +
                        AppInstaller.install(context, result.file)
                }
            }
            busy = false
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ControlTopBar(
                title = stringResource(R.string.install_title),
                backLabel = stringResource(R.string.back),
                onBack = onBack,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                app.uncomplace.ui.panel.PanelSectionStrip(
                    label = stringResource(R.string.install_section),
                    strong = true,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
            // The grant, first, because nothing below works without it and the row is where every
            // other permission in this app is offered.
            if (!canInstall) {
                item {
                    ControlRow(
                        supporting = {
                            Text(
                                text = stringResource(R.string.install_permission_detail),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailing = {
                            ControlButton(
                                label = stringResource(R.string.install_permission_action),
                                primary = true,
                                fullWidth = false,
                                onClick = {
                                    runCatching {
                                        context.startActivity(AppInstaller.permissionIntent(context))
                                    }
                                },
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.install_permission_title),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = stringResource(R.string.install_zip_detail),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlButton(
                            label = stringResource(R.string.install_zip_action),
                            primary = false,
                            fullWidth = false,
                            onClick = {
                                status = null
                                pickZip.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                            },
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.install_zip_title),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.install_url_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        ControlButton(
                            label = stringResource(R.string.install_url_action),
                            primary = true,
                            fullWidth = false,
                            onClick = {
                                if (url.isBlank()) return@ControlButton
                                busy = true
                                status = "Fetching…"
                                scope.launch {
                                    when (val result = AppInstaller.fromUrl(context, url)) {
                                        is AppInstaller.Result.Refused -> status = result.message
                                        is AppInstaller.Result.Apk -> {
                                            status = "Downloaded. " +
                                                AppInstaller.install(context, result.file)
                                        }
                                    }
                                    busy = false
                                }
                            },
                        )
                    }
                }
            }
            if (status != null) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = status.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            item {
                Text(
                    text = stringResource(R.string.install_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
