package io.github.kail3.fhemgo.feature.dashboard

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.component.CommandFeedbackEffect
import io.github.kail3.fhemgo.core.designsystem.component.LocalSnackbarHostState
import io.github.kail3.fhemgo.core.designsystem.device.DEVICE_TILE_MIN_HEIGHT
import io.github.kail3.fhemgo.core.designsystem.device.DeviceRow
import io.github.kail3.fhemgo.core.designsystem.device.DeviceTile
import io.github.kail3.fhemgo.core.designsystem.icon.FhemIcons
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.Dashboard
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import io.github.kail3.fhemgo.core.model.isConnected
import kotlinx.coroutines.flow.collectLatest

/**
 * The *Home* tab (docs/05-ui-ux.md, 5.3.3): the favourite dashboards of the
 * active instance as chips and the tiles of the chosen one in a grid of two
 * columns on phones and more on tablets (DSH-01…03): devices, compact as
 * [DeviceTile] or as the [DeviceRow] of the room view, single readings, charts
 * and commands. The menu next to the chips adds tiles, creates, renames, moves
 * and deletes dashboards, sets the start page and starts the edit mode, which
 * arranges the tiles (DSH-02).
 */
@Composable
fun DashboardScreen(
    onOpenDevice: (String) -> Unit,
    onOpenChart: (String) -> Unit,
    onShowRooms: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val dashboards by viewModel.dashboards.collectAsStateWithLifecycle()
    val shown by viewModel.shown.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var enteringCommand by rememberSaveable { mutableStateOf(false) }
    // The id of the command tile whose command is being changed.
    var changing by rememberSaveable { mutableStateOf<String?>(null) }
    CommandFeedbackEffect(viewModel.feedback)
    RemovedTileEffect(viewModel)

    val list = dashboards ?: return
    val dashboard = shown
    BackHandler(enabled = editing && dashboard != null) { editing = false }
    if (creating) {
        DashboardNameDialog(
            title = stringResource(R.string.feature_dashboard_new_title),
            // The first dashboard gets the usual name; the user can type another.
            initial = if (list.isEmpty()) stringResource(R.string.feature_dashboard_default_name) else "",
            confirmLabel = stringResource(R.string.feature_dashboard_create_confirm),
            onConfirm = {
                creating = false
                viewModel.create(it)
            },
            onDismiss = { creating = false },
        )
    }
    if (list.isEmpty() || dashboard == null) {
        EmptyState(
            title = stringResource(R.string.feature_dashboard_empty_title),
            onShowRooms = onShowRooms,
            onCreate = { creating = true },
            modifier = modifier,
        )
        return
    }
    if (renaming) {
        DashboardNameDialog(
            title = stringResource(R.string.feature_dashboard_rename_title),
            initial = dashboard.name,
            confirmLabel = stringResource(R.string.feature_dashboard_save),
            onConfirm = {
                renaming = false
                viewModel.rename(dashboard.id, it)
            },
            onDismiss = { renaming = false },
        )
    }
    if (deleting) {
        DeleteDashboardDialog(
            name = dashboard.name,
            onConfirm = {
                deleting = false
                viewModel.delete(dashboard.id)
            },
            onDismiss = { deleting = false },
        )
    }
    if (adding) {
        AddTileSheet(
            dashboard = dashboard.id,
            onEnterCommand = {
                adding = false
                enteringCommand = true
            },
            onDismiss = { adding = false },
        )
    }
    if (enteringCommand) {
        CommandTileDialog(
            initial = null,
            onConfirm = {
                enteringCommand = false
                viewModel.addCommand(dashboard.id, it)
            },
            onDismiss = { enteringCommand = false },
        )
    }
    val tiles = dashboard.tiles
    val changed = tiles.firstOrNull { it.id.value == changing }
    (changed?.content as? TileContent.Command)?.let { content ->
        CommandTileDialog(
            initial = content,
            onConfirm = {
                changing = null
                viewModel.changeCommand(changed.id, it)
            },
            onDismiss = { changing = null },
        )
    }
    val index = list.indexOfFirst { it.id == dashboard.id }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DashboardChips(list, dashboard.id, viewModel::select, Modifier.weight(1f))
            if (editing) {
                IconButton(onClick = { adding = true }) {
                    Icon(FhemSymbols.Add, contentDescription = stringResource(R.string.feature_dashboard_add_tile))
                }
                TextButton(onClick = { editing = false }, modifier = Modifier.padding(end = 8.dp)) {
                    Text(stringResource(R.string.feature_dashboard_done))
                }
            } else {
                DashboardMenu(
                    dashboard = dashboard,
                    actions = DashboardActions(
                        onAddTile = { adding = true },
                        onCreate = { creating = true },
                        onEdit = { editing = true }.takeIf { tiles.isNotEmpty() },
                        onRename = { renaming = true },
                        onMoveLeft = { viewModel.moveDashboard(dashboard.id, -1) }.takeIf { index > 0 },
                        onMoveRight = { viewModel.moveDashboard(dashboard.id, 1) }.takeIf { index < list.lastIndex },
                        onToggleStart = { viewModel.toggleStart(dashboard) },
                        onDelete = { deleting = true },
                    ),
                )
            }
        }
        if (editing && tiles.isNotEmpty()) {
            Text(
                stringResource(R.string.feature_dashboard_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (tiles.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.feature_dashboard_no_tiles_title),
                onShowRooms = onShowRooms,
                onAddTile = { adding = true },
            )
        } else {
            TileGrid(
                dashboard = dashboard,
                editing = editing,
                viewModel = viewModel,
                onOpenDevice = onOpenDevice,
                onOpenChart = onOpenChart,
                onChangeCommand = { changing = it.value },
            )
        }
    }
}

/** Shows "Tile removed" with *Undo* after each removal; a new removal replaces the message. */
@Composable
private fun RemovedTileEffect(viewModel: DashboardViewModel) {
    val host = LocalSnackbarHostState.current ?: return
    val message = stringResource(R.string.feature_dashboard_tile_removed)
    val undo = stringResource(R.string.feature_dashboard_undo)
    LaunchedEffect(viewModel, host) {
        viewModel.removed.collectLatest { removed ->
            val result = host.showSnackbar(
                message = message,
                actionLabel = undo,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(removed)
        }
    }
}

@Composable
private fun DashboardChips(
    dashboards: List<Dashboard>,
    selected: DashboardId,
    onSelect: (DashboardId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (dashboard in dashboards) {
            val isSelected = dashboard.id == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(dashboard.id) },
                label = { Text(dashboard.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = if (isSelected) {
                    { Icon(FhemSymbols.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

/** The entries of the dashboard menu; a null entry is left out, e.g. "Move left" on the first dashboard. */
private class DashboardActions(
    val onAddTile: () -> Unit,
    val onCreate: () -> Unit,
    val onEdit: (() -> Unit)?,
    val onRename: () -> Unit,
    val onMoveLeft: (() -> Unit)?,
    val onMoveRight: (() -> Unit)?,
    val onToggleStart: () -> Unit,
    val onDelete: () -> Unit,
)

/** What can be done with the dashboard on screen and "New dashboard…". */
@Composable
private fun DashboardMenu(dashboard: Dashboard, actions: DashboardActions) {
    var expanded by remember { mutableStateOf(false) }
    fun close(action: () -> Unit): () -> Unit = {
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(FhemSymbols.MoreVert, contentDescription = stringResource(R.string.feature_dashboard_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MenuEntry(R.string.feature_dashboard_add_tile_menu, FhemSymbols.Add, close(actions.onAddTile))
            actions.onEdit?.let { MenuEntry(R.string.feature_dashboard_edit, FhemSymbols.Tiles, close(it)) }
            MenuEntry(R.string.feature_dashboard_new, FhemSymbols.DashboardAdd, close(actions.onCreate))
            MenuEntry(R.string.feature_dashboard_rename, FhemSymbols.Edit, close(actions.onRename))
            actions.onMoveLeft?.let {
                MenuEntry(R.string.feature_dashboard_move_left, FhemSymbols.ArrowLeft, close(it))
            }
            actions.onMoveRight?.let {
                MenuEntry(R.string.feature_dashboard_move_right, FhemSymbols.ArrowRight, close(it))
            }
            // Checked: the app opens on this dashboard; unchecked again, on the room overview (DSH-03).
            DropdownMenuItem(
                text = { Text(stringResource(R.string.feature_dashboard_start_page)) },
                leadingIcon = { Icon(painterResource(FhemIcons.Home), contentDescription = null) },
                trailingIcon = { Checkbox(checked = dashboard.isStart, onCheckedChange = null) },
                onClick = close(actions.onToggleStart),
                modifier = Modifier.semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(dashboard.isStart)
                },
            )
            MenuEntry(R.string.feature_dashboard_delete, FhemSymbols.Delete, close(actions.onDelete))
        }
    }
}

@Composable
private fun MenuEntry(@StringRes label: Int, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
private fun TileGrid(
    dashboard: Dashboard,
    editing: Boolean,
    viewModel: DashboardViewModel,
    onOpenDevice: (String) -> Unit,
    onOpenChart: (String) -> Unit,
    onChangeCommand: (DashboardTileId) -> Unit,
) {
    val tiles = dashboard.tiles
    val outlines by viewModel.outlines.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val drag = remember(grid, scope) { TileDragState(grid, scope) }
    val ids = tiles.map { it.id }
    // The dashboard came back in its new order, or changed otherwise: show its own order again.
    LaunchedEffect(ids) { drag.settle() }
    val shown = arranged(tiles, drag.order)
    val shownIds = shown.map { it.id }
    val place = { tile: DashboardTileId, order: List<DashboardTileId> ->
        viewModel.moveTile(dashboard.id, tile, order.indexOf(tile))
    }
    ShowNewTileEffect(dashboard, grid)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = TILE_MIN_WIDTH),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(TILE_SPACING),
        verticalArrangement = Arrangement.spacedBy(TILE_SPACING),
    ) {
        itemsIndexed(
            shown,
            key = { _, tile -> tile.id.value },
            span = { _, tile -> GridItemSpan(tile.shownSize.span(maxLineSpan)) },
        ) { index, tile ->
            val content: @Composable () -> Unit = {
                TileBody(
                    tile = tile,
                    outlines = outlines,
                    viewModel = viewModel,
                    onOpenDevice = onOpenDevice,
                    onOpenChart = onOpenChart,
                    onRemove = { viewModel.removeTile(dashboard, tile) },
                )
            }
            if (editing) {
                EditableTile(
                    tile = tile,
                    label = tile.content.label(outlines),
                    place = TilePlace(index, shown.size),
                    drag = drag,
                    tiles = shownIds,
                    onDrop = place,
                    onMove = { by -> place(tile.id, shownIds.moved(index, index + by)) },
                    onResize = { viewModel.resizeTile(tile) },
                    onRemove = { viewModel.removeTile(dashboard, tile) },
                    onEdit = { onChangeCommand(tile.id) }.takeIf { tile.content is TileContent.Command },
                    content = content,
                )
            } else {
                Box(Modifier.animateItem()) { content() }
            }
        }
    }
}

/** Scrolls to a tile that was added at the end, as it is often below the screen. */
@Composable
private fun ShowNewTileEffect(dashboard: Dashboard, grid: LazyGridState) {
    val ids = dashboard.tiles.map { it.id }
    var known by remember(dashboard.id) { mutableStateOf(ids) }
    LaunchedEffect(dashboard.id, ids) {
        val added = ids.size > known.size && ids.last() !in known
        known = ids
        if (added) grid.animateScrollToItem(ids.lastIndex)
    }
}

/** A tile as it looks outside the edit mode, by what it shows. */
@Composable
private fun TileBody(
    tile: DashboardTile,
    outlines: Map<String, DeviceOutline>,
    viewModel: DashboardViewModel,
    onOpenDevice: (String) -> Unit,
    onOpenChart: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val connection by viewModel.connectionState.collectAsStateWithLifecycle()
    val missing = { name: String -> outlines.isNotEmpty() && name !in outlines }
    val label = tile.content.label(outlines)
    when (val content = tile.content) {
        is TileContent.Device -> {
            val name = content.name
            val presentation by remember(name) { viewModel.presentation(name) }.collectAsStateWithLifecycle(null)
            val pending by viewModel.pendingCommands.collectAsStateWithLifecycle()
            DeviceTileContent(
                tile = tile,
                name = name,
                tileState = deviceTileState(name, outlines, presentation),
                outline = outlines[name],
                pendingCommand = pending[name],
                enabled = connection.isConnected,
                onCommand = viewModel::send,
                onOpen = { onOpenDevice(name) },
                onRemove = onRemove,
            )
        }
        is TileContent.Reading -> {
            val value by remember(content) { viewModel.reading(content.device, content.reading) }
                .collectAsStateWithLifecycle(null)
            val current = value
            val reading = current?.reading
            when {
                missing(content.device) || (current != null && reading == null) -> MissingTile(label, onRemove)
                current == null || reading == null -> LoadingTile(DEVICE_TILE_MIN_HEIGHT)
                else -> ReadingTile(current.deviceName, reading, onOpen = { onOpenDevice(content.device) })
            }
        }
        is TileContent.Chart -> if (missing(content.plot)) {
            MissingTile(label, onRemove)
        } else {
            val result by remember(tile.id, content) { viewModel.chart(tile.id, content.plot) }
                .collectAsStateWithLifecycle(null)
            ChartTile(label, tile.shownSize, result, onOpen = { onOpenChart(content.plot) })
        }
        is TileContent.Command -> {
            val progress by viewModel.commandProgress.collectAsStateWithLifecycle()
            CommandTile(
                content = content,
                progress = progress[tile.id] ?: CommandProgress.Idle,
                enabled = connection.isConnected,
                onSend = { viewModel.sendTileCommand(tile.id, content) },
            )
        }
    }
}

/** A device tile: 1×1, 2×1, missing in FHEM or still loading. */
@Composable
private fun DeviceTileContent(
    tile: DashboardTile,
    name: String,
    tileState: DeviceTileState,
    outline: DeviceOutline?,
    pendingCommand: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    when (tileState) {
        is DeviceTileState.Shown -> if (tile.size == TileSize.Small) {
            DeviceTile(
                presentation = tileState.presentation,
                room = outline?.tileRoom(),
                pendingCommand = pendingCommand,
                enabled = enabled,
                onCommand = onCommand,
                onOpen = onOpen,
            )
        } else {
            DeviceRow(
                presentation = tileState.presentation,
                pendingCommand = pendingCommand,
                enabled = enabled,
                onCommand = onCommand,
                onOpen = onOpen,
            )
        }
        DeviceTileState.Missing -> MissingTile(name, onRemove)
        DeviceTileState.Loading -> LoadingTile(
            minHeight = if (tile.size == TileSize.Small) DEVICE_TILE_MIN_HEIGHT else WIDE_LOADING_HEIGHT,
        )
    }
}

/** Keeps the place of a tile until its device is known, so that the grid does not jump. */
@Composable
private fun LoadingTile(minHeight: Dp) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight),
    ) {}
}

/**
 * Without dashboards, or on a dashboard without tiles: what dashboards are
 * for, how tiles get there and the way to the rooms; without dashboards also
 * [onCreate], on an empty one [onAddTile].
 */
@Composable
private fun EmptyState(
    title: String,
    onShowRooms: () -> Unit,
    modifier: Modifier = Modifier,
    onCreate: (() -> Unit)? = null,
    onAddTile: (() -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.feature_dashboard_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onShowRooms) { Text(stringResource(R.string.feature_dashboard_show_rooms)) }
        if (onCreate != null) {
            TextButton(onClick = onCreate) { Text(stringResource(R.string.feature_dashboard_create)) }
        }
        if (onAddTile != null) {
            TextButton(onClick = onAddTile) { Text(stringResource(R.string.feature_dashboard_add_tile)) }
        }
    }
}

/** Two columns on every phone from 340 dp, more on tablets; tile sizes stay the same in grid units. */
private val TILE_MIN_WIDTH = 148.dp
private val TILE_SPACING = 12.dp

/** About the height of a row of the room view with its title line only. */
private val WIDE_LOADING_HEIGHT = 72.dp
