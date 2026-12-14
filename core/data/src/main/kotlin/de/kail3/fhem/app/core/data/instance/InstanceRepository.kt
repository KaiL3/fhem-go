package de.kail3.fhem.app.core.data.instance

import de.kail3.fhem.app.core.model.Instance
import de.kail3.fhem.app.core.model.InstanceId
import kotlinx.coroutines.flow.Flow

/** Configured FHEM instances, ordered as the user arranged them. */
interface InstanceRepository {

    fun observeInstances(): Flow<List<Instance>>

    suspend fun save(instance: Instance, sortOrder: Int)

    suspend fun delete(id: InstanceId)
}
