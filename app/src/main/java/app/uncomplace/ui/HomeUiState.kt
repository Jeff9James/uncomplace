package app.uncomplace.ui

import app.uncomplace.data.InstalledApp

data class HomeUiState(
    val apps: List<InstalledApp> = emptyList(),
    val isLoading: Boolean = true,
    val isDefaultLauncher: Boolean = false,
)
