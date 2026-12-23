package io.github.kail3.fhemgo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.R
import io.github.kail3.fhemgo.core.data.session.ConnectionProblem
import io.github.kail3.fhemgo.core.designsystem.icon.FhemIcons
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.displayName
import io.github.kail3.fhemgo.feature.instances.InstanceAvatar
import io.github.kail3.fhemgo.feature.instances.LocalNetworkRequest
import io.github.kail3.fhemgo.feature.instances.localNetworkActionLabel
import io.github.kail3.fhemgo.feature.instances.problemText
import io.github.kail3.fhemgo.feature.instances.stateLabel
import io.github.kail3.fhemgo.feature.rooms.roomLabel
import io.github.kail3.fhemgo.navigation.Screen
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppTopBar(
    screen: Screen,
    outlines: Map<String, DeviceOutline>,
    instance: Instance?,
    state: ConnectionState,
    asOf: Instant?,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onOpenSwitcher: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddToDashboard: (String) -> Unit,
    refresh: Refresh?,
) {
    TopAppBar(
        title = {
            when {
                screen is Screen.TopLevel && instance != null -> InstanceChip(instance, state, asOf, onOpenSwitcher)
                screen is Screen.TopLevel -> Text(stringResource(R.string.app_name))
                else -> Text(titleOf(screen, outlines), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            if (canGoBack) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(FhemIcons.Back), contentDescription = stringResource(R.string.action_back))
                }
            }
        },
        actions = {
            // Also for devices without pull gestures, and for TalkBack (docs/05-ui-ux.md, 5.7).
            if (refresh != null) {
                IconButton(onClick = refresh.onRefresh, enabled = !refresh.refreshing) {
                    Icon(FhemSymbols.Refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            }
            // DSH-04: the long press of the room view, for a device opened from elsewhere.
            if (screen is Screen.Device) {
                IconButton(onClick = { onAddToDashboard(screen.name) }) {
                    Icon(
                        FhemSymbols.DashboardAdd,
                        contentDescription = stringResource(R.string.action_add_to_dashboard),
                    )
                }
            }
            if (screen is Screen.TopLevel) {
                IconButton(onClick = onOpenSettings) {
                    Icon(painterResource(FhemIcons.Settings), contentDescription = stringResource(R.string.nav_settings))
                }
            }
        },
    )
}

/** Devices and charts show their display name (`alias_<room>` › `alias` › name), as FHEMWEB does. */
@Composable
private fun titleOf(screen: Screen, outlines: Map<String, DeviceOutline>): String = when (screen) {
    is Screen.Room -> roomLabel(screen.name)
    is Screen.Device -> outlines[screen.name]?.displayName(screen.room) ?: screen.name
    is Screen.Chart -> outlines[screen.name]?.displayName(null) ?: screen.name
    Screen.Instances -> stringResource(R.string.nav_instances)
    is Screen.InstanceEditor -> stringResource(if (screen.id == null) R.string.instance_add else R.string.instance_edit)
    Screen.Settings -> stringResource(R.string.nav_settings)
    Screen.Home -> stringResource(R.string.nav_home)
    Screen.Rooms -> stringResource(R.string.nav_rooms)
    Screen.Charts -> stringResource(R.string.nav_charts)
}

/** Refreshing in manual mode: what the button does and whether a load is on its way. */
internal class Refresh(val refreshing: Boolean, val onRefresh: () -> Unit)

/** The active instance with its connection state; opens the switcher (docs/05-ui-ux.md, 5.3.2). */
@Composable
private fun InstanceChip(instance: Instance, state: ConnectionState, asOf: Instant?, onClick: () -> Unit) {
    val switchLabel = stringResource(R.string.instance_switch)
    Row(
        Modifier
            .clickable(onClickLabel = switchLabel, role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InstanceAvatar(instance, Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(instance.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .background(stateColor(state), CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (state == ConnectionState.Manual && asOf != null) {
                        stringResource(R.string.state_manual_as_of, asOfText(asOf))
                    } else {
                        stateLabel(state)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        Icon(FhemSymbols.ExpandMore, contentDescription = null, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun stateColor(state: ConnectionState): Color = when (state) {
    ConnectionState.Live -> LIVE_GREEN
    ConnectionState.Offline, ConnectionState.AuthFailed, ConnectionState.CertificateUntrusted,
    ConnectionState.ConfigurationError,
    -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.outline
}

private val LIVE_GREEN = Color(0xFF2E9E5B)

/**
 * Shown while the connection is lost or needs attention (docs/05-ui-ux.md,
 * 5.7): what happened and the one action that helps. If Android keeps the
 * app out of the local network, that is to allow the access.
 */
@Composable
internal fun ConnectionBanner(
    state: ConnectionState,
    problem: ConnectionProblem?,
    asOf: Instant?,
    localNetwork: LocalNetworkRequest,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
) {
    val retry = state == ConnectionState.Offline || state == ConnectionState.Reconnecting
    val edit = state == ConnectionState.AuthFailed || state == ConnectionState.ConfigurationError ||
        state == ConnectionState.CertificateUntrusted
    AnimatedVisibility(visible = retry || edit) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (retry) FhemSymbols.Offline else FhemSymbols.Warning, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stateLabel(state), style = MaterialTheme.typography.bodyMedium)
                    if (problem != null && state != ConnectionState.Reconnecting) {
                        Text(problemText(problem), style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    if (asOf != null) {
                        Text(stringResource(R.string.banner_as_of, asOfText(asOf)), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (retry && problem?.kind == ConnectionProblem.Kind.LocalNetworkBlocked) {
                    TextButton(onClick = localNetwork::ask) {
                        Text(stringResource(localNetworkActionLabel(localNetwork.opensSettings)))
                    }
                } else if (retry) {
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.banner_retry)) }
                } else {
                    TextButton(onClick = onEdit) { Text(stringResource(R.string.banner_edit)) }
                }
            }
        }
    }
}

/** Time of day for today, otherwise date and time (docs/03-architecture.md, 3.6: "As of 10:32"). */
@Composable
private fun asOfText(time: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    val zone = ZoneId.systemDefault()
    val today = time.atZone(zone).toLocalDate() == LocalDate.now(zone)
    val formatter = if (today) DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) else DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    return formatter.withLocale(locale).withZone(zone).format(time)
}
