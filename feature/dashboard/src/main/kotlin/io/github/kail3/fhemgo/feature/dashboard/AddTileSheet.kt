package io.github.kail3.fhemgo.feature.dashboard

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.DashboardId
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.displayName

/** The kinds of tile the picker offers, in its order. */
private enum class TileKind(@param:StringRes val label: Int, @param:StringRes val hint: Int, val icon: ImageVector) {
    Device(R.string.feature_dashboard_kind_device, R.string.feature_dashboard_kind_device_hint, FhemSymbols.Device),
    Reading(R.string.feature_dashboard_kind_reading, R.string.feature_dashboard_kind_reading_hint, FhemSymbols.Sensor),
    Chart(R.string.feature_dashboard_kind_chart, R.string.feature_dashboard_kind_chart_hint, FhemSymbols.Chart),
    Command(R.string.feature_dashboard_kind_command, R.string.feature_dashboard_kind_command_hint, FhemSymbols.Play),
}

/**
 * The picker behind *Add tile* (docs/05-ui-ux.md, 5.3.3): first the kind of
 * tile, then the device, its reading or the plot. A command is entered in a
 * dialog, which [onEnterCommand] opens in place of the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTileSheet(
    dashboard: DashboardId,
    onEnterCommand: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: AddTileViewModel = hiltViewModel(),
) {
    val outlines by viewModel.outlines.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf<TileKind?>(null) }
    var device by rememberSaveable { mutableStateOf<String?>(null) }
    val add = { content: TileContent ->
        viewModel.add(dashboard, content)
        onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Opens in full height: the lists are long.
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(Modifier.navigationBarsPadding()) {
            val chosen = kind
            val chosenDevice = device
            SheetTitle(
                title = when {
                    chosen == null -> stringResource(R.string.feature_dashboard_add_tile)
                    chosenDevice != null -> outlines[chosenDevice]?.displayName(null) ?: chosenDevice
                    else -> stringResource(chosen.label)
                },
                onBack = if (chosen == null) null else ({ if (device != null) device = null else kind = null }),
            )
            when {
                chosen == null -> KindList { if (it == TileKind.Command) onEnterCommand() else kind = it }
                chosen == TileKind.Reading && chosenDevice != null ->
                    ReadingList(chosenDevice, viewModel) { add(TileContent.Reading(chosenDevice, it)) }
                else -> EntryList(outlines, plots = chosen == TileKind.Chart) { name ->
                    when (chosen) {
                        TileKind.Reading -> device = name
                        TileKind.Chart -> add(TileContent.Chart(name))
                        else -> add(TileContent.Device(name))
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(title: String, onBack: (() -> Unit)?) {
    Row(
        Modifier.padding(start = if (onBack == null) 24.dp else 8.dp, end = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(FhemSymbols.ArrowLeft, contentDescription = stringResource(R.string.feature_dashboard_back))
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KindList(onSelect: (TileKind) -> Unit) {
    for (kind in TileKind.entries) {
        ListItem(
            leadingContent = { Icon(kind.icon, contentDescription = null) },
            supportingContent = { Text(stringResource(kind.hint)) },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelect(kind) },
        ) { Text(stringResource(kind.label)) }
    }
}

/** The devices or plots, found by typing. */
@Composable
private fun EntryList(outlines: Map<String, DeviceOutline>, plots: Boolean, onSelect: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(outlines, plots, query) { pickerEntries(outlines.values, plots, query) }
    SearchField(query, onChange = { query = it })
    LazyColumn(Modifier.fillMaxWidth()) {
        if (entries.isEmpty()) item { NothingFound() }
        items(entries, key = { it.name }) { entry ->
            // The name tells devices with the same alias apart.
            val details = listOfNotNull(entry.name.takeIf { it != entry.displayName }, entry.room).joinToString(" · ")
            ListItem(
                supportingContent = if (details.isEmpty()) null else ({ Text(details) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(entry.name) },
            ) { Text(entry.displayName) }
        }
    }
}

/** The readings of a device with their current values. */
@Composable
private fun ReadingList(device: String, viewModel: AddTileViewModel, onSelect: (String) -> Unit) {
    val readings by remember(device) { viewModel.readings(device) }.collectAsStateWithLifecycle(emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    val found = readings.filter { it.name.contains(query.trim(), ignoreCase = true) }
    SearchField(query, onChange = { query = it })
    LazyColumn(Modifier.fillMaxWidth()) {
        if (found.isEmpty()) item { NothingFound() }
        items(found, key = { it.name }) { reading ->
            ListItem(
                supportingContent = { Text(reading.value, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(reading.name) },
            ) { Text(reading.name) }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.feature_dashboard_search)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun NothingFound() {
    Text(
        stringResource(R.string.feature_dashboard_nothing_found),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
    )
}
