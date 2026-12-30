package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.designsystem.R
import io.github.kail3.fhemgo.core.designsystem.component.LocalDataStale
import io.github.kail3.fhemgo.core.designsystem.component.STALE_ALPHA
import io.github.kail3.fhemgo.core.designsystem.icon.DeviceIcon
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction

/** Height of a 1×1 tile, so that tiles next to each other line up; larger fonts make it grow. */
val DEVICE_TILE_MIN_HEIGHT = 120.dp

/**
 * A device as a compact 1×1 tile of a dashboard (docs/05-ui-ux.md, 5.3.3):
 * state icon, name, room and the first line of the state, for a thermostat
 * followed by its target. A tap runs
 * FHEMWEB's icon command, like a tap on the icon of a [DeviceRow]; where
 * there is none, or while not connected, it opens the device detail. A long
 * press always opens the detail. Dragging across the tile of a dimmer dims it
 * ([LevelControl]).
 *
 * @param room the room shown below the name; null shows none.
 * @param pendingCommand the command sent to the device that it has not confirmed yet.
 * @param enabled false while not connected: commands are not queued (docs/05-ui-ux.md, 5.7).
 */
@Composable
fun DeviceTile(
    presentation: DevicePresentation,
    room: String?,
    pendingCommand: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pending = pendingCommand != null
    val colors = MaterialTheme.colorScheme
    val container = if (presentation.isActive) colors.primaryContainer else colors.surfaceContainer
    val content = if (presentation.isActive) colors.onPrimaryContainer else colors.onSurface
    val command = (presentation.iconAction as? IconAction.Send)?.command?.takeIf { enabled }
    val openLabel = stringResource(R.string.designsystem_open_details)
    val clickLabel = command?.let { stringResource(R.string.designsystem_tile_send, readableCommand(it.text)) }
        ?: openLabel
    val pendingText = stringResource(R.string.designsystem_pending)
    val staleText = stringResource(R.string.designsystem_stale)
    val stale = LocalDataStale.current
    val shape = MaterialTheme.shapes.extraLarge
    val fillColor = content.copy(alpha = LEVEL_FILL_ALPHA)
    val level = rememberLevelControl(presentation, pendingCommand, enabled, fillColor, onCommand)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        border = pendingBorder(pending, if (presentation.isActive) content else colors.primary),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (stale) STALE_ALPHA else 1f)
            .clip(shape)
            .combinedClickable(
                onClickLabel = clickLabel,
                onLongClickLabel = openLabel,
                onLongClick = onOpen,
                onClick = { if (command != null) onCommand(command) else onOpen() },
            )
            .semantics {
                when {
                    pending -> stateDescription = pendingText
                    stale -> stateDescription = staleText
                }
                level?.semantics(this)
            },
    ) {
        Column(
            (level?.modifier ?: Modifier)
                .fillMaxWidth()
                .heightIn(min = DEVICE_TILE_MIN_HEIGHT)
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(colors.surface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    DeviceIcon(
                        name = presentation.stateIcon?.name,
                        colorName = presentation.stateIcon?.color,
                        fallback = FhemSymbols.forTile(presentation.tileType),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = colors.onSurface,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        presentation.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (room != null) {
                        Text(
                            room,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalContentColor.current.copy(alpha = SECONDARY_ALPHA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(Modifier.padding(top = 8.dp)) {
                val state = level?.text ?: presentation.stateLines.firstOrNull().orEmpty()
                Text(
                    state,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                )
                presentation.target?.let { target ->
                    val value = pendingCommand.valueFor(target) ?: target.value
                    // A state with several values usually names the target itself.
                    if (!value.isNullOrBlank() && NUMBER.findAll(state).count() <= 1) {
                        val description = stringResource(R.string.designsystem_target_value, value)
                        Text(
                            "→ $value",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalContentColor.current.copy(alpha = SECONDARY_ALPHA),
                            maxLines = 1,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .alignByBaseline()
                                .semantics { contentDescription = description },
                        )
                    }
                }
            }
        }
    }
}

private const val SECONDARY_ALPHA = 0.75f
private val NUMBER = Regex("""\d+(?:[.,]\d+)?""")
