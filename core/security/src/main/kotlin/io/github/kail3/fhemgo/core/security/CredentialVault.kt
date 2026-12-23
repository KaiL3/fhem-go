package io.github.kail3.fhemgo.core.security

import java.security.GeneralSecurityException

/**
 * Ciphertext plus what is needed to decrypt it; all of it may be stored on disk.
 *
 * @property keyAlias the Keystore key that encrypted [ciphertext].
 */
class EncryptedSecret(
    val ciphertext: ByteArray,
    val iv: ByteArray,
    val keyAlias: String,
)

/**
 * Encrypts secrets (passwords, extra header values) with a key that never
 * leaves the Android Keystore (docs/04-security.md, section 4.2).
 *
 * The associated data binds a ciphertext to its record: it is authenticated
 * but not stored in the ciphertext, so decrypting with different associated
 * data fails. Callers pass the same bytes to [encrypt] and [decrypt].
 */
interface CredentialVault {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): EncryptedSecret

    /**
     * @throws SecretUnavailableException if the secret can never be decrypted
     *   again: the key is gone or was invalidated, or the data was altered or
     *   belongs to another record.
     */
    fun decrypt(secret: EncryptedSecret, associatedData: ByteArray): ByteArray
}

/** The secret is lost for good; the user has to enter it again. */
class SecretUnavailableException(message: String, cause: Throwable? = null) :
    GeneralSecurityException(message, cause)
