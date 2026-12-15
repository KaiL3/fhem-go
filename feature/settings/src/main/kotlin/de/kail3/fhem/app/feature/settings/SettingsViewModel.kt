package de.kail3.fhem.app.feature.settings

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.app.core.data.settings.AppSettings
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Display options of the settings screen. */
@HiltViewModel
class SettingsViewModel @Inject constructor(private val settings: AppSettings) : ViewModel() {

    val showHiddenDevices: StateFlow<Boolean> = settings.showHiddenDevices

    val dynamicColor: StateFlow<Boolean> = settings.dynamicColor

    val chartAxisPanels: StateFlow<Boolean> = settings.chartAxisPanels

    fun setShowHiddenDevices(show: Boolean) = settings.setShowHiddenDevices(show)

    fun setDynamicColor(enabled: Boolean) = settings.setDynamicColor(enabled)

    fun setChartAxisPanels(enabled: Boolean) = settings.setChartAxisPanels(enabled)
}
