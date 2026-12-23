package io.github.kail3.fhemgo.feature.rooms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.device.CommandResult
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.data.instance.RoomColorStore
import io.github.kail3.fhemgo.core.designsystem.component.CommandFeedback
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.HomeStructure
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Rooms, groups and device rows of the active instance (DEV-01…05, DEV-07,
 * DEV-12, DEV-14). One instance serves the room overview and every room view.
 */
@HiltViewModel
class RoomsViewModel @Inject constructor(
    private val devices: DeviceRepository,
    private val roomColorStore: RoomColorStore,
) : ViewModel() {

    /** Null until the first structure arrives. */
    val home: StateFlow<HomeStructure?> = devices.observeHome()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** The devices by name, for the display names of a room's charts. */
    val outlines: StateFlow<Map<String, DeviceOutline>> = devices.observeStructure()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    /** ARGB colours the user gave rooms in the app, by room name (DEV-14). */
    val roomColors: StateFlow<Map<String, Long>> = roomColorStore.observeColors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

    val connectionState: StateFlow<ConnectionState> = devices.connectionState

    val pendingCommands: StateFlow<Map<String, DeviceCommand>> = devices.pendingCommands

    private val feedbackChannel = Channel<CommandFeedback>(Channel.BUFFERED)
    val feedback: Flow<CommandFeedback> = feedbackChannel.receiveAsFlow()

    fun presentation(name: String, room: String?): Flow<DevicePresentation?> = devices.observePresentation(name, room)

    /** Gives [room] the ARGB [color]; null returns it to the default. */
    fun setRoomColor(room: String, color: Long?) {
        viewModelScope.launch { roomColorStore.setColor(room, color) }
    }

    fun send(command: DeviceCommand) {
        viewModelScope.launch { devices.send(command).toFeedback()?.let { feedbackChannel.send(it) } }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

internal fun CommandResult.toFeedback(): CommandFeedback? = when (this) {
    CommandResult.Done -> null
    is CommandResult.Message -> CommandFeedback.Message(text)
    CommandResult.NotConnected -> CommandFeedback.NotConnected
    is CommandResult.Failed -> CommandFeedback.Failed
}
