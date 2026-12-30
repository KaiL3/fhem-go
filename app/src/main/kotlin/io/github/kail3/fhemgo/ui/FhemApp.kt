package io.github.kail3.fhemgo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.R
import io.github.kail3.fhemgo.core.data.session.ConnectionProblem
import io.github.kail3.fhemgo.core.designsystem.component.LocalDataStale
import io.github.kail3.fhemgo.core.designsystem.component.LocalSnackbarHostState
import io.github.kail3.fhemgo.core.designsystem.icon.FhemIcons
import io.github.kail3.fhemgo.core.designsystem.icon.LocalFhemIconLoader
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.FhemIconImage
import io.github.kail3.fhemgo.feature.charts.ChartScreen
import io.github.kail3.fhemgo.feature.charts.ChartsScreen
import io.github.kail3.fhemgo.feature.dashboard.AddToDashboardSheet
import io.github.kail3.fhemgo.feature.dashboard.DashboardScreen
import io.github.kail3.fhemgo.feature.device.DeviceScreen
import io.github.kail3.fhemgo.feature.instances.CertificateDialog
import io.github.kail3.fhemgo.feature.instances.InstanceEditorScreen
import io.github.kail3.fhemgo.feature.instances.InstanceSwitcherSheet
import io.github.kail3.fhemgo.feature.instances.InstancesScreen
import io.github.kail3.fhemgo.feature.instances.rememberLocalNetworkRequest
import io.github.kail3.fhemgo.feature.rooms.RoomScreen
import io.github.kail3.fhemgo.feature.rooms.RoomsScreen
import io.github.kail3.fhemgo.feature.settings.ConfigTransferDialogs
import io.github.kail3.fhemgo.feature.settings.ConfigTransferState
import io.github.kail3.fhemgo.feature.settings.SettingsScreen
import io.github.kail3.fhemgo.feature.settings.rememberConfigTransferState
import io.github.kail3.fhemgo.navigation.Navigator
import io.github.kail3.fhemgo.navigation.Screen

/**
 * App shell (docs/05-ui-ux.md, 5.2): navigation bar on phones, rail on
 * tablets, title bar with the instance switcher, the connection banner and
 * a snackbar host for command feedback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FhemApp(viewModel: AppViewModel = hiltViewModel()) {
    val navigator = rememberSaveable(saver = Navigator.Saver) { Navigator(listOf(Screen.Rooms)) }
    val saveableState = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val instances by viewModel.instances.collectAsStateWithLifecycle()
    val active by viewModel.activeInstance.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val dataAsOf by viewModel.dataAsOf.collectAsStateWithLifecycle()
    val dataStale by viewModel.dataStale.collectAsStateWithLifecycle()
    val manualMode by viewModel.manualMode.collectAsStateWithLifecycle()
    val outlines by viewModel.outlines.collectAsStateWithLifecycle()
    val startsOnHome by viewModel.startsOnHome.collectAsStateWithLifecycle()
    var switcherOpen by rememberSaveable { mutableStateOf(false) }
    var certificateOpen by rememberSaveable { mutableStateOf(false) }
    // The device whose "Add to dashboard" sheet is open (DSH-04).
    var dashboardDevice by rememberSaveable { mutableStateOf<String?>(null) }
    var shownInstance by rememberSaveable { mutableStateOf<String?>(null) }
    val localNetworkRequest = rememberLocalNetworkRequest { viewModel.refreshLocalNetwork() }
    // Export and import (INS-08): their dialogs outlast the welcome screen that an import ends.
    val transfer = rememberConfigTransferState()

    fun forget(closed: List<Screen>) = closed.forEach { saveableState.removeState(it.key) }
    val open: (Screen) -> Unit = { navigator.push(it) }
    val back: () -> Unit = { navigator.pop()?.let { forget(listOf(it)) } }
    val select: (Screen.TopLevel) -> Unit = { forget(navigator.select(it)) }
    // DSH-03: the start dashboard if the instance has one, otherwise the room overview.
    val startScreen = if (startsOnHome) Screen.Home else Screen.Rooms

    val activeId = active?.id?.value
    LaunchedEffect(activeId) {
        if (activeId == null) return@LaunchedEffect
        val switched = shownInstance != null && activeId != shownInstance
        // Rooms and devices of the previous instance mean nothing for the new one.
        if (switched) forget(navigator.closeInstanceScreens())
        // The app and every instance switch open on the start page; a restored screen stays.
        if (shownInstance == null || switched) {
            forget(navigator.replaceTopLevel(if (viewModel.readStartsOnHome()) Screen.Home else Screen.Rooms))
        }
        shownInstance = activeId
    }

    val current = navigator.current
    val hasInstances = !instances.isNullOrEmpty()
    val showsInstance = hasInstances && (current is Screen.TopLevel || current.isInstanceSpecific)
    // In manual mode, the user loads the devices again by pulling down or with the button (docs/05-ui-ux.md, 5.7).
    val refresh = if (manualMode && showsInstance) Refresh(state in REFRESHING_STATES, viewModel::reconnectNow) else null
    val pullState = rememberPullToRefreshState()
    BackHandler(enabled = navigator.stack.size > 1 || navigator.topLevel != startScreen) {
        if (navigator.stack.size > 1) back() else select(startScreen)
    }

    val iconLoader: suspend (String) -> FhemIconImage? = remember(viewModel) { viewModel::icon }
    CompositionLocalProvider(
        LocalSnackbarHostState provides snackbar,
        LocalDataStale provides dataStale,
        LocalFhemIconLoader provides iconLoader,
    ) {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                for ((screen, label, icon) in TOP_LEVEL) {
                    item(
                        selected = navigator.topLevel == screen,
                        onClick = { select(screen) },
                        icon = { Icon(painterResource(icon), contentDescription = null) },
                        label = { Text(stringResource(label)) },
                    )
                }
            },
            layoutType = if (current is Screen.TopLevel && hasInstances) {
                NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
            } else {
                NavigationSuiteType.None
            },
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    AppTopBar(
                        screen = current,
                        outlines = outlines,
                        instance = active.takeIf { hasInstances },
                        state = state,
                        asOf = dataAsOf,
                        canGoBack = navigator.stack.size > 1,
                        onBack = back,
                        onOpenSwitcher = { switcherOpen = true },
                        onOpenSettings = { open(Screen.Settings) },
                        onAddToDashboard = { dashboardDevice = it },
                        refresh = refresh,
                    )
                },
                snackbarHost = { SnackbarHost(snackbar) },
            ) { padding ->
                Column(
                    Modifier
                        .padding(padding)
                        .fillMaxSize(),
                ) {
                    if (showsInstance) {
                        ConnectionBanner(
                            state = state,
                            problem = problem,
                            asOf = dataAsOf,
                            localNetwork = localNetworkRequest,
                            onRetry = viewModel::reconnectNow,
                            onEdit = {
                                // An unknown certificate is answered right here; everything else needs the editor.
                                if (problem?.certificate != null) {
                                    certificateOpen = true
                                } else {
                                    activeId?.let { open(Screen.InstanceEditor(it)) }
                                }
                            },
                        )
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .pullToRefresh(
                                isRefreshing = refresh?.refreshing == true,
                                state = pullState,
                                enabled = refresh != null,
                                onRefresh = viewModel::reconnectNow,
                            ),
                    ) {
                        AnimatedContent(
                            targetState = current,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "screen",
                            modifier = Modifier.fillMaxSize(),
                        ) { screen ->
                            saveableState.SaveableStateProvider(screen.key) {
                                Box(Modifier.fillMaxSize()) {
                                    ScreenContent(
                                        screen = screen,
                                        instancesLoaded = instances != null,
                                        hasInstances = hasInstances,
                                        open = open,
                                        back = back,
                                        select = select,
                                        addToDashboard = { dashboardDevice = it },
                                        transfer = transfer,
                                    )
                                }
                            }
                        }
                        if (refresh != null) {
                            PullToRefreshDefaults.Indicator(
                                state = pullState,
                                isRefreshing = refresh.refreshing,
                                modifier = Modifier.align(Alignment.TopCenter),
                            )
                        }
                    }
                }
            }
        }
        dashboardDevice?.let { device ->
            AddToDashboardSheet(device = device, onDismiss = { dashboardDevice = null })
        }
        if (switcherOpen) {
            InstanceSwitcherSheet(
                onDismiss = { switcherOpen = false },
                onManage = { open(Screen.Instances) },
            )
        }
        val certificate = problem?.certificate
        if (certificateOpen && certificate != null) {
            CertificateDialog(
                certificate = certificate,
                changed = problem?.kind == ConnectionProblem.Kind.CertificateChanged,
                onTrust = { viaAuthority ->
                    certificateOpen = false
                    viewModel.trustCertificate(certificate, viaAuthority)
                },
                onDismiss = { certificateOpen = false },
            )
        }
        ConfigTransferDialogs(transfer)
    }
}

@Composable
private fun ScreenContent(
    screen: Screen,
    instancesLoaded: Boolean,
    hasInstances: Boolean,
    open: (Screen) -> Unit,
    back: () -> Unit,
    select: (Screen.TopLevel) -> Unit,
    addToDashboard: (String) -> Unit,
    transfer: ConfigTransferState,
) {
    // Without an instance, every main destination shows the welcome with "Add instance".
    if (screen is Screen.TopLevel && !hasInstances) {
        if (instancesLoaded) {
            InstancesScreen(
                onAdd = { open(Screen.InstanceEditor(null)) },
                onEdit = { open(Screen.InstanceEditor(it)) },
                onOpen = {},
                onImport = transfer::startImport,
            )
        }
        return
    }
    when (screen) {
        Screen.Home -> DashboardScreen(
            onOpenDevice = { open(Screen.Device(it, room = null)) },
            onOpenChart = { open(Screen.Chart(it)) },
            onShowRooms = { select(Screen.Rooms) },
        )
        Screen.Rooms -> RoomsScreen(onOpenRoom = { open(Screen.Room(it)) })
        Screen.Charts -> ChartsScreen(onOpenChart = { open(Screen.Chart(it)) })
        is Screen.Room -> RoomScreen(
            room = screen.name,
            onOpenDevice = { open(Screen.Device(it, screen.name)) },
            onOpenChart = { open(Screen.Chart(it)) },
            onAddToDashboard = addToDashboard,
        )
        is Screen.Device -> DeviceScreen(name = screen.name, room = screen.room)
        is Screen.Chart -> ChartScreen(name = screen.name)
        Screen.Instances -> InstancesScreen(
            onAdd = { open(Screen.InstanceEditor(null)) },
            onEdit = { open(Screen.InstanceEditor(it)) },
            onOpen = back,
            onImport = transfer::startImport,
        )
        is Screen.InstanceEditor -> InstanceEditorScreen(instanceId = screen.id, onDone = back)
        Screen.Settings -> SettingsScreen(
            onManageInstances = { open(Screen.Instances) },
            onExport = transfer::startExport,
            onImport = transfer::startImport,
        )
    }
}

private data class TopLevelItem(val screen: Screen.TopLevel, val label: Int, val icon: Int)

/** A load of the devices is on its way. */
private val REFRESHING_STATES = setOf(
    ConnectionState.SelectingEndpoint,
    ConnectionState.Authenticating,
    ConnectionState.ConnectingStream,
    ConnectionState.Syncing,
)

private val TOP_LEVEL = listOf(
    TopLevelItem(Screen.Home, R.string.nav_home, FhemIcons.Home),
    TopLevelItem(Screen.Rooms, R.string.nav_rooms, FhemIcons.Rooms),
    TopLevelItem(Screen.Charts, R.string.nav_charts, FhemIcons.Charts),
)
