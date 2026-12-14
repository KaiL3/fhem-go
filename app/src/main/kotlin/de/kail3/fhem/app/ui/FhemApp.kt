package de.kail3.fhem.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import de.kail3.fhem.app.R
import de.kail3.fhem.app.core.designsystem.icon.FhemIcons
import de.kail3.fhem.app.feature.charts.ChartsScreen
import de.kail3.fhem.app.feature.dashboard.DashboardScreen
import de.kail3.fhem.app.feature.events.EventsScreen
import de.kail3.fhem.app.feature.instances.InstancesScreen
import de.kail3.fhem.app.feature.rooms.RoomsScreen
import de.kail3.fhem.app.feature.search.SearchScreen
import de.kail3.fhem.app.feature.settings.SettingsScreen
import de.kail3.fhem.app.navigation.AppDestination

/**
 * App shell: navigation bar on phones, navigation rail on tablets (chosen by
 * NavigationSuiteScaffold), top app bar with the instance switcher placeholder.
 */
@Composable
fun FhemApp() {
    var current by rememberSaveable { mutableStateOf(AppDestination.Home) }
    var lastTopLevel by rememberSaveable { mutableStateOf(AppDestination.Home) }

    val navigate: (AppDestination) -> Unit = { destination ->
        if (destination.isTopLevel) lastTopLevel = destination
        current = destination
    }

    // Secondary screens return to the last top-level screen.
    BackHandler(enabled = !current.isTopLevel) { current = lastTopLevel }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            AppDestination.entries.filter { it.isTopLevel }.forEach { destination ->
                item(
                    selected = destination == current,
                    onClick = { navigate(destination) },
                    icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                    label = { Text(stringResource(destination.label)) },
                )
            }
        },
    ) {
        Scaffold(
            // The navigation suite already handles the system bars next to it.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                FhemTopBar(
                    current = current,
                    onBack = { current = lastTopLevel },
                    onNavigate = navigate,
                )
            },
        ) { innerPadding ->
            AppContent(destination = current, modifier = Modifier.padding(innerPadding))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FhemTopBar(
    current: AppDestination,
    onBack: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
) {
    TopAppBar(
        title = {
            if (current.isTopLevel) {
                // Placeholder for the instance switcher chip (docs/05-ui-ux.md, 5.3.2).
                TextButton(onClick = { onNavigate(AppDestination.Instances) }) {
                    Text(stringResource(R.string.no_instance), style = MaterialTheme.typography.titleLarge)
                }
            } else {
                Text(stringResource(current.label))
            }
        },
        navigationIcon = {
            if (!current.isTopLevel) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(FhemIcons.Back), contentDescription = stringResource(R.string.action_back))
                }
            }
        },
        actions = {
            IconButton(onClick = { onNavigate(AppDestination.Search) }) {
                Icon(painterResource(FhemIcons.Search), contentDescription = stringResource(R.string.nav_search))
            }
            IconButton(onClick = { onNavigate(AppDestination.Settings) }) {
                Icon(painterResource(FhemIcons.Settings), contentDescription = stringResource(R.string.nav_settings))
            }
        },
    )
}

@Composable
private fun AppContent(destination: AppDestination, modifier: Modifier) {
    when (destination) {
        AppDestination.Home -> DashboardScreen(modifier)
        AppDestination.Rooms -> RoomsScreen(modifier)
        AppDestination.Charts -> ChartsScreen(modifier)
        AppDestination.Events -> EventsScreen(modifier)
        AppDestination.Instances -> InstancesScreen(modifier)
        AppDestination.Search -> SearchScreen(modifier)
        AppDestination.Settings -> SettingsScreen(modifier)
    }
}
