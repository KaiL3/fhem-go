package io.github.kail3.fhemgo.feature.rooms

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.component.CommandFeedbackEffect
import io.github.kail3.fhemgo.core.designsystem.component.ExpandableHeader
import io.github.kail3.fhemgo.core.designsystem.component.LoadingState
import io.github.kail3.fhemgo.core.designsystem.component.PlaceholderScreen
import io.github.kail3.fhemgo.core.designsystem.component.SectionHeader
import io.github.kail3.fhemgo.core.designsystem.device.DeviceRow
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.displayName
import io.github.kail3.fhemgo.core.model.isConnected

/**
 * A room as FHEMWEB shows it (DEV-02…05, DEV-07, DEV-12): its groups with one
 * row per device, the room's charts and, collapsed, its technical devices. A
 * long press on a row adds the device to a dashboard (DSH-04).
 */
@Composable
fun RoomScreen(
    room: String,
    onOpenDevice: (String) -> Unit,
    onOpenChart: (String) -> Unit,
    onAddToDashboard: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoomsViewModel = hiltViewModel(),
) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val outlines by viewModel.outlines.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    var showSystem by rememberSaveable(room) { mutableStateOf(false) }
    CommandFeedbackEffect(viewModel.feedback)

    val outline = home?.room(room)
    if (outline == null) {
        if (state.isConnected && home != null) {
            PlaceholderScreen(
                title = roomLabel(room),
                description = stringResource(R.string.feature_rooms_room_missing),
                modifier = modifier,
            )
        } else {
            LoadingState(stringResource(R.string.feature_rooms_loading), modifier)
        }
        return
    }
    LazyColumn(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        for (group in outline.groups) {
            item(key = "group:${group.name}") {
                // Devices without a group have no header, as in FHEMWEB.
                group.name?.let { SectionHeader(it) } ?: Spacer(Modifier.height(16.dp))
            }
            deviceRows(group.devices, room, "group:${group.name}", viewModel, onOpenDevice, onAddToDashboard)
        }
        if (outline.charts.isNotEmpty()) {
            item(key = "charts") { SectionHeader(stringResource(R.string.feature_rooms_charts_section)) }
            items(outline.charts, key = { "chart:$it" }) { chart ->
                ListItem(
                    onClick = { onOpenChart(chart) },
                    leadingContent = { Icon(FhemSymbols.Chart, contentDescription = null) },
                    trailingContent = { Icon(FhemSymbols.ChevronRight, contentDescription = null) },
                ) { Text(outlines[chart]?.displayName(room) ?: chart) }
            }
        }
        if (outline.system.isNotEmpty()) {
            item(key = "system") {
                ExpandableHeader(
                    text = stringResource(R.string.feature_rooms_system_section, outline.system.size),
                    expanded = showSystem,
                    onToggle = { showSystem = !showSystem },
                )
            }
            if (showSystem) deviceRows(outline.system, room, "system", viewModel, onOpenDevice, onAddToDashboard)
        }
    }
}

private fun LazyListScope.deviceRows(
    names: List<String>,
    room: String,
    section: String,
    viewModel: RoomsViewModel,
    onOpenDevice: (String) -> Unit,
    onAddToDashboard: (String) -> Unit,
) {
    items(names, key = { "$section/$it" }) { name ->
        DeviceRowItem(
            name = name,
            room = room,
            viewModel = viewModel,
            onOpen = { onOpenDevice(name) },
            onAddToDashboard = { onAddToDashboard(name) },
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

@Composable
private fun DeviceRowItem(
    name: String,
    room: String,
    viewModel: RoomsViewModel,
    onOpen: () -> Unit,
    onAddToDashboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presentation by remember(name, room) { viewModel.presentation(name, room) }.collectAsStateWithLifecycle(null)
    val pending by viewModel.pendingCommands.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val current = presentation ?: return
    DeviceRow(
        presentation = current,
        pendingCommand = pending[name],
        enabled = state.isConnected,
        onCommand = viewModel::send,
        onOpen = onOpen,
        modifier = modifier,
        onLongClick = onAddToDashboard,
        longClickLabel = stringResource(R.string.feature_rooms_add_to_dashboard),
    )
}
