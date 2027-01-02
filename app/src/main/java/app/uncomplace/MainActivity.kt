package app.uncomplace

import android.app.ActivityOptions
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.uncomplace.data.InstalledApp
import app.uncomplace.perf.FrameStats
import app.uncomplace.perf.StartupTiming
import app.uncomplace.crash.CrashLog
import app.uncomplace.capsule.CapsuleRuntime
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.crash.CrashReportScreen
import app.uncomplace.ui.HomeViewModel
import app.uncomplace.ui.theme.UncomplaceTheme

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()
    private val frameStats = FrameStats()

    private val widgetBindResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            viewModel.completeWidgetBind(result.resultCode, result.data)
        }

    private val requestHomeRole =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            viewModel.refreshDefaultLauncher()
        }

    /**
     * The torch needs the camera permission, and nothing in this app ever asked for it, so the
     * flashlight gesture shipped and did nothing. It is asked for once, from here, and only when
     * a feature that uses it is on; a refused grant leaves the control saying so rather than
     * silently doing nothing.
     */
    private val requestCamera =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /**
     * The intent this activity is serving, as state.
     *
     * `intent` is the intent the activity was created with. When the activity is already in a
     * task, a second `am start` with extras is delivered to the running instance instead, and
     * nothing in the composition ever sees it: that is why a page named on the command line
     * opened on a cold start and not on a warm one. Keeping the intent in state and replacing it
     * on every delivery makes the command behave the same way both times.
     */
    private val launchIntent = androidx.compose.runtime.mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchIntent.value = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        StartupTiming.markProcessStart()
        super.onCreate(savedInstanceState)
        launchIntent.value = intent
        enableEdgeToEdge()

        // A theme named by the caller, so a render lands on it instead of tapping through the
        // picker: "am start ... --es theme_id liquid-glass". The Liquid Glass row sits below the
        // fold on a small panel, and the walk that scrolls to it is the step that has stalled the
        // glass render job four times: it never came fully on screen, and the job then sat until
        // its cap. Naming the theme is the same decision the picker makes, without the walk.
        intent?.getStringExtra("theme_id")?.takeIf { it.isNotBlank() }?.let { id ->
            runCatching {
                app.uncomplace.data.ThemesetStore(this).select(id)
            }.onSuccess {
                android.util.Log.i("uncomplace", "theme id=$id (named by the caller)")
            }.onFailure {
                android.util.Log.w("uncomplace", "the caller's theme would not apply: $id", it)
            }
        }

        // The platform's own list of widget providers, on request, in the log.
        //
        // This is the list every launcher builds its long-press Widgets entry from, so it is the
        // honest answer to "does this app offer widgets" without photographing somebody's menu:
        // "am start ... --ez dump_widgets true".
        // Logged on every start, not only on request: the smoke read an empty list when it asked
        // for it, because a request-only line can be missed by a log that is cleared between the
        // launch and the read. A line that is always there cannot be missed.
        runCatching {
                val manager = android.appwidget.AppWidgetManager.getInstance(this)
                val providers = manager.installedProviders
                providers.forEach { info ->
                    android.util.Log.i(
                        "uncomplace",
                        "widget provider " + info.provider.flattenToString(),
                    )
                }
                android.util.Log.i("uncomplace", "widget providers count=" + providers.size)
        }.onFailure {
            android.util.Log.w("uncomplace", "the widget list would not read", it)
        }


        // A home screen has nowhere to go back to, so back does nothing here.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )

        // enableEdgeToEdge() above turns off the decor's fit-to-system-windows, and this states
        // the same thing where a reader will look for it. The insets themselves are never
        // captured here: every screen reads the live WindowInsets objects in composition, so a
        // late or changed inset reaches the layout on the next frame instead of being frozen at
        // whatever onCreate happened to see.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // A crash on the last launch is shown before anything else, and the launcher is not
        // built at all until it is cleared: the view model is never touched while the report is
        // up, so a crash in the launch path cannot hide behind it.
        setContent {
            UncomplaceTheme {
                var crashReport by remember { mutableStateOf(CrashLog.read(this)) }
                val report = crashReport
                if (report != null) {
                    CrashReportScreen(
                        report = report,
                        onContinue = {
                            CrashLog.clear(this)
                            crashReport = null
                        },
                    )
                    return@UncomplaceTheme
                }
                // The camera is asked for at the first use of the torch or the mirror, and never
                // before. Asking when the capsule came on meant a permission dialog on first
                // launch, which reads as the app wanting the camera for no reason: he asked
                // exactly that. The capsule calls this hook when a feature needs the camera, and
                // the sentence is said before the dialog so the dialog has a reason attached.
                LaunchedEffect(Unit) {
                    CapsuleRuntime.requestCamera = {
                        val granted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            android.Manifest.permission.CAMERA,
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            Toast.makeText(
                                this@MainActivity,
                                "The torch and the mirror use the camera. That is what this is for.",
                                Toast.LENGTH_LONG,
                            ).show()
                            requestCamera.launch(android.Manifest.permission.CAMERA)
                        }
                    }
                }
                DisposableEffect(Unit) {
                    onDispose { CapsuleRuntime.requestCamera = null }
                }
                // The accessibility disclosure is a screen in normal use, not a note in settings:
                // it is the first thing a fresh install shows, and it comes back from the Flow
                // page whenever the person wants to read it again.
                // A feature asking for the disclosure on its first tap opens the same screen.
                val disclosureRequested = app.uncomplace.ui.AccessibilityDisclosureRequest.pending
                var showDisclosure by remember {
                    mutableStateOf(
                        viewModel.settings.accessibilityConsent ==
                            app.uncomplace.data.SettingsStore.CONSENT_UNASKED,
                    )
                }
                val accessibilityOn = remember(showDisclosure) {
                    app.uncomplace.permissions.Access.ACCESSIBILITY.isGranted(this@MainActivity)
                }
                androidx.compose.runtime.LaunchedEffect(disclosureRequested) {
                    if (disclosureRequested) {
                        app.uncomplace.ui.AccessibilityDisclosureRequest.clear()
                        showDisclosure = true
                    }
                }
                if (showDisclosure) {
                    app.uncomplace.ui.AccessibilityDisclosureScreen(
                        onConsent = {
                            viewModel.settings.updateAccessibilityConsent(
                                app.uncomplace.data.SettingsStore.CONSENT_ACCEPTED,
                            )
                            showDisclosure = false
                            runCatching {
                                startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS,
                                    ),
                                )
                            }
                        },
                        onDecline = {
                            viewModel.settings.updateAccessibilityConsent(
                                app.uncomplace.data.SettingsStore.CONSENT_DECLINED,
                            )
                            showDisclosure = false
                            // A refusal has to leave the service off. This app cannot switch it
                            // off itself, so when it is already on the person is taken to the
                            // one screen that can, with the reason said out loud.
                            if (accessibilityOn) {
                                app.uncomplace.ui.components.Messages.show(
                                    "Turn uncomplace off in that list. Flow, the lock tab and " +
                                        "one handed mode over other apps stay off until you do.",
                                )
                                runCatching {
                                    startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                    return@UncomplaceTheme
                }
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxSize()
                        // A debug build exposes the app's test tags as resource ids, which is what
                        // lets the accessibility-declaration recording find a control by name. It
                        // is behind BuildConfig.DEBUG on purpose: a shipped build does not change
                        // what it presents to accessibility tooling for the sake of a recording.
                        .then(
                            if (BuildConfig.DEBUG) {
                                androidx.compose.ui.Modifier.semantics {
                                    testTagsAsResourceId = true
                                }
                            } else {
                                androidx.compose.ui.Modifier
                            },
                        ),
                ) {
                    HomeScreen(
                        state = state,
                        settings = viewModel.settings,
                        widgets = viewModel.widgets,
                        json = viewModel.json,
                        pie = viewModel.pie,
                        frameStats = frameStats,
                        // A page named by the caller, so the smoke lands on it rather than
                        // walking to it: "am start ... --es settings_page JSON".
                        startSettingsPage = launchIntent.value?.getStringExtra("settings_page"),
                        startFilterPage = launchIntent.value?.getStringExtra("filter_page"),
                        startJsonApp = launchIntent.value?.getStringExtra("json_app"),
                        flushContentPadding = launchIntent.value?.getBooleanExtra("flush_content", false) ?: false,
                        // Base64, because a document has quotes, braces and newlines that a shell
                        // and a text injector between them cannot be trusted to carry.
                        // A path first: it survives every shell in the chain, where a base64
                        // argument can be mangled by one of them without anyone seeing it.
                        startJsonDocument = launchIntent.value?.getStringExtra("json_document_file")?.let { path ->
                            runCatching {
                                java.io.File(path).readText()
                            }.onFailure {
                                android.util.Log.w("uncomplace", "the handed-in document file would not read", it)
                            }.getOrNull().also {
                                android.util.Log.i(
                                    "uncomplace",
                                    "handed-in document file length=" + (it?.length ?: -1),
                                )
                            }
                        } ?: launchIntent.value?.getStringExtra("json_document_b64")?.let { b64 ->
                            runCatching {
                                String(android.util.Base64.decode(b64, android.util.Base64.NO_WRAP))
                            }.onFailure {
                                android.util.Log.w("uncomplace", "the handed-in document would not decode", it)
                            }.getOrNull().also {
                                // One line, because whether the extra arrived is the difference
                                // between a page that cannot fill its field and a field that
                                // cannot hold what it was given.
                                android.util.Log.i(
                                    "uncomplace",
                                    "handed-in document length=" + (it?.length ?: -1),
                                )
                            }
                        },
                        onLaunch = ::launchApp,
                        onSetAsDefault = ::requestDefaultLauncher,
                        onOpenAppInfo = ::openAppInfo,
                        onUninstall = ::uninstall,
                        onBindWidget = ::requestWidgetBind,
                        onRescan = viewModel::reload,
                        onOpenAccessibilityDisclosure = { showDisclosure = true },
                    )
                    // The theme's own message line, over every screen: the platform Toast could
                    // not be themed, so nothing uses it any more.
                    app.uncomplace.ui.components.ControlMessageHost(
                        modifier = androidx.compose.ui.Modifier.align(
                            androidx.compose.ui.Alignment.BottomCenter,
                        ),
                    )
                }
            }
        }
        StartupTiming.awaitFirstFrame(window.decorView)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDefaultLauncher()
        frameStats.start(refreshRateHz())
    }

    override fun onPause() {
        frameStats.stop()
        super.onPause()
    }

    private fun refreshRateHz(): Float = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.refreshRate ?: 60f
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.refreshRate
        }
    }.getOrDefault(60f)

    /**
     * Opens the app out of the icon that was tapped: the system scales the app up from the
     * tile's bounds, so the launch reads as the icon growing rather than a new screen landing.
     */
    private fun launchApp(app: InstalledApp, bounds: AndroidRect) {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.componentName
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            sourceBounds = bounds
        }
        val options = scaleUpOptions(bounds)
        try {
            if (options != null) startActivity(intent, options) else startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // The app disappeared between the tap and the launch; there is nothing to open.
        }
    }

    @Suppress("DEPRECATION")
    private fun scaleUpOptions(bounds: AndroidRect): Bundle? =
        runCatching {
            ActivityOptions.makeScaleUpAnimation(
                window.decorView,
                bounds.left,
                bounds.top,
                bounds.width(),
                bounds.height(),
            ).toBundle()
        }.getOrNull()

    private fun openAppInfo(app: InstalledApp) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:${app.packageName}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSettings(intent)
    }

    private fun uninstall(app: InstalledApp) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = "package:${app.packageName}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startSettings(intent)
    }

    /**
     * A third-party launcher cannot bind a widget on its own, so when the direct attempt is
     * refused the system's own allow dialog is the next step, and its answer comes back through
     * [widgetBindResult].
     */
    private fun requestWidgetBind(appWidgetId: Int, provider: AppWidgetProviderInfo) {
        val label = runCatching { provider.loadLabel(packageManager).toString() }
            .getOrDefault(provider.provider.packageName)
        viewModel.rememberPendingWidget(appWidgetId, provider.provider, label)
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
        }
        runCatching { widgetBindResult.launch(intent) }
    }

    private fun requestDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            ) {
                requestHomeRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                return
            }
        }
        startSettings(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private fun startSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No settings surface on this device; nothing else to do from here.
        }
    }
}
