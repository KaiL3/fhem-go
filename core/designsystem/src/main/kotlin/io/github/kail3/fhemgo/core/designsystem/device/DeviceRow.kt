package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import io.github.kail3.fhemgo.core.model.Control
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.IconAction

/**
 * A device as a row of the room view (docs/05-ui-ux.md, 5.6): state icon
 * (tap = FHEMWEB's icon command), name, state, the title controls (target
 * temperature, on/off switch or shutter keys) at the end of the title line and the other
 * controls from `webCmd` below. A tap on the row opens the device detail.
 *
 * @param onOpen opens the device detail; null where the row is the detail's header.
 * @param onLongClick runs on a long press on the row, e.g. "Add to dashboard" (DSH-04); null for none.
 * @param longClickLabel what [onLongClick] does, for TalkBack.
 * @param pendingCommand the command sent to the device that it has not confirmed yet.
 * @param enabled false while not connected: commands are not queued (docs/05-ui-ux.md, 5.7).
 */
@Composable
fun DeviceRow(
    presentation: DevicePresentation,
    pendingCommand: DeviceCommand?,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
) {
    val pending = pendingCommand != null
    val colors = MaterialTheme.colorScheme
    val container = if (presentation.isActive) colors.primaryContainer else colors.surfaceContainer
    val content = if (presentation.isActive) colors.onPrimaryContainer else colors.onSurface
    val tileColors = if (presentation.isActive) TileColors(container, content) else null
    val border = pendingBorder(pending, if (presentation.isActive) content else colors.primary)
    val pendingText = stringResource(R.string.designsystem_pending)
    val staleText = stringResource(R.string.designsystem_stale)
    val openLabel = stringResource(R.string.designsystem_open_details)
    val stale = LocalDataStale.current
    val shape = MaterialTheme.shapes.extraLarge
    val cardModifier = modifier
        .fillMaxWidth()
        .alpha(if (stale) STALE_ALPHA else 1f)
        .then(
            if (onOpen != null) {
                Modifier
                    .clip(shape)
                    .combinedClickable(
                        role = Role.Button,
                        onClickLabel = openLabel,
                        onLongClickLabel = longClickLabel,
                        onLongClick = onLongClick,
                        onClick = onOpen,
                    )
            } else {
                Modifier
            },
        )
        .semantics {
            when {
                pending -> stateDescription = pendingText
                stale -> stateDescription = staleText
            }
        }
    val cardColors = CardDefaults.cardColors(containerColor = container, contentColor = content)
    Card(modifier = cardModifier, shape = shape, colors = cardColors, border = border) {
        CompositionLocalProvider(LocalTileColors provides tileColors) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StateIconButton(presentation, enabled, onCommand, onOpen ?: {})
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            presentation.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // All lines, as FHEMWEB shows them.
                        for (line in presentation.stateLines) {
                            Text(line, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (presentation.titleControls.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (control in presentation.titleControls) {
                                InlineControl(
                                    control = control,
                                    pending = pendingCommand,
                                    enabled = enabled,
                                    onCommand = onCommand,
                                    // A switch has no text of its own: TalkBack names the device.
                                    modifier = if (control is Control.Toggle) {
                                        Modifier.semantics { contentDescription = presentation.displayName }
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                        }
                    }
                }
                if (presentation.controlRows.isNotEmpty()) {
                    ControlRows(presentation.controlRows, enabled, onCommand, pending = pendingCommand)
                }
            }
        }
    }
}

/** Pulsing border of a tile whose command the device has not confirmed yet (DEV-07); null otherwise. */
@Composable
internal fun pendingBorder(pending: Boolean, color: Color): BorderStroke? {
    if (!pending) return null
    val alpha by rememberInfiniteTransition(label = "pending").animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pendingAlpha",
    )
    return BorderStroke(2.dp, color.copy(alpha = alpha))
}

@Composable
private fun StateIconButton(
    presentation: DevicePresentation,
    enabled: Boolean,
    onCommand: (DeviceCommand) -> Unit,
    onOpen: () -> Unit,
) {
    val action = presentation.iconAction
    val description = presentation.stateLines.firstOrNull() ?: presentation.displayName
    val colors = MaterialTheme.colorScheme
    FilledTonalIconButton(
        onClick = {
            when (action) {
                is IconAction.Send -> onCommand(action.command)
                IconAction.ShowCommands -> onOpen()
                IconAction.None -> Unit
            }
        },
        enabled = enabled && action != IconAction.None,
        modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = colors.surface,
            disabledContainerColor = colors.surface,
            disabledContentColor = colors.onSurfaceVariant,
        ),
    ) {
        DeviceIcon(
            name = presentation.stateIcon?.name,
            colorName = presentation.stateIcon?.color,
            fallback = FhemSymbols.forTile(presentation.tileType),
            contentDescription = description,
            modifier = Modifier.size(28.dp),
        )
    }
}
