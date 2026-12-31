package io.github.kail3.fhemgo.feature.dashboard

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.charts.ChartKey
import io.github.kail3.fhemgo.core.charts.FhemChart
import io.github.kail3.fhemgo.core.charts.rememberFhemChartState
import io.github.kail3.fhemgo.core.data.chart.ChartResult
import io.github.kail3.fhemgo.core.designsystem.component.LocalDataStale
import io.github.kail3.fhemgo.core.designsystem.component.STALE_ALPHA
import io.github.kail3.fhemgo.core.designsystem.device.DEVICE_TILE_MIN_HEIGHT
import io.github.kail3.fhemgo.core.designsystem.device.DeviceTile
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.Reading
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.kail3.fhemgo.core.designsystem.R as DesignR

/** A single reading of a device, its value shown large; a tap opens the device (DSH-01). */
@Composable
internal fun ReadingTile(deviceName: String, reading: Reading, onOpen: () -> Unit) {
    val stale = LocalDataStale.current
    val staleText = stringResource(DesignR.string.designsystem_stale)
    val openLabel = stringResource(DesignR.string.designsystem_open_details)
    TileCard(onClick = onOpen, clickLabel = openLabel, state = staleText.takeIf { stale }) {
        Column(Modifier.tileContent(DEVICE_TILE_MIN_HEIGHT), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                TileTitle(deviceName)
                TileDetail(reading.name)
            }
            Column(Modifier.padding(top = 8.dp)) {
                Text(
                    reading.value.lineSequence().first(),
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                reading.time?.let { TileDetail(tileTime(it)) }
            }
        }
    }
}

/**
 * A plot in its own time range (DSH-01), one or two rows high. It takes no
 * gestures of its own: a tap opens the chart with its zoom and crosshair.
 */
@Composable
internal fun ChartTile(name: String, size: TileSize, result: ChartResult?, onOpen: () -> Unit) {
    val stale = LocalDataStale.current
    val staleText = stringResource(DesignR.string.designsystem_stale)
    val openLabel = stringResource(R.string.feature_dashboard_open_chart)
    TileCard(onClick = onOpen, clickLabel = openLabel, state = staleText.takeIf { stale }) {
        val plotHeight = if (size == TileSize.Large) LARGE_PLOT_HEIGHT else WIDE_PLOT_HEIGHT
        // Nearly its full height from the start, so that the grid does not jump when the data arrives.
        Column(Modifier.tileContent(plotHeight + PLOT_FRAME_HEIGHT)) {
            val data = (result as? ChartResult.Success)?.data
            TileTitle(data?.title ?: name)
            when (result) {
                null -> Unit
                is ChartResult.Success -> {
                    FhemChart(
                        data = result.data,
                        hidden = emptySet(),
                        state = rememberFhemChartState(result.data),
                        panelHeight = plotHeight,
                        interactive = false,
                    )
                    // One line needs no key: the title names it.
                    if (result.data.definition.lines.size > 1) ChartKey(result.data)
                }
                is ChartResult.Unsupported -> TileDetail(stringResource(R.string.feature_dashboard_chart_unsupported))
                else -> TileDetail(stringResource(R.string.feature_dashboard_chart_failed))
            }
        }
    }
}

/** Where a command tile is with sending its command. */
internal enum class CommandProgress { Idle, Sending, Sent }

/**
 * A command the user defined, e.g. a scene (DSH-01): a tap sends it, after a
 * question if the user wants one. Without a connection it does not react;
 * commands are not queued (docs/05-ui-ux.md, 5.7).
 */
@Composable
internal fun CommandTile(
    content: TileContent.Command,
    progress: CommandProgress,
    enabled: Boolean,
    onSend: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val sendLabel = stringResource(DesignR.string.designsystem_send)
    val state = when (progress) {
        CommandProgress.Idle -> null
        CommandProgress.Sending -> stringResource(R.string.feature_dashboard_command_sending)
        CommandProgress.Sent -> stringResource(R.string.feature_dashboard_command_sent)
    }
    TileCard(
        onClick = { if (content.confirm) asking = true else onSend() },
        clickLabel = sendLabel,
        state = state,
        enabled = enabled && progress != CommandProgress.Sending,
    ) {
        Column(Modifier.tileContent(DEVICE_TILE_MIN_HEIGHT), verticalArrangement = Arrangement.SpaceBetween) {
            when (progress) {
                CommandProgress.Idle -> Icon(FhemSymbols.Play, contentDescription = null, Modifier.size(ICON_SIZE))
                CommandProgress.Sending -> CircularProgressIndicator(Modifier.size(ICON_SIZE), strokeWidth = 3.dp)
                CommandProgress.Sent -> Icon(FhemSymbols.Check, contentDescription = null, Modifier.size(ICON_SIZE))
            }
            Box(Modifier.padding(top = 8.dp)) {
                TileTitle(content.title, maxLines = 3)
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            // Without a name, the question itself says it all.
            title = content.label.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
            text = { Text(stringResource(R.string.feature_dashboard_command_question, content.command)) },
            confirmButton = {
                TextButton(
                    // The connection can be lost while the question is open.
                    enabled = enabled,
                    onClick = {
                        asking = false
                        onSend()
                    },
                ) { Text(sendLabel) }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) { Text(stringResource(DesignR.string.designsystem_cancel)) }
            },
        )
    }
}

/** What a tile refers to is not in FHEM (any more), e.g. after a rename: the tile says so and offers to remove it. */
@Composable
internal fun MissingTile(label: String, onRemove: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DEVICE_TILE_MIN_HEIGHT),
    ) {
        Column(Modifier.padding(start = 12.dp, top = 12.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FhemSymbols.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                TileTitle(label)
            }
            Text(
                stringResource(R.string.feature_dashboard_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, end = 8.dp),
            )
            TextButton(onClick = onRemove, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.feature_dashboard_remove))
            }
        }
    }
}

@Composable
private fun TileCard(
    onClick: () -> Unit,
    clickLabel: String,
    state: String?,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = colors.surfaceContainer,
            contentColor = colors.onSurface,
            disabledContainerColor = colors.surfaceContainer,
            disabledContentColor = colors.onSurface,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (LocalDataStale.current) STALE_ALPHA else 1f)
            .semantics {
                if (state != null) stateDescription = state
                // Names the action for TalkBack; the card itself handles the tap.
                onClick(clickLabel, action = null)
            },
    ) { content() }
}

@Composable
private fun TileTitle(text: String, maxLines: Int = 2) {
    Text(text, style = MaterialTheme.typography.titleSmall, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun TileDetail(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The inside of a tile; [minHeight] includes its padding, as in [DeviceTile]. */
private fun Modifier.tileContent(minHeight: Dp): Modifier = this
    .fillMaxWidth()
    .heightIn(min = minHeight)
    .padding(12.dp)

/** The time of a reading of [today], otherwise its date, both short. */
internal fun tileTime(time: LocalDateTime, today: LocalDate = LocalDate.now()): String =
    if (time.toLocalDate() == today) {
        time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    } else {
        time.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))
    }

private val ICON_SIZE = 24.dp
private val WIDE_PLOT_HEIGHT = 88.dp
private val LARGE_PLOT_HEIGHT = 208.dp

/** Title, axis titles, time axis and key around the plot. */
private val PLOT_FRAME_HEIGHT = 124.dp
