package io.github.kail3.fhemgo.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.displayName

/**
 * Puts [device] on dashboards of the active instance (DSH-04,
 * docs/05-ui-ux.md 5.3.3): one row with a check box per dashboard, which adds
 * the device at the end or takes it off, and *New dashboard…*, which creates
 * one with the device on it. The sheet stays open, so that the device can go
 * on several dashboards. The room view opens it on a long press, the device
 * detail from its title bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToDashboardSheet(
    device: String,
    onDismiss: () -> Unit,
    viewModel: AddToDashboardViewModel = hiltViewModel(),
) {
    val dashboards by viewModel.dashboards.collectAsStateWithLifecycle()
    val outlines by viewModel.outlines.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val list = dashboards.orEmpty()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                stringResource(R.string.feature_dashboard_add_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                outlines[device]?.displayName(null) ?: device,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            )
            for (dashboard in list) {
                val added = dashboard.tilesOf(device).isNotEmpty()
                ListItem(
                    leadingContent = { Checkbox(checked = added, onCheckedChange = null) },
                    supportingContent = if (dashboard.isStart) {
                        { Text(stringResource(R.string.feature_dashboard_start_page)) }
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = added, role = Role.Checkbox) { viewModel.toggle(dashboard.id, device) },
                ) { Text(dashboard.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (list.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
            ListItem(
                leadingContent = { Icon(FhemSymbols.Add, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { creating = true },
            ) { Text(stringResource(R.string.feature_dashboard_new)) }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (creating) {
        DashboardNameDialog(
            title = stringResource(R.string.feature_dashboard_new_title),
            // The first dashboard gets the usual name; the user can type another.
            initial = if (list.isEmpty()) stringResource(R.string.feature_dashboard_default_name) else "",
            confirmLabel = stringResource(R.string.feature_dashboard_create_confirm),
            onConfirm = {
                creating = false
                viewModel.createWith(it, device)
            },
            onDismiss = { creating = false },
        )
    }
}
