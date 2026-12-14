package de.kail3.fhem.app.feature.instances

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kail3.fhem.app.core.designsystem.component.PlaceholderScreen
import de.kail3.fhem.app.core.model.Instance

@Composable
fun InstancesScreen(
    modifier: Modifier = Modifier,
    viewModel: InstancesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    InstancesContent(uiState = uiState, modifier = modifier)
}

@Composable
internal fun InstancesContent(
    uiState: InstancesUiState,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        InstancesUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is InstancesUiState.Loaded -> if (uiState.instances.isEmpty()) {
            PlaceholderScreen(
                title = stringResource(R.string.feature_instances_empty_title),
                description = stringResource(R.string.feature_instances_empty_description),
                modifier = modifier,
            )
        } else {
            InstanceList(uiState.instances, modifier)
        }
    }
}

@Composable
private fun InstanceList(instances: List<Instance>, modifier: Modifier) {
    LazyColumn(modifier = modifier.fillMaxSize()) {
        items(instances, key = { it.id.value }) { instance ->
            ListItem(
                supportingContent = { Text(instance.endpoints.firstOrNull()?.url.orEmpty()) },
            ) {
                Text(instance.name)
            }
        }
    }
}
