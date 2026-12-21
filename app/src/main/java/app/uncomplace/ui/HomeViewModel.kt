package app.uncomplace.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.IntentFilter
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserHandle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.uncomplace.data.LauncherRepository
import app.uncomplace.data.OneHandedStore
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.data.WallpaperBackdrop
import app.uncomplace.json.JsonStore
import app.uncomplace.perf.AppIconCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LauncherRepository(application)
    val settings = SettingsStore(application)
    val widgets = WidgetStore(application)
    val json = JsonStore(application)
    val pie = OneHandedStore(application)
    private val launcherApps: LauncherApps? = application.getSystemService(LauncherApps::class.java)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()

        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            AppIconCache.clear()
            reload()
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            // The icon may have been replaced with the update, so drop the decoded bitmaps.
            AppIconCache.clear()
            reload()
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) = reload()

        override fun onPackagesUnavailable(
            packageNames: Array<out String>,
            user: UserHandle,
            replacing: Boolean,
        ) = reload()
    }

    /** The drawer's backdrop is a cached capture, so it has to be dropped when it goes stale. */
    private val wallpaperCallback = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_WALLPAPER_CHANGED) {
                WallpaperBackdrop.invalidate()
            }
        }
    }

    init {
        launcherApps?.registerCallback(packageCallback)
        // Target 36 on an Android 14 phone: a receiver of the app's own has to say whether it is
        // exported, or registering it throws and the launcher never draws. Nothing outside this
        // app sends the wallpaper broadcast; the system does.
        ContextCompat.registerReceiver(
            getApplication(),
            wallpaperCallback,
            IntentFilter(Intent.ACTION_WALLPAPER_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        reload()
        refreshDefaultLauncher()
    }

    /**
     * A widget the system has not let us bind yet. The picker hands the id over, the activity
     * shows the system's allow dialog, and the answer comes back here.
     */
    private val pendingWidgets = mutableMapOf<Int, PlacedWidget>()

    fun rememberPendingWidget(appWidgetId: Int, provider: ComponentName, label: String) {
        pendingWidgets[appWidgetId] = PlacedWidget(appWidgetId, provider, label)
    }

    fun completeWidgetBind(resultCode: Int, data: Intent?) {
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        val placed = pendingWidgets.remove(id)
            ?: pendingWidgets.entries.firstOrNull()?.let { entry -> pendingWidgets.remove(entry.key) }
        if (resultCode == Activity.RESULT_OK && placed != null) {
            widgets.add(placed)
        }
    }

    fun reload() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { repository.loadApps() }
            _uiState.update { it.copy(apps = apps, isLoading = false) }
        }
    }

    fun refreshDefaultLauncher() {
        val app = getApplication<Application>()
        val isDefault = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            app.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
        } else {
            // Before Android 10 there is no home role to query: ask the package manager
            // which activity currently answers the home intent instead.
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = app.packageManager
                .resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName == app.packageName
        }
        _uiState.update { it.copy(isDefaultLauncher = isDefault) }
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().unregisterReceiver(wallpaperCallback) }
        launcherApps?.unregisterCallback(packageCallback)
        super.onCleared()
    }
}
