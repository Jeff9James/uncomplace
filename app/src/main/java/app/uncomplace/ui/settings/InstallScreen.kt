package app.uncomplace.ui.settings

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.uncomplace.R
import app.uncomplace.install.AgentApp
import app.uncomplace.install.AgentApps
import app.uncomplace.install.ApkFacts
import app.uncomplace.install.AppInstaller
import app.uncomplace.install.InstallResultReceiver
import app.uncomplace.ui.components.ControlButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.ui.systemBarsInsets
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Apps from your agent.
 *
 * The user never handles a file: an agent shares a link or fires uncomplace://install, this page
 * shows one card about what that link is, and one button hands it to Android. What is kept
 * afterwards is the part Android cannot do at all: which agent produced each app, when it arrived,
 * and an update that fetches from the same place it came from.
 *
 * The build happens where the agent runs. This page downloads, checks and installs, and says so
 * when it is handed source instead of a built app.
 */
@Composable
fun InstallScreen(
    onBack: () -> Unit,
    startUrl: String? = null,
    startSource: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var canInstall by remember { mutableStateOf(AppInstaller.canInstall(context)) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf(AgentApps.all(context)) }

    // The card: one link, one app, one button. It stays until it is answered either way.
    var cardUrl by remember { mutableStateOf(startUrl) }
    var cardSource by remember { mutableStateOf(startSource) }
    var cardFacts by remember { mutableStateOf<ApkFacts?>(null) }
    var cardApk by remember { mutableStateOf<java.io.File?>(null) }
    var cardSize by remember { mutableStateOf(0L) }
    var cardError by remember { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canInstall = AppInstaller.canInstall(context)
        // A landed install is written into the record by the receiver, so the list is re-read here.
        apps = AgentApps.all(context)
        InstallResultReceiver.lastStatus?.let { status = it }
    }

    // Fetch and read the package before offering it: the card has to be able to say what the thing
    // is, and a card that only knows a URL is not a confirmation of anything.
    fun fetchAndRead(url: String) {
        busy = true
        status = null
        cardError = null
        cardFacts = null
        scope.launch {
            when (val result = AppInstaller.fromUrl(context, url)) {
                is AppInstaller.Result.Refused -> cardError = result.message
                is AppInstaller.Result.Apk -> {
                    val facts = AgentApps.facts(context, result.file)
                    if (facts == null) {
                        cardError = "That file is not an APK Android can read."
                    } else {
                        cardApk = result.file
                        cardFacts = facts
                        cardSize = result.file.length()
                    }
                }
            }
            busy = false
        }
    }

    LaunchedEffect(startUrl) {
        if (startUrl != null && cardFacts == null && cardError == null) fetchAndRead(startUrl)
    }

    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        status = "Reading the file…"
        scope.launch {
            when (val result = AppInstaller.fromZip(context, uri)) {
                is AppInstaller.Result.Refused -> status = result.message
                is AppInstaller.Result.Apk -> {
                    val facts = AgentApps.facts(context, result.file)
                    if (facts == null) {
                        status = "That file is not an APK Android can read."
                    } else {
                        cardApk = result.file
                        cardFacts = facts
                        cardSize = result.file.length()
                        cardUrl = null
                        cardSource = "a file you chose"
                    }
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
                    systemBarsInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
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
            // The card. One link, one app, one button: the source and the signer are on it, and
            // nothing downloads past it.
            val facts = cardFacts
            if (facts != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(facts.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = facts.pkg + "  ·  " + facts.versionName + " (" + facts.versionCode + ")",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.install_card_from) + " " +
                                (cardSource ?: cardUrl ?: "a link"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.install_card_size) + " " +
                                (cardSize / 1024) + " KB",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.install_card_signer) + " " +
                                facts.fingerprint.take(47),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            ControlButton(
                                label = stringResource(R.string.install_card_action),
                                primary = true,
                                fullWidth = false,
                                onClick = {
                                    val apk = cardApk ?: return@ControlButton
                                    val existing = AgentApps.find(context, facts.pkg)
                                    status = if (
                                        existing != null && facts.fingerprint != existing.fingerprint
                                    ) {
                                        context.getString(R.string.install_signer_changed)
                                    } else {
                                        AppInstaller.install(
                                            context,
                                            apk,
                                            AgentApp(
                                                pkg = facts.pkg,
                                                label = facts.label,
                                                source = cardUrl.orEmpty(),
                                                sourceName = cardSource.orEmpty(),
                                                versionCode = facts.versionCode,
                                                versionName = facts.versionName,
                                                fingerprint = facts.fingerprint,
                                                installedAt = System.currentTimeMillis(),
                                            ),
                                        )
                                    }
                                    cardFacts = null
                                    cardApk = null
                                },
                            )
                        }
                    }
                }
            }
            if (cardError != null) {
                item {
                    Text(
                        text = cardError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
            if (busy) {
                item {
                    Text(
                        text = stringResource(R.string.install_working),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            // The list is the product: Android cannot tell you which agent made an app or offer the
            // next build from the same place.
            item {
                app.uncomplace.ui.panel.PanelSectionStrip(
                    label = stringResource(R.string.install_list_section),
                    strong = false,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
            if (apps.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.install_list_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            apps.forEach { app ->
                item(key = app.pkg) {
                    ControlRow(
                        supporting = {
                            Text(
                                text = stringResource(R.string.install_list_from) + " " +
                                    app.sourceName.ifBlank { app.source.ifBlank { "unknown" } } +
                                    "  ·  " + app.versionName + " (" + app.versionCode + ")  ·  " +
                                    DateFormat.getDateInstance(DateFormat.MEDIUM)
                                        .format(Date(app.installedAt)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailing = {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                if (app.source.isNotBlank()) {
                                    ControlButton(
                                        label = stringResource(R.string.install_list_update),
                                        primary = false,
                                        fullWidth = false,
                                        onClick = {
                                            status = "Checking " + app.source + "…"
                                            scope.launch {
                                                when (val result = AppInstaller.fromUrl(context, app.source)) {
                                                    is AppInstaller.Result.Refused -> status = result.message
                                                    is AppInstaller.Result.Apk -> {
                                                        val fresh = AgentApps.facts(context, result.file)
                                                        status = when {
                                                            fresh == null -> "That link no longer holds an APK."
                                                            fresh.versionCode <= app.versionCode ->
                                                                "That is the version already installed."
                                                            fresh.fingerprint != app.fingerprint ->
                                                                context.getString(R.string.install_signer_changed)
                                                            else -> AppInstaller.install(
                                                                context,
                                                                result.file,
                                                                app.copy(
                                                                    versionCode = fresh.versionCode,
                                                                    versionName = fresh.versionName,
                                                                    fingerprint = fresh.fingerprint,
                                                                ),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }
                                ControlButton(
                                    label = stringResource(R.string.install_list_remove),
                                    primary = false,
                                    fullWidth = false,
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_DELETE)
                                            .setData(Uri.parse("package:" + app.pkg))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        runCatching { context.startActivity(intent) }
                                        AgentApps.forget(context, app.pkg)
                                        apps = AgentApps.all(context)
                                    },
                                )
                            }
                        },
                    ) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            // The fallback: a file, when a file is all there is.
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = stringResource(R.string.install_file_detail),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlButton(
                            label = stringResource(R.string.install_file_action),
                            primary = false,
                            fullWidth = false,
                            onClick = {
                                status = null
                                pickFile.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                            },
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.install_file_title),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (status != null) {
                item {
                    Text(
                        text = status.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.install_build_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}
