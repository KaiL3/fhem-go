package io.github.kail3.fhemgo.core.data.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The colour the user gave a room of an instance in the app (DEV-14). */
@Entity(tableName = "room_color", primaryKeys = ["instanceId", "room"])
data class RoomColorEntity(
    val instanceId: String,
    /** The FHEM room name; a renamed room loses its colour. */
    val room: String,
    /** ARGB. */
    val color: Long,
)

@Dao
interface RoomColorDao {

    @Query("SELECT * FROM room_color WHERE instanceId = :instanceId")
    fun observe(instanceId: String): Flow<List<RoomColorEntity>>

    @Upsert
    suspend fun upsert(color: RoomColorEntity)

    @Query("DELETE FROM room_color WHERE instanceId = :instanceId AND room = :room")
    suspend fun delete(instanceId: String, room: String)

    /** Removes the colours of a deleted instance (INS-03). */
    @Query("DELETE FROM room_color WHERE instanceId = :instanceId")
    suspend fun deleteAll(instanceId: String)
}
