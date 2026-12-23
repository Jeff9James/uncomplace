package app.uncomplace.lock

import android.app.Activity
import android.app.KeyguardManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.data.WidgetStore
import app.uncomplace.data.WidgetSurface
import app.uncomplace.ui.theme.UncomplaceTheme

/** The host id for widgets placed on the lock screen; distinct from the home screen's host. */
private const val LOCK_WIDGET_HOST_ID = 0x10CC

/**
 * The panel as a window the system allows over the keyguard.
 *
 * It exists for two reasons. It is the preview the settings page opens, so the panel can be seen
 * and used without locking the phone, and it is the host a full-screen intent can raise when the
 * accessibility route is not wanted. On the lock screen the tab service opens it, because an
 * activity cannot raise itself there.
 *
 * An activity over the keyguard is a different set of constraints from an overlay: it can hold
 * the input focus, so widgets that need a keyboard work, and it is a real window, so it can host
 * an AppWidgetHost the same way the home screen does. What it cannot do is appear by itself: the
 * system blocks background activity starts, which is why the tab service, not this class, is what
 * makes the panel reachable on a locked phone.
 */
class LockPanelActivity : ComponentActivity() {

    private lateinit var host: AppWidgetHost
    private val settings by lazy { LockSettingsStore(this) }
    private val widgets by lazy { WidgetStore(this) }
    private val notes by lazy { NotesStore(this) }
    private val calendar by lazy { LocalCalendarStore(this) }
    private var pendingWidgetId: Int = -1

    private val bindResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
                    ?: pendingWidgetId
                // The (name, Class) overload of getParcelableExtra is API 33, and this launcher
                // runs on Android 8 and up. IntentCompat picks the right one for the phone.
                val provider = result.data?.let { data ->
                    IntentCompat.getParcelableExtra(
                        data,
                        AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,
                        ComponentName::class.java,
                    )
                }
                if (id >= 0 && provider != null) {
                    widgets.add(
                        app.uncomplace.data.PlacedWidget(id, provider, labelOf(provider)),
                        WidgetSurface.LOCK,
                    )
                }
            }
            pendingWidgetId = -1
        }

    /** The phone was unlocked underneath the panel, so the panel is no longer what to show. */
    private val unlockedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        host = AppWidgetHost(this, LOCK_WIDGET_HOST_ID)
        LockNotifications.attach(this, settings.retentionDays)
        // An activity has to say whether a receiver of its own is exported, and nothing outside
        // this app has any business sending it anything. Only the system's own unlock broadcast
        // arrives here.
        ContextCompat.registerReceiver(
            this,
            unlockedReceiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        setContent {
            UncomplaceTheme {
                LockPanel(
                    settings = settings,
                    widgets = widgets,
                    notes = notes,
                    calendar = calendar,
                    host = host,
                    onAddWidget = { },
                    onNeedsSystemBind = ::requestSystemBind,
                    onClose = { finish() },
                    onUnlock = ::unlock,
                    onOpenHistory = {
                        startActivity(Intent(this, LockHistoryActivity::class.java))
                        finish()
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { host.startListening() }
    }

    /**
     * The rows are re-read every time the panel comes to the front. A notification that was
     * withheld because the phone was locked a moment ago is readable once it is not, and the
     * reverse: a panel opened on a locked phone must not keep rows it read while it was unlocked.
     * The listener holds the live notifications, so this is a re-map of what it already has.
     */
    override fun onResume() {
        super.onResume()
        val listener = app.uncomplace.notify.RuleService.instance ?: return
        runCatching {
            LockNotifications.replaceAll(
                listener.activeNotifications.orEmpty().mapNotNull {
                    it.toLockNotification(this)
                },
            )
        }
    }

    override fun onStop() {
        runCatching { host.stopListening() }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlockedReceiver) }
        super.onDestroy()
    }

    private fun requestSystemBind(appWidgetId: Int, provider: AppWidgetProviderInfo) {
        pendingWidgetId = appWidgetId
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
        }
        runCatching { bindResult.launch(intent) }
    }

    /**
     * Asking the system to dismiss the keyguard is the only way an app may unlock a phone: the
     * user's own credential or biometrics are still what opens it.
     */
    private fun unlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard?.isKeyguardLocked == true) {
            keyguard.requestDismissKeyguard(this, null)
        } else {
            finish()
        }
    }

    private fun labelOf(provider: ComponentName): String = runCatching {
        packageManager.getApplicationLabel(
            packageManager.getApplicationInfo(provider.packageName, 0),
        ).toString()
    }.getOrDefault(provider.packageName)
}

/**
 * The notification history, behind the unlock.
 *
 * Sillby's own rule is the right one and this follows it: the panel shows what is live, and the
 * record of what came before is only reachable from inside the unlocked app. This activity is a
 * normal one, so it sits behind the keyguard like every other screen of the app.
 */
class LockHistoryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = LockSettingsStore(this)
        LockNotifications.attach(this, settings.retentionDays)
        setContent {
            UncomplaceTheme { HistoryScreen(settings = settings) }
        }
    }
}

/** One history filter: a button that says what it is set to, and a menu of what it can be. */
@Composable
private fun HistoryFilter(
    label: String,
    value: String?,
    options: List<Pair<String, String>>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        androidx.compose.material3.OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = value ?: label,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Any ${label.lowercase()}") },
                onClick = {
                    onSelect(null)
                    open = false
                },
            )
            options.forEach { (id, name) ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(id)
                        open = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScreen(settings: LockSettingsStore) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    // The three filters the list can be narrowed by, on top of the free text.
    var appFilter by remember { mutableStateOf<String?>(null) }
    var personFilter by remember { mutableStateOf<String?>(null) }
    var dayFilter by remember { mutableStateOf<String?>(null) }
    val apps = remember(LockNotifications.history) { LockNotifications.historyApps() }
    val people = remember(LockNotifications.history) { LockNotifications.historyPeople() }
    val days = remember(LockNotifications.history) { LockNotifications.historyDays() }
    val entries = remember(query, appFilter, personFilter, dayFilter, LockNotifications.history) {
        LockNotifications.filter(
            query = query,
            app = appFilter,
            person = personFilter,
            day = dayFilter,
        )
    }

    Scaffold(
        topBar = {
            ControlTopBar(
                title = "Notification history",
                backLabel = "Back",
                onBack = {},
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search by app, sender, text or date") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // Three dropdowns: the app it came from, who wrote it, and the day it arrived.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HistoryFilter(
                    label = "App",
                    value = appFilter?.let { pkg -> apps.firstOrNull { it.first == pkg }?.second },
                    options = apps.map { (pkg, name) -> pkg to name },
                    onSelect = { appFilter = it },
                    modifier = Modifier.weight(1f),
                )
                HistoryFilter(
                    label = "Person",
                    value = personFilter,
                    options = people.map { it to it },
                    onSelect = { personFilter = it },
                    modifier = Modifier.weight(1f),
                )
                HistoryFilter(
                    label = "Day",
                    value = dayFilter,
                    options = days.map { it to it },
                    onSelect = { dayFilter = it },
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "${entries.size} kept · history is deleted after ${settings.retentionDays} days",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    val text = LockNotifications.exportText()
                    if (text.isNotBlank()) {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(share, "Export history"))
                    }
                }) {
                    Text("Export as text")
                }
                TextButton(onClick = { LockNotifications.forget() }) {
                    Text("Erase all")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(entries, key = { it.key }) { entry ->
                    Column {
                        Text(entry.appLabel, style = MaterialTheme.typography.labelMedium)
                        entry.person?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                        entry.title?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        entry.text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}
