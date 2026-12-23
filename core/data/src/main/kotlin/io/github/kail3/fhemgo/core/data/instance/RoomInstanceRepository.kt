package io.github.kail3.fhemgo.core.data.instance

import io.github.kail3.fhemgo.core.data.cache.DeviceCache
import io.github.kail3.fhemgo.core.data.credential.CredentialStore
import io.github.kail3.fhemgo.core.data.database.DashboardDao
import io.github.kail3.fhemgo.core.data.database.InstanceDao
import io.github.kail3.fhemgo.core.data.database.InstanceEntity
import io.github.kail3.fhemgo.core.data.database.RoomColorDao
import io.github.kail3.fhemgo.core.model.Endpoint
import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

class RoomInstanceRepository @Inject constructor(
    private val dao: InstanceDao,
    private val credentials: CredentialStore,
    private val deviceCache: DeviceCache,
    private val roomColors: RoomColorDao,
    private val dashboards: DashboardDao,
) : InstanceRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeInstances(): Flow<List<Instance>> =
        dao.observeAll().map { entities -> entities.map { it.toModel() } }

    override suspend fun save(instance: Instance, sortOrder: Int) {
        dao.upsert(instance.toEntity(sortOrder))
    }

    override suspend fun delete(id: InstanceId) {
        dao.delete(id.value)
        // INS-03: deleting an instance also removes its credentials, cached devices, room colours and dashboards.
        credentials.deleteAll(id)
        deviceCache.clear(id)
        roomColors.deleteAll(id.value)
        dashboards.deleteAll(id.value)
    }

    private fun InstanceEntity.toModel() = Instance(
        id = InstanceId(id),
        name = name,
        color = color,
        icon = icon,
        endpoints = json.decodeFromString<List<EndpointJson>>(endpointsJson).map { it.toModel() },
        username = username,
        fhemWebName = fhemWebName,
    )

    private fun Instance.toEntity(sortOrder: Int) = InstanceEntity(
        id = id.value,
        name = name,
        color = color,
        icon = icon,
        endpointsJson = json.encodeToString(endpoints.map { EndpointJson.from(it) }),
        username = username,
        fhemWebName = fhemWebName,
        sortOrder = sortOrder,
    )
}

/** Storage format of an endpoint; decoupled from the domain model on purpose. */
@Serializable
private data class EndpointJson(
    val url: String,
    val priority: Int,
    val certificatePins: List<String> = emptyList(),
    val trustUserAuthorities: Boolean = false,
) {
    fun toModel() = Endpoint(
        url = url,
        priority = priority,
        certificatePins = certificatePins,
        trustUserAuthorities = trustUserAuthorities,
    )

    companion object {
        fun from(endpoint: Endpoint) = EndpointJson(
            url = endpoint.url,
            priority = endpoint.priority,
            certificatePins = endpoint.certificatePins,
            trustUserAuthorities = endpoint.trustUserAuthorities,
        )
    }
}
