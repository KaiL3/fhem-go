package io.github.kail3.fhemgo.core.data.settings

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** How the app keeps the devices up to date while it is visible (docs/03-architecture.md, 3.6). */
enum class ConnectionMode {
    /** Event stream: changes appear at once. The default. */
    Live,

    /** Live on networks without a data limit (Wi-Fi), manual on metered ones (mobile data). */
    LiveOnUnmetered,

    /** Loaded when the app opens, when the network changes and when the user asks for it. */
    Manual,
}

/** Options of the app, the same for every instance (docs/05-ui-ux.md, 5.3.8). */
interface AppSettings {

    /** Show the devices of FHEM's room `hidden`, which are left out by default. */
    val showHiddenDevices: StateFlow<Boolean>

    /**
     * App-style controls (docs/05-ui-ux.md, 5.6): where FHEM sets no look of
     * its own, `on` and `off` as a switch and shutter keys with icons, in the
     * title line. Off, the default: FHEMWEB's buttons.
     */
    val appStyleControls: StateFlow<Boolean>

    /** System colours (Dynamic Color: from the wallpaper or the chosen colour scheme) instead of the app's own scheme. */
    val dynamicColor: StateFlow<Boolean>

    /**
     * Draw each y axis of a plot in a panel of its own instead of one chart
     * with the second axis on the right (docs/06-charts.md, 6.5).
     */
    val chartAxisPanels: StateFlow<Boolean>

    val connectionMode: StateFlow<ConnectionMode>

    fun setShowHiddenDevices(show: Boolean)

    fun setAppStyleControls(enabled: Boolean)

    fun setDynamicColor(enabled: Boolean)

    fun setChartAxisPanels(enabled: Boolean)

    fun setConnectionMode(mode: ConnectionMode)
}

/** Kept in plain preferences: nothing secret, and part of the backup. */
@Singleton
class PreferencesAppSettings @Inject constructor(
    @ApplicationContext context: Context,
) : AppSettings {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val hidden = MutableStateFlow(preferences.getBoolean(KEY_SHOW_HIDDEN, false))
    private val appStyle = MutableStateFlow(preferences.getBoolean(KEY_APP_STYLE_CONTROLS, false))
    private val dynamic = MutableStateFlow(preferences.getBoolean(KEY_DYNAMIC_COLOR, true))
    private val axisPanels = MutableStateFlow(preferences.getBoolean(KEY_CHART_AXIS_PANELS, false))
    private val mode = MutableStateFlow(
        ConnectionMode.entries.firstOrNull { it.key == preferences.getString(KEY_CONNECTION_MODE, null) } ?: ConnectionMode.Live,
    )

    override val showHiddenDevices: StateFlow<Boolean> = hidden.asStateFlow()
    override val appStyleControls: StateFlow<Boolean> = appStyle.asStateFlow()
    override val dynamicColor: StateFlow<Boolean> = dynamic.asStateFlow()
    override val chartAxisPanels: StateFlow<Boolean> = axisPanels.asStateFlow()
    override val connectionMode: StateFlow<ConnectionMode> = mode.asStateFlow()

    override fun setShowHiddenDevices(show: Boolean) {
        hidden.value = show
        preferences.edit { putBoolean(KEY_SHOW_HIDDEN, show) }
    }

    override fun setAppStyleControls(enabled: Boolean) {
        appStyle.value = enabled
        preferences.edit { putBoolean(KEY_APP_STYLE_CONTROLS, enabled) }
    }

    override fun setDynamicColor(enabled: Boolean) {
        dynamic.value = enabled
        preferences.edit { putBoolean(KEY_DYNAMIC_COLOR, enabled) }
    }

    override fun setChartAxisPanels(enabled: Boolean) {
        axisPanels.value = enabled
        preferences.edit { putBoolean(KEY_CHART_AXIS_PANELS, enabled) }
    }

    override fun setConnectionMode(mode: ConnectionMode) {
        this.mode.value = mode
        preferences.edit { putString(KEY_CONNECTION_MODE, mode.key) }
    }

    companion object {
        /** Also referenced by the backup rules in the app module. */
        const val FILE_NAME = "settings"
        private const val KEY_SHOW_HIDDEN = "show_hidden_devices"
        private const val KEY_APP_STYLE_CONTROLS = "app_style_controls"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_CHART_AXIS_PANELS = "chart_axis_panels"
        private const val KEY_CONNECTION_MODE = "connection_mode"

        /** Stored as a fixed word, so that renaming the enum does not lose the choice. */
        private val ConnectionMode.key: String
            get() = when (this) {
                ConnectionMode.Live -> "live"
                ConnectionMode.LiveOnUnmetered -> "live_unmetered"
                ConnectionMode.Manual -> "manual"
            }
    }
}
