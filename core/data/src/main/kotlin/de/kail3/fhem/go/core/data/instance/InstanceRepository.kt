package de.kail3.fhem.go.core.data.instance

import de.kail3.fhem.go.core.model.Instance
import de.kail3.fhem.go.core.model.InstanceId
import kotlinx.coroutines.flow.Flow

/** Configured FHEM instances, ordered as the user arranged them. */
interface InstanceRepository {

    fun observeInstances(): Flow<List<Instance>>

    suspend fun save(instance: Instance, sortOrder: Int)

    suspend fun delete(id: InstanceId)
}
