package de.kail3.fhem.go.core.data.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * `app.db`: instances, room colours, dashboards and per-device overrides.
 * Contains no secrets and is part of the backup (docs/04-security.md,
 * section 4.5).
 *
 * Versions: 1 instances; 2 room colours (`room_color`).
 */
@Database(
    entities = [InstanceEntity::class, RoomColorEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun instanceDao(): InstanceDao

    abstract fun roomColorDao(): RoomColorDao

    companion object {
        /** Also referenced by the backup rules in the app module. */
        const val FILE_NAME = "app.db"
    }
}
