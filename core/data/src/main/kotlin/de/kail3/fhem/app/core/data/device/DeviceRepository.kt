package de.kail3.fhem.app.core.data.device

import de.kail3.fhem.app.core.data.session.SessionManager
import de.kail3.fhem.app.core.fhem.FhemException
import de.kail3.fhem.app.core.fhem.FhemHttpClient
import de.kail3.fhem.app.core.fhem.session.NotConnectedException
import de.kail3.fhem.app.core.model.ConnectionState
import de.kail3.fhem.app.core.model.Device
import de.kail3.fhem.app.core.model.DeviceOutline
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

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

    /** Outlines of all devices by name; empty while no session is active. */
    fun observeStructure(): Flow<Map<String, DeviceOutline>>

    /** Live state of [name]; null while the device is unknown. */
    fun observeDevice(name: String): Flow<Device?>

    /** Sends `set <device> <command> <arguments>`. */
    suspend fun set(device: String, command: String, vararg arguments: String): CommandResult

    /** Sends `set <device> <value>` for a command without a name. */
    suspend fun setValue(device: String, value: String): CommandResult

    /** Sends `get <device> <command> <arguments>`; [CommandResult.Message] carries the answer. */
    suspend fun get(device: String, command: String, vararg arguments: String): CommandResult
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class SessionDeviceRepository @Inject constructor(
    private val sessions: SessionManager,
) : DeviceRepository {

    override val connectionState: StateFlow<ConnectionState> = sessions.connectionState

    override fun observeStructure(): Flow<Map<String, DeviceOutline>> =
        sessions.session.flatMapLatest { it?.devices?.structure ?: flowOf(emptyMap()) }

    override fun observeDevice(name: String): Flow<Device?> =
        sessions.session.flatMapLatest { session ->
            val store = session?.devices ?: return@flatMapLatest flowOf(null)
            // A structural change can replace the device's flow (deleted and defined
            // again), so the flow is looked up again on each one.
            store.structure
                .map { if (name in it) store.device(name) else null }
                .flatMapLatest { it ?: flowOf(null) }
        }.distinctUntilChanged()

    override suspend fun set(device: String, command: String, vararg arguments: String): CommandResult =
        command { it.set(device, command, *arguments) }

    override suspend fun setValue(device: String, value: String): CommandResult =
        command { it.setValue(device, value) }

    override suspend fun get(device: String, command: String, vararg arguments: String): CommandResult =
        command { it.get(device, command, *arguments).trim().ifEmpty { null } }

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
}
