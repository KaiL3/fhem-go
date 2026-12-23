package io.github.kail3.fhemgo.core.data.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert

/**
 * `secrets.db`: encrypted credentials, kept apart from configuration and
 * cache and excluded from backups (docs/04-security.md, sections 4.2 and 4.5).
 */
@Database(
    entities = [CredentialEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SecretsDatabase : RoomDatabase() {

    abstract fun credentialDao(): CredentialDao

    companion object {
        /** Deliberately missing from the backup rules in the app module. */
        const val FILE_NAME = "secrets.db"
    }
}

/**
 * One encrypted secret of an instance, e.g. its password.
 *
 * [formatVersion] describes how plaintext and associated data are laid out,
 * so the layout can change without losing stored secrets.
 */
@Entity(tableName = "credential", primaryKeys = ["instanceId", "purpose"])
class CredentialEntity(
    val instanceId: String,
    val purpose: String,
    val ciphertext: ByteArray,
    val iv: ByteArray,
    val keyAlias: String,
    val formatVersion: Int,
)

@Dao
interface CredentialDao {

    @Query("SELECT * FROM credential WHERE instanceId = :instanceId AND purpose = :purpose")
    suspend fun find(instanceId: String, purpose: String): CredentialEntity?

    @Upsert
    suspend fun upsert(credential: CredentialEntity)

    @Query("DELETE FROM credential WHERE instanceId = :instanceId AND purpose = :purpose")
    suspend fun delete(instanceId: String, purpose: String)

    @Query("DELETE FROM credential WHERE instanceId = :instanceId")
    suspend fun deleteAll(instanceId: String)
}
