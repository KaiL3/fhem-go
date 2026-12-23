package io.github.kail3.fhemgo.feature.instances

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.Instance

/**
 * Manage the instances: order, edit, delete, add (INS-03). As long as there
 * is no instance but the demo, it offers [onImport] of an export file (INS-08).
 */
@Composable
fun InstancesScreen(
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onOpen: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InstancesViewModel = hiltViewModel(),
) {
    val instances by viewModel.instances.collectAsStateWithLifecycle()
    val active by viewModel.activeInstance.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<Instance?>(null) }
    val list = instances ?: return
    val demoName = stringResource(R.string.feature_instances_demo_name)
    val demoDashboard = stringResource(R.string.feature_instances_demo_dashboard)
    val openDemo = {
        viewModel.openDemo(demoName, demoDashboard)
        onOpen()
    }

    Box(modifier.fillMaxSize()) {
        if (list.isEmpty()) {
            Welcome(onAdd, openDemo, onImport, Modifier.align(Alignment.Center))
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                itemsIndexed(list, key = { _, it -> it.id.value }) { index, instance ->
                    InstanceItem(
                        instance = instance,
                        isActive = instance.id == active?.id,
                        canMoveUp = index > 0,
                        canMoveDown = index < list.lastIndex,
                        onClick = {
                            viewModel.switchTo(instance.id)
                            onOpen()
                        },
                        onEdit = { onEdit(instance.id.value) },
                        onDelete = { deleting = instance },
                        onMove = { viewModel.move(instance.id, it) },
                    )
                }
                if (list.none { it.isDemo }) {
                    item(key = "demo") {
                        TextButton(onClick = openDemo, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(stringResource(R.string.feature_instances_demo))
                        }
                    }
                }
                if (list.all { it.isDemo }) {
                    item(key = "import") {
                        TextButton(onClick = onImport, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(stringResource(R.string.feature_instances_import))
                        }
                    }
                }
            }
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(FhemSymbols.Add, null) },
                text = { Text(stringResource(R.string.feature_instances_add)) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            )
        }
    }

    deleting?.let { instance ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.feature_instances_delete_title, instance.name)) },
            text = { Text(stringResource(R.string.feature_instances_delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(instance.id)
                    deleting = null
                }) { Text(stringResource(R.string.feature_instances_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.feature_instances_cancel)) } },
        )
    }
}

@Composable
private fun Welcome(onAdd: () -> Unit, onDemo: () -> Unit, onImport: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(FhemSymbols.Room, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.feature_instances_empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.feature_instances_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAdd) { Text(stringResource(R.string.feature_instances_add)) }
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(R.string.feature_instances_demo_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onDemo) { Text(stringResource(R.string.feature_instances_demo)) }
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(R.string.feature_instances_import_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onImport) { Text(stringResource(R.string.feature_instances_import)) }
    }
}

@Composable
private fun InstanceItem(
    instance: Instance,
    isActive: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    ListItem(
        supportingContent = { Text(instance.endpoints.minByOrNull { it.priority }?.url.orEmpty()) },
        leadingContent = { InstanceAvatar(instance) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isActive) Icon(FhemSymbols.Check, stringResource(R.string.feature_instances_active), tint = MaterialTheme.colorScheme.primary)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(FhemSymbols.MoreVert, stringResource(R.string.feature_instances_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_instances_edit)) },
                            leadingIcon = { Icon(FhemSymbols.Edit, null) },
                            onClick = { menu = false; onEdit() },
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.feature_instances_move_up)) },
                                leadingIcon = { Icon(FhemSymbols.ArrowUp, null) },
                                onClick = { menu = false; onMove(-1) },
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.feature_instances_move_down)) },
                                leadingIcon = { Icon(FhemSymbols.ArrowDown, null) },
                                onClick = { menu = false; onMove(1) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_instances_delete)) },
                            leadingIcon = { Icon(FhemSymbols.Delete, null) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) { Text(instance.name) }
}

@Composable
fun InstanceAvatar(instance: Instance, modifier: Modifier = Modifier) {
    InstanceAvatar(instance.name, instance.color, instance.icon, modifier)
}

/** Circle in the instance colour with its symbol, or the first letter of [name]. */
@Composable
fun InstanceAvatar(name: String, color: Long, icon: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(40.dp)
            .background(Color(color), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val symbol = instanceSymbol(icon)
        if (symbol != null) {
            Icon(symbol, contentDescription = null, tint = Color.White)
        } else {
            Text(name.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** The symbol of an [INSTANCE_ICONS] key; null for `letter` and unknown keys. */
private fun instanceSymbol(icon: String): ImageVector? = when (icon) {
    "home" -> FhemSymbols.Room
    "office" -> FhemSymbols.Building
    "holiday" -> FhemSymbols.Sun
    "garden" -> FhemSymbols.Tree
    else -> null
}

@Composable
internal fun instanceIconLabel(icon: String): String = stringResource(
    when (icon) {
        "home" -> R.string.feature_instances_icon_home
        "office" -> R.string.feature_instances_icon_office
        "holiday" -> R.string.feature_instances_icon_holiday
        "garden" -> R.string.feature_instances_icon_garden
        else -> R.string.feature_instances_icon_letter
    },
)

/**
 * Bottom sheet of the instance chip (docs/05-ui-ux.md, 5.3.2): switch with
 * one tap, or go to the management.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstanceSwitcherSheet(
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    viewModel: InstancesViewModel = hiltViewModel(),
) {
    val instances by viewModel.instances.collectAsStateWithLifecycle()
    val active by viewModel.activeInstance.collectAsStateWithLifecycle()
    val state by viewModel.connectionState.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                stringResource(R.string.feature_instances_switch_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            instances.orEmpty().forEach { instance ->
                val isActive = instance.id == active?.id
                ListItem(
                    supportingContent = {
                        Text(if (isActive) stateLabel(state) else hostOf(instance.endpoints.firstOrNull()?.url.orEmpty()))
                    },
                    leadingContent = { InstanceAvatar(instance) },
                    trailingContent = { if (isActive) Icon(FhemSymbols.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable {
                        viewModel.switchTo(instance.id)
                        onDismiss()
                    },
                ) { Text(instance.name) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ListItem(
                leadingContent = { Icon(FhemSymbols.Edit, null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onDismiss()
                        onManage()
                    },
            ) { Text(stringResource(R.string.feature_instances_manage)) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Short text for a connection state, as shown below the instance name (docs/05-ui-ux.md, 5.7). */
@Composable
fun stateLabel(state: ConnectionState): String = stringResource(
    when (state) {
        ConnectionState.Live -> R.string.feature_instances_state_live
        ConnectionState.Manual -> R.string.feature_instances_state_manual
        ConnectionState.SelectingEndpoint, ConnectionState.Authenticating, ConnectionState.ConnectingStream ->
            R.string.feature_instances_state_connecting
        ConnectionState.Syncing -> R.string.feature_instances_state_syncing
        ConnectionState.Reconnecting -> R.string.feature_instances_state_reconnecting
        ConnectionState.Offline -> R.string.feature_instances_state_offline
        ConnectionState.AuthFailed -> R.string.feature_instances_state_auth
        ConnectionState.CertificateUntrusted -> R.string.feature_instances_state_certificate
        ConnectionState.ConfigurationError -> R.string.feature_instances_state_configuration
        ConnectionState.Paused -> R.string.feature_instances_state_paused
    },
)
