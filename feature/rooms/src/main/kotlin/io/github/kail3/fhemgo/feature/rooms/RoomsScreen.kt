package io.github.kail3.fhemgo.feature.rooms

import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.component.LoadingState
import io.github.kail3.fhemgo.core.designsystem.component.PlaceholderScreen
import io.github.kail3.fhemgo.core.designsystem.icon.DeviceIcon
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.RoomOutline
import io.github.kail3.fhemgo.core.model.isConnected

/**
 * Room overview (DEV-01): the rooms of the active instance in FHEMWEB's
 * order, with FHEMWEB's room icons (DEV-13) and the colours the user gave
 * them by a long press (DEV-14).
 */
@Composable
fun RoomsScreen(
    onOpenRoom: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoomsViewModel = hiltViewModel(),
) {
    val home by viewModel.home.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    val colors by viewModel.roomColors.collectAsStateWithLifecycle()
    var colorRoom by rememberSaveable { mutableStateOf<String?>(null) }
    val rooms = home?.rooms.orEmpty()
    when {
        rooms.isEmpty() && !state.isConnected -> LoadingState(stringResource(R.string.feature_rooms_loading), modifier)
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
            items(rooms, key = { it.name }) { room ->
                RoomCard(
                    room = room,
                    color = colors[room.name],
                    onClick = { onOpenRoom(room.name) },
                    onLongClick = { colorRoom = room.name },
                )
            }
        }
    }
    colorRoom?.let { name ->
        RoomColorDialog(
            room = roomLabel(name),
            selected = colors[name],
            onSelect = { color ->
                viewModel.setRoomColor(name, color)
                colorRoom = null
            },
            onDismiss = { colorRoom = null },
        )
    }
}

@Composable
private fun RoomCard(room: RoomOutline, color: Long?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    val container = color?.let { scheme.roomContainer(Color(it)) } ?: scheme.surfaceContainerHighest
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = scheme.onSurface),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.feature_rooms_color_action),
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            DeviceIcon(
                name = room.icon?.name,
                colorName = room.icon?.color,
                fallback = FhemSymbols.Room,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = color?.let { scheme.roomAccent(Color(it)) } ?: scheme.primary,
                background = container,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    roomLabel(room.name),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val summary = room.cardCounts().map { (kind, count) ->
                    val plural = when (kind) {
                        RoomCount.Devices -> R.plurals.feature_rooms_devices
                        RoomCount.Charts -> R.plurals.feature_rooms_charts
                        RoomCount.System -> R.plurals.feature_rooms_system_devices
                    }
                    pluralStringResource(plural, count, count)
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

/** What a room card counts, in this order. */
internal enum class RoomCount { Devices, Charts, System }

/**
 * The counts on a room card (docs/05-ui-ux.md, 5.3.4): devices and charts; the
 * system devices only in a room without other devices, such as "Unsorted" with
 * `global` and the FHEMWEB instances, so its card does not read "0 devices".
 */
internal fun RoomOutline.cardCounts(): List<Pair<RoomCount, Int>> = buildList {
    if (deviceCount > 0) add(RoomCount.Devices to deviceCount)
    if (charts.isNotEmpty()) add(RoomCount.Charts to charts.size)
    if (deviceCount == 0 && system.isNotEmpty()) add(RoomCount.System to system.size)
    if (isEmpty()) add(RoomCount.Devices to 0)
}

/** FHEMWEB's "Unsorted" room in the app's language; other rooms keep their FHEM name. */
@Composable
fun roomLabel(name: String): String = when (name) {
    RoomOutline.UNSORTED -> stringResource(R.string.feature_rooms_unsorted)
    RoomOutline.HIDDEN -> stringResource(R.string.feature_rooms_hidden)
    else -> name
}
