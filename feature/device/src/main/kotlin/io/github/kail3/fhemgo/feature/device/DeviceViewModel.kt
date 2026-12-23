package io.github.kail3.fhemgo.feature.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.kail3.fhemgo.core.data.device.CommandResult
import io.github.kail3.fhemgo.core.data.device.DeviceRepository
import io.github.kail3.fhemgo.core.designsystem.component.CommandFeedback
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.SetCommand
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Device detail (DEV-06): live state, all set and get commands. */
@HiltViewModel
class DeviceViewModel @Inject constructor(
    private val devices: DeviceRepository,
) : ViewModel() {

    val connectionState: StateFlow<ConnectionState> = devices.connectionState

    val pendingCommands: StateFlow<Map<String, DeviceCommand>> = devices.pendingCommands

    private val feedbackChannel = Channel<CommandFeedback>(Channel.BUFFERED)
    val feedback: Flow<CommandFeedback> = feedbackChannel.receiveAsFlow()

    fun device(name: String): Flow<Device?> = devices.observeDevice(name)

    fun presentation(name: String, room: String?): Flow<DevicePresentation?> = devices.observePresentation(name, room)

    fun send(command: DeviceCommand) {
        viewModelScope.launch { devices.send(command).toFeedback()?.let { feedbackChannel.send(it) } }
    }

    /** Shows [feedback] like the outcome of a command. */
    fun report(feedback: CommandFeedback) {
        feedbackChannel.trySend(feedback)
    }

    suspend fun getCommands(device: String): List<SetCommand> = devices.getCommands(device)

    /** Runs a `get`; the answer, or why there is none, is returned for a dialog. */
    suspend fun get(device: String, command: String, argument: String): GetAnswer {
        val arguments = if (argument.isEmpty()) emptyArray() else arrayOf(argument)
        return when (val result = devices.get(device, command, *arguments)) {
            is CommandResult.Message -> GetAnswer.Text(result.text)
            CommandResult.Done -> GetAnswer.Text("")
            CommandResult.NotConnected -> GetAnswer.Problem(CommandFeedback.NotConnected)
            is CommandResult.Failed -> GetAnswer.Problem(CommandFeedback.Failed)
        }
    }
}

sealed interface GetAnswer {
    data class Text(val text: String) : GetAnswer

    data class Problem(val feedback: CommandFeedback) : GetAnswer
}

internal fun CommandResult.toFeedback(): CommandFeedback? = when (this) {
    CommandResult.Done -> null
    is CommandResult.Message -> CommandFeedback.Message(text)
    CommandResult.NotConnected -> CommandFeedback.NotConnected
    is CommandResult.Failed -> CommandFeedback.Failed
}
