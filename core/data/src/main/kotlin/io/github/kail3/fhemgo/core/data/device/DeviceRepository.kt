package io.github.kail3.fhemgo.core.data.device

import io.github.kail3.fhemgo.core.data.di.ApplicationScope
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.fhem.CommandBuilder
import io.github.kail3.fhemgo.core.fhem.FhemException
import io.github.kail3.fhemgo.core.fhem.FhemHttpClient
import io.github.kail3.fhemgo.core.fhem.WidgetSpecParser
import io.github.kail3.fhemgo.core.fhem.presentation.DevicePresentationResolver
import io.github.kail3.fhemgo.core.fhem.presentation.StructureBuilder
import io.github.kail3.fhemgo.core.fhem.session.FhemSession
import io.github.kail3.fhemgo.core.fhem.session.NotConnectedException
import io.github.kail3.fhemgo.core.model.ConnectionState
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.DeviceCommand
import io.github.kail3.fhemgo.core.model.DeviceOutline
import io.github.kail3.fhemgo.core.model.DevicePresentation
import io.github.kail3.fhemgo.core.model.HomeStructure
import io.github.kail3.fhemgo.core.model.SetCommand
import io.github.kail3.fhemgo.core.model.outline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** Outcome of a command. FHEM reports problems as text, not as status codes. */
sealed interface CommandResult {
    data object Done : CommandResult

    /** FHEM answered with text, e.g. an unknown argument; shown to the user as is. */
    data class Message(val text: String) : CommandResult

    data object NotConnected : CommandResult

    /** Network or protocol failure; the command may or may not have been executed. */
    data class Failed(val cause: Exception) : CommandResult
}

/**
 * Devices of the active instance (docs/03-architecture.md, 3.5): follows
 * instance switches, so screens do not need to know about sessions.
 */
interface DeviceRepository {

    val connectionState: StateFlow<ConnectionState>

    /**
     * Commands sent but not yet confirmed by an event, by device name
     * (docs/03-architecture.md, 3.7). An entry is removed when the device
     * changes, the command fails or after 10 s. Without an event stream
     * (manual mode), the device is read again to see the change.
     */
    val pendingCommands: StateFlow<Map<String, DeviceCommand>>

    /** Outlines of all devices by name; empty while no session is active. */
    fun observeStructure(): Flow<Map<String, DeviceOutline>>

    /** Rooms and groups as FHEMWEB shows them. */
    fun observeHome(): Flow<HomeStructure>

    /** Live state of [name]; null while the device is unknown. */
    fun observeDevice(name: String): Flow<Device?>

    /** How [name] appears in a row of [room]; null while the device is unknown. */
    fun observePresentation(name: String, room: String?): Flow<DevicePresentation?>

    /** Sends [command] and marks it pending until the device reports a change. */
    suspend fun send(command: DeviceCommand): CommandResult

    /**
     * Sends the `set` commands of [line], which the user wrote for a command
     * tile (DSH-01). They may address several devices, so none is marked
     * pending; [CommandResult.Failed] if the line holds anything but `set`.
     */
    suspend fun sendLine(line: String): CommandResult

    /** Sends `get <device> <command> <arguments>`; [CommandResult.Message] carries the answer. */
    suspend fun get(device: String, command: String, vararg arguments: String): CommandResult

    /** The `get` commands of [device] as FHEM lists them for `get <device> ?`. */
    suspend fun getCommands(device: String): List<SetCommand>
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SessionDeviceRepository @Inject constructor(
    private val sessions: SessionManager,
    private val settings: AppSettings,
    @param:ApplicationScope private val scope: CoroutineScope,
) : DeviceRepository {

    override val connectionState: StateFlow<ConnectionState> = sessions.connectionState

    private val pending = MutableStateFlow<Map<String, DeviceCommand>>(emptyMap())
    override val pendingCommands: StateFlow<Map<String, DeviceCommand>> = pending.asStateFlow()

    override fun observeStructure(): Flow<Map<String, DeviceOutline>> =
        sessions.session.flatMapLatest { it?.devices?.structure ?: flowOf(emptyMap()) }

    override fun observeHome(): Flow<HomeStructure> =
        sessions.session.flatMapLatest { session ->
            if (session == null) {
                flowOf(HomeStructure.EMPTY)
            } else {
                combine(session.devices.structure, webInstance(session), settings.showHiddenDevices) { structure, web, showHidden ->
                    StructureBuilder.build(structure.values, web?.outline(), showHidden)
                }
            }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override fun observeDevice(name: String): Flow<Device?> =
        sessions.session.flatMapLatest { session -> session?.let { deviceIn(it, name) } ?: flowOf(null) }
            .distinctUntilChanged()

    override fun observePresentation(name: String, room: String?): Flow<DevicePresentation?> =
        sessions.session.flatMapLatest { session ->
            if (session == null) {
                flowOf(null)
            } else {
                combine(
                    deviceIn(session, name),
                    webInstance(session),
                    settings.appStyleControls,
                ) { device, web, appStyle ->
                    device?.let { DevicePresentationResolver.resolve(it, room, web, appStyle) }
                }
            }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override suspend fun send(command: DeviceCommand): CommandResult {
        val before = observeDevice(command.device).first()
        pending.update { it + (command.device to command) }
        val result = command { client ->
            if (command.name.isEmpty()) {
                client.setValue(command.device, command.arguments.joinToString(" "))
            } else {
                client.set(command.device, command.name, *command.arguments.toTypedArray())
            }
        }
        if (result != CommandResult.Done) {
            clearPending(command)
            return result
        }
        scope.launch {
            withTimeoutOrNull(CONFIRMATION_TIMEOUT) {
                coroutineScope {
                    val reloads = launch { if (connectionState.value == ConnectionState.Manual) reloadUntilChanged(command.device) }
                    observeDevice(command.device).first { it != before }
                    reloads.cancel()
                }
            }
            clearPending(command)
        }
        return result
    }

    override suspend fun sendLine(line: String): CommandResult {
        var commands = emptyList<String>()
        val result = command { client ->
            commands = CommandBuilder.setCommands(line)
            client.execute(commands.joinToString("; ")).trim().ifEmpty { null }
        }
        if (result == CommandResult.Done && connectionState.value == ConnectionState.Manual) {
            val known = sessions.session.value?.devices?.structure?.value?.keys.orEmpty()
            for (device in addressedDevices(commands).filter { it in known }) {
                scope.launch { reloadUntilChanged(device) }
            }
        }
        return result
    }

    override suspend fun get(device: String, command: String, vararg arguments: String): CommandResult =
        command { it.get(device, command, *arguments).trim().ifEmpty { null } }

    override suspend fun getCommands(device: String): List<SetCommand> {
        val answer = command { it.execute(CommandBuilder.getChoices(device)) } as? CommandResult.Message
            ?: return emptyList()
        return WidgetSpecParser.parseChoices(answer.text)
    }

    /** Without events, reads [device] a few times after a command; observing it notices the change. */
    private suspend fun reloadUntilChanged(device: String) {
        for (wait in RELOAD_DELAYS) {
            delay(wait)
            val session = sessions.session.value ?: return
            try {
                session.reload(device)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The next attempt or the confirmation timeout settles it.
            }
        }
    }

    /** Only the command that is still pending is cleared; a newer one stays. */
    private fun clearPending(command: DeviceCommand) {
        pending.update { if (it[command.device] == command) it - command.device else it }
    }

    private fun deviceIn(session: FhemSession, name: String): Flow<Device?> {
        val store = session.devices
        // A structural change can replace the device's flow (deleted and defined
        // again), so the flow is looked up again on each one.
        return store.structure
            .map { if (name in it) store.device(name) else null }
            .distinctUntilChanged()
            .flatMapLatest { it ?: flowOf(null) }
    }

    /** The FHEMWEB device the app talks to; its attributes shape the presentation. */
    private fun webInstance(session: FhemSession): Flow<Device?> =
        combine(session.devices.structure, sessions.activeInstance) { structure, instance ->
            webInstanceOf(session, structure, instance?.fhemWebName)
        }.distinctUntilChanged()

    private suspend fun command(block: suspend (FhemHttpClient) -> String?): CommandResult {
        val session = sessions.session.value ?: return CommandResult.NotConnected
        return try {
            session.withConnection(block)?.let { CommandResult.Message(it) } ?: CommandResult.Done
        } catch (e: NotConnectedException) {
            CommandResult.NotConnected
        } catch (e: IOException) {
            CommandResult.Failed(e)
        } catch (e: FhemException) {
            CommandResult.Failed(e)
        } catch (e: IllegalArgumentException) {
            // CommandBuilder refused a name or value that could break the command.
            CommandResult.Failed(e)
        }
    }

    private companion object {
        val CONFIRMATION_TIMEOUT = 10.seconds

        /** Waits before each reload in manual mode: after 1, 3 and 6 s, within the timeout. */
        val RELOAD_DELAYS = listOf(1.seconds, 2.seconds, 3.seconds)
    }
}

/** True if [line] holds only `set` commands and can be sent with [DeviceRepository.sendLine]. */
fun isSetCommandLine(line: String): Boolean = runCatching { CommandBuilder.setCommands(line) }.isSuccess

/** The devices that `set` commands address by name; other devspecs, e.g. `room=Kitchen`, are not resolved. */
internal fun addressedDevices(commands: List<String>): Set<String> =
    commands.flatMapTo(LinkedHashSet()) { it.split(whitespace)[1].split(',') }

private val whitespace = Regex("\\s+")

/** The FHEMWEB device whose presentation the app follows (docs/03-architecture.md, 3.9). */
internal fun webInstanceOf(session: FhemSession, structure: Map<String, DeviceOutline>, configured: String?): Device? {
    val candidates = structure.values.filter { it.type == "FHEMWEB" }
        .mapNotNull { session.devices.device(it.name)?.value }
    return StructureBuilder.findWebInstance(
        candidates = candidates,
        configured = configured,
        csrfToken = session.csrfToken,
        port = session.endpoint.value?.baseUrl?.port,
    )
}
