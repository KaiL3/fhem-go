package io.github.kail3.fhemgo.core.data.credential

import io.github.kail3.fhemgo.core.data.database.CredentialDao
import io.github.kail3.fhemgo.core.data.database.CredentialEntity
import io.github.kail3.fhemgo.core.data.di.IoDispatcher
import io.github.kail3.fhemgo.core.model.InstanceId
import io.github.kail3.fhemgo.core.security.CredentialVault
import io.github.kail3.fhemgo.core.security.EncryptedSecret
import io.github.kail3.fhemgo.core.security.SecretUnavailableException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores secrets encrypted by the [CredentialVault] in `secrets.db`.
 *
 * Each ciphertext is bound to its record through the associated data
 * (format version, instance id and purpose): copying it to another instance
 * makes decryption fail instead of handing out the wrong password.
 */
@Singleton
class VaultCredentialStore @Inject constructor(
    private val dao: CredentialDao,
    private val vault: CredentialVault,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CredentialStore {

    private val revisions = MutableStateFlow<Map<InstanceId, Int>>(emptyMap())

    override suspend fun savePassword(instance: InstanceId, password: CharArray) {
        val plaintext = password.encodeUtf8()
        val secret = try {
            withContext(ioDispatcher) {
                vault.encrypt(plaintext, associatedData(FORMAT_VERSION, instance.value, PASSWORD))
            }
        } finally {
            plaintext.fill(0)
        }
        dao.upsert(
            CredentialEntity(
                instanceId = instance.value,
                purpose = PASSWORD,
                ciphertext = secret.ciphertext,
                iv = secret.iv,
                keyAlias = secret.keyAlias,
                formatVersion = FORMAT_VERSION,
            ),
        )
        changed(instance)
    }

    override suspend fun loadPassword(instance: InstanceId): CharArray? {
        val entity = dao.find(instance.value, PASSWORD) ?: return null
        // Written by a newer app version: unreadable here, but not broken, so it is kept.
        if (entity.formatVersion != FORMAT_VERSION) return null

        val plaintext = try {
            withContext(ioDispatcher) {
                vault.decrypt(
                    EncryptedSecret(entity.ciphertext, entity.iv, entity.keyAlias),
                    associatedData(entity.formatVersion, entity.instanceId, entity.purpose),
                )
            }
        } catch (e: SecretUnavailableException) {
            // Lost for good; drop it so the instance asks for the password again.
            dao.delete(instance.value, PASSWORD)
            return null
        }
        return try {
            plaintext.decodeUtf8()
        } finally {
            plaintext.fill(0)
        }
    }

    override suspend fun deletePassword(instance: InstanceId) {
        dao.delete(instance.value, PASSWORD)
        changed(instance)
    }

    override suspend fun deleteAll(instance: InstanceId) {
        dao.deleteAll(instance.value)
        changed(instance)
    }

    override fun revision(instance: InstanceId): Flow<Int> =
        revisions.map { it[instance] ?: 0 }.distinctUntilChanged()

    private fun changed(instance: InstanceId) {
        revisions.update { it + (instance to (it[instance] ?: 0) + 1) }
    }

    internal companion object {
        const val FORMAT_VERSION = 1
        const val PASSWORD = "password"

        /**
         * Length-prefixed fields, so no two different records can produce the
         * same bytes (`"a|b" + "c"` versus `"a" + "b|c"`).
         */
        fun associatedData(formatVersion: Int, instanceId: String, purpose: String): ByteArray {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { out ->
                out.writeUTF("fhem-credential")
                out.writeInt(formatVersion)
                out.writeUTF(instanceId)
                out.writeUTF(purpose)
            }
            return bytes.toByteArray()
        }
    }
}

/** UTF-8 bytes of the password without creating a String; the encoder's buffer is wiped. */
private fun CharArray.encodeUtf8(): ByteArray {
    val buffer = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(this))
    return ByteArray(buffer.remaining()).also {
        buffer.get(it)
        buffer.array().fill(0)
    }
}

/** Decodes the password without creating a String; the decoder's buffer is wiped. */
private fun ByteArray.decodeUtf8(): CharArray {
    val buffer = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(this))
    return CharArray(buffer.remaining()).also {
        buffer.get(it)
        buffer.array().fill('\u0000')
    }
}
