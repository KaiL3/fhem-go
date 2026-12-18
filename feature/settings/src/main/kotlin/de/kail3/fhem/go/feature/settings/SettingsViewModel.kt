package de.kail3.fhem.go.feature.settings

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.go.core.data.settings.AppSettings
import de.kail3.fhem.go.core.data.settings.ConnectionMode
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Options of the settings screen. */
@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {

    val showHiddenDevices: StateFlow<Boolean> = settings.showHiddenDevices

    val appStyleControls: StateFlow<Boolean> = settings.appStyleControls

    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor

    val chartAxisPanels: StateFlow<Boolean> = settings.chartAxisPanels

    val connectionMode: StateFlow<ConnectionMode> = settings.connectionMode

    fun setShowHiddenDevices(show: Boolean) = settings.setShowHiddenDevices(show)

    fun setAppStyleControls(enabled: Boolean) = settings.setAppStyleControls(enabled)

    fun setDynamicColor(enabled: Boolean) = settings.setDynamicColor(enabled)

    fun setChartAxisPanels(enabled: Boolean) = settings.setChartAxisPanels(enabled)

    fun setConnectionMode(mode: ConnectionMode) = settings.setConnectionMode(mode)
}
