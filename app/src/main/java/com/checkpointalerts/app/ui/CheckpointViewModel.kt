package com.checkpointalerts.app.ui

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.checkpointalerts.app.data.AlertScope
import com.checkpointalerts.app.data.Checkpoint
import com.checkpointalerts.app.data.CheckpointRepository
import com.checkpointalerts.app.data.SettingsStore
import com.checkpointalerts.app.data.TnCounties
import com.checkpointalerts.app.work.HourlyReminderWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiState(
    val checkpoints: List<Checkpoint> = emptyList(),
    val isRefreshing: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val refreshError: Boolean = false,
    val lastError: String? = null,
    val scope: AlertScope = AlertScope.WHOLE_STATE,
    val homeCounty: String = "",
    val showAll: Boolean = false,
    val notificationGranted: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val hourlyRemindersEnabled: Boolean = true,
    val batteryExempt: Boolean = false,
    val batteryBackgroundRestricted: Boolean = false,
    val batteryPromptDismissed: Boolean = false
)

class CheckpointViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsStore(application)
    private val repo = CheckpointRepository(application, settings)

    private val _showAll = MutableStateFlow(false)
    private val _notificationGranted = MutableStateFlow(false)
    private val _notificationsEnabled = MutableStateFlow(settings.notificationsEnabled)
    private val _hourlyRemindersEnabled = MutableStateFlow(settings.hourlyRemindersEnabled)
    private val _batteryExempt = MutableStateFlow(false)
    private val _batteryBackgroundRestricted = MutableStateFlow(false)
    private val _batteryPromptDismissed = MutableStateFlow(settings.batteryPromptDismissed)
    private val _scope = MutableStateFlow(settings.scope)
    private val _homeCounty = MutableStateFlow(settings.homeCounty)

    // combine() only has overloads up to 5 flows in this coroutines version,
    // so the 6th flow joins through the 2-flow extension below.
    val uiState: StateFlow<UiState> = combine(
        repo.state, _showAll, _notificationGranted, _scope, _homeCounty
    ) { repoState, showAll, granted, scope, homeCounty ->
        val visible = if (showAll) {
            repoState.checkpoints
        } else {
            repoState.checkpoints.filter { inScope(it, scope, homeCounty) }
        }
        UiState(
            checkpoints = visible,
            isRefreshing = repoState.isRefreshing,
            lastUpdatedMillis = repoState.lastUpdatedMillis,
            refreshError = repoState.refreshError,
            lastError = repoState.lastError,
            scope = scope,
            homeCounty = homeCounty,
            showAll = showAll,
            notificationGranted = granted
        )
    }.combine(_notificationsEnabled) { state, enabled ->
        state.copy(notificationsEnabled = enabled)
    }.combine(_hourlyRemindersEnabled) { state, hourly ->
        state.copy(hourlyRemindersEnabled = hourly)
    }.combine(_batteryExempt) { state, exempt ->
        state.copy(batteryExempt = exempt)
    }.combine(_batteryBackgroundRestricted) { state, restricted ->
        state.copy(batteryBackgroundRestricted = restricted)
    }.combine(_batteryPromptDismissed) { state, dismissed ->
        state.copy(batteryPromptDismissed = dismissed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        repo.loadCache()
        refreshBatteryStatus()
        viewModelScope.launch { repo.refresh() }
    }

    /**
     * Reads both battery settings that can silently stop the daily check
     * and the warnings: whether the system is ignoring battery
     * optimization for this app (Doze exemption) and whether the app is
     * background-restricted ("Allow background usage" off on the app's
     * page). No permission is needed for either query. Called at startup
     * and whenever the app comes back to the foreground (e.g. after the
     * user changed one of them in the system settings).
     *
     * A past dismissal must not hide an active restriction: if either
     * setting is holding the app back, the Home card comes back on every
     * launch/resume until the setting is fixed.
     */
    fun refreshBatteryStatus() {
        val app = getApplication<Application>()
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        _batteryExempt.value = pm.isIgnoringBatteryOptimizations(app.packageName)
        // ActivityManager.isBackgroundRestricted exists from API 28; below
        // that there is no background-restriction toggle to read.
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        _batteryBackgroundRestricted.value =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && am.isBackgroundRestricted
        if (_batteryBackgroundRestricted.value || !_batteryExempt.value) {
            if (settings.batteryPromptDismissed) {
                settings.batteryPromptDismissed = false
            }
            _batteryPromptDismissed.value = false
        }
    }

    /** The user dismissed the one-time Home prompt about battery saving. */
    fun dismissBatteryPrompt() {
        settings.batteryPromptDismissed = true
        _batteryPromptDismissed.value = true
    }

    fun refresh() {
        viewModelScope.launch { repo.refresh() }
    }

    fun setScope(scope: AlertScope) {
        settings.scope = scope
        _scope.value = scope
    }

    fun setHomeCounty(county: String) {
        settings.homeCounty = county
        _homeCounty.value = county
    }

    fun setShowAll(showAll: Boolean) {
        _showAll.value = showAll
    }

    fun setNotificationGranted(granted: Boolean) {
        _notificationGranted.value = granted
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        settings.notificationsEnabled = enabled
        _notificationsEnabled.value = enabled
    }

    fun setHourlyRemindersEnabled(enabled: Boolean) {
        settings.hourlyRemindersEnabled = enabled
        _hourlyRemindersEnabled.value = enabled
        // Schedule the hourly worker when on, cancel it when off.
        val app = getApplication<Application>()
        if (enabled) HourlyReminderWorker.enqueuePeriodic(app)
        else HourlyReminderWorker.cancel(app)
    }

    private fun inScope(checkpoint: Checkpoint, scope: AlertScope, homeCounty: String): Boolean {
        if (scope != AlertScope.NEARBY) return true
        if (homeCounty.isBlank()) return true
        return TnCounties.scopeCounties(homeCounty).contains(checkpoint.county)
    }
}
