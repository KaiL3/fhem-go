package io.github.kail3.fhemgo.core.data.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The beta is installed, so the user data in `app.db` must survive every
 * update: each version is migrated from the exported schemas in
 * `core/data/schemas/` and validated against them.
 *
 * The helper uses the driver API: its older constructor passes the full path
 * where the support driver expects the bare name, which fails under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
class AppDatabaseMigrationTest {

    private val context = RuntimeEnvironment.getApplication()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        file = context.getDatabasePath(NAME),
        driver = AndroidSQLiteDriver(),
        databaseClass = AppDatabase::class,
    )

    @Test
    fun `keeps instances and room colours from version 2`() {
        helper.createDatabase(2).use { connection ->
            connection.insertInstance()
            connection.execSQL(
                "INSERT INTO room_color (instanceId, room, color) VALUES ('home', 'Kitchen', 4278255360)",
            )
        }

        helper.runMigrationsAndValidate(3).use { connection ->
            assertEquals(1, connection.count("instance"))
            assertEquals(1, connection.count("room_color"))
            assertEquals(0, connection.count("dashboard"))
            assertEquals(0, connection.count("dashboard_tile"))
        }
        assertOpensWithRoom()
    }

    @Test
    fun `keeps instances from version 1`() {
        helper.createDatabase(1).use { connection -> connection.insertInstance() }

        helper.runMigrationsAndValidate(3).use { connection ->
            assertEquals(1, connection.count("instance"))
        }
        assertOpensWithRoom()
    }

    /** Room itself opens the migrated file and sees the instance and no dashboards. */
    private fun assertOpensWithRoom() = runBlocking {
        val database = Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
        try {
            assertEquals(listOf("home"), database.instanceDao().observeAll().first().map { it.id })
            assertEquals(emptyList<DashboardEntity>(), database.dashboardDao().dashboards("home"))
        } finally {
            database.close()
        }
    }

    private fun SQLiteConnection.insertInstance() = execSQL(
        "INSERT INTO instance (id, name, color, icon, endpointsJson, username, fhemWebName, sortOrder) " +
            "VALUES ('home', 'Home', 4280391411, 'home', '[]', NULL, NULL, 0)",
    )

    private fun SQLiteConnection.count(table: String): Long =
        prepare("SELECT COUNT(*) FROM $table").use { statement ->
            statement.step()
            statement.getLong(0)
        }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
