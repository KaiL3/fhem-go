package de.kail3.fhem.app.feature.instances

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.kail3.fhem.app.core.data.instance.InstanceRepository
import de.kail3.fhem.app.core.model.Instance
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface InstancesUiState {
    data object Loading : InstancesUiState

    data class Loaded(val instances: List<Instance>) : InstancesUiState
}

/** Lists the configured instances; the setup wizard follows in phase 1. */
@HiltViewModel
class InstancesViewModel @Inject constructor(
    repository: InstanceRepository,
) : ViewModel() {

    val uiState: StateFlow<InstancesUiState> = repository.observeInstances()
        .map { InstancesUiState.Loaded(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = InstancesUiState.Loading,
        )

    private companion object {
        /** Keeps the flow alive across configuration changes. */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
