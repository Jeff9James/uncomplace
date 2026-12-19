package app.uncomplace.ui

import android.app.Application
import android.app.role.RoleManager
import android.content.pm.LauncherApps
import android.os.Build
import android.os.UserHandle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.uncomplace.data.LauncherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = LauncherRepository(application)
    private val launcherApps: LauncherApps? = application.getSystemService(LauncherApps::class.java)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()

        override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()

        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()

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

    init {
        launcherApps?.registerCallback(packageCallback)
        reload()
        refreshDefaultLauncher()
    }

    fun reload() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { repository.loadApps() }
            _uiState.update { it.copy(apps = apps, isLoading = false) }
        }
    }

    fun refreshDefaultLauncher() {
        val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getApplication<Application>().getSystemService(RoleManager::class.java)
        } else {
            null
        }
        val isDefault = roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true
        _uiState.update { it.copy(isDefaultLauncher = isDefault) }
    }

    override fun onCleared() {
        launcherApps?.unregisterCallback(packageCallback)
        super.onCleared()
    }
}
