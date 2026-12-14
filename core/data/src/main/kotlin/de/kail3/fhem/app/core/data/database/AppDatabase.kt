package de.kail3.fhem.app.core.data.database

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * `app.db`: instances, dashboards and per-device overrides. Contains no secrets
 * and is part of the backup (docs/04-security.md, section 4.5).
 */
@Database(
    entities = [InstanceEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun instanceDao(): InstanceDao

    companion object {
        /** Also referenced by the backup rules in the app module. */
        const val FILE_NAME = "app.db"
    }
}
