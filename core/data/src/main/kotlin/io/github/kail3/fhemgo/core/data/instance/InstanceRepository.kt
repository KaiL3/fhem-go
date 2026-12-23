package io.github.kail3.fhemgo.core.data.instance

import io.github.kail3.fhemgo.core.model.Instance
import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.flow.Flow

/** Configured FHEM instances, ordered as the user arranged them. */
interface InstanceRepository {

    fun observeInstances(): Flow<List<Instance>>

    suspend fun save(instance: Instance, sortOrder: Int)

    suspend fun delete(id: InstanceId)
}
