package io.github.kail3.fhemgo.core.data.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface InstanceDao {

    @Query("SELECT * FROM instance ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<InstanceEntity>>

    @Upsert
    suspend fun upsert(instance: InstanceEntity)

    @Query("DELETE FROM instance WHERE id = :id")
    suspend fun delete(id: String)
}
