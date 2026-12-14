package de.kail3.fhem.app.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.kail3.fhem.app.R
import de.kail3.fhem.app.core.designsystem.icon.FhemIcons

/**
 * Screens of the app shell. Top-level destinations appear in the navigation
 * bar or rail; the others open from the top app bar.
 *
 * The skeleton switches screens with plain state. Navigation 3 with a real back
 * stack follows together with the first detail screens (docs/03-architecture.md).
 */
enum class AppDestination(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val isTopLevel: Boolean,
) {
    Home(R.string.nav_home, FhemIcons.Home, isTopLevel = true),
    Rooms(R.string.nav_rooms, FhemIcons.Rooms, isTopLevel = true),
    Charts(R.string.nav_charts, FhemIcons.Charts, isTopLevel = true),
    Events(R.string.nav_events, FhemIcons.Events, isTopLevel = true),
    Instances(R.string.nav_instances, FhemIcons.Home, isTopLevel = false),
    Search(R.string.nav_search, FhemIcons.Search, isTopLevel = false),
    Settings(R.string.nav_settings, FhemIcons.Settings, isTopLevel = false),
}
