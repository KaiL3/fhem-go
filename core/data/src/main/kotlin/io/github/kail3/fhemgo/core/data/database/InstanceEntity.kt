package io.github.kail3.fhemgo.core.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "instance")
data class InstanceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: Long,
    val icon: String,
    /** Endpoints serialized as JSON array. */
    val endpointsJson: String,
    val username: String?,
    val fhemWebName: String?,
    val sortOrder: Int,
)
