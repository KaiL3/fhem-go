package io.github.kail3.fhemgo.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.crash.CrashLog
import io.github.kail3.fhemgo.core.data.crash.CrashReport
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Options of the settings screen and the local crash reports. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: AppSettings,
    private val crashLog: CrashLog,
) : ViewModel() {

    private val reports = MutableStateFlow<List<CrashReport>>(emptyList())

    init {
        viewModelScope.launch { reports.value = crashLog.reports() }
    }

    val showHiddenDevices: StateFlow<Boolean> = settings.showHiddenDevices

    val appStyleControls: StateFlow<Boolean> = settings.appStyleControls

    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor

    val chartAxisPanels: StateFlow<Boolean> = settings.chartAxisPanels

    val connectionMode: StateFlow<ConnectionMode> = settings.connectionMode

    /** The crash reports kept on this device, newest first. */
    val crashReports: StateFlow<List<CrashReport>> = reports.asStateFlow()

    fun setShowHiddenDevices(show: Boolean) = settings.setShowHiddenDevices(show)

    fun setAppStyleControls(enabled: Boolean) = settings.setAppStyleControls(enabled)

    fun setDynamicColor(enabled: Boolean) = settings.setDynamicColor(enabled)

    fun setChartAxisPanels(enabled: Boolean) = settings.setChartAxisPanels(enabled)

    fun setConnectionMode(mode: ConnectionMode) = settings.setConnectionMode(mode)

    fun deleteCrashReports() {
        reports.value = emptyList()
        viewModelScope.launch { crashLog.clear() }
    }
}
