package io.github.kail3.fhemgo.core.data.credential

import io.github.kail3.fhemgo.core.model.InstanceId
import kotlinx.coroutines.flow.Flow

/**
 * Secrets of the configured instances (docs/04-security.md, section 4.2).
 *
 * Passwords are passed as [CharArray] in both directions, so the caller can
 * overwrite them once they are no longer needed.
 */
interface CredentialStore {

    suspend fun savePassword(instance: InstanceId, password: CharArray)

    /**
     * @return the password, or null if none is stored or it can no longer be
     *   decrypted (e.g. after a restore on another device); the user then has
     *   to enter it again.
     */
    suspend fun loadPassword(instance: InstanceId): CharArray?

    suspend fun deletePassword(instance: InstanceId)

    /** Removes every secret of [instance]; used when the instance is deleted. */
    suspend fun deleteAll(instance: InstanceId)

    /**
     * Changes whenever a secret of [instance] is saved or deleted, so a
     * running session can reconnect with the new login.
     */
    fun revision(instance: InstanceId): Flow<Int>
}
