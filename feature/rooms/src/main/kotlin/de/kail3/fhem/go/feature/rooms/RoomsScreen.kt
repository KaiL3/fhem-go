package de.kail3.fhem.go.feature.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kail3.fhem.go.core.designsystem.component.LoadingState
import de.kail3.fhem.go.core.designsystem.component.PlaceholderScreen
import de.kail3.fhem.go.core.designsystem.icon.DeviceIcon
import de.kail3.fhem.go.core.designsystem.icon.FhemSymbols
import de.kail3.fhem.go.core.model.ConnectionState
import de.kail3.fhem.go.core.model.RoomOutline

/**
 * Room overview (DEV-01): the rooms of the active instance in FHEMWEB's
 * order, with FHEMWEB's room icons (DEV-13).
 */
@Composable
fun RoomsScreen(
    onOpenRoom: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoomsViewModel = hiltViewModel(),
) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val rooms = home?.rooms.orEmpty()
    when {
        rooms.isEmpty() && state != ConnectionState.Live -> LoadingState(stringResource(R.string.feature_rooms_loading), modifier)
        rooms.isEmpty() -> PlaceholderScreen(
            title = stringResource(R.string.feature_rooms_empty_title),
            description = stringResource(R.string.feature_rooms_empty_description),
            modifier = modifier,
        )
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            modifier = modifier,
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(rooms, key = { it.name }) { room -> RoomCard(room, onClick = { onOpenRoom(room.name) }) }
        }
    }
}

@Composable
private fun RoomCard(room: RoomOutline, onClick: () -> Unit) {
    Card(onClick = onClick, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            DeviceIcon(
                name = room.icon?.name,
                colorName = room.icon?.color,
                fallback = FhemSymbols.Room,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary,
                background = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    roomLabel(room.name),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val summary = buildList {
                    add(pluralStringResource(R.plurals.feature_rooms_devices, room.deviceCount, room.deviceCount))
                    if (room.charts.isNotEmpty()) {
                        add(pluralStringResource(R.plurals.feature_rooms_charts, room.charts.size, room.charts.size))
                    }
                }
                Text(
                    summary.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** FHEMWEB's "Unsorted" room in the app's language; other rooms keep their FHEM name. */
@Composable
fun roomLabel(name: String): String = when (name) {
    RoomOutline.UNSORTED -> stringResource(R.string.feature_rooms_unsorted)
    RoomOutline.HIDDEN -> stringResource(R.string.feature_rooms_hidden)
    else -> name
}
