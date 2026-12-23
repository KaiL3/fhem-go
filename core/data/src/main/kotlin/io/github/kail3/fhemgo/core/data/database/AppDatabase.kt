package io.github.kail3.fhemgo.core.data.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * `app.db`: instances, room colours, dashboards and per-device overrides.
 * Contains no secrets and is part of the backup (docs/04-security.md,
 * section 4.5).
 *
 * Versions: 1 instances; 2 room colours (`room_color`); 3 dashboards
 * (`dashboard`, `dashboard_tile`). The beta is installed: every new version
 * needs a migration and a test in `AppDatabaseMigrationTest`.
 */
@Database(
    entities = [InstanceEntity::class, RoomColorEntity::class, DashboardEntity::class, DashboardTileEntity::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun instanceDao(): InstanceDao

    abstract fun roomColorDao(): RoomColorDao

    abstract fun dashboardDao(): DashboardDao

    companion object {
        /** Also referenced by the backup rules in the app module. */
        const val FILE_NAME = "app.db"
    }
}
