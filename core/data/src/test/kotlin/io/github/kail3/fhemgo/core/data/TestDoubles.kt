package io.github.kail3.fhemgo.core.data

import io.github.kail3.fhemgo.core.data.cache.CachedDevices
import io.github.kail3.fhemgo.core.data.cache.DeviceCache
import io.github.kail3.fhemgo.core.data.credential.CredentialStore
import io.github.kail3.fhemgo.core.data.database.CredentialDao
import io.github.kail3.fhemgo.core.data.database.CredentialEntity
import io.github.kail3.fhemgo.core.data.instance.ActiveInstanceStore
import io.github.kail3.fhemgo.core.data.instance.InstanceRepository
import io.github.kail3.fhemgo.core.data.session.LocalNetworkAccess
import io.github.kail3.fhemgo.core.data.session.NetworkMonitor
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import io.github.kail3.fhemgo.core.model.Device
import io.github.kail3.fhemgo.core.model.Endpoint
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import io.github.kail3.fhemgo.core.security.CredentialVault
import io.github.kail3.fhemgo.core.security.EncryptedSecret
import io.github.kail3.fhemgo.core.security.SecretUnavailableException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun testInstance(id: String, url: String, username: String? = null) = Instance(
    id = InstanceId(id),
    name = "Instance $id",
    color = 0xFF2196F3,
    icon = "home",
    endpoints = listOf(Endpoint(url = url, priority = 0)),
    username = username,
    fhemWebName = null,
)

class FakeInstanceRepository(vararg initial: Instance) : InstanceRepository {
    val instances = MutableStateFlow(initial.toList())

    override fun observeInstances(): Flow<List<Instance>> = instances

    override suspend fun save(instance: Instance, sortOrder: Int) {
        instances.update { list -> list.filterNot { it.id == instance.id } + instance }
    }

    override suspend fun delete(id: InstanceId) {
        instances.update { list -> list.filterNot { it.id == id } }
    }
}

class FakeActiveInstanceStore : ActiveInstanceStore {
    private val current = MutableStateFlow<InstanceId?>(null)
    override val activeId: StateFlow<InstanceId?> = current.asStateFlow()

    override fun setActive(id: InstanceId) {
        current.value = id
    }
}

/** Keeps passwords in plain memory; enough to test what uses the store. */
class FakeCredentialStore : CredentialStore {
    private val passwords = ConcurrentHashMap<InstanceId, String>()
    private val revisions = MutableStateFlow<Map<InstanceId, Int>>(emptyMap())

    override suspend fun savePassword(instance: InstanceId, password: CharArray) {
        passwords[instance] = String(password)
        changed(instance)
    }

    override suspend fun loadPassword(instance: InstanceId): CharArray? = passwords[instance]?.toCharArray()

    override suspend fun deletePassword(instance: InstanceId) {
        passwords.remove(instance)
        changed(instance)
    }

    override suspend fun deleteAll(instance: InstanceId) = deletePassword(instance)

    override fun revision(instance: InstanceId): Flow<Int> = revisions.map { it[instance] ?: 0 }.distinctUntilChanged()

    private fun changed(instance: InstanceId) = revisions.update { it + (instance to (it[instance] ?: 0) + 1) }
}

class FakeNetworkMonitor : NetworkMonitor {
    val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val defaultNetworkChanges: Flow<Unit> = changes
    override val unmetered = MutableStateFlow(true)
}

/** Keeps [localHosts] out of reach while [blocked] is true, like Android without the permission. */
class FakeLocalNetworkAccess(
    blocked: Boolean = false,
    private val localHosts: Set<String> = emptySet(),
) : LocalNetworkAccess {
    override val blocked = MutableStateFlow(blocked)

    /** How often the app read the permission again. */
    @Volatile
    var refreshes = 0
        private set

    override fun refresh() {
        refreshes++
    }

    override suspend fun blocks(host: String): Boolean = blocked.value && host in localHosts
}

class InMemoryCredentialDao : CredentialDao {
    val rows = ConcurrentHashMap<Pair<String, String>, CredentialEntity>()

    override suspend fun find(instanceId: String, purpose: String): CredentialEntity? = rows[instanceId to purpose]

    override suspend fun upsert(credential: CredentialEntity) {
        rows[credential.instanceId to credential.purpose] = credential
    }

    override suspend fun delete(instanceId: String, purpose: String) {
        rows.remove(instanceId to purpose)
    }

    override suspend fun deleteAll(instanceId: String) {
        rows.keys.removeIf { it.first == instanceId }
    }
}

/** AES-GCM like the Keystore vault, with a key in memory; [dropKey] simulates a lost key. */
class SoftwareCredentialVault : CredentialVault {
    private var key: SecretKey? = newKey()

    fun dropKey() {
        key = null
    }

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): EncryptedSecret {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key ?: newKey().also { key = it })
        cipher.updateAAD(associatedData)
        return EncryptedSecret(cipher.doFinal(plaintext), cipher.iv, KEY_ALIAS)
    }

    override fun decrypt(secret: EncryptedSecret, associatedData: ByteArray): ByteArray {
        val current = key ?: throw SecretUnavailableException("key lost")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, current, GCMParameterSpec(128, secret.iv))
        cipher.updateAAD(associatedData)
        return try {
            cipher.doFinal(secret.ciphertext)
        } catch (e: AEADBadTagException) {
            throw SecretUnavailableException("tag mismatch", e)
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_ALIAS = "test"

        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}

class FakeDeviceCache : DeviceCache {
    val devices = ConcurrentHashMap<InstanceId, Map<String, Device>>()
    val confirmedAt = ConcurrentHashMap<InstanceId, Instant>()

    override suspend fun load(id: InstanceId): CachedDevices? =
        devices[id]?.let { CachedDevices(it.values.toList(), confirmedAt[id]) }

    override suspend fun write(id: InstanceId, changed: Collection<Device>, removed: Collection<String>, confirmedAt: Instant?) {
        devices.compute(id) { _, old -> old.orEmpty() - removed.toSet() + changed.associateBy { it.name } }
        confirmedAt?.let { this.confirmedAt[id] = it }
    }

    override suspend fun clear(id: InstanceId) {
        devices.remove(id)
        confirmedAt.remove(id)
    }
}

class FakeAppSettings : AppSettings {
    override val showHiddenDevices = MutableStateFlow(false)
    override val appStyleControls = MutableStateFlow(false)
    override val dynamicColor = MutableStateFlow(true)
    override val chartAxisPanels = MutableStateFlow(false)
    override val connectionMode = MutableStateFlow(ConnectionMode.Live)

    override fun setShowHiddenDevices(show: Boolean) {
        showHiddenDevices.value = show
    }

    override fun setAppStyleControls(enabled: Boolean) {
        appStyleControls.value = enabled
    }

    override fun setDynamicColor(enabled: Boolean) {
        dynamicColor.value = enabled
    }

    override fun setChartAxisPanels(enabled: Boolean) {
        chartAxisPanels.value = enabled
    }

    override fun setConnectionMode(mode: ConnectionMode) {
        connectionMode.value = mode
    }
}
