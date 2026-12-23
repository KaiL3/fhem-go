package io.github.kail3.fhemgo.core.data.instance

import io.github.kail3.fhemgo.core.data.database.RoomColorDao
import io.github.kail3.fhemgo.core.data.database.RoomColorEntity
import io.github.kail3.fhemgo.core.data.session.SessionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Colours the user gave the rooms of the active instance in the app (DEV-14).
 * FHEM has no attribute for this, so they stay on the device: in `app.db`,
 * which is part of the backup.
 */
interface RoomColorStore {

    /** ARGB colour by room name; rooms without a colour are missing, and so is everything without an instance. */
    fun observeColors(): Flow<Map<String, Long>>

    /** Gives [room] of the active instance the ARGB [color]; null removes it. */
    suspend fun setColor(room: String, color: Long?)
}

@Singleton
class DatabaseRoomColorStore @Inject constructor(
    private val dao: RoomColorDao,
    private val sessions: SessionManager,
) : RoomColorStore {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeColors(): Flow<Map<String, Long>> =
        sessions.activeInstance.map { it?.id?.value }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(emptyMap()) else dao.observe(id).map { rows -> rows.associate { it.room to it.color } }
        }

    override suspend fun setColor(room: String, color: Long?) {
        val id = sessions.activeInstance.value?.id?.value ?: return
        if (color == null) dao.delete(id, room) else dao.upsert(RoomColorEntity(id, room, color))
    }
}
